package com.davoa.mysteam.ui.more

import android.content.Intent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.FeedItem
import com.davoa.mysteam.data.HuntItem
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.YearRecap
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.game.hoursText
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

@Composable
private fun keyed(): Pair<String, String>? {
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val id = steamId ?: return null
    if (key.isBlank()) return null
    return id to key
}

// ------------------------------------------------------------- 100% hunt

@Composable
fun HuntScreen(nav: NavController) {
    val p = palette
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Охота на 100%", onBack = { nav.popBackStack() })
        val k = keyed() ?: run { NeedLogin(); return@Column }
        val vm = rememberAsync("hunt-${k.first}-${k.second.hashCode()}") { Graph.api.hunt(k.first, k.second) }
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Проверяю ачивки в твоих играх…", color = p.textMuted, fontSize = 13.sp)
                repeat(6) { SkeletonBox(Modifier.fillMaxWidth().height(70.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> {
                val (list, perfect) = s.data
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                    item {
                        Row(
                            Modifier
                                .padding(16.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(p.radius + 6.dp))
                                .background(Brush.linearGradient(listOf(p.accent.copy(alpha = 0.25f), p.primary.copy(alpha = 0.18f))))
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("🏆", fontSize = 34.sp)
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text("${countUp(perfect)} игр на 100%", color = p.text, style = MaterialTheme.typography.titleLarge)
                                Text("Ниже — игры, где до полного набора ближе всего", color = p.textMuted, fontSize = 12.sp)
                            }
                        }
                    }
                    itemsIndexed(list, key = { _, h -> h.appId }) { i, h ->
                        HuntRow(h, i % 12) { nav.navigate(Routes.achievements(h.appId)) }
                    }
                    if (list.isEmpty()) {
                        item { Text("Не нашёл начатых игр с ачивками.", color = p.textMuted, modifier = Modifier.padding(24.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HuntRow(h: HuntItem, index: Int, onClick: () -> Unit) {
    val p = palette
    val bar by animateFloatAsState(h.percent / 100f, tween(900), label = "hunt")
    AppRow(h.appId, index, subtitle = "осталось ${h.total - h.achieved} из ${h.total} · ${hoursText(h.minutes)}", trailing = {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(
                progress = { bar },
                color = p.accent,
                trackColor = p.surfaceHi,
                strokeWidth = 5.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Text("${h.percent}%", color = p.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }, onClick = onClick)
}

// ---------------------------------------------------------------- badges

@Composable
fun BadgesScreen(nav: NavController) {
    val p = palette
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Уровень и значки", onBack = { nav.popBackStack() })
        val k = keyed() ?: run { NeedLogin(); return@Column }
        val vm = rememberAsync("badges-${k.first}-${k.second.hashCode()}") { Graph.api.badges(k.first, k.second) }
        when (val s = vm.state) {
            is Load.Loading -> SkeletonBox(Modifier.padding(16.dp).fillMaxWidth().height(200.dp))
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> {
                val b = s.data
                val inLevel = (b.xp - b.xpCurrentLevel).coerceAtLeast(0)
                val levelSpan = (inLevel + b.xpNeeded).coerceAtLeast(1)
                val progress = remember { Animatable(0f) }
                LaunchedEffect(b) { progress.animateTo(inLevel / levelSpan.toFloat(), tween(1300, easing = FastOutSlowInEasing)) }
                LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                    item {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                Modifier
                                    .size(120.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(p.primary, p.accent))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(104.dp)
                                        .clip(CircleShape)
                                        .background(p.bg),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("${countUp(b.level)}", color = p.text, fontWeight = FontWeight.Black, fontSize = 40.sp)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Text("Уровень Steam", color = p.textMuted)
                            Spacer(Modifier.height(16.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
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
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "До уровня ${b.level + 1}: ${formatNumber(b.xpNeeded)} XP · всего ${formatNumber(b.xp)} XP",
                                color = p.textMuted,
                                fontSize = 13.sp,
                            )
                            Text("Значков: ${b.badges}", color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                            Text(
                                "Опыт даётся за значки: собирай карточки игр, участвуй в распродажах, заполняй профиль.",
                                color = p.textMuted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                    if (b.gameBadges.isNotEmpty()) {
                        item { SectionHeader("Значки игр") }
                        itemsIndexed(b.gameBadges.sortedByDescending { it.second }, key = { i, g -> "b$i-${g.first}" }) { i, (appId, level) ->
                            AppRow(appId, i % 12, subtitle = "уровень значка: $level") {
                                nav.navigate(Routes.game(appId, "badge", null))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------ year recap

@Composable
fun YearScreen(nav: NavController) {
    val p = palette
    val context = LocalContext.current
    val year = LocalDate.now().year
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Итоги $year", onBack = { nav.popBackStack() })
        val k = keyed() ?: run { NeedLogin(); return@Column }
        val vm = rememberAsync("year-$year-${k.first}-${k.second.hashCode()}") { Graph.api.yearRecap(k.first, k.second, year) }
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Собираю твой год…", color = p.textMuted)
                repeat(4) { SkeletonBox(Modifier.fillMaxWidth().height(110.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> YearContent(s.data) { text ->
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(send, "Поделиться итогами"))
            }
        }
    }
}

@Composable
private fun YearContent(r: YearRecap, onShare: (String) -> Unit) {
    val p = palette
    val top = r.playedGames.take(5)
    val shareText = buildString {
        appendLine("Мой ${r.year} в Steam (MySteam):")
        appendLine("• игр запускал: ${r.playedGames.size}")
        appendLine("• ачивок получено: ${r.achievements}")
        if (r.perfectGames > 0) appendLine("• игр на 100%: ${r.perfectGames}")
        if (top.isNotEmpty()) appendLine("• главные игры: " + top.joinToString(", ") { it.name })
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Column(
                Modifier
                    .enterAnim(0)
                    .padding(16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.radius + 12.dp))
                    .background(Brush.linearGradient(listOf(p.primary, p.accent)))
                    .padding(24.dp),
            ) {
                Text("${r.year}", color = p.onPrimary, fontWeight = FontWeight.Black, fontSize = 56.sp)
                Text("твой год в Steam", color = p.onPrimary.copy(alpha = 0.85f), fontSize = 16.sp)
                Spacer(Modifier.height(18.dp))
                Row {
                    YearStat("${countUp(r.playedGames.size)}", "игр запускал", Modifier.weight(1f))
                    YearStat("${countUp(r.achievements)}", "ачивок", Modifier.weight(1f))
                    YearStat("${countUp(r.perfectGames)}", "на 100%", Modifier.weight(1f))
                }
            }
        }
        if (top.isNotEmpty()) {
            item { SectionHeader("Главные игры года") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(top, key = { _, g -> g.appId }) { i, g ->
                        Box(
                            Modifier
                                .enterAnim(i)
                                .width(130.dp)
                                .aspectRatio(600f / 900f)
                                .clip(RoundedCornerShape(p.radius + 4.dp)),
                        ) {
                            GameImage(g.portraitUrls, Modifier.fillMaxSize(), title = g.name)
                            Text(
                                "#${i + 1}",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        if (r.achievementsByGame.isNotEmpty()) {
            item { SectionHeader("Больше всего ачивок в") }
            items(r.achievementsByGame) { (game, count) ->
                Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    Text(game, color = p.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$count", color = p.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Text(
                "Steam не отдаёт часы по годам, поэтому «игры года» — те, что ты запускал в этом году, по общим часам.",
                color = p.textMuted,
                fontSize = 11.sp,
                modifier = Modifier.padding(20.dp),
            )
        }
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                PillChip("Поделиться", true, Icons.Rounded.Share) { onShare(shareText) }
            }
        }
    }
}

@Composable
private fun YearStat(value: String, label: String, modifier: Modifier) {
    val p = palette
    Column(modifier) {
        Text(value, color = p.onPrimary, fontWeight = FontWeight.Black, fontSize = 26.sp)
        Text(label, color = p.onPrimary.copy(alpha = 0.8f), fontSize = 12.sp)
    }
}

// --------------------------------------------------------- friends activity

@Composable
fun ActivityScreen(nav: NavController) {
    val p = palette
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Активность друзей", onBack = { nav.popBackStack() })
        val k = keyed() ?: run { NeedLogin(); return@Column }
        val vm = rememberAsync("activity-${k.first}-${k.second.hashCode()}") { Graph.api.friendsActivity(k.first, k.second) }
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(6) { SkeletonBox(Modifier.fillMaxWidth().height(90.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                item {
                    Text(
                        "Кто сколько играл за последние 2 недели",
                        color = p.textMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                itemsIndexed(s.data, key = { _, a -> a.friend.steamId }) { i, a ->
                    Column(
                        Modifier
                            .enterAnim(i % 12)
                            .bounceClick { nav.navigate(Routes.friend(a.friend.steamId)) }
                            .padding(horizontal = 16.dp, vertical = 5.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(p.radius + 4.dp))
                            .background(p.surface)
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${i + 1}." },
                                fontSize = if (i < 3) 22.sp else 14.sp,
                                color = p.textMuted,
                                modifier = Modifier.width(34.dp),
                            )
                            AsyncImage(
                                model = a.friend.avatar,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(a.friend.name, color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(hoursText(a.minutes2w), color = p.primary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        a.games.take(3).forEach { g ->
                            Row(Modifier.padding(start = 34.dp, top = 2.dp)) {
                                Text("▸ ${g.name}", color = p.text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(hoursText(g.minutes2w), color = p.textMuted, fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (s.data.isEmpty()) {
                    item { Text("Друзья ничего не запускали последние 2 недели (или скрыли это).", color = p.textMuted, modifier = Modifier.padding(24.dp)) }
                }
            }
        }
    }
}

// ------------------------------------------------------------ news feed

private val feedDate = SimpleDateFormat("d MMM, HH:mm", Locale("ru"))

@Composable
fun NewsFeedScreen(nav: NavController) {
    val p = palette
    val uri = LocalUriHandler.current
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Новости моих игр", onBack = { nav.popBackStack() })
        val k = keyed() ?: run { NeedLogin(); return@Column }
        val vm = rememberAsync("feed-${k.first}-${k.second.hashCode()}") { Graph.api.myNewsFeed(k.first, k.second) }
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(6) { SkeletonBox(Modifier.fillMaxWidth().height(110.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
                itemsIndexed(s.data, key = { i, f -> "$i-" + f.news.url }) { i, f -> FeedCard(f, i % 10) { runCatching { uri.openUri(f.news.url) } } }
                if (s.data.isEmpty()) item { Text("Новостей нет.", color = p.textMuted, modifier = Modifier.padding(24.dp)) }
            }
        }
    }
}

@Composable
private fun FeedCard(f: FeedItem, index: Int, onClick: () -> Unit) {
    val p = palette
    Row(
        Modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(12.dp),
    ) {
        GameImage(
            Img.defaults(f.appId),
            Modifier
                .width(90.dp)
                .aspectRatio(460f / 215f)
                .clip(RoundedCornerShape(p.radius)),
            title = f.game,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${f.game} · ${feedDate.format(Date(f.news.date * 1000))}", color = p.primary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(f.news.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (f.news.text.isNotBlank()) {
                Text(f.news.text, color = p.textMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
