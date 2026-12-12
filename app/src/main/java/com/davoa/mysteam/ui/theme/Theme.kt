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
    CUSTOM("custom", "Своя", "Твои цвета"),
    TERMINAL("terminal", "Терминал", "Ретро-монитор"),
    SYNTHWAVE("synthwave", "Синтвейв", "Неон 80-х"),
    PIXEL("pixel", "Пиксели", "8-бит"),
    GLASS("glass", "Стекло", "Матовое стекло"),
    COMIC("comic", "Комикс", "Обводка и точки"),
    CYBER("cyber", "Кибер HUD", "Глитч и срезы"),
    WINTER("winter", "Зима", "Снег и гирлянда");

    companion object {
        fun from(key: String?): AppThemeId = entries.firstOrNull { it.key == key } ?: STEAM
    }
}

enum class CardShape { ROUNDED, CUT, SQUARE, PIXEL }
enum class BgEffect { NONE, SCANLINES, SYNTH, PIXEL_STARS, GLASS, HALFTONE, CYBER, SNOW }
enum class ThemeMotion { SLIDE, FADE, ZOOM, STEP, POP, GLITCH }
enum class SoundKind { NONE, BLIP, BEEP, TICK, CHIME, POP, SOFT, SYNTH }
enum class FontKind { DEFAULT, MONO, CONDENSED, CASUAL, SERIF }

/** Everything about a theme beyond colors: fonts, shapes, live background, motion. */
@Immutable
data class ThemeStyle(
    val font: FontKind = FontKind.DEFAULT,
    val shape: CardShape = CardShape.ROUNDED,
    val effect: BgEffect = BgEffect.NONE,
    val transition: ThemeMotion = ThemeMotion.SLIDE,
    val upperTitles: Boolean = false,
    val glow: Boolean = false,
    val border: Dp = 0.dp,
    val typewriter: Boolean = false,
    val tiltOnPress: Boolean = false,
    val titlePrefix: String = "",
    val sound: SoundKind = SoundKind.NONE,
    /** Background follows phone tilt. */
    val tilt: Boolean = false,
    /** Comic "БАМ!" bursts on tap. */
    val bursts: Boolean = false,
)

