package com.ssbprep.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ssbprep.core.designsystem.theme.AppTheme
import com.ssbprep.core.designsystem.theme.TimerStyle

/** Formats milliseconds as mm:ss. */
fun formatClock(millis: Long): String {
    val total = ((millis + 999) / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(total / 60, total % 60)
}

/**
 * Circular countdown. [progress] goes 1f → 0f. Turns amber under 20% and red under 10%
 * so the candidate notices time running out without reading digits.
 */
@Composable
fun TimerRing(
    remainingMillis: Long,
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
    stroke: Dp = 10.dp,
    caption: String? = null,
) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(250), label = "timer")
    val color = when {
        progress < 0.1f -> AppTheme.extended.danger
        progress < 0.2f -> AppTheme.extended.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val clock = formatClock(remainingMillis)
    Box(
        modifier.size(size).semantics { contentDescription = "Time remaining $clock" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val w = stroke.toPx()
            drawArc(track, 0f, 360f, false, style = Stroke(w))
            drawArc(color, -90f, 360f * animated, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clock, style = TimerStyle.copy(fontSize = TimerStyle.fontSize * (size.value / 168f)), color = MaterialTheme.colorScheme.onSurface)
            if (caption != null) {
                Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Thin linear time bar for compact layouts (WAT). */
@Composable
fun TimeBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(120), label = "bar")
    val color = when {
        progress < 0.2f -> AppTheme.extended.warning
        else -> MaterialTheme.colorScheme.primary
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.fillMaxWidth().height(height)) {
        val h = size.height
        drawLine(track, start = androidx.compose.ui.geometry.Offset(h / 2, h / 2), end = androidx.compose.ui.geometry.Offset(size.width - h / 2, h / 2), strokeWidth = h, cap = StrokeCap.Round)
        if (animated > 0f) {
            drawLine(color, start = androidx.compose.ui.geometry.Offset(h / 2, h / 2), end = androidx.compose.ui.geometry.Offset(h / 2 + (size.width - h) * animated, h / 2), strokeWidth = h, cap = StrokeCap.Round)
        }
    }
}
