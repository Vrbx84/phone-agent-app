package com.alam.phoneagent.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

enum class VoiceMode(val label: String) {
    TAP("Tap"),
    LIVE("Live")
}

data class VoiceUiState(
    val mode: VoiceMode = VoiceMode.TAP,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val liveSessionActive: Boolean = false,
    val speakReplies: Boolean = true,
    val languageTag: String = "hi-IN",
    val partialText: String = "",
    val lastHeard: String = "",
    val audioLevel: Float = 0f,
    val errorText: String = ""
)

/**
 * Zero-cost built-in Android voice engine supporting BOTH:
 * - Tap-to-Talk (Push-to-Talk): single utterance capture, auto-stops
 * - Live Continuous Mode: hands-free listening loop with echo suppression during TTS
 *
 * Uses Android's built-in SpeechRecognizer (hi-IN / en-IN / en-US) and TextToSpeech.
 */
class VoiceController(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var restartRunnable: Runnable? = null

    private val _state = MutableStateFlow(
        VoiceUiState(
            mode = runCatching {
                VoiceMode.valueOf(prefs.getString(KEY_MODE, VoiceMode.TAP.name) ?: VoiceMode.TAP.name)
            }.getOrDefault(VoiceMode.TAP),
            speakReplies = prefs.getBoolean(KEY_SPEAK, true),
            languageTag = prefs.getString(KEY_LANG, "hi-IN") ?: "hi-IN"
        )
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    init {
        mainHandler.post {
            initTts()
        }
    }

    private fun initTts() {
        runCatching {
            tts = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    applyTtsLocale(_state.value.languageTag)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = true) }
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false) }
                            if (_state.value.liveSessionActive) {
                                scheduleRestart(350L)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false) }
                            if (_state.value.liveSessionActive) {
                                scheduleRestart(500L)
                            }
                        }
                    })
                }
            }
        }
    }

    private fun applyTtsLocale(tag: String) {
        val locale = Locale.forLanguageTag(tag)
        val res = tts?.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale("en", "IN"))
        }
        tts?.setSpeechRate(1.02f)
    }

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun setMode(mode: VoiceMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
        val wasLive = _state.value.liveSessionActive
        _state.update { it.copy(mode = mode, errorText = "") }
        if (mode == VoiceMode.TAP && wasLive) {
            stopAll()
        }
    }

    fun setSpeakReplies(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SPEAK, enabled).apply()
        _state.update { it.copy(speakReplies = enabled) }
        if (!enabled) stopSpeaking()
    }

    fun setLanguage(tag: String) {
        prefs.edit().putString(KEY_LANG, tag).apply()
        _state.update { it.copy(languageTag = tag) }
        if (ttsReady) applyTtsLocale(tag)
    }

    /**
     * Toggles listening depending on active VoiceMode:
     * - In TAP mode: starts/stops a single utterance
     * - In LIVE mode: starts/stops the continuous hands-free loop
     */
    fun toggleListening() {
        if (!hasAudioPermission()) {
            _state.update { it.copy(errorText = "Microphone permission needed") }
            return
        }
        if (_state.value.mode == VoiceMode.LIVE) {
            if (_state.value.liveSessionActive) {
                stopAll()
            } else {
                _state.update { it.copy(liveSessionActive = true, errorText = "") }
                startRecognizer()
            }
        } else {
            if (_state.value.isListening) {
                stopRecognizer()
            } else {
                stopSpeaking()
                startRecognizer()
            }
        }
    }

    fun startSingleTapListen() {
        if (!hasAudioPermission()) {
            _state.update { it.copy(errorText = "Microphone permission needed") }
            return
        }
        stopSpeaking()
        startRecognizer()
    }

    fun stopAll() {
        mainHandler.post {
            restartRunnable?.let { mainHandler.removeCallbacks(it) }
            restartRunnable = null
            _state.update {
                it.copy(
                    liveSessionActive = false,
                    isListening = false,
                    partialText = "",
                    audioLevel = 0f
                )
            }
            destroyRecognizer()
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _state.update { it.copy(isSpeaking = false) }
    }

    fun speak(text: String, force: Boolean = false) {
        if (!ttsReady) return
        if (!force && !_state.value.speakReplies) return
        val clean = text
            .replace(Regex("[*_`#\\[\\]▶⚡👁🛡✅⏹🧭🚫✔⚠🤖🔐]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(220)
        if (clean.isEmpty()) return

        mainHandler.post {
            // Suppress mic briefly so the app doesn't hear its own reply in Live mode
            if (_state.value.liveSessionActive && _state.value.isListening) {
                restartRunnable?.let { mainHandler.removeCallbacks(it) }
                destroyRecognizer()
                _state.update { it.copy(isListening = false, audioLevel = 0f) }
            }
            val id = UUID.randomUUID().toString()
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, id)
        }
    }

    fun release() {
        stopAll()
        mainHandler.post {
            runCatching { tts?.shutdown() }
            tts = null
        }
    }

    private fun stopRecognizer() {
        mainHandler.post {
            restartRunnable?.let { mainHandler.removeCallbacks(it) }
            restartRunnable = null
            destroyRecognizer()
            _state.update { it.copy(isListening = false, audioLevel = 0f) }
        }
    }

    private fun startRecognizer() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _state.update {
                    it.copy(
                        isListening = false,
                        liveSessionActive = false,
                        errorText = "Speech recognition service unavailable on this device"
                    )
                }
                return@post
            }

            if (_state.value.isSpeaking) {
                scheduleRestart(400L)
                return@post
            }

            destroyRecognizer()
            val lang = _state.value.languageTag
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.update { it.copy(isListening = true, errorText = "", partialText = "") }
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    _state.update { it.copy(audioLevel = norm) }
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _state.update { it.copy(isListening = false, audioLevel = 0f) }
                }

                override fun onError(error: Int) {
                    _state.update { it.copy(isListening = false, audioLevel = 0f) }
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> ""
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> ""
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission denied"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network error"
                        SpeechRecognizer.ERROR_AUDIO -> "Audio input error"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> ""
                        else -> ""
                    }
                    if (msg.isNotBlank()) {
                        _state.update { it.copy(errorText = msg) }
                    }

                    val fatal = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    if (!fatal && _state.value.liveSessionActive) {
                        scheduleRestart(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 700L else 400L)
                    } else if (fatal) {
                        _state.update { it.copy(liveSessionActive = false) }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val heard = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()

                    _state.update {
                        it.copy(
                            isListening = false,
                            audioLevel = 0f,
                            partialText = "",
                            lastHeard = heard.ifBlank { it.lastHeard }
                        )
                    }

                    if (heard.isNotBlank()) {
                        onTranscriptReady(heard)
                    }

                    if (_state.value.liveSessionActive && !_state.value.isSpeaking) {
                        scheduleRestart(450L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val part = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (part.isNotBlank()) {
                        _state.update { it.copy(partialText = part) }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }

            runCatching { sr.startListening(intent) }.onFailure { err ->
                _state.update {
                    it.copy(
                        isListening = false,
                        liveSessionActive = false,
                        errorText = err.message ?: "Failed to start mic"
                    )
                }
            }
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (_state.value.liveSessionActive && !_state.value.isSpeaking && !_state.value.isListening) {
                startRecognizer()
            }
        }
        restartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    companion object {
        private const val PREFS_NAME = "voice_settings"
        private const val KEY_MODE = "voice_mode"
        private const val KEY_SPEAK = "speak_replies"
        private const val KEY_LANG = "voice_lang"
    }
}
