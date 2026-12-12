@file:OptIn(ExperimentalLayoutApi::class)

package com.davoa.mysteam.ui.game

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.GameDetails
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.MyStats
import com.davoa.mysteam.data.NewsItem
import com.davoa.mysteam.data.Review
import com.davoa.mysteam.data.ReviewsInfo
import com.davoa.mysteam.data.SteamApi
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Paged reviews with filters; errors are kept visible instead of silently showing nothing. */
class ReviewsVM(private val appId: Int) : ViewModel() {
    var type by mutableStateOf("all")
        private set
    var language by mutableStateOf(if (Graph.prefs.language.value == "russian") "russian" else "all")
        private set
    val items = mutableStateListOf<Review>()
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var end by mutableStateOf(false)
        private set

    private var cursor = "*"
    private var filter = "all"
    private var generation = 0

    init {
        reload()
    }

    fun change(newType: String = type, newLanguage: String = language) {
        type = newType
        language = newLanguage
        reload()
    }

    private fun reload() {
        generation++
        items.clear()
        cursor = "*"
        filter = "all"
        end = false
        error = null
        loading = false
        loadMore()
    }

    fun loadMore() {
        if (loading || end) return
        loading = true
        error = null
        val gen = generation
        val c = cursor
        viewModelScope.launch {
            try {
                val page = try {
                    Graph.api.reviewsPage(appId, type, language, c, filter)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (c == "*" && filter == "all") {
                        filter = "recent"
                        Graph.api.reviewsPage(appId, type, language, c, filter)
                    } else {
                        throw e
                    }
                }
                if (gen != generation) return@launch
                val seen = items.map { it.id }.toHashSet()
                items.addAll(page.reviews.filter { seen.add(it.id) })
                val next = page.cursor
                if (next == null) end = true else cursor = next
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (gen == generation) error = friendly(e)
            } finally {
                if (gen == generation) loading = false
            }
        }
    }
}

@Composable
fun GameScreen(nav: NavController, appId: Int, tag: String, img: String) {
    // The whole page takes on the colors of the game's cover
    val cover = rememberCoverPalette(Img.header(appId))
    androidx.compose.runtime.CompositionLocalProvider(com.davoa.mysteam.ui.theme.LocalPalette provides cover) {
        GameScreenContent(nav, appId, tag, img)
    }
}

