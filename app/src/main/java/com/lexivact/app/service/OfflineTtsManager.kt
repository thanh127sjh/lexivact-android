package com.lexivact.app.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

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

    private val _vietnameseAvailable = MutableStateFlow(false)
    val vietnameseAvailable: StateFlow<Boolean> = _vietnameseAvailable.asStateFlow()

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var activeEnglishLocale: Locale = Locale.US

    @Volatile
    private var isShutdown = false

    private val utteranceSeq = AtomicLong(0L)
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    init {
        tts = TextToSpeech(appContext) { initStatus ->
            if (isShutdown) return@TextToSpeech
            val engine = tts ?: return@TextToSpeech
            if (initStatus != TextToSpeech.SUCCESS) {
                _status.value = TtsStatus.ERROR
                return@TextToSpeech
            }
            engine.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(true) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(false) }
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(false) }
                    }
                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(false) }
                    }
                }
            )
            val viLocale = Locale("vi", "VN")
            _vietnameseAvailable.value = engine.isLanguageAvailable(viLocale) >= TextToSpeech.LANG_AVAILABLE
            _status.value = resolveEnglishLanguage(engine)
        }
    }

    private fun resolveEnglishLanguage(engine: TextToSpeech): TtsStatus {
        val usAvailability = engine.isLanguageAvailable(Locale.US)
        if (usAvailability >= TextToSpeech.LANG_AVAILABLE) {
            val result = engine.setLanguage(Locale.US)
            if (result >= TextToSpeech.LANG_AVAILABLE) {
                activeEnglishLocale = Locale.US
                return TtsStatus.READY
            }
        }

        val ukAvailability = engine.isLanguageAvailable(Locale.UK)
        if (ukAvailability >= TextToSpeech.LANG_AVAILABLE) {
            val result = engine.setLanguage(Locale.UK)
            if (result >= TextToSpeech.LANG_AVAILABLE) {
                activeEnglishLocale = Locale.UK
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

        engine.setLanguage(activeEnglishLocale)
        engine.setSpeechRate(if (slow) 0.75f else 1.0f)
        engine.speak(
            cleaned,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "lexivact_tts_${utteranceSeq.incrementAndGet()}"
        )
    }

    /**
     * Speaks [text] and suspends until playback finishes, fails, or is cancelled.
     * Supports optional Vietnamese voice when installed on-device.
     */
    suspend fun speakAndAwait(
        text: String,
        useVietnamese: Boolean = false,
        rate: Float = 1.0f
    ): Boolean {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || isShutdown) return false
        val engine = tts ?: return false
        if (_status.value != TtsStatus.READY) return false
        if (useVietnamese && !_vietnameseAvailable.value) return false

        val utteranceId = "lexivact_await_${utteranceSeq.incrementAndGet()}"
        val deferred = CompletableDeferred<Boolean>()
        pendingUtterances[utteranceId] = deferred

        val locale = if (useVietnamese) Locale("vi", "VN") else activeEnglishLocale
        engine.setLanguage(locale)
        engine.setSpeechRate(rate.coerceIn(0.5f, 1.5f))
        val queued = engine.speak(cleaned, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (queued != TextToSpeech.SUCCESS) {
            pendingUtterances.remove(utteranceId)
            return false
        }

        return try {
            deferred.await()
        } catch (ce: CancellationException) {
            pendingUtterances.remove(utteranceId)?.complete(false)
            tts?.stop()
            throw ce
        }
    }

    fun stop() {
        val pending = pendingUtterances.values.toList()
        pendingUtterances.clear()
        pending.forEach { it.complete(false) }
        tts?.stop()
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
        stop()
        val engine = tts
        tts = null
        engine?.shutdown()
    }
}
