package com.davoa.mysteam.ui.profile

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Img
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.OwnedGame
import com.davoa.mysteam.data.ProfileBundle
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.nav.openTab
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(nav: NavController) {
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Профиль", onBack = null) {
            RoundIconButton(Icons.Rounded.Settings) { nav.navigate(Routes.SETTINGS) }
        }
        val id = steamId
        if (id == null) {
            LoginPrompt(
                nav,
                title = "Твой Steam",
                subtitle = "Профиль, уровень, библиотека и часы в играх — в одном месте",
            )
            return@Column
        }
        val vm = rememberAsync("profile-$id-${key.hashCode()}") { Graph.api.profileBundle(id, key) }
        PullToRefreshBox(
            isRefreshing = vm.refreshing,
            onRefresh = { vm.load(refresh = true) },
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val s = vm.state) {
                is Load.Loading -> ProfileSkeleton()
                is Load.Error -> ErrorView(s.message) { vm.load() }
                is Load.Ready -> ProfileContent(s.data, nav, hasKey = key.isNotBlank())
            }
        }
    }
}

@Composable
private fun ProfileContent(b: ProfileBundle, nav: NavController, hasKey: Boolean) {
    val p = palette
    val uri = LocalUriHandler.current
    val profile = b.profile
    val stateColor = when {
        profile.stateMessage.contains("In-Game", ignoreCase = true) || profile.state == "in-game" -> Color(0xFF90BA3C)
        profile.state == "online" -> p.primary
        else -> p.textMuted
    }
    val stateText = when {
        profile.state == "in-game" || profile.stateMessage.contains("In-Game", true) ->
            "В игре: " + profile.stateMessage.substringAfter("<br/>", "").ifBlank { profile.stateMessage }
        profile.state == "online" -> "В сети"
        else -> "Не в сети"
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .enterAnim(0)
                    .padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AvatarRing(profile.avatar, stateColor)
                Spacer(Modifier.height(14.dp))
                Text(profile.name, color = p.text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                if (profile.realName.isNotBlank() || profile.location.isNotBlank()) {
                    Text(
                        listOf(profile.realName, profile.location).filter { it.isNotBlank() }.joinToString("  •  "),
                        color = p.textMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(stateColor.copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(stateColor),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stateText.replace(Regex("<[^>]+>"), " ").trim(),
                        color = stateColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        item {
            val owned = b.owned
            val hours = owned?.sumOf { it.minutes }?.div(60)
            Row(
                Modifier
                    .enterAnim(1)
                    .padding(16.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProfileStat(b.level?.let { countUp(it).toString() } ?: "—", "уровень", p.accent, Modifier.weight(1f))
                ProfileStat(owned?.let { formatNumber(countUp(it.size)) } ?: "—", "игр", p.primary, Modifier.weight(1f))
                ProfileStat(hours?.let { formatNumber(countUp(it)) } ?: "—", "часов", p.positive, Modifier.weight(1f))
            }
        }

        if (!hasKey || b.keyError != null) {
            item {
                KeyHintCard(
                    text = b.keyError
                        ?: "Добавь Steam Web API ключ в настройках — тогда появятся библиотека, уровень и часы в играх.",
                ) { nav.navigate(Routes.SETTINGS) }
            }
        }

        val recent = b.recent.orEmpty()
        if (recent.isNotEmpty()) {
            item {
                Column {
                    SectionHeader("Недавно играл")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(recent, key = { _, g -> g.appId }) { i, g ->
                            PortraitCard(g, i, "recent", width = 120) {
                                nav.navigate(Routes.game(g.appId, "recent", g.portraitUrls.firstOrNull()))
                            }
                        }
                    }
                }
            }
        }

        val top = b.owned.orEmpty().filter { it.minutes > 0 }.sortedByDescending { it.minutes }.take(8)
        if (top.isNotEmpty()) {
            item {
                SectionHeader("Мои игры", action = "Все") { nav.navigate(Routes.LIBRARY) }
            }
            itemsIndexed(top, key = { _, g -> "top-" + g.appId }) { i, g ->
                GameProgressRow(g, profile.steamId, i) { nav.navigate(Routes.achievements(g.appId)) }
            }
        }

        item {
            Column(Modifier.padding(top = 12.dp)) {
                if (b.owned != null) {
                    MenuRow(Icons.Rounded.GridView, "Библиотека", "${b.owned.size} игр") { nav.navigate(Routes.LIBRARY) }
                }
                MenuRow(Icons.Rounded.AutoAwesome, "Итоги года", null) { nav.navigate(Routes.YEAR) }
                MenuRow(Icons.Rounded.BarChart, "Моя статистика", null) { nav.navigate(Routes.STATS) }
                MenuRow(Icons.Rounded.EmojiEvents, "Охота на 100%", null) { nav.navigate(Routes.HUNT) }
                MenuRow(Icons.Rounded.MilitaryTech, "Уровень и значки", null) { nav.navigate(Routes.BADGES) }
                MenuRow(Icons.Rounded.Flag, "Бэклог", null) { nav.navigate(Routes.BACKLOG) }
                MenuRow(Icons.Rounded.Bookmarks, "Полки", null) { nav.navigate(Routes.SHELVES) }
                MenuRow(Icons.Rounded.Newspaper, "Новости моих игр", null) { nav.navigate(Routes.FEED) }
                MenuRow(Icons.Rounded.Groups, "Активность друзей", null) { nav.navigate(Routes.ACTIVITY) }
                MenuRow(Icons.Rounded.CompareArrows, "Сравнить игры", null) { nav.navigate(Routes.compareGames()) }
                MenuRow(Icons.Rounded.Casino, "Во что поиграть?", null) { nav.navigate(Routes.PICK) }
                MenuRow(Icons.Rounded.Group, "Друзья", null) { nav.navigate(Routes.FRIENDS) }
                MenuRow(Icons.Rounded.Event, "Календарь распродаж", null) { nav.navigate(Routes.CALENDAR) }
                MenuRow(Icons.Rounded.Favorite, "Вишлист", null) { nav.openTab(Routes.WISHLIST) }
                MenuRow(Icons.Rounded.Language, "Профиль в браузере", null) {
                    uri.openUri("https://steamcommunity.com/profiles/${profile.steamId}")
                }
            }
        }

        if (profile.summary.isNotBlank()) {
            item {
                Column {
                    SectionHeader("О себе")
                    Text(
                        profile.summary,
                        color = p.text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
        }
        if (profile.memberSince.isNotBlank()) {
            item {
                Text(
                    "В Steam с ${profile.memberSince}",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AvatarRing(url: String, color: Color) {
    val p = palette
    val t = rememberInfiniteTransition(label = "ring")
    val angle = t.animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "angle")
    Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = angle.value }
                .clip(CircleShape)
                .background(Brush.sweepGradient(listOf(color, color.copy(alpha = 0.05f), p.accent, color))),
        )
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(108.dp)
                .clip(CircleShape)
                .border(4.dp, p.bg, CircleShape)
                .background(p.surfaceHi),
        )
    }
}

@Composable
private fun ProfileStat(value: String, label: String, color: Color, modifier: Modifier) {
    val p = palette
    Column(
        modifier
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(p.radius + 4.dp))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = color, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1)
        Text(label, color = p.textMuted, fontSize = 12.sp)
    }
}

@Composable
private fun KeyHintCard(text: String, onClick: () -> Unit) {
    val p = palette
    Row(
        Modifier
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(Brush.horizontalGradient(listOf(p.primary.copy(alpha = 0.18f), p.accent.copy(alpha = 0.12f))))
            .border(1.dp, p.primary.copy(alpha = 0.4f), RoundedCornerShape(p.radius + 4.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Key, null, tint = p.primary)
        Spacer(Modifier.width(12.dp))
        Text(text, color = p.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ChevronRight, null, tint = p.textMuted)
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, value: String?, onClick: () -> Unit) {
    val p = palette
    Row(
        Modifier
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(p.radius + 4.dp))
            .background(p.surface)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(p.primary.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = p.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(title, color = p.text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(value, color = p.textMuted, fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = p.textMuted)
    }
}

/** Tall library-style card with hours played. */
@Composable
fun PortraitCard(game: OwnedGame, index: Int, tag: String, width: Int?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = palette
    val base = if (width != null) modifier.width(width.dp) else modifier.fillMaxWidth()
    Box(
        base
            .enterAnim(index)
            .bounceClick(onClick)
            .aspectRatio(600f / 900f)
            .clip(RoundedCornerShape(p.radius + 2.dp)),
    ) {
        GameImage(
            game.portraitUrls,
            Modifier
                .fillMaxSize()
                .sharedImage("img-$tag-${game.appId}"),
            title = game.name,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
        ) {
            Text(
                game.name,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp,
            )
            val minutes = if (game.minutes2w > 0 && tag == "recent") game.minutes2w else game.minutes
            Text(
                when {
                    game.mine == false && minutes == 0 -> "От семьи"
                    minutes < 60 -> "$minutes мин."
                    else -> "${formatNumber(minutes / 60)} ч."
                },
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 11.sp,
            )
        }
    }
}

// --------------------------------------------------------------- logging in

@Composable
fun LoginPrompt(nav: NavController, title: String, subtitle: String) {
    val p = palette
    var manual by remember { mutableStateOf(false) }
    val t = rememberInfiniteTransition(label = "login")
    val float = t.animateFloat(
        initialValue = -10f,
        targetValue = 10f,
        animationSpec = infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "float",
    )
    Column(
        Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(110.dp)
                .graphicsLayer { translationY = float.value }
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(p.primary, p.accent))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.SportsEsports, null, tint = p.onPrimary, modifier = Modifier.size(54.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(title, color = p.text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, color = p.textMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))
        Row(
            Modifier
                .bounceClick { nav.navigate(Routes.LOGIN) }
                .clip(RoundedCornerShape(p.radius + 8.dp))
                .background(Brush.horizontalGradient(listOf(p.primary, p.accent)))
                .padding(horizontal = 26.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Lock, null, tint = p.onPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("Войти через Steam", color = p.onPrimary, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = { manual = true }) {
            Text("Ввести ссылку на профиль", color = p.primary)
        }
        Text(
            "Пароль вводится только на официальной странице Steam. Приложение получает лишь твой SteamID.",
            color = p.textMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
    if (manual) ManualIdDialog { manual = false }
}

@Composable
fun ManualIdDialog(onDismiss: () -> Unit) {
    val p = palette
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        titleContentColor = p.text,
        textContentColor = p.text,
        title = { Text("Профиль Steam") },
        text = {
            Column {
                Text(
                    "Вставь ссылку на профиль, SteamID64 или короткое имя из ссылки.",
                    color = p.textMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    singleLine = true,
                    isError = error != null,
                    placeholder = { Text("steamcommunity.com/id/…") },
                    supportingText = if (error != null) {
                        { Text(error ?: "") }
                    } else null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && text.isNotBlank(),
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val id = Graph.api.resolveSteamId(text)
                            Graph.prefs.setSteamId(id)
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = friendly(e)
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(if (busy) "Проверяю…" else "Готово", color = p.primary) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена", color = p.textMuted) }
        },
    )
}

@Composable
private fun ProfileSkeleton() {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(120.dp)
                .clip(CircleShape)
                .shimmer(),
        )
        Spacer(Modifier.height(16.dp))
        SkeletonBox(Modifier.size(width = 180.dp, height = 26.dp))
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { SkeletonBox(Modifier.weight(1f).height(70.dp)) }
        }
    }
}

/** One of your games: hours played plus achievement progress (loaded lazily). */
@Composable
private fun GameProgressRow(g: OwnedGame, steamId: String, index: Int, onClick: () -> Unit) {
    val p = palette
    val key by Graph.prefs.apiKey.collectAsState()
    val vm = rememberAsync("prog-${g.appId}-$steamId-${key.hashCode()}") { Graph.api.myStats(steamId, key, g.appId) }
    val stats = (vm.state as? Load.Ready)?.data
    val achieved = stats?.achieved
    val total = stats?.total
    val fraction = if (achieved != null && total != null && total > 0) achieved / total.toFloat() else 0f
    val bar by androidx.compose.animation.core.animateFloatAsState(fraction, tween(900), label = "prog")
    val shape = RoundedCornerShape(p.radius + 4.dp)
    Row(
        Modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(p.surface)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GameImage(
            listOf(Img.header(g.appId), Img.headerOld(g.appId)) + g.portraitUrls,
            Modifier
                .width(110.dp)
                .aspectRatio(460f / 215f)
                .clip(RoundedCornerShape(p.radius)),
            title = g.name,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(g.name, color = p.text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (g.minutes < 60) "${g.minutes} мин. в игре" else "${formatNumber(g.minutes / 60)} ч. в игре",
                color = p.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            if (achieved != null && total != null && total > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(p.surfaceHi),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(bar)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(p.primary, p.accent))),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("$achieved/$total", color = p.textMuted, fontSize = 11.sp)
                }
            } else if (vm.state is Load.Ready) {
                Text("Без достижений", color = p.textMuted, fontSize = 11.sp)
            }
        }
    }
}