@Composable
private fun GameScreenContent(nav: NavController, appId: Int, tag: String, img: String) {
    val p = palette
    val cc by Graph.prefs.region.collectAsState()
    val lang by Graph.prefs.language.collectAsState()
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val detailsVm = rememberAsync("game-$appId-$cc-$lang") { Graph.api.details(appId) }
    val summaryVm = rememberAsync("revsum-$appId") { Graph.api.reviewSummary(appId) }
    val playersVm = rememberAsync("players-$appId") { Graph.api.players(appId) }
    val newsVm = rememberAsync("news-$appId") { Graph.api.news(appId) }
    val dlcVm = rememberAsync("dlc-$appId-$cc-$lang") { Graph.api.dlcGames(Graph.api.details(appId).dlc) }
    val id = steamId
    val myVm = rememberAsync("my-$appId-$id-${key.hashCode()}") {
        if (id == null) null else Graph.api.myStats(id, key, appId)
    }
    val reviewsVm: ReviewsVM = viewModel(key = "reviews-$appId") { ReviewsVM(appId) }
    val details = (detailsVm.state as? Load.Ready)?.data
    LaunchedEffect(details) {
        details?.let { Graph.local.recordPrice(appId, it.priceCents, it.currency) }
    }
    val listState = rememberLazyListState()
    val uri = LocalUriHandler.current
    val context = LocalContext.current

    val images = remember(img, details) {
        buildList {
            if (img.isNotBlank()) add(img)
            details?.header?.let { add(it) }
            addAll(Img.defaults(appId))
        }.distinct()
    }
    val barAlpha by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 380f).coerceIn(0f, 1f)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(p.bg),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 150.dp),
        ) {
            item(key = "hero") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(460f / 215f)
                        .graphicsLayer {
                            translationY = if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset * 0.45f
                            } else 0f
                        },
                ) {
                    GameImage(
                        images,
                        Modifier
                            .fillMaxSize()
                            .sharedImage("img-$tag-$appId"),
                        title = details?.name,
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.35f),
                                    0.3f to Color.Transparent,
                                    0.7f to Color.Transparent,
                                    1f to p.bg,
                                ),
                            ),
                    )
                }
            }
            when (val s = detailsVm.state) {
                is Load.Loading -> item { DetailsSkeleton() }
                is Load.Error -> item { ErrorView(s.message) { detailsVm.load() } }
                is Load.Ready -> detailsContent(
                    d = s.data,
                    summary = summaryVm.state,
                    players = playersVm.state,
                    my = (myVm.state as? Load.Ready)?.data,
                    dlc = (dlcVm.state as? Load.Ready)?.data.orEmpty(),
                    news = (newsVm.state as? Load.Ready)?.data.orEmpty(),
                    reviews = reviewsVm,
                    onShot = { i -> nav.navigate(Routes.viewer(appId, i)) },
                    onMovie = { url, title -> nav.navigate(Routes.player(url, title)) },
                    onGame = { g -> nav.navigate(Routes.game(g.appId, "rel", g.images.firstOrNull())) },
                    onAchievements = { nav.navigate(Routes.achievements(appId)) },
                    onLink = { url -> runCatching { uri.openUri(url) } },
                    onCompare = { nav.navigate(Routes.compareGames(appId)) },
                )
            }
        }

        // Top bar fades in as you scroll
        Row(
            Modifier
                .fillMaxWidth()
                .background(p.bg.copy(alpha = barAlpha))
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack) { nav.popBackStack() }
            Text(
                details?.name.orEmpty(),
                color = p.text,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .graphicsLayer { alpha = barAlpha },
            )
            WishlistHeart(appId)
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Icons.Rounded.Share) {
                val link = "https://store.steampowered.com/app/$appId"
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, listOfNotNull(details?.name, link).joinToString("\n"))
                }
                context.startActivity(Intent.createChooser(send, "Поделиться"))
            }
        }

        AnimatedVisibility(
            visible = details != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(dampingRatio = 0.75f, stiffness = 300f)) { it } + fadeIn(),
        ) {
            val d = details
            if (d != null) {
                PriceBar(d) { uri.openUri("https://store.steampowered.com/app/$appId") }
            }
        }
    }
}

