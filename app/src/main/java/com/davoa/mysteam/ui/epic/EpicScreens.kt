package com.davoa.mysteam.ui.epic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.EpicGame
import com.davoa.mysteam.data.EpicHistoryItem
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateTime = DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale("ru")).withZone(ZoneId.systemDefault())
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")).withZone(ZoneId.systemDefault())
private val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru")).withZone(ZoneId.systemDefault())

private val EPIC_BADGE = Color(0xFF2A2A2A)

@Composable
private fun rememberNow(): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = Instant.now()
        }
    }
    return now
}

private fun left(now: Instant, target: Instant?): String {
    if (target == null) return ""
    val d = Duration.between(now, target)
    if (d.isNegative) return "уже"
    val days = d.toDays()
    val h = d.toHours() % 24
    val m = d.toMinutes() % 60
    val s = d.seconds % 60
    return if (days > 0) "${days} д ${h} ч ${m} мин" else String.format(Locale.US, "%02d:%02d:%02d", d.toHours(), m, s)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpicScreen(nav: NavController) {
    val p = palette
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val lang by Graph.prefs.language.collectAsState()
    val cc by Graph.prefs.region.collectAsState()
    val notify by Graph.prefs.notifyEpic.collectAsState()
    val vm = rememberAsync("epic-$cc-$lang") { Graph.epic.now() }
    val now = rememberNow()

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Epic Games: бесплатно", onBack = null) {
            RoundIconButton(if (notify) Icons.Rounded.Notifications else Icons.Rounded.NotificationsOff) {
                val on = !notify
                Graph.prefs.setNotifyEpic(on)
                android.widget.Toast.makeText(
                    context,
                    if (on) "Пришлю пуш, когда Epic начнёт новую раздачу" else "Уведомления о раздачах Epic выключены",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
                if (on) com.davoa.mysteam.work.DealsWorker.runNow(context)
            }
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Icons.Rounded.History) { nav.navigate(Routes.EPIC_HISTORY) }
        }
        PullToRefreshBox(isRefreshing = vm.refreshing, onRefresh = { vm.load(refresh = true) }, modifier = Modifier.fillMaxSize()) {
            when (val s = vm.state) {
                is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SkeletonBox(Modifier.fillMaxWidth().height(240.dp))
                    SkeletonBox(Modifier.fillMaxWidth().height(140.dp))
                }
                is Load.Error -> ErrorView(s.message) { vm.load() }
                is Load.Ready -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
                    val data = s.data
                    val nextDrop = data.upcoming.mapNotNull { it.start }.minOrNull() ?: data.current.mapNotNull { it.end }.minOrNull()
                    if (nextDrop != null) {
                        item { NextDropBanner(nextDrop, now) }
                    }
                    item { SectionHeader("Забирай сейчас") }
                    if (data.current.isEmpty()) {
                        item { Text("Сейчас бесплатных игр нет — загляни в четверг.", color = p.textMuted, modifier = Modifier.padding(20.dp)) }
                    }
                    itemsIndexed(data.current, key = { _, g -> "now-" + g.id }) { i, g ->
                        CurrentCard(g, now, i) { g.link?.let { runCatching { uri.openUri(it) } } }
                    }
                    if (data.upcoming.isNotEmpty()) {
                        item { SectionHeader("Следующие") }
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(data.upcoming, key = { _, g -> "next-" + g.id }) { i, g ->
                                    UpcomingCard(g, now, i) { g.link?.let { runCatching { uri.openUri(it) } } }
                                }
                            }
                        }
                    }
                    item { CalendarStrip(data.current + data.upcoming, now) }
                    item {
                        Row(
                            Modifier
                                .bounceClick { nav.navigate(Routes.EPIC_HISTORY) }
                                .padding(16.dp)
                                .fillMaxWidth()
                                .clip(p.shape(6))
                                .background(Brush.horizontalGradient(listOf(p.primary.copy(alpha = 0.25f), p.accent.copy(alpha = 0.18f))))
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.History, null, tint = p.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Вся история раздач", color = p.text, fontWeight = FontWeight.Bold)
                                Text("Каждая бесплатная игра Epic с декабря 2018", color = p.textMuted, fontSize = 12.sp)
                            }
                            Text("→", color = p.primary, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        }
                    }
                    item {
                        Text(
                            "Игры из раздачи остаются у тебя навсегда, если забрать их в аккаунт Epic до конца акции.",
                            color = p.textMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NextDropBanner(at: Instant, now: Instant) {
    val p = palette
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(p.shape(6))
            .background(p.surface)
            .border(1.dp, p.primary.copy(alpha = 0.5f), p.shape(6))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Следующая раздача", color = p.textMuted, fontSize = 12.sp)
            Text(dateTime.format(at), color = p.text, fontWeight = FontWeight.Bold)
        }
        AnimatedContent(
            targetState = left(now, at),
            transitionSpec = { (slideInVertically { -it / 2 } + fadeIn()) togetherWith (slideOutVertically { it / 2 } + fadeOut()) },
            label = "drop",
        ) { t ->
            Text(t, color = p.primary, fontWeight = FontWeight.Black, fontSize = 18.sp)
        }
    }
}

