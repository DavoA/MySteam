package com.davoa.mysteam.ui.extra

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Achievement
import com.davoa.mysteam.data.LibStats
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.game.hoursText
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import java.util.Locale

@Composable
fun StatsScreen(nav: NavController) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val id = steamId
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Моя статистика", onBack = { nav.popBackStack() })
        if (id == null || key.isBlank()) {
            Text("Нужны вход в Steam и API ключ в настройках.", color = p.textMuted, modifier = Modifier.padding(24.dp))
            return@Column
        }
        val vm = rememberAsync("stats-$id-${key.hashCode()}") { Graph.api.libStats(id, key) }
        when (val s = vm.state) {
            is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Считаю часы, жанры и редкие ачивки — это может занять полминуты…", color = p.textMuted, fontSize = 13.sp)
                repeat(4) { SkeletonBox(Modifier.fillMaxWidth().height(110.dp)) }
            }
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> StatsContent(s.data, nav)
        }
    }
}

@Composable
private fun StatsContent(st: LibStats, nav: NavController) {
    val p = palette
    LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
        item {
            Row(
                Modifier
                    .enterAnim(0)
                    .padding(16.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BigStat(formatNumber(countUp(st.totalMinutes / 60)), "часов всего", p.primary, Modifier.weight(1f))
                BigStat(formatNumber(countUp(st.games)), "игр", p.accent, Modifier.weight(1f))
            }
        }
        item {
            Row(
                Modifier
                    .enterAnim(1)
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BigStat(formatNumber(countUp(st.played)), "запускал", p.positive, Modifier.weight(1f))
                BigStat(formatNumber(countUp(st.unplayed)), "ни разу", p.negative, Modifier.weight(1f))
            }
        }
        if (st.value != null) {
            item {
                Column(
                    Modifier
                        .enterAnim(2)
                        .padding(16.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(p.radius + 6.dp))
                        .background(Brush.linearGradient(listOf(p.primary.copy(alpha = 0.22f), p.accent.copy(alpha = 0.16f))))
                        .padding(18.dp),
                ) {
                    Text("Библиотека стоит сейчас", color = p.textMuted, fontSize = 13.sp)
                    Text(st.value ?: "", color = p.text, style = MaterialTheme.typography.headlineMedium)
                    Text("по текущим ценам магазина, без бесплатных игр", color = p.textMuted, fontSize = 11.sp)
                }
            }
        }

        if (st.top.isNotEmpty()) {
            item { SectionHeader("Больше всего часов") }
            val max = st.top.maxOf { it.minutes }.coerceAtLeast(1)
            itemsIndexed(st.top, key = { _, g -> "top-" + g.appId }) { i, g ->
                BarRow(
                    label = g.name,
                    value = hoursText(g.minutes),
                    fraction = g.minutes / max.toFloat(),
                    index = i,
                    onClick = { nav.navigate(Routes.achievements(g.appId)) },
                )
            }
        }

        if (st.genres.isNotEmpty()) {
            item { SectionHeader("Любимые жанры") }
            val max = st.genres.maxOf { it.second }.coerceAtLeast(1)
            itemsIndexed(st.genres, key = { _, g -> "genre-" + g.first }) { i, (name, minutes) ->
                BarRow(name, hoursText(minutes), minutes / max.toFloat(), i, null)
            }
        }

        if (st.rare.isNotEmpty()) {
            item { SectionHeader("Самые редкие ачивки") }
            itemsIndexed(st.rare, key = { i, r -> "rare-$i-" + r.second.apiName }) { i, (game, a) ->
                RareRow(game, a, i)
            }
        }
    }
}

@Composable
private fun BigStat(value: String, label: String, color: Color, modifier: Modifier) {
    val p = palette
    Column(
        modifier
            .clip(RoundedCornerShape(p.radius + 6.dp))
            .background(p.surface)
            .padding(18.dp),
    ) {
        Text(value, color = color, fontWeight = FontWeight.Black, fontSize = 28.sp, maxLines = 1)
        Text(label, color = p.textMuted, fontSize = 13.sp)
    }
}

@Composable
private fun BarRow(label: String, value: String, fraction: Float, index: Int, onClick: (() -> Unit)?) {
    val p = palette
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) {
        kotlinx.coroutines.delay(index * 60L)
        anim.animateTo(fraction, tween(900, easing = FastOutSlowInEasing))
    }
    val base = Modifier
        .padding(horizontal = 16.dp, vertical = 5.dp)
        .fillMaxWidth()
    Column(if (onClick != null) Modifier.bounceClick(onClick).then(base) else base) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(value, color = p.textMuted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(p.surfaceHi),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(anim.value)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(p.primary, p.accent))),
            )
        }
    }
}

@Composable
private fun RareRow(game: String, a: Achievement, index: Int) {
    val p = palette
    Row(
        Modifier
            .enterAnim(index)
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = a.icon,
            contentDescription = null,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(p.radius))
                .background(p.surfaceHi),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(a.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(game, color = p.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            String.format(Locale.US, "%.1f%%", a.globalPercent ?: 0f),
            color = p.accent,
            fontWeight = FontWeight.Black,
        )
    }
}