private fun LazyListScope.detailsContent(
    d: GameDetails,
    summary: Load<ReviewsInfo>,
    players: Load<Int?>,
    my: MyStats?,
    dlc: List<Game>,
    news: List<NewsItem>,
    reviews: ReviewsVM,
    onShot: (Int) -> Unit,
    onMovie: (String, String) -> Unit,
    onGame: (Game) -> Unit,
    onAchievements: () -> Unit,
    onLink: (String) -> Unit,
    onCompare: () -> Unit,
) {
    item(key = "title") { TitleBlock(d) }
    item(key = "actions") { GameActions(d, onCompare) }
    item(key = "stats") { StatsRow(d, summary, players) }
    if (my != null) {
        item(key = "my") { MyProgressCard(my, d.achievementsTotal, onAchievements) }
    }
    if (!d.isFree && d.priceCents != null) {
        item(key = "watch") { PriceWatchRow(d) }
        item(key = "history") { PriceHistoryCard(d.appId) }
    }
    if (d.reqMin != null || d.reqRec != null) {
        item(key = "pc") { PcCheckCard(d) }
    }
    if (d.movies.isNotEmpty() || d.screenshots.isNotEmpty()) {
        item(key = "media") { MediaRow(d, onShot, onMovie) }
    }
    item(key = "about") { AboutBlock(d) }
    item(key = "notes") { NotesCard(d.appId) }
    if (d.achievementsTotal > 0) {
        item(key = "ach") { AchievementsPreview(d, onAchievements, canOpen = my != null) }
    }
    if (dlc.isNotEmpty()) {
        item(key = "dlc") {
            Column {
                SectionHeader("Дополнения · ${dlc.size}")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(dlc, key = { _, g -> g.appId }) { i, g ->
                        GameCapsule(g, "rel", i, width = 200.dp) { onGame(g) }
                    }
                }
            }
        }
    }
    if (news.isNotEmpty()) {
        item(key = "newsHeader") { SectionHeader("Новости") }
        items(news.take(4), key = { "news-" + it.url + it.date }) { n -> NewsCard(n) { onLink(n.url) } }
    }
    item(key = "similar") { SimilarRow(d.appId, onGame) }
    item(key = "info") { InfoCard(d) }
    if (!d.isFree) {
        item(key = "regions") { RegionPricesCard(d.appId) }
    }
    if (d.reqMin != null || d.reqRec != null) {
        item(key = "req") {
            ExpandCard("Системные требования") {
                d.reqMin?.let { Text(remember(it) { SteamApi.htmlToText(it) }, color = palette.text, fontSize = 13.sp) }
                if (d.reqMin != null && d.reqRec != null) Spacer(Modifier.height(12.dp))
                d.reqRec?.let { Text(remember(it) { SteamApi.htmlToText(it) }, color = palette.text, fontSize = 13.sp) }
            }
        }
    }
    if (d.languagesHtml.isNotBlank()) {
        item(key = "lang") {
            ExpandCard("Языки") {
                Text(remember(d.languagesHtml) { SteamApi.htmlToText(d.languagesHtml) }, color = palette.text, fontSize = 13.sp)
            }
        }
    }
    item(key = "reviewsHeader") { ReviewsControls(summary, reviews) }
    itemsIndexed(reviews.items, key = { _, r -> "review-" + r.id }) { i, r -> ReviewCard(r, i % 8) }
    item(key = "reviewsFooter") { ReviewsFooter(reviews) }
}

@Composable
private fun MediaRow(d: GameDetails, onShot: (Int) -> Unit, onMovie: (String, String) -> Unit) {
    val p = palette
    Column {
        SectionHeader(if (d.movies.isNotEmpty()) "Трейлеры и скриншоты" else "Скриншоты")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            itemsIndexed(d.movies.filter { it.url != null }) { i, m ->
                Box(
                    Modifier
                        .enterAnim(i)
                        .bounceClick { onMovie(m.url.orEmpty(), m.name) }
                        .width(280.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(p.radius)),
                ) {
                    GameImage(listOf(m.thumb), Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))),
                    )
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(p.primary.copy(alpha = 0.9f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = p.onPrimary, modifier = Modifier.size(34.dp))
                    }
                    Text(
                        m.name,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                    )
                }
            }
            itemsIndexed(d.screenshots) { i, shot ->
                GameImage(
                    listOf(shot.thumb, shot.full),
                    Modifier
                        .enterAnim(i)
                        .bounceClick { onShot(i) }
                        .width(260.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(p.radius)),
                )
            }
        }
    }
}

