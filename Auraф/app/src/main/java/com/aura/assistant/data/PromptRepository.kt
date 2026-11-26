package com.aura.assistant.data

import android.content.ContentValues
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PromptRepository(private val database: AuraDatabase) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _prompts = MutableStateFlow(BUILT_INS)
    val prompts: StateFlow<List<Prompt>> = _prompts.asStateFlow()

    init {
        scope.launch { refresh() }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        val custom = database.readableDatabase.query(
            "prompts", null, null, null, null, null, "created_at ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        Prompt(
                            id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                            title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                            body = cursor.getString(cursor.getColumnIndexOrThrow("body")),
                            emoji = cursor.getString(cursor.getColumnIndexOrThrow("emoji")).orEmpty().ifBlank { "✦" },
                            category = cursor.getString(cursor.getColumnIndexOrThrow("category")).orEmpty().ifBlank { "Мои" },
                            builtIn = false,
                        )
                    )
                }
            }
        }
        _prompts.value = BUILT_INS + custom
    }

    suspend fun addCustom(title: String, body: String, emoji: String = "✦", category: String = "Мои"): Boolean =
        withContext(Dispatchers.IO) {
            if (title.isBlank() || body.isBlank()) return@withContext false
            database.writableDatabase.insert("prompts", null, ContentValues().apply {
                put("title", title.trim().take(80))
                put("body", body.trim().take(6000))
                put("emoji", emoji.take(4))
                put("category", category.trim().take(40).ifBlank { "Мои" })
                put("created_at", System.currentTimeMillis())
            })
            refresh()
            true
        }

    suspend fun deleteCustom(id: Long) = withContext(Dispatchers.IO) {
        if (id <= 0) return@withContext
        database.writableDatabase.delete("prompts", "id = ?", arrayOf(id.toString()))
        refresh()
    }

    fun categories(): List<String> = (_prompts.value.map { it.category }.distinct())

    companion object {
        val BUILT_INS: List<Prompt> = listOf(
            Prompt(-1, "Объясни просто", "Объясни это так, будто мне 12 лет. Используй одну яркую аналогию и короткий пример.", "🧠", "Учёба", true),
            Prompt(-2, "Разбери по полочкам", "Разбери тему по шагам: суть, как работает, где применяется, типичные ошибки. В конце — мини-конспект из 5 пунктов.", "🧩", "Учёба", true),
            Prompt(-3, "Критический разбор", "Подвергни это критическому разбору: найди слабые места, скрытые допущения и аргументы против. Предложи, как усилить.", "⚔️", "Работа", true),
            Prompt(-4, "Мозговой штурм", "Предложи 10 нестандартных идей по этой теме. Для каждой — одна строка пользы и одна строка риска. Отранжируй по вау-эффекту.", "💡", "Творчество", true),
            Prompt(-5, "Код-ревью", "Проведи код-ревью: баги, безопасность, производительность, читаемость. Дай исправленный вариант и объясни каждое изменение.", "🛠", "Код", true),
            Prompt(-6, "Найди баг", "Помоги найти баг. Сначала перечисли гипотезы по вероятности, затем предложи минимальные шаги проверки и фикс.", "🐞", "Код", true),
            Prompt(-7, "Сравни варианты", "Сравни варианты по таблице: критерий, вариант A, вариант B. В конце — рекомендация с учётом цены, скорости и рисков.", "⚖️", "Работа", true),
            Prompt(-8, "План проекта", "Составь план проекта: этапы, задачи, зависимости, риски, критерии готовности. Формат — чек-лист с оценкой времени.", "🗺", "Работа", true),
            Prompt(-9, "Резюме встречи", "Сделай резюме: решения, задачи, ответственные, дедлайны, открытые вопросы. Если чего-то не хватает — помечай [уточнить].", "📝", "Работа", true),
            Prompt(-10, "Сократ", "Задай мне 5 последовательных вопросов по этой теме, чтобы я сам пришёл к пониманию. Не давай ответ сразу.", "🏛", "Учёба", true),
            Prompt(-11, "Переведи и адаптируй", "Переведи текст и адаптируй под русскоязычную аудиторию: сохрани смысл, убери канцелярит, предложи 2 варианта тона.", "🌍", "Творчество", true),
            Prompt(-12, "Сторителлинг", "Преврати это в короткую историю на 200 слов: герой, конфликт, поворот, вывод. Пиши живо, без клише.", "🎬", "Творчество", true),
        )
    }
}
