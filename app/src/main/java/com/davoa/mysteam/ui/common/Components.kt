@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.davoa.mysteam.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.davoa.mysteam.data.Game
import com.davoa.mysteam.data.Load
import com.davoa.mysteam.ui.theme.palette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ------------------------------------------------------------ shared elements

val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Image that flies between a card and the game page. */
@Composable
fun Modifier.sharedImage(key: String): Modifier {
    val shared = LocalSharedScope.current
    val anim = LocalNavAnimScope.current
    if (shared == null || anim == null) return this
    val state = with(shared) { rememberSharedContentState(key) }
    return with(shared) { this@sharedImage.sharedElement(state, anim) }
}

// ------------------------------------------------------------------ loading

class AsyncVM<T>(private val loader: suspend () -> T) : ViewModel() {
    var state by mutableStateOf<Load<T>>(Load.Loading)
        private set
    var refreshing by mutableStateOf(false)
        private set

    init {
        load()
    }

    fun load(refresh: Boolean = false) {
        viewModelScope.launch {
            if (refresh) refreshing = true else if (state !is Load.Ready) state = Load.Loading
            state = try {
                Load.Ready(loader())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (refresh && state is Load.Ready) state else Load.Error(friendly(e))
            }
            refreshing = false
        }
    }
}

@Composable
inline fun <reified T> rememberAsync(key: String, noinline loader: suspend () -> T): AsyncVM<T> =
    viewModel(key = key) { AsyncVM(loader) }

fun friendly(e: Throwable): String {
    com.davoa.mysteam.data.AppLog.error("UI", e)
    return friendlyText(e)
}

private fun friendlyText(e: Throwable): String = when (e) {
    is java.net.UnknownHostException, is java.net.ConnectException -> "Нет подключения к интернету"
    is java.net.SocketTimeoutException -> "Steam долго не отвечает"
    is org.json.JSONException -> "Steam прислал непонятный ответ"
    else -> e.message ?: "Что-то пошло не так"
}

// -------------------------------------------------------------- modifiers

/** Springy press feedback instead of the plain ripple. Put it first in the chain. */
fun Modifier.bounceClick(onClick: () -> Unit): Modifier = composed {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val hapticsOn by com.davoa.mysteam.Graph.prefs.haptics.collectAsState()
    val soundsOn by com.davoa.mysteam.Graph.prefs.sounds.collectAsState()
    val centerHolder = remember { FloatArray(2) }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val style = palette.style
    val pixel = style.shape == com.davoa.mysteam.ui.theme.CardShape.PIXEL
    val scale by animateFloatAsState(
        targetValue = if (pressed) (if (style.tiltOnPress) 0.9f else 0.94f) else 1f,
        animationSpec = if (pixel) androidx.compose.animation.core.snap() else spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "press",
    )
    val tilt by animateFloatAsState(
        targetValue = if (pressed && style.tiltOnPress) -3f else 0f,
        animationSpec = spring(dampingRatio = 0.35f, stiffness = 600f),
        label = "tilt",
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            rotationZ = tilt
        }
        .then(
            if (style.bursts) {
                Modifier.onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    centerHolder[0] = pos.x + coords.size.width / 2f
                    centerHolder[1] = pos.y + coords.size.height / 2f
                }
            } else Modifier,
        )
        .clickable(interactionSource = source, indication = null) {
            if (hapticsOn) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            if (soundsOn) com.davoa.mysteam.fx.Sfx.play(style.sound)
            if (style.bursts) com.davoa.mysteam.fx.ComicBurst.fire(centerHolder[0], centerHolder[1])
            onClick()
        }
}

/** Fade + rise on first appearance; remembered so it doesn't replay when coming back. */
@Composable
fun Modifier.enterAnim(index: Int = 0): Modifier {
    var shown by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (shown) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!shown) {
            delay(index.coerceAtMost(10) * 45L)
            progress.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            shown = true
        }
    }
    return this.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 48f
    }
}

fun Modifier.shimmer(): Modifier = composed {
    val p = palette
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x = transition.animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing)),
        label = "shimmerX",
    )
    this.drawBehind {
        val w = size.width
        drawRect(
            Brush.linearGradient(
                colors = listOf(p.surface, p.surfaceHi, p.surface),
                start = Offset(w * x.value - w, 0f),
                end = Offset(w * x.value, size.height),
            ),
        )
    }
}

// ------------------------------------------------------------------ images

