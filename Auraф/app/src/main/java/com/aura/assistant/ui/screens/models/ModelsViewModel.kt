package com.aura.assistant.ui.screens.models

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.data.AppSettings
import com.aura.assistant.data.ChatRepository
import com.aura.assistant.data.ContextAutopilot
import com.aura.assistant.data.ContextLab
import com.aura.assistant.data.ContextMeasurement
import com.aura.assistant.data.ContextPlan
import com.aura.assistant.data.DeviceInfo
import com.aura.assistant.data.ModelDetails
import com.aura.assistant.data.OllamaModel
import com.aura.assistant.data.PullProgress
import com.aura.assistant.data.ServerRepository
import com.aura.assistant.data.ServerState
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.data.SettingsStore
import com.aura.assistant.data.formatBytes
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ModelFilter(val label: String) {
    ALL("Все"),
    RUNNING("В памяти"),
    VISION("Vision"),
    TOOLS("Tools"),
    THINKING("Thinking"),
    EMBEDDING("Embedding"),
}

data class ModelsUiState(
    val server: ServerState = ServerState(),
    val settings: AppSettings = AppSettings(),
    val query: String = "",
    val filter: ModelFilter = ModelFilter.ALL,
    val details: Map<String, ModelDetails> = emptyMap(),
    val plans: Map<String, ContextPlan> = emptyMap(),
    val selected: OllamaModel? = null,
    val measuringModel: String? = null,
    val measurementSteps: List<String> = emptyList(),
    val measurement: ContextMeasurement? = null,
    val warmingModel: String? = null,
    val pullTarget: String = "",
    val pulling: Boolean = false,
    val pullProgress: PullProgress? = null,
    val deleting: OllamaModel? = null,
    val openedChatId: Long? = null,
    val message: String? = null,
    val error: String? = null,
) {
    val runningNames: Set<String> get() = server.running.map { it.name }.toSet()
    val totalDiskBytes: Long get() = server.models.sumOf { it.sizeBytes }
    val loadedBytes: Long get() = server.loadedBytes
    val selectedPlan: ContextPlan? get() = selected?.let { plans[it.name] }

    val filteredModels: List<OllamaModel>
        get() {
            var list = server.models
            list = when (filter) {
                ModelFilter.ALL -> list
                ModelFilter.RUNNING -> list.filter { runningNames.contains(it.name) }
                ModelFilter.VISION -> list.filter { it.supportsVision }
                ModelFilter.TOOLS -> list.filter { it.supportsTools }
                ModelFilter.THINKING -> list.filter { it.supportsThinking }
                ModelFilter.EMBEDDING -> list.filter { it.supportsEmbedding }
            }
            if (query.isNotBlank()) {
                list = list.filter {
                    it.name.contains(query, ignoreCase = true) ||
                        it.family?.contains(query, ignoreCase = true) == true
                }
            }
            return list
        }

    val ramSummary: String
        get() = "${formatBytes(loadedBytes)} в памяти · ${formatBytes(totalDiskBytes)} на диске"
}

