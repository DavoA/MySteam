package com.davoa.mysteam.data

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Everything the app reads from Steam. Only public endpoints are used; the
 * Web API key (optional, from settings) is needed just for the library.
 */
class SteamApi(context: Context, private val prefs: Prefs) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 60L * 1024 * 1024))
        // Keep every response so the app can show the last data when there is no internet
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (chain.request().method == "GET" && response.isSuccessful) {
                response.newBuilder()
                    .removeHeader("Pragma")
                    .header("Cache-Control", "public, max-age=30")
                    .build()
            } else response
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val detailsCache = ConcurrentHashMap<String, GameDetails>()
    private val assetsCache = ConcurrentHashMap<Int, Assets>()
    @Volatile private var ownedCache: Map<Int, OwnedGame>? = null

    private val cc: String get() = prefs.region.value
    private val lang: String get() = prefs.language.value

    fun cachedDetails(appId: Int): GameDetails? = detailsCache["$appId-$cc-$lang"]

    private suspend fun get(url: String, browserLike: Boolean = true): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url)
        if (browserLike) {
            builder
                .header("User-Agent", USER_AGENT)
                .header(
                    "Accept-Language",
                    if (lang == "russian") "ru-RU,ru;q=0.9,en;q=0.7" else "en-US,en;q=0.9",
                )
                .header("Cookie", "birthtime=568022401; lastagecheckage=1-0-1988; wants_mature_content=1")
        } else {
            builder.header("User-Agent", "MySteam/1.0 (Android)").header("Accept", "application/json")
        }
        val request = builder.build()
        val live = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            // Offline: fall back to whatever we saved last time
            val cached = client.newCall(
                request.newBuilder().cacheControl(
                    okhttp3.CacheControl.Builder().onlyIfCached().maxStale(30, TimeUnit.DAYS).build(),
                ).build(),
            ).execute()
            if (cached.code == 504) {
                cached.close()
                throw e
            }
            cached
        }
        live.use { response ->
            if (!response.isSuccessful) AppLog.warn("HTTP ${response.code}", url.substringBefore("key=").take(160))
            if (response.code == 401 || response.code == 403) throw AuthException()
            if (!response.isSuccessful) throw IOException("Steam ответил ошибкой ${response.code}")
            response.body?.string() ?: throw IOException("Пустой ответ от Steam")
        }
    }

    // ---------------------------------------------------------------- store

    suspend fun featured(): Featured {
        val json = JSONObject(get("$STORE/api/featuredcategories?cc=$cc&l=$lang"))
        fun section(key: String): List<Game> {
            val items = json.optJSONObject(key)?.optJSONArray("items") ?: return emptyList()
            val out = ArrayList<Game>()
            val seen = HashSet<Int>()
            for (o in items.objects()) {
                if (o.optInt("type", 0) != 0) continue
                val id = o.optInt("id")
                if (id == 0 || !seen.add(id)) continue
                val currency = o.optString("currency", "USD")
                val discount = o.optInt("discount_percent")
                val fin = if (o.isNull("final_price")) null else o.optInt("final_price")
                val orig = if (o.isNull("original_price")) null else o.optInt("original_price")
                out += Game(
                    appId = id,
                    name = o.optString("name"),
                    images = listOfNotNull(
                        o.optString("header_image").takeIf { it.isNotBlank() },
                        o.optString("large_capsule_image").takeIf { it.isNotBlank() },
                    ) + Img.defaults(id),
                    discount = discount,
                    finalPrice = fin?.let { formatCents(it, currency) },
                    originalPrice = if (discount > 0) orig?.let { formatCents(it, currency) } else null,
                    priceCents = fin,
                    isFree = fin == 0,
                )
            }
            return out
        }
        return Featured(
            specials = section("specials"),
            topSellers = section("top_sellers"),
            newReleases = section("new_releases"),
            comingSoon = section("coming_soon"),
        )
    }

    /** Discounted games, optionally capped by price, via the store search page. */
    suspend fun deals(maxPrice: Int?, start: Int, sort: String): DealsPage =
        searchAdvanced("", emptyList(), maxPrice, onlySale = true, sort = sort, start = start)

    /** Store search with filters: tags, price cap, discounts only, sorting. */
    suspend fun searchAdvanced(
        term: String,
        tags: List<Int>,
        maxPrice: Int?,
        onlySale: Boolean,
        sort: String,
        start: Int,
    ): DealsPage {
        val url = buildString {
            append("$STORE/search/results/?term=${Uri.encode(term)}&start=$start&count=50&infinite=1&category1=998")
            append("&cc=$cc&l=$lang")
            if (sort.isNotBlank()) append("&sort_by=$sort")
            if (onlySale) append("&specials=1")
            if (tags.isNotEmpty()) append("&tags=${tags.joinToString(",")}")
            if (maxPrice != null) append("&maxprice=$maxPrice")
        }
        val json = JSONObject(get(url))
        val html = json.optString("results_html")
        val rows = html.split("<a href=").filter { it.contains("search_result_row") }
        val items = rows.mapNotNull { parseSearchRow(it) }
        return DealsPage(items, rows.size, json.optInt("total_count"))
    }

    private fun parseSearchRow(row: String): Game? {
        val id = Regex("data-ds-appid=\"(\\d+)").find(row)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val title = Regex("<span class=\"title\">([^<]*)</span>").find(row)?.groupValues?.get(1) ?: return null
        val discount = Regex("data-discount=\"(\\d+)\"").find(row)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val finalCents = Regex("data-price-final=\"(\\d+)\"").find(row)?.groupValues?.get(1)?.toIntOrNull()
        val final = Regex("discount_final_price[^>]*>\\s*([^<]+?)\\s*<").find(row)?.groupValues?.get(1)
        val original = Regex("discount_original_price[^>]*>\\s*([^<]+?)\\s*<").find(row)?.groupValues?.get(1)
        val img = Regex("<img src=\"([^\"]+)\"").find(row)?.groupValues?.get(1)
        val rating = Regex("search_review_summary[^\"]*\"\\s+data-tooltip-html=\"[^\"]*?(\\d{1,3})%").find(row)
            ?.groupValues?.get(1)?.toIntOrNull()
        return Game(
            appId = id,
            name = decode(title),
            images = Img.defaults(id) + listOfNotNull(img),
            discount = discount,
            finalPrice = final?.let { decode(it) },
            originalPrice = if (discount > 0) original?.let { decode(it) } else null,
            priceCents = finalCents,
            isFree = finalCents == 0,
            badge = rating?.let { "отзывы $it%" },
            rating = rating,
        )
    }

    suspend fun search(term: String): List<Game> {
        val json = JSONObject(get("$STORE/api/storesearch/?term=${Uri.encode(term)}&l=$lang&cc=$cc"))
        return json.optJSONArray("items").objects()
            .filter { it.optString("type") == "app" }
            .map { o ->
                val id = o.optInt("id")
                val price = o.optJSONObject("price")
                val currency = price?.optString("currency") ?: "USD"
                val initial = price?.optInt("initial") ?: 0
                val final = price?.optInt("final")
                val discount = if (price != null && initial > 0 && final != null && final < initial) {
                    ((initial - final) * 100f / initial).toInt().coerceAtLeast(1)
                } else 0
                Game(
                    appId = id,
                    name = o.optString("name"),
                    images = Img.defaults(id) + listOfNotNull(o.optString("tiny_image").takeIf { it.isNotBlank() }),
                    discount = discount,
                    finalPrice = final?.let { formatCents(it, currency) },
                    originalPrice = if (discount > 0) formatCents(initial, currency) else null,
                    priceCents = final,
                    isFree = false,
                )
            }
    }

    suspend fun details(appId: Int): GameDetails {
        val key = "$appId-$cc-$lang"
        detailsCache[key]?.let { return it }
        val root = JSONObject(get("$STORE/api/appdetails?appids=$appId&cc=$cc&l=$lang"))
        val entry = root.optJSONObject(appId.toString())
        if (entry == null || !entry.optBoolean("success")) {
            throw IOException("Игра недоступна в этом регионе")
        }
        val d = entry.getJSONObject("data")
        val price = d.optJSONObject("price_overview")
        val discount = price?.optInt("discount_percent") ?: 0
        val platforms = d.optJSONObject("platforms")
        val result = GameDetails(
            appId = appId,
            name = d.optString("name"),
            header = d.optString("header_image").takeIf { it.isNotBlank() },
            background = d.optString("background_raw").ifBlank { d.optString("background") }.takeIf { it.isNotBlank() },
            shortDescription = decode(d.optString("short_description")),
            aboutHtml = d.optString("about_the_game"),
            developers = d.optJSONArray("developers").strings(),
            publishers = d.optJSONArray("publishers").strings(),
            releaseDate = d.optJSONObject("release_date")?.optString("date").orEmpty(),
            comingSoon = d.optJSONObject("release_date")?.optBoolean("coming_soon") ?: false,
            genres = d.optJSONArray("genres").objects().map { it.optString("description") },
            categories = d.optJSONArray("categories").objects().map { it.optString("description") },
            screenshots = d.optJSONArray("screenshots").objects().map {
                Screenshot(it.optString("path_thumbnail"), it.optString("path_full"))
            },
            isFree = d.optBoolean("is_free"),
            finalPrice = price?.optString("final_formatted")?.takeIf { it.isNotBlank() },
            originalPrice = if (discount > 0) price?.optString("initial_formatted")?.takeIf { it.isNotBlank() } else null,
            discount = discount,
            metacritic = d.optJSONObject("metacritic")?.optInt("score")?.takeIf { it > 0 },
            recommendations = d.optJSONObject("recommendations")?.optInt("total")?.takeIf { it > 0 },
            platforms = buildList {
                if (platforms?.optBoolean("windows") == true) add("Windows")
                if (platforms?.optBoolean("mac") == true) add("macOS")
                if (platforms?.optBoolean("linux") == true) add("Linux")
            },
            languagesHtml = d.optString("supported_languages"),
            reqMin = d.optJSONObject("pc_requirements")?.optString("minimum")?.takeIf { it.isNotBlank() },
            reqRec = d.optJSONObject("pc_requirements")?.optString("recommended")?.takeIf { it.isNotBlank() },
            website = d.optString("website").takeIf { it.isNotBlank() && it != "null" },
            requiredAge = d.optInt("required_age"),
            priceCents = price?.optInt("final"),
            currency = price?.optString("currency")?.takeIf { it.isNotBlank() },
            dlc = d.optJSONArray("dlc")?.let { arr -> (0 until arr.length()).map { arr.optInt(it) }.filter { it != 0 } }.orEmpty(),
            achievementsTotal = d.optJSONObject("achievements")?.optInt("total") ?: 0,
            achievementIcons = d.optJSONObject("achievements")?.optJSONArray("highlighted").objects()
                .map { it.optString("path") }.filter { it.isNotBlank() },
            movies = d.optJSONArray("movies").objects().map { m ->
                val mp4 = m.optJSONObject("mp4")?.optString("max")?.takeIf { it.isNotBlank() }
                val webm = m.optJSONObject("webm")?.optString("max")?.takeIf { it.isNotBlank() }
                val hls = m.optString("hls_h264").takeIf { it.isNotBlank() }
                val dash = m.optString("dash_h264").takeIf { it.isNotBlank() }
                    ?: m.optString("dash_av1").takeIf { it.isNotBlank() }
                Movie(m.optString("name"), m.optString("thumbnail"), mp4 ?: hls ?: webm ?: dash)
            }.filter { it.thumb.isNotBlank() },
        )
        detailsCache[key] = result
        return result
    }

    /**
     * One page of reviews. [type] is all/positive/negative, [language] is all/russian,
     * [cursor] is "*" for the first page. Falls back to the "recent" ordering if Steam refuses.
     */
    suspend fun reviewsPage(appId: Int, type: String, language: String, cursor: String, filter: String): ReviewsPage {
        if (cursor.startsWith("p:")) {
            return communityReviews(appId, type, language, cursor.removePrefix("p:").toIntOrNull() ?: 1)
        }
        val json = runCatching { storeReviewsPage(appId, type, language, cursor, filter) }.getOrNull()
        if (json != null) return json
        // The store endpoint sometimes answers with an HTML page instead of JSON;
        // then read the reviews from the Steam Community page instead.
        return communityReviews(appId, type, language, 1)
    }

    private suspend fun storeReviewsPage(appId: Int, type: String, language: String, cursor: String, filter: String): ReviewsPage {
        val cursorPart = if (cursor == "*") "&cursor=*" else "&cursor=${Uri.encode(cursor)}"
        val base = "$STORE/appreviews/$appId?json=1&language=$language&review_type=$type&purchase_type=all&num_per_page=20"
        // Steam is picky about this endpoint, so try a few request shapes before giving up.
        val attempts = listOf(
            "$base&filter=$filter$cursorPart" to false,
            "$base&filter=$filter&day_range=365$cursorPart" to false,
        )
        var o: JSONObject? = null
        var lastProblem = ""
        for ((url, browserLike) in attempts) {
            val body = try {
                get(url, browserLike)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastProblem = e.message.orEmpty()
                continue
            }
            val parsed = lenientJson(body)
            if (parsed != null && parsed.optInt("success", 0) == 1) {
                o = parsed
                break
            }
            lastProblem = "ответ: " + body.take(90).replace(Regex("\\s+"), " ")
        }
        if (o == null) throw IOException("Steam не отдал отзывы ($lastProblem)")
        val s = o.optJSONObject("query_summary")
        val summary = if (cursor == "*" && s != null && s.has("total_reviews")) {
            val pos = s.optInt("total_positive")
            val neg = s.optInt("total_negative")
            ReviewsInfo(reviewWord(s.optString("review_score_desc")), pos, pos + neg, emptyList())
        } else null
        val list = o.optJSONArray("reviews").objects().map { r ->
            Review(
                id = r.optString("recommendationid"),
                text = r.optString("review").trim(),
                positive = r.optBoolean("voted_up"),
                hours = (r.optJSONObject("author")?.optInt("playtime_forever") ?: 0) / 60,
                votesUp = r.optInt("votes_up"),
                timestamp = r.optLong("timestamp_created"),
            )
        }.filter { it.text.isNotBlank() }
        val next = o.optString("cursor").takeIf { it.isNotBlank() && it != cursor && list.isNotEmpty() }
        return ReviewsPage(summary, list, next)
    }

    /** Overall rating (all languages) for the stats tile. */
    suspend fun reviewSummary(appId: Int): ReviewsInfo {
        runCatching { storeReviewsPage(appId, "all", "all", "*", "all").summary }.getOrNull()?.let { return it }
        return histogramSummary(appId)
    }

    /** Lifetime thumbs up/down from the review histogram the store page draws. */
    private suspend fun histogramSummary(appId: Int): ReviewsInfo {
        val o = lenientJson(get("$STORE/appreviewhistogram/$appId?l=english&review_score_preference=0", browserLike = false))
            ?: throw IOException("Steam не отдал рейтинг")
        val rollups = o.optJSONObject("results")?.optJSONArray("rollups").objects()
        val up = rollups.sumOf { it.optInt("recommendations_up") }
        val down = rollups.sumOf { it.optInt("recommendations_down") }
        return ReviewsInfo(scoreWord(up, up + down), up, up + down, emptyList())
    }

    /** Reviews scraped from the Steam Community hub (10 per page). */
    private suspend fun communityReviews(appId: Int, type: String, language: String, page: Int): ReviewsPage {
        val l = if (language == "russian") "russian" else "english"
        val filterLanguage = if (language == "russian") "default" else "all"
        val offset = (page - 1) * 10
        val url = "https://steamcommunity.com/app/$appId/homecontent/?userreviewsoffset=$offset&p=$page" +
            "&workshopitemspage=$page&readytouseitemspage=$page&mtxitemspage=$page&itemspage=$page" +
            "&screenshotspage=$page&videospage=$page&artpage=$page&allguidepage=$page&webguidepage=$page" +
            "&integratedguidepage=$page&discussionspage=$page&numperpage=10&browsefilter=toprated" +
            "&appid=$appId&appHubSubSection=10&l=$l&filterLanguage=$filterLanguage&searchText=&forceanon=1"
        val html = get(url)
        val cards = html.split("apphub_Card ").drop(1)
        val all = cards.mapNotNull { card ->
            val content = Regex(
                "apphub_CardTextContent\">\\s*<div class=\"date_posted\">([^<]*)</div>(.*?)</div>",
                RegexOption.DOT_MATCHES_ALL,
            ).find(card) ?: return@mapNotNull null
            val text = htmlToText(content.groupValues[2]).trim()
            if (text.isBlank()) return@mapNotNull null
            val hours = Regex("class=\"hours\">\\s*([\\d.,\u00A0 ]+)").find(card)?.groupValues?.get(1)
                ?.replace("\u00A0", "")?.replace(" ", "")?.replace(",", ".")?.toFloatOrNull()?.toInt() ?: 0
            val helpful = Regex("class=\"found_helpful\">\\s*([\\d\u00A0 ,]+)").find(card)?.groupValues?.get(1)
                ?.filter { it.isDigit() }?.toIntOrNull() ?: 0
            Review(
                id = "c$page-" + (text.hashCode() xor hours).toString(),
                text = text,
                positive = !card.contains("thumbsDown"),
                hours = hours,
                votesUp = helpful,
                timestamp = 0L,
                dateText = decode(content.groupValues[1]).trim(),
            )
        }
        if (all.isEmpty() && page == 1 && cards.isEmpty()) throw IOException("Steam не отдал отзывы")
        val filtered = when (type) {
            "positive" -> all.filter { it.positive }
            "negative" -> all.filter { !it.positive }
            else -> all
        }
        return ReviewsPage(null, filtered, if (cards.isNotEmpty()) "p:${page + 1}" else null)
    }

    suspend fun news(appId: Int): List<NewsItem> {
        val o = JSONObject(get("$API/ISteamNews/GetNewsForApp/v2/?appid=$appId&count=6&maxlength=400"))
        return o.optJSONObject("appnews")?.optJSONArray("newsitems").objects().map {
            NewsItem(
                title = decode(it.optString("title")),
                url = it.optString("url"),
                date = it.optLong("date"),
                text = htmlToText(it.optString("contents"))
                    .replace(Regex("\\[/?[a-zA-Z0-9=*_ ]+\\]"), "")
                    .replace(Regex("\\{STEAM_CLAN_IMAGE\\}\\S*"), "")
                    .trim(),
                feed = it.optString("feedlabel"),
            )
        }.filter { it.title.isNotBlank() }
    }

    /** Games with the most players right now, with their daily peak as a badge. */
    suspend fun mostPlayed(): List<Game> {
        val o = JSONObject(get("$API/ISteamChartsService/GetMostPlayedGames/v1/"))
        val ranks = o.optJSONObject("response")?.optJSONArray("ranks").objects().take(20)
        val ids = ranks.map { it.optInt("appid") }.filter { it != 0 }
        val peaks = ranks.associate { it.optInt("appid") to it.optInt("peak_in_game") }
        val items = storeItems(ids)
        return ids.mapNotNull { id ->
            items[id]?.copy(badge = peaks[id]?.takeIf { it > 0 }?.let { "пик онлайна ${groupNumber(it)}" })
        }
    }

    /** DLC cards for a game page, in Steam's order. */
    suspend fun dlcGames(ids: List<Int>): List<Game> {
        if (ids.isEmpty()) return emptyList()
        val items = storeItems(ids.take(40))
        return ids.mapNotNull { items[it] }
    }

    suspend fun players(appId: Int): Int? {
        val o = JSONObject(get("$API/ISteamUserStats/GetNumberOfCurrentPlayers/v1/?appid=$appId"))
        return o.optJSONObject("response")?.optInt("player_count")?.takeIf { it > 0 }
    }

    // ------------------------------------------------------------- wishlist

    @Volatile private var wishCache: MutableSet<Int>? = null

    private val _wishlistChanges = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Bumps every time the app adds/removes a wishlist game, so screens can reload. */
    val wishlistChanges: kotlinx.coroutines.flow.StateFlow<Int> = _wishlistChanges

    /** What the app knows is on the wishlist right now (null if never loaded). */
    fun wishlistSnapshot(): Set<Int>? = wishCache?.toSet()

    private suspend fun wishlistIds(steamId: String): List<Int> {
        val o = JSONObject(get("$API/IWishlistService/GetWishlist/v1/?steamid=$steamId"))
        val ids = o.optJSONObject("response")?.optJSONArray("items").objects()
            .sortedBy { it.optInt("priority", Int.MAX_VALUE) }
            .map { it.optInt("appid") }
            .filter { it != 0 }
        wishCache = java.util.Collections.synchronizedSet(ids.toMutableSet())
        return ids
    }

    suspend fun isWishlisted(steamId: String, appId: Int): Boolean =
        (wishCache ?: wishlistIds(steamId).toSet()).contains(appId)

    private suspend fun post(url: String, form: okhttp3.FormBody, cookie: String?): String = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(url).post(form).header("User-Agent", USER_AGENT)
        if (cookie != null) builder.header("Cookie", cookie)
        client.newCall(builder.build()).execute().use { r ->
            if (r.code == 401 || r.code == 403) throw IOException("Steam не пустил — войди заново через «Войти через Steam»")
            if (!r.isSuccessful) throw IOException("Steam ответил ошибкой ${r.code}")
            r.body?.string().orEmpty()
        }
    }

    /** Adds a game to (or removes it from) your real Steam wishlist. Needs the in-app Steam login. */
    suspend fun setWishlisted(appId: Int, add: Boolean) {
        val form = okhttp3.FormBody.Builder().add("appid", appId.toString()).build()
        val token = runCatching { webToken() }.getOrNull()
        if (token != null) {
            val method = if (add) "AddToWishlist" else "RemoveFromWishlist"
            val ok = runCatching { post("$API/IWishlistService/$method/v1/?access_token=$token", form, null) }.isSuccess
            if (ok) {
                updateWishCache(appId, add)
                return
            }
        }
        val manager = runCatching { CookieManager.getInstance() }.getOrNull()
        var cookies = manager?.getCookie("https://store.steampowered.com").orEmpty()
        if (!cookies.contains("steamLoginSecure")) {
            throw IOException("Чтобы менять вишлист, войди через кнопку «Войти через Steam» (в настройках: выйти и войти снова)")
        }
        var session = Regex("sessionid=([^;]+)").find(cookies)?.groupValues?.get(1)
        if (session == null) {
            session = (1..24).map { "0123456789abcdef".random() }.joinToString("")
            cookies = "$cookies; sessionid=$session"
        }
        val body = okhttp3.FormBody.Builder().add("sessionid", session).add("appid", appId.toString()).build()
        val path = if (add) "addtowishlist" else "removefromwishlist"
        val answer = lenientJson(post("$STORE/api/$path", body, cookies))
        if (answer == null || !answer.optBoolean("success", false)) {
            throw IOException("Steam не изменил вишлист. Попробуй войти заново.")
        }
        updateWishCache(appId, add)
    }

    private fun updateWishCache(appId: Int, add: Boolean) {
        val set = wishCache ?: java.util.Collections.synchronizedSet(mutableSetOf<Int>()).also { wishCache = it }
        if (add) set.add(appId) else set.remove(appId)
        _wishlistChanges.value = _wishlistChanges.value + 1
    }

    private suspend fun getItems(ids: List<Int>): List<JSONObject> {
        val input = JSONObject().apply {
            put("ids", JSONArray().apply { ids.forEach { put(JSONObject().put("appid", it)) } })
            put(
                "context",
                JSONObject().put("language", lang).put("country_code", cc.uppercase()).put("steam_realm", 1),
            )
            put(
                "data_request",
                JSONObject().put("include_assets", true).put("include_basic_info", true),
            )
        }
        val o = JSONObject(get("$API/IStoreBrowseService/GetItems/v1/?input_json=${Uri.encode(input.toString())}"))
        val items = o.optJSONObject("response")?.optJSONArray("store_items").objects()
        items.forEach { item ->
            val id = item.optInt("appid", item.optInt("id"))
            if (id != 0) parseAssets(item)?.let { assetsCache[id] = it }
        }
        return items
    }

    private fun parseAssets(item: JSONObject): Assets? {
        val a = item.optJSONObject("assets") ?: return null
        val format = a.optString("asset_url_format")
        if (format.isBlank()) return null
        fun url(key: String): String? = a.optString(key).takeIf { it.isNotBlank() }?.let {
            "https://shared.akamai.steamstatic.com/store_item_assets/" + format.replace("\${FILENAME}", it)
        }
        return Assets(
            header = url("header"),
            portrait = url("library_capsule_2x") ?: url("library_capsule"),
            capsule = url("main_capsule"),
            hero = url("library_hero"),
        )
    }

    /** Real image URLs for many apps (cached). */
    suspend fun assets(ids: List<Int>): Map<Int, Assets> = coroutineScope {
        val missing = ids.filter { !assetsCache.containsKey(it) }.distinct()
        missing.chunked(100)
            .map { chunk -> async { runCatching { getItems(chunk) } } }
            .awaitAll()
        ids.mapNotNull { id -> assetsCache[id]?.let { id to it } }.toMap()
    }

    /** Names, images and prices for many apps in one call. */
    private suspend fun storeItems(ids: List<Int>): Map<Int, Game> {
        val out = HashMap<Int, Game>()
        for (item in getItems(ids)) {
            val id = item.optInt("appid", item.optInt("id"))
            val name = item.optString("name")
            if (id == 0 || name.isBlank()) continue
            val assets = assetsCache[id]
            val bpo = item.optJSONObject("best_purchase_option")
            val discount = bpo?.optInt("discount_pct") ?: 0
            val cents = bpo?.optString("final_price_in_cents")?.toIntOrNull()
            out[id] = Game(
                appId = id,
                name = name,
                images = listOfNotNull(assets?.header, assets?.capsule) + Img.defaults(id),
                discount = discount,
                finalPrice = bpo?.optString("formatted_final_price")?.takeIf { it.isNotBlank() },
                originalPrice = if (discount > 0) bpo?.optString("formatted_original_price")?.takeIf { it.isNotBlank() } else null,
                priceCents = cents,
                isFree = item.optBoolean("is_free") || cents == 0,
            )
        }
        return out
    }

    suspend fun prices(ids: List<Int>): Map<Int, PriceInfo> = ids.chunked(60).flatMap {
        runCatching { priceBatch(it).entries }.getOrDefault(emptySet())
    }.associate { it.key to it.value }

    private suspend fun priceBatch(ids: List<Int>): Map<Int, PriceInfo> {
        val o = JSONObject(get("$STORE/api/appdetails?appids=${ids.joinToString(",")}&filters=price_overview&cc=$cc"))
        val out = HashMap<Int, PriceInfo>()
        for (id in ids) {
            val entry = o.optJSONObject(id.toString()) ?: continue
            if (!entry.optBoolean("success")) continue
            val price = entry.optJSONObject("data")?.optJSONObject("price_overview")
            if (price == null) {
                out[id] = PriceInfo(0, null, null, 0, free = true)
                continue
            }
            val discount = price.optInt("discount_percent")
            out[id] = PriceInfo(
                discount = discount,
                final = price.optString("final_formatted").takeIf { it.isNotBlank() },
                original = if (discount > 0) price.optString("initial_formatted").takeIf { it.isNotBlank() } else null,
                cents = price.optInt("final"),
                free = false,
                currency = price.optString("currency").takeIf { it.isNotBlank() },
            )
        }
        return out
    }

    suspend fun wishlistGames(steamId: String): List<Game> = coroutineScope {
        val ids = wishlistIds(steamId)
        if (ids.isEmpty()) return@coroutineScope emptyList()
        val items = HashMap<Int, Game>()
        ids.chunked(50)
            .map { chunk -> async { runCatching { storeItems(chunk) }.getOrDefault(emptyMap()) } }
            .awaitAll()
            .forEach { items.putAll(it) }
        val needPrice = ids.filter { id ->
            val g = items[id]
            g == null || (g.finalPrice == null && !g.isFree)
        }
        val prices = HashMap<Int, PriceInfo>()
        needPrice.chunked(60)
            .map { chunk -> async { runCatching { priceBatch(chunk) }.getOrDefault(emptyMap()) } }
            .awaitAll()
            .forEach { prices.putAll(it) }
        ids.map { id ->
            val base = items[id] ?: Game(id, "", Img.defaults(id))
            val p = prices[id]
            if (p == null) base else base.copy(
                discount = p.discount,
                finalPrice = p.final,
                originalPrice = p.original,
                priceCents = p.cents,
                isFree = p.free,
            )
        }
    }

    // -------------------------------------------------------------- profile

    /** Accepts a SteamID64, a profile link or a custom URL name. */
    suspend fun resolveSteamId(input: String): String {
        val text = input.trim().trimEnd('/')
        if (text.matches(Regex("\\d{17}"))) return text
        Regex("/profiles/(\\d{17})").find(text)?.let { return it.groupValues[1] }
        val vanity = Regex("/id/([^/?#]+)").find(text)?.groupValues?.get(1) ?: text
        if (vanity.isBlank() || vanity.contains(' ')) throw IOException("Не похоже на ссылку на профиль")
        val xml = get("https://steamcommunity.com/id/${Uri.encode(vanity)}/?xml=1")
        return xmlTag(xml, "steamID64")?.takeIf { it.matches(Regex("\\d{17}")) }
            ?: throw IOException("Профиль не найден")
    }

    suspend fun profile(steamId: String): Profile {
        val xml = get("https://steamcommunity.com/profiles/$steamId/?xml=1")
        xmlTag(xml, "error")?.let { throw IOException(it) }
        return Profile(
            steamId = steamId,
            name = decode(xmlTag(xml, "steamID").orEmpty()),
            avatar = xmlTag(xml, "avatarFull").orEmpty(),
            state = xmlTag(xml, "onlineState").orEmpty(),
            stateMessage = decode(xmlTag(xml, "stateMessage").orEmpty()),
            location = decode(xmlTag(xml, "location").orEmpty()),
            realName = decode(xmlTag(xml, "realname").orEmpty()),
            memberSince = xmlTag(xml, "memberSince").orEmpty(),
            summary = htmlToText(xmlTag(xml, "summary").orEmpty()),
        )
    }

    private suspend fun ownedRaw(steamId: String, key: String): List<OwnedGame> {
        val o = JSONObject(
            get(
                "$API/IPlayerService/GetOwnedGames/v1/?key=$key&steamid=$steamId" +
                    "&include_appinfo=1&include_played_free_games=1&format=json",
            ),
        )
        return o.optJSONObject("response")?.optJSONArray("games").objects().map { it.toOwned() }
    }

    suspend fun ownedGames(steamId: String, key: String): List<OwnedGame> {
        val o = JSONObject(
            get(
                "$API/IPlayerService/GetOwnedGames/v1/?key=$key&steamid=$steamId" +
                    "&include_appinfo=1&include_played_free_games=1&format=json",
            ),
        )
        val games = withPortraits(o.optJSONObject("response")?.optJSONArray("games").objects().map { it.toOwned() })
        ownedCache = games.associateBy { it.appId }
        return games
    }

    private suspend fun withPortraits(games: List<OwnedGame>): List<OwnedGame> {
        val assets = runCatching { assets(games.map { it.appId }) }.getOrDefault(emptyMap())
        return games.map { g ->
            val a = assets[g.appId]
            g.copy(portraitUrls = listOfNotNull(a?.portrait, Img.portrait(g.appId), a?.header, Img.header(g.appId)).distinct())
        }
    }

    /** Your playtime and achievement progress in a game, if you own it. */
    suspend fun myStats(steamId: String, key: String, appId: Int): MyStats? = coroutineScope {
        if (key.isBlank()) return@coroutineScope null
        val owned = ownedCache ?: runCatching { ownedGames(steamId, key) }.getOrNull()?.associateBy { it.appId }
        val game = owned?.get(appId) ?: return@coroutineScope null
        val ach = runCatching {
            val o = JSONObject(get("$API/ISteamUserStats/GetPlayerAchievements/v1/?appid=$appId&key=$key&steamid=$steamId"))
            val list = o.optJSONObject("playerstats")?.optJSONArray("achievements").objects()
            if (list.isEmpty()) null else list.count { it.optInt("achieved") == 1 } to list.size
        }.getOrNull()
        MyStats(game.minutes, ach?.first, ach?.second)
    }

    /** Full achievement list for a game with your progress and how rare each one is. */
    suspend fun achievements(steamId: String, key: String, appId: Int): List<Achievement> = coroutineScope {
        val language = if (lang == "russian") "russian" else "english"
        val schema = async {
            val o = JSONObject(get("$API/ISteamUserStats/GetSchemaForGame/v2/?key=$key&appid=$appId&l=$language"))
            o.optJSONObject("game")?.optJSONObject("availableGameStats")?.optJSONArray("achievements").objects()
        }
        val mine = async {
            runCatching {
                val o = JSONObject(get("$API/ISteamUserStats/GetPlayerAchievements/v1/?appid=$appId&key=$key&steamid=$steamId"))
                o.optJSONObject("playerstats")?.optJSONArray("achievements").objects()
                    .associate { it.optString("apiname") to ((it.optInt("achieved") == 1) to it.optLong("unlocktime")) }
            }.getOrDefault(emptyMap())
        }
        val global = async {
            runCatching {
                val o = JSONObject(get("$API/ISteamUserStats/GetGlobalAchievementPercentagesForApp/v2/?gameid=$appId"))
                o.optJSONObject("achievementpercentages")?.optJSONArray("achievements").objects()
                    .associate { it.optString("name") to it.optString("percent").toFloatOrNull() }
            }.getOrDefault(emptyMap())
        }
        val my = mine.await()
        val pct = global.await()
        schema.await().map { a ->
            val api = a.optString("name")
            val state = my[api]
            Achievement(
                apiName = api,
                name = a.optString("displayName").ifBlank { api },
                description = a.optString("description"),
                icon = a.optString("icon"),
                iconGray = a.optString("icongray"),
                achieved = state?.first == true,
                unlockTime = state?.second ?: 0L,
                globalPercent = pct[api],
            )
        }
    }

    /**
     * Web token of the account signed in through the Steam login page in the app.
     * Needed for Steam Family data, which the Web API key can't see.
     */
    private suspend fun webToken(): String? {
        val manager = runCatching { CookieManager.getInstance() }.getOrNull() ?: return null
        val storeCookies = manager.getCookie("https://store.steampowered.com").orEmpty()
        if (storeCookies.contains("steamLoginSecure")) {
            val token = runCatching {
                withContext(Dispatchers.IO) {
                    val request = Request.Builder()
                        .url("$STORE/pointssummary/ajaxgetasyncconfig")
                        .header("User-Agent", USER_AGENT)
                        .header("Cookie", storeCookies)
                        .build()
                    client.newCall(request).execute().use { r ->
                        JSONObject(r.body?.string().orEmpty()).optJSONObject("data")?.optString("webapi_token")
                    }
                }
            }.getOrNull()
            if (!token.isNullOrBlank()) return token
        }
        // Fallback: the JWT inside the community login cookie
        val community = manager.getCookie("https://steamcommunity.com").orEmpty()
        val secure = community.split(";").map { it.trim() }.firstOrNull { it.startsWith("steamLoginSecure=") }
            ?.substringAfter("=") ?: return null
        val decoded = Uri.decode(secure)
        return decoded.substringAfter("||", "").takeIf { it.isNotBlank() }
    }

    /** appid -> owners' SteamIDs in your Steam Family, or null if it can't be read. */
    private suspend fun familyOwners(steamId: String): Pair<Boolean, Map<Int, Pair<List<String>, JSONObject>>>? {
        val token = webToken() ?: return null
        val g = JSONObject(get("$API/IFamilyGroupsService/GetFamilyGroupForUser/v1/?access_token=$token&steamid=$steamId"))
        val groupId = g.optJSONObject("response")?.optString("family_groupid").orEmpty()
        if (groupId.isBlank() || groupId == "0") return false to emptyMap()
        val a = JSONObject(
            get(
                "$API/IFamilyGroupsService/GetSharedLibraryApps/v1/?access_token=$token&family_groupid=$groupId" +
                    "&include_own=true&include_excluded=false&include_free=true&include_non_games=false" +
                    "&steamid=$steamId&language=$lang",
            ),
        )
        val map = HashMap<Int, Pair<List<String>, JSONObject>>()
        for (app in a.optJSONObject("response")?.optJSONArray("apps").objects()) {
            val id = app.optInt("appid")
            if (id == 0) continue
            map[id] = app.optJSONArray("owner_steamids").strings() to app
        }
        return true to map
    }

    /** Library with each game marked as yours or shared by your family. */
    suspend fun library(steamId: String, key: String): Library = coroutineScope {
        val ownedJob = async { ownedGames(steamId, key) }
        val familyJob = async { runCatching { familyOwners(steamId) }.getOrNull() }
        val owned = ownedJob.await()
        val family = familyJob.await() ?: return@coroutineScope Library(owned, familyKnown = false, inFamily = false)
        val (inFamily, owners) = family
        if (!inFamily) return@coroutineScope Library(owned.map { it.copy(mine = true) }, familyKnown = true, inFamily = false)
        val marked = owned.map { g ->
            val o = owners[g.appId]?.first
            g.copy(mine = o == null || o.isEmpty() || steamId in o)
        }
        val ownedIds = marked.map { it.appId }.toHashSet()
        val sharedOnly = owners.filter { (id, v) -> id !in ownedIds && steamId !in v.first }.map { (id, v) ->
            OwnedGame(
                appId = id,
                name = v.second.optString("name"),
                minutes = 0,
                minutes2w = 0,
                lastPlayed = v.second.optLong("rt_last_played"),
                mine = false,
            )
        }.filter { it.name.isNotBlank() }
        Library(marked + withPortraits(sharedOnly), familyKnown = true, inFamily = true)
    }

    // ---------------------------------------------------------- discovery

    /** "More like this" from the store's recommendation page. */
    suspend fun similar(appId: Int): List<Game> {
        val html = get("$STORE/recommended/morelike/app/$appId/")
        val ids = Regex("data-ds-appid=\"(\\d+)\"").findAll(html)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it != appId }
            .distinct()
            .take(24)
            .toList()
        if (ids.isEmpty()) return emptyList()
        val items = storeItems(ids)
        return ids.mapNotNull { items[it] }
    }

    /** Top-rated community guides for a game. */
    suspend fun guides(appId: Int): List<Guide> {
        val l = if (lang == "russian") "russian" else "english"
        val html = get("https://steamcommunity.com/app/$appId/guides/?browsefilter=toprated&requiredtags%5B%5D=-1&l=$l")
        return html.split("workshopItemCollection").drop(1).mapNotNull { chunk ->
            val url = Regex("href=\"(https://steamcommunity\\.com/sharedfiles/filedetails/\\?id=\\d+)").find(chunk)?.groupValues?.get(1)
                ?: return@mapNotNull null
            val title = Regex("workshopItemTitle[^>]*>([^<]+)<").find(chunk)?.groupValues?.get(1)?.let { decode(it).trim() }
                ?: return@mapNotNull null
            val desc = Regex("workshopItemShortDesc[^>]*>([^<]*)<").find(chunk)?.groupValues?.get(1)?.let { decode(it).trim() }.orEmpty()
            val img = Regex("workshopItemPreviewImage[^>]*src=\"([^\"]+)\"").find(chunk)?.groupValues?.get(1)
            Guide(title, desc, img, url)
        }.distinctBy { it.url }.take(12)
    }

    /** Games that are free to keep right now (100% off). */
    suspend fun freeNow(): List<Game> {
        val json = JSONObject(get("$STORE/search/results/?query&start=0&count=30&infinite=1&maxprice=free&specials=1&cc=$cc&l=$lang"))
        val rows = json.optString("results_html").split("<a href=").filter { it.contains("search_result_row") }
        return rows.mapNotNull { parseSearchRow(it) }
    }

    /** The same game's price in other Steam regions. */
    suspend fun regionPrices(appId: Int): List<RegionPrice> = coroutineScope {
        val regions = listOf(
            "am" to "Армения", "us" to "США", "ru" to "Россия", "kz" to "Казахстан", "tr" to "Турция",
            "ar" to "Аргентина", "ua" to "Украина", "de" to "Германия", "pl" to "Польша", "gb" to "Великобритания",
            "br" to "Бразилия", "in" to "Индия", "jp" to "Япония",
        )
        regions.map { (code, title) ->
            async {
                runCatching {
                    val o = JSONObject(get("$STORE/api/appdetails?appids=$appId&cc=$code&filters=price_overview"))
                    val p = o.optJSONObject(appId.toString())?.optJSONObject("data")?.optJSONObject("price_overview")
                    RegionPrice(title, p?.optString("final_formatted"), p?.optInt("discount_percent") ?: 0)
                }.getOrElse { RegionPrice(title, null, 0) }
            }
        }.awaitAll()
    }

    suspend fun badges(steamId: String, key: String): BadgeInfo {
        val r = JSONObject(get("$API/IPlayerService/GetBadges/v1/?key=$key&steamid=$steamId")).optJSONObject("response")
            ?: throw IOException("Значки скрыты")
        val list = r.optJSONArray("badges").objects()
        return BadgeInfo(
            level = r.optInt("player_level"),
            xp = r.optInt("player_xp"),
            xpNeeded = r.optInt("player_xp_needed_to_level_up"),
            xpCurrentLevel = r.optInt("player_xp_needed_current_level"),
            badges = list.size,
            gameBadges = list.filter { it.has("appid") }.map { it.optInt("appid") to it.optInt("level") },
        )
    }

    /** What your friends played in the last two weeks. */
    suspend fun friendsActivity(steamId: String, key: String): List<FriendActivity> = coroutineScope {
        val friends = friends(steamId, key).take(60)
        val limiter = kotlinx.coroutines.sync.Semaphore(5)
        friends.map { f ->
            async {
                limiter.acquire()
                try {
                    val o = runCatching {
                        JSONObject(get("$API/IPlayerService/GetRecentlyPlayedGames/v1/?key=$key&steamid=${f.steamId}&count=5"))
                    }.getOrNull()
                    val games = o?.optJSONObject("response")?.optJSONArray("games").objects().map { it.toOwned() }
                    FriendActivity(f, games)
                } finally {
                    limiter.release()
                }
            }
        }.awaitAll().filter { it.games.isNotEmpty() }.sortedByDescending { it.minutes2w }
    }

    /** Games both you and a friend have on your wishlists. */
    suspend fun commonWishlist(me: String, friendId: String): List<Game> {
        val mine = wishlistIds(me).toSet()
        val o = JSONObject(get("$API/IWishlistService/GetWishlist/v1/?steamid=$friendId"))
        val theirs = o.optJSONObject("response")?.optJSONArray("items").objects().map { it.optInt("appid") }
        val both = theirs.filter { it in mine }
        if (both.isEmpty()) return emptyList()
        val items = HashMap<Int, Game>()
        both.chunked(50).forEach { items.putAll(runCatching { storeItems(it) }.getOrDefault(emptyMap())) }
        return both.mapNotNull { items[it] }
    }

    /** News from the games you play most and played recently, newest first. */
    suspend fun myNewsFeed(steamId: String, key: String): List<FeedItem> = coroutineScope {
        val recent = runCatching { recentGames(steamId, key) }.getOrDefault(emptyList())
        val owned = (ownedCache?.values?.toList() ?: runCatching { ownedGames(steamId, key) }.getOrDefault(emptyList()))
            .sortedByDescending { it.lastPlayed }.take(10)
        val games = (recent + owned).distinctBy { it.appId }.take(14)
        val limiter = kotlinx.coroutines.sync.Semaphore(5)
        games.map { g ->
            async {
                limiter.acquire()
                try {
                    runCatching { news(g.appId) }.getOrDefault(emptyList()).take(3).map { FeedItem(g.appId, g.name, it) }
                } finally {
                    limiter.release()
                }
            }
        }.awaitAll().flatten().sortedByDescending { it.news.date }
    }

    /** Your played games ranked by how close they are to 100% achievements. */
    suspend fun hunt(steamId: String, key: String): Pair<List<HuntItem>, Int> = coroutineScope {
        val owned = library(steamId, key).games.filter { it.mine != false && it.minutes >= 30 }
            .sortedByDescending { it.lastPlayed }.take(80)
        val limiter = kotlinx.coroutines.sync.Semaphore(5)
        val items = owned.map { g ->
            async {
                limiter.acquire()
                try {
                    runCatching {
                        val o = JSONObject(get("$API/ISteamUserStats/GetPlayerAchievements/v1/?appid=${g.appId}&key=$key&steamid=$steamId"))
                        val list = o.optJSONObject("playerstats")?.optJSONArray("achievements").objects()
                        if (list.isEmpty()) null
                        else HuntItem(g.appId, g.name, list.count { it.optInt("achieved") == 1 }, list.size, g.minutes)
                    }.getOrNull()
                } finally {
                    limiter.release()
                }
            }
        }.awaitAll().filterNotNull()
        val perfect = items.count { it.achieved == it.total }
        items.filter { it.achieved < it.total && it.achieved > 0 }.sortedByDescending { it.percent } to perfect
    }

    /** A "year in review" built from your library and achievement unlock dates. */
    suspend fun yearRecap(steamId: String, key: String, year: Int): YearRecap = coroutineScope {
        val games = library(steamId, key).games.filter { it.mine != false }
        val start = java.time.LocalDate.of(year, 1, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
        val end = java.time.LocalDate.of(year + 1, 1, 1).atStartOfDay(java.time.ZoneId.systemDefault()).toEpochSecond()
        val played = games.filter { it.lastPlayed in start until end }.sortedByDescending { it.minutes }
        val limiter = kotlinx.coroutines.sync.Semaphore(5)
        val perGame = played.take(30).map { g ->
            async {
                limiter.acquire()
                try {
                    runCatching {
                        val o = JSONObject(get("$API/ISteamUserStats/GetPlayerAchievements/v1/?appid=${g.appId}&key=$key&steamid=$steamId"))
                        val list = o.optJSONObject("playerstats")?.optJSONArray("achievements").objects()
                        val thisYear = list.count { it.optInt("achieved") == 1 && it.optLong("unlocktime") in start until end }
                        val perfect = list.isNotEmpty() && list.all { it.optInt("achieved") == 1 }
                        Triple(g.name, thisYear, perfect)
                    }.getOrNull()
                } finally {
                    limiter.release()
                }
            }
        }.awaitAll().filterNotNull()
        YearRecap(
            year = year,
            playedGames = played,
            achievements = perGame.sumOf { it.second },
            achievementsByGame = perGame.filter { it.second > 0 }.sortedByDescending { it.second }.take(5).map { it.first to it.second },
            perfectGames = perGame.count { it.third },
            totalMinutes = played.sumOf { it.minutes },
        )
    }

    // -------------------------------------------------------------- friends

    suspend fun summaries(ids: List<String>, key: String): List<Friend> = ids.chunked(100).flatMap { chunk ->
        val o = JSONObject(get("$API/ISteamUser/GetPlayerSummaries/v2/?key=$key&steamids=${chunk.joinToString(",")}"))
        o.optJSONObject("response")?.optJSONArray("players").objects().map { p ->
            Friend(
                steamId = p.optString("steamid"),
                name = p.optString("personaname"),
                avatar = p.optString("avatarfull"),
                state = p.optInt("personastate"),
                game = p.optString("gameextrainfo").takeIf { it.isNotBlank() },
                gameId = p.optString("gameid").toIntOrNull(),
                lastLogoff = p.optLong("lastlogoff"),
            )
        }
    }

    suspend fun friends(steamId: String, key: String): List<Friend> {
        val o = JSONObject(get("$API/ISteamUser/GetFriendList/v1/?key=$key&steamid=$steamId&relationship=friend"))
        val ids = o.optJSONObject("friendslist")?.optJSONArray("friends").objects().map { it.optString("steamid") }
        if (ids.isEmpty()) return emptyList()
        return summaries(ids, key).sortedWith(
            compareByDescending<Friend> { it.game != null }.thenByDescending { it.online }.thenBy { it.name.lowercase() },
        )
    }

    suspend fun friendCompare(me: String, friendId: String, key: String): FriendCompare = coroutineScope {
        val friend = async { summaries(listOf(friendId), key).firstOrNull() }
        val mine = async { ownedCache?.values?.toList() ?: ownedGames(me, key) }
        val theirs = async { runCatching { ownedRaw(friendId, key) }.getOrNull() }
        val f = friend.await() ?: throw IOException("Профиль друга не найден")
        val my = mine.await()
        val their = theirs.await()
        if (their == null || their.isEmpty()) {
            return@coroutineScope FriendCompare(f, emptyList(), my.size, 0, 0, theirsPrivate = true)
        }
        val theirMap = their.associateBy { it.appId }
        val common = my.mapNotNull { g ->
            theirMap[g.appId]?.let { t -> CommonGame(g.appId, g.name.ifBlank { t.name }, g.minutes, t.minutes) }
        }.sortedByDescending { it.myMinutes + it.theirMinutes }
        FriendCompare(
            friend = f,
            common = common,
            onlyMine = my.size - common.size,
            onlyTheirs = their.size - common.size,
            theirTotalMinutes = their.sumOf { it.minutes },
            theirsPrivate = false,
        )
    }

    /** Your achievements in a game side by side with a friend's. */
    suspend fun compareAchievements(me: String, friendId: String, key: String, appId: Int): List<AchievementPair> = coroutineScope {
        val mine = async { achievements(me, key, appId) }
        val theirs = async {
            runCatching {
                val o = JSONObject(get("$API/ISteamUserStats/GetPlayerAchievements/v1/?appid=$appId&key=$key&steamid=$friendId"))
                o.optJSONObject("playerstats")?.optJSONArray("achievements").objects()
                    .associate { it.optString("apiname") to (it.optInt("achieved") == 1) }
            }.getOrNull()
        }
        val t = theirs.await()
        mine.await().map { AchievementPair(it, t?.get(it.apiName)) }
    }

    // ---------------------------------------------------------------- stats

    suspend fun libStats(steamId: String, key: String): LibStats = coroutineScope {
        val games = library(steamId, key).games.filter { it.mine != false }
        val top = games.sortedByDescending { it.minutes }.take(10)
        val limiter = kotlinx.coroutines.sync.Semaphore(4)
        val value = async {
            runCatching {
                val prices = prices(games.map { it.appId })
                val currency = prices.values.firstNotNullOfOrNull { it.currency }
                val sum = prices.values.sumOf { it.cents ?: 0 }
                if (currency == null || sum == 0) null else formatCents(sum, currency)
            }.getOrNull()
        }
        val genres = async {
            val totals = HashMap<String, Int>()
            games.filter { it.minutes > 0 }.sortedByDescending { it.minutes }.take(15).map { g ->
                async {
                    limiter.acquire()
                    try {
                        runCatching { details(g.appId).genres }.getOrDefault(emptyList()) to g.minutes
                    } finally {
                        limiter.release()
                    }
                }
            }.awaitAll().forEach { (gs, minutes) -> gs.forEach { totals[it] = (totals[it] ?: 0) + minutes } }
            totals.entries.sortedByDescending { it.value }.take(6).map { it.key to it.value }
        }
        val rare = async {
            top.take(8).map { g ->
                async {
                    limiter.acquire()
                    try {
                        runCatching { achievements(steamId, key, g.appId) }.getOrDefault(emptyList())
                            .filter { it.achieved && it.globalPercent != null }
                            .map { g.name to it }
                    } finally {
                        limiter.release()
                    }
                }
            }.awaitAll().flatten().sortedBy { it.second.globalPercent ?: 100f }.take(8)
        }
        LibStats(
            totalMinutes = games.sumOf { it.minutes },
            games = games.size,
            played = games.count { it.minutes > 0 },
            unplayed = games.count { it.minutes == 0 },
            top = top,
            value = value.await(),
            genres = genres.await(),
            rare = rare.await(),
        )
    }

    /** Cached owned games, so other screens can show hours without another request. */
    fun ownedGame(appId: Int): OwnedGame? = ownedCache?.get(appId)

    suspend fun recentGames(steamId: String, key: String): List<OwnedGame> {
        val o = JSONObject(get("$API/IPlayerService/GetRecentlyPlayedGames/v1/?key=$key&steamid=$steamId&count=12"))
        return withPortraits(o.optJSONObject("response")?.optJSONArray("games").objects().map { it.toOwned() })
    }

    suspend fun level(steamId: String, key: String): Int? {
        val o = JSONObject(get("$API/IPlayerService/GetSteamLevel/v1/?key=$key&steamid=$steamId"))
        return o.optJSONObject("response")?.optInt("player_level", -1)?.takeIf { it >= 0 }
    }

    suspend fun profileBundle(steamId: String, key: String): ProfileBundle = coroutineScope {
        val profile = async { profile(steamId) }
        if (key.isBlank()) return@coroutineScope ProfileBundle(profile.await(), null, null, null, null)
        val level = async { runCatching { level(steamId, key) } }
        val owned = async { runCatching { library(steamId, key).games.filter { it.mine != false } } }
        val recent = async { runCatching { recentGames(steamId, key) } }
        val ownedResult = owned.await()
        val keyError = ownedResult.exceptionOrNull()?.let {
            if (it is AuthException) "Ключ API не подошёл. Проверь его в настройках." else "Не удалось загрузить библиотеку"
        }
        ProfileBundle(
            profile = profile.await(),
            level = level.await().getOrNull(),
            owned = ownedResult.getOrNull(),
            recent = recent.await().getOrNull(),
            keyError = keyError,
        )
    }

    private fun JSONObject.toOwned() = OwnedGame(
        appId = optInt("appid"),
        name = optString("name"),
        minutes = optInt("playtime_forever"),
        minutes2w = optInt("playtime_2weeks"),
        lastPlayed = optLong("rtime_last_played"),
    )

    class AuthException : IOException("Нет доступа: проверь API ключ")

    companion object {
        private const val STORE = "https://store.steampowered.com"
        private const val API = "https://api.steampowered.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

        fun formatCents(cents: Int, currency: String): String {
            if (cents == 0) return "Бесплатно"
            val locale = if (currency == "USD" || currency == "GBP") Locale.US else Locale("ru", "RU")
            val nf = NumberFormat.getCurrencyInstance(locale)
            runCatching { nf.currency = Currency.getInstance(currency) }
            return nf.format(cents / 100.0)
        }

        /** Parses JSON even with a BOM or junk before the first brace. */
        fun lenientJson(body: String): JSONObject? {
            val start = body.indexOf('{')
            if (start < 0) return null
            return runCatching { JSONObject(body.substring(start)) }.getOrNull()
        }

        fun groupNumber(n: Int): String = String.format(Locale.US, "%,d", n).replace(",", " ")

        fun decode(s: String): String =
            if (s.contains('&')) HtmlCompat.fromHtml(s, HtmlCompat.FROM_HTML_MODE_LEGACY).toString() else s

        fun htmlToText(html: String): String =
            HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
                .replace("￼", "")
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()

        private fun xmlTag(xml: String, tag: String): String? {
            val m = Regex("<$tag>(?:<!\\[CDATA\\[)?(.*?)(?:]]>)?</$tag>", RegexOption.DOT_MATCHES_ALL).find(xml)
            return m?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
        }

        fun scoreWord(positive: Int, total: Int): String {
            if (total == 0) return "Нет отзывов"
            val pct = positive * 100 / total
            return when {
                pct >= 95 && total >= 500 -> "Крайне положительные"
                pct >= 80 && total >= 50 -> "Очень положительные"
                pct >= 80 -> "Положительные"
                pct >= 70 -> "В основном положительные"
                pct >= 40 -> "Смешанные"
                pct >= 20 -> "В основном отрицательные"
                total >= 500 -> "Крайне отрицательные"
                total >= 50 -> "Очень отрицательные"
                else -> "Отрицательные"
            }
        }

        private fun reviewWord(desc: String): String = when (desc) {
            "Overwhelmingly Positive" -> "Крайне положительные"
            "Very Positive" -> "Очень положительные"
            "Positive" -> "Положительные"
            "Mostly Positive" -> "В основном положительные"
            "Mixed" -> "Смешанные"
            "Mostly Negative" -> "В основном отрицательные"
            "Negative" -> "Отрицательные"
            "Very Negative" -> "Очень отрицательные"
            "Overwhelmingly Negative" -> "Крайне отрицательные"
            "No user reviews" -> "Нет отзывов"
            else -> desc.ifBlank { "Нет отзывов" }
        }
    }
}

internal fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}

internal fun JSONArray?.strings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
}
