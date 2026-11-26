package com.aura.assistant.ui.screens.chat

import android.content.Context
import android.os.SystemClock
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.data.ApiMessage
import com.aura.assistant.data.AppSettings
import com.aura.assistant.data.Chat
import com.aura.assistant.data.ChatOptions
import com.aura.assistant.data.ChatRepository
import com.aura.assistant.data.ContextAutopilot
import com.aura.assistant.data.ContextPlan
import com.aura.assistant.data.DeviceInfo
import com.aura.assistant.data.ImageStore
import com.aura.assistant.data.KnowledgeRepository
import com.aura.assistant.data.Message
import com.aura.assistant.data.MessageStats
import com.aura.assistant.data.ModelDetails
import com.aura.assistant.data.OllamaClient
import com.aura.assistant.data.OllamaException
import com.aura.assistant.data.OllamaModel
import com.aura.assistant.data.Prompt
import com.aura.assistant.data.PromptRepository
import com.aura.assistant.data.ServerRepository
import com.aura.assistant.data.ServerState
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.data.SettingsStore
import com.aura.assistant.data.WebSearchService
import com.aura.assistant.data.WebSource
import com.aura.assistant.data.asChatTitle
import com.aura.assistant.data.oneLinePreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ChatUiState(
    val chat: Chat? = null,
    val messages: List<Message> = emptyList(),
    val server: ServerState = ServerState(),
    val settings: AppSettings = AppSettings(),
    val selectedModel: String = "",
    val plan: ContextPlan? = null,
    val contextUsage: Float = 0f,
    val streaming: Boolean = false,
    val streamContent: String = "",
    val streamThinking: String = "",
    val activityStatus: String? = null,
    val error: String? = null,
    val attachedImages: List<String> = emptyList(),
    val composerText: String = "",
    val showThinking: Boolean = true,
    val warming: Boolean = false,
    val warmUpText: String? = null,
) {
    val selectedModelInfo: OllamaModel?
        get() = server.models.firstOrNull { it.name == selectedModel }

    val canAttach: Boolean get() = selectedModelInfo?.supportsVision == true
    val isOnline: Boolean get() = server.status == ServerStatus.ONLINE
    val webEnabled: Boolean get() = chat?.webEnabled == true
    val knowledgeEnabled: Boolean get() = chat?.knowledgeEnabled == true
}

sealed interface ChatEvent {
    data class Forked(val chatId: Long) : ChatEvent
    data class Exported(val markdown: String) : ChatEvent
    data class Speak(val messageId: Long, val text: String) : ChatEvent
    data class Info(val message: String) : ChatEvent
}

