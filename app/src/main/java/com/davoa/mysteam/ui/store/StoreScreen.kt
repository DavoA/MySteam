package com.davoa.mysteam.ui.store

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.Region
import com.davoa.mysteam.data.StoreData
import com.davoa.mysteam.data.regionOf
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(nav: NavController) {
    val cc by Graph.prefs.region.collectAsState()
    val lang by Graph.prefs.language.collectAsState()
    val region = regionOf(cc)
    val vm = rememberAsync("store-$cc-$lang") {
        coroutineScope {
            val featured = async { Graph.api.featured() }
            val cheap = async {
                runCatching { Graph.api.deals(region.steps[1], 0, "Reviews_DESC").items.take(20) }
                    .getOrDefault(emptyList())
            }
            val popular = async { runCatching { Graph.api.mostPlayed() }.getOrDefault(emptyList()) }
            val wish = async {
                val id = Graph.prefs.steamId.value
                if (id == null) emptyList()
                else runCatching { Graph.api.wishlistGames(id).filter { it.discount > 0 }.sortedByDescending { it.discount } }
                    .getOrDefault(emptyList())
            }
            val free = async { runCatching { Graph.api.freeNow() }.getOrDefault(emptyList()) }
            StoreData(featured.await(), cheap.await(), popular.await(), wish.await(), free.await())
        }
    }
    val open: (Game, String, String?) -> Unit = { g, tag, img -> nav.navigate(Routes.game(g.appId, tag, img)) }

    PullToRefreshBox(
        isRefreshing = vm.refreshing,
        onRefresh = { vm.load(refresh = true) },
        modifier = Modifier.fillMaxSize(),
    ) {
        when (val s = vm.state) {
            is Load.Loading -> StoreSkeleton(onSettings = { nav.navigate(Routes.SETTINGS) })
            is Load.Error -> Column(Modifier.fillMaxSize()) {
                StoreHeader { nav.navigate(Routes.SETTINGS) }
                ErrorView(s.message) { vm.load() }
            }
            is Load.Ready -> StoreContent(s.data, region, nav, open)
        }
    }
}

@Composable
private fun StoreContent(data: StoreData, region: Region, nav: NavController, open: (Game, String, String?) -> Unit) {
    val f = data.featured
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item { StoreHeader { nav.navigate(Routes.SETTINGS) } }
        item { SaleBanner { nav.navigate(Routes.CALENDAR) } }
        val hero = f.specials.take(8)
        if (hero.isNotEmpty()) {
            item { HeroPager(hero) { g -> open(g, "hero", g.heroImages.first()) } }
        }
        if (data.wishSale.isNotEmpty()) {
            item { GameRow("Скидки из твоего вишлиста", data.wishSale, "wishsale", open = open) }
        }
        if (data.freeNow.isNotEmpty()) {
            item { GameRow("Бесплатно навсегда — успей забрать", data.freeNow, "free", open = open) }
        }
        if (data.cheap.isNotEmpty()) {
            item {
                GameRow(
                    title = "Скидки до ${region.money(region.steps[1])}",
                    games = data.cheap,
                    tag = "cheap",
                    action = "Все",
                    onAction = { nav.navigate(Routes.DEALS) },
                    open = open,
                )
            }
        }
        item { GameRow("Популярное сейчас", data.mostPlayed, "popular", open = open) }
        item { GameRow("Спецпредложения", f.specials, "spec", open = open) }
        item { GameRow("Лидеры продаж", f.topSellers, "top", open = open) }
        item { GameRow("Новинки", f.newReleases, "new", open = open) }
        item { GameRow("Скоро выйдут", f.comingSoon, "soon", open = open) }
    }
}

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Доброе утро"
    in 12..17 -> "Добрый день"
    in 18..22 -> "Добрый вечер"
    else -> "Доброй ночи"
}

