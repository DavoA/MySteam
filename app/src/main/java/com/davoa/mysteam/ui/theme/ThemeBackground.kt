package com.davoa.mysteam.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** Live animated background drawn behind every screen, depending on the theme. */
@Composable
fun ThemeBackground(p: Palette, modifier: Modifier = Modifier) {
    val effect = p.style.effect
    if (effect == BgEffect.NONE) return
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(effect) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> time = (now - start) / 1_000_000_000f }
        }
    }
    val seeds = remember(effect) { List(90) { Triple(Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) } }
    val tilt = com.davoa.mysteam.fx.rememberTilt(p.style.tilt)
    Canvas(modifier.fillMaxSize()) {
        val shift = tilt.value
        // Overscan a little and move against the tilt for a parallax feel
        if (p.style.tilt) {
            drawContext.transform.translate(shift.x * 36f, shift.y * 28f)
            drawContext.transform.scale(1.08f, 1.08f, center)
        }
        when (effect) {
            BgEffect.SCANLINES -> scanlines(p, time)
            BgEffect.SYNTH -> synth(p, time, seeds)
            BgEffect.PIXEL_STARS -> pixelStars(p, time, seeds)
            BgEffect.GLASS -> glass(p, time)
            BgEffect.HALFTONE -> halftone(p, time)
            BgEffect.CYBER -> cyber(p, time, seeds)
            BgEffect.SNOW -> snow(p, time, seeds)
            BgEffect.NONE -> Unit
        }
    }
}

private fun DrawScope.scanlines(p: Palette, t: Float) {
    // Phosphor glow, horizontal scanlines, a slow bright band rolling down and a tiny flicker
    drawRect(Brush.radialGradient(listOf(p.primary.copy(alpha = 0.10f), Color.Transparent), center = center, radius = size.maxDimension * 0.7f))
    val step = 4f
    var y = 0f
    while (y < size.height) {
        drawLine(Color.Black.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), 1.5f)
        y += step
    }
    val band = (t * 0.12f % 1f) * (size.height + 300f) - 150f
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, p.primary.copy(alpha = 0.06f), Color.Transparent),
            startY = band - 120f,
            endY = band + 120f,
        ),
    )
    val flicker = (sin(t * 37f) * 0.5f + 0.5f) * 0.025f
    drawRect(p.primary.copy(alpha = flicker))
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)), center = center, radius = size.maxDimension * 0.75f))
}

private fun DrawScope.synth(p: Palette, t: Float, seeds: List<Triple<Float, Float, Float>>) {
    val horizon = size.height * 0.62f
    // stars
    seeds.take(50).forEach { (x, y, z) ->
        val a = 0.3f + 0.7f * (sin(t * (1f + z * 2f) + z * 10f) * 0.5f + 0.5f)
        drawCircle(Color.White.copy(alpha = a * 0.7f), 1.2f + z * 1.5f, Offset(x * size.width, y * horizon * 0.8f))
    }
    // striped sun
    val sunR = size.width * 0.28f
    val sunC = Offset(size.width / 2f, horizon - sunR * 0.35f)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFD319), p.primary), startY = sunC.y - sunR, endY = sunC.y + sunR), sunR, sunC, alpha = 0.55f)
    for (i in 0 until 6) {
        val sy = sunC.y + sunR * (0.15f + i * 0.14f)
        drawRect(p.bg2, Offset(sunC.x - sunR, sy), Size(sunR * 2, 3f + i * 1.6f))
    }
    // floor + perspective grid moving toward you
    drawRect(Brush.verticalGradient(listOf(p.bg2, Color(0xFF12002A)), startY = horizon, endY = size.height), Offset(0f, horizon), Size(size.width, size.height - horizon))
    val lineColor = p.primary.copy(alpha = 0.5f)
    val cx = size.width / 2f
    for (i in -12..12) {
        val xBottom = cx + i * size.width * 0.16f
        drawLine(lineColor, Offset(cx + i * 6f, horizon), Offset(xBottom, size.height), 1.5f)
    }
    val phase = (t * 0.35f) % 1f
    for (i in 0 until 14) {
        val k = (i + phase) / 14f
        val y = horizon + (size.height - horizon) * k * k
        drawLine(lineColor.copy(alpha = 0.15f + 0.6f * k), Offset(0f, y), Offset(size.width, y), 1.5f)
    }
    drawLine(p.accent.copy(alpha = 0.8f), Offset(0f, horizon), Offset(size.width, horizon), 2.5f)
    drawRect(Color.Black.copy(alpha = 0.35f))
}

private fun DrawScope.pixelStars(p: Palette, t: Float, seeds: List<Triple<Float, Float, Float>>) {
    val px = 6f
    seeds.forEach { (x, y, z) ->
        val on = floor((t * (1f + z * 3f) + z * 7f) % 2f) == 0f
        if (!on) return@forEach
        val gx = floor(x * size.width / px) * px
        val gy = floor(((y * size.height + t * 12f * (0.3f + z)) % size.height) / px) * px
        val c = when ((z * 3).toInt()) { 0 -> p.primary; 1 -> p.accent; else -> Color.White }
        drawRect(c.copy(alpha = 0.55f), Offset(gx, gy), Size(px, px))
        if (z > 0.8f) {
            drawRect(c.copy(alpha = 0.3f), Offset(gx - px, gy), Size(px, px))
            drawRect(c.copy(alpha = 0.3f), Offset(gx + px, gy), Size(px, px))
            drawRect(c.copy(alpha = 0.3f), Offset(gx, gy - px), Size(px, px))
            drawRect(c.copy(alpha = 0.3f), Offset(gx, gy + px), Size(px, px))
        }
    }
    // pixel mountains at the bottom
    val step = 12f
    var x = 0f
    while (x < size.width) {
        val h = (sin(x * 0.01f) * 0.5f + 0.5f) * 90f + (sin(x * 0.037f) * 0.5f + 0.5f) * 50f
        val top = floor((size.height - h) / step) * step
        drawRect(p.surfaceHi.copy(alpha = 0.55f), Offset(x, top), Size(step, size.height - top))
        x += step
    }
}

