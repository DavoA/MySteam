package com.davoa.mysteam.ui.game

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Backlog
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.GameDetails
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.SteamApi
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Heart that adds the game to / removes it from the real Steam wishlist. */
@Composable
fun WishlistHeart(appId: Int) {
    val p = palette
    val context = LocalContext.current
    val steamId by Graph.prefs.steamId.collectAsState()
    val scope = rememberCoroutineScope()
    var on by remember(appId) { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    val id = steamId
    LaunchedEffect(appId, id) {
        on = if (id == null) false else runCatching { Graph.api.isWishlisted(id, appId) }.getOrNull()
    }
    val pop = remember { Animatable(1f) }
    RoundIconButton(
        if (on == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
        modifier = Modifier.graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        },
        tint = if (on == true) p.negative else p.text,
    ) {
        if (busy) return@RoundIconButton
        if (id == null) {
            Toast.makeText(context, "Сначала войди в Steam в профиле", Toast.LENGTH_SHORT).show()
            return@RoundIconButton
        }
        val target = on != true
        busy = true
        scope.launch {
            try {
                Graph.api.setWishlisted(appId, target)
                on = target
                pop.snapTo(0.6f)
                pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 400f))
                Toast.makeText(context, if (target) "Добавлено в вишлист Steam" else "Убрано из вишлиста", Toast.LENGTH_SHORT).show()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(context, friendly(e), Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }
}

/** Backlog status, shelves and compare, under the title. */
@Composable
fun GameActions(d: GameDetails, onCompare: () -> Unit) {
    val p = palette
    val backlog by Graph.local.backlog.collectAsState()
    val shelves by Graph.local.shelves.collectAsState()
    val status = backlog[d.appId]
    var statusMenu by remember { mutableStateOf(false) }
    var shelfDialog by remember { mutableStateOf(false) }
    val onShelves = shelves.count { d.appId in it.appIds }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            PillChip(status?.title ?: "Статус", status != null, Icons.Rounded.Flag) { statusMenu = true }
        }
        item {
            PillChip(
                if (onShelves == 0) "На полку" else "Полок: $onShelves",
                onShelves > 0,
                if (onShelves > 0) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
            ) { shelfDialog = true }
        }
        item { PillChip("Сравнить", false, Icons.Rounded.CompareArrows, onClick = onCompare) }
    }
    if (statusMenu) {
        AlertDialog(
            onDismissRequest = { statusMenu = false },
            containerColor = p.surface,
            title = { Text("Статус игры", color = p.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Backlog.entries.forEach { b ->
                        PillChip(b.title, status == b) {
                            Graph.local.setBacklog(d.appId, b)
                            statusMenu = false
                        }
                    }
                    if (status != null) {
                        PillChip("Убрать статус", false) {
                            Graph.local.setBacklog(d.appId, null)
                            statusMenu = false
                        }
                    }
                }
            },
            confirmButton = {},
        )
    }
    if (shelfDialog) {
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { shelfDialog = false },
            containerColor = p.surface,
            title = { Text("Полки", color = p.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (shelves.isEmpty()) Text("Полок пока нет — создай первую.", color = p.textMuted, fontSize = 13.sp)
                    shelves.forEach { s ->
                        PillChip(s.name, d.appId in s.appIds) { Graph.local.toggleOnShelf(s.id, d.appId) }
                    }
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it.take(40) },
                        label = { Text("Новая полка") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val s = Graph.local.addShelf(newName.trim())
                        Graph.local.toggleOnShelf(s.id, d.appId)
                        newName = ""
                    },
                ) { Text("Создать", color = p.primary) }
            },
            dismissButton = { TextButton(onClick = { shelfDialog = false }) { Text("Готово", color = p.textMuted) } },
        )
    }
}

private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale("ru"))

