package com.aura.assistant.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aura.assistant.data.ContextPlan
import com.aura.assistant.ui.theme.AuraAmber
import com.aura.assistant.ui.theme.AuraMint
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ContextGauge(
    plan: ContextPlan,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val total = (plan.serverRamGb * 1024.0).coerceAtLeast(1.0)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(plan) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }

    val segments = listOf(
        Segment("Модель", plan.modelMb, scheme.primary),
        Segment("KV-кэш", plan.estimatedKvMb, scheme.tertiary),
        Segment("Другие", plan.otherLoadedMb, AuraAmber),
        Segment("Служебное", plan.overheadMb, scheme.onSurfaceVariant.copy(alpha = 0.45f)),
        Segment("Свободно", (total - plan.estimatedTotalMb).coerceAtLeast(0.0), scheme.outlineVariant.copy(alpha = 0.45f)),
    )

    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (compact) "Контекст" else "Контекст-автопилот",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Badge(plan.contextLabel, scheme.secondary)
        }
        Spacer(Modifier.height(if (compact) 7.dp else 10.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(if (compact) 8.dp else 13.dp)
        ) {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            val clip = Path().apply {
                addRoundRect(
                    RoundRect(
                        rect = androidx.compose.ui.geometry.Rect(Offset.Zero, size),
                        topLeft = radius,
                        topRight = radius,
                        bottomRight = radius,
                        bottomLeft = radius,
                    )
                )
            }
            drawRoundRect(color = scheme.surfaceVariant, cornerRadius = radius)
            clipPath(clip) {
                var x = 0f
                segments.forEach { segment ->
                    val width = (segment.valueMb / total).toFloat() * size.width * progress.value
                    if (width > 0.5f) {
                        drawRect(
                            color = segment.color,
                            topLeft = Offset(x, 0f),
                            size = androidx.compose.ui.geometry.Size(width, size.height),
                        )
                        x += width
                    }
                }
            }
        }
        if (!compact) {
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LegendDot("Модель", plan.modelMb, scheme.primary, Modifier.weight(1f))
                LegendDot("KV", plan.estimatedKvMb, scheme.tertiary, Modifier.weight(1f))
                LegendDot("Свободно", (total - plan.estimatedTotalMb).coerceAtLeast(0.0), scheme.outlineVariant, Modifier.weight(1f))
            }
            Spacer(Modifier.height(9.dp))
            Text(
                "KV ≈ ${String.format(Locale.US, "%.1f", plan.estimatedKvMb)} МБ · " +
                    "${String.format(Locale.US, "%.3f", plan.kvMbPerToken)} МБ/токен · RAM сервера ${plan.serverRamGb} ГБ",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(7.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(11.dp))
                    .background(scheme.primary.copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(15.dp).padding(top = 1.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    plan.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun ContextPill(
    plan: ContextPlan?,
    usage: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val text = if (plan == null) "ctx —" else "ctx ${plan.contextLabel} · ${(usage * 100).roundToInt()}%"
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.9f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(Icons.Rounded.Memory, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(13.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        if (plan != null) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(if (usage > 0.85f) AuraAmber else AuraMint, CircleShape)
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, valueMb: Double, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Spacer(Modifier.width(5.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                String.format(Locale.US, "%.1f ГБ", valueMb / 1024.0),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private data class Segment(val label: String, val valueMb: Double, val color: Color)

