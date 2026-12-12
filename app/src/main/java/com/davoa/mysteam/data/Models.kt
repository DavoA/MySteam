package com.davoa.mysteam.data

/** Image URLs on Steam's CDN, built from the app id. */
object Img {
    private const val CDN = "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps"
    private const val OLD = "https://cdn.akamai.steamstatic.com/steam/apps"

    fun header(id: Int) = "$CDN/$id/header.jpg"
    fun headerOld(id: Int) = "$OLD/$id/header.jpg"
    fun capsule(id: Int) = "$CDN/$id/capsule_616x353.jpg"
    fun portrait(id: Int) = "$CDN/$id/library_600x900.jpg"
    fun hero(id: Int) = "$CDN/$id/library_hero.jpg"
    fun defaults(id: Int) = listOf(header(id), headerOld(id))
}

/** A game as shown in lists and cards. */
data class Game(
    val appId: Int,
    val name: String,
    /** Candidate images, best first; the UI falls back to the next one if a URL fails. */
    val images: List<String>,
    val discount: Int = 0,
    val finalPrice: String? = null,
    val originalPrice: String? = null,
    val priceCents: Int? = null,
    val isFree: Boolean = false,
    /** Small extra line under the price, e.g. peak players. */
    val badge: String? = null,
    /** Share of positive reviews, when known. */
    val rating: Int? = null,
) {
    val heroImages: List<String> get() = listOf(Img.capsule(appId)) + images
}

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Error(val message: String) : Load<Nothing>
    data class Ready<T>(val data: T) : Load<T>
}

data class Featured(
    val specials: List<Game>,
    val topSellers: List<Game>,
    val newReleases: List<Game>,
    val comingSoon: List<Game>,
)

data class StoreData(
    val featured: Featured,
    val cheap: List<Game>,
    val mostPlayed: List<Game> = emptyList(),
    val wishSale: List<Game> = emptyList(),
    val freeNow: List<Game> = emptyList(),
)

data class DealsPage(val items: List<Game>, val raw: Int, val total: Int)

data class Screenshot(val thumb: String, val full: String)

data class GameDetails(
    val appId: Int,
    val name: String,
    val header: String?,
    val background: String?,
    val shortDescription: String,
    val aboutHtml: String,
    val developers: List<String>,
    val publishers: List<String>,
    val releaseDate: String,
    val comingSoon: Boolean,
    val genres: List<String>,
    val categories: List<String>,
    val screenshots: List<Screenshot>,
    val isFree: Boolean,
    val finalPrice: String?,
    val originalPrice: String?,
    val discount: Int,
    val metacritic: Int?,
    val recommendations: Int?,
    val platforms: List<String>,
    val languagesHtml: String,
    val reqMin: String?,
    val reqRec: String?,
    val website: String?,
    val requiredAge: Int,
    val dlc: List<Int> = emptyList(),
    val achievementsTotal: Int = 0,
    val achievementIcons: List<String> = emptyList(),
    val movies: List<Movie> = emptyList(),
    val priceCents: Int? = null,
    val currency: String? = null,
)

data class Movie(val name: String, val thumb: String, val url: String?)

data class NewsItem(val title: String, val url: String, val date: Long, val text: String, val feed: String)

data class ReviewsPage(val summary: ReviewsInfo?, val reviews: List<Review>, val cursor: String?)

data class MyStats(val minutes: Int, val achieved: Int?, val total: Int?)

/** Real image URLs for an app, taken from Steam's asset list (handles hashed file names). */
data class Assets(val header: String?, val portrait: String?, val capsule: String?, val hero: String?)

data class Review(
    val id: String,
    val text: String,
    val positive: Boolean,
    val hours: Int,
    val votesUp: Int,
    val timestamp: Long,
    val dateText: String? = null,
)

data class ReviewsInfo(
    val description: String,
    val positive: Int,
    val total: Int,
    val reviews: List<Review>,
) {
    val percent: Int get() = if (total == 0) 0 else (positive * 100f / total).toInt()
}

data class Profile(
    val steamId: String,
    val name: String,
    val avatar: String,
    val state: String,
    val stateMessage: String,
    val location: String,
    val realName: String,
    val memberSince: String,
    val summary: String,
)

