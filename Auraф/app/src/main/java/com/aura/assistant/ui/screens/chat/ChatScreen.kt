package com.aura.assistant.ui.screens.chat

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.assistant.data.Message
import com.aura.assistant.data.Prompt
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.ui.components.AuraCard
import com.aura.assistant.ui.components.AuraChip
import com.aura.assistant.ui.components.AuraOrb
import com.aura.assistant.ui.components.ChatComposer
import com.aura.assistant.ui.components.ContextGauge
import com.aura.assistant.ui.components.ContextPill
import com.aura.assistant.ui.components.EmptyHint
import com.aura.assistant.ui.components.FullScreenImage
import com.aura.assistant.ui.components.GradientButton
import com.aura.assistant.ui.components.MessageBubble
import com.aura.assistant.ui.components.ModelPickerSheet
import com.aura.assistant.ui.components.OrbState
import com.aura.assistant.ui.components.StatusDot
import com.aura.assistant.ui.components.rememberSpeaker
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onBack: () -> Unit,
    onOpenChat: (Long) -> Unit,
    onOpenModels: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val prompts by viewModel.prompts.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val speaker = rememberSpeaker()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showModelPicker by remember { mutableStateOf(false) }
    var showPrompts by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var editingSystemPrompt by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var previewImage by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Message?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) viewModel.attachImage(uri)
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) {
                viewModel.updateComposer(
                    if (state.composerText.isBlank()) text else "${state.composerText} $text"
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ChatEvent.Forked -> onOpenChat(event.chatId)
                is ChatEvent.Exported -> {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, state.chat?.title ?: "Диалог Aura")
                        putExtra(Intent.EXTRA_TEXT, event.markdown)
                    }
                    context.startActivity(Intent.createChooser(send, "Экспорт диалога"))
                }
                is ChatEvent.Speak -> {
                    if (!speaker.speak(event.messageId, event.text)) {
                        snackbar.showSnackbar("Синтез речи недоступен на устройстве")
                    }
                }
                is ChatEvent.Info -> snackbar.showSnackbar(event.message)
            }
        }
    }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    LaunchedEffect(state.streamContent.length, state.activityStatus) {
        if (state.streaming) {
            val count = listState.layoutInfo.totalItemsCount
            if (count > 0) listState.scrollToItem(count - 1)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            ChatTopBar(
                state = state,
                onBack = onBack,
                onOpenModelPicker = { showModelPicker = true },
                onRename = { renaming = true },
                onOpenMenu = { menuOpen = true },
                menuOpen = menuOpen,
                onDismissMenu = { menuOpen = false },
                onExport = { viewModel.export(); menuOpen = false },
                onEditSystemPrompt = { editingSystemPrompt = true; menuOpen = false },
                onManageModels = { onOpenModels(); menuOpen = false },
                onToggleThinking = { viewModel.toggleThinking(); menuOpen = false },
            )

            Box(Modifier.weight(1f)) {
                if (state.messages.isEmpty() && !state.streaming) {
                    EmptyChat(
                        state = state,
                        prompts = prompts,
                        onPrompt = { viewModel.prefill(it.body) },
                        onOpenModels = onOpenModels,
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(state.messages, key = { it.id }) { message ->
                            MessageBubble(
                                message = message,
                                showThinking = state.showThinking,
                                speaking = speaker.speakingId == message.id,
                                onCopy = {
                                    copyToClipboard(context, message.content)
                                    scope.launch { snackbar.showSnackbar("Скопировано") }
                                },
                                onSpeak = {
                                    if (!speaker.speak(message.id, message.content)) {
                                        scope.launch { snackbar.showSnackbar("Синтез речи недоступен") }
                                    }
                                },
                                onFork = { viewModel.fork(message.id) },
                                onEdit = if (message.isUser) {
                                    { editing = message }
                                } else null,
                                onRegenerate = if (message == state.messages.lastOrNull { it.isAssistant }) {
                                    { viewModel.regenerate() }
                                } else null,
                                onRetry = { viewModel.regenerate() },
                                onImageClick = { previewImage = it },
                                modifier = Modifier.animateItem(),
                            )
                        }

                        if (state.streaming) {
                            item(key = "streaming") {
                                StreamingBubble(state)
                            }
                        } else if (state.activityStatus != null) {
                            item(key = "status") {
                                ActivityRow(state.activityStatus!!)
                            }
                        }
                    }
                }
            }

            if (state.plan != null && state.chat != null) {
                ContextStrip(
                    state = state,
                    onOpen = { showModelPicker = true },
                )
            }

            ChatComposer(
                value = state.composerText,
                onValueChange = viewModel::updateComposer,
                onSend = viewModel::send,
                onStop = viewModel::stop,
                isStreaming = state.streaming,
                attachedImages = state.attachedImages,
                onRemoveImage = viewModel::removeImage,
                onAttach = { imagePicker.launch("image/*") },
                canAttach = state.canAttach,
                onVoice = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Говорите…")
                    }
                    runCatching { voiceLauncher.launch(intent) }
                        .onFailure { scope.launch { snackbar.showSnackbar("Голосовой ввод недоступен") } }
                },
                onOpenPrompts = { showPrompts = true },
                webEnabled = state.webEnabled,
                onToggleWeb = viewModel::toggleWeb,
                knowledgeEnabled = state.knowledgeEnabled,
                onToggleKnowledge = viewModel::toggleKnowledge,
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
            )
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 150.dp)
                .padding(horizontal = 16.dp),
        )
    }

    if (showModelPicker) {
        ModelPickerSheet(
            models = state.server.models,
            running = state.server.running,
            selectedModel = state.selectedModel,
            plan = state.plan,
            settings = state.settings,
            onDismiss = { showModelPicker = false },
            onSelect = { viewModel.setModel(it) },
            onAutoContextChange = viewModel::setAutoContext,
            onCeilingChange = viewModel::setCeiling,
            onManualContextChange = viewModel::setManualContext,
            onWarmUp = viewModel::warmUpSelected,
            warming = state.warming,
            warmUpText = state.warmUpText,
            onManageModels = { showModelPicker = false; onOpenModels() },
            onRefresh = viewModel::refreshServer,
        )
    }

    if (showPrompts) {
        PromptsSheet(
            prompts = prompts,
            onDismiss = { showPrompts = false },
            onSelect = { prompt ->
                viewModel.prefill(prompt.body)
                showPrompts = false
            },
        )
    }

    if (renaming) {
        var title by remember { mutableStateOf(state.chat?.title.orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Название диалога") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(80) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.rename(title.trim().ifBlank { "Новый диалог" })
                    renaming = false
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Отмена") } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }

    if (editingSystemPrompt) {
        var prompt by remember { mutableStateOf(state.chat?.systemPrompt ?: state.settings.systemPrompt) }
        AlertDialog(
            onDismissRequest = { editingSystemPrompt = false },
            title = { Text("Системный промпт диалога") },
            text = {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it.take(6000) },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(14.dp),
                    placeholder = { Text("Опишите роль и стиль ответов Aura…") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setSystemPrompt(prompt.trim().ifBlank { null })
                    editingSystemPrompt = false
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editingSystemPrompt = false }) { Text("Отмена") } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }

    editing?.let { message ->
        var text by remember(message.id) { mutableStateOf(message.content) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Изменить сообщение") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 3,
                    maxLines = 8,
                    shape = RoundedCornerShape(14.dp),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        viewModel.editAndResend(message.id, text)
                        editing = null
                    },
                ) { Text("Отправить заново") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
    }

    previewImage?.let { FullScreenImage(path = it, onDismiss = { previewImage = null }) }
}

// ---------------------------------------------------------------------------
// Top bar
// ---------------------------------------------------------------------------

@Composable
private fun ChatTopBar(
    state: ChatUiState,
    onBack: () -> Unit,
    onOpenModelPicker: () -> Unit,
    onRename: () -> Unit,
    onOpenMenu: () -> Unit,
    menuOpen: Boolean,
    onDismissMenu: () -> Unit,
    onExport: () -> Unit,
    onEditSystemPrompt: () -> Unit,
    onManageModels: () -> Unit,
    onToggleThinking: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(42.dp)) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", modifier = Modifier.size(22.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onRename)
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            Text(
                state.chat?.title ?: "Aura",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(
                    color = when (state.server.status) {
                        ServerStatus.ONLINE -> scheme.secondary
                        ServerStatus.OFFLINE -> scheme.error
                        else -> scheme.primary
                    },
                    pulsing = state.server.status == ServerStatus.LOADING || state.streaming,
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    state.selectedModel.ifBlank { "модель не выбрана" },
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.chat?.isFork == true) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "ветка",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.tertiary,
                    )
                }
            }
        }
        ContextPill(
            plan = state.plan,
            usage = state.contextUsage,
            onClick = onOpenModelPicker,
        )
        Box {
            IconButton(onClick = onOpenMenu, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Меню", modifier = Modifier.size(21.dp))
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = onDismissMenu,
                containerColor = scheme.surfaceContainerHigh,
            ) {
                DropdownMenuItem(
                    text = { Text("Переименовать") },
                    onClick = onRename,
                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                )
                DropdownMenuItem(
                    text = { Text("Системный промпт") },
                    onClick = onEditSystemPrompt,
                    leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                )
                DropdownMenuItem(
                    text = { Text(if (state.showThinking) "Скрыть размышления" else "Показать размышления") },
                    onClick = onToggleThinking,
                    leadingIcon = { Icon(Icons.Rounded.Psychology, contentDescription = null) },
                )
                DropdownMenuItem(
                    text = { Text("Экспорт в Markdown") },
                    onClick = onExport,
                    leadingIcon = { Icon(Icons.Rounded.IosShare, contentDescription = null) },
                )
                DropdownMenuItem(
                    text = { Text("Управление моделями") },
                    onClick = onManageModels,
                    leadingIcon = { Icon(Icons.Rounded.Memory, contentDescription = null) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Content
// ---------------------------------------------------------------------------

@Composable
private fun EmptyChat(
    state: ChatUiState,
    prompts: List<Prompt>,
    onPrompt: (Prompt) -> Unit,
    onOpenModels: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AuraOrb(size = 104.dp, state = OrbState.IDLE)
        Spacer(Modifier.height(18.dp))
        Text(
            "Чем займёмся?",
            style = MaterialTheme.typography.headlineMedium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Локальный интеллект, веб-поиск и ваша база знаний — в одном диалоге.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        AuraCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = onOpenModels,
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        state.selectedModel.ifBlank { "Выберите модель" },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        if (state.plan != null) {
                            "Авто-контекст ${state.plan.contextLabel} · ${state.plan.reason}"
                        } else {
                            "Нажмите, чтобы выбрать модель и настроить контекст"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.plan != null) {
                    AuraChip("Изменить", onClick = onOpenModels)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            prompts.take(2).forEach { prompt ->
                AuraCard(
                    modifier = Modifier.weight(1f),
                    onClick = { onPrompt(prompt) },
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Text(prompt.emoji, fontSize = 20.sp)
                    Spacer(Modifier.height(5.dp))
                    Text(
                        prompt.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        prompt.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingBubble(state: ChatUiState) {
    val streamingMessage = Message(
        id = -1L,
        chatId = state.chat?.id ?: 0L,
        role = "assistant",
        content = state.streamContent,
        thinking = state.streamThinking.ifBlank { null },
        createdAt = System.currentTimeMillis(),
        model = state.selectedModel,
    )
    MessageBubble(
        message = streamingMessage,
        isStreaming = true,
        streamingContent = state.streamContent,
        streamingThinking = state.streamThinking,
        showThinking = state.showThinking,
        speaking = false,
        onCopy = {},
        onSpeak = {},
        onFork = {},
        onImageClick = {},
    )
    if (state.activityStatus != null && state.streamContent.isBlank()) {
        Spacer(Modifier.height(6.dp))
        ActivityRow(state.activityStatus)
    }
}

@Composable
private fun ActivityRow(status: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.aura.assistant.ui.components.AnimatedDots()
        Spacer(Modifier.width(8.dp))
        Text(
            status,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ContextStrip(state: ChatUiState, onOpen: () -> Unit) {
    val plan = state.plan ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContextPill(plan = plan, usage = state.contextUsage, onClick = onOpen)
        Spacer(Modifier.width(8.dp))
        Text(
            "${state.messages.size} сообщ. · ${state.server.running.size} модел. в памяти",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------
// Prompts sheet
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PromptsSheet(
    prompts: List<Prompt>,
    onDismiss: () -> Unit,
    onSelect: (Prompt) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("Промпты", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Готовые сценарии и ваши сохранённые промпты",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (prompts.isEmpty()) {
                EmptyHint(
                    title = "Пока пусто",
                    body = "Добавьте свои промпты в разделе «Ещё».",
                    icon = Icons.Rounded.Add,
                )
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(prompts, key = { "${it.builtIn}-${it.id}" }) { prompt ->
                    AuraCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelect(prompt) },
                        contentPadding = PaddingValues(13.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(prompt.emoji, fontSize = 20.sp)
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(prompt.title, style = MaterialTheme.typography.titleSmall)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        prompt.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                                Text(
                                    prompt.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------

private fun copyToClipboard(context: android.content.Context, text: String) {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
        as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Aura", text))
}
