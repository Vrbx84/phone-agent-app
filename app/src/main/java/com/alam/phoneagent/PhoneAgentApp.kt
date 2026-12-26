package com.alam.phoneagent

import android.app.Application
import android.provider.Settings
import com.alam.phoneagent.accessibility.TargetAppGuard
import com.alam.phoneagent.agent.AgentLoop
import com.alam.phoneagent.agent.ApprovalDecision
import com.alam.phoneagent.agent.FastCommandRouter
import com.alam.phoneagent.agent.RoutineStore
import com.alam.phoneagent.agent.TrustPreferences
import com.alam.phoneagent.llm.ProviderRepository
import com.alam.phoneagent.llm.UniversalLlmClient
import com.alam.phoneagent.mcp.McpConfigStore
import com.alam.phoneagent.mcp.McpToolExecutor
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

    lateinit var trustPreferences: TrustPreferences
        private set

    lateinit var routineStore: RoutineStore
        private set

    lateinit var agentLoop: AgentLoop
        private set

    lateinit var voiceController: VoiceController
        private set

    lateinit var mcpConfigStore: McpConfigStore
        private set

    lateinit var mcpToolExecutor: McpToolExecutor
        private set

    override fun onCreate() {
        super.onCreate()
        secureKeyStore = SecureKeyStore(this)
        providerRepository = ProviderRepository(this, secureKeyStore)
        llmClient = UniversalLlmClient()
        targetAppGuard = TargetAppGuard(this)
        trustPreferences = TrustPreferences(this)
        routineStore = RoutineStore(this)
        agentLoop = AgentLoop(
            this,
            providerRepository,
            llmClient,
            targetAppGuard,
            trustPreferences,
            routineStore
        )
        voiceController = VoiceController(this) { transcript ->
            handleVoiceCommand(transcript)
        }.also { vc ->
            vc.hasFastAudioStt = { findFastAudioProvider() != null }
            vc.fastAudioTranscribe = { wavBytes, langTag ->
                val target = findFastAudioProvider()
                if (target == null) {
                    Result.failure(IllegalStateException("No audio-capable API key configured"))
                } else {
                    llmClient.transcribeAudioWav(target.first, target.second, wavBytes, langTag)
                }
            }
        }
        agentLoop.onSpeakEvent = { message ->
            voiceController.speak(message)
        }
        agentLoop.onMediaLaunched = {
            voiceController.pauseForMediaLaunch()
        }
        mcpConfigStore = McpConfigStore(this, secureKeyStore)
        mcpToolExecutor = McpToolExecutor(
            context = this,
            targetAppGuard = targetAppGuard,
            trustPreferences = trustPreferences,
            agentLoop = agentLoop,
            configStore = mcpConfigStore
        )
    }

    fun handleVoiceCommand(rawTranscript: String) {
        val clean = rawTranscript.trim()
        if (clean.isEmpty()) return
        val low = clean.lowercase()

        // 1. Instant Stop / Dismiss commands (also dismisses stuck ask_user card!)
        if (STOP_WORDS.any { low == it || low.startsWith("$it ") }) {
            if (agentLoop.uiState.value.pendingQuestion != null) {
                agentLoop.cancelQuestion()
            }
            if (agentLoop.uiState.value.isRunning) agentLoop.stop("OK")
            else if (voiceController.state.value.liveSessionActive) voiceController.stopAll()
            return
        }

        // 2. Pause / Resume commands
        if (agentLoop.uiState.value.isRunning) {
            if (PAUSE_WORDS.any { low == it } && !agentLoop.uiState.value.isPaused) {
                agentLoop.togglePause()
                return
            }
            if (RESUME_WORDS.any { low == it } && agentLoop.uiState.value.isPaused) {
                agentLoop.togglePause()
                return
            }
        }

        // 3. Hands-free Safety Gate approval (supports "always" too!)
        if (agentLoop.uiState.value.pendingConfirmation != null) {
            when {
                ALWAYS_WORDS.any { low.contains(it) } -> {
                    agentLoop.decidePending(ApprovalDecision.ALLOW_ALWAYS_APP)
                    return
                }
                ALLOW_WORDS.any { low == it || low.contains(it) } -> {
                    agentLoop.decidePending(ApprovalDecision.ALLOW_ONCE)
                    return
                }
                DENY_WORDS.any { low == it || low.contains(it) } -> {
                    agentLoop.decidePending(ApprovalDecision.DENY)
                    return
                }
            }
        }

        // 4. Hands-free answer to agent's `ask_user` question
        if (agentLoop.uiState.value.pendingQuestion != null) {
            agentLoop.answerQuestion(clean)
            return
        }

        // 5. Instant local commands (scroll, back, home, settings) ALWAYS bypass slow steer()!
        if (FastCommandRouter.isInstantLocalCommand(clean)) {
            if (Settings.canDrawOverlays(this) && !FloatingBubbleService.isRunning.value) {
                FloatingBubbleService.start(this)
            }
            agentLoop.start(clean)
            return
        }

        // 6. Mid-task live steering
        if (agentLoop.uiState.value.isRunning) {
            agentLoop.steer(clean)
            return
        }

        // 7. Start a brand-new task
        if (Settings.canDrawOverlays(this) && !FloatingBubbleService.isRunning.value) {
            FloatingBubbleService.start(this)
        }
        agentLoop.start(clean)
    }

    /**
     * Picks the fastest configured audio-STT capable provider:
     * Groq Whisper (150ms!) -> Gemini Native (2.5-flash, no thinking) -> OpenAI Whisper -> OpenRouter Gemini
     */
    private fun findFastAudioProvider(): Pair<com.alam.phoneagent.llm.ApiProviderProfile, String>? {
        val candidates = providerRepository.getFailoverChain(includeBackups = true)
            .filter { (_, key) -> key.isNotBlank() }
            .filter { (p, _) -> llmClient.supportsDirectAudioStt(p) }
        if (candidates.isEmpty()) return null
        return candidates.minByOrNull { (p, _) ->
            val b = p.baseUrl.lowercase()
            when {
                b.contains("api.groq.com") -> 0
                p.protocol == com.alam.phoneagent.llm.ProviderProtocol.GEMINI_NATIVE -> 1
                b.contains("api.openai.com") -> 2
                else -> 3
            }
        }
    }

    companion object {
        private val STOP_WORDS = listOf(
            "stop", "cancel", "halt", "abort", "dismiss", "close", "quit", "never mind", "nevermind", "nothing",
            "ruko", "ruk jao", "ruk", "band karo", "band kar do", "bas karo", "bas",
            "chhod do", "chhodo", "rehne do", "hata do", "hatao", "kuch nahi", "nahi chahiye", "mat karo",
            "रुको", "रुक जाओ", "रुक", "बंद करो", "बंद कर दो", "बस करो", "बस",
            "छोड़ दो", "छोड़ो", "रहने दो", "हटा दो", "हटाओ", "कुछ नहीं", "नहीं चाहिए",
            "कैंसल", "कैंसिल", "बंद", "मत करो"
        )
        private val PAUSE_WORDS = listOf(
            "pause", "hold on", "wait", "thoda ruko", "ek minute", "पॉज़", "रोको", "थोड़ा रुको", "रुक थोड़ी देर"
        )
        private val RESUME_WORDS = listOf(
            "resume", "continue", "chalu karo", "chalte raho", "aage badho", "आगे बढ़ो", "चलते रहो", "शुरू", "चालू करो"
        )
        private val ALWAYS_WORDS = listOf("always", "hamesha", "हमेशा")
        private val ALLOW_WORDS = listOf(
            "allow", "approve", "confirm", "yes", "ok", "okay", "go ahead", "haan", "han", "hanji", "haan ji",
            "bilkul", "kar do", "theek hai", "sahi hai",
            "हाँ", "हां", "जी हाँ", "जी हां", "बिल्कुल", "बिलकुल", "कर दो", "ठीक है", "सही है", "अनुमति", "अलाउ"
        )
        private val DENY_WORDS = listOf(
            "deny", "reject", "no", "cancel", "nahi", "mat karo", "mat karna", "mana",
            "नहीं", "मत करो", "मत करना", "मना", "रद्द", "रद्द करो", "डिनाई"
        )
    }
}
