package com.aura.assistant.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.data.Message
import com.aura.assistant.data.MessageStats
import com.aura.assistant.data.WebSource
import com.aura.assistant.data.relativeTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MessageBubble(
    message: Message,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false,
    streamingContent: String = "",
    streamingThinking: String = "",
    showThinking: Boolean = true,
    speaking: Boolean = false,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onFork: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onImageClick: (String) -> Unit,
) {
    if (message.isUser) {
        UserBubble(
            message = message,
            modifier = modifier,
            onCopy = onCopy,
            onEdit = onEdit,
            onImageClick = onImageClick,
        )
    } else {
        AssistantBubble(
            message = message,
            modifier = modifier,
            isStreaming = isStreaming,
            streamingContent = streamingContent,
            streamingThinking = streamingThinking,
            showThinking = showThinking,
            speaking = speaking,
            onCopy = onCopy,
            onSpeak = onSpeak,
            onFork = onFork,
            onRegenerate = onRegenerate,
            onRetry = onRetry,
            onImageClick = onImageClick,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserBubble(
    message: Message,
    modifier: Modifier,
    onCopy: () -> Unit,
    onEdit: (() -> Unit)?,
    onImageClick: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Column(
                Modifier
                    .clip(RoundedCornerShape(22.dp, 22.dp, 7.dp, 22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                scheme.primary.copy(alpha = 0.24f),
                                scheme.tertiary.copy(alpha = 0.14f),
                            )
                        )
                    )
                    .border(
                        BorderStroke(1.dp, scheme.primary.copy(alpha = 0.28f)),
                        RoundedCornerShape(22.dp, 22.dp, 7.dp, 22.dp),
                    )
                    .padding(14.dp)
            ) {
                if (message.images.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        message.images.forEach { path ->
                            LocalImage(
                                path = path,
                                modifier = Modifier.size(86.dp),
                                maxDim = 360,
                                onClick = { onImageClick(path) },
                            )
                        }
                    }
                    if (message.content.isNotBlank()) Spacer(Modifier.height(9.dp))
                }
                if (message.content.isNotBlank()) {
                    SelectionContainer {
                        Text(
                            message.content,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurface,
                        )
                    }
                }
            }
            Row(
                Modifier.padding(top = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
                Spacer(Modifier.width(2.dp))
                IconButton(onClick = onCopy, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = "Копировать",
                        modifier = Modifier.size(14.dp),
                        tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
                if (onEdit != null) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Edit,
                            contentDescription = "Изменить",
                            modifier = Modifier.size(14.dp),
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantBubble(
    message: Message,
    modifier: Modifier,
    isStreaming: Boolean,
    streamingContent: String,
    streamingThinking: String,
    showThinking: Boolean,
    speaking: Boolean,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onFork: () -> Unit,
    onRegenerate: (() -> Unit)?,
    onRetry: (() -> Unit)?,
    onImageClick: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val content = if (isStreaming) streamingContent else message.content
    val thinking = if (isStreaming) streamingThinking else message.thinking.orEmpty()

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        AssistantAvatar(active = isStreaming)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Aura",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!message.model.isNullOrBlank()) {
                    Spacer(Modifier.width(7.dp))
                    MetaPill(message.model.substringAfterLast('/').take(28), scheme.secondary)
                }
                if (isStreaming) {
                    Spacer(Modifier.width(8.dp))
                    AnimatedDots()
                }
            }
            Spacer(Modifier.height(6.dp))

            if (showThinking && thinking.isNotBlank()) {
                ThinkingBlock(
                    messageId = message.id,
                    thinking = thinking,
                    streaming = isStreaming && content.isBlank(),
                )
                Spacer(Modifier.height(8.dp))
            }

            if (content.isNotBlank()) {
                MarkdownText(content)
                if (isStreaming) {
                    StreamingCursor()
                }
            } else if (isStreaming) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnimatedDots()
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Aura думает…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            if (message.sources.isNotEmpty() && !isStreaming) {
                Spacer(Modifier.height(10.dp))
                SourcesRow(message.sources)
            }

            if (message.error != null && !isStreaming) {
                Spacer(Modifier.height(9.dp))
                ErrorCard(message.error, onRetry)
            }

            if (!isStreaming) {
                if (message.stats != null) {
                    Spacer(Modifier.height(8.dp))
                    StatsRow(message.stats)
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MessageAction(Icons.Rounded.ContentCopy, "Копировать", onCopy)
                    MessageAction(Icons.Rounded.VolumeUp, "Озвучить", onSpeak, active = speaking)
                    MessageAction(Icons.Rounded.CallSplit, "Ветка", onFork)
                    if (onRegenerate != null) {
                        MessageAction(Icons.Rounded.Refresh, "Заново", onRegenerate)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        relativeTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.55f),
                    )
                }
            }
        }
    }
}

@Composable
private fun AssistantAvatar(active: Boolean) {
    if (active) {
        AuraOrb(size = 30.dp, state = OrbState.THINKING)
    } else {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary,
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun ThinkingBlock(messageId: Long, thinking: String, streaming: Boolean) {
    var expanded by rememberSaveable(messageId) { mutableStateOf(false) }
    LaunchedEffect(streaming) {
        if (streaming) expanded = true
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.85f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                RoundedCornerShape(13.dp),
            )
            .animateContentSize()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Psychology,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                if (streaming) "Размышляет…" else "Размышления",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Text(
                thinking,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontStyle = FontStyle.Italic,
                modifier = Modifier.padding(start = 11.dp, end = 11.dp, bottom = 10.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourcesRow(sources: List<WebSource>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        sources.forEachIndexed { index, source ->
            val isKnowledge = source.url.isBlank()
            val uriHandler = LocalUriHandler.current
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                        CircleShape,
                    )
                    .then(
                        if (!isKnowledge) Modifier.clickable {
                            runCatching { uriHandler.openUri(source.url) }
                        } else Modifier
                    )
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (isKnowledge) Icons.Rounded.MenuBook else Icons.Rounded.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    "${index + 1}. " + (if (isKnowledge) source.title else source.domain.ifBlank { source.title }),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp),
                )
            }
        }
    }
}

@Composable
private fun ErrorCard(error: String, onRetry: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.weight(1f),
        )
        if (onRetry != null) {
            Text(
                "Повторить",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onRetry)
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun StatsRow(stats: MessageStats) {
    val parts = buildList {
        if (stats.evalCount > 0) add("${stats.evalCount} ток.")
        if (stats.tokensPerSecond > 0) add(String.format(Locale.US, "%.1f t/s", stats.tokensPerSecond))
        if (stats.totalMs > 0) add(formatDurationMs(stats.totalMs))
        if (stats.context > 0) add("ctx ${com.aura.assistant.data.formatContext(stats.context)}")
        if (stats.stopped) add("остановлено")
    }
    if (parts.isEmpty()) return
    Text(
        parts.joinToString("  ·  "),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
    )
}

@Composable
private fun MessageAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(30.dp)) {
        Icon(
            icon,
            contentDescription = description,
            modifier = Modifier.size(15.dp),
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun StreamingCursor() {
    val transition = rememberInfiniteTransition(label = "cursor")
    val alpha by transition.animateFloat(
        initialValue = 0.15f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "cursor_alpha",
    )
    Box(
        Modifier
            .padding(top = 4.dp)
            .size(width = 3.dp, height = 14.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = alpha), RoundedCornerShape(2.dp))
    )
}
