package com.davoa.mysteam.ui.game

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Achievement
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.theme.palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AchFilter(val title: String) {
    ALL("Все"),
    DONE("Получены"),
    LOCKED("Не получены"),
    RARE("Редкие"),
}

private val unlockFormat = SimpleDateFormat("d MMM yyyy", Locale("ru"))

@Composable
fun AchievementsScreen(nav: NavController, appId: Int) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val lang by Graph.prefs.language.collectAsState()
    val id = steamId
    val name = Graph.api.cachedDetails(appId)?.name ?: Graph.api.ownedGame(appId)?.name ?: "Достижения"

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(name, onBack = { nav.popBackStack() }) {
            RoundIconButton(Icons.Rounded.Storefront) {
                nav.navigate(com.davoa.mysteam.ui.nav.Routes.game(appId, "ach", null))
            }
        }
        if (id == null || key.isBlank()) {
            Text(
                "Чтобы видеть свои достижения, войди в Steam и добавь API ключ в настройках.",
                color = p.textMuted,
                modifier = Modifier.padding(24.dp),
            )
            return@Column
        }
        val vm = rememberAsync("ach-$appId-$id-${key.hashCode()}-$lang") { Graph.api.achievements(id, key, appId) }
        var filter by rememberSaveable { mutableStateOf(AchFilter.ALL) }

        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBox(Modifier.fillMaxWidth().height(130.dp))
                repeat(6) { SkeletonBox(Modifier.fillMaxWidth().height(70.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> {
                val all = s.data
                if (all.isEmpty()) {
                    Text("У этой игры нет достижений", color = p.textMuted, modifier = Modifier.padding(24.dp))
                    return@Column
                }
                val done = remember(all) { all.count { it.achieved } }
                val shown = remember(all, filter) {
                    when (filter) {
                        AchFilter.ALL -> all.sortedWith(compareByDescending<Achievement> { it.achieved }.thenByDescending { it.unlockTime })
                        AchFilter.DONE -> all.filter { it.achieved }.sortedByDescending { it.unlockTime }
                        AchFilter.LOCKED -> all.filter { !it.achieved }.sortedByDescending { it.globalPercent ?: 0f }
                        AchFilter.RARE -> all.sortedBy { it.globalPercent ?: 100f }
                    }
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 40.dp),
                ) {
                    item { ProgressHeader(done, all.size, Graph.api.ownedGame(appId)?.minutes) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(AchFilter.entries) { f ->
                                PillChip(f.title, filter == f) { filter = f }
                            }
                        }
                    }
                    itemsIndexed(shown, key = { _, a -> a.apiName }) { i, a ->
                        AchievementRow(a, i % 10, Modifier.animateItem())
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressHeader(done: Int, total: Int, minutes: Int?) {
    val p = palette
    val progress = remember { Animatable(0f) }
    LaunchedEffect(done, total) {
        progress.animateTo(if (total == 0) 0f else done / total.toFloat(), tween(1400, easing = FastOutSlowInEasing))
    }
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 8.dp))
            .background(Brush.linearGradient(listOf(p.primary.copy(alpha = 0.2f), p.accent.copy(alpha = 0.14f))))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(96.dp)
                .drawBehind {
                    val stroke = 10.dp.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke / 2, stroke / 2)
                    drawArc(p.surfaceHi, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    drawArc(
                        Brush.sweepGradient(listOf(p.primary, p.accent, p.primary)),
                        -90f,
                        360f * progress.value,
                        false,
                        topLeft,
                        arcSize,
                        style = Stroke(stroke, cap = StrokeCap.Round),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${(progress.value * 100).toInt()}%",
                color = p.text,
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
            )
        }
        Spacer(Modifier.width(18.dp))
        Column {
            Text("${countUp(done)} из $total", color = p.text, style = MaterialTheme.typography.headlineSmall)
            Text("достижений получено", color = p.textMuted, fontSize = 13.sp)
            if (minutes != null) {
                Spacer(Modifier.height(8.dp))
                Text(hoursText(minutes) + " в игре", color = p.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AchievementRow(a: Achievement, index: Int, modifier: Modifier) {
    val p = palette
    val rare = (a.globalPercent ?: 100f) < 10f
    val shape = RoundedCornerShape(p.radius + 4.dp)
    Row(
        modifier
            .enterAnim(index)
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(p.surface)
            .border(1.dp, if (a.achieved && rare) p.accent.copy(alpha = 0.7f) else p.outline, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            AsyncImage(
                model = if (a.achieved) a.icon else a.iconGray.ifBlank { a.icon },
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(p.radius))
                    .background(p.surfaceHi),
            )
            if (!a.achieved) {
                Icon(
                    Icons.Rounded.Lock,
                    null,
                    tint = p.text,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(p.bg)
                        .padding(3.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                a.name,
                color = if (a.achieved) p.text else p.text.copy(alpha = 0.75f),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (a.description.isNotBlank()) {
                Text(a.description, color = p.textMuted, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(4.dp))
            val parts = buildList {
                if (a.achieved && a.unlockTime > 0) add("Получено " + unlockFormat.format(Date(a.unlockTime * 1000)))
                a.globalPercent?.let { add(String.format(Locale.US, "есть у %.1f%% игроков", it)) }
            }
            if (parts.isNotEmpty()) {
                Text(parts.joinToString("  •  "), color = if (rare) p.accent else p.primary, fontSize = 11.sp)
            }
        }
    }
}
