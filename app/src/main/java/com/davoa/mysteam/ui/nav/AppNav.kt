@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.davoa.mysteam.ui.nav

import android.app.Activity
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.davoa.mysteam.ui.common.LocalNavAnimScope
import com.davoa.mysteam.ui.common.LocalSharedScope
import com.davoa.mysteam.ui.common.bounceClick
import com.davoa.mysteam.ui.extra.CalendarScreen
import com.davoa.mysteam.ui.more.*
import com.davoa.mysteam.ui.extra.CompareAchievementsScreen
import com.davoa.mysteam.ui.extra.FriendScreen
import com.davoa.mysteam.ui.extra.FriendsScreen
import com.davoa.mysteam.ui.extra.PickGameScreen
import com.davoa.mysteam.ui.extra.StatsScreen
import com.davoa.mysteam.ui.game.AchievementsScreen
import com.davoa.mysteam.ui.game.GameScreen
import com.davoa.mysteam.ui.game.PlayerScreen
import com.davoa.mysteam.ui.game.ViewerScreen
import com.davoa.mysteam.ui.profile.LibraryScreen
import com.davoa.mysteam.ui.profile.LoginScreen
import com.davoa.mysteam.ui.profile.ProfileScreen
import com.davoa.mysteam.ui.search.SearchScreen
import com.davoa.mysteam.ui.settings.SettingsScreen
import com.davoa.mysteam.ui.store.DealsScreen
import com.davoa.mysteam.ui.store.StoreScreen
import com.davoa.mysteam.ui.theme.palette
import com.davoa.mysteam.ui.wishlist.WishlistScreen

object Routes {
    const val STORE = "store"
    const val SEARCH = "search"
    const val WISHLIST = "wishlist"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
    const val DEALS = "deals"
    const val LOGIN = "login"
    const val LIBRARY = "library"
    const val GAME = "game/{appId}?tag={tag}&img={img}"
    const val VIEWER = "viewer/{appId}/{index}"
    const val PLAYER = "player?url={url}&title={title}"
    const val ACHIEVEMENTS = "achievements/{appId}"
    const val CALENDAR = "calendar"
    const val PICK = "pick"
    const val STATS = "stats"
    const val FRIENDS = "friends"
    const val FRIEND = "friend/{friendId}"
    const val COMPARE = "compare/{friendId}/{appId}"
    const val YEAR = "year"
    const val LOG = "log"
    const val EPIC = "epic"
    const val EPIC_HISTORY = "epic_history"
    const val WELCOME = "welcome"
    const val BACKLOG = "backlog"
    const val SHELVES = "shelves"
    const val SHELF = "shelf/{shelfId}"
    const val HUNT = "hunt"
    const val BADGES = "badges"
    const val ACTIVITY = "activity"
    const val FEED = "feed"
    const val COMPARE_GAMES = "comparegames?first={first}"

    fun game(appId: Int, tag: String, img: String?) =
        "game/$appId?tag=${Uri.encode(tag)}&img=${Uri.encode(img.orEmpty())}"

    fun viewer(appId: Int, index: Int) = "viewer/$appId/$index"

    fun player(url: String, title: String) = "player?url=${Uri.encode(url)}&title=${Uri.encode(title)}"

    fun achievements(appId: Int) = "achievements/$appId"

    fun friend(id: String) = "friend/$id"

    fun shelf(id: Long) = "shelf/$id"

    fun compareGames(first: Int = 0) = "comparegames?first=$first"

    fun compareAchievements(friendId: String, appId: Int) = "compare/$friendId/$appId"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.STORE, "Магазин", Icons.Rounded.Storefront),
    Tab(Routes.SEARCH, "Поиск", Icons.Rounded.Search),
    Tab(Routes.WISHLIST, "Вишлист", Icons.Rounded.Favorite),
    Tab(Routes.EPIC, "Epic", Icons.Rounded.Redeem),
    Tab(Routes.PROFILE, "Профиль", Icons.Rounded.Person),
)
private val TAB_ROUTES = TABS.map { it.route }.toSet()

private fun NavBackStackEntry.isTab() = destination.route in TAB_ROUTES

/** Switch tabs like a real app: one copy of each tab, state kept, back goes to the store. */
fun NavController.openTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun NavScope(scope: AnimatedVisibilityScope, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimScope provides scope, content = content)
}