/** Line chart of prices this app has seen for the game. */
@Composable
fun PriceHistoryCard(appId: Int) {
    val p = palette
    val history = remember(appId) { Graph.local.priceHistory(appId) } ?: return
    val (currency, points) = history
    if (points.size < 2) {
        Text(
            "История цены начнёт собираться: приложение запоминает цену каждый день, когда видит игру.",
            color = p.textMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
        )
        return
    }
    val min = points.minOf { it.cents }
    val max = points.maxOf { it.cents }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(1200, easing = FastOutSlowInEasing)) }
    Column {
        SectionHeader("История цены")
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(p.shape(6))
                .background(p.surface)
                .padding(16.dp),
        ) {
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Минимум", color = p.textMuted, fontSize = 11.sp)
                    Text(SteamApi.formatCents(min, currency), color = p.positive, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Максимум", color = p.textMuted, fontSize = 11.sp)
                    Text(SteamApi.formatCents(max, currency), color = p.text, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text("Сейчас", color = p.textMuted, fontSize = 11.sp)
                    Text(SteamApi.formatCents(points.last().cents, currency), color = p.primary, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .drawBehind {
                        val range = (max - min).coerceAtLeast(1)
                        val stepX = size.width / (points.size - 1)
                        val path = Path()
                        val visible = (points.size * progress.value).toInt().coerceIn(2, points.size)
                        for (i in 0 until visible) {
                            val x = i * stepX
                            val y = size.height - (points[i].cents - min) / range.toFloat() * (size.height - 8f) - 4f
                            if (i == 0) path.moveTo(x, y) else {
                                val prevY = size.height - (points[i - 1].cents - min) / range.toFloat() * (size.height - 8f) - 4f
                                path.lineTo(x, prevY)
                                path.lineTo(x, y)
                            }
                        }
                        drawPath(
                            path,
                            Brush.horizontalGradient(listOf(p.primary, p.accent)),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                        )
                        drawLine(p.outline, Offset(0f, size.height), Offset(size.width, size.height), 1f)
                    },
            )
            Spacer(Modifier.height(6.dp))
            Row {
                Text(points.first().day.format(shortDate), color = p.textMuted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                Text(points.last().day.format(shortDate), color = p.textMuted, fontSize = 11.sp)
            }
        }
    }
}

/** Prices of this game in other Steam regions (loaded on demand). */
@Composable
fun RegionPricesCard(appId: Int) {
    val p = palette
    var open by remember { mutableStateOf(false) }
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(p.shape(4))
            .background(p.surface),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { open = !open }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Цены в других регионах", color = p.text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val rot by animateFloatAsState(if (open) 180f else 0f, label = "rot")
            Icon(
                Icons.Rounded.ExpandMore,
                null,
                tint = p.textMuted,
                modifier = Modifier.graphicsLayer { rotationZ = rot },
            )
        }
        if (open) {
            val vm = rememberAsync("regions-$appId") { Graph.api.regionPrices(appId) }
            when (val s = vm.state) {
                is Load.Loading -> SkeletonBox(Modifier.padding(16.dp).fillMaxWidth().height(80.dp))
                is Load.Error -> ErrorView(s.message) { vm.load() }
                is Load.Ready -> Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                    s.data.forEach { r ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.title, color = p.textMuted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            if (r.discount > 0) {
                                Text("-${r.discount}%  ", color = p.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(r.price ?: "нет в продаже", color = p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        "Купить в чужом регионе Steam обычно не даёт — это просто для сравнения.",
                        color = p.textMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SimilarRow(appId: Int, onOpen: (Game) -> Unit) {
    val vm = rememberAsync("similar-$appId") { Graph.api.similar(appId) }
    val list = (vm.state as? Load.Ready)?.data.orEmpty()
    if (list.isEmpty()) return
    Column {
        SectionHeader("Похожие игры")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(list, key = { _, g -> g.appId }) { i, g ->
                GameCapsule(g, "rel", i, width = 200.dp) { onOpen(g) }
            }
        }
    }
}

@Composable
fun GuidesRow(appId: Int, onOpen: (String) -> Unit) {
    val p = palette
    val vm = rememberAsync("guides-$appId") { Graph.api.guides(appId) }
    val list = (vm.state as? Load.Ready)?.data.orEmpty()
    if (list.isEmpty()) return
    Column {
        SectionHeader("Руководства сообщества")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(list, key = { _, g -> g.url }) { i, g ->
                Column(
                    Modifier
                        .enterAnim(i)
                        .bounceClick { onOpen(g.url) }
                        .width(220.dp)
                        .clip(p.shape(4))
                        .background(p.surface),
                ) {
                    GameImage(
                        listOfNotNull(g.image),
                        Modifier
                            .fillMaxWidth()
                            .height(110.dp),
                        title = g.title,
                    )
                    Column(Modifier.padding(10.dp)) {
                        Text(
                            g.title,
                            color = p.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        if (g.description.isNotBlank()) {
                            Text(
                                g.description,
                                color = p.textMuted,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
