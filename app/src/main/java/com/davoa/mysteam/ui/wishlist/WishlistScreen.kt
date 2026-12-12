package com.davoa.mysteam.ui.wishlist

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.unit.sp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.profile.LoginPrompt
import com.davoa.mysteam.ui.theme.palette

private enum class WishSort(val title: String) {
    ORDER("Мой порядок"),
    DISCOUNT("Скидка"),
    PRICE("Цена"),
    NAME("Название"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WishlistScreen(nav: NavController) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val cc by Graph.prefs.region.collectAsState()
    val lang by Graph.prefs.language.collectAsState()

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Вишлист", onBack = null)
        val id = steamId
        if (id == null) {
            LoginPrompt(
                nav,
                title = "Твой вишлист",
                subtitle = "Войди через Steam, чтобы видеть желаемые игры и скидки на них",
            )
            return@Column
        }
        val vm = rememberAsync("wish-$id-$cc-$lang") { Graph.api.wishlistGames(id) }
        // Auto-refresh: when a game is added/removed in the app, and each time you open the tab
        val changes by Graph.api.wishlistChanges.collectAsState()
        LaunchedEffect(changes) {
            if (changes > 0) {
                kotlinx.coroutines.delay(1500)
                vm.load(refresh = true)
            }
        }
        LaunchedEffect(Unit) {
            if (vm.state is Load.Ready) vm.load(refresh = true)
        }
        var sort by rememberSaveable { mutableStateOf(WishSort.ORDER) }
        var onlySale by rememberSaveable { mutableStateOf(false) }

        PullToRefreshBox(
            isRefreshing = vm.refreshing,
            onRefresh = { vm.load(refresh = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val s = vm.state) {
                is Load.Loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(6) { SkeletonBox(Modifier.fillMaxWidth().height(84.dp)) }
                }
                is Load.Error -> ErrorView(s.message) { vm.load() }
                is Load.Ready -> {
                    val all = remember(s.data, changes) {
                        val snapshot = Graph.api.wishlistSnapshot()
                        if (snapshot == null) s.data else s.data.filter { it.appId in snapshot }
                    }
                    if (all.isEmpty()) {
                        Text(
                            "Вишлист пуст или скрыт настройками приватности Steam.",
                            color = p.textMuted,
                            modifier = Modifier.padding(24.dp),
                        )
                    } else {
                        val shown = remember(all, sort, onlySale) {
                            val filtered = if (onlySale) all.filter { it.discount > 0 } else all
                            when (sort) {
                                WishSort.ORDER -> filtered
                                WishSort.DISCOUNT -> filtered.sortedByDescending { it.discount }
                                WishSort.PRICE -> filtered.sortedBy { it.priceCents ?: Int.MAX_VALUE }
                                WishSort.NAME -> filtered.sortedBy { it.name.lowercase() }
                            }
                        }
                        val onSale = remember(all) { all.count { it.discount > 0 } }
                        val plan by Graph.local.plan.collectAsState()
                        val planned = all.filter { it.appId in plan }
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 120.dp),
                        ) {
                            item {
                                WishSummary(all.size, onSale)
                            }
                            item { BudgetCard(planned) }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(bottom = 8.dp),
                                ) {
                                    item {
                                        PillChip("Со скидкой", onlySale, Icons.Rounded.LocalOffer) { onlySale = !onlySale }
                                    }
                                    items(WishSort.entries) { option ->
                                        PillChip(option.title, sort == option) { sort = option }
                                    }
                                }
                            }
                            items(shown, key = { it.appId }) { g ->
                                WishRow(g, g.appId in plan, Modifier.animateItem()) {
                                    nav.navigate(Routes.game(g.appId, "wish", g.images.firstOrNull()))
                                }
                            }
                            if (shown.isEmpty()) {
                                item {
                                    Text(
                                        "Сейчас ничего из вишлиста не со скидкой",
                                        color = p.textMuted,
                                        modifier = Modifier.padding(24.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WishSummary(total: Int, onSale: Int) {
    val p = palette
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SummaryTile("${countUp(total)}", "игр в списке", p.primary, Modifier.weight(1f))
        SummaryTile("${countUp(onSale)}", "со скидкой", p.discountBg, Modifier.weight(1f))
    }
}

@Composable
private fun SummaryTile(value: String, label: String, color: Color, modifier: Modifier) {
    val p = palette
    Column(
        modifier
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(p.radius + 4.dp))
            .padding(14.dp),
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "summary",
        ) { v ->
            Text(v, color = p.text, style = MaterialTheme.typography.headlineSmall)
        }
        Text(label, color = p.textMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun WishRow(game: Game, planned: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val p = palette
    var fetchedName by remember(game.appId) { mutableStateOf<String?>(null) }
    if (game.name.isBlank()) {
        LaunchedEffect(game.appId) {
            fetchedName = runCatching { Graph.api.details(game.appId).name }.getOrNull()
        }
    }
    val name = game.name.ifBlank { fetchedName ?: "…" }
    val shape = RoundedCornerShape(p.radius + 4.dp)
    Row(
        modifier
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(p.surface)
            .border(1.dp, if (game.discount > 0) p.discountBg.copy(alpha = 0.7f) else p.outline, shape)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameImage(
            game.images,
            Modifier
                .width(128.dp)
                .aspectRatio(460f / 215f)
                .sharedImage("img-wish-${game.appId}")
                .clip(RoundedCornerShape(p.radius)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                color = p.text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            PriceTag(game)
        }
        Icon(
            if (planned) Icons.Rounded.ShoppingCart else Icons.Rounded.AddShoppingCart,
            "План покупок",
            tint = if (planned) p.primary else p.textMuted,
            modifier = Modifier
                .clip(CircleShape)
                .clickable { Graph.local.togglePlan(game.appId) }
                .padding(8.dp),
        )
    }
}

/** Sum of the games you plan to buy, at today's prices. */
@Composable
private fun BudgetCard(planned: List<Game>) {
    val p = palette
    val shape = RoundedCornerShape(p.radius + 6.dp)
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(p.surface)
            .border(1.dp, p.primary.copy(alpha = 0.4f), shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ShoppingCart, null, tint = p.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("План покупок", color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("${planned.size} игр", color = p.textMuted, fontSize = 13.sp)
        }
        if (planned.isEmpty()) {
            Text(
                "Нажми на тележку у игры, чтобы добавить её в план — тут посчитается сумма.",
                color = p.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            val cents = planned.sumOf { it.priceCents ?: 0 }
            val sample = planned.firstOrNull { it.finalPrice != null }?.finalPrice.orEmpty()
            val symbol = sample.filter { !it.isDigit() && it != '.' && it != ',' && it != ' ' }.ifBlank { "" }
            val sum = String.format(java.util.Locale.US, "%.2f", cents / 100.0)
            val total = if (sample.trim().firstOrNull()?.isDigit() == false) "$symbol$sum" else "$sum $symbol"
            val saved = planned.sumOf { g ->
                val c = g.priceCents ?: 0
                if (g.discount in 1..99) (c * 100 / (100 - g.discount)) - c else 0
            }
            Spacer(Modifier.height(6.dp))
            Text("Итого сейчас: ${total.trim()}", color = p.text, fontWeight = FontWeight.Black, fontSize = 20.sp)
            if (saved > 0) {
                Text(
                    "Экономия на скидках: ${String.format(java.util.Locale.US, "%.2f", saved / 100.0)} $symbol".trim(),
                    color = p.positive,
                    fontSize = 13.sp,
                )
            }
        }
    }
}
