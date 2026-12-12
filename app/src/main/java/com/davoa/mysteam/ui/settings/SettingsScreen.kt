@file:OptIn(ExperimentalLayoutApi::class)

package com.davoa.mysteam.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.SystemUpdate
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.davoa.mysteam.BuildConfig
import com.davoa.mysteam.Graph
import com.davoa.mysteam.data.REGIONS
import com.davoa.mysteam.ui.common.*
import com.davoa.mysteam.ui.nav.Routes
import com.davoa.mysteam.ui.profile.ManualIdDialog
import com.davoa.mysteam.ui.theme.AppThemeId
import com.davoa.mysteam.ui.theme.palette
import com.davoa.mysteam.ui.theme.paletteFor

@Composable
fun SettingsScreen(nav: NavController) {
    val p = palette
    val uri = LocalUriHandler.current
    val theme by Graph.prefs.theme.collectAsState()
    val region by Graph.prefs.region.collectAsState()
    val lang by Graph.prefs.language.collectAsState()
    val steamId by Graph.prefs.steamId.collectAsState()
    val custom by Graph.prefs.custom.collectAsState()
    val notify by Graph.prefs.notify.collectAsState()
    val watches by Graph.prefs.watches.collectAsState()
    val pc by Graph.prefs.pc.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        Graph.prefs.setNotify(granted)
        if (granted) com.davoa.mysteam.work.DealsWorker.runNow(context)
    }
    var keyText by remember { mutableStateOf(Graph.prefs.apiKey.value) }
    var keyVisible by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar("Настройки", onBack = { nav.popBackStack() })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 32.dp),
        ) {
            SettingsTitle(Icons.Rounded.Palette, "Тема оформления", 0)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(AppThemeId.entries) { id ->
                    ThemePreview(id, custom, selected = id == theme) { Graph.prefs.setTheme(id) }
                }
            }
            val iconFollows by Graph.prefs.iconFollows.collectAsState()
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Иконка под тему", color = p.text, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Иконка приложения меняется вместе с темой. На некоторых лаунчерах (в т.ч. MIUI/HyperOS) ярлык на рабочем столе может пропасть — тогда перетащи его заново из списка приложений.",
                        color = p.textMuted,
                        fontSize = 12.sp,
                    )
                }
                androidx.compose.material3.Switch(checked = iconFollows, onCheckedChange = { Graph.prefs.setIconFollows(it) })
            }
            androidx.compose.animation.AnimatedVisibility(visible = theme == AppThemeId.CUSTOM) {
                CustomThemeEditor(custom)
            }

            SettingsTitle(Icons.Rounded.Public, "Регион магазина", 1)
            Text(
                "От региона зависят цены и валюта.",
                color = p.textMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                REGIONS.forEach { r ->
                    PillChip(r.title, r.code == region) { Graph.prefs.setRegion(r.code) }
                }
            }

            SettingsTitle(Icons.Rounded.Translate, "Язык описаний игр", 2)
            Row(
                Modifier.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillChip("Русский", lang == "russian") { Graph.prefs.setLanguage("russian") }
                PillChip("English", lang == "english") { Graph.prefs.setLanguage("english") }
            }

            SettingsTitle(Icons.Rounded.Person, "Аккаунт", 3)
            SettingsCard {
                val id = steamId
                if (id != null) {
                    Text("Ты вошёл в Steam", color = p.text, fontWeight = FontWeight.SemiBold)
                    Text("SteamID: $id", color = p.textMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(12.dp))
                    PillChip("Выйти", selected = false) { Graph.prefs.setSteamId(null) }
                } else {
                    Text("Ты не вошёл", color = p.text, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillChip("Войти через Steam", selected = true) { nav.navigate(Routes.LOGIN) }
                        PillChip("По ссылке", selected = false) { manual = true }
                    }
                }
            }

            SettingsTitle(Icons.Rounded.Key, "Steam Web API ключ", 4)
            SettingsCard {
                Text(
                    "Нужен только для библиотеки, уровня и часов в играх. Ключ хранится лишь на этом телефоне.",
                    color = p.textMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = keyText,
                    onValueChange = {
                        keyText = it.trim()
                        Graph.prefs.setApiKey(it.trim())
                    },
                    label = { Text("Ключ") },
                    singleLine = true,
                    visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { keyVisible = !keyVisible }) {
                            Icon(
                                if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                null,
                                tint = p.textMuted,
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Получить ключ на steamcommunity.com/dev/apikey",
                    color = p.primary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .clip(CircleShape)
                        .clickable { uri.openUri("https://steamcommunity.com/dev/apikey") }
                        .padding(vertical = 6.dp),
                )
            }

            SettingsTitle(Icons.Rounded.Notifications, "Уведомления о скидках", 5)
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Скидки из вишлиста и ценовые пороги", color = p.text, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Проверяю каждые 6 часов и присылаю пуш, когда игра подешевела.",
                            color = p.textMuted,
                            fontSize = 13.sp,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = notify,
                        onCheckedChange = { on ->
                            if (!on) {
                                Graph.prefs.setNotify(false)
                            } else if (android.os.Build.VERSION.SDK_INT >= 33 &&
                                !com.davoa.mysteam.work.DealsWorker.canNotify(context)
                            ) {
                                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                Graph.prefs.setNotify(true)
                                com.davoa.mysteam.work.DealsWorker.runNow(context)
                            }
                        },
                    )
                }
                if (steamId == null) {
                    Text("Для вишлиста нужен вход в Steam.", color = p.accent, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(10.dp))
                val notifyNews by Graph.prefs.notifyNews.collectAsState()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Новости моих игр", color = p.text, fontWeight = FontWeight.SemiBold)
                        Text("Пуш, когда в недавно запускавшейся игре вышло обновление или анонс", color = p.textMuted, fontSize = 13.sp)
                    }
                    androidx.compose.material3.Switch(
                        checked = notifyNews,
                        onCheckedChange = { on ->
                            Graph.prefs.setNotifyNews(on)
                            if (on && android.os.Build.VERSION.SDK_INT >= 33 &&
                                !com.davoa.mysteam.work.DealsWorker.canNotify(context)
                            ) {
                                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                PillChip("Проверить сейчас", selected = false) { com.davoa.mysteam.work.DealsWorker.runNow(context) }
                if (watches.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text("Слежу за ценой", color = p.text, fontWeight = FontWeight.SemiBold)
                    watches.forEach { w ->
                        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(w.name, color = p.text, fontSize = 14.sp)
                                Text("сообщить, когда будет ${w.label} или дешевле", color = p.textMuted, fontSize = 12.sp)
                            }
                            Text(
                                "Убрать",
                                color = p.negative,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { Graph.prefs.removeWatch(w.appId) }
                                    .padding(8.dp),
                            )
                        }
                    }
                } else {
                    Text(
                        "Ценовой порог можно поставить на странице любой игры.",
                        color = p.textMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                Text(
                    "Виджеты (скидки, отсчёт до распродажи, друзья в сети) — удерживай пустое место на рабочем столе → Виджеты → MySteam.",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            SettingsTitle(Icons.Rounded.TrackChanges, "Скидочный радар", 6)
            SettingsCard {
                val radar by Graph.prefs.radar.collectAsState()
                val radarMin by Graph.prefs.radarMin.collectAsState()
                val radarTags by Graph.prefs.radarTags.collectAsState()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Большие скидки на любимые жанры", color = p.text, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Пуш, когда игра выбранных жанров с отзывами от 80% уходит в скидку от $radarMin%. Не только из вишлиста.",
                            color = p.textMuted,
                            fontSize = 13.sp,
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = radar,
                        onCheckedChange = { on ->
                            Graph.prefs.setRadar(on)
                            if (on && android.os.Build.VERSION.SDK_INT >= 33 &&
                                !com.davoa.mysteam.work.DealsWorker.canNotify(context)
                            ) {
                                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                    )
                }
                Text("Скидка от", color = p.textMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(50, 60, 70, 80, 90).forEach { v ->
                        PillChip("$v%", radarMin == v) { Graph.prefs.setRadarMin(v) }
                    }
                }
                Text("Жанры (до 4)", color = p.textMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.davoa.mysteam.ui.search.SEARCH_TAGS.forEach { (tagId, label) ->
                        val on = tagId in radarTags
                        PillChip(label, on) {
                            if (on) Graph.prefs.setRadarTags(radarTags - tagId)
                            else if (radarTags.size < 4) Graph.prefs.setRadarTags(radarTags + tagId)
                        }
                    }
                }
            }

            SettingsTitle(Icons.Rounded.Tune, "Поведение", 7)
            SettingsCard {
                val idle by Graph.prefs.idleReminder.collectAsState()
                val haptics by Graph.prefs.haptics.collectAsState()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("«Давно не играл»", color = p.text, fontWeight = FontWeight.SemiBold)
                        Text("Раз в неделю, если в заброшенной игре вышло обновление", color = p.textMuted, fontSize = 13.sp)
                    }
                    androidx.compose.material3.Switch(checked = idle, onCheckedChange = { Graph.prefs.setIdleReminder(it) })
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Вибрация", color = p.text, fontWeight = FontWeight.SemiBold)
                        Text("Лёгкий отклик при нажатиях и в рулетке", color = p.textMuted, fontSize = 13.sp)
                    }
                    androidx.compose.material3.Switch(checked = haptics, onCheckedChange = { Graph.prefs.setHaptics(it) })
                }
                Spacer(Modifier.height(12.dp))
                val sounds by Graph.prefs.sounds.collectAsState()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Звуки темы", color = p.text, fontWeight = FontWeight.SemiBold)
                        Text("Клики в «Пикселях», писк в «Терминале», щелчки в «Кибер HUD», звон в «Зиме»", color = p.textMuted, fontSize = 13.sp)
                    }
                    androidx.compose.material3.Switch(checked = sounds, onCheckedChange = { Graph.prefs.setSounds(it) })
                }
            }

            SettingsTitle(Icons.Rounded.Backup, "Резервная копия", 8)
            SettingsCard {
                val exporter = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
                ) { uri ->
                    if (uri != null) {
                        val ok = runCatching {
                            val json = org.json.JSONObject()
                                .put("app", "MySteam")
                                .put("version", 1)
                                .put("prefs", Graph.prefs.exportJson())
                                .put("local", Graph.local.exportJson())
                            context.contentResolver.openOutputStream(uri)?.use { it.write(json.toString(2).toByteArray()) }
                        }.isSuccess
                        android.widget.Toast.makeText(context, if (ok) "Копия сохранена" else "Не удалось сохранить", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
                val importer = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        val ok = runCatching {
                            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }.orEmpty()
                            val json = org.json.JSONObject(text)
                            json.optJSONObject("prefs")?.let { Graph.prefs.importJson(it) }
                            json.optJSONObject("local")?.let { Graph.local.importJson(it) }
                        }.isSuccess
                        android.widget.Toast.makeText(
                            context,
                            if (ok) "Восстановлено: бэклог, полки, заметки, пороги цен, план покупок" else "Файл не подошёл",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    }
                }
                Text(
                    "Бэклог, полки, заметки, история цен, пороги цен, план покупок, список рулетки и настройки — в один файл. API ключ и вход не сохраняются.",
                    color = p.textMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip("Сохранить копию", true) { exporter.launch("mysteam-backup.json") }
                    PillChip("Восстановить", false) { importer.launch(arrayOf("application/json", "text/plain", "*/*")) }
                }
            }

            SettingsTitle(Icons.Rounded.Computer, "Мой ПК", 9)
            SettingsCard {
                Text(
                    "Нужен для проверки «Пойдёт ли на моём ПК» на странице игры.",
                    color = p.textMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(10.dp))
                var cpu by remember { mutableStateOf(pc.cpu) }
                var gpu by remember { mutableStateOf(pc.gpu) }
                var ram by remember { mutableStateOf(pc.ramGb.toString()) }
                fun save() = Graph.prefs.setPc(com.davoa.mysteam.data.PcSpec(cpu.trim(), gpu.trim(), ram.toIntOrNull() ?: 0))
                OutlinedTextField(
                    value = cpu, onValueChange = { cpu = it; save() }, label = { Text("Процессор") },
                    singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = gpu, onValueChange = { gpu = it; save() }, label = { Text("Видеокарта") },
                    singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ram, onValueChange = { ram = it.filter { c -> c.isDigit() }.take(3); save() },
                    label = { Text("Оперативная память, ГБ") },
                    singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth(),
                )
                val gpuScore = com.davoa.mysteam.data.PcCheck.userGpu(pc)
                Text(
                    if (gpuScore == null) "Видеокарту не узнал — напиши, например, «RTX 5070» или «RX 7800 XT»."
                    else "Видеокарта распознана ✓",
                    color = if (gpuScore == null) p.accent else p.positive,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            SettingsTitle(Icons.Rounded.SystemUpdate, "Обновления", 10)
            SettingsCard {
                val scope = rememberCoroutineScope()
                val token by Graph.prefs.githubToken.collectAsState()
                var status by remember { mutableStateOf<String?>(null) }
                var tokenText by remember { mutableStateOf(token) }
                Text("Установлена ${BuildConfig.VERSION_NAME}", color = p.text, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                PillChip("Проверить обновления", true) {
                    status = "Проверяю…"
                    scope.launch {
                        status = try {
                            val r = com.davoa.mysteam.data.Updater.latest(Graph.prefs.githubToken.value)
                            if (r.code > BuildConfig.VERSION_CODE) {
                                com.davoa.mysteam.data.Updater.available.value = r
                                "Есть ${r.tag} — сверху появилась кнопка «Обновить»"
                            } else "Последняя версия уже стоит"
                        } catch (e: Exception) {
                            friendly(e)
                        }
                    }
                }
                status?.let { Text(it, color = p.textMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = tokenText,
                    onValueChange = {
                        tokenText = it.trim()
                        Graph.prefs.setGithubToken(it.trim())
                    },
                    label = { Text("GitHub токен (для приватного репозитория)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "GitHub → Settings → Developer settings → Fine-grained tokens → доступ только к DavoA/MySteam, право Contents: Read-only. Если репозиторий публичный — токен не нужен.",
                    color = p.textMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            SettingsTitle(Icons.Rounded.BugReport, "Журнал ошибок", 11)
            SettingsCard {
                Text(
                    "Если что-то сломалось — открой журнал и нажми «Отправить», а потом пришли его в чат.",
                    color = p.textMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(10.dp))
                PillChip("Открыть журнал", false) { nav.navigate(com.davoa.mysteam.ui.nav.Routes.LOG) }
            }

            SettingsTitle(Icons.Rounded.Info, "О приложении", 12)
            SettingsCard {
                Text("MySteam ${BuildConfig.VERSION_NAME}", color = p.text, fontWeight = FontWeight.SemiBold)
                Text(
                    "Неофициальный клиент. Данные берутся из открытых API Steam.",
                    color = p.textMuted,
                    fontSize = 13.sp,
                )
            }
        }
    }
    if (manual) ManualIdDialog { manual = false }
}

@Composable
private fun SettingsTitle(icon: ImageVector, title: String, index: Int) {
    val p = palette
    Row(
        Modifier
            .enterAnim(index)
            .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = p.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, color = p.text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val p = palette
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(p.shape(6))
            .background(p.surface)
            .border(1.dp, p.outline, p.shape(6))
            .padding(16.dp),
        content = content,
    )
}

/** Mini mock-up of the app drawn in the theme's own colors. */
@Composable
private fun ThemePreview(id: AppThemeId, custom: com.davoa.mysteam.ui.theme.CustomColors, selected: Boolean, onClick: () -> Unit) {
    val p = palette
    val tp = paletteFor(id, custom)
    val border by animateColorAsState(if (selected) p.primary else p.outline, tween(300), label = "themeBorder")
    val scale by animateFloatAsState(if (selected) 1f else 0.93f, spring(dampingRatio = 0.5f, stiffness = 300f), label = "themeScale")
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .bounceClick(onClick)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .width(122.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(178.dp)
                .clip(shape)
                .border(if (selected) 2.5.dp else 1.dp, border, shape)
                .background(Brush.verticalGradient(listOf(tp.bg, tp.bg2)))
                .padding(10.dp),
        ) {
            com.davoa.mysteam.ui.theme.ThemeBackground(tp, Modifier.matchParentSize())
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .clip(RoundedCornerShape(tp.radius / 2))
                        .background(Brush.linearGradient(listOf(tp.primary, tp.accent))),
                )
                repeat(3) { i ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(width = 30.dp, height = 18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(tp.surfaceHi),
                        )
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Box(
                                Modifier
                                    .fillMaxWidth(0.85f - i * 0.15f)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(tp.text.copy(alpha = 0.75f)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .size(width = 22.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(tp.discountBg),
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(0.8f)
                    .height(16.dp)
                    .clip(CircleShape)
                    .background(tp.surface)
                    .border(1.dp, tp.outline, CircleShape),
            ) {
                Box(
                    Modifier
                        .padding(3.dp)
                        .size(width = 26.dp, height = 10.dp)
                        .clip(CircleShape)
                        .background(tp.primary),
                )
            }
            val check by animateFloatAsState(
                if (selected) 1f else 0f,
                spring(dampingRatio = 0.4f, stiffness = 400f),
                label = "check",
            )
            if (check > 0.01f) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer {
                            scaleX = check.coerceAtLeast(0f)
                            scaleY = check.coerceAtLeast(0f)
                            alpha = check.coerceIn(0f, 1f)
                        }
                        .padding(4.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(id.title, color = p.text, fontWeight = FontWeight.Bold)
        Text(id.subtitle, color = p.textMuted, fontSize = 12.sp)
    }
}

private val DARK_BGS = listOf(0xFF0D1117, 0xFF101418, 0xFF1A1B26, 0xFF0F1A14, 0xFF1B1020, 0xFF1E1E1E, 0xFF000000, 0xFF14213D)
private val LIGHT_BGS = listOf(0xFFFFFFFF, 0xFFF7F7F5, 0xFFF1F5F9, 0xFFFFF8E7, 0xFFF3F0FF, 0xFFEFF7F1)
private val ACCENTS = listOf(
    0xFF66C0F4, 0xFF2979FF, 0xFF7C4DFF, 0xFF00E5FF, 0xFF1DE9B6, 0xFF00E676,
    0xFFFFD600, 0xFFFF9100, 0xFFFF1744, 0xFFF50057, 0xFFFFFFFF, 0xFF111111,
)

/** Pick your own colors: dark or light base, background, main color and accent. */
@Composable
private fun CustomThemeEditor(c: com.davoa.mysteam.ui.theme.CustomColors) {
    val p = palette
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .fillMaxWidth()
            .clip(p.shape(6))
            .background(p.surface)
            .border(1.dp, p.outline, p.shape(6))
            .padding(16.dp),
    ) {
        Text("Своя тема", color = p.text, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillChip("Тёмная", c.dark) {
                if (!c.dark) Graph.prefs.setCustom(c.copy(dark = true, bg = DARK_BGS[1]))
            }
            PillChip("Светлая", !c.dark) {
                if (c.dark) Graph.prefs.setCustom(c.copy(dark = false, bg = LIGHT_BGS[1]))
            }
        }
        SwatchRow("Фон", if (c.dark) DARK_BGS else LIGHT_BGS, c.bg) { Graph.prefs.setCustom(c.copy(bg = it)) }
        SwatchRow("Основной цвет", ACCENTS, c.primary) { Graph.prefs.setCustom(c.copy(primary = it)) }
        SwatchRow("Акцент и скидки", ACCENTS, c.accent) { Graph.prefs.setCustom(c.copy(accent = it)) }
    }
}

@Composable
private fun SwatchRow(title: String, colors: List<Long>, selected: Long, onPick: (Long) -> Unit) {
    val p = palette
    Text(title, color = p.textMuted, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(colors) { value ->
            val on = value == selected
            val ring by animateColorAsState(if (on) p.text else Color.Transparent, tween(250), label = "ring")
            val dotSize by androidx.compose.animation.core.animateDpAsState(if (on) 40.dp else 34.dp, spring(dampingRatio = 0.5f), label = "swatch")
            Box(
                Modifier
                    .size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .bounceClick { onPick(value) }
                        .size(dotSize)
                        .clip(CircleShape)
                        .border(2.dp, ring, CircleShape)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(Color(value))
                        .border(1.dp, p.outline, CircleShape),
                )
            }
        }
    }
}