@Composable
private fun CurrentCard(g: EpicGame, now: Instant, index: Int, onClaim: () -> Unit) {
    val p = palette
    Column(
        Modifier
            .enterAnim(index)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(p.shape(10))
            .background(p.surface),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            GameImage(listOfNotNull(g.image, g.tallImage), Modifier.fillMaxSize(), title = g.title)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))),
            )
            Text(
                "БЕСПЛАТНО",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(p.pill())
                    .background(Color(0xFF0078F2))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp),
            ) {
                Text(g.title, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (g.originalPrice != null) {
                    Text(g.originalPrice, color = Color.White.copy(alpha = 0.7f), textDecoration = TextDecoration.LineThrough, fontSize = 13.sp)
                }
            }
        }
        Column(Modifier.padding(14.dp)) {
            if (g.description.isNotBlank()) {
                Text(g.description, color = p.textMuted, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Успей до ${g.end?.let { dateTime.format(it) } ?: "—"}", color = p.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("осталось ${left(now, g.end)}", color = p.accent, fontSize = 12.sp)
                }
                Text(
                    "Забрать в Epic",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .bounceClick(onClaim)
                        .clip(p.shape(4))
                        .background(Color(0xFF0078F2))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun UpcomingCard(g: EpicGame, now: Instant, index: Int, onClick: () -> Unit) {
    val p = palette
    Column(
        Modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .width(220.dp)
            .clip(p.shape(6))
            .background(p.surface),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            if (g.mystery) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(listOf(p.primary, p.accent))),
                    contentAlignment = Alignment.Center,
                ) { Text("?", color = Color.White, fontWeight = FontWeight.Black, fontSize = 48.sp) }
            } else {
                GameImage(listOfNotNull(g.image, g.tallImage), Modifier.fillMaxSize(), title = g.title)
            }
        }
        Column(Modifier.padding(10.dp)) {
            Text(if (g.mystery) "Игра-сюрприз" else g.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("с ${g.start?.let { dateTime.format(it) } ?: "—"}", color = p.textMuted, fontSize = 12.sp)
            Text("через ${left(now, g.start)}", color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A week-by-week strip: what is free now and what comes next. */
@Composable
private fun CalendarStrip(games: List<EpicGame>, now: Instant) {
    val p = palette
    val days = DateTimeFormatter.ofPattern("d MMM", Locale("ru")).withZone(ZoneId.systemDefault())
    val weeks = games.filter { it.start != null }.groupBy { it.start!! }.toSortedMap()
    if (weeks.isEmpty()) return
    Column {
        SectionHeader("Календарь раздач")
        weeks.entries.forEachIndexed { i, (start, list) ->
            val end = list.mapNotNull { it.end }.maxOrNull()
            val active = !start.isAfter(now) && (end == null || end.isAfter(now))
            Row(
                Modifier
                    .enterAnim(i)
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(if (active) p.accent else p.primary.copy(alpha = 0.5f)),
                    )
                    Text(days.format(start), color = p.textMuted, fontSize = 11.sp)
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clip(p.shape(4))
                        .background(if (active) p.accent.copy(alpha = 0.12f) else p.surface)
                        .padding(12.dp),
                ) {
                    Text(
                        if (active) "Сейчас · до ${end?.let { days.format(it) } ?: ""}" else "Скоро · до ${end?.let { days.format(it) } ?: ""}",
                        color = if (active) p.accent else p.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    list.forEach { g ->
                        Text(if (g.mystery) "Игра-сюрприз" else g.title, color = p.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------- history

@Composable
fun EpicHistoryScreen(nav: NavController) {
    val p = palette
    val uri = LocalUriHandler.current
    val vm = rememberAsync("epic-history") { Graph.epic.history() }
    var query by rememberSaveable { mutableStateOf("") }
    var year by rememberSaveable { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("История раздач Epic", onBack = { nav.popBackStack() })
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(6) { SkeletonBox(Modifier.fillMaxWidth().height(70.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> {
                val all = s.data.games
                val zone = ZoneId.systemDefault()
                val years = remember(all) { all.mapNotNull { it.firstFree?.atZone(zone)?.year }.distinct().sortedDescending() }
                val shown = remember(all, query, year) {
                    val q = query.trim().lowercase()
                    all.filter { g ->
                        (q.isEmpty() || g.title.lowercase().contains(q)) &&
                            (year == null || g.firstFree?.atZone(zone)?.year == year)
                    }
                }
                val grouped = remember(shown) {
                    shown.groupBy { g -> g.firstFree?.let { monthYear.format(it).replaceFirstChar { c -> c.uppercase() } } ?: "Без даты" }
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
                    item {
                        Row(
                            Modifier
                                .padding(16.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HistStat("${countUp(all.size)}", "игр раздано", Modifier.weight(1f))
                            val first = all.mapNotNull { it.firstFree }.minOrNull()
                            HistStat(first?.atZone(zone)?.year?.toString() ?: "2018", "с какого года", Modifier.weight(1f))
                            val value = s.data.totalValue
                            HistStat(
                                if (value != null) "${formatNumber(value.toInt())} ${s.data.currency.orEmpty()}" else "—",
                                "общая цена",
                                Modifier.weight(1f),
                            )
                        }
                    }
                    item {
                        Row(
                            Modifier
                                .padding(horizontal = 16.dp)
                                .fillMaxWidth()
                                .clip(p.shape(8))
                                .background(p.surface)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = p.primary)
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                if (query.isEmpty()) Text("Найти игру в истории", color = p.textMuted)
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = p.text),
                                    cursorBrush = SolidColor(p.primary),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item { PillChip("Все годы", year == null) { year = null } }
                            items(years) { y -> PillChip("$y", year == y) { year = y } }
                        }
                    }
                    item {
                        Text("Найдено: ${shown.size}", color = p.textMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 20.dp))
                    }
                    grouped.forEach { (month, list) ->
                        item(key = "m-$month") { SectionHeader(month) }
                        itemsIndexed(list, key = { _, g -> "h-" + g.id + g.firstFree }) { i, g ->
                            HistoryRow(g, i % 10) { g.link?.let { runCatching { uri.openUri(it) } } }
                        }
                    }
                    item {
                        Text(
                            "История берётся из открытого архива evenwebb/epic-free-games-scraper (данные Epic, фанатский проект) и дополняется раздачами, которые видело само приложение.",
                            color = p.textMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistStat(value: String, label: String, modifier: Modifier) {
    val p = palette
    Column(
        modifier
            .clip(p.shape(4))
            .background(p.surface)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = p.text, fontWeight = FontWeight.Black, fontSize = 17.sp, maxLines = 1)
        Text(label, color = p.textMuted, fontSize = 11.sp)
    }
}

@Composable
private fun HistoryRow(g: EpicHistoryItem, index: Int, onClick: () -> Unit) {
    val p = palette
    Row(
        Modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(p.shape(4))
            .background(p.surface)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameImage(
            listOfNotNull(g.image),
            Modifier
                .width(112.dp)
                .aspectRatio(16f / 9f)
                .clip(p.shape(0)),
            title = g.title,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(g.title, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    g.firstFree?.let { dayMonthYear.format(it) },
                    g.seller,
                ).joinToString(" · "),
                color = p.textMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (g.price != null && g.price > 0) {
                    Text(
                        String.format(Locale.US, "%.2f %s", g.price, g.currency.orEmpty()),
                        color = p.textMuted,
                        fontSize = 11.sp,
                        textDecoration = TextDecoration.LineThrough,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                if (g.times > 1) {
                    Text("раздавали ${g.times} раза", color = p.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