/** Tries each URL in turn until one loads; if none do, draws a neat placeholder with the title. */
@Composable
fun GameImage(
    urls: List<String>,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    title: String? = null,
) {
    val p = palette
    var index by remember(urls) { mutableIntStateOf(0) }
    Box(modifier.background(p.surfaceHi), contentAlignment = Alignment.Center) {
        if (index < urls.size) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(urls[index])
                    .crossfade(350)
                    .build(),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
                onError = { index += 1 },
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(p.primary.copy(alpha = 0.35f), p.surfaceHi, p.accent.copy(alpha = 0.3f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                    Icon(Icons.Rounded.SportsEsports, null, tint = p.text.copy(alpha = 0.6f), modifier = Modifier.size(28.dp))
                    if (!title.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            title,
                            color = p.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ pieces

@Composable
fun PriceTag(game: Game, big: Boolean = false) =
    PriceTag(game.discount, game.finalPrice, game.originalPrice, game.isFree, big)

@Composable
fun PriceTag(discount: Int, final: String?, original: String?, isFree: Boolean, big: Boolean = false) {
    val p = palette
    val fs = if (big) 18.sp else 13.sp
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (discount > 0) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(p.discountBg)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text("-$discount%", color = p.discountText, fontWeight = FontWeight.Black, fontSize = fs)
            }
            Spacer(Modifier.width(8.dp))
            if (original != null) {
                Text(
                    original,
                    color = p.textMuted,
                    fontSize = fs * 0.85f,
                    textDecoration = TextDecoration.LineThrough,
                    maxLines = 1,
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        val label = when {
            isFree -> "Бесплатно"
            final != null -> final
            else -> "—"
        }
        Text(
            label,
            color = p.text,
            fontWeight = FontWeight.Bold,
            fontSize = fs,
            maxLines = 1,
        )
    }
}

/** Horizontal card used in store rows. */
@Composable
fun GameCapsule(game: Game, tag: String, index: Int, width: Dp = 240.dp, onClick: () -> Unit) {
    val p = palette
    Column(
        Modifier
            .enterAnim(index)
            .bounceClick(onClick)
            .width(width),
    ) {
        GameImage(
            game.images,
            Modifier
                .fillMaxWidth()
                .aspectRatio(460f / 215f)
                .sharedImage("img-$tag-${game.appId}")
                .clip(p.shape(0))
                .then(if (p.style.border > 1.dp) Modifier.border(p.style.border, p.outline, p.shape(0)) else Modifier),
            title = game.name,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            game.name,
            color = p.text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        PriceTag(game)
        if (game.badge != null) {
            Spacer(Modifier.height(3.dp))
            Text(game.badge, color = p.textMuted, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    val p = palette
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 4.dp, height = 20.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(p.primary, p.accent))),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            themedTitle(title),
            color = p.text,
            style = themedTitleStyle(MaterialTheme.typography.titleLarge),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (action != null) {
            Text(
                action,
                color = p.primary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
fun PillChip(text: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val p = palette
    val bg by animateColorAsState(if (selected) p.primary else p.surface, tween(260), label = "chipBg")
    val fg by animateColorAsState(if (selected) p.onPrimary else p.text, tween(260), label = "chipFg")
    val border by animateColorAsState(if (selected) Color.Transparent else p.outline, tween(260), label = "chipBorder")
    val shape = p.pill()
    Row(
        Modifier
            .bounceClick(onClick)
            .clip(shape)
            .background(bg)
            .border(maxOf(1.dp, p.style.border * 0.6f), if (p.style.border > 1.dp && !selected) p.outline else border, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun RoundIconButton(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    container: Color = palette.surface.copy(alpha = 0.85f),
    tint: Color = palette.text,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .bounceClick(onClick)
            .size(42.dp)
            .clip(palette.pill())
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun ScreenTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            RoundIconButton(Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack)
        } else {
            Spacer(Modifier.width(10.dp))
        }
        Text(
            themedTitle(title),
            style = themedTitleStyle(MaterialTheme.typography.headlineSmall),
            color = palette.text,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

@Composable
fun ErrorView(message: String, modifier: Modifier = Modifier, onRetry: () -> Unit) {
    val p = palette
    Column(
        modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.CloudOff, null, tint = p.textMuted, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(message, color = p.text, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        PillChip("Повторить", selected = true, onClick = onRetry)
    }
}

@Composable
fun SkeletonBox(modifier: Modifier) {
    Box(
        modifier
            .clip(palette.shape(0))
            .shimmer(),
    )
}

@Composable
fun SkeletonRow() {
    Column {
        SkeletonBox(
            Modifier
                .padding(start = 20.dp, top = 24.dp, bottom = 12.dp)
                .size(width = 180.dp, height = 22.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Column {
                    SkeletonBox(Modifier.size(width = 240.dp, height = 112.dp))
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(Modifier.size(width = 150.dp, height = 14.dp))
                }
            }
        }
    }
}

fun formatNumber(n: Int): String = String.format(java.util.Locale.US, "%,d", n).replace(",", " ")

/** Animated number that counts up from zero. */
@Composable
fun countUp(target: Int): Int {
    val a = remember { Animatable(0f) }
    LaunchedEffect(target) {
        a.animateTo(target.toFloat(), tween(1300, easing = FastOutSlowInEasing))
    }
    return a.value.toInt()
}

/** Blend two palettes; used to tint the game page with its cover colors. */
fun lerpPalette(a: com.davoa.mysteam.ui.theme.Palette, b: com.davoa.mysteam.ui.theme.Palette, t: Float): com.davoa.mysteam.ui.theme.Palette {
    if (t <= 0f) return a
    if (t >= 1f) return b
    fun c(x: Color, y: Color) = androidx.compose.ui.graphics.lerp(x, y, t)
    return a.copy(
        bg = c(a.bg, b.bg), bg2 = c(a.bg2, b.bg2), surface = c(a.surface, b.surface), surfaceHi = c(a.surfaceHi, b.surfaceHi),
        primary = c(a.primary, b.primary), onPrimary = c(a.onPrimary, b.onPrimary), accent = c(a.accent, b.accent),
        outline = c(a.outline, b.outline), positive = c(a.positive, b.positive),
    )
}

/** Palette tinted with the main colors of a game's cover (animated in). */
@Composable
fun rememberCoverPalette(url: String?): com.davoa.mysteam.ui.theme.Palette {
    val base = palette
    val context = LocalContext.current
    var colors by remember(url) { mutableStateOf<Pair<Color, Color>?>(null) }
    LaunchedEffect(url) {
        if (url.isNullOrBlank()) return@LaunchedEffect
        runCatching {
            val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(160).build()
            val result = coil.Coil.imageLoader(context).execute(request)
            val bitmap = (result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@runCatching
            val pal = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                androidx.palette.graphics.Palette.from(bitmap).generate()
            }
            val vibrant = pal.vibrantSwatch?.rgb ?: pal.lightVibrantSwatch?.rgb ?: pal.dominantSwatch?.rgb
            val dark = pal.darkMutedSwatch?.rgb ?: pal.darkVibrantSwatch?.rgb ?: pal.dominantSwatch?.rgb
            if (vibrant != null && dark != null) colors = Color(vibrant) to Color(dark)
        }
    }
    val t by animateFloatAsState(if (colors != null) 1f else 0f, tween(800), label = "cover")
    val pair = colors ?: return base
    val (v, d) = pair
    fun l(x: Color, y: Color, f: Float) = androidx.compose.ui.graphics.lerp(x, y, f)
    val primary = when {
        base.isDark && v.luminance() < 0.3f -> l(v, Color.White, 0.45f)
        !base.isDark && v.luminance() > 0.6f -> l(v, Color.Black, 0.45f)
        else -> v
    }
    val tinted = base.copy(
        bg = if (base.isDark) l(base.bg, d, 0.6f) else l(base.bg, v, 0.07f),
        bg2 = if (base.isDark) l(base.bg2, d, 0.35f) else l(base.bg2, v, 0.05f),
        surface = if (base.isDark) l(base.surface, l(d, Color.White, 0.06f), 0.6f) else l(base.surface, v, 0.04f),
        surfaceHi = l(base.surfaceHi, v, 0.2f),
        primary = primary,
        onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White,
        accent = l(primary, if (base.isDark) Color.White else Color.Black, 0.25f),
        outline = l(base.outline, v, 0.3f),
        positive = primary,
    )
    return lerpPalette(base, tinted, t)
}

/** Title text as the theme wants it: prefix ("> ", "// ") and CAPS for retro themes, typed out in the terminal theme. */
@Composable
fun themedTitle(title: String): String {
    val style = palette.style
    val full = style.titlePrefix + if (style.upperTitles) title.uppercase() else title
    if (!style.typewriter) return full
    var shown by remember(full) { mutableIntStateOf(0) }
    LaunchedEffect(full) {
        while (shown < full.length) {
            delay(28)
            shown++
        }
    }
    val cursor = if (shown < full.length) "█" else ""
    return full.take(shown) + cursor
}

@Composable
fun themedTitleStyle(base: androidx.compose.ui.text.TextStyle): androidx.compose.ui.text.TextStyle {
    val p = palette
    if (!p.style.glow) return base
    return base.copy(shadow = androidx.compose.ui.graphics.Shadow(color = p.primary.copy(alpha = 0.85f), blurRadius = 18f))
}
