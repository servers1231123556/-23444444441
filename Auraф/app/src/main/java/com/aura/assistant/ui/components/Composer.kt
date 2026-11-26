package com.aura.assistant.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ChatComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    isStreaming: Boolean,
    attachedImages: List<String>,
    onRemoveImage: (String) -> Unit,
    onAttach: () -> Unit,
    canAttach: Boolean,
    onVoice: () -> Unit,
    onOpenPrompts: () -> Unit,
    webEnabled: Boolean,
    onToggleWeb: () -> Unit,
    knowledgeEnabled: Boolean,
    onToggleKnowledge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(26.dp)
    val canSend = value.isNotBlank() || attachedImages.isNotEmpty()

    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.97f))
            .border(
                BorderStroke(
                    1.dp,
                    if (focused) scheme.primary.copy(alpha = 0.65f)
                    else scheme.outlineVariant.copy(alpha = 0.85f)
                ),
                shape,
            )
            .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 7.dp)
            .animateContentSize(),
    ) {
        if (attachedImages.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                attachedImages.forEach { path ->
                    Box {
                        LocalImage(
                            path = path,
                            modifier = Modifier.size(62.dp),
                            maxDim = 260,
                        )
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(19.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable { onRemoveImage(path) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Удалить изображение",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 28.dp, max = 150.dp)
                .onFocusChanged { focused = it.isFocused },
            textStyle = TextStyle(
                color = scheme.onSurface,
                fontSize = 16.sp,
                lineHeight = 23.sp,
                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            ),
            cursorBrush = SolidColor(scheme.primary),
            maxLines = 6,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { innerTextField ->
                Box {
                    if (value.isBlank()) {
                        Text(
                            "Спроси Aura…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                    innerTextField()
                }
            },
        )

        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ComposerAction(
                icon = Icons.Rounded.Image,
                description = "Прикрепить изображение",
                active = false,
                enabled = canAttach && !isStreaming,
                onClick = onAttach,
            )
            ComposerAction(
                icon = Icons.Rounded.Public,
                description = "Веб-поиск",
                active = webEnabled,
                onClick = onToggleWeb,
            )
            ComposerAction(
                icon = Icons.Rounded.MenuBook,
                description = "База знаний",
                active = knowledgeEnabled,
                onClick = onToggleKnowledge,
            )
            ComposerAction(
                icon = Icons.Rounded.AutoAwesome,
                description = "Промпты",
                active = false,
                onClick = onOpenPrompts,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onVoice, modifier = Modifier.size(38.dp), enabled = !isStreaming) {
                Icon(
                    Icons.Rounded.Mic,
                    contentDescription = "Голосовой ввод",
                    tint = scheme.onSurfaceVariant.copy(alpha = if (isStreaming) 0.3f else 0.8f),
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier
                    .size(43.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isStreaming -> Brush.linearGradient(listOf(scheme.error, scheme.tertiary))
                            canSend -> Brush.linearGradient(listOf(scheme.primary, scheme.tertiary))
                            else -> Brush.linearGradient(
                                listOf(scheme.surfaceVariant, scheme.surfaceVariant)
                            )
                        }
                    )
                    .clickable(enabled = isStreaming || canSend) {
                        if (isStreaming) onStop() else onSend()
                    },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = isStreaming,
                    transitionSpec = {
                        (fadeIn() + scaleIn(initialScale = 0.7f)) togetherWith (fadeOut() + scaleOut(targetScale = 0.7f))
                    },
                    label = "send_stop",
                ) { streaming ->
                    Icon(
                        if (streaming) Icons.Rounded.Stop else Icons.Rounded.ArrowUpward,
                        contentDescription = if (streaming) "Остановить" else "Отправить",
                        tint = if (streaming || canSend) Color.White else scheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerAction(
    icon: ImageVector,
    description: String,
    active: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (active) scheme.primary.copy(alpha = 0.15f) else Color.Transparent),
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = when {
                !enabled -> scheme.onSurfaceVariant.copy(alpha = 0.28f)
                active -> scheme.primary
                else -> scheme.onSurfaceVariant.copy(alpha = 0.8f)
            },
            modifier = Modifier.size(19.dp),
        )
    }
}
