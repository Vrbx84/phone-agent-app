package com.alam.phoneagent

import android.app.Application
import android.provider.Settings
import com.alam.phoneagent.accessibility.TargetAppGuard
import com.alam.phoneagent.agent.AgentLoop
import com.alam.phoneagent.agent.RoutineStore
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

    lateinit var routineStore: RoutineStore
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
        routineStore = RoutineStore(this)
        agentLoop = AgentLoop(this, providerRepository, llmClient, targetAppGuard, routineStore)
        voiceController = VoiceController(this) { transcript ->
            handleVoiceCommand(transcript)
        }
        agentLoop.onSpeakEvent = { message ->
            voiceController.speak(message)
        }
    }

    fun handleVoiceCommand(rawTranscript: String) {
        val clean = rawTranscript.trim()
        if (clean.isEmpty()) return
        val low = clean.lowercase()

        // 1. Instant Stop commands
        if (STOP_WORDS.any { low == it || low.startsWith("$it ") }) {
            if (agentLoop.uiState.value.isRunning) agentLoop.stop("Stopped by voice command")
            if (voiceController.state.value.liveSessionActive) voiceController.stopAll()
            voiceController.speak("रुक गया।")
            return
        }

        // 2. Pause / Resume commands
        if (agentLoop.uiState.value.isRunning) {
            if (PAUSE_WORDS.any { low == it } && !agentLoop.uiState.value.isPaused) {
                agentLoop.togglePause()
                voiceController.speak("पॉज़ कर दिया।")
                return
            }
            if (RESUME_WORDS.any { low == it } && agentLoop.uiState.value.isPaused) {
                agentLoop.togglePause()
                voiceController.speak("फिर शुरू कर दिया।")
                return
            }
        }

        // 3. Hands-free Safety Gate approval
        if (agentLoop.uiState.value.pendingConfirmation != null) {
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

        // 4. Hands-free answer to agent's `ask_user` question
        if (agentLoop.uiState.value.pendingQuestion != null) {
            agentLoop.answerQuestion(clean)
            voiceController.speak("ठीक है।")
            return
        }

        // 5. Mid-task live steering
        if (agentLoop.uiState.value.isRunning) {
            agentLoop.steer(clean)
            voiceController.speak("समझ गया।")
            return
        }

        // 6. Start a brand-new task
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
        private val PAUSE_WORDS = listOf("pause", "hold on", "wait", "पॉज़", "रोको")
        private val RESUME_WORDS = listOf("resume", "continue", "chalu karo", "आगे बढ़ो", "शुरू")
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