@Composable
private fun MyProgressCard(my: MyStats, totalFromStore: Int, onAchievements: () -> Unit) {
    val p = palette
    val total = my.total ?: totalFromStore
    val achieved = my.achieved
    val progress = remember { Animatable(0f) }
    LaunchedEffect(achieved, total) {
        if (achieved != null && total > 0) progress.animateTo(achieved / total.toFloat(), tween(1200, easing = FastOutSlowInEasing))
    }
    val shape = RoundedCornerShape(p.radius + 6.dp)
    Column(
        Modifier
            .enterAnim(2)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(p.primary.copy(alpha = 0.2f), p.accent.copy(alpha = 0.12f))))
            .border(1.dp, p.primary.copy(alpha = 0.45f), shape)
            .clickable(enabled = achieved != null, onClick = onAchievements)
            .padding(16.dp),
    ) {
        Text("Твой прогресс", color = p.text, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Schedule, null, tint = p.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(hoursText(my.minutes), color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("  в игре", color = p.textMuted, fontSize = 14.sp)
        }
        if (achieved != null && total > 0) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.EmojiEvents, null, tint = p.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("$achieved из $total достижений", color = p.text, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text("${(achieved * 100 / total)}%", color = p.accent, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(p.surfaceHi),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.value)
                        .clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(p.primary, p.accent))),
                )
            }
            Text(
                "Открыть все достижения →",
                color = p.primary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

fun hoursText(minutes: Int): String =
    if (minutes < 60) "$minutes мин." else "${formatNumber(minutes / 60)} ч."

@Composable
private fun AchievementsPreview(d: GameDetails, onOpen: () -> Unit, canOpen: Boolean) {
    val p = palette
    Column {
        SectionHeader(
            "Достижения · ${d.achievementsTotal}",
            action = if (canOpen) "Мои" else null,
            onAction = onOpen,
        )
        if (d.achievementIcons.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(d.achievementIcons) { i, icon ->
                    AsyncImage(
                        model = icon,
                        contentDescription = null,
                        modifier = Modifier
                            .enterAnim(i)
                            .size(56.dp)
                            .clip(RoundedCornerShape(p.radius))
                            .background(p.surfaceHi),
                    )
                }
            }
        }
    }
}

private val newsDate = SimpleDateFormat("d MMMM yyyy", Locale("ru"))

