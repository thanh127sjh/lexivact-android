package com.lexivact.app.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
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

enum class TtsAccentPreference(
    val labelVi: String,
    val preferredCountry: String?
) {
    AUTO("Tự động (US/UK)", null),
    US("Anh - Mỹ (US)", "US"),
    UK("Anh - Anh (UK)", "GB")
}

data class RawTtsVoiceSpec(
    val name: String,
    val language: String,
    val country: String,
    val localeTag: String,
    val isNetworkRequired: Boolean,
    val quality: Int,
    val isNotInstalled: Boolean
)

data class AvailableTtsVoice(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val countryCode: String,
    val isOfflineReady: Boolean,
    val quality: Int
)

/**
 * Pure-JVM voice ranking & formatting helper so accent priority, offline preference,
 * and saved-voice fallback are fully unit-testable without an Android runtime.
 */
object TtsVoiceSelector {

    fun rankAndFormatVoices(
        rawVoices: List<RawTtsVoiceSpec>,
        accentPreference: TtsAccentPreference
    ): List<AvailableTtsVoice> {
        val sorted = rawVoices
            .asSequence()
            .filter { it.language.equals("en", ignoreCase = true) && !it.isNotInstalled }
            .sortedWith(
                compareByDescending<RawTtsVoiceSpec> { !it.isNetworkRequired }
                    .thenByDescending { accentMatchScore(it.country, accentPreference) }
                    .thenByDescending { it.quality }
                    .thenBy { it.name }
            )
            .toList()

        val countryTotals = sorted.groupingBy { it.country.uppercase(Locale.ROOT) }.eachCount()
        val countryIndex = mutableMapOf<String, Int>()

        return sorted.map { spec ->
            val cc = spec.country.uppercase(Locale.ROOT)
            val baseLabel = when (cc) {
                "US" -> "Anh - Mỹ (US)"
                "GB" -> "Anh - Anh (UK)"
                "AU" -> "Anh - Úc (AU)"
                "CA" -> "Anh - Canada (CA)"
                else -> "Tiếng Anh (${cc.ifBlank { "EN" }})"
            }
            val nextIdx = (countryIndex[cc] ?: 0) + 1
            countryIndex[cc] = nextIdx
            val numberSuffix = if ((countryTotals[cc] ?: 0) > 1) " #$nextIdx" else ""
            val offlineSuffix = if (!spec.isNetworkRequired) " • Offline" else " • Mạng"
            val qualitySuffix = if (spec.quality >= 400) " • Cao" else ""

            AvailableTtsVoice(
                name = spec.name,
                displayLabel = "$baseLabel$numberSuffix$offlineSuffix$qualitySuffix",
                localeTag = spec.localeTag,
                countryCode = cc,
                isOfflineReady = !spec.isNetworkRequired,
                quality = spec.quality
            )
        }
    }

    fun pickBestVoice(
        rankedVoices: List<AvailableTtsVoice>,
        savedVoiceName: String?,
        accentPreference: TtsAccentPreference
    ): AvailableTtsVoice? {
        if (rankedVoices.isEmpty()) return null
        if (!savedVoiceName.isNullOrBlank()) {
            val saved = rankedVoices.firstOrNull { it.name == savedVoiceName }
            if (
                saved != null &&
                (accentPreference == TtsAccentPreference.AUTO ||
                    saved.countryCode == accentPreference.preferredCountry)
            ) {
                return saved
            }
        }
        return rankedVoices.firstOrNull()
    }

    private fun accentMatchScore(country: String, preference: TtsAccentPreference): Int {
        val cc = country.uppercase(Locale.ROOT)
        return when (preference) {
            TtsAccentPreference.US -> if (cc == "US") 3 else if (cc == "GB") 2 else 1
            TtsAccentPreference.UK -> if (cc == "GB") 3 else if (cc == "US") 2 else 1
            TtsAccentPreference.AUTO -> when (cc) {
                "US" -> 2
                "GB" -> 1
                else -> 0
            }
        }
    }
}