@Composable
fun AppRoot(shortcut: String? = null, onShortcutHandled: () -> Unit = {}) {
    val nav = rememberNavController()
    LaunchedEffect(shortcut) {
        when (shortcut) {
            "search" -> nav.openTab(Routes.SEARCH)
            "wishlist" -> nav.openTab(Routes.WISHLIST)
            "deals" -> nav.navigate(Routes.DEALS) { launchSingleTop = true }
        }
        if (shortcut != null) onShortcutHandled()
    }
    // First launch: show the welcome flow once
    LaunchedEffect(Unit) {
        val prefs = com.davoa.mysteam.Graph.prefs
        val alreadySetUp = prefs.steamId.value != null && prefs.apiKey.value.isNotBlank()
        if (alreadySetUp) prefs.setOnboarded()
        if (!prefs.onboarded.value) nav.navigate(Routes.WELCOME)
    }
    // Launcher icon follows the theme (if turned on in settings)
    val iconContext = LocalContext.current
    val themeId by com.davoa.mysteam.Graph.prefs.theme.collectAsState()
    val iconFollows by com.davoa.mysteam.Graph.prefs.iconFollows.collectAsState()
    LaunchedEffect(themeId, iconFollows) {
        val alias = if (iconFollows) com.davoa.mysteam.fx.IconSwitcher.aliasFor(themeId) else "Default"
        com.davoa.mysteam.fx.IconSwitcher.apply(iconContext, alias)
    }
    // Look for a newer release on GitHub every few hours
    LaunchedEffect(Unit) {
        val prefs = com.davoa.mysteam.Graph.prefs
        val now = System.currentTimeMillis()
        if (now - prefs.longValue("update_check") > 3 * 3600_000L) {
            prefs.setLongValue("update_check", now)
            com.davoa.mysteam.data.Updater.check(com.davoa.mysteam.BuildConfig.VERSION_CODE, prefs.githubToken.value)
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val p = palette
    val context = LocalContext.current

    // Back on the store screen no longer kills the app at once: it asks for a second swipe.
    var lastBack by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = route == Routes.STORE) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBack < 2000) {
            (context as? Activity)?.finish()
        } else {
            lastBack = now
            Toast.makeText(context, "Проведи ещё раз, чтобы выйти", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(p.bg, p.bg2))),
    ) {
        com.davoa.mysteam.ui.theme.ThemeBackground(p)
        val motion = p.style.transition
        val stepEase = androidx.compose.animation.core.Easing { f -> kotlin.math.floor(f * 6f) / 6f }
        SharedTransitionLayout {
            CompositionLocalProvider(LocalSharedScope provides this) {
              Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                NavHost(
                    navController = nav,
                    startDestination = Routes.STORE,
                    // On landscape phones and tablets keep content readable instead of stretching edge to edge
                    modifier = Modifier
                        .fillMaxHeight()
                        .widthIn(max = 900.dp)
                        .fillMaxWidth(),
                    enterTransition = {
                        val tabs = initialState.isTab() && targetState.isTab()
                        when {
                            tabs -> fadeIn(tween(260)) + scaleIn(tween(260), initialScale = 0.97f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.FADE -> fadeIn(tween(320))
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.ZOOM -> fadeIn(tween(380)) + scaleIn(tween(420, easing = FastOutSlowInEasing), initialScale = 1.12f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.POP -> fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.5f, stiffness = 380f), initialScale = 0.82f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.STEP -> slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start, tween(420, easing = stepEase),
                            )
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.GLITCH -> fadeIn(tween(90)) + slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start, tween(140),
                            ) { it / 12 }
                            else -> slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start,
                                tween(380, easing = FastOutSlowInEasing),
                            ) { it / 3 } + fadeIn(tween(300))
                        }
                    },
                    exitTransition = {
                        val tabs = initialState.isTab() && targetState.isTab()
                        when {
                            tabs -> fadeOut(tween(200))
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.FADE -> fadeOut(tween(250))
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.ZOOM -> fadeOut(tween(300)) + scaleOut(tween(400), targetScale = 0.92f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.POP -> fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.95f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.STEP -> slideOutOfContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start, tween(420, easing = stepEase),
                            )
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.GLITCH -> fadeOut(tween(120))
                            else -> slideOutOfContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start,
                                tween(380, easing = FastOutSlowInEasing),
                            ) { it / 5 } + fadeOut(tween(300))
                        }
                    },
                    popEnterTransition = {
                        val tabs = initialState.isTab() && targetState.isTab()
                        when {
                            tabs -> fadeIn(tween(260))
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.FADE -> fadeIn(tween(300))
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.ZOOM -> fadeIn(tween(350)) + scaleIn(tween(400), initialScale = 0.92f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.POP -> fadeIn(tween(200)) + scaleIn(tween(250), initialScale = 0.95f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.STEP -> slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.End, tween(420, easing = stepEase),
                            )
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.GLITCH -> fadeIn(tween(90)) + slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.End, tween(140),
                            ) { it / 12 }
                            else -> slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.End,
                                tween(380, easing = FastOutSlowInEasing),
                            ) { it / 5 } + fadeIn(tween(300))
                        }
                    },
                    popExitTransition = {
                        val tabs = initialState.isTab() && targetState.isTab()
                        when {
                            tabs -> fadeOut(tween(200))
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.FADE -> fadeOut(tween(250))
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.ZOOM -> fadeOut(tween(300)) + scaleOut(tween(400), targetScale = 1.12f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.POP -> fadeOut(tween(160)) + scaleOut(tween(200), targetScale = 0.85f)
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.STEP -> slideOutOfContainer(
                                AnimatedContentTransitionScope.SlideDirection.End, tween(420, easing = stepEase),
                            )
                            motion == com.davoa.mysteam.ui.theme.ThemeMotion.GLITCH -> fadeOut(tween(120))
                            else -> slideOutOfContainer(
                                AnimatedContentTransitionScope.SlideDirection.End,
                                tween(380, easing = FastOutSlowInEasing),
                            ) { it / 3 } + fadeOut(tween(260))
                        }
                    },
                ) {
                    composable(Routes.STORE) { NavScope(this) { StoreScreen(nav) } }
                    composable(Routes.SEARCH) { NavScope(this) { SearchScreen(nav) } }
                    composable(Routes.WISHLIST) { NavScope(this) { WishlistScreen(nav) } }
                    composable(Routes.PROFILE) { NavScope(this) { ProfileScreen(nav) } }
                    composable(Routes.SETTINGS) { NavScope(this) { SettingsScreen(nav) } }
                    composable(Routes.DEALS) { NavScope(this) { DealsScreen(nav) } }
                    composable(Routes.LOGIN) { NavScope(this) { LoginScreen(nav) } }
                    composable(Routes.LIBRARY) { NavScope(this) { LibraryScreen(nav) } }
                    composable(
                        Routes.GAME,
                        arguments = listOf(
                            navArgument("appId") { type = NavType.IntType },
                            navArgument("tag") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("img") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    ) { e ->
                        val args = e.arguments
                        NavScope(this) {
                            GameScreen(
                                nav = nav,
                                appId = args?.getInt("appId") ?: 0,
                                tag = args?.getString("tag").orEmpty(),
                                img = args?.getString("img").orEmpty(),
                            )
                        }
                    }
                    composable(Routes.CALENDAR) { NavScope(this) { CalendarScreen(nav) } }
                    composable(Routes.YEAR) { NavScope(this) { YearScreen(nav) } }
                    composable(Routes.LOG) { NavScope(this) { LogScreen(nav) } }
                    composable(Routes.EPIC) { NavScope(this) { com.davoa.mysteam.ui.epic.EpicScreen(nav) } }
                    composable(Routes.EPIC_HISTORY) { NavScope(this) { com.davoa.mysteam.ui.epic.EpicHistoryScreen(nav) } }
                    composable(Routes.WELCOME) { NavScope(this) { WelcomeScreen(nav) } }
                    composable(Routes.BACKLOG) { NavScope(this) { BacklogScreen(nav) } }
                    composable(Routes.SHELVES) { NavScope(this) { ShelvesScreen(nav) } }
                    composable(
                        Routes.SHELF,
                        arguments = listOf(navArgument("shelfId") { type = NavType.LongType }),
                    ) { e -> NavScope(this) { ShelfScreen(nav, e.arguments?.getLong("shelfId") ?: 0L) } }
                    composable(Routes.HUNT) { NavScope(this) { HuntScreen(nav) } }
                    composable(Routes.BADGES) { NavScope(this) { BadgesScreen(nav) } }
                    composable(Routes.ACTIVITY) { NavScope(this) { ActivityScreen(nav) } }
                    composable(Routes.FEED) { NavScope(this) { NewsFeedScreen(nav) } }
                    composable(
                        Routes.COMPARE_GAMES,
                        arguments = listOf(
                            navArgument("first") {
                                type = NavType.IntType
                                defaultValue = 0
                            },
                        ),
                    ) { e -> NavScope(this) { CompareGamesScreen(nav, e.arguments?.getInt("first") ?: 0) } }
                    composable(Routes.PICK) { NavScope(this) { PickGameScreen(nav) } }
                    composable(Routes.STATS) { NavScope(this) { StatsScreen(nav) } }
                    composable(Routes.FRIENDS) { NavScope(this) { FriendsScreen(nav) } }
                    composable(
                        Routes.FRIEND,
                        arguments = listOf(navArgument("friendId") { type = NavType.StringType }),
                    ) { e ->
                        NavScope(this) { FriendScreen(nav, e.arguments?.getString("friendId").orEmpty()) }
                    }
                    composable(
                        Routes.COMPARE,
                        arguments = listOf(
                            navArgument("friendId") { type = NavType.StringType },
                            navArgument("appId") { type = NavType.IntType },
                        ),
                    ) { e ->
                        NavScope(this) {
                            CompareAchievementsScreen(
                                nav,
                                e.arguments?.getString("friendId").orEmpty(),
                                e.arguments?.getInt("appId") ?: 0,
                            )
                        }
                    }
                    composable(
                        Routes.PLAYER,
                        arguments = listOf(
                            navArgument("url") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                            navArgument("title") {
                                type = NavType.StringType
                                defaultValue = ""
                            },
                        ),
                    ) { e ->
                        PlayerScreen(
                            nav = nav,
                            url = e.arguments?.getString("url").orEmpty(),
                            title = e.arguments?.getString("title").orEmpty(),
                        )
                    }
                    composable(
                        Routes.ACHIEVEMENTS,
                        arguments = listOf(navArgument("appId") { type = NavType.IntType }),
                    ) { e ->
                        NavScope(this) { AchievementsScreen(nav, e.arguments?.getInt("appId") ?: 0) }
                    }
                    composable(
                        Routes.VIEWER,
                        arguments = listOf(
                            navArgument("appId") { type = NavType.IntType },
                            navArgument("index") { type = NavType.IntType },
                        ),
                    ) { e ->
                        ViewerScreen(
                            nav = nav,
                            appId = e.arguments?.getInt("appId") ?: 0,
                            start = e.arguments?.getInt("index") ?: 0,
                        )
                    }
                }
              }
            }
        }

        if (p.style.bursts) com.davoa.mysteam.fx.BurstOverlay()
        Box(Modifier.align(Alignment.TopCenter)) { UpdateBanner() }

        AnimatedVisibility(
            visible = route in TAB_ROUTES,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.75f, stiffness = 380f)) { it } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(220)),
        ) {
            BottomBar(current = route) { nav.openTab(it) }
        }
    }
}

