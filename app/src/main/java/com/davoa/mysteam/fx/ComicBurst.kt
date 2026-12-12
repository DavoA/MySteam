package com.davoa.mysteam.fx

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Comic-book "БАМ!" bursts that pop where you tap (comic theme only). */
object ComicBurst {
    data class Burst(val id: Long, val x: Float, val y: Float, val word: String, val angle: Float)

    private val words = listOf("БАМ!", "ПОУ!", "ВЖУХ!", "БУМ!", "ХЛОП!", "ЩЁЛК!", "ВАУ!")
    val bursts = mutableStateListOf<Burst>()

    fun fire(x: Float, y: Float) {
        if (bursts.size > 4) bursts.removeAt(0)
        bursts.add(Burst(System.nanoTime(), x, y, words.random(), Random.nextFloat() * 24f - 12f))
    }
}

@Composable
fun BurstOverlay() {
    Box(Modifier.fillMaxSize()) {
        ComicBurst.bursts.toList().forEach { b ->
            key(b.id) { BurstView(b) }
        }
    }
}

@Composable
private fun BurstView(b: ComicBurst.Burst) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(b.id) {
        progress.animateTo(1f, tween(650))
        ComicBurst.bursts.remove(b)
    }
    val sizeDp = 120.dp
    val half = with(LocalDensity.current) { (sizeDp / 2).toPx() }
    Box(
        Modifier
            .offset { IntOffset((b.x - half).toInt(), (b.y - half).toInt()) }
            .size(sizeDp)
            .graphicsLayer {
                val v = progress.value
                val s = if (v < 0.3f) v / 0.3f * 1.15f else 1.15f - (v - 0.3f) * 0.3f
                scaleX = s
                scaleY = s
                alpha = if (v < 0.7f) 1f else 1f - (v - 0.7f) / 0.3f
                rotationZ = b.angle
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val spikes = 12
            val outer = size.minDimension / 2f
            val inner = outer * 0.62f
            val path = Path()
            for (i in 0 until spikes * 2) {
                val r = if (i % 2 == 0) outer else inner
                val a = Math.PI * i / spikes
                val p = Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat())
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, Color(0xFFFFEB3B))
            drawPath(path, Color(0xFF111111), style = Stroke(width = 5f))
        }
        Text(b.word, color = Color(0xFFE53935), fontWeight = FontWeight.Black, fontSize = 20.sp)
    }
}
