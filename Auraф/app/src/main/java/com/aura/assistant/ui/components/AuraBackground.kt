package com.aura.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AuraBackground(
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "aura_bg")
    val time by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (animated) 36_000 else 1, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aura_bg_time",
    )
    val base = scheme.background
    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(base)
            val primary = scheme.primary
            val secondary = scheme.secondary
            val tertiary = scheme.tertiary
            val phase = time * 2f * Math.PI.toFloat()
            drawGlow(
                center = Offset(
                    size.width * (0.16f + 0.06f * cos(phase)),
                    size.height * (0.20f + 0.04f * sin(phase * 0.8f)),
                ),
                radius = size.minDimension * 0.75f,
                color = primary,
                alpha = if (isDark(scheme.background)) 0.17f else 0.10f,
            )
            drawGlow(
                center = Offset(
                    size.width * (0.88f + 0.05f * sin(phase * 0.7f)),
                    size.height * (0.34f + 0.05f * cos(phase * 0.9f)),
                ),
                radius = size.minDimension * 0.65f,
                color = secondary,
                alpha = if (isDark(scheme.background)) 0.10f else 0.07f,
            )
            drawGlow(
                center = Offset(
                    size.width * (0.68f + 0.07f * cos(phase * 0.6f + 1.4f)),
                    size.height * (0.92f + 0.03f * sin(phase * 0.5f)),
                ),
                radius = size.minDimension * 0.6f,
                color = tertiary,
                alpha = if (isDark(scheme.background)) 0.07f else 0.05f,
            )
            drawStars(time, if (isDark(scheme.background)) 0.10f else 0.05f)
        }
        content()
    }
}

private fun DrawScope.drawGlow(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.35f), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawStars(time: Float, alpha: Float) {
    repeat(26) { index ->
        val seed = index * 37.17f
        val x = ((seed * 13.7f) % 100f) / 100f * size.width
        val y = ((seed * 7.31f + 11f) % 100f) / 100f * size.height
        val twinkle = (0.4f + 0.6f * (0.5f + 0.5f * sin(time * 2f * Math.PI.toFloat() + index))).coerceIn(0f, 1f)
        drawCircle(
            color = Color.White.copy(alpha = alpha * twinkle),
            radius = if (index % 5 == 0) 1.5f else 0.9f,
            center = Offset(x, y),
        )
    }
}

private fun isDark(color: Color): Boolean {
    val luminance = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue
    return luminance < 0.5f
}
