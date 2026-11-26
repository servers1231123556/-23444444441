package com.aura.assistant.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Server
// ---------------------------------------------------------------------------

enum class ServerStatus { IDLE, LOADING, ONLINE, OFFLINE }

data class ServerConfig(
    val baseUrl: String,
    val apiKey: String = "",
)

data class ServerState(
    val status: ServerStatus = ServerStatus.IDLE,
    val version: String? = null,
    val models: List<OllamaModel> = emptyList(),
    val running: List<RunningModel> = emptyList(),
    val details: Map<String, ModelDetails> = emptyMap(),
    val error: String? = null,
    val lastUpdated: Long = 0L,
) {
    val isOnline: Boolean get() = status == ServerStatus.ONLINE
    val loadedBytes: Long
        get() = running.sumOf { if (it.sizeVramBytes > 0) it.sizeVramBytes else it.sizeBytes }
    val loadedLabel: String get() = formatBytes(loadedBytes)
}

data class OllamaModel(
    val name: String,
    val sizeBytes: Long = 0L,
    val modifiedAt: String? = null,
    val parameterSize: String? = null,
    val quantization: String? = null,
    val contextLength: Int? = null,
    val family: String? = null,
    val capabilities: List<String> = emptyList(),
) {
    val shortName: String
        get() = name.substringBefore(':').substringAfterLast('/').ifBlank { name }
    val sizeLabel: String get() = formatBytes(sizeBytes)
    val contextLabel: String get() = contextLength?.let { formatContext(it) } ?: "—"
    val supportsVision: Boolean get() = capabilities.contains("vision")
    val supportsThinking: Boolean get() = capabilities.contains("thinking")
    val supportsTools: Boolean get() = capabilities.contains("tools")
    val supportsEmbedding: Boolean get() = capabilities.contains("embedding")

    val tagsLabel: String
        get() = buildList {
            if (supportsVision) add("vision")
            if (supportsThinking) add("thinking")
            if (supportsTools) add("tools")
        }.joinToString(" · ")
}

data class RunningModel(
    val name: String,
    val sizeBytes: Long = 0L,
    val sizeVramBytes: Long = 0L,
    val contextLength: Int = 0,
    val expiresAt: String? = null,
) {
    val contextLabel: String get() = if (contextLength > 0) formatContext(contextLength) else "—"
    val sizeLabel: String get() = formatBytes(if (sizeVramBytes > 0) sizeVramBytes else sizeBytes)
}

data class ModelDetails(
    val contextLength: Int? = null,
    val blockCount: Int? = null,
    val headCount: Int? = null,
    val headCountKv: Int? = null,
    val keyLength: Int? = null,
    val valueLength: Int? = null,
    val embeddingLength: Int? = null,
    val sharedKvLayers: Int? = null,
    /** Layers that really keep a KV-cache. Hybrid models (Qwen3.5, Nemotron) use SSM layers too. */
    val fullAttentionLayers: Int? = null,
    val parameterCount: Long? = null,
    val capabilities: List<String> = emptyList(),
) {
    /**
     * Bytes of KV cache per token in f16: layers × kv_heads × (key_dim + value_dim) × 2 bytes.
     * Shared-KV architectures (Gemma 3n, etc.) reuse cache in the upper layers, while
     * hybrid attention models only allocate KV for full-attention layers.
     */
    val kvBytesPerToken: Long?
        get() {
            val blocks = blockCount ?: return null
            val kvHeads = headCountKv ?: headCount ?: return null
            val key = keyLength ?: embeddingLength ?: return null
            val value = valueLength ?: key
            val layers = fullAttentionLayers
                ?: (blocks - (sharedKvLayers ?: 0)).coerceAtLeast(1)
            return layers.toLong() * kvHeads.toLong() * (key.toLong() + value.toLong()) * 2L
        }

    val attentionLabel: String
        get() = when {
            fullAttentionLayers != null && blockCount != null ->
                "$fullAttentionLayers/$blockCount слоёв с KV"
            blockCount != null -> "$blockCount слоёв"
            else -> "архитектура неизвестна"
        }

    val architectureLabel: String
        get() = buildList {
            add(attentionLabel)
            (headCountKv ?: headCount)?.let { add("$it KV-голов") }
            (keyLength ?: embeddingLength)?.let { add("dim $it") }
        }.joinToString(" · ")
}