private fun DrawScope.glass(p: Palette, t: Float) {
    // Big soft color blobs drifting under the frosted cards
    val blobs = listOf(
        Triple(p.primary, 0.25f, 0.20f),
        Triple(p.accent, 0.80f, 0.35f),
        Triple(Color(0xFF38BDF8), 0.35f, 0.75f),
        Triple(Color(0xFFF472B6), 0.75f, 0.85f),
    )
    blobs.forEachIndexed { i, (c, bx, by) ->
        val ox = sin(t * 0.21f + i * 1.7f) * size.width * 0.12f
        val oy = sin(t * 0.17f + i * 2.3f) * size.height * 0.08f
        val center = Offset(bx * size.width + ox, by * size.height + oy)
        drawCircle(
            Brush.radialGradient(listOf(c.copy(alpha = 0.45f), Color.Transparent), center = center, radius = size.width * 0.55f),
            radius = size.width * 0.55f,
            center = center,
        )
    }
}

private fun DrawScope.halftone(p: Palette, t: Float) {
    // Comic-book rays from the corner and halftone dots fading down the page
    val origin = Offset(size.width * 1.1f, -size.height * 0.1f)
    val rays = 18
    for (i in 0 until rays step 2) {
        val a1 = (PI / 2 * i / rays + t * 0.02f).toFloat() + PI.toFloat() / 2
        val a2 = (PI / 2 * (i + 1) / rays + t * 0.02f).toFloat() + PI.toFloat() / 2
        val r = size.maxDimension * 1.6f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(origin.x, origin.y)
            lineTo(origin.x + r * kotlin.math.cos(a1), origin.y + r * sin(a1))
            lineTo(origin.x + r * kotlin.math.cos(a2), origin.y + r * sin(a2))
            close()
        }
        drawPath(path, p.discountBg.copy(alpha = 0.18f))
    }
    val gap = 18f
    var y = 0f
    var row = 0
    while (y < size.height) {
        val k = y / size.height
        val r = 1f + 5f * k
        var x = if (row % 2 == 0) 0f else gap / 2
        while (x < size.width) {
            drawCircle(p.primary.copy(alpha = 0.10f), r, Offset(x, y))
            x += gap
        }
        y += gap
        row++
    }
}

private fun DrawScope.cyber(p: Palette, t: Float, seeds: List<Triple<Float, Float, Float>>) {
    val grid = 48f
    var x = 0f
    while (x < size.width) {
        drawLine(p.accent.copy(alpha = 0.06f), Offset(x, 0f), Offset(x, size.height), 1f)
        x += grid
    }
    var y = (t * 20f) % grid
    while (y < size.height) {
        drawLine(p.accent.copy(alpha = 0.06f), Offset(0f, y), Offset(size.width, y), 1f)
        y += grid
    }
    // falling code at the edges
    seeds.take(24).forEach { (sx, sy, z) ->
        val left = sx < 0.5f
        val cx = if (left) sx * 60f else size.width - (sx - 0.5f) * 60f
        val cy = ((sy * size.height + t * (60f + z * 120f)) % (size.height + 200f)) - 100f
        for (k in 0 until 6) {
            drawRect(
                p.accent.copy(alpha = (0.35f - k * 0.05f).coerceAtLeast(0f)),
                Offset(cx, cy - k * 12f),
                Size(4f, 8f),
            )
        }
    }
    // scanning beam + occasional glitch bar
    val beam = (t * 0.25f % 1f) * size.height
    drawRect(
        Brush.verticalGradient(listOf(Color.Transparent, p.primary.copy(alpha = 0.10f), Color.Transparent), startY = beam - 60f, endY = beam + 60f),
    )
    if (sin(t * 3.1f) > 0.97f) {
        val gy = (sin(t * 13f) * 0.5f + 0.5f) * size.height
        drawRect(p.discountBg.copy(alpha = 0.25f), Offset(0f, gy), Size(size.width, 6f))
        drawRect(p.accent.copy(alpha = 0.2f), Offset(20f, gy + 8f), Size(size.width * 0.6f, 3f))
    }
    drawRect(Brush.radialGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)), center = center, radius = size.maxDimension * 0.8f))
}

private fun DrawScope.snow(p: Palette, t: Float, seeds: List<Triple<Float, Float, Float>>) {
    drawRect(Brush.verticalGradient(listOf(Color(0x332A5C8F), Color.Transparent), endY = size.height * 0.5f))
    seeds.forEach { (sx, sy, z) ->
        val speed = 20f + z * 55f
        val y = ((sy * size.height + t * speed) % (size.height + 20f)) - 10f
        val x = sx * size.width + sin(t * (0.6f + z) + sx * 20f) * (10f + z * 18f)
        drawCircle(Color.White.copy(alpha = 0.35f + z * 0.5f), 1.5f + z * 3f, Offset(x, y))
    }
    // snow drift at the bottom
    val path = androidx.compose.ui.graphics.Path().apply {
        moveTo(0f, size.height)
        var x = 0f
        while (x <= size.width) {
            lineTo(x, size.height - 24f - (sin(x * 0.012f) * 0.5f + 0.5f) * 26f)
            x += 8f
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, Color.White.copy(alpha = 0.10f))
    drawPath(path, p.primary.copy(alpha = 0.25f), style = Stroke(2f))
}
