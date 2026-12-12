package com.davoa.mysteam.data

import android.content.Context
import android.net.Uri
import androidx.core.text.HtmlCompat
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
        .cache(Cache(File(context.cacheDir, "http"), 30L * 1024 * 1024))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val detailsCache = ConcurrentHashMap<String, GameDetails>()

    private val cc: String get() = prefs.region.value
    private val lang: String get() = prefs.language.value

    fun cachedDetails(appId: Int): GameDetails? = detailsCache["$appId-$cc-$lang"]

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header(
                "Accept-Language",
                if (lang == "russian") "ru-RU,ru;q=0.9,en;q=0.7" else "en-US,en;q=0.9",
            )
            .header("Cookie", "birthtime=568022401; lastagecheckage=1-0-1988; wants_mature_content=1")
            .build()
        client.newCall(request).execute().use { response ->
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
    suspend fun deals(maxPrice: Int?, start: Int, sort: String): DealsPage {
        val url = buildString {
            append("$STORE/search/results/?query&start=$start&count=50&specials=1&infinite=1")
            append("&cc=$cc&l=$lang&sort_by=$sort")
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
        return Game(
            appId = id,
            name = decode(title),
            images = Img.defaults(id) + listOfNotNull(img),
            discount = discount,
            finalPrice = final?.let { decode(it) },
            originalPrice = if (discount > 0) original?.let { decode(it) } else null,
            priceCents = finalCents,
            isFree = finalCents == 0,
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
        )
        detailsCache[key] = result
        return result
    }

    suspend fun reviews(appId: Int): ReviewsInfo {
        val o = JSONObject(
            get("$STORE/appreviews/$appId?json=1&language=all&purchase_type=all&num_per_page=12&filter=all"),
        )
        val s = o.optJSONObject("query_summary")
        val pos = s?.optInt("total_positive") ?: 0
        val neg = s?.optInt("total_negative") ?: 0
        val list = o.optJSONArray("reviews").objects().map { r ->
            Review(
                text = r.optString("review").trim(),
                positive = r.optBoolean("voted_up"),
                hours = (r.optJSONObject("author")?.optInt("playtime_forever") ?: 0) / 60,
                votesUp = r.optInt("votes_up"),
                timestamp = r.optLong("timestamp_created"),
            )
        }.filter { it.text.isNotBlank() }
        return ReviewsInfo(reviewWord(s?.optString("review_score_desc").orEmpty()), pos, pos + neg, list)
    }

    suspend fun players(appId: Int): Int? {
        val o = JSONObject(get("$API/ISteamUserStats/GetNumberOfCurrentPlayers/v1/?appid=$appId"))
        return o.optJSONObject("response")?.optInt("player_count")?.takeIf { it > 0 }
    }

    // ------------------------------------------------------------- wishlist

    private suspend fun wishlistIds(steamId: String): List<Int> {
        val o = JSONObject(get("$API/IWishlistService/GetWishlist/v1/?steamid=$steamId"))
        return o.optJSONObject("response")?.optJSONArray("items").objects()
            .sortedBy { it.optInt("priority", Int.MAX_VALUE) }
            .map { it.optInt("appid") }
            .filter { it != 0 }
    }

    /** Names, images and prices for many apps in one call. */
    private suspend fun storeItems(ids: List<Int>): Map<Int, Game> {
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
        val out = HashMap<Int, Game>()
        for (item in o.optJSONObject("response")?.optJSONArray("store_items").objects()) {
            val id = item.optInt("appid", item.optInt("id"))
            val name = item.optString("name")
            if (id == 0 || name.isBlank()) continue
            val assets = item.optJSONObject("assets")
            val format = assets?.optString("asset_url_format").orEmpty()
            val header = assets?.optString("header").orEmpty()
            val assetHeader = if (format.isNotBlank() && header.isNotBlank()) {
                "https://shared.akamai.steamstatic.com/store_item_assets/" + format.replace("\${FILENAME}", header)
            } else null
            val bpo = item.optJSONObject("best_purchase_option")
            val discount = bpo?.optInt("discount_pct") ?: 0
            val cents = bpo?.optString("final_price_in_cents")?.toIntOrNull()
            out[id] = Game(
                appId = id,
                name = name,
                images = listOfNotNull(assetHeader) + Img.defaults(id),
                discount = discount,
                finalPrice = bpo?.optString("formatted_final_price")?.takeIf { it.isNotBlank() },
                originalPrice = if (discount > 0) bpo?.optString("formatted_original_price")?.takeIf { it.isNotBlank() } else null,
                priceCents = cents,
                isFree = item.optBoolean("is_free") || cents == 0,
            )
        }
        return out
    }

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

    suspend fun ownedGames(steamId: String, key: String): List<OwnedGame> {
        val o = JSONObject(
            get(
                "$API/IPlayerService/GetOwnedGames/v1/?key=$key&steamid=$steamId" +
                    "&include_appinfo=1&include_played_free_games=1&format=json",
            ),
        )
        return o.optJSONObject("response")?.optJSONArray("games").objects().map { it.toOwned() }
    }

    suspend fun recentGames(steamId: String, key: String): List<OwnedGame> {
        val o = JSONObject(get("$API/IPlayerService/GetRecentlyPlayedGames/v1/?key=$key&steamid=$steamId&count=12"))
        return o.optJSONObject("response")?.optJSONArray("games").objects().map { it.toOwned() }
    }

    suspend fun level(steamId: String, key: String): Int? {
        val o = JSONObject(get("$API/IPlayerService/GetSteamLevel/v1/?key=$key&steamid=$steamId"))
        return o.optJSONObject("response")?.optInt("player_level", -1)?.takeIf { it >= 0 }
    }

    suspend fun profileBundle(steamId: String, key: String): ProfileBundle = coroutineScope {
        val profile = async { profile(steamId) }
        if (key.isBlank()) return@coroutineScope ProfileBundle(profile.await(), null, null, null, null)
        val level = async { runCatching { level(steamId, key) } }
        val owned = async { runCatching { ownedGames(steamId, key) } }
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
