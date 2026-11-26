package com.aura.assistant.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class ServerRepository(private val client: OllamaClient) {

    private val _state = MutableStateFlow(ServerState())
    val state: StateFlow<ServerState> = _state.asStateFlow()

    private val detailsCache = ConcurrentHashMap<String, ModelDetails>()
    private val refreshMutex = Mutex()

    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && _state.value.status == ServerStatus.LOADING) return@withContext
        refreshMutex.withLock {
            val previous = _state.value
            _state.value = previous.copy(status = ServerStatus.LOADING, error = null)
            try {
                val config = client.currentConfig()
                coroutineScope {
                    val versionDeferred = async { client.version(config) }
                    val modelsDeferred = async { client.tags(config) }
                    val runningDeferred = async { client.running(config) }
                    val version = versionDeferred.await()
                    val models = modelsDeferred.await()
                    val running = runningDeferred.await()
                    _state.value = ServerState(
                        status = ServerStatus.ONLINE,
                        version = version,
                        models = models,
                        running = running,
                        details = detailsCache.toMap(),
                        error = null,
                        lastUpdated = System.currentTimeMillis(),
                    )
                }
            } catch (e: Exception) {
                _state.value = previous.copy(
                    status = ServerStatus.OFFLINE,
                    error = e.message ?: "Не удалось подключиться к серверу",
                    lastUpdated = System.currentTimeMillis(),
                )
            }
        }
    }

    suspend fun details(model: String, force: Boolean = false): ModelDetails? {
        if (!force) {
            detailsCache[model]?.let { return it }
            _state.value.details[model]?.let { return it }
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                client.show(model).also { fetched ->
                    detailsCache[model] = fetched
                    _state.value = _state.value.copy(details = detailsCache.toMap())
                }
            }.getOrNull()
        }
    }

    fun cachedDetails(model: String): ModelDetails? = detailsCache[model] ?: _state.value.details[model]

    suspend fun warmUp(model: String, numCtx: Int): WarmUpResult {
        val result = client.warmUp(model, numCtx)
        if (result.success) refresh(force = true)
        return result
    }

    suspend fun unload(model: String): Result<Unit> = runCatching {
        client.unload(model)
        refresh(force = true)
    }

    suspend fun pull(model: String, onProgress: (PullProgress) -> Unit): Result<Unit> = runCatching {
        client.pull(model).collect { progress ->
            onProgress(progress)
            progress.error?.let { throw OllamaException(it) }
        }
        refresh(force = true)
    }

    suspend fun delete(model: String): Result<Unit> = runCatching {
        client.delete(model)
        detailsCache.remove(model)
        refresh(force = true)
    }

    fun modelsByCapability(capability: String): List<OllamaModel> =
        _state.value.models.filter { it.capabilities.contains(capability) }

    fun findModel(name: String): OllamaModel? = _state.value.models.firstOrNull { it.name == name }

    fun runningModel(name: String): RunningModel? = _state.value.running.firstOrNull { it.name == name }
}
