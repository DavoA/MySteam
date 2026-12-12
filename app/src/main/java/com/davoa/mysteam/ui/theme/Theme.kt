package com.davoa.mysteam.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AppThemeId(val key: String, val title: String, val subtitle: String) {
    STEAM("steam", "Steam", "Классика"),
    NEON("neon", "Неон", "Киберпанк"),
    MINIMAL("minimal", "Минимал", "Светлая"),
    MIDNIGHT("midnight", "Полночь", "Чёрный и золото"),
    CUSTOM("custom", "Своя", "Твои цвета");

    companion object {
        fun from(key: String?): AppThemeId = entries.firstOrNull { it.key == key } ?: STEAM
    }
}

@Immutable
data class Palette(
    val isDark: Boolean,
    val bg: Color,
    val bg2: Color,
    val surface: Color,
    val surfaceHi: Color,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val text: Color,
    val textMuted: Color,
    val discountBg: Color,
    val discountText: Color,
    val positive: Color,
    val negative: Color,
    val outline: Color,
    val radius: Dp,
)

/** Colors of the user's own theme, edited in settings. */
data class CustomColors(val dark: Boolean, val bg: Long, val primary: Long, val accent: Long) {
    companion object {
        val DEFAULT = CustomColors(dark = true, bg = 0xFF101418, primary = 0xFF7C4DFF, accent = 0xFF00E5FF)
    }
}

fun customPalette(c: CustomColors): Palette {
    val bg = Color(c.bg)
    val primary = Color(c.primary)
    val accent = Color(c.accent)
    val text = if (c.dark) Color(0xFFF2F2F2) else Color(0xFF141414)
    return Palette(
        isDark = c.dark,
        bg = bg,
        bg2 = lerp(bg, Color.Black, if (c.dark) 0.3f else 0.05f),
        surface = if (c.dark) lerp(bg, Color.White, 0.06f) else Color.White,
        surfaceHi = lerp(bg, if (c.dark) Color.White else Color.Black, if (c.dark) 0.13f else 0.07f),
        primary = primary,
        onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White,
        accent = accent,
        text = text,
        textMuted = lerp(text, bg, 0.42f),
        discountBg = accent,
        discountText = if (accent.luminance() > 0.5f) Color.Black else Color.White,
        positive = primary,
        negative = Color(0xFFE5484D),
        outline = lerp(bg, text, 0.14f),
        radius = 14.dp,
    )
}

fun paletteFor(id: AppThemeId, custom: CustomColors = CustomColors.DEFAULT): Palette = when (id) {
    AppThemeId.CUSTOM -> customPalette(custom)
    AppThemeId.STEAM -> Palette(
        isDark = true,
        bg = Color(0xFF1B2838), bg2 = Color(0xFF171A21),
        surface = Color(0xFF16202D), surfaceHi = Color(0xFF2A3F5A),
        primary = Color(0xFF66C0F4), onPrimary = Color(0xFF0B1A26),
        accent = Color(0xFF1A9FFF),
        text = Color(0xFFE6EDF3), textMuted = Color(0xFF8F98A0),
        discountBg = Color(0xFF4C6B22), discountText = Color(0xFFBEEE11),
        positive = Color(0xFF66C0F4), negative = Color(0xFFC35C2C),
        outline = Color(0xFF2A3F5A),
        radius = 8.dp,
    )
    AppThemeId.NEON -> Palette(
        isDark = true,
        bg = Color(0xFF0B0614), bg2 = Color(0xFF170A30),
        surface = Color(0xFF1A1030), surfaceHi = Color(0xFF2A1A4D),
        primary = Color(0xFF00F0FF), onPrimary = Color(0xFF001418),
        accent = Color(0xFFFF2BD6),
        text = Color(0xFFF2E9FF), textMuted = Color(0xFF9C8FBF),
        discountBg = Color(0xFFFF2BD6), discountText = Color(0xFFFFFFFF),
        positive = Color(0xFF00F0FF), negative = Color(0xFFFF5370),
        outline = Color(0xFF3A2A66),
        radius = 16.dp,
    )
    AppThemeId.MINIMAL -> Palette(
        isDark = false,
        bg = Color(0xFFF7F7F5), bg2 = Color(0xFFEDEDEA),
        surface = Color(0xFFFFFFFF), surfaceHi = Color(0xFFEFEFEC),
        primary = Color(0xFF111111), onPrimary = Color(0xFFFFFFFF),
        accent = Color(0xFFFF4D2E),
        text = Color(0xFF111111), textMuted = Color(0xFF6B6B6B),
        discountBg = Color(0xFFFF4D2E), discountText = Color(0xFFFFFFFF),
        positive = Color(0xFF1E8E5A), negative = Color(0xFFD23B2A),
        outline = Color(0xFFE2E2DF),
        radius = 20.dp,
    )
    AppThemeId.MIDNIGHT -> Palette(
        isDark = true,
        bg = Color(0xFF000000), bg2 = Color(0xFF0B0B0B),
        surface = Color(0xFF121212), surfaceHi = Color(0xFF1E1E1E),
        primary = Color(0xFFF5C451), onPrimary = Color(0xFF1A1200),
        accent = Color(0xFFFF8A3D),
        text = Color(0xFFF5F5F5), textMuted = Color(0xFF8A8A8A),
        discountBg = Color(0xFFF5C451), discountText = Color(0xFF000000),
        positive = Color(0xFFF5C451), negative = Color(0xFFFF6B5A),
        outline = Color(0xFF262626),
        radius = 14.dp,
    )
}

