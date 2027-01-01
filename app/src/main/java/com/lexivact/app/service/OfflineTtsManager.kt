package com.lexivact.app.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class TtsStatus {
    INITIALIZING,
    READY,
    MISSING_VOICE,
    ERROR
}

/**
 * Manages offline Android [TextToSpeech] playback with US/UK English fallback.
 */
class OfflineTtsManager(context: Context) {

    private val appContext = context.applicationContext
    private val _status = MutableStateFlow(TtsStatus.INITIALIZING)
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var isShutdown = false

    init {
        tts = TextToSpeech(appContext) { initStatus ->
            if (isShutdown) return@TextToSpeech
            val engine = tts ?: return@TextToSpeech
            if (initStatus != TextToSpeech.SUCCESS) {
                _status.value = TtsStatus.ERROR
                return@TextToSpeech
            }
            _status.value = resolveEnglishLanguage(engine)
        }
    }

    private fun resolveEnglishLanguage(engine: TextToSpeech): TtsStatus {
        val usAvailability = engine.isLanguageAvailable(Locale.US)
        if (usAvailability >= TextToSpeech.LANG_AVAILABLE) {
            val result = engine.setLanguage(Locale.US)
            if (result >= TextToSpeech.LANG_AVAILABLE) {
                return TtsStatus.READY
            }
        }

        val ukAvailability = engine.isLanguageAvailable(Locale.UK)
        if (ukAvailability >= TextToSpeech.LANG_AVAILABLE) {
            val result = engine.setLanguage(Locale.UK)
            if (result >= TextToSpeech.LANG_AVAILABLE) {
                return TtsStatus.READY
            }
        }

        return if (
            usAvailability == TextToSpeech.LANG_MISSING_DATA ||
            ukAvailability == TextToSpeech.LANG_MISSING_DATA ||
            usAvailability == TextToSpeech.LANG_NOT_SUPPORTED ||
            ukAvailability == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            TtsStatus.MISSING_VOICE
        } else {
            TtsStatus.ERROR
        }
    }

    fun speak(text: String, slow: Boolean = false) {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || isShutdown) return
        val engine = tts ?: return
        if (_status.value != TtsStatus.READY) return

        engine.setSpeechRate(if (slow) 0.75f else 1.0f)
        engine.speak(
            cleaned,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "lexivact_tts_${System.currentTimeMillis()}"
        )
    }

    fun openTtsSettings(context: Context) {
        val candidates = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Try next settings action
            }
        }
    }

    fun shutdown() {
        isShutdown = true
        val engine = tts
        tts = null
        engine?.stop()
        engine?.shutdown()
    }
}
