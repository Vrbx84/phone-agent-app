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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class VoiceMode(val label: String) {
    TAP("Tap"),
    LIVE("Live")
}

data class VoiceUiState(
    val mode: VoiceMode = VoiceMode.TAP,
    val isListening: Boolean = false,
    val isVadStandby: Boolean = false,
    val isTranscribing: Boolean = false,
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
 * Skydive-grade zero-beep Android voice engine:
 * - **Live Mode (Continuous Silent Standby):** Uses a persistent AudioRecord VAD
 *   with 500ms pre-roll buffer (zero SpeechRecognizer silence-timeout loop, zero
 *   "tun-tun" chimes, zero mic on/off blinking!).
 *   - When an audio-capable API key (Groq Whisper / Gemini Flash / OpenAI / OpenRouter Gemini)
 *     is configured, transcribes WAV directly in ~150-450ms with zero clipping.
 *   - When no audio API key is present, stays silently in VAD Standby and triggers ONE
 *     chime-muted SpeechRecognizer capture ONLY when speech is actually detected.
 * - **Tap-to-Talk Mode:** Free zero-token one-shot Android SpeechRecognizer.
 * - **Media-Aware:** Quietly pauses into Media Standby while YouTube/music plays
 *   and automatically resumes silent Live Standby when leaving the media app.
 */
class VoiceController(
    private val context: Context,
    private val onTranscriptReady: (String) -> Unit
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Optional fast cloud STT bridge wired by PhoneAgentApp */
    var hasFastAudioStt: (() -> Boolean)? = null
    var fastAudioTranscribe: (suspend (ByteArray, String) -> Result<String>)? = null

    private var vadRecorder: ContinuousVadRecorder? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var unmuteRunnable: Runnable? = null
    private var resumeVadRunnable: Runnable? = null
    private var mutedStreams: Boolean = false
    private var savedNotifMuted: Boolean = false
    private var savedSysMuted: Boolean = false
    private var lastDestroyMs: Long = 0L
    private var lastSelfAudioMs: Long = 0L
    private var lastTranscriptText: String = ""
    private var lastTranscriptMs: Long = 0L
    private var activeForegroundPkg: String = ""
    private var pendingSrFallback: Boolean = false

    private val _state = MutableStateFlow(
        VoiceUiState(
            mode = runCatching {
                VoiceMode.valueOf(prefs.getString(KEY_MODE, VoiceMode.LIVE.name) ?: VoiceMode.LIVE.name)
            }.getOrDefault(VoiceMode.LIVE),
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
                            vadRecorder?.setPaused(true)
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false) }
                            if (_state.value.liveSessionActive && !_state.value.mediaStandby) {
                                scheduleResumeVad(350L)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.update { it.copy(isSpeaking = false) }
                            if (_state.value.liveSessionActive && !_state.value.mediaStandby) {
                                scheduleResumeVad(400L)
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
        if (inMediaApp && isExternalMediaPlaying()) {
            enterMediaStandby()
        } else if (!inMediaApp && _state.value.mediaStandby && !isExternalMediaPlaying()) {
            _state.update { it.copy(mediaStandby = false, errorText = "") }
            scheduleResumeVad(600L)
        }
    }

    /**
     * Quietly pauses VAD when launching YouTube/music so playback never conflicts
     * and video audio is never picked up as fake voice commands.
     */
    fun pauseForMediaLaunch() {
        if (!_state.value.liveSessionActive && !_state.value.isListening) return
        enterMediaStandby()
    }

    private fun isExternalMediaPlaying(): Boolean {
        if (System.currentTimeMillis() - lastSelfAudioMs < 1800L) return false
        return audioManager.isMusicActive && isMediaPackage(activeForegroundPkg)
    }

    private fun enterMediaStandby() {
        _state.update {
            it.copy(
                isListening = false,
                isVadStandby = false,
                isTranscribing = false,
                mediaStandby = true,
                partialText = "",
                audioLevel = 0f
            )
        }
        mainHandler.post {
            resumeVadRunnable?.let { mainHandler.removeCallbacks(it) }
            resumeVadRunnable = null
            stopVad()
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

        if (_state.value.mode == VoiceMode.LIVE) {
            if (_state.value.liveSessionActive && !_state.value.mediaStandby &&
                (_state.value.isVadStandby || _state.value.isListening)
            ) {
                stopAll()
            } else {
                stopSpeaking()
                _state.update {
                    it.copy(
                        liveSessionActive = true,
                        mediaStandby = false,
                        errorText = ""
                    )
                }
                startContinuousVad()
            }
        } else {
            if (_state.value.isListening) {
                stopRecognizer()
            } else {
                stopSpeaking()
                startRecognizerWithCooldown(suppressBeep = false)
            }
        }
    }

    fun stopAll() {
        mainHandler.post {
            resumeVadRunnable?.let { mainHandler.removeCallbacks(it) }
            resumeVadRunnable = null
            pendingSrFallback = false
            _state.update {
                it.copy(
                    liveSessionActive = false,
                    mediaStandby = false,
                    isVadStandby = false,
                    isTranscribing = false,
                    isListening = false,
                    partialText = "",
                    audioLevel = 0f
                )
            }
            stopVad()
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
            vadRecorder?.setPaused(true)
            lastSelfAudioMs = System.currentTimeMillis()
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

    // -------------------------------------------------------------------------
    // Continuous Silent AudioRecord VAD Engine (Live Mode — ZERO "tun-tun"!)
    // -------------------------------------------------------------------------

    private fun startContinuousVad() {
        mainHandler.post {
            if (!_state.value.liveSessionActive || _state.value.mediaStandby) return@post
            if (isExternalMediaPlaying()) {
                enterMediaStandby()
                return@post
            }
            destroyRecognizer()
            val existing = vadRecorder
            if (existing != null && existing.isRunning) {
                existing.setPaused(false)
                _state.update { it.copy(isVadStandby = true, isListening = false, errorText = "") }
                return@post
            }

            val rec = ContinuousVadRecorder(
                onAudioLevel = { level ->
                    _state.update { it.copy(audioLevel = level) }
                },
                onSpeechStateChanged = { speakingNow ->
                    _state.update { st ->
                        if (!st.liveSessionActive) st
                        else st.copy(
                            isListening = speakingNow,
                            isVadStandby = !speakingNow && !st.isTranscribing && !st.mediaStandby
                        )
                    }
                },
                onUtteranceReady = { wavBytes ->
                    handleVadUtterance(wavBytes)
                },
                onInitFailed = { reason ->
                    mainHandler.post {
                        _state.update {
                            it.copy(
                                isVadStandby = false,
                                isListening = false,
                                liveSessionActive = false,
                                errorText = reason
                            )
                        }
                    }
                }
            )
            vadRecorder = rec
            if (rec.start()) {
                _state.update { it.copy(isVadStandby = true, isListening = false, errorText = "") }
            }
        }
    }

    private fun stopVad() {
        val v = vadRecorder ?: return
        vadRecorder = null
        v.stop()
    }

    private fun scheduleResumeVad(delayMs: Long) {
        resumeVadRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            if (!_state.value.liveSessionActive || _state.value.mediaStandby || _state.value.isSpeaking) {
                return@Runnable
            }
            if (isExternalMediaPlaying()) {
                enterMediaStandby()
                return@Runnable
            }
            startContinuousVad()
        }
        resumeVadRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun handleVadUtterance(wavBytes: ByteArray) {
        val transcribe = fastAudioTranscribe
        val canCloudStt = (hasFastAudioStt?.invoke() == true) && transcribe != null

        if (canCloudStt && transcribe != null) {
            // Keep VAD quietly paused while transcribing (~150-450ms) — zero chimes!
            vadRecorder?.setPaused(true)
            _state.update { it.copy(isTranscribing = true, isVadStandby = false, isListening = false) }
            scope.launch {
                val res = transcribe(wavBytes, _state.value.languageTag)
                val heard = res.getOrNull()?.trim().orEmpty()
                if (heard.isNotBlank()) {
                    deliverTranscript(heard)
                } else if (res.isFailure) {
                    val msg = res.exceptionOrNull()?.message.orEmpty()
                    if (msg.isNotBlank()) {
                        _state.update { it.copy(errorText = msg.take(60)) }
                    }
                }
                _state.update {
                    it.copy(
                        isTranscribing = false,
                        isVadStandby = it.liveSessionActive && !it.mediaStandby && !it.isSpeaking
                    )
                }
                if (_state.value.liveSessionActive && !_state.value.mediaStandby && !_state.value.isSpeaking) {
                    if (isExternalMediaPlaying()) {
                        enterMediaStandby()
                    } else {
                        vadRecorder?.setPaused(false)
                    }
                }
            }
        } else {
            // Zero-key fallback: pause silent VAD and run ONE single-shot SpeechRecognizer capture
            // ONLY because the user actually spoke (never loops on silence!).
            mainHandler.post {
                if (!_state.value.liveSessionActive || _state.value.mediaStandby || pendingSrFallback) return@post
                pendingSrFallback = true
                stopVad()
                _state.update { it.copy(isVadStandby = false) }
                startRecognizer(suppressBeep = true)
            }
        }
    }

    private fun deliverTranscript(heard: String) {
        val cleaned = heard.trim().replace(Regex("^[.,!?।\"'`~-]+|[.,!?।\"'`~-]+$"), "").trim()
        val norm = cleaned.lowercase()
        // Filter out empty, 1-char noise, and common silence hallucinations from Whisper/Gemini
        if (norm.length < 2 || norm in PHANTOM_TRANSCRIPTS) return
        val now = System.currentTimeMillis()
        // Dedupe identical back-to-back phrases within 650ms so scroll never double-fires
        if (norm == lastTranscriptText && (now - lastTranscriptMs) < 650L) return
        lastTranscriptText = norm
        lastTranscriptMs = now
        _state.update {
            it.copy(
                lastHeard = cleaned,
                partialText = "",
                errorText = ""
            )
        }
        mainHandler.post { onTranscriptReady(cleaned) }
    }

    // -------------------------------------------------------------------------
    // One-Shot SpeechRecognizer (Tap-to-Talk & zero-key VAD fallback ONLY)
    // -------------------------------------------------------------------------

    private fun stopRecognizer() {
        mainHandler.post {
            destroyRecognizer()
            restoreSystemBeepStreams()
            pendingSrFallback = false
            _state.update { it.copy(isListening = false, audioLevel = 0f) }
        }
    }

    private fun startRecognizerWithCooldown(suppressBeep: Boolean) {
        if (recognizer != null) destroyRecognizer()
        val elapsed = System.currentTimeMillis() - lastDestroyMs
        val waitMs = (MIN_RECREATE_COOLDOWN_MS - elapsed).coerceAtLeast(0L)
        if (waitMs > 0L) {
            mainHandler.postDelayed({ startRecognizer(suppressBeep) }, waitMs)
        } else {
            startRecognizer(suppressBeep)
        }
    }

    private fun startRecognizer(suppressBeep: Boolean) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                pendingSrFallback = false
                _state.update {
                    it.copy(
                        isListening = false,
                        liveSessionActive = false,
                        errorText = "Speech recognition unavailable"
                    )
                }
                return@post
            }

            if (recognizer != null) {
                destroyRecognizer()
                mainHandler.postDelayed({ startRecognizer(suppressBeep) }, MIN_RECREATE_COOLDOWN_MS)
                return@post
            }

            if (suppressBeep && !isExternalMediaPlaying()) {
                muteSystemBeepStreamsTemporarily(2500L)
            }

            val lang = _state.value.languageTag
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.update { it.copy(isListening = true, mediaStandby = false, errorText = "", partialText = "") }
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
                    val fromFallback = pendingSrFallback
                    pendingSrFallback = false
                    _state.update { it.copy(isListening = false, audioLevel = 0f) }
                    scheduleUnmute(450L)
                    destroyRecognizer()

                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        _state.update {
                            it.copy(
                                liveSessionActive = false,
                                mediaStandby = false,
                                errorText = "Mic permission denied"
                            )
                        }
                        return
                    }
                    if (fromFallback && _state.value.liveSessionActive && !_state.value.mediaStandby) {
                        scheduleResumeVad(600L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val fromFallback = pendingSrFallback
                    pendingSrFallback = false
                    val heard = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()

                    scheduleUnmute(450L)
                    destroyRecognizer()
                    _state.update { it.copy(isListening = false, audioLevel = 0f, partialText = "") }

                    if (heard.isNotBlank()) {
                        deliverTranscript(heard)
                    }
                    if (fromFallback && _state.value.liveSessionActive && !_state.value.mediaStandby && !_state.value.isSpeaking) {
                        scheduleResumeVad(550L)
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
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }

            runCatching { sr.startListening(intent) }.onFailure { err ->
                pendingSrFallback = false
                restoreSystemBeepStreams()
                _state.update {
                    it.copy(
                        isListening = false,
                        errorText = err.message ?: "Failed to start mic"
                    )
                }
            }
        }
    }

    private fun muteSystemBeepStreamsTemporarily(maxHoldMs: Long = 1500L) {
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
            scheduleUnmute(maxHoldMs)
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

    private fun destroyRecognizer() {
        val old = recognizer ?: return
        recognizer = null
        lastDestroyMs = System.currentTimeMillis()
        runCatching {
            old.cancel()
            old.destroy()
        }
    }

    companion object {
        private const val PREFS_NAME = "voice_settings"
        private const val KEY_MODE = "voice_mode"
        private const val KEY_SPEAK = "speak_replies"
        private const val KEY_LANG = "voice_lang"
        private const val MIN_RECREATE_COOLDOWN_MS = 380L
        private val PHANTOM_TRANSCRIPTS = setOf(
            "thank you", "thanks", "thanks for watching", "thank you for watching",
            "subscribe", "please subscribe", "bye", "silence", "empty", "none",
            "you", "uh", "um", "hm", "hmm", "ah", "oh", "noise",
            "धन्यवाद", "शुक्रिया", "अलविदा", "सदस्यता लें"
        )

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
