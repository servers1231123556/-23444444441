package com.aura.assistant.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.assistant.data.AppSettings
import com.aura.assistant.data.Document
import com.aura.assistant.data.Prompt
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.data.formatBytes
import com.aura.assistant.data.formatContext
import com.aura.assistant.data.relativeTime
import com.aura.assistant.ui.components.AuraCard
import com.aura.assistant.ui.components.AuraChip
import com.aura.assistant.ui.components.AuraSwitchRow
import com.aura.assistant.ui.components.AuraWordmark
import com.aura.assistant.ui.components.Badge
import com.aura.assistant.ui.components.GlowDivider
import com.aura.assistant.ui.components.GradientButton
import com.aura.assistant.ui.components.LabeledSlider
import com.aura.assistant.ui.components.ModelSelectSheet
import com.aura.assistant.ui.components.SectionHeader
import com.aura.assistant.ui.components.StatusDot
import com.aura.assistant.ui.theme.AuraAmber
import com.aura.assistant.ui.theme.AuraMint
import com.aura.assistant.ui.theme.AuraViolet
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showModelPicker by remember { mutableStateOf(false) }
    var addDocument by remember { mutableStateOf(false) }
    var addPrompt by remember { mutableStateOf(false) }
    var confirmClearChats by remember { mutableStateOf(false) }
    var confirmResetSettings by remember { mutableStateOf(false) }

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
                    StatusPill(state)
                }
            }
            item {
                Column {
                    Text(
                        "Настройки",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        "Сервер, память, генерация и данные — всё в одном месте.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                ServerSection(
                    state = state,
                    onUrl = viewModel::setServerUrl,
                    onKey = viewModel::setApiKey,
                    onTest = viewModel::normalizeAndTest,
                    onRefresh = viewModel::refreshServer,
                    onPickModel = { showModelPicker = true },
                    onDismissTest = viewModel::dismissTestResult,
                )
            }

            item {
                ContextSection(
                    state = state,
                    onAuto = viewModel::setAutoContext,
                    onCeiling = viewModel::setCeiling,
                    onManual = viewModel::setManualContext,
                    onRam = viewModel::setServerRam,
                )
            }

            item {
                GenerationSection(
                    state = state,
                    onTemperature = viewModel::setTemperature,
                    onTopP = viewModel::setTopP,
                    onTopK = viewModel::setTopK,
                    onRepeat = viewModel::setRepeatPenalty,
                    onPredict = viewModel::setNumPredict,
                    onSystemPrompt = viewModel::setSystemPrompt,
                    onReset = viewModel::resetGeneration,
                )
            }

            item {
                BehaviourSection(
                    state = state,
                    onTheme = viewModel::setThemeMode,
                    onThinking = viewModel::setShowThinking,
                    onTts = viewModel::setTtsAuto,
                    onAutoTitle = viewModel::setAutoTitle,
                )
            }

            item {
                WebSection(
                    state = state,
                    onDefault = viewModel::setWebDefault,
                    onProvider = viewModel::setWebProvider,
                    onResults = viewModel::setWebResults,
                    onDeep = viewModel::setDeepWeb,
                    onSearx = viewModel::setSearxUrl,
                )
            }

            item {
                KnowledgeSection(
                    state = state,
                    onDefault = viewModel::setKnowledgeDefault,
                    onTopK = viewModel::setKnowledgeTopK,
                    onAdd = { addDocument = true },
                    onDelete = viewModel::deleteDocument,
                    onClear = viewModel::clearKnowledge,
                )
            }

            item {
                PromptsSection(
                    state = state,
                    onAdd = { addPrompt = true },
                    onDelete = viewModel::deletePrompt,
                )
            }

            item {
                DataSection(
                    onClearChats = { confirmClearChats = true },
                    onResetArena = viewModel::resetArena,
                    onResetSettings = { confirmResetSettings = true },
                )
            }

            item { AboutSection(state) }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 86.dp, start = 16.dp, end = 16.dp),
        )
    }

    if (showModelPicker) {
        ModelSelectSheet(
            models = state.server.models,
            selected = state.settings.defaultModel,
            title = "Модель по умолчанию",
            subtitle = "Используется для новых диалогов",
            onSelect = { viewModel.setDefaultModel(it); showModelPicker = false },
            onDismiss = { showModelPicker = false },
            onRefresh = viewModel::refreshServer,
        )
    }

    if (addDocument) {
        AddDocumentDialog(
            onDismiss = { addDocument = false },
            onConfirm = { title, content ->
                viewModel.addDocument(title, content)
                addDocument = false
            },
        )
    }

    if (addPrompt) {
        AddPromptDialog(
            onDismiss = { addPrompt = false },
            onConfirm = { title, emoji, body ->
                viewModel.addPrompt(title, body, emoji)
                addPrompt = false
            },
        )
    }

    if (confirmClearChats) {
        ConfirmDialog(
            title = "Удалить все диалоги?",
            text = "Все чаты и сообщения будут удалены безвозвратно. Модели и настройки останутся.",
            confirm = "Удалить всё",
            onDismiss = { confirmClearChats = false },
            onConfirm = {
                viewModel.clearChats()
                confirmClearChats = false
            },
        )
    }

    if (confirmResetSettings) {
        ConfirmDialog(
            title = "Сбросить настройки?",
            text = "Сервер, контекст, генерация и оформление вернутся к значениям по умолчанию.",
            confirm = "Сбросить",
            onDismiss = { confirmResetSettings = false },
            onConfirm = {
                viewModel.resetSettings()
                confirmResetSettings = false
            },
        )
    }
}

