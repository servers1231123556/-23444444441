package com.aura.assistant.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import kotlin.math.pow

/**
 * Lightweight JSON-backed settings store. Keeping everything in one JSON document makes
 * migrations trivial and avoids a code-generation dependency (DataStore/Proto).
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _arenaRatings = MutableStateFlow(loadRatings())
    val arenaRatings: StateFlow<Map<String, Double>> = _arenaRatings.asStateFlow()

    fun update(transform: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            val updated = transform(_settings.value)
            _settings.value = updated
            persist(updated)
        }
    }

    fun setDefaultModel(model: String) = update { it.copy(defaultModel = model) }
    fun setAutoContext(enabled: Boolean) = update { it.copy(autoContext = enabled) }
    fun setManualContext(context: Int) = update { it.copy(manualContext = context.coerceIn(2048, 262_144)) }
    fun setThemeMode(mode: String) = update { it.copy(themeMode = mode) }

    fun resetGenerationDefaults() = update {
        it.copy(
            temperature = 0.7f,
            topP = 0.9f,
            topK = 40,
            repeatPenalty = 1.1f,
            numPredict = 2048,
            systemPrompt = AppSettings.DEFAULT_SYSTEM_PROMPT,
        )
    }

    fun resetAll() {
        synchronized(lock) {
            prefs.edit().clear().apply()
            _settings.value = AppSettings()
            _arenaRatings.value = emptyMap()
        }
    }

    // -----------------------------------------------------------------------
    // Arena ELO
    // -----------------------------------------------------------------------

    fun ratingFor(model: String): Double = _arenaRatings.value[model] ?: DEFAULT_RATING

    /**
     * Updates ELO ratings. Pass null (or equal names) for a draw.
     */
    fun recordArenaResult(winner: String?, loser: String?) {
        if (winner.isNullOrBlank() || loser.isNullOrBlank() || winner == loser) return
        synchronized(lock) {
            val ratings = _arenaRatings.value.toMutableMap()
            val winnerRating = ratings[winner] ?: DEFAULT_RATING
            val loserRating = ratings[loser] ?: DEFAULT_RATING
            val expected = 1.0 / (1.0 + 10.0.pow((loserRating - winnerRating) / 400.0))
            val delta = K_FACTOR * (1.0 - expected)
            ratings[winner] = (winnerRating + delta).coerceIn(100.0, 3000.0)
            ratings[loser] = (loserRating - delta).coerceIn(100.0, 3000.0)
            _arenaRatings.value = ratings
            prefs.edit().putString(KEY_ARENA, JSONObject(ratings as Map<*, *>).toString()).apply()
        }
    }

    /** ELO draw: both sides move toward each other by half the expected delta. */
    fun recordArenaDraw(first: String, second: String) {
        if (first.isBlank() || second.isBlank() || first == second) return
        synchronized(lock) {
            val ratings = _arenaRatings.value.toMutableMap()
            val a = ratings[first] ?: DEFAULT_RATING
            val b = ratings[second] ?: DEFAULT_RATING
            val expectedA = 1.0 / (1.0 + 10.0.pow((b - a) / 400.0))
            val deltaA = K_FACTOR * (0.5 - expectedA)
            ratings[first] = (a + deltaA).coerceIn(100.0, 3000.0)
            ratings[second] = (b - deltaA).coerceIn(100.0, 3000.0)
            _arenaRatings.value = ratings
            prefs.edit().putString(KEY_ARENA, JSONObject(ratings as Map<*, *>).toString()).apply()
        }
    }

    fun resetArena() {
        synchronized(lock) {
            _arenaRatings.value = emptyMap()
            prefs.edit().remove(KEY_ARENA).apply()
        }
    }

    // -----------------------------------------------------------------------
    // Persistence
    // -----------------------------------------------------------------------

    private fun persist(settings: AppSettings) {
        val json = JSONObject().apply {
            put("serverUrl", settings.serverUrl)
            put("apiKey", settings.apiKey)
            put("defaultModel", settings.defaultModel)
            put("autoContext", settings.autoContext)
            put("autoContextCeiling", settings.autoContextCeiling)
            put("manualContext", settings.manualContext)
            put("serverRamGb", settings.serverRamGb)
            put("temperature", settings.temperature.toDouble())
            put("topP", settings.topP.toDouble())
            put("topK", settings.topK)
            put("repeatPenalty", settings.repeatPenalty.toDouble())
            put("numPredict", settings.numPredict)
            put("systemPrompt", settings.systemPrompt)
            put("showThinking", settings.showThinking)
            put("ttsAuto", settings.ttsAuto)
            put("autoTitle", settings.autoTitle)
            put("webEnabledByDefault", settings.webEnabledByDefault)
            put("knowledgeEnabledByDefault", settings.knowledgeEnabledByDefault)
            put("knowledgeTopK", settings.knowledgeTopK)
            put("webProvider", settings.webProvider)
            put("webResults", settings.webResults)
            put("deepWeb", settings.deepWeb)
            put("searxUrl", settings.searxUrl)
            put("themeMode", settings.themeMode)
        }
        prefs.edit().putString(KEY_SETTINGS, json.toString()).apply()
    }

    private fun load(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching {
            val json = JSONObject(raw)
            val defaults = AppSettings()
            AppSettings(
                serverUrl = json.optString("serverUrl", defaults.serverUrl),
                apiKey = json.optString("apiKey", defaults.apiKey),
                defaultModel = json.optString("defaultModel", defaults.defaultModel),
                autoContext = json.optBoolean("autoContext", defaults.autoContext),
                autoContextCeiling = json.optInt("autoContextCeiling", defaults.autoContextCeiling),
                manualContext = json.optInt("manualContext", defaults.manualContext),
                serverRamGb = json.optInt("serverRamGb", defaults.serverRamGb),
                temperature = json.optDouble("temperature", defaults.temperature.toDouble()).toFloat(),
                topP = json.optDouble("topP", defaults.topP.toDouble()).toFloat(),
                topK = json.optInt("topK", defaults.topK),
                repeatPenalty = json.optDouble("repeatPenalty", defaults.repeatPenalty.toDouble()).toFloat(),
                numPredict = json.optInt("numPredict", defaults.numPredict),
                systemPrompt = json.optString("systemPrompt", defaults.systemPrompt),
                showThinking = json.optBoolean("showThinking", defaults.showThinking),
                ttsAuto = json.optBoolean("ttsAuto", defaults.ttsAuto),
                autoTitle = json.optBoolean("autoTitle", defaults.autoTitle),
                webEnabledByDefault = json.optBoolean("webEnabledByDefault", defaults.webEnabledByDefault),
                knowledgeEnabledByDefault = json.optBoolean("knowledgeEnabledByDefault", defaults.knowledgeEnabledByDefault),
                knowledgeTopK = json.optInt("knowledgeTopK", defaults.knowledgeTopK),
                webProvider = json.optString("webProvider", defaults.webProvider),
                webResults = json.optInt("webResults", defaults.webResults),
                deepWeb = json.optBoolean("deepWeb", defaults.deepWeb),
                searxUrl = json.optString("searxUrl", defaults.searxUrl),
                themeMode = json.optString("themeMode", defaults.themeMode),
            )
        }.getOrDefault(AppSettings())
    }

    private fun loadRatings(): Map<String, Double> {
        val raw = prefs.getString(KEY_ARENA, null) ?: return emptyMap()
        return runCatching {
            val json = JSONObject(raw)
            buildMap {
                json.keys().forEach { key ->
                    put(key, json.optDouble(key, DEFAULT_RATING))
                }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        private const val PREFS = "aura_settings"
        private const val KEY_SETTINGS = "settings_json"
        private const val KEY_ARENA = "arena_ratings"
        private const val K_FACTOR = 24.0
        const val DEFAULT_RATING = 1500.0
    }
}
