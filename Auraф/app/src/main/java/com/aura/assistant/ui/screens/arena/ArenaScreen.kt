package com.aura.assistant.ui.screens.arena

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.assistant.data.formatBytes
import com.aura.assistant.ui.components.AnimatedDots
import com.aura.assistant.ui.components.AuraCard
import com.aura.assistant.ui.components.AuraChip
import com.aura.assistant.ui.components.AuraOrb
import com.aura.assistant.ui.components.AuraWordmark
import com.aura.assistant.ui.components.Badge
import com.aura.assistant.ui.components.EmptyHint
import com.aura.assistant.ui.components.GradientButton
import com.aura.assistant.ui.components.MarkdownText
import com.aura.assistant.ui.components.ModelSelectSheet
import com.aura.assistant.ui.components.OrbState
import com.aura.assistant.ui.components.SectionHeader
import com.aura.assistant.ui.components.StatusDot
import com.aura.assistant.ui.theme.AuraAmber
import com.aura.assistant.ui.theme.AuraMint
import com.aura.assistant.ui.theme.AuraViolet
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ArenaScreen(
    viewModel: ArenaViewModel,
    onOpenModels: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pickA by remember { mutableStateOf(false) }
    var pickB by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AuraWordmark()
                    Spacer(Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { viewModel.refresh() }
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusDot(
                            color = if (state.server.isOnline) AuraMint else MaterialTheme.colorScheme.error,
                            pulsing = state.running || state.server.status == com.aura.assistant.data.ServerStatus.LOADING,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            if (state.server.isOnline) "Ollama ${state.server.version ?: ""}".trim() else "офлайн",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item { ArenaHero(state) }

            item {
                AuraCard(Modifier.fillMaxWidth()) {
                    Text(
                        "Запрос для дуэли",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(9.dp))
                    OutlinedTextField(
                        value = state.prompt,
                        onValueChange = viewModel::setPrompt,
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        maxLines = 5,
                        enabled = !state.running,
                        placeholder = {
                            Text(
                                "Например: объясни разницу между RAG и fine-tuning",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Коротко: что такое векторная БД?",
                            "Сравни REST и gRPC",
                            "Придумай 5 идей для приложения",
                        ).forEach { sample ->
                            AuraChip(
                                text = sample.take(24) + if (sample.length > 24) "…" else "",
                                onClick = { viewModel.setPrompt(sample) },
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ModelSlot(
                        label = "Модель A",
                        model = state.modelA,
                        accent = AuraViolet,
                        enabled = !state.running,
                        onClick = { pickA = true },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = viewModel::swap,
                        enabled = !state.running,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        Icon(
                            Icons.Rounded.SwapHoriz,
                            contentDescription = "Поменять местами",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    ModelSlot(
                        label = "Модель B",
                        model = state.modelB,
                        accent = AuraMint,
                        enabled = !state.running,
                        onClick = { pickB = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (state.running) {
                        GradientButton(
                            text = "Остановить",
                            icon = Icons.Rounded.Stop,
                            onClick = viewModel::stop,
                            colors = listOf(MaterialTheme.colorScheme.error, AuraAmber),
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        GradientButton(
                            text = if (state.sideA.hasAnswer || state.sideB.hasAnswer) "Ещё битва" else "Запустить битву",
                            icon = Icons.Rounded.PlayArrow,
                            onClick = viewModel::run,
                            enabled = state.canRun,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    IconButton(
                        onClick = viewModel::randomPair,
                        enabled = !state.running,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
                    ) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Случайная пара",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (state.server.models.size < 2) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Для арены нужны минимум две модели. Скачайте ещё одну во вкладке «Модели».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.sideA.model.isNotBlank() && (state.sideA.running || state.sideA.hasAnswer || state.sideA.error != null)) {
                item {
                    BattleCard(
                        side = state.sideA,
                        title = "A",
                        accent = AuraViolet,
                        revealed = state.vote != null,
                        modifier = Modifier.animateContentSize(),
                    )
                }
            }
            if (state.sideB.model.isNotBlank() && (state.sideB.running || state.sideB.hasAnswer || state.sideB.error != null)) {
                item {
                    BattleCard(
                        side = state.sideB,
                        title = "B",
                        accent = AuraMint,
                        revealed = state.vote != null,
                        modifier = Modifier.animateContentSize(),
                    )
                }
            }

            if (state.bothDone && state.vote == null) {
                item { VoteCard(state, viewModel::vote) }
            }

            if (state.vote != null) {
                item {
                    AuraCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Голос учтён",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    "Рейтинги ELO обновлены. Проведите ещё одну битву для точности.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = viewModel::resetBattle, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    Icons.Rounded.RestartAlt,
                                    contentDescription = "Сбросить",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Рейтинг арены",
                    subtitle = "ELO по результатам ваших голосов · ${state.ratings.size} моделей",
                    action = {
                        IconButton(onClick = viewModel::resetRatings, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "Сбросить рейтинги",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    },
                )
            }

            item {
                if (state.ranked.isEmpty()) {
                    AuraCard(Modifier.fillMaxWidth()) {
                        EmptyHint(
                            title = "Пока нет рейтинга",
                            body = "Проведите первую битву и проголосуйте — модели получат ELO-очки.",
                            icon = Icons.Rounded.EmojiEvents,
                            modifier = Modifier.padding(0.dp),
                        )
                    }
                } else {
                    Leaderboard(state.ranked)
                }
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 86.dp, start = 16.dp, end = 16.dp),
        )
    }

    if (pickA) {
        ModelSelectSheet(
            models = state.server.models,
            selected = state.modelA,
            title = "Модель A",
            subtitle = "Первый участник дуэли",
            onSelect = { viewModel.setModelA(it); pickA = false },
            onDismiss = { pickA = false },
            onRefresh = viewModel::refresh,
        )
    }
    if (pickB) {
        ModelSelectSheet(
            models = state.server.models,
            selected = state.modelB,
            title = "Модель B",
            subtitle = "Второй участник дуэли",
            onSelect = { viewModel.setModelB(it); pickB = false },
            onDismiss = { pickB = false },
            onRefresh = viewModel::refresh,
        )
    }
}

@Composable
private fun ArenaHero(state: ArenaUiState) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "arena_glow")
    val glow by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
        label = "arena_glow_alpha",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        scheme.primary.copy(alpha = 0.22f),
                        scheme.surfaceContainerHigh.copy(alpha = 0.96f),
                        scheme.tertiary.copy(alpha = 0.16f),
                    )
                )
            )
            .border(1.dp, scheme.primary.copy(alpha = 0.25f), RoundedCornerShape(28.dp))
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(86.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(scheme.primary.copy(alpha = 0.25f * glow), Color.Transparent)
                            ),
                            CircleShape,
                        )
                )
                AuraOrb(
                    size = 66.dp,
                    state = when {
                        state.running -> OrbState.STREAMING
                        state.bothDone -> OrbState.THINKING
                        else -> OrbState.IDLE
                    },
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Арена моделей",
                    style = MaterialTheme.typography.headlineSmall,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    "Слепая дуэль: две модели получают один запрос. Сравните ответы, скорость и выберите лучшую.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Badge("${state.server.models.size} моделей", scheme.primary)
                    if (state.battles > 0) Badge("${state.battles} битв", scheme.secondary)
                    if (state.server.running.isNotEmpty()) {
                        Badge("${formatBytes(state.server.loadedBytes)} в RAM", AuraAmber)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelSlot(
    label: String,
    model: String,
    accent: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.95f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.Rounded.Memory,
                contentDescription = null,
                tint = accent.copy(alpha = 0.8f),
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            model.substringBefore(':').substringAfterLast('/').ifBlank { "Выбрать" },
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            model.substringAfter(':', "").ifBlank { "нажмите, чтобы выбрать" },
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BattleCard(
    side: ArenaSide,
    title: String,
    accent: Color,
    revealed: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val borderAlpha by animateFloatAsState(
        targetValue = if (side.running) 0.7f else 0.25f,
        animationSpec = spring(dampingRatio = 0.6f),
        label = "battle_border",
    )
    AuraCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = accent.copy(alpha = borderAlpha),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    side.model.substringBefore(':').substringAfterLast('/'),
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    side.model.substringAfter(':', side.model),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (side.running) {
                AnimatedDots(color = accent)
            } else if (side.done && side.error == null) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = AuraMint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MetaPill2("ctx ${side.contextLabel}", accent)
            if (side.tokensPerSecond > 0.0) MetaPill2(side.speedLabel, AuraMint)
            if (side.totalMs > 0) MetaPill2(formatDuration(side.totalMs), scheme.onSurfaceVariant)
        }

        AnimatedVisibility(
            visible = side.hasAnswer || side.error != null,
            enter = fadeIn(tween(260)) + expandVertically(tween(300)),
            exit = fadeOut(tween(150)) + shrinkVertically(tween(200)),
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                if (side.thinking.isNotBlank()) {
                    ThinkingBlock(side.thinking, accent)
                    Spacer(Modifier.height(8.dp))
                }
                if (side.content.isNotBlank()) {
                    MarkdownText(side.content, compact = true)
                }
                side.error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error,
                    )
                }
            }
        }

        if (!revealed && side.done) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Ответ готов",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ThinkingBlock(text: String, accent: Color) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable { expanded = !expanded }
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = accent.copy(alpha = 0.85f),
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                if (expanded) "Скрыть размышления" else "Показать размышления",
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${text.length} симв.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Text(
                text,
                modifier = Modifier.padding(top = 7.dp).heightIn(max = 220.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VoteCard(state: ArenaUiState, onVote: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(
        modifier = Modifier.fillMaxWidth(),
        borderColor = scheme.primary.copy(alpha = 0.35f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Leaderboard,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(19.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Кто ответил лучше?",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                )
                Text(
                    "Голос обновит ELO обеих моделей",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoteButton(
                text = "A",
                subtitle = state.sideA.model.substringBefore(':'),
                accent = AuraViolet,
                onClick = { onVote("A") },
                modifier = Modifier.weight(1f),
            )
            VoteButton(
                text = "Ничья",
                subtitle = "=",
                accent = scheme.onSurfaceVariant,
                onClick = { onVote("draw") },
                modifier = Modifier.weight(1f),
            )
            VoteButton(
                text = "B",
                subtitle = state.sideB.model.substringBefore(':'),
                accent = AuraMint,
                onClick = { onVote("B") },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VoteButton(
    text: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(15.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = accent,
            fontWeight = FontWeight.Bold,
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Leaderboard(ranked: List<Pair<String, Double>>) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        ranked.take(8).forEachIndexed { index, (name, rating) ->
            val fraction = ((rating - 1000.0) / 1000.0).coerceIn(0.05, 1.0).toFloat()
            val accent = when (index) {
                0 -> AuraAmber
                1 -> scheme.onSurfaceVariant
                2 -> Color(0xFFCD7F32)
                else -> scheme.primary.copy(alpha = 0.75f)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(22.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        name.substringBefore(':').substringAfterLast('/'),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(scheme.surfaceVariant),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    rating.roundToInt().toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun MetaPill2(text: String, color: Color) {
    Text(
        text,
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
    )
}

private fun formatDuration(ms: Long): String = when {
    ms <= 0 -> "—"
    ms < 1000 -> "$ms мс"
    ms < 60_000 -> String.format(Locale.US, "%.1f с", ms / 1000.0)
    else -> "${ms / 60_000} мин"
}
