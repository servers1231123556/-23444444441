package com.aura.assistant.data

import android.content.ContentValues
import android.database.Cursor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

class KnowledgeRepository(private val database: AuraDatabase) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val _documents = MutableStateFlow<List<Document>>(emptyList())
    val documents: StateFlow<List<Document>> = _documents.asStateFlow()

    init {
        scope.launch { refresh() }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _documents.value = database.readableDatabase.query(
                "documents", null, null, null, null, null, "created_at DESC"
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(cursor.toDocument())
                }
            }
        }
    }

    suspend fun addDocument(title: String, content: String, source: String = ""): Document? =
        withContext(Dispatchers.IO) {
            synchronized(lock) {
                val clean = content.trim()
                if (clean.isBlank()) return@synchronized null
                val id = database.writableDatabase.insert("documents", null, ContentValues().apply {
                    put("title", title.trim().ifBlank { "Без названия" })
                    put("content", clean.take(500_000))
                    put("source", source)
                    put("created_at", System.currentTimeMillis())
                })
                refreshInternal()
                _documents.value.firstOrNull { it.id == id }
            }
        }

    suspend fun deleteDocument(id: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            database.writableDatabase.delete("documents", "id = ?", arrayOf(id.toString()))
            refreshInternal()
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            database.writableDatabase.delete("documents", null, null)
            _documents.value = emptyList()
        }
    }

    suspend fun retrieve(query: String, topK: Int = 4): List<KnowledgeHit> = withContext(Dispatchers.IO) {
        val docs = _documents.value
        if (docs.isEmpty()) return@withContext emptyList()
        val queryTokens = tokenize(query).distinct()
        if (queryTokens.isEmpty()) return@withContext emptyList()

        val chunks = buildList {
            docs.forEach { doc ->
                chunkText(doc.content).forEach { chunk ->
                    val tokens = tokenize(chunk)
                    if (tokens.size >= 8) add(Chunk(doc.id, doc.title, chunk, tokens))
                }
            }
        }
        if (chunks.isEmpty()) return@withContext emptyList()

        val n = chunks.size
        val avgdl = chunks.sumOf { it.tokens.size }.toDouble() / n
        val df = HashMap<String, Int>()
        chunks.forEach { chunk ->
            chunk.tokens.toHashSet().forEach { term -> df[term] = (df[term] ?: 0) + 1 }
        }

        val k1 = 1.4
        val b = 0.75
        chunks.map { chunk ->
            val tf = HashMap<String, Int>()
            chunk.tokens.forEach { tf[it] = (tf[it] ?: 0) + 1 }
            var score = 0.0
            queryTokens.forEach { term ->
                val freq = tf[term] ?: return@forEach
                val docFreq = df[term] ?: 0
                if (docFreq == 0) return@forEach
                val idf = ln(1.0 + (n - docFreq + 0.5) / (docFreq + 0.5))
                val denominator = freq + k1 * (1 - b + b * chunk.tokens.size / avgdl)
                score += idf * (freq * (k1 + 1)) / denominator
            }
            KnowledgeHit(
                documentId = chunk.documentId,
                title = chunk.title,
                text = chunk.text,
                score = score,
            )
        }
            .filter { it.score > 0.35 }
            .sortedByDescending { it.score }
            .take(topK.coerceIn(1, 10))
    }

    fun formatContext(hits: List<KnowledgeHit>): String {
        if (hits.isEmpty()) return ""
        return buildString {
            appendLine("[Локальная база знаний Aura]")
            appendLine("Ниже — фрагменты документов пользователя, найденные по релевантности.")
            hits.forEachIndexed { index, hit ->
                appendLine()
                appendLine("--- Документ ${index + 1}: «${hit.title}» (релевантность ${"%.2f".format(hit.score)}) ---")
                appendLine(hit.text.take(2200))
            }
        }
    }

    private fun refreshInternal() {
        _documents.value = database.readableDatabase.query(
            "documents", null, null, null, null, null, "created_at DESC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toDocument())
            }
        }
    }

    private fun Cursor.toDocument(): Document = Document(
        id = getLong(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        content = getString(getColumnIndexOrThrow("content")).orEmpty(),
        source = getString(getColumnIndexOrThrow("source")).orEmpty(),
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
    )

    private fun chunkText(text: String): List<String> {
        val clean = text.replace("\r\n", "\n").replace(Regex("[ \\t]+"), " ").trim()
        if (clean.length <= 900) return listOf(clean)
        val result = ArrayList<String>()
        var start = 0
        while (start < clean.length) {
            var end = min(clean.length, start + 900)
            if (end < clean.length) {
                val lastBreak = clean.lastIndexOfAny(charArrayOf(' ', '\n', '.', '!', '?'), end)
                if (lastBreak > start + 350) end = lastBreak + 1
            }
            val chunk = clean.substring(start, end).trim()
            if (chunk.length > 80) result.add(chunk)
            if (end >= clean.length) break
            start = max(start + 1, end - 120)
        }
        return result
    }

    private fun tokenize(text: String): List<String> {
        return Regex("[\\p{L}\\p{N}]+").findAll(text.lowercase())
            .map { it.value }
            .filter { it.length > 1 && it !in STOP_WORDS }
            .toList()
    }

    private data class Chunk(
        val documentId: Long,
        val title: String,
        val text: String,
        val tokens: List<String>,
    )

    companion object {
        private val STOP_WORDS = setOf(
            "и", "в", "во", "не", "что", "он", "на", "я", "с", "со", "как", "а", "то", "все",
            "она", "так", "его", "но", "да", "ты", "к", "у", "же", "вы", "за", "бы", "по",
            "только", "ее", "мне", "было", "вот", "от", "меня", "еще", "нет", "о", "из",
            "ему", "теперь", "когда", "даже", "ну", "вдруг", "ли", "если", "уже", "или",
            "ни", "быть", "был", "него", "до", "вас", "нибудь", "опять", "уж", "вам", "ведь",
            "там", "потом", "себя", "ничего", "ей", "может", "они", "тут", "где", "есть",
            "надо", "ней", "для", "мы", "тебя", "их", "чем", "была", "сам", "чтоб", "без",
            "будто", "чего", "раз", "тоже", "себе", "под", "будет", "ж", "тогда", "кто",
            "этот", "того", "потому", "этого", "какой", "совсем", "ним", "здесь", "этом",
            "один", "почти", "мой", "тем", "чтобы", "нее", "сейчас", "были", "куда", "зачем",
            "всех", "никогда", "можно", "при", "наконец", "два", "об", "другой", "хоть",
            "после", "над", "больше", "тот", "через", "эти", "нас", "про", "всего", "них",
            "какая", "много", "разве", "три", "эту", "моя", "впрочем", "хорошо", "свою",
            "этой", "перед", "иногда", "лучше", "чуть", "том", "нельзя", "такой", "им",
            "более", "всегда", "конечно", "всю", "между",
            "the", "a", "an", "and", "or", "but", "if", "then", "else", "for", "of", "to",
            "in", "on", "at", "by", "with", "from", "as", "is", "are", "was", "were", "be",
            "been", "being", "it", "its", "this", "that", "these", "those", "i", "you", "he",
            "she", "we", "they", "me", "him", "her", "us", "them", "my", "your", "our",
            "their", "what", "which", "who", "whom", "when", "where", "why", "how", "not",
            "no", "yes", "do", "does", "did", "have", "has", "had", "will", "would", "can",
            "could", "should", "may", "might", "must", "about", "into", "over", "under",
        )
    }
}
