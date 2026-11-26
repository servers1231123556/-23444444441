package com.aura.assistant.ui.components

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

class Speaker(context: Context) {
    private var tts: TextToSpeech? = null
    var ready by mutableStateOf(false)
        private set
    var speakingId by mutableStateOf<Long?>(null)
        private set

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val language = tts?.setLanguage(Locale("ru", "RU"))
                if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.getDefault())
                }
                tts?.setSpeechRate(0.98f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        speakingId = null
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        speakingId = null
                    }
                })
                ready = true
            }
        }
    }

    fun speak(messageId: Long, text: String): Boolean {
        val engine = tts ?: return false
        if (!ready) return false
        if (speakingId == messageId) {
            stop()
            return true
        }
        val clean = text
            .replace(Regex("```[\\s\\S]*?```"), " Блок кода. ")
            .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
            .replace(Regex("[#*_>`~]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (clean.isBlank()) return false
        speakingId = messageId
        engine.stop()
        engine.speak(clean.take(6000), TextToSpeech.QUEUE_FLUSH, null, messageId.toString())
        return true
    }

    fun stop() {
        tts?.stop()
        speakingId = null
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
        speakingId = null
    }
}

@Composable
fun rememberSpeaker(): Speaker {
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(Unit) {
        onDispose { speaker.shutdown() }
    }
    return speaker
}