data class OwnedGame(
    val appId: Int,
    val name: String,
    val minutes: Int,
    val minutes2w: Int,
    val lastPlayed: Long,
    val portraitUrls: List<String> = listOf(Img.portrait(appId), Img.header(appId)),
    /** true = bought by you, false = shared by your Steam Family, null = unknown. */
    val mine: Boolean? = null,
)

data class Library(val games: List<OwnedGame>, val familyKnown: Boolean, val inFamily: Boolean)

data class ProfileBundle(
    val profile: Profile,
    val level: Int?,
    val owned: List<OwnedGame>?,
    val recent: List<OwnedGame>?,
    val keyError: String?,
)

data class PriceInfo(
    val discount: Int,
    val final: String?,
    val original: String?,
    val cents: Int?,
    val free: Boolean,
    val currency: String? = null,
)

/** Store regions offered in settings. `steps` are the price caps for the cheap-deals filter. */
data class Region(
    val code: String,
    val title: String,
    val symbol: String,
    val steps: List<Int>,
    val symbolAfter: Boolean = false,
) {
    fun money(v: Int) = if (symbolAfter) "$v $symbol" else "$symbol$v"
}

val REGIONS = listOf(
    Region("am", "Армения (USD)", "$", listOf(5, 10, 20, 30)),
    Region("us", "США", "$", listOf(5, 10, 20, 30)),
    Region("ru", "Россия", "₽", listOf(150, 300, 600, 1000), symbolAfter = true),
    Region("kz", "Казахстан", "₸", listOf(1000, 2500, 5000, 8000), symbolAfter = true),
    Region("de", "Европа (EUR)", "€", listOf(5, 10, 20, 30), symbolAfter = true),
    Region("gb", "Великобритания", "£", listOf(5, 10, 20, 30)),
)

fun regionOf(code: String): Region = REGIONS.firstOrNull { it.code == code } ?: REGIONS[0]

data class Achievement(
    val apiName: String,
    val name: String,
    val description: String,
    val icon: String,
    val iconGray: String,
    val achieved: Boolean,
    val unlockTime: Long,
    val globalPercent: Float?,
)

data class Friend(
    val steamId: String,
    val name: String,
    val avatar: String,
    /** 0 offline, 1 online, 2 busy, 3 away, 4 snooze, 5 trade, 6 play */
    val state: Int,
    val game: String?,
    val gameId: Int?,
    val lastLogoff: Long,
) {
    val online: Boolean get() = state != 0
}

data class CommonGame(val appId: Int, val name: String, val myMinutes: Int, val theirMinutes: Int)

data class FriendCompare(
    val friend: Friend,
    val common: List<CommonGame>,
    val onlyMine: Int,
    val onlyTheirs: Int,
    val theirTotalMinutes: Int,
    val theirsPrivate: Boolean,
)

data class AchievementPair(val achievement: Achievement, val theirs: Boolean?)

data class LibStats(
    val totalMinutes: Int,
    val games: Int,
    val played: Int,
    val unplayed: Int,
    val top: List<OwnedGame>,
    val value: String?,
    val genres: List<Pair<String, Int>>,
    val rare: List<Pair<String, Achievement>>,
)

data class RegionPrice(val title: String, val price: String?, val discount: Int)

data class BadgeInfo(
    val level: Int,
    val xp: Int,
    val xpNeeded: Int,
    val xpCurrentLevel: Int,
    val badges: Int,
    val gameBadges: List<Pair<Int, Int>>,
)

data class FriendActivity(val friend: Friend, val games: List<OwnedGame>) {
    val minutes2w: Int get() = games.sumOf { it.minutes2w }
}

data class FeedItem(val appId: Int, val game: String, val news: NewsItem)

data class HuntItem(val appId: Int, val name: String, val achieved: Int, val total: Int, val minutes: Int) {
    val percent: Int get() = if (total == 0) 0 else achieved * 100 / total
}

data class YearRecap(
    val year: Int,
    val playedGames: List<OwnedGame>,
    val achievements: Int,
    val achievementsByGame: List<Pair<String, Int>>,
    val perfectGames: Int,
    val totalMinutes: Int,
)

data class Guide(val title: String, val description: String, val image: String?, val url: String)
