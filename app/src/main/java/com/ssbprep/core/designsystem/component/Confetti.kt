package com.ssbprep.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin
import kotlin.random.Random

private data class Piece(val x: Float, val delay: Float, val speed: Float, val drift: Float, val spin: Float, val size: Float, val color: Color)

/** A one-shot confetti burst that falls across the screen. */
@Composable
fun ConfettiBurst(modifier: Modifier = Modifier, pieces: Int = 140, durationMs: Int = 3800) {
    val colors = listOf(
        Color(0xFFB3202A), Color(0xFF0B2A5B), Color(0xFF2F80D1), Color(0xFFF59E0B),
        Color(0xFF16A34A), Color(0xFF7C3AED), Color(0xFFDB2777), Color(0xFF0D9488),
    )
    val list = remember {
        List(pieces) {
            Piece(
                x = Random.nextFloat(),
                delay = Random.nextFloat() * 0.35f,
                speed = 0.7f + Random.nextFloat() * 0.6f,
                drift = (Random.nextFloat() - 0.5f) * 0.25f,
                spin = Random.nextFloat() * 720f,
                size = 6f + Random.nextFloat() * 8f,
                color = colors[it % colors.size],
            )
        }
    }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(durationMs, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize()) {
        val p = t.value
        list.forEach { c ->
            val local = ((p - c.delay) / (1f - c.delay)).coerceIn(0f, 1f)
            if (local <= 0f || local >= 1f) return@forEach
            val y = -40f + local * c.speed * (size.height + 120f)
            val x = (c.x + c.drift * local + sin(local * 12f + c.x * 10f) * 0.02f) * size.width
            rotate(c.spin * local, Offset(x, y)) {
                drawRect(c.color.copy(alpha = 1f - local * 0.3f), topLeft = Offset(x - c.size / 2, y - c.size / 3), size = Size(c.size, c.size * 0.6f))
            }
        }
    }
}
