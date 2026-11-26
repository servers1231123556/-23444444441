package com.aura.assistant.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class OllamaException(message: String) : IOException(message)

class OllamaClient(private val settings: SettingsStore) {

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val baseClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val callClient = baseClient.newBuilder()
        .readTimeout(180, TimeUnit.SECONDS)
        .build()

    private val warmUpClient = baseClient.newBuilder()
        .readTimeout(360, TimeUnit.SECONDS)
        .build()

    fun currentConfig(): ServerConfig {
        val s = settings.settings.value
        return ServerConfig(s.serverUrl, s.apiKey)
    }

    // -----------------------------------------------------------------------
    // Basic endpoints
    // -----------------------------------------------------------------------

    suspend fun version(config: ServerConfig = currentConfig()): String = withContext(Dispatchers.IO) {
        try {
            val request = request(config, "/api/version").get().build()
            callClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, body)
                JSONObject(body).optString("version", "unknown")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    suspend fun tags(config: ServerConfig = currentConfig()): List<OllamaModel> = withContext(Dispatchers.IO) {
        try {
            val request = request(config, "/api/tags").get().build()
            callClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, body)
                val root = JSONObject(body)
                val arr = root.optJSONArray("models") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                    val details = obj.optJSONObject("details") ?: JSONObject()
                    val caps = obj.optJSONArray("capabilities")
                    OllamaModel(
                        name = obj.optString("name"),
                        sizeBytes = obj.optLong("size"),
                        modifiedAt = obj.optString("modified_at").ifBlank { null },
                        parameterSize = details.optString("parameter_size").ifBlank { null },
                        quantization = details.optString("quantization_level").ifBlank { null },
                        contextLength = details.optInt("context_length", 0).takeIf { it > 0 },
                        family = details.optString("family").ifBlank { null },
                        capabilities = if (caps != null) {
                            (0 until caps.length()).map { caps.optString(it) }
                        } else emptyList(),
                    )
                }.filter { it.name.isNotBlank() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    suspend fun running(config: ServerConfig = currentConfig()): List<RunningModel> = withContext(Dispatchers.IO) {
        try {
            val request = request(config, "/api/ps").get().build()
            callClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, body)
                val root = JSONObject(body)
                val arr = root.optJSONArray("models") ?: JSONArray()
                (0 until arr.length()).mapNotNull { i ->
                    val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                    RunningModel(
                        name = obj.optString("name"),
                        sizeBytes = obj.optLong("size"),
                        sizeVramBytes = obj.optLong("size_vram"),
                        contextLength = obj.optInt("context_length", 0),
                        expiresAt = obj.optString("expires_at").ifBlank { null },
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    suspend fun show(model: String, config: ServerConfig = currentConfig()): ModelDetails = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("model", model).toString().toRequestBody(jsonMedia)
            val request = request(config, "/api/show").post(body).build()
            callClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, raw)
                val root = JSONObject(raw)
                val info = root.optJSONObject("model_info") ?: JSONObject()
                val caps = root.optJSONArray("capabilities")
                ModelDetails(
                    contextLength = info.findBySuffix(".context_length")?.asIntOrNull(),
                    blockCount = info.findBySuffix(".block_count")?.asIntOrNull(),
                    headCount = info.findBySuffix(".attention.head_count")?.asIntOrNull(),
                    headCountKv = info.findBySuffix(".attention.head_count_kv")?.asIntOrNull(),
                    keyLength = info.findBySuffix(".attention.key_length")?.asIntOrNull(),
                    valueLength = info.findBySuffix(".attention.value_length")?.asIntOrNull(),
                    embeddingLength = info.findBySuffix(".embedding_length")?.asIntOrNull(),
                    sharedKvLayers = info.findBySuffix(".attention.shared_kv_layers")?.asIntOrNull(),
                    fullAttentionLayers = info.fullAttentionLayers(),
                    parameterCount = info.findBySuffix("parameter_count")?.asLongOrNull(),
                    capabilities = if (caps != null) {
                        (0 until caps.length()).map { caps.optString(it) }
                    } else emptyList(),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    // -----------------------------------------------------------------------
    // Chat
    // -----------------------------------------------------------------------

    fun chatStream(
        model: String,
        messages: List<ApiMessage>,
        options: ChatOptions,
        think: Boolean = false,
        keepAlive: String = "30m",
        config: ServerConfig = currentConfig(),
    ): Flow<ChatChunk> = flow {
        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messages.toJson())
            put("stream", true)
            put("options", options.toJson())
            put("keep_alive", keepAlive)
            if (think) put("think", true)
        }
        val request = request(config, "/api/chat")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        val call = baseClient.newCall(request)
        val job = currentCoroutineContext().job
        val cancellation = job.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw httpError(response.code, response.body?.string().orEmpty())
                }
                val source = response.body?.source() ?: throw OllamaException("Пустой ответ сервера")
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (line.isBlank()) continue
                    val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    if (obj.has("error")) {
                        throw OllamaException(obj.optString("error"))
                    }
                    val message = obj.optJSONObject("message")
                    val content = message?.optString("content").orEmpty()
                    val thinking = message?.optString("thinking").orEmpty()
                        .ifBlank { obj.optString("thinking") }
                    val done = obj.optBoolean("done")
                    if (content.isNotEmpty() || thinking.isNotEmpty() || done) {
                        emit(
                            ChatChunk(
                                content = content,
                                thinking = thinking,
                                done = done,
                                doneReason = obj.optString("done_reason").ifBlank { null },
                                evalCount = obj.optInt("eval_count"),
                                promptEvalCount = obj.optInt("prompt_eval_count"),
                                totalDurationNs = obj.optLong("total_duration"),
                                evalDurationNs = obj.optLong("eval_duration"),
                            )
                        )
                    }
                    if (done) break
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        } finally {
            cancellation.dispose()
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun chatOnce(
        model: String,
        messages: List<ApiMessage>,
        options: ChatOptions,
        think: Boolean = false,
        config: ServerConfig = currentConfig(),
    ): ChatChunk = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("model", model)
                put("messages", messages.toJson())
                put("stream", false)
                put("options", options.toJson())
                put("keep_alive", "30m")
                if (think) put("think", true)
            }
            val request = request(config, "/api/chat")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            callClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, raw)
                val obj = JSONObject(raw)
                if (obj.has("error")) throw OllamaException(obj.optString("error"))
                val message = obj.optJSONObject("message")
                ChatChunk(
                    content = message?.optString("content").orEmpty(),
                    thinking = message?.optString("thinking").orEmpty(),
                    done = true,
                    doneReason = obj.optString("done_reason").ifBlank { null },
                    evalCount = obj.optInt("eval_count"),
                    promptEvalCount = obj.optInt("prompt_eval_count"),
                    totalDurationNs = obj.optLong("total_duration"),
                    evalDurationNs = obj.optLong("eval_duration"),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    // -----------------------------------------------------------------------
    // Model management
    // -----------------------------------------------------------------------

    suspend fun warmUp(
        model: String,
        numCtx: Int,
        config: ServerConfig = currentConfig(),
    ): WarmUpResult = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("model", model)
                put("prompt", " ")
                put("stream", false)
                put("keep_alive", "30m")
                put("options", JSONObject().apply {
                    put("num_ctx", numCtx)
                    put("num_predict", 1)
                    put("temperature", 0.0)
                })
            }
            val request = request(config, "/api/generate")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            val result = warmUpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, raw)
                val obj = JSONObject(raw)
                if (obj.has("error")) throw OllamaException(obj.optString("error"))
                Pair(obj.optLong("load_duration") / 1_000_000, obj.optLong("total_duration") / 1_000_000)
            }
            val running = runCatching { running(config) }.getOrDefault(emptyList())
            val context = running.firstOrNull { it.name == model }?.contextLength ?: 0
            WarmUpResult(
                success = true,
                loadMs = result.first,
                totalMs = result.second,
                runningContext = context,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WarmUpResult(success = false, error = friendly(e).message)
        }
    }

    fun pull(model: String, config: ServerConfig = currentConfig()): Flow<PullProgress> = flow {
        val payload = JSONObject().apply {
            put("model", model)
            put("stream", true)
        }
        val request = request(config, "/api/pull")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        val call = baseClient.newCall(request)
        val job = currentCoroutineContext().job
        val cancellation = job.invokeOnCompletion { call.cancel() }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw httpError(response.code, response.body?.string().orEmpty())
                }
                val source = response.body?.source() ?: throw OllamaException("Пустой ответ сервера")
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = source.readUtf8Line() ?: break
                    if (line.isBlank()) continue
                    val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    val error = obj.optString("error").ifBlank { null }
                    val status = obj.optString("status")
                    val done = status == "success" || obj.optBoolean("done")
                    emit(
                        PullProgress(
                            status = status,
                            total = obj.optLong("total"),
                            completed = obj.optLong("completed"),
                            error = error,
                            done = done,
                        )
                    )
                    if (error != null || done) break
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        } finally {
            cancellation.dispose()
            call.cancel()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun delete(model: String, config: ServerConfig = currentConfig()) = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().put("model", model).toString().toRequestBody(jsonMedia)
            val request = request(config, "/api/delete").delete(payload).build()
            callClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, raw)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    suspend fun unload(model: String, config: ServerConfig = currentConfig()) = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("model", model)
                put("prompt", "")
                put("stream", false)
                put("keep_alive", 0)
                put("options", JSONObject().put("num_predict", 1))
            }
            val request = request(config, "/api/generate")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            callClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw httpError(response.code, raw)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw friendly(e)
        }
    }

    // -----------------------------------------------------------------------
    // Helpers
    // -----------------------------------------------------------------------

    private fun request(config: ServerConfig, path: String): Request.Builder {
        val base = config.baseUrl.trimEnd('/')
        val builder = Request.Builder()
            .url("$base$path")
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", "Aura-Android/1.0")
        if (config.apiKey.isNotBlank()) {
            builder.header("Authorization", "Bearer ${config.apiKey}")
        }
        return builder
    }

    private fun httpError(code: Int, body: String): OllamaException {
        val clean = body.oneLinePreview(500)
        return when (code) {
            401, 403 -> OllamaException("Сервер отклонил запрос ($code). Проверьте API-ключ.")
            404 -> OllamaException("Модель не найдена на сервере. Выберите другую модель или скачайте её.")
            in 500..599 -> OllamaException("Ollama вернул ошибку $code: $clean")
            else -> OllamaException("Ошибка сервера $code: $clean")
        }
    }

    private fun friendly(e: Exception): OllamaException {
        if (e is OllamaException) return e
        val message = when (e) {
            is UnknownHostException -> "Адрес сервера не найден. Проверьте URL в настройках."
            is ConnectException -> "Не удалось подключиться к Ollama. Проверьте Wi-Fi и адрес сервера."
            is SocketTimeoutException -> "Сервер не ответил вовремя. Модель могла загружаться слишком долго."
            else -> e.message ?: "Неизвестная сетевая ошибка"
        }
        return OllamaException(message)
    }

    private fun JSONObject.findBySuffix(suffix: String): Any? {
        val iterator = keys()
        while (iterator.hasNext()) {
            val key = iterator.next()
            if (key.endsWith(suffix)) return opt(key)
        }
        return null
    }

    /**
     * Hybrid models (Qwen3.5, Nemotron, etc.) expose recurrent_layers as a boolean array.
     * Only layers with `false` keep a real KV-cache, which makes the naive
     * block_count × heads × dims estimate several times too pessimistic.
     */
    private fun JSONObject.fullAttentionLayers(): Int? {
        val recurrent = findBySuffix(".attention.recurrent_layers")
        if (recurrent is JSONArray) {
            var full = 0
            for (index in 0 until recurrent.length()) {
                if (!recurrent.optBoolean(index)) full++
            }
            if (full > 0) return full
        }
        val blocks = findBySuffix(".block_count")?.asIntOrNull() ?: return null
        val interval = findBySuffix(".full_attention_interval")?.asIntOrNull()
        if (interval != null && interval > 0) return (blocks / interval).coerceAtLeast(1)
        return null
    }

    private fun Any?.asIntOrNull(): Int? = when (this) {
        is Number -> toInt()
        is String -> toIntOrNull()
        is JSONArray -> (0 until length()).mapNotNull { optInt(it, -1).takeIf { v -> v >= 0 } }.maxOrNull()
        else -> null
    }

    private fun Any?.asLongOrNull(): Long? = when (this) {
        is Number -> toLong()
        is String -> toLongOrNull()
        else -> null
    }

    private fun List<ApiMessage>.toJson(): JSONArray {
        val arr = JSONArray()
        forEach { message ->
            arr.put(JSONObject().apply {
                put("role", message.role)
                put("content", message.content)
                if (message.images.isNotEmpty()) {
                    val images = JSONArray()
                    message.images.forEach { images.put(it) }
                    put("images", images)
                }
            })
        }
        return arr
    }

    private fun ChatOptions.toJson(): JSONObject = JSONObject().apply {
        put("num_ctx", numCtx)
        put("temperature", temperature.toDouble())
        put("top_p", topP.toDouble())
        put("top_k", topK)
        put("repeat_penalty", repeatPenalty.toDouble())
        if (numPredict > 0) put("num_predict", numPredict)
    }
}