@Composable
private fun StatusPill(state: SettingsUiState) {
    val scheme = MaterialTheme.colorScheme
    val online = state.server.status == ServerStatus.ONLINE
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(scheme.surfaceContainerHigh)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(
            color = if (online) AuraMint else scheme.error,
            pulsing = state.server.status == ServerStatus.LOADING || state.testing,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            when {
                state.testing -> "проверка…"
                online -> "онлайн"
                else -> "офлайн"
            },
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ServerSection(
    state: SettingsUiState,
    onUrl: (String) -> Unit,
    onKey: (String) -> Unit,
    onTest: () -> Unit,
    onRefresh: () -> Unit,
    onPickModel: () -> Unit,
    onDismissTest: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth(), borderColor = AuraViolet.copy(alpha = 0.3f)) {
        SectionHeader(
            title = "Сервер Ollama",
            subtitle = "Адрес API и доступ",
            action = {
                IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", modifier = Modifier.size(18.dp))
                }
            },
        )
        Spacer(Modifier.height(10.dp))
        SettingsField(
            value = state.settings.serverUrl,
            onValueChange = onUrl,
            label = "Адрес",
            placeholder = "http://192.168.0.82:11434",
            icon = Icons.Rounded.Dns,
            keyboardType = KeyboardType.Uri,
        )
        Spacer(Modifier.height(9.dp))
        SettingsField(
            value = state.settings.apiKey,
            onValueChange = onKey,
            label = "API-ключ (необязательно)",
            placeholder = "для прокси или облака",
            icon = Icons.Rounded.VpnKey,
            keyboardType = KeyboardType.Password,
        )
        Spacer(Modifier.height(11.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            GradientButton(
                text = if (state.testing) "Проверяю…" else "Проверить связь",
                icon = Icons.Rounded.Security,
                onClick = onTest,
                enabled = !state.testing,
                modifier = Modifier.weight(1f),
            )
            if (state.testing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = scheme.primary,
                )
            }
        }
        AnimatedVisibility(
            visible = state.testResult != null,
            enter = fadeIn() + slideInVertically { -it / 4 },
            exit = fadeOut(),
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(
                            if (state.testOk) AuraMint.copy(alpha = 0.12f)
                            else scheme.error.copy(alpha = 0.12f)
                        )
                        .clickable(onClick = onDismissTest)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        if (state.testOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (state.testOk) AuraMint else scheme.error,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        state.testResult.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.testOk) AuraMint else scheme.error,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        GlowDivider()
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onPickModel),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(scheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text("Модель по умолчанию", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface)
                Text(
                    state.settings.defaultModel,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Badge("изменить", scheme.primary)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Badge("Ollama ${state.server.version ?: "—"}", AuraViolet)
            Badge("${state.server.models.size} моделей", scheme.secondary)
            Badge("${state.server.running.size} в RAM", AuraAmber)
            if (state.server.loadedBytes > 0) {
                Badge(formatBytes(state.server.loadedBytes), scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ContextSection(
    state: SettingsUiState,
    onAuto: (Boolean) -> Unit,
    onCeiling: (Int) -> Unit,
    onManual: (Int) -> Unit,
    onRam: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Память и контекст",
            subtitle = "Сколько KV-кэша поместится на сервере",
            action = { Badge("${state.settings.serverRamGb} ГБ RAM", AuraMint) },
        )
        Spacer(Modifier.height(8.dp))
        AuraSwitchRow(
            title = "Контекст-автопилот",
            subtitle = "Подбирать окно под свободную память и архитектуру модели",
            checked = state.settings.autoContext,
            onCheckedChange = onAuto,
            icon = Icons.Rounded.AutoAwesome,
        )
        AnimatedVisibility(visible = state.settings.autoContext) {
            Column {
                Text(
                    "Потолок контекста",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(Modifier.height(7.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    AppSettings.CONTEXT_CEILINGS.forEach { value ->
                        AuraChip(
                            text = formatContext(value),
                            selected = state.settings.autoContextCeiling == value,
                            onClick = { onCeiling(value) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Автопилот не превысит этот потолок, даже если памяти хватает.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(visible = !state.settings.autoContext) {
            Column {
                Spacer(Modifier.height(6.dp))
                LabeledSlider(
                    label = "Ручной контекст",
                    value = state.settings.manualContext.toFloat(),
                    valueLabel = formatContext(state.settings.manualContext),
                    onValueChange = { onManual(it.roundToInt()) },
                    valueRange = 2048f..65536f,
                    steps = 30,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        GlowDivider()
        Spacer(Modifier.height(10.dp))
        Text(
            "RAM сервера Ollama",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
        )
        Text(
            "Укажите объём памяти машины, где работает Ollama — от этого зависит рекомендация.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            AppSettings.RAM_OPTIONS.forEach { value ->
                AuraChip(
                    text = "$value ГБ",
                    selected = state.settings.serverRamGb == value,
                    onClick = { onRam(value) },
                )
            }
        }
        state.device?.let { device ->
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Smartphone,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "Телефон: ${device.model} · ${device.ramLabel} RAM · ${device.cores} ядер",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GenerationSection(
    state: SettingsUiState,
    onTemperature: (Float) -> Unit,
    onTopP: (Float) -> Unit,
    onTopK: (Int) -> Unit,
    onRepeat: (Float) -> Unit,
    onPredict: (Int) -> Unit,
    onSystemPrompt: (String) -> Unit,
    onReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Генерация",
            subtitle = "Характер и длина ответов",
            action = {
                IconButton(onClick = onReset, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Сбросить",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            },
        )
        Spacer(Modifier.height(6.dp))
        LabeledSlider(
            label = "Температура",
            value = state.settings.temperature,
            valueLabel = String.format(Locale.US, "%.2f", state.settings.temperature),
            onValueChange = onTemperature,
            valueRange = 0f..2f,
            steps = 19,
        )
        LabeledSlider(
            label = "Top P",
            value = state.settings.topP,
            valueLabel = String.format(Locale.US, "%.2f", state.settings.topP),
            onValueChange = onTopP,
            valueRange = 0.1f..1f,
            steps = 17,
        )
        LabeledSlider(
            label = "Top K",
            value = state.settings.topK.toFloat(),
            valueLabel = "${state.settings.topK}",
            onValueChange = { onTopK(it.roundToInt()) },
            valueRange = 1f..100f,
            steps = 98,
        )
        LabeledSlider(
            label = "Repeat penalty",
            value = state.settings.repeatPenalty,
            valueLabel = String.format(Locale.US, "%.2f", state.settings.repeatPenalty),
            onValueChange = onRepeat,
            valueRange = 1f..1.5f,
            steps = 9,
        )
        LabeledSlider(
            label = "Максимум токенов ответа",
            value = state.settings.numPredict.toFloat(),
            valueLabel = "${state.settings.numPredict}",
            onValueChange = { onPredict(it.roundToInt()) },
            valueRange = 256f..8192f,
            steps = 30,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Системный промпт",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(7.dp))
        OutlinedTextField(
            value = state.settings.systemPrompt,
            onValueChange = onSystemPrompt,
            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp, max = 220.dp),
            minLines = 3,
            maxLines = 8,
            textStyle = MaterialTheme.typography.bodySmall,
            shape = RoundedCornerShape(15.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = scheme.primary.copy(alpha = 0.6f),
                unfocusedBorderColor = scheme.outlineVariant,
                focusedContainerColor = scheme.surfaceContainer,
                unfocusedContainerColor = scheme.surfaceContainer,
            ),
        )
    }
}

@Composable
private fun BehaviourSection(
    state: SettingsUiState,
    onTheme: (String) -> Unit,
    onThinking: (Boolean) -> Unit,
    onTts: (Boolean) -> Unit,
    onAutoTitle: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = "Интерфейс и поведение", subtitle = "Оформление и автоматизация")
        Spacer(Modifier.height(8.dp))
        Text("Тема", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            ThemeChip("Системная", "system", Icons.Rounded.BrightnessAuto, state.settings.themeMode, onTheme)
            ThemeChip("Тёмная", "dark", Icons.Rounded.DarkMode, state.settings.themeMode, onTheme)
            ThemeChip("Светлая", "light", Icons.Rounded.LightMode, state.settings.themeMode, onTheme)
        }
        Spacer(Modifier.height(8.dp))
        AuraSwitchRow(
            title = "Показывать размышления",
            subtitle = "Блок thinking у моделей с рассуждением",
            checked = state.settings.showThinking,
            onCheckedChange = onThinking,
            icon = Icons.Rounded.Psychology,
        )
        AuraSwitchRow(
            title = "Озвучивать ответы",
            subtitle = "Автоматически читать новые ответы вслух",
            checked = state.settings.ttsAuto,
            onCheckedChange = onTts,
            icon = Icons.Rounded.RecordVoiceOver,
        )
        AuraSwitchRow(
            title = "Автоназвание диалогов",
            subtitle = "Модель придумает короткий заголовок",
            checked = state.settings.autoTitle,
            onCheckedChange = onAutoTitle,
            icon = Icons.Rounded.Title,
        )
    }
}

@Composable
private fun ThemeChip(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: String,
    onSelect: (String) -> Unit,
) {
    AuraChip(
        text = label,
        selected = selected == value,
        onClick = { onSelect(value) },
        icon = icon,
    )
}

@Composable
private fun WebSection(
    state: SettingsUiState,
    onDefault: (Boolean) -> Unit,
    onProvider: (String) -> Unit,
    onResults: (Int) -> Unit,
    onDeep: (Boolean) -> Unit,
    onSearx: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Веб-поиск",
            subtitle = "Свежие данные из интернета",
            action = { Badge(state.settings.webProvider.uppercase(Locale.US), AuraViolet) },
        )
        Spacer(Modifier.height(8.dp))
        AuraSwitchRow(
            title = "Включать веб-поиск в новых чатах",
            checked = state.settings.webEnabledByDefault,
            onCheckedChange = onDefault,
            icon = Icons.Rounded.Public,
        )
        Spacer(Modifier.height(6.dp))
        Text("Провайдер", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
        Spacer(Modifier.height(7.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            AppSettings.WEB_PROVIDERS.forEach { (value, label) ->
                AuraChip(
                    text = label,
                    selected = state.settings.webProvider == value,
                    onClick = { onProvider(value) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LabeledSlider(
            label = "Результатов на запрос",
            value = state.settings.webResults.toFloat(),
            valueLabel = "${state.settings.webResults}",
            onValueChange = { onResults(it.roundToInt()) },
            valueRange = 1f..10f,
            steps = 8,
        )
        AuraSwitchRow(
            title = "Глубокое чтение страниц",
            subtitle = "Загружать текст найденных страниц для точных ответов",
            checked = state.settings.deepWeb,
            onCheckedChange = onDeep,
            icon = Icons.Rounded.Language,
        )
        if (state.settings.webProvider == "searx") {
            Spacer(Modifier.height(6.dp))
            SettingsField(
                value = state.settings.searxUrl,
                onValueChange = onSearx,
                label = "URL SearXNG",
                placeholder = "https://searx.example.com",
                icon = Icons.Rounded.Public,
                keyboardType = KeyboardType.Uri,
            )
        }
    }
}

@Composable
private fun KnowledgeSection(
    state: SettingsUiState,
    onDefault: (Boolean) -> Unit,
    onTopK: (Int) -> Unit,
    onAdd: () -> Unit,
    onDelete: (Long) -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "База знаний",
            subtitle = "Локальные документы с поиском BM25",
            action = { Badge("${state.documents.size} док.", AuraMint) },
        )
        Spacer(Modifier.height(8.dp))
        AuraSwitchRow(
            title = "Подключать базу в новых чатах",
            checked = state.settings.knowledgeEnabledByDefault,
            onCheckedChange = onDefault,
            icon = Icons.Rounded.MenuBook,
        )
        LabeledSlider(
            label = "Фрагментов в контекст",
            value = state.settings.knowledgeTopK.toFloat(),
            valueLabel = "${state.settings.knowledgeTopK}",
            onValueChange = { onTopK(it.roundToInt()) },
            valueRange = 1f..10f,
            steps = 8,
        )
        if (state.documents.isEmpty()) {
            Text(
                "Добавьте заметки, инструкции или выдержки — Aura будет искать по ним.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            Column(Modifier.animateContentSize()) {
                state.documents.forEach { doc ->
                    DocumentRow(doc, onDelete)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            GradientButton(
                text = "Добавить документ",
                icon = Icons.Rounded.Add,
                onClick = onAdd,
                modifier = Modifier.weight(1f),
                colors = listOf(AuraMint, AuraViolet),
            )
            if (state.documents.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.error.copy(alpha = 0.12f)),
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = "Очистить базу",
                        tint = scheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DocumentRow(doc: Document, onDelete: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(scheme.secondary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.BookmarkBorder,
                contentDescription = null,
                tint = scheme.secondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                doc.title,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${doc.sizeLabel} · ${doc.chunks} фрагм. · ${relativeTime(doc.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onDelete(doc.id) }, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Удалить",
                tint = scheme.error.copy(alpha = 0.8f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun PromptsSection(
    state: SettingsUiState,
    onAdd: () -> Unit,
    onDelete: (Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Мои промпты",
            subtitle = "Быстрые команды для чата",
            action = { Badge("${state.customPrompts.size}", AuraViolet) },
        )
        Spacer(Modifier.height(8.dp))
        if (state.customPrompts.isEmpty()) {
            Text(
                "Создайте собственный промпт — он появится в панели быстрых действий чата.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            Column(Modifier.animateContentSize()) {
                state.customPrompts.forEach { prompt ->
                    PromptRow(prompt, onDelete)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        GradientButton(
            text = "Новый промпт",
            icon = Icons.Rounded.Add,
            onClick = onAdd,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PromptRow(prompt: Prompt, onDelete: (Long) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(prompt.emoji, fontSize = 20.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                prompt.title,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                prompt.body,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { onDelete(prompt.id) }, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Rounded.Delete,
                contentDescription = "Удалить",
                tint = scheme.error.copy(alpha = 0.8f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun DataSection(
    onClearChats: () -> Unit,
    onResetArena: () -> Unit,
    onResetSettings: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = "Данные", subtitle = "Очистка и сброс")
        Spacer(Modifier.height(8.dp))
        DataAction(
            icon = Icons.Rounded.ChatBubbleOutline,
            title = "Удалить все диалоги",
            subtitle = "История чатов и сообщений",
            color = scheme.error,
            onClick = onClearChats,
        )
        DataAction(
            icon = Icons.Rounded.Speed,
            title = "Сбросить рейтинг арены",
            subtitle = "ELO-очки всех моделей",
            color = AuraAmber,
            onClick = onResetArena,
        )
        DataAction(
            icon = Icons.Rounded.Tune,
            title = "Сбросить настройки",
            subtitle = "Вернуть значения по умолчанию",
            color = AuraViolet,
            onClick = onResetSettings,
        )
    }
}

@Composable
private fun DataAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(color.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AboutSection(state: SettingsUiState) {
    val scheme = MaterialTheme.colorScheme
    AuraCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(AuraViolet, scheme.tertiary))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Aura", style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                Text(
                    "Локальный ассистент для Ollama · v1.0",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.Rounded.Info,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        GlowDivider()
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Badge(state.settings.serverHost, scheme.primary)
            Badge("ctx ${formatContext(state.settings.autoContextCeiling)}", scheme.secondary)
            Badge("RAM ${state.settings.serverRamGb} ГБ", AuraAmber)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Данные не покидают вашу сеть: запросы идут напрямую на сервер Ollama. " +
                "История хранится в локальной базе на устройстве.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SettingsField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    keyboardType: KeyboardType,
) {
    val scheme = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodySmall) },
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = scheme.primary.copy(alpha = 0.6f),
            unfocusedBorderColor = scheme.outlineVariant,
            focusedContainerColor = scheme.surfaceContainer,
            unfocusedContainerColor = scheme.surfaceContainer,
        ),
    )
}

@Composable
private fun AddDocumentDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый документ") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Текст документа") },
                    minLines = 4,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, content) },
                enabled = content.isNotBlank(),
            ) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun AddPromptDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("✦") }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый промпт") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emoji,
                        onValueChange = { emoji = it.take(2) },
                        label = { Text("Иконка") },
                        singleLine = true,
                        modifier = Modifier.width(88.dp),
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Текст промпта") },
                    minLines = 3,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(title, emoji, body) },
                enabled = title.isNotBlank() && body.isNotBlank(),
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}