@Composable
private fun StoreHeader(onSettings: () -> Unit) {
    val p = palette
    val pulse = rememberInfiniteTransition(label = "pulse")
    val glow = pulse.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
        label = "glow",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(greeting(), color = p.textMuted, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("MySteam", color = p.text, style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(10.dp)
                        .graphicsLayer {
                            alpha = glow.value
                            scaleX = 0.7f + glow.value * 0.3f
                            scaleY = 0.7f + glow.value * 0.3f
                        }
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(p.primary, p.accent))),
                )
            }
        }
        RoundIconButton(Icons.Rounded.Settings, onClick = onSettings)
    }
}

@Composable
private fun HeroPager(games: List<Game>, onOpen: (Game) -> Unit) {
    val p = palette
    val pager = rememberPagerState { games.size }
    LaunchedEffect(pager, games.size) {
        while (true) {
            delay(5200)
            if (!pager.isScrollInProgress && games.size > 1) {
                pager.animateScrollToPage(
                    page = (pager.currentPage + 1) % games.size,
                    animationSpec = tween(750),
                )
            }
        }
    }
    Column {
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = 24.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.padding(top = 8.dp),
        ) { page ->
            val g = games[page]
            Box(
                Modifier
                    .graphicsLayer {
                        val offset = abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        val s = 1f - offset * 0.1f
                        scaleX = s
                        scaleY = s
                        alpha = 1f - offset * 0.45f
                    }
                    .bounceClick { onOpen(g) }
                    .fillMaxWidth()
                    .aspectRatio(616f / 353f)
                    .clip(RoundedCornerShape(p.radius + 6.dp)),
            ) {
                GameImage(
                    g.heroImages,
                    Modifier
                        .fillMaxSize()
                        .sharedImage("img-hero-${g.appId}")
                        .graphicsLayer {
                            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                            translationX = offset * size.width * 0.22f
                            scaleX = 1.18f
                            scaleY = 1.18f
                        },
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.45f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.85f),
                            ),
                        ),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                ) {
                    Text(
                        g.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        PriceTag(g)
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(games.size) { i ->
                val selected = pager.currentPage == i
                val w by animateDpAsState(
                    if (selected) 22.dp else 7.dp,
                    spring(dampingRatio = 0.6f, stiffness = 300f),
                    label = "dot",
                )
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(width = w, height = 7.dp)
                        .clip(CircleShape)
                        .background(if (selected) p.primary else p.outline),
                )
            }
        }
    }
}

@Composable
private fun GameRow(
    title: String,
    games: List<Game>,
    tag: String,
    action: String? = null,
    onAction: () -> Unit = {},
    open: (Game, String, String?) -> Unit,
) {
    if (games.isEmpty()) return
    Column {
        SectionHeader(title, action, onAction)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(games, key = { _, g -> g.appId }) { i, g ->
                GameCapsule(g, tag, i) { open(g, tag, g.images.firstOrNull()) }
            }
        }
    }
}

@Composable
private fun StoreSkeleton(onSettings: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        StoreHeader(onSettings)
        SkeletonBox(
            Modifier
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .fillMaxWidth()
                .aspectRatio(616f / 353f),
        )
        SkeletonRow()
        SkeletonRow()
    }
}

/** "Winter sale in N days" strip that opens the sales calendar. */
@Composable
private fun SaleBanner(onClick: () -> Unit) {
    val p = palette
    val sale = remember { com.davoa.mysteam.data.SteamEvents.nextSale() } ?: return
    val now = java.time.ZonedDateTime.now()
    val running = now.isAfter(sale.startsAt)
    val days = java.time.Duration.between(now, if (running) sale.endsAt else sale.startsAt).toDays()
    val text = when {
        running -> "${sale.title} идёт! Осталось $days дн."
        days <= 0 -> "${sale.title} начнётся сегодня в ${sale.startsAt.withZoneSameInstant(java.time.ZoneId.systemDefault()).toLocalTime()}"
        else -> "${sale.title} через $days дн."
    }
    Row(
        Modifier
            .bounceClick(onClick)
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 6.dp))
            .background(Brush.horizontalGradient(listOf(p.accent.copy(alpha = 0.25f), p.primary.copy(alpha = 0.18f))))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Rounded.Event,
            null,
            tint = p.accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(text, color = p.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("Календарь →", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