/**
 * Manages offline Android [TextToSpeech] playback with smart US/UK voice selection,
 * persisted accent/voice/speed preferences, safe Vietnamese fallback, and in-app
 * offline voice-pack download / re-scan controls.
 */
class OfflineTtsManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _status = MutableStateFlow(TtsStatus.INITIALIZING)
    val status: StateFlow<TtsStatus> = _status.asStateFlow()

    private val _vietnameseAvailable = MutableStateFlow(false)
    val vietnameseAvailable: StateFlow<Boolean> = _vietnameseAvailable.asStateFlow()

    private val _accentPreference = MutableStateFlow(loadAccentPreference())
    val accentPreference: StateFlow<TtsAccentPreference> = _accentPreference.asStateFlow()

    private val _selectedVoiceName = MutableStateFlow(loadSavedVoiceName())
    val selectedVoiceName: StateFlow<String?> = _selectedVoiceName.asStateFlow()

    private val _defaultSpeechRate = MutableStateFlow(loadDefaultSpeechRate())
    val defaultSpeechRate: StateFlow<Float> = _defaultSpeechRate.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<AvailableTtsVoice>>(emptyList())
    val availableVoices: StateFlow<List<AvailableTtsVoice>> = _availableVoices.asStateFlow()

    private val _activeVoiceLabel = MutableStateFlow("Tự động (US/UK)")
    val activeVoiceLabel: StateFlow<String> = _activeVoiceLabel.asStateFlow()

    @Volatile
    private var tts: TextToSpeech? = null

    @Volatile
    private var voiceMap: Map<String, Voice> = emptyMap()

    @Volatile
    private var activeEnglishLocale: Locale = Locale.US

    @Volatile
    private var isShutdown = false

    private val utteranceSeq = AtomicLong(0L)
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    init {
        initEngine()
    }

    private fun initEngine() {
        _status.value = TtsStatus.INITIALIZING
        val engineRef = arrayOfNulls<TextToSpeech>(1)
        val created = TextToSpeech(appContext) { initStatus ->
            if (isShutdown) return@TextToSpeech
            val engine = engineRef[0] ?: tts ?: return@TextToSpeech
            if (engine !== tts) return@TextToSpeech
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
            _status.value = resolveEnglishLanguage(engine)
        }
        engineRef[0] = created
        tts = created
    }

    private fun resolveEnglishLanguage(engine: TextToSpeech): TtsStatus {
        val viLocale = Locale("vi", "VN")
        _vietnameseAvailable.value = try {
            engine.isLanguageAvailable(viLocale) >= TextToSpeech.LANG_AVAILABLE
        } catch (_: Exception) {
            false
        }

        val accent = _accentPreference.value
        val deviceVoices = try {
            engine.voices.orEmpty()
        } catch (_: Exception) {
            emptySet()
        }

        val localMap = mutableMapOf<String, Voice>()
        val rawSpecs = mutableListOf<RawTtsVoiceSpec>()
        for (voice in deviceVoices) {
            val locale = voice.locale ?: continue
            val isNotInstalled = voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
            val spec = RawTtsVoiceSpec(
                name = voice.name,
                language = locale.language.orEmpty(),
                country = locale.country.orEmpty(),
                localeTag = locale.toLanguageTag(),
                isNetworkRequired = voice.isNetworkConnectionRequired,
                quality = voice.quality,
                isNotInstalled = isNotInstalled
            )
            rawSpecs += spec
            if (spec.language.equals("en", ignoreCase = true) && !isNotInstalled) {
                localMap[voice.name] = voice
            }
        }
        voiceMap = localMap

        val ranked = TtsVoiceSelector.rankAndFormatVoices(rawSpecs, accent)
        _availableVoices.value = ranked

        val picked = TtsVoiceSelector.pickBestVoice(
            rankedVoices = ranked,
            savedVoiceName = _selectedVoiceName.value,
            accentPreference = accent
        )
        if (picked != null) {
            val androidVoice = localMap[picked.name]
            if (androidVoice != null) {
                val applied = try {
                    engine.voice = androidVoice
                    true
                } catch (_: Exception) {
                    false
                }
                if (applied) {
                    activeEnglishLocale = androidVoice.locale ?: Locale.US
                    _selectedVoiceName.value = picked.name
                    _activeVoiceLabel.value = picked.displayLabel
                    return TtsStatus.READY
                }
            }
        }

        val fallbackLocales = when (accent) {
            TtsAccentPreference.UK -> listOf(
                Locale.UK,
                Locale.US,
                Locale.ENGLISH,
                Locale.CANADA,
                Locale("en", "AU")
            )
            TtsAccentPreference.US,
            TtsAccentPreference.AUTO -> listOf(
                Locale.US,
                Locale.UK,
                Locale.ENGLISH,
                Locale.CANADA,
                Locale("en", "AU")
            )
        }

        var sawMissing = false
        for (locale in fallbackLocales) {
            val availability = try {
                engine.isLanguageAvailable(locale)
            } catch (_: Exception) {
                TextToSpeech.ERROR
            }
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                val result = try {
                    engine.setLanguage(locale)
                } catch (_: Exception) {
                    TextToSpeech.ERROR
                }
                if (result >= TextToSpeech.LANG_AVAILABLE) {
                    activeEnglishLocale = locale
                    _activeVoiceLabel.value = formatLocaleFallbackLabel(locale)
                    return TtsStatus.READY
                }
            } else if (
                availability == TextToSpeech.LANG_MISSING_DATA ||
                availability == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                sawMissing = true
            }
        }

        _activeVoiceLabel.value = "Chưa có giọng tiếng Anh"
        return if (sawMissing) TtsStatus.MISSING_VOICE else TtsStatus.ERROR
    }

    private fun applyEnglishVoice(engine: TextToSpeech): Boolean {
        val currentVoiceName = _selectedVoiceName.value
        val androidVoice = currentVoiceName?.let { voiceMap[it] }
        if (androidVoice != null) {
            val applied = try {
                engine.voice = androidVoice
                true
            } catch (_: Exception) {
                false
            }
            if (applied) {
                activeEnglishLocale = androidVoice.locale ?: Locale.US
                return true
            }
        }
        return try {
            engine.setLanguage(activeEnglishLocale) >= TextToSpeech.LANG_AVAILABLE
        } catch (_: Exception) {
            false
        }
    }

    fun selectAccent(accent: TtsAccentPreference) {
        _accentPreference.value = accent
        prefs.edit().putString(KEY_ACCENT, accent.name).apply()

        val savedName = _selectedVoiceName.value
        if (accent != TtsAccentPreference.AUTO && !savedName.isNullOrBlank()) {
            val savedCountry = _availableVoices.value.firstOrNull { it.name == savedName }?.countryCode
            if (savedCountry != null && savedCountry != accent.preferredCountry) {
                _selectedVoiceName.value = null
                prefs.edit().remove(KEY_VOICE_NAME).apply()
            }
        }
        refreshVoices()
    }

    fun selectVoice(voiceName: String?) {
        if (voiceName.isNullOrBlank()) {
            _selectedVoiceName.value = null
            prefs.edit().remove(KEY_VOICE_NAME).apply()
        } else {
            _selectedVoiceName.value = voiceName
            prefs.edit().putString(KEY_VOICE_NAME, voiceName).apply()
        }
        refreshVoices()
    }

    fun setDefaultSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
        _defaultSpeechRate.value = clamped
        prefs.edit().putFloat(KEY_SPEECH_RATE, clamped).apply()
    }

    fun refreshVoices() {
        if (isShutdown) return
        val engine = tts ?: return
        _status.value = resolveEnglishLanguage(engine)
    }

    /**
     * Re-creates the underlying Android [TextToSpeech] instance so newly downloaded
     * system offline voice packs are picked up immediately without restarting the app.
     */
    fun reinitialize() {
        if (isShutdown) return
        stop()
        val old = tts
        tts = null
        voiceMap = emptyMap()
        try {
            old?.shutdown()
        } catch (_: Exception) {
            // Safe teardown before re-creating the engine.
        }
        initEngine()
    }

    fun speak(text: String, slow: Boolean = false) {
        val cleaned = text.trim()
        if (cleaned.isEmpty() || isShutdown) return
        val engine = tts ?: return
        if (_status.value != TtsStatus.READY) return

        if (!applyEnglishVoice(engine)) return
        val rate = if (slow) {
            (_defaultSpeechRate.value * 0.75f).coerceIn(0.55f, 0.85f)
        } else {
            _defaultSpeechRate.value
        }
        engine.setSpeechRate(rate)
        engine.speak(
            cleaned,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "lexivact_tts_${utteranceSeq.incrementAndGet()}"
        )
    }

    /**
     * Speaks [text] and suspends until playback finishes, fails, or is cancelled.
     * Verifies language availability before speaking so Vietnamese text is never
     * accidentally read using an English voice.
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

        val languageReady = if (useVietnamese) {
            if (!_vietnameseAvailable.value) return false
            val langStatus = try {
                engine.setLanguage(Locale("vi", "VN"))
            } catch (_: Exception) {
                TextToSpeech.ERROR
            }
            if (langStatus < TextToSpeech.LANG_AVAILABLE) {
                _vietnameseAvailable.value = false
                return false
            }
            true
        } else {
            applyEnglishVoice(engine)
        }
        if (!languageReady) return false

        val utteranceId = "lexivact_await_${utteranceSeq.incrementAndGet()}"
        val deferred = CompletableDeferred<Boolean>()
        pendingUtterances[utteranceId] = deferred

        val resolvedRate = if (useVietnamese) {
            rate.coerceIn(0.5f, 1.5f)
        } else {
            (rate * _defaultSpeechRate.value).coerceIn(0.5f, 1.5f)
        }
        engine.setSpeechRate(resolvedRate)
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

    fun requestInstallVoiceData(context: Context) {
        val candidates = listOf(
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(Settings.ACTION_SETTINGS)
        )
        launchFirstAvailable(context, candidates)
    }

    fun openTtsSettings(context: Context) {
        val candidates = listOf(
            Intent("com.android.settings.TTS_SETTINGS"),
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
            Intent(Settings.ACTION_SETTINGS)
        )
        launchFirstAvailable(context, candidates)
    }

    fun shutdown() {
        isShutdown = true
        stop()
        val engine = tts
        tts = null
        voiceMap = emptyMap()
        engine?.shutdown()
    }

    private fun launchFirstAvailable(context: Context, candidates: List<Intent>) {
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

    private fun loadAccentPreference(): TtsAccentPreference {
        val raw = prefs.getString(KEY_ACCENT, null)
        return TtsAccentPreference.entries.firstOrNull { it.name == raw }
            ?: TtsAccentPreference.AUTO
    }

    private fun loadSavedVoiceName(): String? =
        prefs.getString(KEY_VOICE_NAME, null)?.takeIf { it.isNotBlank() }

    private fun loadDefaultSpeechRate(): Float =
        prefs.getFloat(KEY_SPEECH_RATE, 1.0f).coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)

    private fun formatLocaleFallbackLabel(locale: Locale): String = when (locale.country.uppercase(Locale.ROOT)) {
        "US" -> "Anh - Mỹ (US) • Hệ thống"
        "GB" -> "Anh - Anh (UK) • Hệ thống"
        "AU" -> "Anh - Úc (AU) • Hệ thống"
        "CA" -> "Anh - Canada (CA) • Hệ thống"
        else -> "Tiếng Anh (${locale.toLanguageTag()}) • Hệ thống"
    }

    private companion object {
        const val PREFS_NAME = "lexivact_tts_prefs"
        const val KEY_ACCENT = "tts_accent"
        const val KEY_VOICE_NAME = "tts_voice_name"
        const val KEY_SPEECH_RATE = "tts_speech_rate"
        const val MIN_SPEECH_RATE = 0.65f
        const val MAX_SPEECH_RATE = 1.35f
    }
}
