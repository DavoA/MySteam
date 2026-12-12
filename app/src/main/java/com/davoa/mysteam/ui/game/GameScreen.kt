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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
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
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.GameDetails
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.Review
import com.davoa.mysteam.data.ReviewsInfo
import com.davoa.mysteam.data.SteamApi
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GameScreen(nav: NavController, appId: Int, tag: String, img: String) {
    val p = palette
    val cc by Graph.prefs.region.collectAsState()
    val lang by Graph.prefs.language.collectAsState()
    val detailsVm = rememberAsync("game-$appId-$cc-$lang") { Graph.api.details(appId) }
    val reviewsVm = rememberAsync("reviews-$appId") { Graph.api.reviews(appId) }
    val playersVm = rememberAsync("players-$appId") { Graph.api.players(appId) }
    val details = (detailsVm.state as? Load.Ready)?.data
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
                    reviews = reviewsVm.state,
                    players = playersVm.state,
                    onShot = { i -> nav.navigate(Routes.viewer(appId, i)) },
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
    reviews: Load<ReviewsInfo>,
    players: Load<Int?>,
    onShot: (Int) -> Unit,
) {
    item(key = "title") { TitleBlock(d) }
    item(key = "stats") { StatsRow(d, reviews, players) }
    if (d.screenshots.isNotEmpty()) {
        item(key = "shots") {
            Column {
                SectionHeader("Скриншоты")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(d.screenshots) { i, shot ->
                        GameImage(
                            listOf(shot.thumb, shot.full),
                            Modifier
                                .enterAnim(i)
                                .bounceClick { onShot(i) }
                                .width(260.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(palette.radius)),
                        )
                    }
                }
            }
        }
    }
    item(key = "about") { AboutBlock(d) }
    item(key = "info") { InfoCard(d) }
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
    item(key = "reviewsHeader") { ReviewsHeader(reviews) }
    if (reviews is Load.Ready) {
        itemsIndexed(reviews.data.reviews.take(8), key = { i, _ -> "review-$i" }) { i, r -> ReviewCard(r, i) }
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

@Composable
private fun ReviewsHeader(reviews: Load<ReviewsInfo>) {
    val p = palette
    Column {
        SectionHeader("Отзывы игроков")
        val r = (reviews as? Load.Ready)?.data ?: return@Column
        if (r.total == 0) {
            Text("Отзывов пока нет", color = p.textMuted, modifier = Modifier.padding(horizontal = 20.dp))
            return@Column
        }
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
        Spacer(Modifier.height(8.dp))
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
            "${dateFormat.format(Date(r.timestamp * 1000))}  •  полезно: ${r.votesUp}",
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