/** Pixel-art corners: stepped instead of round. */
private val PixelShape = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val s = 8f
    val w = size.width
    val h = size.height
    moveTo(s, 0f); lineTo(w - s, 0f); lineTo(w - s, s); lineTo(w, s)
    lineTo(w, h - s); lineTo(w - s, h - s); lineTo(w - s, h); lineTo(s, h)
    lineTo(s, h - s); lineTo(0f, h - s); lineTo(0f, s); lineTo(s, s); close()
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
    val style: ThemeStyle = ThemeStyle(),
) {
    /** Card shape for this theme; [extra] makes bigger cards a little rounder. */
    fun shape(extra: Int = 0): androidx.compose.ui.graphics.Shape = when (style.shape) {
        CardShape.ROUNDED -> androidx.compose.foundation.shape.RoundedCornerShape(radius + extra.dp)
        CardShape.CUT -> androidx.compose.foundation.shape.CutCornerShape(
            topStart = (10 + extra / 2).dp, topEnd = 0.dp, bottomEnd = (10 + extra / 2).dp, bottomStart = 0.dp,
        )
        CardShape.SQUARE -> androidx.compose.foundation.shape.RoundedCornerShape(2.dp)
        CardShape.PIXEL -> PixelShape
    }

    /** Shape for chips and round buttons. */
    fun pill(): androidx.compose.ui.graphics.Shape =
        if (style.shape == CardShape.ROUNDED) androidx.compose.foundation.shape.CircleShape else shape(0)
}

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
    AppThemeId.TERMINAL -> Palette(
        isDark = true,
        bg = Color(0xFF040A05), bg2 = Color(0xFF000000),
        surface = Color(0xFF07140A), surfaceHi = Color(0xFF0F2616),
        primary = Color(0xFF33FF66), onPrimary = Color(0xFF001A08),
        accent = Color(0xFFFFB000),
        text = Color(0xFFA6FFBC), textMuted = Color(0xFF4C9E63),
        discountBg = Color(0xFF33FF66), discountText = Color(0xFF001A08),
        positive = Color(0xFF33FF66), negative = Color(0xFFFF5555),
        outline = Color(0xFF1F5A30),
        radius = 0.dp,
        style = ThemeStyle(
            font = FontKind.MONO, shape = CardShape.SQUARE, effect = BgEffect.SCANLINES, transition = ThemeMotion.FADE,
            upperTitles = true, glow = true, border = 1.dp, typewriter = true, titlePrefix = "> ",
            sound = SoundKind.BEEP,
        ),
    )
    AppThemeId.SYNTHWAVE -> Palette(
        isDark = true,
        bg = Color(0xFF1A0B2E), bg2 = Color(0xFF0D0221),
        surface = Color(0xD9261447), surfaceHi = Color(0xFF3B1C6B),
        primary = Color(0xFFFF2E97), onPrimary = Color(0xFFFFFFFF),
        accent = Color(0xFF00E5FF),
        text = Color(0xFFFDF0FF), textMuted = Color(0xFFB89AD6),
        discountBg = Color(0xFFFFD319), discountText = Color(0xFF1A0B2E),
        positive = Color(0xFF00E5FF), negative = Color(0xFFFF4365),
        outline = Color(0xFF5A2A8C),
        radius = 12.dp,
        style = ThemeStyle(
            font = FontKind.CONDENSED, effect = BgEffect.SYNTH, transition = ThemeMotion.ZOOM,
            upperTitles = true, glow = true, border = 1.dp, sound = SoundKind.SYNTH, tilt = true,
        ),
    )
    AppThemeId.PIXEL -> Palette(
        isDark = true,
        bg = Color(0xFF1D1D3B), bg2 = Color(0xFF101028),
        surface = Color(0xFF2B2B54), surfaceHi = Color(0xFF3C3C74),
        primary = Color(0xFFFCE45C), onPrimary = Color(0xFF101028),
        accent = Color(0xFFFC5C65),
        text = Color(0xFFFFFFFF), textMuted = Color(0xFFA0A0D0),
        discountBg = Color(0xFF6ABE30), discountText = Color(0xFF101028),
        positive = Color(0xFF6ABE30), negative = Color(0xFFFC5C65),
        outline = Color(0xFF000000),
        radius = 0.dp,
        style = ThemeStyle(
            font = FontKind.MONO, shape = CardShape.PIXEL, effect = BgEffect.PIXEL_STARS, transition = ThemeMotion.STEP,
            upperTitles = true, border = 3.dp, sound = SoundKind.BLIP,
        ),
    )
    AppThemeId.GLASS -> Palette(
        isDark = true,
        bg = Color(0xFF0F172A), bg2 = Color(0xFF1E1B4B),
        surface = Color(0x1AFFFFFF), surfaceHi = Color(0x29FFFFFF),
        primary = Color(0xFFA5B4FC), onPrimary = Color(0xFF0F172A),
        accent = Color(0xFFF0ABFC),
        text = Color(0xFFF8FAFC), textMuted = Color(0xFFCBD5E1),
        discountBg = Color(0xFFF0ABFC), discountText = Color(0xFF0F172A),
        positive = Color(0xFF86EFAC), negative = Color(0xFFFCA5A5),
        outline = Color(0x33FFFFFF),
        radius = 22.dp,
        style = ThemeStyle(effect = BgEffect.GLASS, transition = ThemeMotion.FADE, border = 1.dp, sound = SoundKind.SOFT, tilt = true),
    )
    AppThemeId.COMIC -> Palette(
        isDark = false,
        bg = Color(0xFFFFF8E1), bg2 = Color(0xFFFFE9A8),
        surface = Color(0xFFFFFFFF), surfaceHi = Color(0xFFFFF1C1),
        primary = Color(0xFFE53935), onPrimary = Color(0xFFFFFFFF),
        accent = Color(0xFF1E88E5),
        text = Color(0xFF111111), textMuted = Color(0xFF5A5A5A),
        discountBg = Color(0xFFFFEB3B), discountText = Color(0xFF111111),
        positive = Color(0xFF43A047), negative = Color(0xFFE53935),
        outline = Color(0xFF111111),
        radius = 6.dp,
        style = ThemeStyle(
            font = FontKind.CASUAL, effect = BgEffect.HALFTONE, transition = ThemeMotion.POP,
            upperTitles = true, border = 2.5.dp, tiltOnPress = true, sound = SoundKind.POP, bursts = true,
        ),
    )
    AppThemeId.CYBER -> Palette(
        isDark = true,
        bg = Color(0xFF0A0A12), bg2 = Color(0xFF000000),
        surface = Color(0xFF10101C), surfaceHi = Color(0xFF1A1A2E),
        primary = Color(0xFFFCEE0A), onPrimary = Color(0xFF000000),
        accent = Color(0xFF00F0FF),
        text = Color(0xFFE8F7FF), textMuted = Color(0xFF6B7C93),
        discountBg = Color(0xFFFF003C), discountText = Color(0xFFFFFFFF),
        positive = Color(0xFF00F0FF), negative = Color(0xFFFF003C),
        outline = Color(0xFF2A2A40),
        radius = 0.dp,
        style = ThemeStyle(
            font = FontKind.CONDENSED, shape = CardShape.CUT, effect = BgEffect.CYBER, transition = ThemeMotion.GLITCH,
            upperTitles = true, glow = true, border = 1.dp, titlePrefix = "// ", sound = SoundKind.TICK,
        ),
    )
    AppThemeId.WINTER -> Palette(
        isDark = true,
        bg = Color(0xFF0B1D33), bg2 = Color(0xFF061224),
        surface = Color(0xE612294A), surfaceHi = Color(0xFF1C3A63),
        primary = Color(0xFF9AD7FF), onPrimary = Color(0xFF061224),
        accent = Color(0xFFFF4D6D),
        text = Color(0xFFF1F8FF), textMuted = Color(0xFF9FB6CF),
        discountBg = Color(0xFFFF4D6D), discountText = Color(0xFFFFFFFF),
        positive = Color(0xFF7CE0A6), negative = Color(0xFFFF4D6D),
        outline = Color(0xFF24446E),
        radius = 18.dp,
        style = ThemeStyle(font = FontKind.SERIF, effect = BgEffect.SNOW, transition = ThemeMotion.FADE, glow = true, sound = SoundKind.CHIME),
    )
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

