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
import androidx.compose.material.icons.rounded.Check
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
                    ThemePreview(id, selected = id == theme) { Graph.prefs.setTheme(id) }
                }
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

            SettingsTitle(Icons.Rounded.Info, "О приложении", 5)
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
            .clip(RoundedCornerShape(p.radius + 6.dp))
            .background(p.surface)
            .border(1.dp, p.outline, RoundedCornerShape(p.radius + 6.dp))
            .padding(16.dp),
        content = content,
    )
}

/** Mini mock-up of the app drawn in the theme's own colors. */
@Composable
private fun ThemePreview(id: AppThemeId, selected: Boolean, onClick: () -> Unit) {
    val p = palette
    val tp = paletteFor(id)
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