/**
 * Result of a real measurement performed by [ContextLab]: the model is loaded twice with
 * different num_ctx values and the growth of /api/ps size is used as the empirical KV cost.
 */
data class ContextFit(
    val context: Int,
    val kvBytes: Long,
    val totalBytes: Long,
    val fits: Boolean,
    val safe: Boolean,
) {
    val contextLabel: String get() = formatContext(context)
}

data class ContextMeasurement(
    val model: String,
    val serverRamBytes: Long,
    val modelBytes: Long,
    val overheadBytes: Long,
    val otherLoadedBytes: Long,
    val baselineContext: Int,
    val baselineBytes: Long,
    val probeContext: Int,
    val probeBytes: Long,
    val measuredBytesPerToken: Long?,
    val theoreticalBytesPerToken: Long?,
    val effectiveBytesPerToken: Long,
    val maxContext: Int,
    val recommendedContext: Int,
    val fits: List<ContextFit>,
    val finalContext: Int = 0,
    val finalBytes: Long = 0,
    val error: String? = null,
) {
    val sourceLabel: String
        get() = when {
            measuredBytesPerToken != null -> "измерено на сервере"
            theoreticalBytesPerToken != null -> "расчёт по архитектуре"
            else -> "консервативная оценка"
        }

    val recommendedFits: Boolean
        get() = fits.firstOrNull { it.context == recommendedContext }?.fits ?: false

    val recommendedSafe: Boolean
        get() = fits.firstOrNull { it.context == recommendedContext }?.safe ?: false
}

data class ContextPlan(
    val model: String,
    val recommendedContext: Int,
    val maxContext: Int,
    val ceiling: Int,
    val modelMb: Double,
    val overheadMb: Double,
    val otherLoadedMb: Double,
    val availableMb: Double,
    val kvMbPerToken: Double,
    val estimatedKvMb: Double,
    val serverRamGb: Int,
    val deviceRamMb: Long,
    val deviceAvailableMb: Long,
    val safeByRam: Int,
    val reason: String,
    val reliable: Boolean,
    val kvSource: String = "оценка",
) {
    val estimatedTotalMb: Double get() = modelMb + estimatedKvMb + otherLoadedMb + overheadMb
    val contextLabel: String get() = formatContext(recommendedContext)
    val historyCharBudget: Int get() = (recommendedContext * 2.4 * 0.78).toInt()
    val fitsSafely: Boolean get() = estimatedTotalMb < serverRamGb * 1024.0
}

// ---------------------------------------------------------------------------
// Chats
// ---------------------------------------------------------------------------

data class Chat(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val model: String,
    val systemPrompt: String? = null,
    val webEnabled: Boolean = false,
    val knowledgeEnabled: Boolean = false,
    val forkedFrom: Long? = null,
    val lastPreview: String = "",
) {
    val preview: String get() = lastPreview.ifBlank { "Нет сообщений" }
    val isFork: Boolean get() = forkedFrom != null
}

data class Message(
    val id: Long,
    val chatId: Long,
    val role: String,
    val content: String,
    val thinking: String? = null,
    val createdAt: Long,
    val model: String? = null,
    val images: List<String> = emptyList(),
    val sources: List<WebSource> = emptyList(),
    val stats: MessageStats? = null,
    val error: String? = null,
) {
    val isUser: Boolean get() = role == "user"
    val isAssistant: Boolean get() = role == "assistant"
}

