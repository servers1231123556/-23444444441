package com.aura.assistant.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.assistant.data.AppSettings
import com.aura.assistant.data.Chat
import com.aura.assistant.data.ChatRepository
import com.aura.assistant.data.ServerRepository
import com.aura.assistant.data.ServerState
import com.aura.assistant.data.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ChatFilter { ALL, PINNED, ARCHIVED }

data class CreatedChat(val id: Long, val prompt: String?)

data class HomeUiState(
    val chats: List<Chat> = emptyList(),
    val server: ServerState = ServerState(),
    val settings: AppSettings = AppSettings(),
    val query: String = "",
    val filter: ChatFilter = ChatFilter.ALL,
    val refreshing: Boolean = false,
    val createdChat: CreatedChat? = null,
    val error: String? = null,
) {
    val filteredChats: List<Chat>
        get() {
            val base = chats.filter {
                when (filter) {
                    ChatFilter.ALL -> !it.archived
                    ChatFilter.PINNED -> it.pinned && !it.archived
                    ChatFilter.ARCHIVED -> it.archived
                }
            }
            if (query.isBlank()) return base
            return base.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.preview.contains(query, ignoreCase = true) ||
                    it.model.contains(query, ignoreCase = true)
            }
        }
}

class HomeViewModel(
    private val chatRepository: ChatRepository,
    private val serverRepository: ServerRepository,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            chatRepository.chats.collect { chats ->
                _state.value = _state.value.copy(chats = chats)
            }
        }
        viewModelScope.launch {
            serverRepository.state.collect { server ->
                _state.value = _state.value.copy(server = server)
            }
        }
        viewModelScope.launch {
            settingsStore.settings.collect { settings ->
                _state.value = _state.value.copy(settings = settings)
            }
        }
        viewModelScope.launch {
            chatRepository.refreshChats()
            if (serverRepository.state.value.status == com.aura.assistant.data.ServerStatus.IDLE) {
                refresh()
            }
        }
    }

    fun refresh() {
        if (_state.value.refreshing) return
        _state.value = _state.value.copy(refreshing = true)
        viewModelScope.launch {
            serverRepository.refresh(force = true)
            chatRepository.refreshChats()
            _state.value = _state.value.copy(
                refreshing = false,
                error = serverRepository.state.value.error,
            )
        }
    }

    fun onQueryChange(query: String) {
        _state.value = _state.value.copy(query = query)
    }

    fun onFilterChange(filter: ChatFilter) {
        _state.value = _state.value.copy(filter = filter)
    }

    fun newChat(prompt: String? = null) {
        viewModelScope.launch {
            val current = _state.value
            val available = current.server.models
            val configured = current.settings.defaultModel
            val model = available.firstOrNull { it.name == configured }?.name
                ?: available.firstOrNull()?.name
                ?: configured
            val chat = chatRepository.createChat(
                title = if (prompt.isNullOrBlank()) "Новый диалог" else prompt.take(52),
                model = model,
                systemPrompt = null,
                webEnabled = current.settings.webEnabledByDefault,
                knowledgeEnabled = current.settings.knowledgeEnabledByDefault,
            )
            _state.value = _state.value.copy(createdChat = CreatedChat(chat.id, prompt))
        }
    }

    fun consumeCreatedChat() {
        _state.value = _state.value.copy(createdChat = null)
    }

    fun renameChat(id: Long, title: String) {
        viewModelScope.launch { chatRepository.renameChat(id, title) }
    }

    fun togglePin(chat: Chat) {
        viewModelScope.launch { chatRepository.setPinned(chat.id, !chat.pinned) }
    }

    fun toggleArchive(chat: Chat) {
        viewModelScope.launch { chatRepository.setArchived(chat.id, !chat.archived) }
    }

    fun deleteChat(chat: Chat) {
        viewModelScope.launch { chatRepository.deleteChat(chat.id) }
    }

    fun dismissError() {
        _state.value = _state.value.copy(error = null)
    }

    fun setDefaultModel(model: String) {
        settingsStore.setDefaultModel(model)
    }
}