private fun fontFamily(kind: FontKind): androidx.compose.ui.text.font.FontFamily? = when (kind) {
    FontKind.DEFAULT -> null
    FontKind.MONO -> androidx.compose.ui.text.font.FontFamily.Monospace
    FontKind.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
    FontKind.CONDENSED -> androidx.compose.ui.text.font.FontFamily(
        android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL),
    )
    FontKind.CASUAL -> androidx.compose.ui.text.font.FontFamily(
        android.graphics.Typeface.create("casual", android.graphics.Typeface.NORMAL),
    )
}

private fun typographyFor(kind: FontKind): Typography {
    val family = fontFamily(kind) ?: return AppTypography
    val t = AppTypography
    fun f(st: androidx.compose.ui.text.TextStyle) = st.copy(fontFamily = family)
    return Typography(
        displayLarge = f(t.displayLarge), displayMedium = f(t.displayMedium), displaySmall = f(t.displaySmall),
        headlineLarge = f(t.headlineLarge), headlineMedium = f(t.headlineMedium), headlineSmall = f(t.headlineSmall),
        titleLarge = f(t.titleLarge), titleMedium = f(t.titleMedium), titleSmall = f(t.titleSmall),
        bodyLarge = f(t.bodyLarge), bodyMedium = f(t.bodyMedium), bodySmall = f(t.bodySmall),
        labelLarge = f(t.labelLarge), labelMedium = f(t.labelMedium), labelSmall = f(t.labelSmall),
    )
}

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
        outline = outline, radius = radius, style = t.style,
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
        val typography = androidx.compose.runtime.remember(t.style.font) { typographyFor(t.style.font) }
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
