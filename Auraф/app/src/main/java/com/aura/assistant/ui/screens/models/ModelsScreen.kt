package com.aura.assistant.ui.screens.models

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.assistant.data.ContextMeasurement
import com.aura.assistant.data.ContextPlan
import com.aura.assistant.data.ModelDetails
import com.aura.assistant.data.OllamaModel
import com.aura.assistant.data.PullProgress
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.data.formatBytes
import com.aura.assistant.data.formatContext
import com.aura.assistant.ui.components.AuraCard
import com.aura.assistant.ui.components.AuraChip
import com.aura.assistant.ui.components.AuraOrb
import com.aura.assistant.ui.components.AuraSwitchRow
import com.aura.assistant.ui.components.AuraWordmark
import com.aura.assistant.ui.components.Badge
import com.aura.assistant.ui.components.ContextGauge
import com.aura.assistant.ui.components.EmptyHint
import com.aura.assistant.ui.components.GradientButton
import com.aura.assistant.ui.components.MetaPill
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
fun ModelsScreen(
    viewModel: ModelsViewModel,
    onOpenChat: (Long) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showPicker by remember { mutableStateOf(false) }
    var detailsModel by remember { mutableStateOf<OllamaModel?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.openedChatId) {
        state.openedChatId?.let {
            viewModel.consumeOpenedChat()
            onOpenChat(it)
        }
    }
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
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AuraWordmark()
                    Spacer(Modifier.weight(1f))
                    ConnectionPill(state, viewModel::refresh)
                }
            }
            item {
                Column {
                    Text(
                        "Модели и контекст",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        "Скачивайте модели, измеряйте реальную память и подбирайте окно контекста.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        StatCard(
                            icon = Icons.Rounded.Memory,
                            label = "Моделей",
                            value = "${state.server.models.size}",
                            hint = state.server.version?.let { "Ollama $it" } ?: "сервер",
                        )
                    }
                    item {
                        StatCard(
                            icon = Icons.Rounded.Storage,
                            label = "На диске",
                            value = formatBytes(state.totalDiskBytes),
                            hint = "${state.server.running.size} в памяти",
                        )
                    }
                    item {
                        StatCard(
                            icon = Icons.Rounded.Bolt,
                            label = "Авто-контекст",
                            value = if (state.settings.autoContext) formatContext(state.settings.autoContextCeiling) else "вручную",
                            hint = "RAM ${state.settings.serverRamGb} ГБ",
                        )
                    }
                }
            }

            item {
                ContextLabCard(
                    state = state,
                    onPickModel = { showPicker = true },
                    onMeasure = { viewModel.measure(it) },
                    onCancel = viewModel::cancelMeasurement,
                    onWarmUp = { model, ctx -> viewModel.warmUp(model, ctx) },
                    onOpenChat = { viewModel.startChat(it) },
                    onAutoContext = viewModel::setAutoContext,
                    onCeiling = viewModel::setCeiling,
                    onManualContext = viewModel::setManualContext,
                )
            }

            item {
                SectionHeader(
                    title = "Библиотека",
                    subtitle = state.ramSummary,
                    action = {
                        IconButton(onClick = viewModel::refresh, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", modifier = Modifier.size(18.dp))
                        }
                    },
                )
            }
            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Найти модель", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(19.dp))
                    },
                    trailingIcon = {
                        if (state.query.isNotBlank()) {
                            IconButton(onClick = { viewModel.setQuery("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Очистить", modifier = Modifier.size(17.dp))
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(ModelFilter.entries.toList(), key = { it.name }) { filter ->
                        AuraChip(
                            text = filter.label,
                            selected = state.filter == filter,
                            onClick = { viewModel.setFilter(filter) },
                        )
                    }
                }
            }

            if (state.filteredModels.isEmpty()) {
                item {
                    EmptyHint(
                        title = if (state.query.isBlank()) "Моделей нет" else "Ничего не найдено",
                        body = if (state.query.isBlank()) {
                            "Проверьте подключение или скачайте модель ниже."
                        } else {
                            "Попробуйте другой запрос или фильтр."
                        },
                        icon = Icons.Rounded.Memory,
                    )
                }
            } else {
                items(state.filteredModels, key = { it.name }) { model ->
                    ModelCard(
                        model = model,
                        plan = state.plans[model.name],
                        running = state.runningNames.contains(model.name),
                        menuOpen = menuFor == model.name,
                        warming = state.warmingModel == model.name,
                        onOpen = {
                            viewModel.select(model)
                            detailsModel = model
                        },
                        onMenu = { menuFor = if (menuFor == model.name) null else model.name },
                        onDismissMenu = { menuFor = null },
                        onChat = { viewModel.startChat(model.name); menuFor = null },
                        onWarmUp = {
                            viewModel.warmUp(
                                model,
                                state.plans[model.name]?.recommendedContext ?: state.settings.manualContext,
                            )
                            menuFor = null
                        },
                        onUnload = { viewModel.unload(model); menuFor = null },
                        onDefault = { viewModel.setDefaultModel(model.name); menuFor = null },
                        onMeasure = { viewModel.measure(model); menuFor = null },
                        onDelete = { viewModel.requestDelete(model); menuFor = null },
                        modifier = Modifier.animateItem(),
                    )
                }
            }

            item {
                PullCard(
                    target = state.pullTarget,
                    pulling = state.pulling,
                    progress = state.pullProgress,
                    onTarget = viewModel::setPullTarget,
                    onPull = viewModel::pull,
                )
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp, start = 16.dp, end = 16.dp),
        )
    }

    if (showPicker) {
        ModelSelectSheet(
            models = state.server.models,
            selected = state.selected?.name,
            title = "Модель для лаборатории",
            subtitle = "Aura загрузит её и измерит реальный расход памяти",
            onSelect = { name ->
                state.server.models.firstOrNull { it.name == name }?.let { viewModel.select(it) }
                showPicker = false
            },
            onDismiss = { showPicker = false },
            onRefresh = viewModel::refresh,
        )
    }

    detailsModel?.let { model ->
        ModelDetailsSheet(
            model = model,
            details = state.details[model.name],
            plan = state.plans[model.name],
            running = state.runningNames.contains(model.name),
            onDismiss = { detailsModel = null },
            onMeasure = { viewModel.measure(model); detailsModel = null },
            onWarmUp = {
                viewModel.warmUp(model, state.plans[model.name]?.recommendedContext ?: state.settings.manualContext)
                detailsModel = null
            },
            onUnload = { viewModel.unload(model); detailsModel = null },
            onChat = { viewModel.startChat(model.name); detailsModel = null },
            onDelete = { viewModel.requestDelete(model); detailsModel = null },
        )
    }

    state.deleting?.let { model ->
        AlertDialog(
            onDismissRequest = { viewModel.requestDelete(null) },
            title = { Text("Удалить модель?") },
            text = { Text("«${model.name}» будет удалена с сервера. Это освободит ${model.sizeLabel}.") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { viewModel.requestDelete(null) }) { Text("Отмена") } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }
}