data class MessageStats(
    val evalCount: Int = 0,
    val promptEvalCount: Int = 0,
    val tokensPerSecond: Double = 0.0,
    val totalMs: Long = 0L,
    val context: Int = 0,
    val model: String? = null,
    val stopped: Boolean = false,
) {
    fun toJson(): String = JSONObject().apply {
        put("evalCount", evalCount)
        put("promptEvalCount", promptEvalCount)
        put("tokensPerSecond", tokensPerSecond)
        put("totalMs", totalMs)
        put("context", context)
        put("model", model)
        put("stopped", stopped)
    }.toString()

    companion object {
        fun fromJson(raw: String?): MessageStats? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                MessageStats(
                    evalCount = obj.optInt("evalCount"),
                    promptEvalCount = obj.optInt("promptEvalCount"),
                    tokensPerSecond = obj.optDouble("tokensPerSecond"),
                    totalMs = obj.optLong("totalMs"),
                    context = obj.optInt("context"),
                    model = obj.optString("model").ifBlank { null },
                    stopped = obj.optBoolean("stopped"),
                )
            }.getOrNull()
        }
    }
}

data class WebSource(
    val title: String,
    val url: String,
    val snippet: String = "",
    val provider: String = "",
    val content: String? = null,
) {
    val domain: String
        get() = runCatching {
            URI(url).host.orEmpty().removePrefix("www.")
        }.getOrDefault("")

    fun toJson(): JSONObject = JSONObject().apply {
        put("title", title)
        put("url", url)
        put("snippet", snippet)
        put("provider", provider)
        put("content", content)
    }

    companion object {
        fun listToJson(sources: List<WebSource>): String {
            val arr = JSONArray()
            sources.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(raw: String?): List<WebSource> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { index ->
                    val obj = arr.optJSONObject(index) ?: return@mapNotNull null
                    val title = obj.optString("title")
                    val url = obj.optString("url")
                    if (title.isBlank() && url.isBlank()) null
                    else WebSource(
                        title = title,
                        url = url,
                        snippet = obj.optString("snippet"),
                        provider = obj.optString("provider"),
                        content = obj.optString("content").ifBlank { null },
                    )
                }
            }.getOrDefault(emptyList())
        }
    }
}

// ---------------------------------------------------------------------------
// Knowledge / prompts
// ---------------------------------------------------------------------------

data class Document(
    val id: Long,
    val title: String,
    val content: String,
    val source: String = "",
    val createdAt: Long,
) {
    val sizeLabel: String get() = formatBytes(content.length.toLong())
    val chunks: Int get() = (content.length / 900.0).roundToInt().coerceAtLeast(1)
}

data class KnowledgeHit(
    val documentId: Long,
    val title: String,
    val text: String,
    val score: Double,
)

data class Prompt(
    val id: Long,
    val title: String,
    val body: String,
    val emoji: String = "✦",
    val category: String = "Общее",
    val builtIn: Boolean = false,
)

// ---------------------------------------------------------------------------
// Ollama wire types
// ---------------------------------------------------------------------------

data class ApiMessage(
    val role: String,
    val content: String,
    val images: List<String> = emptyList(),
)

data class ChatOptions(
    val numCtx: Int = 4096,
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f,
    val numPredict: Int = 2048,
)

data class ChatChunk(
    val content: String = "",
    val thinking: String = "",
    val done: Boolean = false,
    val doneReason: String? = null,
    val evalCount: Int = 0,
    val promptEvalCount: Int = 0,
    val totalDurationNs: Long = 0L,
    val evalDurationNs: Long = 0L,
) {
    val tokensPerSecond: Double
        get() = if (evalCount > 0 && evalDurationNs > 0) {
            evalCount / (evalDurationNs / 1_000_000_000.0)
        } else 0.0
}