@Composable
private fun NewsCard(n: NewsItem, onClick: () -> Unit) {
    val p = palette
    Column(
        Modifier
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(14.dp),
    ) {
        Text(
            listOf(newsDate.format(Date(n.date * 1000)), n.feed).filter { it.isNotBlank() }.joinToString("  •  "),
            color = p.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(n.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (n.text.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(n.text, color = p.textMuted, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ReviewsControls(summary: Load<ReviewsInfo>, vm: ReviewsVM) {
    val p = palette
    Column {
        SectionHeader("Отзывы игроков")
        val r = (summary as? Load.Ready)?.data
        if (r != null && r.total > 0) {
            val bar = remember { Animatable(0f) }
            LaunchedEffect(r.percent) { bar.animateTo(r.percent / 100f, tween(1200, easing = FastOutSlowInEasing)) }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(r.description, color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${formatNumber(r.total)} отзывов", color = p.textMuted, fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(p.negative.copy(alpha = 0.7f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(bar.value)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(p.positive, p.primary))),
                    )
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { PillChip("Все", vm.type == "all") { vm.change(newType = "all") } }
            item { PillChip("Положительные", vm.type == "positive", Icons.Rounded.ThumbUp) { vm.change(newType = "positive") } }
            item { PillChip("Отрицательные", vm.type == "negative", Icons.Rounded.ThumbDown) { vm.change(newType = "negative") } }
            item {
                PillChip(
                    if (vm.language == "russian") "На русском" else "Все языки",
                    selected = false,
                ) { vm.change(newLanguage = if (vm.language == "russian") "all" else "russian") }
            }
        }
    }
}

@Composable
private fun ReviewsFooter(vm: ReviewsVM) {
    val p = palette
    Box(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val err = vm.error
        when {
            vm.loading -> CircularProgressIndicator(color = p.primary)
            err != null -> ErrorView(err) { vm.loadMore() }
            vm.items.isEmpty() && vm.end -> Text(
                if (vm.language == "russian") "Отзывов на русском нет — переключи на «Все языки»" else "Отзывов нет",
                color = p.textMuted,
            )
            !vm.end -> PillChip("Показать ещё", selected = false) { vm.loadMore() }
        }
    }
}

@Composable
private fun TitleBlock(d: GameDetails) {
    val p = palette
    Column(
        Modifier
            .enterAnim(0)
            .padding(horizontal = 20.dp),
    ) {
        Text(d.name, color = p.text, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        val sub = listOfNotNull(
            d.developers.firstOrNull(),
            d.releaseDate.takeIf { it.isNotBlank() },
        ).joinToString("  •  ")
        if (sub.isNotBlank()) Text(sub, color = p.textMuted, style = MaterialTheme.typography.bodyMedium)
        if (d.genres.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                d.genres.forEach { g ->
                    Text(
                        g,
                        color = p.primary,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(p.primary.copy(alpha = 0.12f))
                            .border(1.dp, p.primary.copy(alpha = 0.35f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsRow(d: GameDetails, reviews: Load<ReviewsInfo>, players: Load<Int?>) {
    val p = palette
    Row(
        Modifier
            .enterAnim(1)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val r = (reviews as? Load.Ready)?.data
        StatTile(
            icon = if ((r?.percent ?: 100) >= 50) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbDown,
            value = if (r != null && r.total > 0) "${countUp(r.percent)}%" else "—",
            label = r?.description ?: "Отзывы",
            color = if ((r?.percent ?: 100) >= 50) p.positive else p.negative,
            modifier = Modifier.weight(1f),
        )
        val online = (players as? Load.Ready)?.data
        StatTile(
            icon = Icons.Rounded.People,
            value = if (online != null) formatNumber(countUp(online)) else "—",
            label = "Играют сейчас",
            color = p.primary,
            modifier = Modifier.weight(1f),
        )
        val meta = d.metacritic
        StatTile(
            icon = Icons.Rounded.Star,
            value = meta?.let { countUp(it).toString() } ?: d.recommendations?.let { formatNumber(it) } ?: "—",
            label = if (meta != null) "Metacritic" else "Рекомендаций",
            color = p.accent,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatTile(icon: ImageVector, value: String, label: String, color: Color, modifier: Modifier) {
    val p = palette
    Column(
        modifier
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .border(1.dp, p.outline, RoundedCornerShape(p.radius + 4.dp))
            .padding(12.dp),
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(8.dp))
        Text(value, color = p.text, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1)
        Text(label, color = p.textMuted, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp)
    }
}

@Composable
private fun AboutBlock(d: GameDetails) {
    val p = palette
    var expanded by rememberSaveable { mutableStateOf(false) }
    val full = remember(d.aboutHtml) { SteamApi.htmlToText(d.aboutHtml) }
    Column {
        SectionHeader("Об игре")
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
        ) {
            if (d.shortDescription.isNotBlank()) {
                Text(d.shortDescription, color = p.text, style = MaterialTheme.typography.bodyLarge)
            }
            if (expanded && full.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(full, color = p.text.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
            }
            if (full.isNotBlank()) {
                Text(
                    if (expanded) "Свернуть" else "Читать полностью",
                    color = p.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .clip(CircleShape)
                        .clickable { expanded = !expanded }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun InfoCard(d: GameDetails) {
    val p = palette
    val rows = listOfNotNull(
        d.developers.takeIf { it.isNotEmpty() }?.let { "Разработчик" to it.joinToString(", ") },
        d.publishers.takeIf { it.isNotEmpty() }?.let { "Издатель" to it.joinToString(", ") },
        d.releaseDate.takeIf { it.isNotBlank() }?.let { (if (d.comingSoon) "Выход" else "Дата выхода") to it },
        d.platforms.takeIf { it.isNotEmpty() }?.let { "Платформы" to it.joinToString(", ") },
        d.requiredAge.takeIf { it > 0 }?.let { "Возраст" to "$it+" },
    )
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEach { (k, v) ->
            Row {
                Text(k, color = p.textMuted, modifier = Modifier.width(118.dp), fontSize = 14.sp)
                Text(v, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ExpandCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    val p = palette
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (open) 180f else 0f, spring(dampingRatio = 0.6f), label = "chevron")
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(
                Icons.Rounded.ExpandMore,
                null,
                tint = p.textMuted,
                modifier = Modifier.graphicsLayer { rotationZ = rotation },
            )
        }
        if (open) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), content = content)
        }
    }
}

private val dateFormat = SimpleDateFormat("d MMM yyyy", Locale("ru"))

@Composable
private fun ReviewCard(r: Review, index: Int) {
    val p = palette
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier
            .enterAnim(index)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .clickable { expanded = !expanded }
            .animateContentSize()
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (r.positive) Icons.Rounded.ThumbUp else Icons.Rounded.ThumbDown,
                null,
                tint = if (r.positive) p.positive else p.negative,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (r.positive) "Рекомендует" else "Не рекомендует",
                color = p.text,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f),
            )
            Text("${formatNumber(r.hours)} ч.", color = p.textMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            r.text,
            color = p.text.copy(alpha = 0.9f),
            fontSize = 14.sp,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "${r.dateText ?: dateFormat.format(Date(r.timestamp * 1000))}  •  полезно: ${r.votesUp}",
            color = p.textMuted,
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun PriceBar(d: GameDetails, onOpen: () -> Unit) {
    val p = palette
    val shape = RoundedCornerShape(p.radius + 10.dp)
    Row(
        Modifier
            .navigationBarsPadding()
            .padding(16.dp)
            .fillMaxWidth()
            .shadow(20.dp, shape, ambientColor = p.primary, spotColor = p.primary)
            .clip(shape)
            .background(p.surface)
            .border(1.dp, p.outline, shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (d.comingSoon) "Скоро выйдет" else "Цена",
                color = p.textMuted,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(2.dp))
            PriceTag(d.discount, d.finalPrice, d.originalPrice, d.isFree, big = true)
        }
        Text(
            "В Steam",
            color = p.onPrimary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .bounceClick(onOpen)
                .clip(RoundedCornerShape(p.radius + 4.dp))
                .background(Brush.horizontalGradient(listOf(p.primary, p.accent)))
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun DetailsSkeleton() {
    Column(Modifier.padding(horizontal = 20.dp)) {
        SkeletonBox(Modifier.size(width = 260.dp, height = 30.dp))
        Spacer(Modifier.height(10.dp))
        SkeletonBox(Modifier.size(width = 180.dp, height = 16.dp))
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { SkeletonBox(Modifier.weight(1f).height(86.dp)) }
        }
        Spacer(Modifier.height(20.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(140.dp))
    }
}

@Composable
private fun PriceWatchRow(d: GameDetails) {
    val p = palette
    val watches by Graph.prefs.watches.collectAsState()
    val watch = watches.firstOrNull { it.appId == d.appId }
    var dialog by remember { mutableStateOf(false) }
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillChip(
            if (watch == null) "Следить за ценой" else "Порог: ${watch.label}",
            selected = watch != null,
            icon = Icons.Rounded.NotificationsActive,
        ) { dialog = true }
        if (watch != null) {
            Text(
                "убрать",
                color = p.textMuted,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { Graph.prefs.removeWatch(d.appId) }
                    .padding(8.dp),
            )
        }
    }
    if (dialog) {
        PriceWatchDialog(d, watch?.maxCents) { dialog = false }
    }
}

@Composable
private fun PriceWatchDialog(d: GameDetails, current: Int?, onDismiss: () -> Unit) {
    val p = palette
    val context = LocalContext.current
    val currency = d.currency ?: "USD"
    val start = current ?: ((d.priceCents ?: 0) * 0.6).toInt()
    var text by remember { mutableStateOf(String.format(Locale.US, "%.2f", start / 100.0)) }
    val cents = text.replace(',', '.').toDoubleOrNull()?.let { (it * 100).toInt() }
    val notifyOn by Graph.prefs.notify.collectAsState()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        titleContentColor = p.text,
        textContentColor = p.text,
        title = { Text("Следить за ценой") },
        text = {
            Column {
                Text(
                    "Сейчас ${d.finalPrice ?: "—"}. Пришлю уведомление, когда цена опустится до порога или ниже.",
                    color = p.textMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' }.take(9) },
                    label = { Text("Порог ($currency)") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                    ),
                    shape = RoundedCornerShape(14.dp),
                )
                if (!notifyOn) {
                    Text(
                        "Уведомления выключены — включу их сам.",
                        color = p.accent,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                enabled = cents != null && cents > 0,
                onClick = {
                    val c = cents ?: return@TextButton
                    Graph.prefs.setWatch(
                        com.davoa.mysteam.data.Watch(d.appId, d.name, c, SteamApi.formatCents(c, currency)),
                    )
                    if (!notifyOn && com.davoa.mysteam.work.DealsWorker.canNotify(context)) {
                        Graph.prefs.setNotify(true)
                    }
                    com.davoa.mysteam.work.DealsWorker.runNow(context)
                    onDismiss()
                },
            ) { Text("Следить", color = p.primary) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Отмена", color = p.textMuted) }
        },
    )
}

@Composable
private fun PcCheckCard(d: GameDetails) {
    val p = palette
    val pc by Graph.prefs.pc.collectAsState()
    val minText = remember(d.reqMin) { d.reqMin?.let { SteamApi.htmlToText(it) } }
    val recText = remember(d.reqRec) { d.reqRec?.let { SteamApi.htmlToText(it) } }
    val r = remember(pc, minText, recText) { com.davoa.mysteam.data.PcCheck.check(pc, minText, recText) }
    val (color, title, sub) = when (r.verdict) {
        com.davoa.mysteam.data.PcCheck.Verdict.RECOMMENDED ->
            Triple(p.positive, "Пойдёт на высоких", "Твой ПК не хуже рекомендуемых требований")
        com.davoa.mysteam.data.PcCheck.Verdict.MINIMUM ->
            Triple(p.accent, "Пойдёт, но не на максимуме", "Проходишь минимальные требования, до рекомендуемых не дотягиваешь")
        com.davoa.mysteam.data.PcCheck.Verdict.BELOW ->
            Triple(p.negative, "Скорее всего не потянет", "Ниже минимальных требований")
        com.davoa.mysteam.data.PcCheck.Verdict.UNKNOWN ->
            Triple(p.textMuted, "Не удалось сравнить", "Не нашёл в требованиях знакомую видеокарту или объём памяти")
    }
    val shape = RoundedCornerShape(p.radius + 6.dp)
    Row(
        Modifier
            .enterAnim(3)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.5f), shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Computer, null, tint = color, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = p.text, fontWeight = FontWeight.Bold)
            Text(sub, color = p.textMuted, fontSize = 12.sp)
            val ram = listOfNotNull(
                r.minRam?.let { "мин. $it ГБ" },
                r.recRam?.let { "рек. $it ГБ" },
            ).joinToString(", ")
            Text(
                "${pc.gpu.ifBlank { "видеокарта не указана" }} · ${pc.ramGb} ГБ ОЗУ" + if (ram.isNotBlank()) "  (нужно: $ram)" else "",
                color = p.textMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Your own notes about the game, saved on the phone as you type. */
@Composable
private fun NotesCard(appId: Int) {
    val p = palette
    var text by remember(appId) { mutableStateOf(Graph.local.note(appId)) }
    var open by remember(appId) { mutableStateOf(text.isNotBlank()) }
    LaunchedEffect(text) {
        kotlinx.coroutines.delay(500)
        Graph.local.setNote(appId, text)
    }
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .animateContentSize(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.EditNote, null, tint = p.primary)
            Spacer(Modifier.width(10.dp))
            Text(
                if (text.isBlank()) "Заметки" else "Заметки · ${text.lines().first().take(30)}",
                color = p.text,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (open) {
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(4000) },
                placeholder = { Text("Где остановился, что хотел сделать, коды…") },
                minLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            )
        }
    }
}
