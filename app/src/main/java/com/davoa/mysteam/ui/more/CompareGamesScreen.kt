package com.davoa.mysteam.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.GameDetails
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.PcCheck
import com.davoa.mysteam.data.ReviewsInfo
import com.davoa.mysteam.data.SteamApi
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

private data class CompareData(val d: GameDetails, val reviews: ReviewsInfo?, val players: Int?)

/** Two games side by side: price, rating, requirements and more. */
@Composable
fun CompareGamesScreen(nav: NavController, firstId: Int) {
    val p = palette
    var left by rememberSaveable { mutableStateOf(firstId.takeIf { it > 0 }) }
    var right by rememberSaveable { mutableStateOf<Int?>(null) }
    var picking by remember { mutableStateOf<Int?>(null) } // 0 = left, 1 = right

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Сравнение игр", onBack = { nav.popBackStack() })
        val a = left?.let { id -> rememberAsync("cmpg-$id") { load(id) } }
        val b = right?.let { id -> rememberAsync("cmpg-$id") { load(id) } }
        val da = (a?.state as? Load.Ready)?.data
        val db = (b?.state as? Load.Ready)?.data
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Slot(left, da, Modifier.weight(1f)) { picking = 0 }
                Slot(right, db, Modifier.weight(1f)) { picking = 1 }
            }
            if (da != null && db != null) {
                Spacer(Modifier.height(12.dp))
                val pc = Graph.prefs.pc.collectAsState().value
                val pcA = remember(da, pc) { PcCheck.check(pc, da.d.reqMin?.let { SteamApi.htmlToText(it) }, da.d.reqRec?.let { SteamApi.htmlToText(it) }) }
                val pcB = remember(db, pc) { PcCheck.check(pc, db.d.reqMin?.let { SteamApi.htmlToText(it) }, db.d.reqRec?.let { SteamApi.htmlToText(it) }) }
                fun verdict(v: PcCheck.Verdict) = when (v) {
                    PcCheck.Verdict.RECOMMENDED -> "на высоких"
                    PcCheck.Verdict.MINIMUM -> "на минимальных"
                    PcCheck.Verdict.BELOW -> "не потянет"
                    PcCheck.Verdict.UNKNOWN -> "?"
                }
                CompareRow("Цена", price(da.d), price(db.d), better = cmp(da.d.priceCents, db.d.priceCents, lowerWins = true))
                CompareRow("Скидка", pct(da.d.discount), pct(db.d.discount), better = cmp(da.d.discount, db.d.discount))
                CompareRow(
                    "Отзывы",
                    da.reviews?.let { "${it.percent}%" } ?: "—",
                    db.reviews?.let { "${it.percent}%" } ?: "—",
                    better = cmp(da.reviews?.percent, db.reviews?.percent),
                )
                CompareRow(
                    "Кол-во отзывов",
                    da.reviews?.let { formatNumber(it.total) } ?: "—",
                    db.reviews?.let { formatNumber(it.total) } ?: "—",
                    better = cmp(da.reviews?.total, db.reviews?.total),
                )
                CompareRow("Metacritic", da.d.metacritic?.toString() ?: "—", db.d.metacritic?.toString() ?: "—", better = cmp(da.d.metacritic, db.d.metacritic))
                CompareRow(
                    "Играют сейчас",
                    da.players?.let { formatNumber(it) } ?: "—",
                    db.players?.let { formatNumber(it) } ?: "—",
                    better = cmp(da.players, db.players),
                )
                CompareRow("Дата выхода", da.d.releaseDate.ifBlank { "—" }, db.d.releaseDate.ifBlank { "—" }, better = 0)
                CompareRow("Жанры", da.d.genres.take(3).joinToString(", ").ifBlank { "—" }, db.d.genres.take(3).joinToString(", ").ifBlank { "—" }, better = 0)
                CompareRow("Разработчик", da.d.developers.firstOrNull() ?: "—", db.d.developers.firstOrNull() ?: "—", better = 0)
                CompareRow(
                    "Достижений",
                    da.d.achievementsTotal.takeIf { it > 0 }?.toString() ?: "—",
                    db.d.achievementsTotal.takeIf { it > 0 }?.toString() ?: "—",
                    better = 0,
                )
                CompareRow("DLC", da.d.dlc.size.toString(), db.d.dlc.size.toString(), better = 0)
                CompareRow("Мой ПК", verdict(pcA.verdict), verdict(pcB.verdict), better = cmp(pcA.verdict.ordinal, pcB.verdict.ordinal, lowerWins = true))
                CompareRow("Платформы", da.d.platforms.joinToString(", "), db.d.platforms.joinToString(", "), better = 0)
            } else {
                Text(
                    "Выбери две игры — сравню цену, отзывы, онлайн, требования и остальное.",
                    color = p.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                )
            }
        }
    }
    val slot = picking
    if (slot != null) {
        PickGameDialog(onDismiss = { picking = null }) { g ->
            if (slot == 0) left = g.appId else right = g.appId
            picking = null
        }
    }
}

