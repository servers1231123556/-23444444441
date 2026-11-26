package com.aura.assistant.ui.screens.arena

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.data.ApiMessage
import com.aura.assistant.data.AppSettings
import com.aura.assistant.data.ChatOptions
import com.aura.assistant.data.ContextAutopilot
import com.aura.assistant.data.ContextPlan
import com.aura.assistant.data.DeviceInfo
import com.aura.assistant.data.OllamaClient
import com.aura.assistant.data.OllamaModel
import com.aura.assistant.data.ServerRepository
import com.aura.assistant.data.ServerState
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.data.SettingsStore
import com.aura.assistant.data.formatContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class ArenaSide(
    val model: String = "",
    val content: String = "",
    val thinking: String = "",
    val running: Boolean = false,
    val done: Boolean = false,
    val error: String? = null,
    val tokensPerSecond: Double = 0.0,
    val evalCount: Int = 0,
    val promptEvalCount: Int = 0,
    val totalMs: Long = 0L,
    val context: Int = 0,
) {
    val hasAnswer: Boolean get() = content.isNotBlank() || thinking.isNotBlank()
    val speedLabel: String
        get() = if (tokensPerSecond > 0.0) String.format(Locale.US, "%.1f ток/с", tokensPerSecond) else "—"
    val contextLabel: String get() = if (context > 0) formatContext(context) else "—"
}

data class ArenaUiState(
    val server: ServerState = ServerState(),
    val settings: AppSettings = AppSettings(),
    val modelA: String = "",
    val modelB: String = "",
    val prompt: String = "",
    val sideA: ArenaSide = ArenaSide(),
    val sideB: ArenaSide = ArenaSide(),
    val running: Boolean = false,
    val vote: String? = null,
    val ratings: Map<String, Double> = emptyMap(),
    val battles: Int = 0,
    val error: String? = null,
    val message: String? = null,
) {
    val canRun: Boolean
        get() = !running && prompt.isNotBlank() && modelA.isNotBlank() &&
            modelB.isNotBlank() && modelA != modelB && server.isOnline

    val bothDone: Boolean get() = sideA.done && sideB.done && !running

    val ranked: List<Pair<String, Double>>
        get() {
            val base = LinkedHashMap<String, Double>()
            server.models.forEach { base[it.name] = ratings[it.name] ?: SettingsStore.DEFAULT_RATING }
            ratings.forEach { (name, rating) -> base[name] = rating }
            return base.entries
                .sortedByDescending { it.value }
                .map { it.key to it.value }
        }
}

