package com.alam.phoneagent.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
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
    val mediaStandby: Boolean = false,
    val speakReplies: Boolean = false,
    val languageTag: String = "en-IN",
    val partialText: String = "",
    val lastHeard: String = "",
    val audioLevel: Float = 0f,
    val errorText: String = ""
)

/**
 * Zero-cost built-in Android voice engine with:
 * - Tap-to-Talk (Push-to-Talk) & Live Continuous modes
 * - Chime suppression: briefly mutes NOTIFICATION/SYSTEM streams around
 *   SpeechRecognizer start (never touches STREAM_MUSIC so media stays clear!)
 * - Media-playback awareness: pauses active mic polling into Standby whenever
 *   YouTube/Spotify/video/music plays so videos never stutter or pause
 * - Exponential backoff on consecutive silences (no annoying beep spam loops!)
 * - Auto Hindi (hi-IN) / English (en-IN) TTS locale matching
 */
class VoiceController(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var restartRunnable: Runnable? = null
    private var unmuteRunnable: Runnable? = null
    private var mutedStreams: Boolean = false
    private var savedNotifMuted: Boolean = false
    private var savedSysMuted: Boolean = false
    private var emptyRetries: Int = 0
    private var activeForegroundPkg: String = ""

    private val _state = MutableStateFlow(
        VoiceUiState(
            mode = runCatching {
                VoiceMode.valueOf(prefs.getString(KEY_MODE, VoiceMode.TAP.name) ?: VoiceMode.TAP.name)
            }.getOrDefault(VoiceMode.TAP),
            speakReplies = prefs.getBoolean(KEY_SPEAK, false),
            languageTag = prefs.getString(KEY_LANG, "en-IN") ?: "en-IN"
        )
    )
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    init {
        mainHandler.post { initTts() }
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
                            if (_state.value.liveSessionActive && !_state.value.mediaStandby) {
                                scheduleRestart(900L)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false) }
                            if (_state.value.liveSessionActive && !_state.value.mediaStandby) {
                                scheduleRestart(1200L)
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
        tts?.setSpeechRate(1.06f)
    }

    fun hasAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun onForegroundAppChanged(packageName: String) {
        activeForegroundPkg = packageName
        if (!_state.value.liveSessionActive) return

        val inMediaApp = isMediaPackage(packageName)
        if (inMediaApp || audioManager.isMusicActive) {
            enterMediaStandby()
        }
    }

    /**
     * Releases the microphone immediately when launching YouTube/media so video
     * playback starts cleanly with zero audio-focus conflict or beeps.
     */
    fun pauseForMediaLaunch() {
        if (!_state.value.liveSessionActive && !_state.value.isListening) return
        enterMediaStandby()
    }

    private fun enterMediaStandby() {
        _state.update {
            it.copy(
                isListening = false,
                mediaStandby = true,
                partialText = "",
                audioLevel = 0f
            )
        }
        mainHandler.post {
            restartRunnable?.let { mainHandler.removeCallbacks(it) }
            restartRunnable = null
            destroyRecognizer()
            restoreSystemBeepStreams()
        }
    }

    fun setMode(mode: VoiceMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
        val wasLive = _state.value.liveSessionActive
        _state.update { it.copy(mode = mode, errorText = "", mediaStandby = false) }
        if (mode == VoiceMode.TAP && wasLive) stopAll()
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

    fun toggleListening() {
        if (!hasAudioPermission()) {
            _state.update { it.copy(errorText = "Microphone permission needed") }
            return
        }
        emptyRetries = 0

        if (_state.value.mode == VoiceMode.LIVE) {
            if (_state.value.liveSessionActive && !_state.value.mediaStandby) {
                stopAll()
            } else {
                // If user manually taps mic during media standby, do ONE clean capture
                _state.update { it.copy(liveSessionActive = true, mediaStandby = false, errorText = "") }
                startRecognizer(suppressBeep = true)
            }
        } else {
            if (_state.value.isListening) {
                stopRecognizer()
            } else {
                stopSpeaking()
                startRecognizer(suppressBeep = false)
            }
        }
    }

    fun stopAll() {
        mainHandler.post {
            restartRunnable?.let { mainHandler.removeCallbacks(it) }
            restartRunnable = null
            emptyRetries = 0
            _state.update {
                it.copy(
                    liveSessionActive = false,
                    mediaStandby = false,
                    isListening = false,
                    partialText = "",
                    audioLevel = 0f
                )
            }
            destroyRecognizer()
            restoreSystemBeepStreams()
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _state.update { it.copy(isSpeaking = false) }
    }

    fun speak(text: String, force: Boolean = false) {
        if (!ttsReady) return
        if (!force && !_state.value.speakReplies) return
        // Avoid talking over active music/YouTube unless forced
        if (!force && audioManager.isMusicActive) return

        val clean = text
            .replace(Regex("[*_`#\\[\\]▶⚡👁🛡✅⏹🧭🚫✔⚠🤖🔐]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(200)
        if (clean.isEmpty()) return

        mainHandler.post {
            val hasDevanagari = clean.any { it in '\u0900'..'\u097F' }
            applyTtsLocale(
                if (hasDevanagari) "hi-IN" else _state.value.languageTag.let {
                    if (it == "hi-IN") "en-IN" else it
                }
            )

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
            restoreSystemBeepStreams()
            runCatching { tts?.shutdown() }
            tts = null
        }
    }

    private fun stopRecognizer() {
        mainHandler.post {
            restartRunnable?.let { mainHandler.removeCallbacks(it) }
            restartRunnable = null
            destroyRecognizer()
            restoreSystemBeepStreams()
            _state.update { it.copy(isListening = false, audioLevel = 0f) }
        }
    }

    private fun startRecognizer(suppressBeep: Boolean) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _state.update {
                    it.copy(
                        isListening = false,
                        liveSessionActive = false,
                        errorText = "Speech recognition unavailable"
                    )
                }
                return@post
            }

            if (_state.value.isSpeaking) {
                scheduleRestart(800L)
                return@post
            }

            destroyRecognizer()
            if (suppressBeep && !audioManager.isMusicActive) {
                muteSystemBeepStreamsTemporarily()
            }

            val lang = _state.value.languageTag
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.update { it.copy(isListening = true, mediaStandby = false, errorText = "", partialText = "") }
                    scheduleUnmute(250L)
                }

                override fun onBeginningOfSpeech() {
                    emptyRetries = 0
                }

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
                    scheduleUnmute(150L)

                    val fatal = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission denied"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network error"
                        SpeechRecognizer.ERROR_AUDIO -> "Audio input error"
                        else -> ""
                    }
                    if (msg.isNotBlank()) _state.update { it.copy(errorText = msg) }

                    if (fatal) {
                        _state.update { it.copy(liveSessionActive = false, mediaStandby = false) }
                        return
                    }

                    if (_state.value.liveSessionActive) {
                        // Never steal audio while media is playing or after repeated silences
                        if (audioManager.isMusicActive || isMediaPackage(activeForegroundPkg)) {
                            enterMediaStandby()
                            return
                        }
                        emptyRetries++
                        if (emptyRetries >= MAX_SILENT_RETRIES) {
                            // Calm standby instead of endless "tund-tund" beeping!
                            enterMediaStandby()
                            return
                        }
                        val backoff = when (emptyRetries) {
                            1 -> 1800L
                            2 -> 3500L
                            else -> 5500L
                        }
                        scheduleRestart(backoff)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val heard = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()

                    emptyRetries = 0
                    scheduleUnmute(150L)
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

                    if (_state.value.liveSessionActive && !_state.value.isSpeaking && !_state.value.mediaStandby) {
                        if (audioManager.isMusicActive || isMediaPackage(activeForegroundPkg)) {
                            enterMediaStandby()
                        } else {
                            scheduleRestart(1400L)
                        }
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val part = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (part.isNotBlank()) _state.update { it.copy(partialText = part) }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                // Longer silence windows reduce rapid timeout -> restart beep loops
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 6000L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }

            runCatching { sr.startListening(intent) }.onFailure { err ->
                restoreSystemBeepStreams()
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

    private fun muteSystemBeepStreamsTemporarily() {
        runCatching {
            if (!mutedStreams) {
                savedNotifMuted = audioManager.isStreamMute(AudioManager.STREAM_NOTIFICATION)
                savedSysMuted = audioManager.isStreamMute(AudioManager.STREAM_SYSTEM)
                if (!savedNotifMuted) {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
                }
                if (!savedSysMuted) {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
                }
                mutedStreams = true
            }
            scheduleUnmute(1200L)
        }
    }

    private fun scheduleUnmute(delayMs: Long) {
        unmuteRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable { restoreSystemBeepStreams() }
        unmuteRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun restoreSystemBeepStreams() {
        unmuteRunnable?.let { mainHandler.removeCallbacks(it) }
        unmuteRunnable = null
        if (!mutedStreams) return
        runCatching {
            if (!savedNotifMuted) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0)
            }
            if (!savedSysMuted) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
            }
        }
        mutedStreams = false
    }

    private fun scheduleRestart(delayMs: Long) {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (!_state.value.liveSessionActive || _state.value.mediaStandby || _state.value.isSpeaking || _state.value.isListening) {
                return@Runnable
            }
            if (audioManager.isMusicActive || isMediaPackage(activeForegroundPkg)) {
                enterMediaStandby()
                return@Runnable
            }
            startRecognizer(suppressBeep = true)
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
        private const val MAX_SILENT_RETRIES = 3

        val MEDIA_PACKAGES: Set<String> = setOf(
            "com.google.android.youtube",
            "app.revanced.android.youtube",
            "com.google.android.apps.youtube.music",
            "com.spotify.music",
            "com.netflix.mediaclient",
            "com.amazon.avod.thirdpartyclient",
            "in.startv.hotstar",
            "com.jio.media.jiobeats",
            "com.mxtech.videoplayer.ad",
            "org.videolan.vlc"
        )

        fun isMediaPackage(pkg: String?): Boolean {
            if (pkg.isNullOrBlank()) return false
            val low = pkg.lowercase()
            return MEDIA_PACKAGES.contains(low) || low.contains("youtube") || low.contains("spotify")
        }
    }
}