data class PullProgress(
    val status: String,
    val total: Long = 0L,
    val completed: Long = 0L,
    val error: String? = null,
    val done: Boolean = false,
) {
    val fraction: Float
        get() = if (total > 0) (completed.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
    val label: String
        get() = when {
            total > 0 -> "${formatBytes(completed)} / ${formatBytes(total)}"
            status.isNotBlank() -> status
            else -> "…"
        }
}

data class WarmUpResult(
    val success: Boolean,
    val loadMs: Long = 0L,
    val totalMs: Long = 0L,
    val runningContext: Int = 0,
    val error: String? = null,
)

data class WebResearch(
    val sources: List<WebSource> = emptyList(),
    val context: String = "",
    val error: String? = null,
)

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

data class AppSettings(
    val serverUrl: String = "http://192.168.0.82:11434",
    val apiKey: String = "",
    val defaultModel: String = "qwen3.5:4b",
    val autoContext: Boolean = true,
    val autoContextCeiling: Int = 32768,
    val manualContext: Int = 8192,
    val serverRamGb: Int = 16,
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f,
    val numPredict: Int = 2048,
    val systemPrompt: String = DEFAULT_SYSTEM_PROMPT,
    val showThinking: Boolean = true,
    val ttsAuto: Boolean = false,
    val autoTitle: Boolean = true,
    val webEnabledByDefault: Boolean = false,
    val knowledgeEnabledByDefault: Boolean = false,
    val knowledgeTopK: Int = 4,
    val webProvider: String = "bing",
    val webResults: Int = 5,
    val deepWeb: Boolean = true,
    val searxUrl: String = "",
    val themeMode: String = "system",
) {
    val serverHost: String
        get() = serverUrl.removePrefix("http://").removePrefix("https://").trimEnd('/')

    companion object {
        const val DEFAULT_SYSTEM_PROMPT =
            "Ты Aura — умный, дружелюбный и точный ассистент. Отвечай на языке пользователя, " +
                "структурируй сложные ответы, используй Markdown, код — в блоках с указанием языка. " +
                "Если не знаешь ответа, честно скажи об этом. Не выдумывай факты."

        val CONTEXT_CEILINGS = listOf(4096, 8192, 16384, 32768, 65536, 131072)
        val RAM_OPTIONS = listOf(8, 12, 16, 24, 32, 48, 64, 96, 128)
        val WEB_PROVIDERS = listOf("bing" to "Bing", "searx" to "SearXNG")
    }
}

// ---------------------------------------------------------------------------
// Formatting helpers
// ---------------------------------------------------------------------------

fun formatContext(tokens: Int): String = when {
    tokens <= 0 -> "—"
    tokens % 1024 == 0 -> "${tokens / 1024}K"
    else -> String.format(Locale.US, "%.1fK", tokens / 1024.0)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "—"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.1f ГБ", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.0f МБ", mb)
        else -> String.format(Locale.US, "%.0f КБ", kb)
    }
}

fun String.oneLinePreview(max: Int = 120): String =
    replace(Regex("\\s+"), " ").trim().take(max)

fun String.asChatTitle(max: Int = 60): String {
    val clean = replace(Regex("[\\r\\n]+"), " ").trim()
    if (clean.isBlank()) return "Новый диалог"
    val sentence = clean.substringBefore('.').substringBefore('?').substringBefore('!').trim()
    val base = sentence.ifBlank { clean }
    return if (base.length <= max) base else base.take(max).trimEnd() + "…"
}

fun relativeTime(timestamp: Long): String {
    if (timestamp <= 0) return ""
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff < TimeUnit.MINUTES.toMillis(1) -> "только что"
        diff < TimeUnit.HOURS.toMillis(1) -> "${diff / TimeUnit.MINUTES.toMillis(1)} мин назад"
        diff < TimeUnit.DAYS.toMillis(1) -> "${diff / TimeUnit.HOURS.toMillis(1)} ч назад"
        diff < TimeUnit.DAYS.toMillis(2) -> "вчера"
        diff < TimeUnit.DAYS.toMillis(7) -> "${diff / TimeUnit.DAYS.toMillis(1)} дн назад"
        else -> SimpleDateFormat("d MMM", Locale("ru")).format(Date(timestamp))
    }
}