@Composable
private fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    val p = palette
    val shape = if (p.style.shape == com.davoa.mysteam.ui.theme.CardShape.ROUNDED) RoundedCornerShape(30.dp) else p.shape(6)
    val winter = p.style.effect == com.davoa.mysteam.ui.theme.BgEffect.SNOW
    val garland = androidx.compose.animation.core.rememberInfiniteTransition(label = "garland")
    val blink = garland.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "blink",
    )
    Row(
        Modifier
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 12.dp)
            .shadow(18.dp, shape, ambientColor = p.primary, spotColor = p.primary)
            .clip(shape)
            .background(p.surface.copy(alpha = 0.97f))
            .border(maxOf(1.dp, p.style.border), if (p.style.border > 1.dp) p.outline else p.outline, shape)
            .drawWithContent {
                drawContent()
                if (winter) {
                    // A string of blinking lights along the top edge
                    val colors = listOf(Color(0xFFFF4D6D), Color(0xFFFFD166), Color(0xFF7CE0A6), Color(0xFF9AD7FF))
                    val n = 14
                    for (i in 0 until n) {
                        val x = size.width * (i + 0.5f) / n
                        val on = (i % 2 == 0) == (blink.value > 0.5f)
                        drawCircle(colors[i % colors.size].copy(alpha = if (on) 1f else 0.35f), 4.dp.toPx(), androidx.compose.ui.geometry.Offset(x, 5.dp.toPx()))
                    }
                }
            }
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TABS.forEach { tab ->
            val selected = tab.route == current
            val bg by animateColorAsState(if (selected) p.primary else Color.Transparent, tween(320), label = "tabBg")
            val fg by animateColorAsState(if (selected) p.onPrimary else p.textMuted, tween(320), label = "tabFg")
            Row(
                Modifier
                    .bounceClick { onSelect(tab.route) }
                    .clip(if (p.style.shape == com.davoa.mysteam.ui.theme.CardShape.ROUNDED) RoundedCornerShape(24.dp) else p.shape(2))
                    .background(bg)
                    .animateContentSize(spring(dampingRatio = 0.7f, stiffness = 400f))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(tab.icon, tab.label, tint = fg, modifier = Modifier.size(22.dp))
                if (selected) {
                    Spacer(Modifier.width(8.dp))
                    Text(tab.label, color = fg, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}