private suspend fun load(id: Int): CompareData = coroutineScope {
    val d = async { Graph.api.details(id) }
    val r = async { runCatching { Graph.api.reviewSummary(id) }.getOrNull() }
    val pl = async { runCatching { Graph.api.players(id) }.getOrNull() }
    CompareData(d.await(), r.await(), pl.await())
}

private fun price(d: GameDetails) = when {
    d.isFree -> "Бесплатно"
    d.finalPrice != null -> d.finalPrice
    else -> "—"
}

private fun pct(v: Int) = if (v > 0) "-$v%" else "—"

/** -1 left is better, 1 right is better, 0 tie/unknown. */
private fun cmp(a: Int?, b: Int?, lowerWins: Boolean = false): Int {
    if (a == null || b == null || a == b) return 0
    val leftBetter = if (lowerWins) a < b else a > b
    return if (leftBetter) -1 else 1
}

@Composable
private fun Slot(id: Int?, data: CompareData?, modifier: Modifier, onPick: () -> Unit) {
    val p = palette
    Column(
        modifier
            .bounceClick(onPick)
            .clip(RoundedCornerShape(p.radius + 6.dp))
            .background(p.surface)
            .border(1.dp, p.outline, RoundedCornerShape(p.radius + 6.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (id == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(460f / 215f)
                    .clip(RoundedCornerShape(p.radius))
                    .background(p.surfaceHi),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, null, tint = p.primary, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text("Выбрать игру", color = p.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        } else {
            GameImage(
                listOfNotNull(data?.d?.header) + Img.defaults(id),
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(460f / 215f)
                    .clip(RoundedCornerShape(p.radius)),
                title = data?.d?.name,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                data?.d?.name ?: "…",
                color = p.text,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text("сменить", color = p.textMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun CompareRow(label: String, a: String, b: String, better: Int) {
    val p = palette
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(label, color = p.textMuted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, bottom = 3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Cell(a, better == -1, Modifier.weight(1f))
            Cell(b, better == 1, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Cell(text: String, win: Boolean, modifier: Modifier) {
    val p = palette
    Box(
        modifier
            .clip(RoundedCornerShape(p.radius + 2.dp))
            .background(if (win) p.positive.copy(alpha = 0.18f) else p.surface)
            .border(1.dp, if (win) p.positive.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(p.radius + 2.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text, color = p.text, fontSize = 14.sp, fontWeight = if (win) FontWeight.Bold else FontWeight.Normal)
    }
}

/** Small search dialog to pick a game from the store. */
@Composable
fun PickGameDialog(onDismiss: () -> Unit, onPick: (Game) -> Unit) {
    val p = palette
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Game>>(emptyList()) }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            results = emptyList()
            return@LaunchedEffect
        }
        delay(350)
        results = runCatching { Graph.api.search(query.trim()) }.getOrDefault(emptyList())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("Выбери игру", color = p.text) },
        text = {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.bg)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, null, tint = p.primary)
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Название", color = p.textMuted)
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
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(results, key = { it.appId }) { g ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(g) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GameImage(
                                g.images,
                                Modifier
                                    .width(80.dp)
                                    .aspectRatio(460f / 215f)
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(g.name, color = p.text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть", color = p.textMuted) } },
    )
}