class ChatViewModel(
    private val chatId: Long,
    private val appContext: Context,
    private val chatRepository: ChatRepository,
    private val serverRepository: ServerRepository,
    private val settingsStore: SettingsStore,
    private val ollama: OllamaClient,
    private val webSearch: WebSearchService,
    private val knowledge: KnowledgeRepository,
    private val promptRepository: PromptRepository,
    private val images: ImageStore,
    private val autopilot: ContextAutopilot,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    val prompts: StateFlow<List<Prompt>> = promptRepository.prompts

    private val _events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ChatEvent> = _events.asSharedFlow()

    private var generationJob: Job? = null
    private var planJob: Job? = null

    init {
        viewModelScope.launch {
            val chat = chatRepository.chat(chatId)
            val messages = chatRepository.messages(chatId)
            _state.update {
                it.copy(
                    chat = chat,
                    messages = messages,
                    selectedModel = chat?.model.orEmpty(),
                    composerText = it.composerText,
                )
            }
            if (chat == null) {
                _state.update { it.copy(error = "Диалог не найден") }
            } else {
                if (serverRepository.state.value.status == ServerStatus.IDLE) {
                    serverRepository.refresh()
                }
                refreshPlan()
                updateUsage()
            }
        }
        viewModelScope.launch {
            chatRepository.chats.collect { chats ->
                val chat = chats.firstOrNull { it.id == chatId } ?: return@collect
                val previousModel = _state.value.selectedModel
                _state.update {
                    it.copy(
                        chat = chat,
                        selectedModel = chat.model,
                    )
                }
                if (previousModel != chat.model) refreshPlan()
            }
        }
        viewModelScope.launch {
            serverRepository.state.collect { server ->
                _state.update { it.copy(server = server) }
                if (server.status == ServerStatus.IDLE) {
                    serverRepository.refresh()
                } else {
                    refreshPlan()
                }
            }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _state.update { it.copy(settings = settings, showThinking = settings.showThinking) }
                refreshPlan()
            }
        }
    }

    // -----------------------------------------------------------------------
    // Composer
    // -----------------------------------------------------------------------

    fun updateComposer(text: String) {
        _state.update { it.copy(composerText = text) }
    }

    fun prefill(text: String) {
        if (text.isBlank()) return
        _state.update { if (it.composerText.isBlank()) it.copy(composerText = text) else it }
    }

    fun attachImage(uri: Uri) {
        if (!_state.value.canAttach) {
            _events.tryEmit(
                ChatEvent.Info("Модель ${_state.value.selectedModel} не поддерживает изображения")
            )
            return
        }
        viewModelScope.launch {
            val path = images.importFromUri(uri)
            if (path == null) {
                _events.tryEmit(ChatEvent.Info("Не удалось прочитать изображение"))
            } else {
                _state.update { it.copy(attachedImages = it.attachedImages + path) }
            }
        }
    }

    fun removeImage(path: String) {
        _state.update { it.copy(attachedImages = it.attachedImages.filterNot { p -> p == path }) }
        viewModelScope.launch { images.delete(path) }
    }

    // -----------------------------------------------------------------------
    // Generation
    // -----------------------------------------------------------------------

    fun send() {
        val snapshot = _state.value
        if (snapshot.streaming) return
        val text = snapshot.composerText.trim()
        val attached = snapshot.attachedImages
        if (text.isBlank() && attached.isEmpty()) return
        val chat = snapshot.chat ?: return
        if (snapshot.server.models.isEmpty()) {
            _state.update {
                it.copy(error = "Нет доступных моделей. Проверьте подключение к Ollama в настройках.")
            }
            return
        }
        generationJob = viewModelScope.launch {
            try {
                val userMessage = withContext(Dispatchers.IO) {
                    chatRepository.addMessage(
                        chatId = chat.id,
                        role = "user",
                        content = text,
                        model = chat.model,
                        images = attached,
                    )
                }
                val history = withContext(Dispatchers.IO) { chatRepository.messages(chat.id) }
                _state.update {
                    it.copy(
                        messages = history,
                        composerText = "",
                        attachedImages = emptyList(),
                        error = null,
                    )
                }
                if (chat.title == "Новый диалог" || chat.title.isBlank()) {
                    chatRepository.renameChat(
                        chat.id,
                        (text.ifBlank { "Изображение" }).asChatTitle(),
                    )
                }
                generate(chat, text.ifBlank { "Опиши изображение" }, history)
            } catch (e: CancellationException) {
                _state.update { it.copy(streaming = false, activityStatus = null) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Не удалось отправить сообщение") }
            }
        }
    }

    fun stop() {
        generationJob?.cancel()
    }

    fun regenerate() {
        if (_state.value.streaming) return
        val chat = _state.value.chat ?: return
        generationJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { chatRepository.deleteLastAssistant(chat.id) }
                var history = withContext(Dispatchers.IO) { chatRepository.messages(chat.id) }
                val lastUser = history.lastOrNull { it.isUser } ?: run {
                    _state.update { it.copy(error = "В диалоге нет сообщений для повтора") }
                    return@launch
                }
                _state.update { it.copy(messages = history, error = null) }
                generate(chat, lastUser.content.ifBlank { "Опиши изображение" }, history)
            } catch (e: CancellationException) {
                _state.update { it.copy(streaming = false, activityStatus = null) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Ошибка повтора") }
            }
        }
    }

    fun editAndResend(messageId: Long, newText: String) {
        if (_state.value.streaming) return
        val chat = _state.value.chat ?: return
        val clean = newText.trim()
        if (clean.isBlank()) return
        generationJob = viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    chatRepository.updateMessage(messageId, content = clean)
                    chatRepository.deleteMessagesAfter(chat.id, messageId)
                }
                val history = withContext(Dispatchers.IO) { chatRepository.messages(chat.id) }
                _state.update { it.copy(messages = history, error = null) }
                generate(chat, clean, history)
            } catch (e: CancellationException) {
                _state.update { it.copy(streaming = false, activityStatus = null) }
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Ошибка редактирования") }
            }
        }
    }

    private suspend fun generate(chat: Chat, query: String, history: List<Message>) {
        _state.update {
            it.copy(
                streaming = true,
                streamContent = "",
                streamThinking = "",
                activityStatus = "Готовлю контекст…",
                error = null,
            )
        }
        val settings = settingsStore.settings.value
        val modelInfo = serverRepository.state.value.models.firstOrNull { it.name == chat.model }
            ?: throw OllamaException("Модель ${chat.model} недоступна. Выберите другую модель.")
        val plan = computePlan(modelInfo, settings)
        val numCtx = (plan?.recommendedContext ?: settings.manualContext)
            .coerceIn(2048, plan?.maxContext ?: 262144)
        val sources = LinkedHashMap<String, WebSource>()
        val contextBlocks = ArrayList<String>()

        val started = SystemClock.elapsedRealtime()
        var content = StringBuilder()
        var thinking = StringBuilder()
        var lastUiUpdate = 0L
        var doneChunk: com.aura.assistant.data.ChatChunk? = null

        try {
            if (chat.webEnabled) {
                val research = webSearch.research(query, settings) { status ->
                    _state.update { it.copy(activityStatus = status) }
                }
                if (!research.context.isBlank()) contextBlocks.add(research.context)
                if (research.error != null) {
                    contextBlocks.add("[Веб-поиск недоступен: ${research.error}]")
                }
                research.sources.forEach { sources[it.url.ifBlank { it.title }] = it }
            }
            if (chat.knowledgeEnabled) {
                _state.update { it.copy(activityStatus = "Ищу в базе знаний…") }
                val hits = knowledge.retrieve(query, settings.knowledgeTopK)
                if (hits.isNotEmpty()) {
                    contextBlocks.add(knowledge.formatContext(hits))
                    hits.forEachIndexed { index, hit ->
                        sources["kb:${hit.documentId}:$index"] = WebSource(
                            title = hit.title,
                            url = "",
                            snippet = hit.text.take(220),
                            provider = "База знаний",
                        )
                    }
                }
            }

            val lastUser = history.lastOrNull { it.isUser }
            val queryImages = lastUser?.images.orEmpty()
            val (apiMessages, truncated) = buildApiMessages(
                history = history,
                system = buildSystemPrompt(chat, settings, contextBlocks.joinToString("\n\n")),
                plan = plan,
                settings = settings,
                model = modelInfo,
                queryImages = queryImages,
            )

            _state.update { it.copy(activityStatus = "Генерирую ответ…") }
            val options = ChatOptions(
                numCtx = numCtx,
                temperature = settings.temperature,
                topP = settings.topP,
                topK = settings.topK,
                repeatPenalty = settings.repeatPenalty,
                numPredict = settings.numPredict.coerceAtMost((numCtx - 512).coerceAtLeast(256)),
            )
            ollama.chatStream(
                model = chat.model,
                messages = apiMessages,
                options = options,
                think = modelInfo.supportsThinking,
            ).collect { chunk ->
                if (chunk.content.isNotEmpty()) content.append(chunk.content)
                if (chunk.thinking.isNotEmpty()) thinking.append(chunk.thinking)
                if (chunk.done) doneChunk = chunk
                val now = SystemClock.elapsedRealtime()
                if (now - lastUiUpdate >= 42 || chunk.done) {
                    lastUiUpdate = now
                    _state.update {
                        it.copy(
                            streamContent = content.toString(),
                            streamThinking = thinking.toString(),
                        )
                    }
                    updateUsage()
                }
            }

            if (content.isBlank() && thinking.isBlank()) {
                throw OllamaException("Модель вернула пустой ответ. Попробуйте ещё раз.")
            }
            val elapsed = SystemClock.elapsedRealtime() - started
            val stats = MessageStats(
                evalCount = doneChunk?.evalCount ?: 0,
                promptEvalCount = doneChunk?.promptEvalCount ?: 0,
                tokensPerSecond = doneChunk?.tokensPerSecond ?: 0.0,
                totalMs = doneChunk?.totalDurationNs?.div(1_000_000)?.takeIf { it > 0 } ?: elapsed,
                context = numCtx,
                model = chat.model,
            )
            val assistant = withContext(NonCancellable + Dispatchers.IO) {
                chatRepository.addMessage(
                    chatId = chat.id,
                    role = "assistant",
                    content = content.toString().trim(),
                    thinking = thinking.toString().trim().ifBlank { null },
                    model = chat.model,
                    sources = sources.values.toList(),
                    stats = stats,
                )
            }
            _state.update {
                it.copy(
                    messages = it.messages + assistant,
                    streaming = false,
                    streamContent = "",
                    streamThinking = "",
                    activityStatus = null,
                )
            }
            updateUsage()
            if (settings.autoTitle && history.count { it.isUser } <= 1) {
                generateTitle(chat, query, assistant.content)
            }
            if (settings.ttsAuto && assistant.content.isNotBlank()) {
                _events.tryEmit(ChatEvent.Speak(assistant.id, assistant.content))
            }
        } catch (e: CancellationException) {
            val partial = content.toString().trim()
            val partialThinking = thinking.toString().trim()
            if (partial.isNotBlank() || partialThinking.isNotBlank()) {
                val stats = MessageStats(
                    evalCount = doneChunk?.evalCount ?: 0,
                    promptEvalCount = doneChunk?.promptEvalCount ?: 0,
                    tokensPerSecond = doneChunk?.tokensPerSecond ?: 0.0,
                    totalMs = SystemClock.elapsedRealtime() - started,
                    context = numCtx,
                    model = chat.model,
                    stopped = true,
                )
                val saved = withContext(NonCancellable + Dispatchers.IO) {
                    chatRepository.addMessage(
                        chatId = chat.id,
                        role = "assistant",
                        content = partial,
                        thinking = partialThinking.ifBlank { null },
                        model = chat.model,
                        sources = sources.values.toList(),
                        stats = stats,
                    )
                }
                _state.update {
                    it.copy(
                        messages = it.messages + saved,
                        streaming = false,
                        streamContent = "",
                        streamThinking = "",
                        activityStatus = null,
                    )
                }
            } else {
                _state.update {
                    it.copy(streaming = false, streamContent = "", streamThinking = "", activityStatus = null)
                }
            }
        } catch (e: Exception) {
            val message = e.message ?: "Ошибка генерации"
            val partial = content.toString().trim()
            if (partial.isNotBlank()) {
                val stats = MessageStats(
                    evalCount = doneChunk?.evalCount ?: 0,
                    promptEvalCount = doneChunk?.promptEvalCount ?: 0,
                    tokensPerSecond = doneChunk?.tokensPerSecond ?: 0.0,
                    totalMs = SystemClock.elapsedRealtime() - started,
                    context = numCtx,
                    model = chat.model,
                    stopped = true,
                )
                val saved = withContext(NonCancellable + Dispatchers.IO) {
                    chatRepository.addMessage(
                        chatId = chat.id,
                        role = "assistant",
                        content = partial,
                        thinking = thinking.toString().trim().ifBlank { null },
                        model = chat.model,
                        sources = sources.values.toList(),
                        stats = stats,
                        error = message,
                    )
                }
                _state.update {
                    it.copy(
                        messages = it.messages + saved,
                        streaming = false,
                        streamContent = "",
                        streamThinking = "",
                        activityStatus = null,
                        error = message,
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        streaming = false,
                        streamContent = "",
                        streamThinking = "",
                        activityStatus = null,
                        error = message,
                    )
                }
            }
        } finally {
            _state.update {
                if (it.streaming) {
                    it.copy(streaming = false, streamContent = "", streamThinking = "", activityStatus = null)
                } else it
            }
        }
    }

    private suspend fun computePlan(model: OllamaModel, settings: AppSettings): ContextPlan {
        val details = serverRepository.cachedDetails(model.name) ?: serverRepository.details(model.name)
        val device = DeviceInfo.read(appContext)
        val running = serverRepository.state.value.running
        return if (settings.autoContext) {
            autopilot.plan(model, details, settings, running, device)
        } else {
            autopilot.manualPlan(model, details, settings, running, device, settings.manualContext)
        }
    }

    private suspend fun buildApiMessages(
        history: List<Message>,
        system: String,
        plan: ContextPlan?,
        settings: AppSettings,
        model: OllamaModel,
        queryImages: List<String>,
    ): Pair<List<ApiMessage>, Boolean> {
        val budget = plan?.historyCharBudget ?: (settings.manualContext * 2.4).toInt()
        val available = (budget - system.length - 1200).coerceAtLeast(2500)
        val eligible = history.filter {
            (it.role == "user" || it.role == "assistant") &&
                (it.content.isNotBlank() || it.images.isNotEmpty())
        }
        val selected = ArrayDeque<Message>()
        var used = 0
        for (message in eligible.asReversed()) {
            val cost = message.content.length + 260
            if (selected.isNotEmpty() && used + cost > available) break
            selected.addFirst(message)
            used += cost
        }
        val lastUser = eligible.lastOrNull { it.isUser }
        if (lastUser != null && selected.none { it.id == lastUser.id }) {
            selected.addLast(lastUser)
        }
        val truncated = selected.size < eligible.size
        val lastUserId = selected.lastOrNull { it.isUser }?.id
        val result = ArrayList<ApiMessage>()
        if (system.isNotBlank()) {
            result.add(ApiMessage("system", system))
        }
        selected.forEach { message ->
            val base64Images = if (message.id == lastUserId && model.supportsVision) {
                queryImages.take(2).mapNotNull { images.base64(it) }
            } else emptyList()
            result.add(
                ApiMessage(
                    role = message.role,
                    content = message.content.take(30_000),
                    images = base64Images,
                )
            )
        }
        if (truncated) {
            val systemIndex = result.indexOfFirst { it.role == "system" }
            val note = "\n\nЧасть ранних сообщений не поместилась в окно контекста — учитывай только то, что видишь."
            if (systemIndex >= 0) {
                result[systemIndex] = result[systemIndex].copy(content = result[systemIndex].content + note)
            } else {
                result.add(0, ApiMessage("system", note.trim()))
            }
        }
        return result to truncated
    }

    private fun buildSystemPrompt(chat: Chat, settings: AppSettings, extraContext: String): String {
        val base = chat.systemPrompt?.takeIf { it.isNotBlank() } ?: settings.systemPrompt
        val date = SimpleDateFormat("d MMMM yyyy, HH:mm", Locale("ru")).format(Date())
        return buildString {
            append(base.trim())
            append("\n\nТекущая дата: $date. Сервер: локальный Ollama.")
            if (extraContext.isNotBlank()) {
                append("\n\n")
                append(extraContext.take(18_000))
            }
        }
    }

    private fun generateTitle(chat: Chat, query: String, answer: String) {
        viewModelScope.launch {
            runCatching {
                val result = ollama.chatOnce(
                    model = chat.model,
                    messages = listOf(
                        ApiMessage(
                            "system",
                            "Придумай очень короткое название диалога (2–5 слов) на языке пользователя. " +
                                "Только название, без кавычек, точки и пояснений."
                        ),
                        ApiMessage(
                            "user",
                            "Запрос: ${query.take(500)}\n\nОтвет: ${answer.take(900)}"
                        ),
                    ),
                    options = ChatOptions(
                        numCtx = 2048,
                        temperature = 0.35f,
                        topP = 0.9f,
                        topK = 20,
                        repeatPenalty = 1.05f,
                        numPredict = 28,
                    ),
                    think = false,
                )
                result.content.oneLinePreview(64)
                    .trim('"', '\'', '«', '»', '.', ' ')
                    .asChatTitle(60)
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { title ->
                chatRepository.renameChat(chat.id, title)
            }
        }
    }

    // -----------------------------------------------------------------------
    // Actions
    // -----------------------------------------------------------------------

    fun refreshServer() {
        viewModelScope.launch { serverRepository.refresh(force = true) }
    }

    fun setModel(name: String) {
        if (_state.value.streaming) return
        viewModelScope.launch {
            chatRepository.setChatModel(chatId, name)
            _state.update { it.copy(selectedModel = name, plan = null) }
            refreshPlan()
        }
    }

    fun toggleWeb() {
        val enabled = !_state.value.webEnabled
        viewModelScope.launch {
            chatRepository.setWebEnabled(chatId, enabled)
            _state.update { it.copy(chat = it.chat?.copy(webEnabled = enabled)) }
        }
    }

    fun toggleKnowledge() {
        val enabled = !_state.value.knowledgeEnabled
        viewModelScope.launch {
            chatRepository.setKnowledgeEnabled(chatId, enabled)
            _state.update { it.copy(chat = it.chat?.copy(knowledgeEnabled = enabled)) }
        }
    }

    fun toggleThinking() {
        val next = !_state.value.showThinking
        _state.update { it.copy(showThinking = next) }
        settingsStore.update { it.copy(showThinking = next) }
    }

    fun setSystemPrompt(prompt: String?) {
        viewModelScope.launch {
            chatRepository.setChatSystemPrompt(chatId, prompt)
            _state.update { it.copy(chat = it.chat?.copy(systemPrompt = prompt)) }
        }
    }

    fun setAutoContext(enabled: Boolean) {
        settingsStore.setAutoContext(enabled)
        refreshPlan()
    }

    fun setCeiling(value: Int) {
        settingsStore.update { it.copy(autoContextCeiling = value) }
        refreshPlan()
    }

    fun setManualContext(value: Int) {
        settingsStore.setManualContext(value)
        refreshPlan()
    }

    fun warmUpSelected() {
        val model = _state.value.selectedModelInfo ?: return
        val context = _state.value.plan?.recommendedContext ?: _state.value.settings.manualContext
        if (_state.value.warming) return
        _state.update { it.copy(warming = true, warmUpText = null) }
        viewModelScope.launch {
            val result = serverRepository.warmUp(model.name, context)
            _state.update {
                it.copy(
                    warming = false,
                    warmUpText = if (result.success) {
                        "Загружено за ${result.loadMs} мс · ctx ${com.aura.assistant.data.formatContext(result.runningContext.takeIf { c -> c > 0 } ?: context)}"
                    } else {
                        result.error ?: "Не удалось загрузить модель"
                    },
                )
            }
            refreshPlan()
        }
    }

    fun rename(title: String) {
        viewModelScope.launch { chatRepository.renameChat(chatId, title) }
    }

    fun fork(messageId: Long) {
        viewModelScope.launch {
            val chat = chatRepository.forkChat(chatId, messageId)
            if (chat != null) _events.tryEmit(ChatEvent.Forked(chat.id))
            else _events.tryEmit(ChatEvent.Info("Не удалось создать ветку"))
        }
    }

    fun export() {
        viewModelScope.launch {
            val markdown = chatRepository.exportMarkdown(chatId)
            if (markdown.isNotBlank()) _events.tryEmit(ChatEvent.Exported(markdown))
            else _events.tryEmit(ChatEvent.Info("Нечего экспортировать"))
        }
    }

    fun dismissError() {
        _state.update { it.copy(error = null) }
    }

    private fun refreshPlan() {
        val chat = _state.value.chat ?: return
        planJob?.cancel()
        planJob = viewModelScope.launch {
            val server = serverRepository.state.value
            val model = server.models.firstOrNull { it.name == chat.model }
            if (model == null) {
                _state.update { it.copy(plan = null) }
                return@launch
            }
            val settings = settingsStore.settings.value
            val details = serverRepository.cachedDetails(model.name)
                ?: serverRepository.details(model.name)
            val device = DeviceInfo.read(appContext)
            val plan = if (settings.autoContext) {
                autopilot.plan(model, details, settings, serverRepository.state.value.running, device)
            } else {
                autopilot.manualPlan(
                    model,
                    details,
                    settings,
                    serverRepository.state.value.running,
                    device,
                    settings.manualContext,
                )
            }
            _state.update { it.copy(plan = plan) }
            updateUsage()
        }
    }

    private fun updateUsage() {
        val current = _state.value
        val usage = autopilot.contextUsage(
            messages = current.messages,
            plan = current.plan,
            extraChars = current.streamContent.length,
        )
        _state.update { it.copy(contextUsage = usage) }
    }

    override fun onCleared() {
        generationJob?.cancel()
        planJob?.cancel()
        super.onCleared()
    }
}