@Composable
private fun ConnectionPill(state: ModelsUiState, onRefresh: () -> Unit) {
    val online = state.server.status == ServerStatus.ONLINE
    AuraChip(
        text = when (state.server.status) {
            ServerStatus.ONLINE -> "online"
            ServerStatus.LOADING -> "…"
            ServerStatus.OFFLINE -> "offline"
            ServerStatus.IDLE -> "…"
        },
        icon = Icons.Rounded.Memory,
        selected = online,
        accent = if (online) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
        onClick = onRefresh,
    )
}

@Composable
private fun StatCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    hint: String,
) {
    AuraCard(modifier = Modifier.width(154.dp), contentPadding = PaddingValues(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(9.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            hint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ContextLabCard(
    state: ModelsUiState,
    onPickModel: () -> Unit,
    onMeasure: (OllamaModel) -> Unit,
    onCancel: () -> Unit,
    onWarmUp: (OllamaModel, Int) -> Unit,
    onOpenChat: (String) -> Unit,
    onAutoContext: (Boolean) -> Unit,
    onCeiling: (Int) -> Unit,
    onManualContext: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val selected = state.selected
    val measurement = state.measurement
    val measuring = state.measuringModel != null

    AuraCard(
        contentPadding = PaddingValues(16.dp),
        borderColor = if (measuring) scheme.primary.copy(alpha = 0.5f) else null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (measuring) {
                AuraOrb(size = 42.dp, state = OrbState.THINKING)
            } else {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.25f), scheme.tertiary.copy(alpha = 0.15f)))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Science, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(22.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Лаборатория контекста", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Загружаю модель дважды, читаю /api/ps и вычисляю реальную стоимость KV-кэша.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            AuraChip(
                text = selected?.shortName ?: "Выбрать модель",
                icon = Icons.Rounded.Memory,
                selected = selected != null,
                onClick = onPickModel,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            if (measuring) {
                AuraChip(text = "Стоп", icon = Icons.Rounded.Stop, onClick = onCancel)
            } else {
                GradientButton(
                    text = "Измерить",
                    icon = Icons.Rounded.Speed,
                    enabled = selected != null,
                    onClick = { selected?.let(onMeasure) },
                )
            }
        }
        if (selected != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                selected.name,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            state.plans[selected.name]?.let { plan ->
                Spacer(Modifier.height(10.dp))
                ContextGauge(plan = plan, compact = true)
            }
        }

        AnimatedVisibility(visible = measuring, enter = fadeIn(), exit = fadeOut()) {
            Column {
                Spacer(Modifier.height(12.dp))
                MeasurementSteps(state.measurementSteps)
            }
        }

        measurement?.let { result ->
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.7f))
            Spacer(Modifier.height(14.dp))
            MeasurementResult(
                result = result,
                onWarmUp = {
                    state.server.models.firstOrNull { it.name == result.model }?.let {
                        onWarmUp(it, result.recommendedContext)
                    }
                },
                onOpenChat = { onOpenChat(result.model) },
            )
        }

        Spacer(Modifier.height(10.dp))
        AuraSwitchRow(
            title = "Авто-контекст",
            subtitle = "Подбирать окно под RAM и архитектуру модели",
            checked = state.settings.autoContext,
            onCheckedChange = onAutoContext,
            icon = Icons.Rounded.Bolt,
        )
        if (state.settings.autoContext) {
            Text(
                "Потолок: ${formatContext(state.settings.autoContextCeiling)}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(com.aura.assistant.data.AppSettings.CONTEXT_CEILINGS, key = { it }) { ceiling ->
                    AuraChip(
                        text = formatContext(ceiling),
                        selected = state.settings.autoContextCeiling == ceiling,
                        onClick = { onCeiling(ceiling) },
                    )
                }
            }
        } else {
            Text(
                "Ручное окно: ${formatContext(state.settings.manualContext)}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf(4096, 8192, 16_384, 32_768, 65_536, 131_072), key = { it }) { ctx ->
                    AuraChip(
                        text = formatContext(ctx),
                        selected = state.settings.manualContext == ctx,
                        onClick = { onManualContext(ctx) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MeasurementSteps(steps: List<String>) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        steps.forEachIndexed { index, step ->
            val active = index == steps.lastIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (active) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = scheme.primary,
                    )
                } else {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = scheme.secondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    step,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MeasurementResult(
    result: ContextMeasurement,
    onWarmUp: () -> Unit,
    onOpenChat: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (result.error != null && result.fits.isEmpty()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.errorContainer.copy(alpha = 0.7f))
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = scheme.error, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(result.error, style = MaterialTheme.typography.bodySmall, color = scheme.onErrorContainer)
        }
        return
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "Рекомендуемый контекст",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Text(
                formatContext(result.recommendedContext),
                style = MaterialTheme.typography.displaySmall,
                color = scheme.primary,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Badge(result.sourceLabel, scheme.secondary)
            Spacer(Modifier.height(4.dp))
            Text(
                "${formatBytes(result.effectiveBytesPerToken)} / токен",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    MemoryBar(result)
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MeasurementStat("Модель", formatBytes(result.modelBytes), Modifier.weight(1f))
        MeasurementStat("KV @ ${formatContext(result.recommendedContext)}", formatBytes(result.recommendedContext * result.effectiveBytesPerToken), Modifier.weight(1f))
        MeasurementStat("Свободно", formatBytes((result.serverRamBytes - result.recommendedContext * result.effectiveBytesPerToken - result.modelBytes - result.overheadBytes - result.otherLoadedBytes).coerceAtLeast(0)), Modifier.weight(1f))
    }
    Spacer(Modifier.height(12.dp))
    Text("Что поместится", style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    result.fits.forEach { fit ->
        val color = when {
            fit.context == result.recommendedContext -> scheme.primary
            fit.safe -> scheme.secondary
            fit.fits -> AuraAmber
            else -> scheme.error
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                when {
                    fit.safe -> Icons.Rounded.CheckCircle
                    fit.fits -> Icons.Rounded.WarningAmber
                    else -> Icons.Rounded.ErrorOutline
                },
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                fit.contextLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (fit.context == result.recommendedContext) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.width(62.dp),
            )
            Text(
                formatBytes(fit.totalBytes),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                when {
                    fit.safe -> "влезет"
                    fit.fits -> "впритык"
                    else -> "не влезет"
                },
                style = MaterialTheme.typography.labelSmall,
                color = color,
            )
        }
    }
    if (result.finalContext > 0) {
        Spacer(Modifier.height(6.dp))
        Text(
            "Проверено загрузкой: ctx ${formatContext(result.finalContext)} · ${formatBytes(result.finalBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GradientButton(
            text = "Загрузить ${formatContext(result.recommendedContext)}",
            icon = Icons.Rounded.PlayArrow,
            onClick = onWarmUp,
            modifier = Modifier.weight(1f),
        )
        AuraChip(
            text = "В чат",
            icon = Icons.Rounded.Chat,
            onClick = onOpenChat,
        )
    }
}

@Composable
private fun MemoryBar(result: ContextMeasurement) {
    val scheme = MaterialTheme.colorScheme
    val total = result.serverRamBytes.coerceAtLeast(1)
    val used = (result.modelBytes + result.overheadBytes + result.otherLoadedBytes +
        result.recommendedContext * result.effectiveBytesPerToken).coerceAtMost(total)
    val fraction = (used.toDouble() / total).toFloat().coerceIn(0f, 1f)
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(11.dp)
                .clip(CircleShape)
                .background(scheme.surfaceVariant)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .background(
                        Brush.horizontalGradient(
                            listOf(scheme.primary, scheme.tertiary, if (fraction > 0.85f) scheme.error else scheme.secondary)
                        )
                    )
            )
        }
        Spacer(Modifier.height(5.dp))
        Row {
            Text(
                "${formatBytes(used)} из ${formatBytes(total)}",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${(fraction * 100).roundToInt()}% RAM",
                style = MaterialTheme.typography.labelSmall,
                color = if (fraction > 0.85f) scheme.error else scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MeasurementStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.8f))
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun ModelCard(
    model: OllamaModel,
    plan: ContextPlan?,
    running: Boolean,
    menuOpen: Boolean,
    warming: Boolean,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onChat: () -> Unit,
    onWarmUp: () -> Unit,
    onUnload: () -> Unit,
    onDefault: () -> Unit,
    onMeasure: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHigh.copy(alpha = 0.88f))
                .border(1.dp, if (running) scheme.secondary.copy(alpha = 0.45f) else scheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                .clickable(onClick = onOpen)
                .padding(13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(43.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                scheme.primary.copy(alpha = 0.20f),
                                scheme.tertiary.copy(alpha = 0.12f),
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (warming) {
                    CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = scheme.primary)
                } else {
                    Icon(Icons.Rounded.Memory, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(21.dp))
                }
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        model.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (running) {
                        Spacer(Modifier.width(6.dp))
                        StatusDot(scheme.secondary, pulsing = true)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${model.sizeLabel} · ${model.contextLabel} · ${model.parameterSize ?: "?"} ${model.quantization ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (model.supportsVision) Badge("vision", scheme.tertiary)
                    if (model.supportsTools) Badge("tools", scheme.secondary)
                    if (model.supportsThinking) Badge("thinking", AuraViolet)
                    plan?.let {
                        Badge(
                            "ctx ${formatContext(it.recommendedContext)}",
                            if (it.availableMb > 512) scheme.secondary else scheme.error,
                        )
                    }
                }
            }
            IconButton(onClick = onMenu, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Действия", modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = onDismissMenu,
            containerColor = scheme.surfaceContainerHigh,
        ) {
            DropdownMenuItem(
                text = { Text("Открыть чат") },
                onClick = onChat,
                leadingIcon = { Icon(Icons.Rounded.Chat, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text("Измерить контекст") },
                onClick = onMeasure,
                leadingIcon = { Icon(Icons.Rounded.Science, contentDescription = null) },
            )
            if (running) {
                DropdownMenuItem(
                    text = { Text("Выгрузить из памяти") },
                    onClick = onUnload,
                    leadingIcon = { Icon(Icons.Rounded.Stop, contentDescription = null) },
                )
            } else {
                DropdownMenuItem(
                    text = { Text("Загрузить в память") },
                    onClick = onWarmUp,
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                )
            }
            DropdownMenuItem(
                text = { Text("Сделать по умолчанию") },
                onClick = onDefault,
                leadingIcon = { Icon(Icons.Rounded.CheckCircle, contentDescription = null) },
            )
            DropdownMenuItem(
                text = { Text("Удалить", color = scheme.error) },
                onClick = onDelete,
                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = scheme.error) },
            )
        }
    }
}

@Composable
private fun PullCard(
    target: String,
    pulling: Boolean,
    progress: PullProgress?,
    onTarget: (String) -> Unit,
    onPull: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Скачать модель", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Имя из библиотеки Ollama, например qwen3.5:4b",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = target,
                onValueChange = onTarget,
                modifier = Modifier.weight(1f),
                singleLine = true,
                enabled = !pulling,
                placeholder = { Text("model:tag", style = MaterialTheme.typography.bodyMedium) },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = scheme.primary,
                    unfocusedBorderColor = scheme.outlineVariant,
                    focusedContainerColor = scheme.surfaceContainerHigh,
                    unfocusedContainerColor = scheme.surfaceContainerHigh,
                ),
            )
            Spacer(Modifier.width(8.dp))
            GradientButton(
                text = if (pulling) "…" else "Скачать",
                icon = Icons.Rounded.CloudDownload,
                enabled = !pulling && target.isNotBlank(),
                onClick = onPull,
            )
        }
        if (pulling) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress?.fraction ?: 0f },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                color = scheme.primary,
                trackColor = scheme.surfaceVariant,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                progress?.label ?: "Подключаюсь…",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelDetailsSheet(
    model: OllamaModel,
    details: ModelDetails?,
    plan: ContextPlan?,
    running: Boolean,
    onDismiss: () -> Unit,
    onMeasure: () -> Unit,
    onWarmUp: () -> Unit,
    onUnload: () -> Unit,
    onChat: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(model.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${model.sizeLabel} · ${model.parameterSize ?: "?"} · ${model.quantization ?: "?"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (running) Badge("в памяти", scheme.secondary)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (model.supportsVision) Badge("vision", scheme.tertiary)
                if (model.supportsTools) Badge("tools", scheme.secondary)
                if (model.supportsThinking) Badge("thinking", AuraViolet)
                if (model.supportsEmbedding) Badge("embedding", AuraMint)
            }
            Spacer(Modifier.height(14.dp))
            if (plan != null) {
                AuraCard(contentPadding = PaddingValues(14.dp)) {
                    ContextGauge(plan = plan)
                }
            }
            Spacer(Modifier.height(12.dp))
            AuraCard(contentPadding = PaddingValues(14.dp)) {
                InfoRow("Максимальный контекст", model.contextLabel)
                InfoRow("Архитектура", details?.architectureLabel ?: "не загружена")
                InfoRow("Слоёв всего", details?.blockCount?.toString() ?: "—")
                InfoRow("KV-слоёв", details?.fullAttentionLayers?.toString() ?: "—")
                InfoRow("KV-голов", details?.headCountKv?.toString() ?: details?.headCount?.toString() ?: "—")
                InfoRow("KV на токен", details?.kvBytesPerToken?.let { formatBytes(it) } ?: "—")
                InfoRow("Параметров", details?.parameterCount?.let { String.format(Locale.US, "%.1fB", it / 1e9) } ?: "—")
                InfoRow("Семейство", model.family ?: "—")
                InfoRow("Изменена", model.modifiedAt?.take(10) ?: "—")
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GradientButton(
                    text = "В чат",
                    icon = Icons.Rounded.Chat,
                    onClick = onChat,
                    modifier = Modifier.weight(1f),
                )
                AuraChip(text = "Измерить", icon = Icons.Rounded.Science, onClick = onMeasure)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (running) {
                    AuraChip(text = "Выгрузить", icon = Icons.Rounded.Stop, onClick = onUnload, modifier = Modifier.weight(1f))
                } else {
                    AuraChip(text = "Загрузить", icon = Icons.Rounded.PlayArrow, onClick = onWarmUp, modifier = Modifier.weight(1f))
                }
                AuraChip(
                    text = "Удалить",
                    icon = Icons.Rounded.Delete,
                    accent = scheme.error,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
