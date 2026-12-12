package com.davoa.mysteam.ui.more

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.BuildConfig
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.AppLog
import com.davoa.mysteam.data.Updater
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.theme.AppThemeId
import com.davoa.mysteam.ui.theme.ThemeBackground
import com.davoa.mysteam.ui.theme.palette
import com.davoa.mysteam.ui.theme.paletteFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// ------------------------------------------------------------- error log

@Composable
fun LogScreen(nav: NavController) {
    val p = palette
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf(AppLog.read()) }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Журнал ошибок", onBack = { nav.popBackStack() })
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip("Отправить", true) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "MySteam: журнал ошибок")
                    putExtra(Intent.EXTRA_TEXT, AppLog.report(BuildConfig.VERSION_NAME))
                }
                context.startActivity(Intent.createChooser(send, "Отправить журнал"))
            }
            PillChip("Скопировать", false) {
                clipboard.setText(AnnotatedString(AppLog.report(BuildConfig.VERSION_NAME)))
                Toast.makeText(context, "Скопировано — вставь в чат", Toast.LENGTH_SHORT).show()
            }
            PillChip("Очистить", false) {
                AppLog.clear()
                text = ""
            }
        }
        Text(
            "Сюда пишутся падения приложения и странные ответы Steam. Отправь журнал в чат, если что-то сломалось.",
            color = p.textMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(16.dp),
        )
        SelectionContainer {
            Text(
                text.ifBlank { "Пока пусто — ошибок не было 👍" },
                color = p.text,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
                    .clip(p.shape(4))
                    .background(p.surface)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
                    .navigationBarsPadding(),
            )
        }
    }
}

// ----------------------------------------------------------- update prompt

