package com.aura.assistant.ui.screens.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.data.AppSettings
import com.aura.assistant.data.ChatRepository
import com.aura.assistant.data.DeviceInfo
import com.aura.assistant.data.DeviceSnapshot
import com.aura.assistant.data.Document
import com.aura.assistant.data.KnowledgeRepository
import com.aura.assistant.data.Prompt
import com.aura.assistant.data.PromptRepository
import com.aura.assistant.data.ServerRepository
import com.aura.assistant.data.ServerState
import com.aura.assistant.data.ServerStatus
import com.aura.assistant.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val server: ServerState = ServerState(),
    val documents: List<Document> = emptyList(),
    val prompts: List<Prompt> = emptyList(),
    val device: DeviceSnapshot? = null,
    val testing: Boolean = false,
    val testResult: String? = null,
    val testOk: Boolean = false,
    val message: String? = null,
    val error: String? = null,
) {
    val customPrompts: List<Prompt> get() = prompts.filter { !it.builtIn }
}

class SettingsViewModel(
    private val appContext: Context,
    private val settingsStore: SettingsStore,
    private val serverRepository: ServerRepository,
    private val knowledgeRepository: KnowledgeRepository,
    private val promptRepository: PromptRepository,
    private val chatRepository: ChatRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        _state.update { it.copy(device = DeviceInfo.read(appContext)) }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            serverRepository.state.collect { server ->
                _state.update { it.copy(server = server) }
            }
        }
        viewModelScope.launch {
            knowledgeRepository.documents.collect { docs ->
                _state.update { it.copy(documents = docs) }
            }
        }
        viewModelScope.launch {
            promptRepository.prompts.collect { prompts ->
                _state.update { it.copy(prompts = prompts) }
            }
        }
        viewModelScope.launch {
            if (serverRepository.state.value.status == ServerStatus.IDLE) {
                serverRepository.refresh()
            }
        }
    }

    // -----------------------------------------------------------------------
    // Server
    // -----------------------------------------------------------------------

    fun setServerUrl(value: String) = settingsStore.update { it.copy(serverUrl = value) }

    fun setApiKey(value: String) = settingsStore.update { it.copy(apiKey = value) }

    fun normalizeAndTest() {
        if (_state.value.testing) return
        val raw = _state.value.settings.serverUrl.trim()
        val normalized = when {
            raw.isBlank() -> AppSettings().serverUrl
            raw.startsWith("http://") || raw.startsWith("https://") -> raw.trimEnd('/')
            else -> "http://${raw.trimEnd('/')}"
        }
        settingsStore.update { it.copy(serverUrl = normalized) }
        _state.update { it.copy(testing = true, testResult = null, error = null) }
        viewModelScope.launch {
            serverRepository.refresh(force = true)
            val server = serverRepository.state.value
            val ok = server.status == ServerStatus.ONLINE
            _state.update {
                it.copy(
                    testing = false,
                    testOk = ok,
                    testResult = if (ok) {
                        "Подключено · Ollama ${server.version ?: "?"} · ${server.models.size} моделей · ${server.running.size} в памяти"
                    } else {
                        server.error ?: "Не удалось подключиться к $normalized"
                    },
                )
            }
        }
    }

    fun refreshServer() {
        viewModelScope.launch { serverRepository.refresh(force = true) }
    }

    // -----------------------------------------------------------------------
    // Context / memory
    // -----------------------------------------------------------------------

    fun setAutoContext(enabled: Boolean) = settingsStore.setAutoContext(enabled)

    fun setCeiling(value: Int) = settingsStore.update { it.copy(autoContextCeiling = value) }

    fun setManualContext(value: Int) = settingsStore.setManualContext(value)

    fun setServerRam(value: Int) = settingsStore.update { it.copy(serverRamGb = value) }

    // -----------------------------------------------------------------------
    // Generation
    // -----------------------------------------------------------------------

    fun setTemperature(value: Float) = settingsStore.update { it.copy(temperature = value) }

    fun setTopP(value: Float) = settingsStore.update { it.copy(topP = value) }

    fun setTopK(value: Int) = settingsStore.update { it.copy(topK = value) }

    fun setRepeatPenalty(value: Float) = settingsStore.update { it.copy(repeatPenalty = value) }

    fun setNumPredict(value: Int) = settingsStore.update { it.copy(numPredict = value) }

    fun setSystemPrompt(value: String) = settingsStore.update { it.copy(systemPrompt = value) }

    fun resetGeneration() {
        settingsStore.resetGenerationDefaults()
        _state.update { it.copy(message = "Параметры генерации сброшены") }
    }

    // -----------------------------------------------------------------------
    // Behaviour / theme
    // -----------------------------------------------------------------------

    fun setThemeMode(mode: String) = settingsStore.setThemeMode(mode)

    fun setShowThinking(value: Boolean) = settingsStore.update { it.copy(showThinking = value) }

    fun setTtsAuto(value: Boolean) = settingsStore.update { it.copy(ttsAuto = value) }

    fun setAutoTitle(value: Boolean) = settingsStore.update { it.copy(autoTitle = value) }

    fun setWebDefault(value: Boolean) = settingsStore.update { it.copy(webEnabledByDefault = value) }

    fun setKnowledgeDefault(value: Boolean) = settingsStore.update { it.copy(knowledgeEnabledByDefault = value) }

    fun setKnowledgeTopK(value: Int) = settingsStore.update { it.copy(knowledgeTopK = value.coerceIn(1, 10)) }

    fun setWebProvider(provider: String) = settingsStore.update { it.copy(webProvider = provider) }

    fun setWebResults(value: Int) = settingsStore.update { it.copy(webResults = value.coerceIn(1, 10)) }

    fun setDeepWeb(value: Boolean) = settingsStore.update { it.copy(deepWeb = value) }

    fun setSearxUrl(value: String) = settingsStore.update { it.copy(searxUrl = value) }

    fun setDefaultModel(model: String) {
        settingsStore.setDefaultModel(model)
        _state.update { it.copy(message = "Модель по умолчанию: $model") }
    }

    // -----------------------------------------------------------------------
    // Knowledge base
    // -----------------------------------------------------------------------

    fun addDocument(title: String, content: String) {
        if (content.isBlank()) {
            _state.update { it.copy(error = "Документ пустой") }
            return
        }
        viewModelScope.launch {
            knowledgeRepository.addDocument(title, content)
            _state.update { it.copy(message = "Документ добавлен в базу знаний") }
        }
    }

    fun deleteDocument(id: Long) {
        viewModelScope.launch {
            knowledgeRepository.deleteDocument(id)
            _state.update { it.copy(message = "Документ удалён") }
        }
    }

    fun clearKnowledge() {
        viewModelScope.launch {
            knowledgeRepository.clear()
            _state.update { it.copy(message = "База знаний очищена") }
        }
    }

    // -----------------------------------------------------------------------
    // Custom prompts
    // -----------------------------------------------------------------------

    fun addPrompt(title: String, body: String, emoji: String) {
        if (title.isBlank() || body.isBlank()) {
            _state.update { it.copy(error = "Заполните название и текст промпта") }
            return
        }
        viewModelScope.launch {
            promptRepository.addCustom(title, body, emoji)
            _state.update { it.copy(message = "Промпт сохранён") }
        }
    }

    fun deletePrompt(id: Long) {
        viewModelScope.launch {
            promptRepository.deleteCustom(id)
            _state.update { it.copy(message = "Промпт удалён") }
        }
    }

    // -----------------------------------------------------------------------
    // Data
    // -----------------------------------------------------------------------

    fun clearChats() {
        viewModelScope.launch {
            chatRepository.clearAllChats()
            _state.update { it.copy(message = "Все диалоги удалены") }
        }
    }

    fun resetSettings() {
        settingsStore.resetAll()
        _state.update { it.copy(message = "Настройки сброшены к значениям по умолчанию") }
    }

    fun resetArena() {
        settingsStore.resetArena()
        _state.update { it.copy(message = "Рейтинги арены сброшены") }
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun dismissTestResult() = _state.update { it.copy(testResult = null) }
}
