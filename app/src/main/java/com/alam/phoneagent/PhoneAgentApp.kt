package com.alam.phoneagent

import android.app.Application
import android.provider.Settings
import com.alam.phoneagent.accessibility.TargetAppGuard
import com.alam.phoneagent.agent.AgentLoop
import com.alam.phoneagent.llm.ProviderRepository
import com.alam.phoneagent.llm.UniversalLlmClient
import com.alam.phoneagent.overlay.FloatingBubbleService
import com.alam.phoneagent.security.SecureKeyStore
import com.alam.phoneagent.voice.VoiceController

class PhoneAgentApp : Application() {

    lateinit var secureKeyStore: SecureKeyStore
        private set

    lateinit var providerRepository: ProviderRepository
        private set

    lateinit var llmClient: UniversalLlmClient
        private set

    lateinit var targetAppGuard: TargetAppGuard
        private set

    lateinit var agentLoop: AgentLoop
        private set

    lateinit var voiceController: VoiceController
        private set

    override fun onCreate() {
        super.onCreate()
        secureKeyStore = SecureKeyStore(this)
        providerRepository = ProviderRepository(this, secureKeyStore)
        llmClient = UniversalLlmClient()
        targetAppGuard = TargetAppGuard(this)
        agentLoop = AgentLoop(this, providerRepository, llmClient, targetAppGuard)
        voiceController = VoiceController(this) { transcript ->
            handleVoiceCommand(transcript)
        }
        // Wire TTS voice callbacks for completion, safety gates & errors
        agentLoop.onSpeakEvent = { message ->
            voiceController.speak(message)
        }
    }

    /**
     * Routes hands-free voice transcripts intelligently:
     * - "stop" / "ruko" / "band karo" -> immediate kill switch
     * - Pending Safety Gate: "allow"/"haan" or "deny"/"nahi"
     * - Running task -> mid-task live steering
     * - Idle -> starts the new task (and opens floating bubble if granted)
     */
    fun handleVoiceCommand(rawTranscript: String) {
        val clean = rawTranscript.trim()
        if (clean.isEmpty()) return
        val low = clean.lowercase()

        // 1. Instant Stop commands (English + Hindi/Hinglish)
        val isStop = STOP_WORDS.any { low == it || low.startsWith("$it ") }
        if (isStop) {
            if (agentLoop.uiState.value.isRunning) {
                agentLoop.stop("Stopped by voice command")
            }
            if (voiceController.state.value.liveSessionActive) {
                voiceController.stopAll()
            }
            voiceController.speak("रुक गया।")
            return
        }

        // 2. Hands-free Safety Gate approval / denial
        val pending = agentLoop.uiState.value.pendingConfirmation
        if (pending != null) {
            when {
                ALLOW_WORDS.any { low == it || low.contains(it) } -> {
                    agentLoop.approvePending(true)
                    voiceController.speak("अनुमति दे दी।")
                    return
                }
                DENY_WORDS.any { low == it || low.contains(it) } -> {
                    agentLoop.approvePending(false)
                    voiceController.speak("रद्द कर दिया।")
                    return
                }
            }
        }

        // 3. Mid-task steering when already running
        if (agentLoop.uiState.value.isRunning) {
            agentLoop.steer(clean)
            voiceController.speak("समझ गया, बदलाव जोड़ दिया।")
            return
        }

        // 4. Otherwise launch a new task
        if (Settings.canDrawOverlays(this) && !FloatingBubbleService.isRunning.value) {
            FloatingBubbleService.start(this)
        }
        agentLoop.start(clean)
    }

    companion object {
        private val STOP_WORDS = listOf(
            "stop", "cancel", "halt", "abort",
            "ruko", "ruk jao", "band karo", "bas karo",
            "रुको", "रुक जाओ", "बंद करो", "बस करो"
        )
        private val ALLOW_WORDS = listOf(
            "allow", "approve", "confirm", "yes", "ok", "haan", "han", "kar do", "theek hai",
            "हाँ", "हां", "कर दो", "ठीक है", "अनुमति"
        )
        private val DENY_WORDS = listOf(
            "deny", "reject", "no", "cancel", "nahi", "mat karo",
            "नहीं", "मत करो", "रद्द"
        )
    }
}