/** Banner at the top of the app when a newer release is on GitHub. */
@Composable
fun UpdateBanner() {
    val p = palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val release by Updater.available.collectAsState()
    var hidden by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val r = release
    AnimatedVisibility(
        visible = r != null && !hidden,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
    ) {
        if (r == null) return@AnimatedVisibility
        Column(
            Modifier
                .statusBarsPadding()
                .padding(12.dp)
                .fillMaxWidth()
                .clip(p.shape(10))
                .background(p.surface)
                .border(1.dp, p.primary.copy(alpha = 0.6f), p.shape(10))
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.SystemUpdate, null, tint = p.primary)
                Spacer(Modifier.width(10.dp))
                Text("Вышла ${r.tag}", color = p.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("у тебя ${BuildConfig.VERSION_NAME}", color = p.textMuted, fontSize = 11.sp)
            }
            if (r.notes.isNotBlank()) {
                Text(
                    r.notes,
                    color = p.textMuted,
                    fontSize = 12.sp,
                    maxLines = 4,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            val pr = progress
            if (pr != null) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { pr },
                    color = p.primary,
                    trackColor = p.surfaceHi,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Скачиваю… ${(pr * 100).toInt()}%", color = p.textMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            }
            error?.let { Text(it, color = p.negative, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(if (pr == null) "Обновить" else "Качаю…", true) {
                    if (progress != null) return@PillChip
                    if (!Updater.ensureCanInstall(context)) {
                        Toast.makeText(context, "Разреши установку из MySteam и нажми «Обновить» ещё раз", Toast.LENGTH_LONG).show()
                        return@PillChip
                    }
                    error = null
                    progress = 0f
                    scope.launch {
                        try {
                            val file = Updater.download(context, r, Graph.prefs.githubToken.value) { progress = it }
                            Updater.install(context, file)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = friendly(e)
                        } finally {
                            progress = null
                        }
                    }
                }
                PillChip("Позже", false) { hidden = true }
            }
        }
    }
}

// --------------------------------------------------------------- welcome

/** First launch: sign in, API key, theme. Every step can be skipped. */
@Composable
fun WelcomeScreen(nav: NavController) {
    val p = palette
    val uri = LocalUriHandler.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    val steamId by Graph.prefs.steamId.collectAsState()
    val theme by Graph.prefs.theme.collectAsState()
    val custom by Graph.prefs.custom.collectAsState()
    var key by remember { mutableStateOf(Graph.prefs.apiKey.value) }
    var manual by remember { mutableStateOf(false) }

    fun finish() {
        Graph.prefs.setOnboarded()
        nav.navigate(Routes.STORE) { popUpTo(0) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(if (i <= step) p.primary else p.surfaceHi),
                )
            }
        }
        Spacer(Modifier.height(30.dp))
        AnimatedContent(
            targetState = step,
            transitionSpec = { (slideInHorizontally { it / 2 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 2 } + fadeOut()) },
            label = "welcome",
            modifier = Modifier.weight(1f),
        ) { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (s) {
                    0 -> {
                        Icon(Icons.Rounded.SportsEsports, null, tint = p.primary, modifier = Modifier.size(80.dp))
                        Spacer(Modifier.height(20.dp))
                        Text("Привет! Это MySteam", color = p.text, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Свой клиент Steam: магазин и скидки, вишлист, библиотека, ачивки, друзья и темы. " +
                                "Настроим за минуту — любой шаг можно пропустить.",
                            color = p.textMuted,
                        )
                    }
                    1 -> {
                        Icon(Icons.Rounded.Lock, null, tint = p.primary, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("Вход в Steam", color = p.text, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Через официальную страницу Steam — так работают вишлист из приложения и семейные игры. " +
                                "Пароль получает только Steam.",
                            color = p.textMuted,
                        )
                        Spacer(Modifier.height(18.dp))
                        if (steamId != null) {
                            Text("✓ Ты вошёл", color = p.positive, fontWeight = FontWeight.Bold)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillChip("Войти через Steam", true) { nav.navigate(Routes.LOGIN) }
                                PillChip("По ссылке", false) { manual = true }
                            }
                        }
                    }
                    2 -> {
                        Icon(Icons.Rounded.Key, null, tint = p.primary, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("Steam Web API ключ", color = p.text, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Нужен для библиотеки, часов, ачивок, друзей и статистики. Это бесплатно:\n" +
                                "1. Открой страницу ниже и войди в Steam.\n" +
                                "2. В поле «Domain» впиши что угодно, например mysteam.\n" +
                                "3. Скопируй ключ и вставь сюда.",
                            color = p.textMuted,
                        )
                        Spacer(Modifier.height(12.dp))
                        PillChip("Открыть steamcommunity.com/dev/apikey", false) {
                            uri.openUri("https://steamcommunity.com/dev/apikey")
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = key,
                            onValueChange = {
                                key = it.trim()
                                Graph.prefs.setApiKey(it.trim())
                            },
                            label = { Text("Ключ") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = p.shape(6),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> {
                        Icon(Icons.Rounded.Palette, null, tint = p.primary, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(16.dp))
                        Text("Выбери тему", color = p.text, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(8.dp))
                        Text("Потом можно поменять в настройках.", color = p.textMuted)
                        Spacer(Modifier.height(16.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(AppThemeId.entries.filter { it != AppThemeId.CUSTOM }) { id ->
                                val tp = paletteFor(id, custom)
                                Column(
                                    Modifier
                                        .bounceClick { Graph.prefs.setTheme(id) }
                                        .width(96.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(tp.shape(8))
                                            .border(if (id == theme) 3.dp else 1.dp, if (id == theme) p.primary else p.outline, tp.shape(8))
                                            .background(Brush.verticalGradient(listOf(tp.bg, tp.bg2))),
                                    ) {
                                        ThemeBackground(tp, Modifier.matchParentSize())
                                        Box(
                                            Modifier
                                                .align(Alignment.Center)
                                                .size(36.dp)
                                                .clip(tp.pill())
                                                .background(Brush.linearGradient(listOf(tp.primary, tp.accent))),
                                        )
                                    }
                                    Text(id.title, color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (step < 3) {
                Text(
                    "Пропустить всё",
                    color = p.textMuted,
                    modifier = Modifier
                        .bounceClick { finish() }
                        .padding(8.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            PillChip(if (step < 3) "Дальше" else "Готово", true) {
                if (step < 3) step++ else finish()
            }
        }
    }
    if (manual) com.davoa.mysteam.ui.profile.ManualIdDialog { manual = false }
}
