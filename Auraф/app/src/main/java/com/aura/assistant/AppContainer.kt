package com.aura.assistant

import android.content.Context
import com.aura.assistant.data.AuraDatabase
import com.aura.assistant.data.ChatRepository
import com.aura.assistant.data.ContextAutopilot
import com.aura.assistant.data.ContextLab
import com.aura.assistant.data.ImageStore
import com.aura.assistant.data.KnowledgeRepository
import com.aura.assistant.data.OllamaClient
import com.aura.assistant.data.PromptRepository
import com.aura.assistant.data.ServerRepository
import com.aura.assistant.data.SettingsStore
import com.aura.assistant.data.WebSearchService

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val settings: SettingsStore = SettingsStore(appContext)
    val database: AuraDatabase = AuraDatabase(appContext)
    val ollama: OllamaClient = OllamaClient(settings)
    val server: ServerRepository = ServerRepository(ollama)
    val chats: ChatRepository = ChatRepository(database)
    val knowledge: KnowledgeRepository = KnowledgeRepository(database)
    val prompts: PromptRepository = PromptRepository(database)
    val web: WebSearchService = WebSearchService()
    val autopilot: ContextAutopilot = ContextAutopilot()
    val contextLab: ContextLab = ContextLab(ollama, server)
    val images: ImageStore = ImageStore(appContext)

    /** One-shot prompt handed from Home / Models to a freshly opened chat. */
    var pendingPrompt: String? = null

    fun takePendingPrompt(): String? {
        val value = pendingPrompt
        pendingPrompt = null
        return value
    }
}
