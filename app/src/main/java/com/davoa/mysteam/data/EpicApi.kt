package com.davoa.mysteam.data

import android.content.Context
import com.davoa.mysteam.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

data class EpicGame(
    val id: String,
    val title: String,
    val description: String,
    val image: String?,
    val tallImage: String?,
    val originalPrice: String?,
    val link: String?,
    val start: Instant?,
    val end: Instant?,
    val seller: String?,
    val mystery: Boolean = false,
)

data class EpicNow(val current: List<EpicGame>, val upcoming: List<EpicGame>)

data class EpicHistoryItem(
    val id: String,
    val title: String,
    val image: String?,
    val link: String?,
    val firstFree: Instant?,
    val lastFree: Instant?,
    val price: Double?,
    val currency: String?,
    val seller: String?,
    val description: String,
    val times: Int,
)

data class EpicHistory(val games: List<EpicHistoryItem>, val totalValue: Double?, val currency: String?)

/**
 * Epic Games Store free games: the official promotions feed for "now" and "next",
 * plus a fan-made public archive (evenwebb/epic-free-games-scraper) for the full history.
 */
class EpicApi(context: Context, private val prefs: Prefs) {
    private val client = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "epic"), 20L * 1024 * 1024))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            val r = chain.proceed(chain.request())
            if (r.isSuccessful) r.newBuilder().removeHeader("Pragma").header("Cache-Control", "public, max-age=300").build() else r
        }
        .build()

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "MySteam/1.0 (Android)").build()
        val response = try {
            client.newCall(request).execute()
        } catch (e: IOException) {
            val cached = client.newCall(
                request.newBuilder().cacheControl(CacheControl.Builder().onlyIfCached().maxStale(30, TimeUnit.DAYS).build()).build(),
            ).execute()
            if (cached.code == 504) {
                cached.close()
                throw e
            }
            cached
        }
        response.use { r ->
            if (!r.isSuccessful) {
                AppLog.warn("Epic HTTP ${r.code}", url.take(120))
                throw IOException("Epic ответил ошибкой ${r.code}")
            }
            r.body?.string() ?: throw IOException("Пустой ответ")
        }
    }

    private fun instant(s: String?): Instant? = s?.takeIf { it.isNotBlank() && it != "null" }?.let { runCatching { Instant.parse(it) }.getOrNull() }

    suspend fun now(): EpicNow {
        val country = prefs.region.value.uppercase().let { if (it == "EU" || it.length != 2) "US" else it }
        val locale = if (prefs.language.value == "russian") "ru" else "en-US"
        val json = JSONObject(
            get("https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions?locale=$locale&country=$country&allowCountries=$country"),
        )
        val elements = json.optJSONObject("data")?.optJSONObject("Catalog")?.optJSONObject("searchStore")?.optJSONArray("elements")
        val current = ArrayList<EpicGame>()
        val upcoming = ArrayList<EpicGame>()
        val nowTime = Instant.now()
        for (e in elements.objects()) {
            val promos = e.optJSONObject("promotions") ?: continue
            val active = firstFreeOffer(promos.optJSONArray("promotionalOffers"))
            val next = firstFreeOffer(promos.optJSONArray("upcomingPromotionalOffers"))
            val game = { offer: JSONObject -> toGame(e, offer) }
            if (active != null) {
                val g = game(active)
                if ((g.end == null || g.end.isAfter(nowTime)) && (g.start == null || !g.start.isAfter(nowTime))) current += g
            } else if (next != null) {
                upcoming += game(next)
            }
        }
        val result = EpicNow(current.sortedBy { it.end }, upcoming.sortedBy { it.start })
        Graph.local.recordEpic(result.current + result.upcoming)
        return result
    }

    /** First offer that makes the game free (discount to 0%). */
    private fun firstFreeOffer(groups: JSONArray?): JSONObject? {
        for (g in groups.objects()) {
            for (o in g.optJSONArray("promotionalOffers").objects()) {
                val pct = o.optJSONObject("discountSetting")?.optInt("discountPercentage", -1) ?: -1
                if (pct == 0) return o
            }
        }
        return null
    }

    private fun toGame(e: JSONObject, offer: JSONObject): EpicGame {
        val images = e.optJSONArray("keyImages").objects()
        fun img(vararg types: String) = types.firstNotNullOfOrNull { t ->
            images.firstOrNull { it.optString("type") == t }?.optString("url")?.takeIf { it.isNotBlank() }
        }
        val slug = sequenceOf(
            e.optString("productSlug"),
            e.optJSONObject("catalogNs")?.optJSONArray("mappings").objects().firstOrNull()?.optString("pageSlug"),
            e.optJSONArray("offerMappings").objects().firstOrNull()?.optString("pageSlug"),
            e.optString("urlSlug"),
        ).firstOrNull { !it.isNullOrBlank() && it != "[]" && it != "null" }
        val title = e.optString("title")
        val lang = if (prefs.language.value == "russian") "ru" else "en-US"
        return EpicGame(
            id = e.optString("id").ifBlank { title },
            title = title,
            description = e.optString("description"),
            image = img("OfferImageWide", "DieselStoreFrontWide", "Thumbnail", "featuredMedia", "OfferImageTall"),
            tallImage = img("OfferImageTall", "DieselStoreFrontTall", "Thumbnail"),
            originalPrice = e.optJSONObject("price")?.optJSONObject("totalPrice")?.optJSONObject("fmtPrice")
                ?.optString("originalPrice")?.takeIf { it.isNotBlank() && it != "0" },
            link = slug?.let { "https://store.epicgames.com/$lang/p/$it" } ?: "https://store.epicgames.com/$lang/free-games",
            start = instant(offer.optString("startDate")),
            end = instant(offer.optString("endDate")),
            seller = e.optJSONObject("seller")?.optString("name")?.takeIf { it.isNotBlank() },
            mystery = title.contains("Mystery", ignoreCase = true) || slug == null && title.isBlank(),
        )
    }

    /** Every game Epic has given away since December 2018, from the public archive. */
    suspend fun history(): EpicHistory {
        val base = "https://evenwebb.github.io/epic-free-games-scraper/"
        val json = JSONObject(get(base + "data/games.json"))
        val stats = json.optJSONObject("statistics")
        val all = json.optJSONArray("allGames").objects().map { g ->
            EpicHistoryItem(
                id = g.optString("epicId").ifBlank { g.optString("name") },
                title = g.optString("name"),
                image = g.optString("image").takeIf { it.isNotBlank() && it != "null" }?.let { if (it.startsWith("http")) it else base + it },
                link = g.optString("link").takeIf { it.startsWith("http") },
                firstFree = instant(g.optString("firstFreeDate")),
                lastFree = instant(g.optString("lastFreeDate")),
                price = if (g.isNull("originalPrice")) null else g.optDouble("originalPrice"),
                currency = g.optString("currency").takeIf { it.isNotBlank() && it != "null" },
                seller = g.optString("sellerName").takeIf { it.isNotBlank() && it != "null" },
                description = g.optString("description").takeIf { it != "null" }.orEmpty(),
                times = g.optInt("freeCount", 1),
            )
        }
        // Add anything the app has seen itself but the archive doesn't have yet
        val known = all.map { it.title.lowercase() }.toHashSet()
        val local = Graph.local.epicSeen().filter { it.title.lowercase() !in known }
        val merged = (all + local).sortedByDescending { it.firstFree ?: Instant.EPOCH }
        return EpicHistory(
            games = merged,
            totalValue = stats?.optDouble("totalValue")?.takeIf { !it.isNaN() },
            currency = stats?.optString("currency")?.takeIf { it.isNotBlank() },
        )
    }
}
