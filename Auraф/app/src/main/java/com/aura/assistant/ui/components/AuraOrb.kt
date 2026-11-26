package com.aura.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aura.assistant.ui.theme.AuraMint
import com.aura.assistant.ui.theme.AuraPink
import kotlin.math.cos
import kotlin.math.sin

enum class OrbState { IDLE, THINKING, STREAMING, LISTENING }

@Composable
fun AuraOrb(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    state: OrbState = OrbState.IDLE,
) {
    val scheme = MaterialTheme.colorScheme
    val primary = scheme.primary
    val secondary = scheme.secondary
    val tertiary = scheme.tertiary
    val duration = when (state) {
        OrbState.IDLE -> 9000
        OrbState.THINKING -> 3200
        OrbState.STREAMING -> 4200
        OrbState.LISTENING -> 2400
    }
    val transition = rememberInfiniteTransition(label = "orb_$state")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 6.2831855f,
        animationSpec = infiniteRepeatable(
            animation = tween(duration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_angle",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (state == OrbState.IDLE) 2400 else 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_pulse",
    )

    Canvas(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.34f), primary.copy(alpha = 0.10f), Color.Transparent),
                center = center,
                radius = r * 1.45f,
            ),
            radius = r * 1.45f,
            center = center,
        )

        val coreShift = Offset(
            center.x + cos(angle * 0.7f) * r * 0.12f,
            center.y + sin(angle * 0.9f) * r * 0.12f,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    primary,
                    primary.copy(alpha = 0.72f),
                    Color.Transparent,
                ),
                center = Offset(coreShift.x - r * 0.12f, coreShift.y - r * 0.18f),
                radius = r * 0.95f,
            ),
            radius = r * 0.86f,
            center = coreShift,
        )

        val orbitColors = listOf(secondary, tertiary, AuraMint, AuraPink)
        repeat(4) { index ->
            val a = angle + index * (6.2831855f / 4f)
            val orbit = r * (0.45f + index * 0.06f)
            val dotCenter = Offset(
                center.x + cos(a) * orbit,
                center.y + sin(a) * orbit,
            )
            drawCircle(
                color = orbitColors[index].copy(alpha = 0.80f),
                radius = r * (0.075f - index * 0.008f),
                center = dotCenter,
            )
            drawCircle(
                color = orbitColors[index].copy(alpha = 0.18f),
                radius = r * (0.18f - index * 0.015f),
                center = dotCenter,
            )
        }

        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color.Transparent,
                    secondary.copy(alpha = 0.55f),
                    Color.Transparent,
                    tertiary.copy(alpha = 0.35f),
                    Color.Transparent,
                ),
            ),
            radius = r * 0.92f,
            center = center,
            style = Stroke(width = 1.6.dp.toPx()),
        )

        drawCircle(
            color = Color.White.copy(alpha = 0.12f),
            radius = r * 0.32f,
            center = Offset(center.x - r * 0.18f, center.y - r * 0.22f),
        )
    }
}