class ArenaViewModel(
    private val appContext: Context,
    private val serverRepository: ServerRepository,
    private val settingsStore: SettingsStore,
    private val ollama: OllamaClient,
    private val autopilot: ContextAutopilot,
) : ViewModel() {

    private val _state = MutableStateFlow(ArenaUiState())
    val state: StateFlow<ArenaUiState> = _state.asStateFlow()

    private var battleJob: Job? = null
    private var autoPicked = false

    init {
        viewModelScope.launch {
            serverRepository.state.collect { server ->
                _state.update { it.copy(server = server) }
                if (!autoPicked && server.models.isNotEmpty()) {
                    autoPicked = true
                    pickPair(server.models, settingsStore.settings.value.defaultModel)
                }
            }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
                if (!autoPicked && _state.value.server.models.isNotEmpty()) {
                    autoPicked = true
                    pickPair(_state.value.server.models, settings.defaultModel)
                }
            }
        }
        viewModelScope.launch {
            settingsStore.arenaRatings.collect { ratings ->
                _state.update { it.copy(ratings = ratings) }
            }
        }
        viewModelScope.launch {
            if (serverRepository.state.value.status == ServerStatus.IDLE) {
                serverRepository.refresh()
            }
        }
    }

    fun refresh() {
        viewModelScope.launch { serverRepository.refresh(force = true) }
    }

    fun setPrompt(value: String) = _state.update { it.copy(prompt = value) }

    fun setModelA(name: String) = _state.update {
        if (it.running) it else it.copy(modelA = name, vote = null)
    }

    fun setModelB(name: String) = _state.update {
        if (it.running) it else it.copy(modelB = name, vote = null)
    }

    fun swap() = _state.update {
        if (it.running) it
        else it.copy(modelA = it.modelB, modelB = it.modelA, sideA = ArenaSide(), sideB = ArenaSide(), vote = null)
    }

    fun randomPair() {
        val models = _state.value.server.models
        if (models.size < 2 || _state.value.running) return
        val shuffled = models.shuffled()
        _state.update {
            it.copy(
                modelA = shuffled[0].name,
                modelB = shuffled[1].name,
                sideA = ArenaSide(),
                sideB = ArenaSide(),
                vote = null,
                message = "Новая пара: ${shuffled[0].shortName} vs ${shuffled[1].shortName}",
            )
        }
    }

    fun run() {
        val snapshot = _state.value
        if (!snapshot.canRun) {
            val hint = when {
                snapshot.running -> return
                snapshot.prompt.isBlank() -> "Напишите запрос для битвы"
                !snapshot.server.isOnline -> "Сервер Ollama недоступен"
                snapshot.modelA == snapshot.modelB -> "Выберите две разные модели"
                else -> "Выберите обе модели"
            }
            _state.update { it.copy(error = hint) }
            return
        }
        battleJob?.cancel()
        val prompt = snapshot.prompt.trim()
        val modelA = snapshot.server.models.firstOrNull { it.name == snapshot.modelA }
        val modelB = snapshot.server.models.firstOrNull { it.name == snapshot.modelB }
        if (modelA == null || modelB == null) {
            _state.update { it.copy(error = "Модель не найдена на сервере") }
            return
        }
        _state.update {
            it.copy(
                running = true,
                vote = null,
                error = null,
                message = null,
                sideA = ArenaSide(model = modelA.name, running = true),
                sideB = ArenaSide(model = modelB.name, running = true),
            )
        }
        battleJob = viewModelScope.launch {
            coroutineScope {
                launch { streamSide(true, modelA, prompt) }
                launch { streamSide(false, modelB, prompt) }
            }
            _state.update { current ->
                current.copy(
                    running = false,
                    message = if (current.sideA.error == null && current.sideB.error == null) {
                        "Битва завершена — выберите победителя"
                    } else null,
                )
            }
        }
    }

    fun stop() {
        battleJob?.cancel()
        battleJob = null
        _state.update {
            it.copy(
                running = false,
                sideA = it.sideA.copy(running = false),
                sideB = it.sideB.copy(running = false),
            )
        }
    }

    private suspend fun streamSide(isA: Boolean, model: OllamaModel, prompt: String) {
        val content = StringBuilder()
        val thinking = StringBuilder()
        try {
            val settings = settingsStore.settings.value
            val plan = planFor(model, settings)
            val numCtx = (plan?.recommendedContext ?: settings.manualContext)
                .coerceIn(2048, plan?.maxContext ?: 262_144)
            updateSide(isA) { it.copy(context = numCtx) }
            val messages = buildList {
                add(ApiMessage("system", systemPrompt(settings)))
                add(ApiMessage("user", prompt))
            }
            val options = ChatOptions(
                numCtx = numCtx,
                temperature = settings.temperature,
                topP = settings.topP,
                topK = settings.topK,
                repeatPenalty = settings.repeatPenalty,
                numPredict = settings.numPredict.coerceAtMost((numCtx - 512).coerceAtLeast(256)),
            )
            val started = System.currentTimeMillis()
            var doneChunk: com.aura.assistant.data.ChatChunk? = null
            ollama.chatStream(
                model = model.name,
                messages = messages,
                options = options,
                think = model.supportsThinking,
            ).collect { chunk ->
                if (chunk.content.isNotEmpty()) content.append(chunk.content)
                if (chunk.thinking.isNotEmpty()) thinking.append(chunk.thinking)
                if (chunk.done) doneChunk = chunk
                updateSide(isA) {
                    it.copy(content = content.toString(), thinking = thinking.toString())
                }
            }
            if (content.isBlank() && thinking.isBlank()) {
                throw IllegalStateException("Модель вернула пустой ответ")
            }
            val elapsed = System.currentTimeMillis() - started
            updateSide(isA) {
                it.copy(
                    running = false,
                    done = true,
                    content = content.toString().trim(),
                    thinking = thinking.toString().trim(),
                    tokensPerSecond = doneChunk?.tokensPerSecond ?: 0.0,
                    evalCount = doneChunk?.evalCount ?: 0,
                    promptEvalCount = doneChunk?.promptEvalCount ?: 0,
                    totalMs = doneChunk?.totalDurationNs?.div(1_000_000)?.takeIf { ms -> ms > 0 } ?: elapsed,
                )
            }
        } catch (e: CancellationException) {
            updateSide(isA) {
                it.copy(
                    running = false,
                    done = it.hasAnswer,
                    content = content.toString().trim(),
                    thinking = thinking.toString().trim(),
                )
            }
            throw e
        } catch (e: Exception) {
            updateSide(isA) {
                it.copy(
                    running = false,
                    done = true,
                    error = e.message ?: "Ошибка генерации",
                    content = content.toString().trim(),
                    thinking = thinking.toString().trim(),
                )
            }
        }
    }

    private fun updateSide(isA: Boolean, transform: (ArenaSide) -> ArenaSide) {
        _state.update { current ->
            if (isA) current.copy(sideA = transform(current.sideA))
            else current.copy(sideB = transform(current.sideB))
        }
    }

    fun vote(choice: String) {
        val snapshot = _state.value
        if (!snapshot.bothDone || snapshot.vote != null) return
        val a = snapshot.sideA.model
        val b = snapshot.sideB.model
        when (choice) {
            "A" -> settingsStore.recordArenaResult(a, b)
            "B" -> settingsStore.recordArenaResult(b, a)
            "draw" -> settingsStore.recordArenaDraw(a, b)
        }
        val text = when (choice) {
            "A" -> "Победа: ${shortName(a)}"
            "B" -> "Победа: ${shortName(b)}"
            else -> "Ничья"
        }
        _state.update { it.copy(vote = choice, battles = it.battles + 1, message = text) }
    }

    fun resetBattle() = _state.update {
        it.copy(
            sideA = ArenaSide(),
            sideB = ArenaSide(),
            vote = null,
            running = false,
            error = null,
            message = null,
        )
    }

    fun resetRatings() {
        settingsStore.resetArena()
        _state.update { it.copy(message = "Рейтинги арены сброшены") }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun dismissError() = _state.update { it.copy(error = null) }

    private suspend fun planFor(model: OllamaModel, settings: AppSettings): ContextPlan? {
        return runCatching {
            val details = serverRepository.cachedDetails(model.name) ?: serverRepository.details(model.name)
            val device = DeviceInfo.read(appContext)
            val running = serverRepository.state.value.running
            if (settings.autoContext) {
                autopilot.plan(model, details, settings, running, device)
            } else {
                autopilot.manualPlan(model, details, settings, running, device, settings.manualContext)
            }
        }.getOrNull()
    }

    private fun systemPrompt(settings: AppSettings): String = buildString {
        append(settings.systemPrompt.trim())
        append("\n\nСейчас проходит слепое сравнение моделей. Отвечай по существу, без упоминания, что ты модель.")
    }

    private fun pickPair(models: List<OllamaModel>, preferred: String) {
        val first = models.firstOrNull { it.name == preferred } ?: models.first()
        val second = models.firstOrNull { it.name != first.name } ?: return
        _state.update { it.copy(modelA = first.name, modelB = second.name) }
    }

    private fun shortName(name: String): String =
        name.substringBefore(':').substringAfterLast('/').ifBlank { name }

    override fun onCleared() {
        battleJob?.cancel()
        super.onCleared()
    }
}