class ModelsViewModel(
    private val appContext: Context,
    private val serverRepository: ServerRepository,
    private val settingsStore: SettingsStore,
    private val autopilot: ContextAutopilot,
    private val contextLab: ContextLab,
    private val chatRepository: ChatRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ModelsUiState())
    val state: StateFlow<ModelsUiState> = _state.asStateFlow()

    private var measureJob: Job? = null

    init {
        viewModelScope.launch {
            serverRepository.state.collect { server ->
                _state.update { it.copy(server = server, details = it.details + server.details) }
                recomputePlans()
            }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
                recomputePlans()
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

    fun setQuery(value: String) = _state.update { it.copy(query = value) }

    fun setFilter(value: ModelFilter) = _state.update { it.copy(filter = value) }

    fun select(model: OllamaModel?) {
        _state.update { it.copy(selected = model, measurement = null, measurementSteps = emptyList()) }
        if (model == null) return
        viewModelScope.launch {
            val details = serverRepository.details(model.name)
            if (details != null) {
                _state.update { it.copy(details = it.details + (model.name to details)) }
                recomputePlans()
            }
        }
    }

    fun measure(model: OllamaModel) {
        if (_state.value.measuringModel != null) return
        measureJob?.cancel()
        _state.update {
            it.copy(
                selected = model,
                measuringModel = model.name,
                measurement = null,
                measurementSteps = emptyList(),
                error = null,
            )
        }
        measureJob = viewModelScope.launch {
            val steps = ArrayList<String>()
            val result = contextLab.measure(model, settingsStore.settings.value) { step ->
                steps.add(step)
                _state.update { it.copy(measurementSteps = steps.toList()) }
            }
            _state.update {
                it.copy(
                    measuringModel = null,
                    measurement = result,
                    message = if (result.error == null) "Измерение готово: ${formatBytes(result.effectiveBytesPerToken)}/токен" else null,
                    error = result.error,
                )
            }
            serverRepository.refresh(force = true)
            serverRepository.details(model.name)?.let { details ->
                _state.update { it.copy(details = it.details + (model.name to details)) }
            }
            recomputePlans()
        }
    }

    fun cancelMeasurement() {
        measureJob?.cancel()
        _state.update {
            it.copy(measuringModel = null, measurementSteps = emptyList(), message = "Измерение отменено")
        }
    }

    fun warmUp(model: OllamaModel, context: Int) {
        if (_state.value.warmingModel != null) return
        _state.update { it.copy(warmingModel = model.name, error = null) }
        viewModelScope.launch {
            val result = serverRepository.warmUp(model.name, context)
            _state.update {
                it.copy(
                    warmingModel = null,
                    message = if (result.success) {
                        "${model.shortName} загружена с ctx ${result.runningContext.takeIf { c -> c > 0 } ?: context} за ${result.loadMs} мс"
                    } else null,
                    error = if (result.success) null else result.error ?: "Не удалось загрузить модель",
                )
            }
        }
    }

    fun unload(model: OllamaModel) {
        viewModelScope.launch {
            val result = serverRepository.unload(model.name)
            _state.update {
                it.copy(
                    message = if (result.isSuccess) "${model.shortName} выгружена из памяти" else null,
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun requestDelete(model: OllamaModel?) = _state.update { it.copy(deleting = model) }

    fun confirmDelete() {
        val model = _state.value.deleting ?: return
        _state.update { it.copy(deleting = null) }
        viewModelScope.launch {
            val result = serverRepository.delete(model.name)
            _state.update {
                it.copy(
                    selected = if (it.selected?.name == model.name) null else it.selected,
                    measurement = if (it.measurement?.model == model.name) null else it.measurement,
                    message = if (result.isSuccess) "${model.shortName} удалена" else null,
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun setPullTarget(value: String) = _state.update { it.copy(pullTarget = value) }

    fun pull() {
        val raw = _state.value.pullTarget.trim()
        if (raw.isBlank() || _state.value.pulling) return
        val target = if (raw.contains(':')) raw else "$raw:latest"
        viewModelScope.launch {
            _state.update { it.copy(pulling = true, pullProgress = null, error = null) }
            val result = serverRepository.pull(target) { progress ->
                _state.update { it.copy(pullProgress = progress) }
            }
            _state.update {
                it.copy(
                    pulling = false,
                    pullTarget = if (result.isSuccess) "" else it.pullTarget,
                    pullProgress = it.pullProgress?.copy(done = result.isSuccess),
                    message = if (result.isSuccess) "Модель $target скачана" else null,
                    error = result.exceptionOrNull()?.message,
                )
            }
        }
    }

    fun startChat(model: String) {
        viewModelScope.launch {
            val settings = settingsStore.settings.value
            val chat = chatRepository.createChat(
                title = "Новый диалог",
                model = model,
                webEnabled = settings.webEnabledByDefault,
                knowledgeEnabled = settings.knowledgeEnabledByDefault,
            )
            _state.update { it.copy(openedChatId = chat.id) }
        }
    }

    fun consumeOpenedChat() = _state.update { it.copy(openedChatId = null) }

    fun setDefaultModel(model: String) {
        settingsStore.setDefaultModel(model)
        _state.update { it.copy(message = "Модель по умолчанию: $model") }
    }

    fun setAutoContext(enabled: Boolean) {
        settingsStore.setAutoContext(enabled)
        recomputePlans()
    }

    fun setCeiling(value: Int) {
        settingsStore.update { it.copy(autoContextCeiling = value) }
        recomputePlans()
    }

    fun setManualContext(value: Int) {
        settingsStore.setManualContext(value)
        recomputePlans()
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun recomputePlans() {
        val snapshot = _state.value
        val settings = snapshot.settings
        val device = DeviceInfo.read(appContext)
        val plans = HashMap<String, ContextPlan>()
        snapshot.server.models.forEach { model ->
            val details = snapshot.details[model.name] ?: serverRepository.cachedDetails(model.name)
            val plan = if (settings.autoContext) {
                autopilot.plan(model, details, settings, snapshot.server.running, device)
            } else {
                autopilot.manualPlan(model, details, settings, snapshot.server.running, device, settings.manualContext)
            }
            plans[model.name] = plan
        }
        _state.update { it.copy(plans = plans) }
    }
}
