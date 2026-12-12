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
    var pool by remember { mutableStateOf(Pool.UNPLAYED) }
    val candidates = remember(games, pool) {
        when (pool) {
            Pool.UNPLAYED -> games.filter { it.minutes == 0 }
            Pool.LITTLE -> games.filter { it.minutes in 1..120 }
            Pool.ANY -> games
        }
    }
    var current by remember { mutableStateOf<OwnedGame?>(null) }
    var spinning by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val wobble = remember { Animatable(0f) }

    fun spin() {
        if (spinning || candidates.isEmpty()) return
        spinning = true
        done = false
        scope.launch {
            val steps = 22
            for (i in 0 until steps) {
                current = candidates.random()
                // Starts fast, slows down like a real slot machine
                delay(40L + (i * i * 1.3f).toLong())
            }
            spinning = false
            done = true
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pool.entries.forEach { option ->
                PillChip(option.title, pool == option) {
                    pool = option
                    current = null
                    done = false
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("Игр в выборке: ${candidates.size}", color = p.textMuted, fontSize = 12.sp)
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
                        if (candidates.isEmpty()) "В этой выборке нет игр" else "Нажми «Крутить» — выберу игру за тебя",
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
