package com.davoa.mysteam.ui.extra

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.data.OwnedGame
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.game.hoursText
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Pool(val title: String) {
    CUSTOM("Мой список"),
    UNPLAYED("Не запускал"),
    LITTLE("Почти не играл"),
    ANY("Любая"),
}

/** "What should I play?" — a slot-machine pick from your own library. */
@Composable
fun PickGameScreen(nav: NavController) {
    val p = palette
    val steamId by Graph.prefs.steamId.collectAsState()
    val key by Graph.prefs.apiKey.collectAsState()
    val id = steamId

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Во что поиграть?", onBack = { nav.popBackStack() })
        if (id == null || key.isBlank()) {
            Text(
                "Нужны вход в Steam и API ключ в настройках, чтобы видеть библиотеку.",
                color = p.textMuted,
                modifier = Modifier.padding(24.dp),
            )
            return@Column
        }
        val vm = rememberAsync("pick-$id-${key.hashCode()}") { Graph.api.library(id, key).games.filter { it.mine != false } }
        when (val s = vm.state) {
            is Load.Loading -> SkeletonBox(Modifier.padding(40.dp).fillMaxWidth().aspectRatio(600f / 900f))
            is Load.Error -> ErrorView(s.message) { vm.load() }
            is Load.Ready -> Picker(s.data, nav)
        }
    }
}

@Composable
private fun Picker(games: List<OwnedGame>, nav: NavController) {
    val p = palette
    val scope = rememberCoroutineScope()
    val pickList by Graph.prefs.pickList.collectAsState()
    var pool by remember { mutableStateOf(if (pickList.isNotEmpty()) Pool.CUSTOM else Pool.UNPLAYED) }
    var editing by remember { mutableStateOf(false) }
    val candidates = remember(games, pool, pickList) {
        when (pool) {
            Pool.CUSTOM -> games.filter { it.appId in pickList }
            Pool.UNPLAYED -> games.filter { it.minutes == 0 }
            Pool.LITTLE -> games.filter { it.minutes in 1..120 }
            Pool.ANY -> games
        }
    }
    var current by remember { mutableStateOf<OwnedGame?>(null) }
    var spinning by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val wobble = remember { Animatable(0f) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticsOn by Graph.prefs.haptics.collectAsState()

    fun spin() {
        if (spinning || candidates.isEmpty()) return
        spinning = true
        done = false
        scope.launch {
            val steps = 22
            for (i in 0 until steps) {
                current = candidates.random()
                if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                // Starts fast, slows down like a real slot machine
                delay(40L + (i * i * 1.3f).toLong())
            }
            spinning = false
            done = true
            if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            wobble.snapTo(0.85f)
            wobble.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessLow))
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Pool.entries) { option ->
                PillChip(option.title, pool == option) {
                    pool = option
                    current = null
                    done = false
                    if (option == Pool.CUSTOM && pickList.isEmpty()) editing = true
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Игр в выборке: ${candidates.size}", color = p.textMuted, fontSize = 12.sp)
            if (pool == Pool.CUSTOM) {
                Spacer(Modifier.width(10.dp))
                Text(
                    "Изменить список",
                    color = p.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { editing = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        if (editing) {
            PickListSheet(games, pickList, onDone = { editing = false })
        }
        Spacer(Modifier.height(16.dp))

        Box(
            Modifier
                .weight(1f)
                .aspectRatio(600f / 900f, matchHeightConstraintsFirst = true)
                .graphicsLayer {
                    val s = if (done) wobble.value else 1f
                    scaleX = s
                    scaleY = s
                }
                .shadow(24.dp, RoundedCornerShape(p.radius + 10.dp), ambientColor = p.primary, spotColor = p.primary)
                .clip(RoundedCornerShape(p.radius + 10.dp))
                .background(p.surface),
            contentAlignment = Alignment.Center,
        ) {
            val g = current
            if (g == null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Rounded.Casino, null, tint = p.primary, modifier = Modifier.size(64.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when {
                            pool == Pool.CUSTOM && candidates.isEmpty() -> "Добавь игры в свой список — нажми «Изменить список»"
                            candidates.isEmpty() -> "В этой выборке нет игр"
                            else -> "Нажми «Крутить» — выберу игру за тебя"
                        },
                        color = p.textMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                AnimatedContent(
                    targetState = g,
                    transitionSpec = { (fadeIn(tween(90)) + scaleIn(tween(90), initialScale = 0.96f)) togetherWith fadeOut(tween(90)) },
                    label = "pick",
                ) { game ->
                    GameImage(game.portraitUrls, Modifier.fillMaxSize(), title = game.name)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        val g = current
        if (done && g != null) {
            Text(g.name, color = p.text, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(
                if (g.minutes == 0) "Ещё ни разу не запускал" else "Наиграно ${hoursText(g.minutes)}",
                color = p.textMuted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            Text(
                if (spinning) "Кручу…" else "Крутить",
                color = p.onPrimary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .bounceClick { spin() }
                    .clip(RoundedCornerShape(p.radius + 6.dp))
                    .background(Brush.horizontalGradient(listOf(p.primary, p.accent)))
                    .padding(horizontal = 28.dp, vertical = 14.dp),
            )
            if (done && g != null) {
                Text(
                    "Открыть игру",
                    color = p.text,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .bounceClick { nav.navigate(Routes.game(g.appId, "pick", g.portraitUrls.firstOrNull())) }
                        .clip(RoundedCornerShape(p.radius + 6.dp))
                        .background(p.surfaceHi)
                        .padding(horizontal = 22.dp, vertical = 14.dp),
                )
            }
        }
    }
}

/** Pick which of your games can come up in the roulette. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickListSheet(games: List<OwnedGame>, selected: Set<Int>, onDone: () -> Unit) {
    val p = palette
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(selected) }
    val shown = remember(games, query) {
        val q = query.trim().lowercase()
        games.filter { q.isEmpty() || it.name.lowercase().contains(q) }
            .sortedWith(compareByDescending<OwnedGame> { it.appId in selected }.thenBy { it.name.lowercase() })
    }
    fun save() {
        Graph.prefs.setPickList(chosen)
        onDone()
    }
    ModalBottomSheet(
        onDismissRequest = { save() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Row(
                Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Мой список", color = p.text, style = MaterialTheme.typography.titleLarge)
                    Text("Выбрано: ${chosen.size}", color = p.textMuted, fontSize = 13.sp)
                }
                PillChip("Готово", selected = true) { save() }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(p.radius + 8.dp))
                    .background(p.bg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = p.primary)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Найти игру", color = p.textMuted)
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
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillChip("Отметить найденные", false) { chosen = chosen + shown.map { it.appId } }
                PillChip("Очистить", false) { chosen = emptySet() }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(shown, key = { it.appId }) { g ->
                    val on = g.appId in chosen
                    Row(
                        Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clickable { chosen = if (on) chosen - g.appId else chosen + g.appId }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GameImage(
                            g.portraitUrls,
                            Modifier
                                .width(40.dp)
                                .aspectRatio(600f / 900f)
                                .clip(RoundedCornerShape(6.dp)),
                            title = null,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.name, color = p.text, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(
                                if (g.minutes == 0) "не запускал" else hoursText(g.minutes),
                                color = p.textMuted,
                                fontSize = 12.sp,
                            )
                        }
                        Checkbox(
                            checked = on,
                            onCheckedChange = { chosen = if (on) chosen - g.appId else chosen + g.appId },
                            colors = CheckboxDefaults.colors(checkedColor = p.primary, checkmarkColor = p.onPrimary),
                        )
                    }
                }
            }
        }
    }
}
