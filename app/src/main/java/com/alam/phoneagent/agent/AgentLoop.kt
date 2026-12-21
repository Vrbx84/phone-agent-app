package com.alam.phoneagent.agent

import android.content.Context
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.accessibility.GestureController
import com.alam.phoneagent.accessibility.ScreenCapture
import com.alam.phoneagent.accessibility.ScreenSnapshot
import com.alam.phoneagent.accessibility.TargetAppGuard
import com.alam.phoneagent.llm.ProviderRepository
import com.alam.phoneagent.llm.UniversalLlmClient
import com.alam.phoneagent.overlay.FloatingBubbleService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Skydive-inspired real-time agent loop:
 * Observe (Tree + Optional SoM Screenshot) -> Guard -> Decide (Any LLM API) ->
 * ConfirmPolicyGate -> Act (Tap Highlight / Show Highlight / Intent) -> Event-Driven Settle.
 * Supports mid-task live steering (`steer()`), Do vs Show modes, and instant red STOP.
 */
class AgentLoop(
    private val appContext: Context,
    private val providerRepo: ProviderRepository,
    private val llmClient: UniversalLlmClient,
    private val targetAppGuard: TargetAppGuard
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var runJob: Job? = null
    private val pendingGate = ConfirmPolicyGate.PendingGate()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile
    private var steeringNote: String = ""

    var onSpeakEvent: ((String) -> Unit)? = null

    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    fun setMode(mode: AgentMode) {
        _uiState.update { it.copy(mode = mode) }
    }

    fun setUseVisionSoM(enabled: Boolean) {
        _uiState.update { it.copy(useVisionSoM = enabled) }
    }

    fun setMaxSteps(steps: Int) {
        _uiState.update { it.copy(maxSteps = steps.coerceIn(5, 30)) }
    }

    fun approvePending(allowed: Boolean) {
        _uiState.update { it.copy(pendingConfirmation = null) }
        pendingGate.resolve(allowed)
    }

    /**
     * Skydive-style mid-task steering: lets the user redirect the agent on the fly
     * without canceling or losing progress.
     */
    fun steer(instruction: String) {
        val clean = instruction.trim()
        if (clean.isEmpty()) return
        steeringNote = clean
        log("🧭 Steering queued: \"$clean\"", LogKind.ACTION)
    }

    fun start(goal: String) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isEmpty()) {
            log("Please enter a task first.", LogKind.ERROR)
            return
        }

        val service = AgentAccessibilityService.instance
        if (service == null) {
            log("Accessibility Service is OFF. Enable it in Setup first.", LogKind.ERROR)
            return
        }

        val profile = providerRepo.getActiveProfile()
        if (profile == null) {
            log("No AI model/API configured. Add one in the Models tab.", LogKind.ERROR)
            return
        }
        val apiKey = providerRepo.getApiKey(profile.id)

        runJob?.cancel()
        pendingGate.cancel()
        steeringNote = ""

        _uiState.update {
            it.copy(
                isRunning = true,
                currentStep = 0,
                statusText = "Starting with ${profile.modelId}...",
                pausedReason = "",
                pendingConfirmation = null,
                lastGoal = cleanGoal,
                logs = emptyList()
            )
        }

        log("▶ Goal: $cleanGoal", LogKind.ACTION)
        log("🤖 Model: ${profile.name} (${profile.modelId}) · Mode: ${_uiState.value.mode.shortLabel}", LogKind.INFO)

        runJob = scope.launch {
            val history = mutableListOf<String>()
            val recentSignatures = ArrayDeque<String>()
            val maxSteps = _uiState.value.maxSteps
            val mode = _uiState.value.mode

            try {
                for (step in 1..maxSteps) {
                    _uiState.update {
                        it.copy(currentStep = step, statusText = "Step $step/$maxSteps · Observing screen...")
                    }

                    val snap = service.snapshot()
                    if (targetAppGuard.isBlocked(snap.packageName)) {
                        pauseForBlockedApp(snap.packageName)
                        return@launch
                    }

                    // Loop detection (stuck screen warning)
                    recentSignatures.addLast(snap.signature)
                    if (recentSignatures.size > 4) recentSignatures.removeFirst()
                    val stuckWarning = recentSignatures.size >= 3 &&
                        recentSignatures.takeLast(3).distinct().size == 1

                    val useVision = _uiState.value.useVisionSoM && profile.supportsVision
                    val screenshotB64 = if (useVision) {
                        ScreenCapture.captureBase64Jpeg(service, snap.nodes, drawSetOfMark = true)
                    } else null

                    val pendingSteer = steeringNote.also { steeringNote = "" }
                    val userPrompt = buildStepPrompt(
                        goal = cleanGoal,
                        step = step,
                        maxSteps = maxSteps,
                        mode = mode,
                        snap = snap,
                        history = history,
                        stuckWarning = stuckWarning,
                        steering = pendingSteer
                    )

                    _uiState.update { it.copy(statusText = "Step $step/$maxSteps · Thinking...") }

                    val result = llmClient.generate(
                        profile = profile,
                        apiKey = apiKey,
                        systemPrompt = SYSTEM_PROMPT,
                        userPrompt = userPrompt,
                        imageBase64Jpeg = screenshotB64
                    )

                    val resp = result.getOrElse { err ->
                        log("API Error: ${err.message}", LogKind.ERROR)
                        onSpeakEvent?.invoke("API error occurred.")
                        stop("API error")
                        return@launch
                    }

                    val action = parseAction(resp.text)
                    if (action == null) {
                        log("Unparseable model output: ${resp.text.take(160)}", LogKind.ERROR)
                        history.add("Step $step: INVALID_JSON (${resp.text.take(60)})")
                        continue
                    }

                    if (action.thought.isNotBlank()) {
                        log("Step $step (${resp.latencyMs}ms): ${action.thought}", LogKind.INFO)
                    }

                    if (action.action == "done") {
                        val summary = action.text.ifBlank { action.thought.ifBlank { "Task completed." } }
                        log("✅ Done: $summary", LogKind.DONE)
                        onSpeakEvent?.invoke(summary)
                        _uiState.update { it.copy(isRunning = false, statusText = "Done") }
                        return@launch
                    }

                    if (action.action == "fail") {
                        val reason = action.text.ifBlank { "Model reported task cannot proceed." }
                        log("⚠ Stopped: $reason", LogKind.ERROR)
                        _uiState.update { it.copy(isRunning = false, statusText = reason) }
                        return@launch
                    }

                    // Show Mode (Skydive Tutor): highlight ONLY — zero real clicks!
                    if (mode == AgentMode.SHOW) {
                        val target = action.nodeId?.let { snap.nodeById(it) }
                        val hx = target?.bounds?.centerX()?.toFloat() ?: action.x
                        val hy = target?.bounds?.centerY()?.toFloat() ?: action.y
                        if (hx != null && hy != null) {
                            val label = action.text.ifBlank { target?.label ?: "Tap here" }
                            FloatingBubbleService.instance?.showTapHighlight(
                                x = hx,
                                y = hy,
                                label = label,
                                isShowMode = true,
                                durationMs = 2600L
                            )
                            log("👁 Show Guide: highlighted \"$label\" at (${hx.toInt()}, ${hy.toInt()})", LogKind.DONE)
                            onSpeakEvent?.invoke("यहाँ टैप करें: $label")
                        } else {
                            val g = action.thought.ifBlank { action.text }
                            log("👁 Guide: $g", LogKind.DONE)
                            onSpeakEvent?.invoke(g)
                        }
                        _uiState.update { it.copy(isRunning = false, statusText = "Highlighted target (Show mode)") }
                        return@launch
                    }

                    // Safety Gate check before ANY action in DO mode
                    val targetNode = action.nodeId?.let { snap.nodeById(it) }
                    val targetLabel = targetNode?.label ?: action.app.ifBlank { action.url.ifBlank { action.action } }
                    val risk = ConfirmPolicyGate.evaluateRisk(action, targetLabel)

                    if (ConfirmPolicyGate.requiresUserApproval(risk)) {
                        log("🛡 Safety Gate triggered (${risk.label}): waiting for approval...", LogKind.SAFETY)
                        onSpeakEvent?.invoke("अनुमति चाहिए: ${risk.label}. बोलें हाँ या नहीं।")
                        _uiState.update {
                            it.copy(
                                statusText = "Waiting for confirmation (${risk.label})",
                                pendingConfirmation = PendingConfirmation(
                                    actionDescription = "${action.action}: ${action.thought.ifBlank { targetLabel }}",
                                    targetLabel = targetLabel,
                                    packageName = snap.packageName,
                                    risk = risk
                                )
                            )
                        }
                        val allowed = pendingGate.create().await()
                        if (!allowed) {
                            log("🚫 User denied action (${risk.label}). Stopping safely.", LogKind.SAFETY)
                            stop("Denied by user")
                            return@launch
                        }
                        log("✔ User approved action.", LogKind.SAFETY)
                    }

                    // Execute action + visual tap highlight
                    val beforeMs = System.currentTimeMillis()
                    val outcome = executeAction(service, snap, action)
                    log("⚡ $outcome", LogKind.ACTION)
                    history.add("Step $step: ${action.action}($targetLabel) -> $outcome")

                    // Event-driven UI settle (Skydive-style reactivity instead of fixed 2s sleep)
                    service.awaitUiSettle(beforeMs, maxWaitMs = 1500L)
                    delay(180L)
                }

                log("Reached max steps ($maxSteps). Stopping safely.", LogKind.SAFETY)
                _uiState.update { it.copy(isRunning = false, statusText = "Max steps reached") }
            } catch (_: CancellationException) {
                // Clean cancellation
            } catch (e: Exception) {
                log("Unexpected error: ${e.message}", LogKind.ERROR)
                _uiState.update { it.copy(isRunning = false, statusText = "Error: ${e.message}") }
            }
        }
    }

    fun stop(reason: String = "Stopped by user") {
        runJob?.cancel()
        runJob = null
        pendingGate.cancel()
        _uiState.update {
            it.copy(
                isRunning = false,
                statusText = reason,
                pendingConfirmation = null
            )
        }
        log("⏹ $reason", LogKind.SAFETY)
    }

    fun pauseForBlockedApp(pkg: String) {
        if (!_uiState.value.isRunning) return
        runJob?.cancel()
        runJob = null
        pendingGate.cancel()
        _uiState.update {
            it.copy(
                isRunning = false,
                pausedReason = "Blocked sensitive app: $pkg",
                statusText = "Paused (TargetAppGuard)",
                pendingConfirmation = null
            )
        }
        log("🛡 TargetAppGuard PAUSED automation on blocked app: $pkg", LogKind.SAFETY)
        onSpeakEvent?.invoke("सुरक्षा के लिए रुक गया हूँ।")
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList(), pausedReason = "") }
    }

    private suspend fun executeAction(
        service: AgentAccessibilityService,
        snap: ScreenSnapshot,
        action: AgentAction
    ): String {
        val bubble = FloatingBubbleService.instance
        return when (action.action.lowercase()) {
            "open_app" -> IntentActions.openApp(appContext, action.app.ifBlank { action.text })
            "open_url" -> IntentActions.openUrl(appContext, action.url.ifBlank { action.text })
            "open_settings" -> IntentActions.openSettings(appContext)
            "set_alarm" -> IntentActions.setAlarm(
                appContext,
                action.hour ?: 7,
                action.minute ?: 0,
                action.message.ifBlank { action.text }
            )
            "tap_node" -> {
                val node = action.nodeId?.let { snap.nodeById(it) }
                    ?: return "Node #${action.nodeId} not found"
                val x = node.bounds.centerX().toFloat()
                val y = node.bounds.centerY().toFloat()
                bubble?.showTapHighlight(x, y, node.label, isShowMode = false)
                delay(140L)
                val ok = GestureController.tap(service, x, y)
                if (ok) "Tapped [${node.id}] \"${node.label}\"" else "Tap failed"
            }
            "tap_xy" -> {
                val x = action.x ?: return "Missing x"
                val y = action.y ?: return "Missing y"
                bubble?.showTapHighlight(x, y, "Tap", isShowMode = false)
                delay(140L)
                val ok = GestureController.tap(service, x, y)
                if (ok) "Tapped (${x.toInt()}, ${y.toInt()})" else "Tap failed"
            }
            "long_press" -> {
                val node = action.nodeId?.let { snap.nodeById(it) }
                val x = node?.bounds?.centerX()?.toFloat() ?: action.x ?: return "Missing target"
                val y = node?.bounds?.centerY()?.toFloat() ?: action.y ?: return "Missing target"
                bubble?.showTapHighlight(x, y, "Hold", isShowMode = false)
                val ok = GestureController.longPress(service, x, y)
                if (ok) "Long-pressed (${x.toInt()}, ${y.toInt()})" else "Long-press failed"
            }
            "type" -> {
                if (action.nodeId != null) {
                    val node = snap.nodeById(action.nodeId)
                    if (node != null) {
                        GestureController.tap(service, node.bounds.centerX().toFloat(), node.bounds.centerY().toFloat())
                        delay(180L)
                    }
                }
                val ok = GestureController.setTextOnFocused(service, action.text)
                if (ok) "Typed \"${action.text.take(40)}\"" else "Could not find editable input"
            }
            "scroll" -> {
                val ok = GestureController.scroll(service, action.direction)
                if (ok) "Scrolled ${action.direction}" else "Scroll failed"
            }
            "back" -> if (GestureController.globalBack(service)) "Pressed Back" else "Back failed"
            "home" -> if (GestureController.globalHome(service)) "Pressed Home" else "Home failed"
            "recents" -> if (GestureController.globalRecents(service)) "Opened Recents" else "Recents failed"
            "notifications" -> if (GestureController.globalNotifications(service)) "Opened Notifications" else "Failed"
            "wait" -> {
                delay(900L)
                "Waited briefly"
            }
            else -> "Unknown action: ${action.action}"
        }
    }

    private fun buildStepPrompt(
        goal: String,
        step: Int,
        maxSteps: Int,
        mode: AgentMode,
        snap: ScreenSnapshot,
        history: List<String>,
        stuckWarning: Boolean,
        steering: String
    ): String = buildString {
        appendLine("USER GOAL: $goal")
        appendLine("MODE: ${mode.name} (${if (mode == AgentMode.SHOW) "Highlight only, pick the single element user should tap" else "Execute next best step"})")
        appendLine("STEP: $step / $maxSteps")
        if (steering.isNotBlank()) {
            appendLine("URGENT USER STEERING (follow this now): $steering")
        }
        if (stuckWarning) {
            appendLine("WARNING: Screen did not change for the last 3 steps. Try scrolling, pressing back, or a different element.")
        }
        if (history.isNotEmpty()) {
            appendLine("RECENT HISTORY:")
            history.takeLast(6).forEach { appendLine("- $it") }
        }
        appendLine("CURRENT SCREEN:")
        appendLine(snap.treeText)
    }

    private fun parseAction(raw: String): AgentAction? {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching {
            val o = JSONObject(cleaned.substring(start, end + 1))
            val riskStr = o.optString("risk", "SAFE").uppercase()
            val risk = runCatching { RiskLevel.valueOf(riskStr) }.getOrDefault(RiskLevel.SAFE)
            AgentAction(
                action = o.optString("action", "fail").lowercase(),
                thought = o.optString("thought", ""),
                nodeId = if (o.has("node_id") && !o.isNull("node_id")) o.optInt("node_id") else null,
                x = if (o.has("x") && !o.isNull("x")) o.optDouble("x").toFloat() else null,
                y = if (o.has("y") && !o.isNull("y")) o.optDouble("y").toFloat() else null,
                text = o.optString("text", ""),
                direction = o.optString("direction", "down"),
                app = o.optString("app", ""),
                url = o.optString("url", ""),
                hour = if (o.has("hour") && !o.isNull("hour")) o.optInt("hour") else null,
                minute = if (o.has("minute") && !o.isNull("minute")) o.optInt("minute") else null,
                message = o.optString("message", ""),
                risk = risk
            )
        }.getOrNull()
    }

    private fun log(message: String, kind: LogKind) {
        val entry = LogEntry(timeFmt.format(Date()), message, kind)
        _uiState.update { state ->
            state.copy(logs = (state.logs + entry).takeLast(120))
        }
    }

    companion object {
        private val SYSTEM_PROMPT = """
You are PhoneAgent, a fast, careful Android automation assistant modeled after real-time desktop agents.
Respond with ONLY a single valid JSON object. No markdown fences, no extra prose.

Available actions:
- {"thought":"...","action":"open_app","app":"YouTube","risk":"SAFE"}
- {"thought":"...","action":"open_url","url":"https://...","risk":"SAFE"}
- {"thought":"...","action":"set_alarm","hour":7,"minute":30,"message":"Wake up","risk":"SAFE"}
- {"thought":"...","action":"open_settings","risk":"SAFE"}
- {"thought":"...","action":"tap_node","node_id":5,"risk":"SAFE"}
- {"thought":"...","action":"tap_xy","x":540,"y":1200,"risk":"SAFE"}
- {"thought":"...","action":"long_press","node_id":5,"risk":"SAFE"}
- {"thought":"...","action":"type","node_id":3,"text":"query","risk":"SAFE"}
- {"thought":"...","action":"scroll","direction":"down|up|left|right","risk":"SAFE"}
- {"thought":"...","action":"back","risk":"SAFE"}
- {"thought":"...","action":"home","risk":"SAFE"}
- {"thought":"...","action":"wait","risk":"SAFE"}
- {"thought":"...","action":"done","text":"short result summary","risk":"SAFE"}
- {"thought":"...","action":"fail","text":"why blocked","risk":"SAFE"}

Rules:
1. Prefer fast intents (open_app, set_alarm, open_settings) over manual menu navigation.
2. Prefer tap_node using the indexed [ID] from CURRENT SCREEN (and numbered boxes if screenshot is attached).
3. Always declare accurate risk: MONEY, DELETE, EXTERNAL_SEND, SECURITY, or SAFE.
4. In SHOW mode, pick the single tap_node that answers the user's question ("where is ...?").
5. Never interact with banking, UPI, password, or OTP screens.
""".trimIndent()
    }
}