val LocalPalette = compositionLocalOf { paletteFor(AppThemeId.STEAM) }

val palette: Palette
    @Composable get() = LocalPalette.current

private val baseType = Typography()

private val AppTypography = Typography(
    headlineLarge = baseType.headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    headlineMedium = baseType.headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp),
    headlineSmall = baseType.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
    titleLarge = baseType.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = baseType.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = baseType.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

/** Theme switching animates every color, so changing theme in settings morphs smoothly. */
@Composable
fun MySteamTheme(id: AppThemeId, custom: CustomColors, content: @Composable () -> Unit) {
    val t = paletteFor(id, custom)
    val spec = tween<Color>(durationMillis = 650)
    val bg by animateColorAsState(t.bg, spec, label = "bg")
    val bg2 by animateColorAsState(t.bg2, spec, label = "bg2")
    val surface by animateColorAsState(t.surface, spec, label = "surface")
    val surfaceHi by animateColorAsState(t.surfaceHi, spec, label = "surfaceHi")
    val primary by animateColorAsState(t.primary, spec, label = "primary")
    val onPrimary by animateColorAsState(t.onPrimary, spec, label = "onPrimary")
    val accent by animateColorAsState(t.accent, spec, label = "accent")
    val text by animateColorAsState(t.text, spec, label = "text")
    val textMuted by animateColorAsState(t.textMuted, spec, label = "textMuted")
    val discountBg by animateColorAsState(t.discountBg, spec, label = "discountBg")
    val discountText by animateColorAsState(t.discountText, spec, label = "discountText")
    val positive by animateColorAsState(t.positive, spec, label = "positive")
    val negative by animateColorAsState(t.negative, spec, label = "negative")
    val outline by animateColorAsState(t.outline, spec, label = "outline")
    val radius by animateDpAsState(t.radius, tween(650), label = "radius")

    val p = Palette(
        isDark = t.isDark, bg = bg, bg2 = bg2, surface = surface, surfaceHi = surfaceHi,
        primary = primary, onPrimary = onPrimary, accent = accent, text = text, textMuted = textMuted,
        discountBg = discountBg, discountText = discountText, positive = positive, negative = negative,
        outline = outline, radius = radius,
    )

    val scheme = if (p.isDark) {
        darkColorScheme(
            primary = p.primary, onPrimary = p.onPrimary, secondary = p.accent, onSecondary = p.onPrimary,
            background = p.bg, onBackground = p.text, surface = p.surface, onSurface = p.text,
            surfaceVariant = p.surfaceHi, onSurfaceVariant = p.textMuted, outline = p.outline,
            surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surfaceHi,
        )
    } else {
        lightColorScheme(
            primary = p.primary, onPrimary = p.onPrimary, secondary = p.accent, onSecondary = p.onPrimary,
            background = p.bg, onBackground = p.text, surface = p.surface, onSurface = p.text,
            surfaceVariant = p.surfaceHi, onSurfaceVariant = p.textMuted, outline = p.outline,
            surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surfaceHi,
        )
    }

    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
