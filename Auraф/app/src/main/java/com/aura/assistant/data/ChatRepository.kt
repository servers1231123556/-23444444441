package com.aura.assistant.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatRepository(private val database: AuraDatabase) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val _chats = MutableStateFlow<List<Chat>>(emptyList())
    val chats: StateFlow<List<Chat>> = _chats.asStateFlow()

    init {
        scope.launch { refreshChats() }
    }

    // -----------------------------------------------------------------------
    // Chats
    // -----------------------------------------------------------------------

    suspend fun refreshChats() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            _chats.value = database.readableDatabase.query(
                "chats", null, null, null, null, null,
                "pinned DESC, updated_at DESC",
            ).use { cursor -> cursor.mapChats() }
        }
    }

    suspend fun createChat(
        title: String = "Новый диалог",
        model: String,
        systemPrompt: String? = null,
        webEnabled: Boolean = false,
        knowledgeEnabled: Boolean = false,
        forkedFrom: Long? = null,
    ): Chat = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val now = System.currentTimeMillis()
            val values = ContentValues().apply {
                put("title", title.ifBlank { "Новый диалог" })
                put("created_at", now)
                put("updated_at", now)
                put("pinned", 0)
                put("archived", 0)
                put("model", model)
                put("system_prompt", systemPrompt)
                put("web_enabled", if (webEnabled) 1 else 0)
                put("knowledge_enabled", if (knowledgeEnabled) 1 else 0)
                put("forked_from", forkedFrom)
                put("last_preview", "")
            }
            val id = database.writableDatabase.insert("chats", null, values)
            val chat = chatByIdInternal(id) ?: error("Не удалось создать чат")
            _chats.value = queryChatsInternal()
            chat
        }
    }

    suspend fun chat(id: Long): Chat? = withContext(Dispatchers.IO) {
        synchronized(lock) { chatByIdInternal(id) }
    }

    suspend fun renameChat(id: Long, title: String) = updateChat(id, ContentValues().apply {
        put("title", title.trim().ifBlank { "Новый диалог" })
    })

    suspend fun setPinned(id: Long, pinned: Boolean) = updateChat(id, ContentValues().apply {
        put("pinned", if (pinned) 1 else 0)
    })

    suspend fun setArchived(id: Long, archived: Boolean) = updateChat(id, ContentValues().apply {
        put("archived", if (archived) 1 else 0)
        if (archived) put("pinned", 0)
    })

    suspend fun setChatModel(id: Long, model: String) = updateChat(id, ContentValues().apply {
        put("model", model)
    })

    suspend fun setChatSystemPrompt(id: Long, prompt: String?) = updateChat(id, ContentValues().apply {
        put("system_prompt", prompt)
    })

    suspend fun setWebEnabled(id: Long, enabled: Boolean) = updateChat(id, ContentValues().apply {
        put("web_enabled", if (enabled) 1 else 0)
    })

    suspend fun setKnowledgeEnabled(id: Long, enabled: Boolean) = updateChat(id, ContentValues().apply {
        put("knowledge_enabled", if (enabled) 1 else 0)
    })

    suspend fun deleteChat(id: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            database.writableDatabase.delete("chats", "id = ?", arrayOf(id.toString()))
            _chats.value = queryChatsInternal()
        }
    }

    suspend fun clearAllChats() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            database.writableDatabase.delete("chats", null, null)
            _chats.value = emptyList()
        }
    }

    suspend fun touchChat(id: Long, preview: String? = null) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val values = ContentValues().apply {
                put("updated_at", System.currentTimeMillis())
                if (preview != null) put("last_preview", preview.oneLinePreview())
            }
            database.writableDatabase.update("chats", values, "id = ?", arrayOf(id.toString()))
            _chats.value = queryChatsInternal()
        }
    }

    suspend fun exportMarkdown(chatId: Long): String = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val chat = chatByIdInternal(chatId) ?: return@synchronized ""
            val messages = messagesInternal(chatId)
            buildString {
                appendLine("# ${chat.title}")
                appendLine()
                appendLine("_Модель: ${chat.model} · ${SimpleDateFormat("d MMMM yyyy, HH:mm", Locale("ru")).format(Date(chat.createdAt))}_")
                appendLine()
                messages.forEach { message ->
                    if (message.role == "user") {
                        appendLine("## Вы")
                    } else {
                        appendLine("## Aura")
                    }
                    appendLine()
                    if (!message.thinking.isNullOrBlank()) {
                        appendLine("<details><summary>Размышления</summary>")
                        appendLine()
                        appendLine(message.thinking)
                        appendLine()
                        appendLine("</details>")
                        appendLine()
                    }
                    appendLine(message.content)
                    if (message.sources.isNotEmpty()) {
                        appendLine()
                        appendLine("**Источники:**")
                        message.sources.forEachIndexed { index, source ->
                            appendLine("${index + 1}. [${source.title}](${source.url})")
                        }
                    }
                    appendLine()
                    appendLine("---")
                    appendLine()
                }
                appendLine("_Создано в Aura_")
            }
        }
    }

    suspend fun forkChat(chatId: Long, upToMessageId: Long): Chat? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val source = chatByIdInternal(chatId) ?: return@synchronized null
            val messages = messagesInternal(chatId).filter { it.id <= upToMessageId }
            if (messages.isEmpty()) return@synchronized null
            val now = System.currentTimeMillis()
            val db = database.writableDatabase
            db.beginTransaction()
            try {
                val newChatId = db.insert("chats", null, ContentValues().apply {
                    put("title", "Ветка · ${source.title}".take(72))
                    put("created_at", now)
                    put("updated_at", now)
                    put("pinned", 0)
                    put("archived", 0)
                    put("model", source.model)
                    put("system_prompt", source.systemPrompt)
                    put("web_enabled", if (source.webEnabled) 1 else 0)
                    put("knowledge_enabled", if (source.knowledgeEnabled) 1 else 0)
                    put("forked_from", source.id)
                    put("last_preview", messages.last().content.oneLinePreview())
                })
                messages.forEach { message ->
                    db.insert("messages", null, messageValues(
                        chatId = newChatId,
                        role = message.role,
                        content = message.content,
                        thinking = message.thinking,
                        model = message.model,
                        images = message.images,
                        sources = message.sources,
                        stats = message.stats,
                        error = message.error,
                        createdAt = message.createdAt,
                    ))
                }
                db.setTransactionSuccessful()
                val newChat = chatByIdInternal(newChatId)
                _chats.value = queryChatsInternal()
                newChat
            } finally {
                db.endTransaction()
            }
        }
    }

    // -----------------------------------------------------------------------
    // Messages
    // -----------------------------------------------------------------------

    suspend fun messages(chatId: Long): List<Message> = withContext(Dispatchers.IO) {
        synchronized(lock) { messagesInternal(chatId) }
    }

    suspend fun message(id: Long): Message? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            database.readableDatabase.query(
                "messages", null, "id = ?", arrayOf(id.toString()), null, null, null
            ).use { cursor -> if (cursor.moveToFirst()) cursor.toMessage() else null }
        }
    }

    suspend fun addMessage(
        chatId: Long,
        role: String,
        content: String,
        thinking: String? = null,
        model: String? = null,
        images: List<String> = emptyList(),
        sources: List<WebSource> = emptyList(),
        stats: MessageStats? = null,
        error: String? = null,
        createdAt: Long = System.currentTimeMillis(),
    ): Message = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = database.writableDatabase
            val id = db.insert("messages", null, messageValues(
                chatId = chatId,
                role = role,
                content = content,
                thinking = thinking,
                model = model,
                images = images,
                sources = sources,
                stats = stats,
                error = error,
                createdAt = createdAt,
            ))
            val preview = content.oneLinePreview()
            db.update(
                "chats",
                ContentValues().apply {
                    put("updated_at", System.currentTimeMillis())
                    if (preview.isNotBlank()) put("last_preview", preview)
                },
                "id = ?",
                arrayOf(chatId.toString()),
            )
            _chats.value = queryChatsInternal()
            db.query("messages", null, "id = ?", arrayOf(id.toString()), null, null, null).use { cursor ->
                if (cursor.moveToFirst()) cursor.toMessage() else error("Не удалось сохранить сообщение")
            }
        }
    }

    suspend fun updateMessage(
        id: Long,
        content: String? = null,
        thinking: String? = null,
        sources: List<WebSource>? = null,
        stats: MessageStats? = null,
        error: String? = null,
    ) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val values = ContentValues().apply {
                if (content != null) put("content", content)
                if (thinking != null) put("thinking", thinking)
                if (sources != null) put("sources", WebSource.listToJson(sources))
                if (stats != null) put("stats", stats.toJson())
                if (error != null) put("error", error)
            }
            if (values.size() > 0) {
                database.writableDatabase.update("messages", values, "id = ?", arrayOf(id.toString()))
            }
            Unit
        }
    }

    suspend fun deleteMessage(id: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            database.writableDatabase.delete("messages", "id = ?", arrayOf(id.toString()))
        }
    }

    suspend fun deleteMessagesAfter(chatId: Long, messageId: Long) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = database.writableDatabase
            db.delete("messages", "chat_id = ? AND id > ?", arrayOf(chatId.toString(), messageId.toString()))
            refreshPreviewInternal(chatId)
            _chats.value = queryChatsInternal()
        }
    }

    suspend fun deleteLastAssistant(chatId: Long): Boolean = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = database.writableDatabase
            val last = db.query(
                "messages", arrayOf("id", "role"), "chat_id = ?",
                arrayOf(chatId.toString()), null, null, "id DESC", "1"
            ).use { cursor ->
                if (cursor.moveToFirst() && cursor.getString(1) == "assistant") cursor.getLong(0) else null
            }
            if (last != null) {
                db.delete("messages", "id = ?", arrayOf(last.toString()))
                refreshPreviewInternal(chatId)
                _chats.value = queryChatsInternal()
                true
            } else false
        }
    }

    // -----------------------------------------------------------------------
    // Internal
    // -----------------------------------------------------------------------

    private suspend fun updateChat(id: Long, values: ContentValues) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            database.writableDatabase.update("chats", values, "id = ?", arrayOf(id.toString()))
            _chats.value = queryChatsInternal()
        }
    }

    private fun queryChatsInternal(): List<Chat> {
        return database.readableDatabase.query(
            "chats", null, null, null, null, null,
            "pinned DESC, updated_at DESC",
        ).use { it.mapChats() }
    }

    private fun chatByIdInternal(id: Long): Chat? {
        return database.readableDatabase.query(
            "chats", null, "id = ?", arrayOf(id.toString()), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.toChat() else null }
    }

    private fun messagesInternal(chatId: Long): List<Message> {
        return database.readableDatabase.query(
            "messages", null, "chat_id = ?", arrayOf(chatId.toString()), null, null, "id ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.toMessage())
            }
        }
    }

    private fun refreshPreviewInternal(chatId: Long) {
        val preview = database.readableDatabase.query(
            "messages", arrayOf("content"), "chat_id = ?", arrayOf(chatId.toString()),
            null, null, "id DESC", "1"
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).oneLinePreview() else "" }
        database.writableDatabase.update(
            "chats",
            ContentValues().apply {
                put("last_preview", preview)
                put("updated_at", System.currentTimeMillis())
            },
            "id = ?",
            arrayOf(chatId.toString()),
        )
    }

    private fun messageValues(
        chatId: Long,
        role: String,
        content: String,
        thinking: String?,
        model: String?,
        images: List<String>,
        sources: List<WebSource>,
        stats: MessageStats?,
        error: String?,
        createdAt: Long,
    ): ContentValues = ContentValues().apply {
        put("chat_id", chatId)
        put("role", role)
        put("content", content)
        put("thinking", thinking)
        put("created_at", createdAt)
        put("model", model)
        put("images", JSONArray(images).toString())
        put("sources", WebSource.listToJson(sources))
        put("stats", stats?.toJson())
        put("error", error)
    }

    private fun Cursor.mapChats(): List<Chat> = buildList {
        while (moveToNext()) add(toChat())
    }

    private fun Cursor.toChat(): Chat = Chat(
        id = getLong(getColumnIndexOrThrow("id")),
        title = getString(getColumnIndexOrThrow("title")),
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
        updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
        pinned = getInt(getColumnIndexOrThrow("pinned")) == 1,
        archived = getInt(getColumnIndexOrThrow("archived")) == 1,
        model = getString(getColumnIndexOrThrow("model")),
        systemPrompt = getStringOrNull("system_prompt"),
        webEnabled = getInt(getColumnIndexOrThrow("web_enabled")) == 1,
        knowledgeEnabled = getInt(getColumnIndexOrThrow("knowledge_enabled")) == 1,
        forkedFrom = getLongOrNull("forked_from"),
        lastPreview = getStringOrNull("last_preview").orEmpty(),
    )

    private fun Cursor.toMessage(): Message = Message(
        id = getLong(getColumnIndexOrThrow("id")),
        chatId = getLong(getColumnIndexOrThrow("chat_id")),
        role = getString(getColumnIndexOrThrow("role")),
        content = getString(getColumnIndexOrThrow("content")).orEmpty(),
        thinking = getStringOrNull("thinking"),
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
        model = getStringOrNull("model"),
        images = parseImages(getStringOrNull("images")),
        sources = WebSource.listFromJson(getStringOrNull("sources")),
        stats = MessageStats.fromJson(getStringOrNull("stats")),
        error = getStringOrNull("error"),
    )

    private fun Cursor.getStringOrNull(name: String): String? {
        val index = getColumnIndex(name)
        if (index < 0 || isNull(index)) return null
        return getString(index)
    }

    private fun Cursor.getLongOrNull(name: String): Long? {
        val index = getColumnIndex(name)
        if (index < 0 || isNull(index)) return null
        return getLong(index)
    }

    private fun parseImages(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }
}

