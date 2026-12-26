package com.alam.phoneagent.mcp

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.accessibility.GestureController
import com.alam.phoneagent.accessibility.ScreenCapture
import com.alam.phoneagent.accessibility.ScreenSnapshot
import com.alam.phoneagent.accessibility.TargetAppGuard
import com.alam.phoneagent.accessibility.UiNodeItem
import com.alam.phoneagent.agent.AgentLoop
import com.alam.phoneagent.agent.ConfirmPolicyGate
import com.alam.phoneagent.agent.IntentActions
import com.alam.phoneagent.agent.TrustPreferences
import com.alam.phoneagent.overlay.FloatingBubbleService
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class McpToolResult(
    val content: JSONArray,
    val isError: Boolean = false,
    val summary: String = ""
) {
    fun toJson(): JSONObject = JSONObject()
        .put("content", content)
        .put("isError", isError)

    companion object {
        fun text(message: String, isError: Boolean = false, summary: String = message): McpToolResult {
            val content = JSONArray().put(
                JSONObject()
                    .put("type", "text")
                    .put("text", message)
            )
            return McpToolResult(content = content, isError = isError, summary = summary)
        }

        fun imageAndText(base64Jpeg: String, metaText: String): McpToolResult {
            val content = JSONArray()
                .put(
                    JSONObject()
                        .put("type", "image")
                        .put("data", base64Jpeg)
                        .put("mimeType", "image/jpeg")
                )
                .put(
                    JSONObject()
                        .put("type", "text")
                        .put("text", metaText)
                )
            return McpToolResult(content = content, isError = false, summary = metaText)
        }
    }
}

/**
 * Executes MCP tool calls through PhoneAgent's existing no-root AccessibilityService,
 * ScreenCapture, IntentActions, TargetAppGuard, and TrustPreferences.
 */
class McpToolExecutor(
    private val context: Context,
    private val targetAppGuard: TargetAppGuard,
    private val trustPreferences: TrustPreferences,
    private val agentLoop: AgentLoop,
    private val configStore: McpConfigStore
) {
    @Volatile
    private var lastSnapshot: ScreenSnapshot? = null

    suspend fun execute(name: String, args: JSONObject): McpToolResult {
        val result = try {
            when (name) {
                "phone_status" -> toolStatus()
                "phone_get_screen" -> toolGetScreen()
                "phone_screenshot" -> toolScreenshot(args)
                "phone_tap" -> toolTap(args)
                "phone_double_tap" -> toolDoubleTap(args)
                "phone_long_press" -> toolLongPress(args)
                "phone_swipe" -> toolSwipe(args)
                "phone_scroll" -> toolScroll(args)
                "phone_type" -> toolType(args)
                "phone_press_enter" -> toolPressEnter(args)
                "phone_global_action" -> toolGlobalAction(args)
                "phone_open_app" -> toolOpenApp(args)
                "phone_list_apps" -> toolListApps(args)
                "phone_intent_action" -> toolIntentAction(args)
                "phone_find_and_tap" -> toolFindAndTap(args)
                "phone_wait_for_text" -> toolWaitForText(args)
                "phone_batch_actions" -> toolBatchActions(args)
                "phone_run_task" -> toolRunTask(args)
                else -> McpToolResult.text("Unknown tool: $name", isError = true)
            }
        } catch (e: Exception) {
            McpToolResult.text("Tool error ($name): ${e.message ?: e.javaClass.simpleName}", isError = true)
        }
        configStore.recordCall(name, !result.isError, result.summary.ifBlank { if (result.isError) "error" else "ok" })
        return result
    }

    private fun requireService(): AgentAccessibilityService? = AgentAccessibilityService.instance

    private fun checkActiveGuard(service: AgentAccessibilityService): String? {
        val pkg = service.rootInActiveWindow?.packageName?.toString()
            ?: AgentAccessibilityService.activePackage.value
        return if (targetAppGuard.isBlocked(pkg)) {
            "Blocked by TargetAppGuard (protected app: $pkg)"
        } else null
    }

    private fun resolveTarget(
        service: AgentAccessibilityService,
        args: JSONObject
    ): Pair<UiNodeItem?, Pair<Float, Float>?> {
        if (args.has("node_id") && !args.isNull("node_id")) {
            val nodeId = args.optInt("node_id", -1)
            if (nodeId > 0) {
                val cached = lastSnapshot
                val currentPkg = service.rootInActiveWindow?.packageName?.toString()
                    ?: AgentAccessibilityService.activePackage.value
                val snap = if (cached != null &&
                    cached.packageName == currentPkg &&
                    System.currentTimeMillis() - cached.timestampMs < 8_000L
                ) {
                    cached
                } else {
                    service.snapshot().also { lastSnapshot = it }
                }
                val item = snap.nodeById(nodeId)
                if (item != null) {
                    return item to (item.bounds.centerX().toFloat() to item.bounds.centerY().toFloat())
                }
                return null to null
            }
        }
        if (args.has("x") && args.has("y") && !args.isNull("x") && !args.isNull("y")) {
            return null to (args.optDouble("x").toFloat() to args.optDouble("y").toFloat())
        }
        return null to null
    }

    private fun toolStatus(): McpToolResult {
        val service = AgentAccessibilityService.instance
        val dm = context.resources.displayMetrics
        val pkg = service?.rootInActiveWindow?.packageName?.toString()
            ?: AgentAccessibilityService.activePackage.value.ifBlank { "unknown" }
        val json = JSONObject()
            .put("accessibility_connected", service != null)
            .put("sdk_int", Build.VERSION.SDK_INT)
            .put("screenshot_supported", Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            .put("active_package", pkg)
            .put("active_package_blocked", targetAppGuard.isBlocked(pkg))
            .put("screen_width", dm.widthPixels)
            .put("screen_height", dm.heightPixels)
            .put("overlay_granted", Settings.canDrawOverlays(context))
            .put("bubble_running", FloatingBubbleService.isRunning.value)
            .put("target_app_guard_enabled", targetAppGuard.isEnabled.value)
            .put("allow_phone_dialer", trustPreferences.allowPhoneDialer.value)
            .put("agent_running", agentLoop.uiState.value.isRunning)
            .put("agent_status", agentLoop.uiState.value.statusText)
        return McpToolResult.text(
            json.toString(2),
            summary = "a11y=${service != null} pkg=$pkg"
        )
    }

    private fun toolGetScreen(): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF. Enable PhoneAgent in Android Accessibility settings.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val snap = service.snapshot()
        if (targetAppGuard.isBlocked(snap.packageName)) {
            return McpToolResult.text("Blocked by TargetAppGuard (protected app: ${snap.packageName})", isError = true)
        }
        lastSnapshot = snap
        return McpToolResult.text(
            snap.treeText,
            summary = "${snap.packageName} (${snap.nodes.size} nodes)"
        )
    }

    private suspend fun toolScreenshot(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return McpToolResult.text("Screenshots require Android 11+ (API 30+).", isError = true)
        }
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val snap = service.snapshot().also { lastSnapshot = it }
        if (targetAppGuard.isBlocked(snap.packageName)) {
            return McpToolResult.text("Blocked by TargetAppGuard (protected app: ${snap.packageName})", isError = true)
        }
        val som = args.optBoolean("set_of_mark", true)
        val maxWidth = args.optInt("max_width", 540).coerceIn(320, 1080)
        val b64 = ScreenCapture.captureBase64Jpeg(
            service = service,
            nodes = snap.nodes,
            drawSetOfMark = som,
            maxWidthPx = maxWidth
        ) ?: return McpToolResult.text(
            "Screenshot failed (screen may be FLAG_SECURE, e.g. banking/DRM app, or service throttled).",
            isError = true
        )
        return McpToolResult.imageAndText(
            base64Jpeg = b64,
            metaText = "APP: ${snap.packageName} | SCREEN: ${snap.screenWidth}x${snap.screenHeight} | ELEMENTS: ${snap.nodes.size} | SoM: $som"
        )
    }

    private fun resolveWaitMs(args: JSONObject, defaultMs: Int = DEFAULT_WAIT_MS): Long =
        args.optInt("wait_ms", defaultMs).coerceIn(0, 3000).toLong()

    private fun withOptionalScreen(
        message: String,
        isError: Boolean,
        args: JSONObject,
        service: AgentAccessibilityService? = AgentAccessibilityService.instance,
        summary: String = message
    ): McpToolResult {
        if (!args.optBoolean("include_screen", false) || service == null) {
            return McpToolResult.text(message, isError = isError, summary = summary)
        }
        val guardMsg = checkActiveGuard(service)
        if (guardMsg != null) {
            return McpToolResult.text("$message\n\n--- SCREEN ---\n$guardMsg", isError = isError, summary = summary)
        }
        val snap = service.snapshot().also { lastSnapshot = it }
        val screenPart = if (targetAppGuard.isBlocked(snap.packageName)) {
            "Blocked by TargetAppGuard (protected app: ${snap.packageName})"
        } else {
            snap.treeText
        }
        return McpToolResult.text(
            "$message\n\n--- SCREEN ---\n$screenPart",
            isError = isError,
            summary = summary
        )
    }

    private fun findMatchingNode(nodes: List<UiNodeItem>, query: String): UiNodeItem? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        return nodes.firstOrNull {
            !it.isPassword && (
                it.text.trim().lowercase() == q ||
                    it.contentDesc.trim().lowercase() == q
                )
        } ?: nodes.firstOrNull {
            !it.isPassword && (
                it.text.lowercase().contains(q) ||
                    it.contentDesc.lowercase().contains(q) ||
                    it.resourceId.substringAfterLast("/").lowercase().contains(q)
                )
        }
    }

    private suspend fun toolTap(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val (item, coords) = resolveTarget(service, args)
        if (coords == null) {
            return McpToolResult.text("Provide a valid node_id (from phone_get_screen) or (x, y) coordinates.", isError = true)
        }
        if (item?.isPassword == true) {
            return McpToolResult.text("Refused: tapping password input is allowed manually only.", isError = true)
        }
        val (x, y) = coords
        val label = args.optString("label").ifBlank { item?.label ?: "tap" }
        FloatingBubbleService.instance?.showTapHighlight(x, y, label, isShowMode = false)
        val before = System.currentTimeMillis()
        val ok = if (item != null) {
            GestureController.clickNodeOrGesture(service, item)
        } else {
            GestureController.tap(service, x, y)
        }
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Tapped $label at (${x.toInt()}, ${y.toInt()})" else "Tap failed at (${x.toInt()}, ${y.toInt()})"
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolDoubleTap(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val (item, coords) = resolveTarget(service, args)
        if (coords == null) {
            return McpToolResult.text("Provide a valid node_id or (x, y) coordinates.", isError = true)
        }
        val (x, y) = coords
        FloatingBubbleService.instance?.showTapHighlight(x, y, item?.label ?: "2x tap", isShowMode = false)
        val before = System.currentTimeMillis()
        val ok = GestureController.doubleTap(service, x, y)
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Double-tapped (${x.toInt()}, ${y.toInt()})" else "Double-tap failed"
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolLongPress(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val (item, coords) = resolveTarget(service, args)
        if (coords == null) {
            return McpToolResult.text("Provide a valid node_id or (x, y) coordinates.", isError = true)
        }
        val (x, y) = coords
        FloatingBubbleService.instance?.showTapHighlight(x, y, item?.label ?: "hold", isShowMode = false)
        val before = System.currentTimeMillis()
        val ok = GestureController.longPress(service, x, y)
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Long-pressed (${x.toInt()}, ${y.toInt()})" else "Long-press failed"
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolSwipe(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val x1 = args.optDouble("x1").toFloat()
        val y1 = args.optDouble("y1").toFloat()
        val x2 = args.optDouble("x2").toFloat()
        val y2 = args.optDouble("y2").toFloat()
        val dur = args.optLong("duration_ms", 290L).coerceIn(90L, 1400L)
        FloatingBubbleService.instance?.dragCursor(x1, y1, x2, y2, "swipe", dur)
        val before = System.currentTimeMillis()
        val ok = GestureController.swipe(service, x1, y1, x2, y2, dur)
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Swiped (${x1.toInt()},${y1.toInt()}) -> (${x2.toInt()},${y2.toInt()})" else "Swipe failed"
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolScroll(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val dir = args.optString("direction", "down").lowercase()
        val dm = service.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val h = dm.heightPixels.toFloat()
        val w = dm.widthPixels.toFloat()
        val (x1, y1, x2, y2) = when (dir) {
            "up" -> listOf(cx, h * 0.28f, cx, h * 0.74f)
            "left" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f)
            "right" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f)
            else -> listOf(cx, h * 0.72f, cx, h * 0.24f)
        }
        FloatingBubbleService.instance?.dragCursor(x1, y1, x2, y2, "scroll $dir", 220L)
        val before = System.currentTimeMillis()
        val ok = GestureController.scroll(service, dir)
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Scrolled $dir" else "Scroll $dir failed"
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolType(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }

        val text = args.optString("text")
        if (text.isEmpty()) {
            return McpToolResult.text("text parameter is required.", isError = true)
        }
        val pressEnter = args.optBoolean("press_enter", false)
        val (item, _) = resolveTarget(service, args)
        if (item?.isPassword == true) {
            return McpToolResult.text("Blocked: refusing to type into a password field.", isError = true)
        }
        val focusedInput = service.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
        if (item == null && focusedInput?.isPassword == true) {
            return McpToolResult.text("Blocked: focused field is a password field.", isError = true)
        }
        val before = System.currentTimeMillis()
        val ok = GestureController.setTextOnNodeOrFocused(service, item, text, pressEnter)
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Typed ${text.length} chars${if (pressEnter) " + enter" else ""}" else "No editable field found."
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolPressEnter(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }
        val before = System.currentTimeMillis()
        val ok = GestureController.pressEnterOnFocused(service)
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Pressed IME enter" else "IME enter failed or unsupported (< Android 11)."
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolGlobalAction(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        val action = args.optString("action").lowercase()
        val before = System.currentTimeMillis()
        val ok = when (action) {
            "back" -> GestureController.globalBack(service)
            "home" -> GestureController.globalHome(service)
            "recents" -> GestureController.globalRecents(service)
            "notifications" -> GestureController.globalNotifications(service)
            "quick_settings" -> GestureController.globalQuickSettings(service)
            else -> return McpToolResult.text("Invalid global action: $action", isError = true)
        }
        val waitMs = resolveWaitMs(args)
        if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
        val msg = if (ok) "Executed global action: $action" else "Global action failed: $action"
        return withOptionalScreen(msg, !ok, args, service)
    }

    private suspend fun toolOpenApp(args: JSONObject): McpToolResult {
        val query = args.optString("app").trim()
        if (query.isEmpty()) return McpToolResult.text("app parameter is required.", isError = true)

        if (!trustPreferences.allowPhoneDialer.value && ConfirmPolicyGate.isPhoneAppName(query)) {
            return McpToolResult.text(
                "Blocked: Phone/Dialer/Contacts auto-open is disabled in PhoneAgent Control → Safety.",
                isError = true
            )
        }
        val resolvedPkg = resolvePackageName(query)
        if (resolvedPkg != null && targetAppGuard.isBlocked(resolvedPkg)) {
            return McpToolResult.text(
                "Blocked by TargetAppGuard (protected app: $resolvedPkg)",
                isError = true
            )
        }
        val before = System.currentTimeMillis()
        val msg = IntentActions.openApp(context, resolvedPkg ?: query)
        val isErr = msg.startsWith("App not found") || msg.startsWith("Empty")
        val waitMs = resolveWaitMs(args, defaultMs = 0)
        val service = AgentAccessibilityService.instance
        if (!isErr && service != null && (waitMs > 0L || args.optBoolean("include_screen", false))) {
            service.awaitUiSettle(before, maxWaitMs = if (waitMs > 0L) waitMs else 600L)
        }
        return withOptionalScreen(msg, isErr, args, service)
    }

    private suspend fun toolFindAndTap(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        val query = args.optString("text").trim()
        if (query.isEmpty()) return McpToolResult.text("text parameter is required.", isError = true)

        val autoScroll = args.optBoolean("auto_scroll", false)
        val maxScrolls = args.optInt("max_scrolls", 3).coerceIn(1, 8)
        val attempts = if (autoScroll) maxScrolls + 1 else 1

        for (i in 0 until attempts) {
            checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }
            val snap = service.snapshot().also { lastSnapshot = it }
            if (targetAppGuard.isBlocked(snap.packageName)) {
                return McpToolResult.text("Blocked by TargetAppGuard (protected app: ${snap.packageName})", isError = true)
            }
            val match = findMatchingNode(snap.nodes, query)
            if (match != null) {
                val x = match.bounds.centerX().toFloat()
                val y = match.bounds.centerY().toFloat()
                FloatingBubbleService.instance?.showTapHighlight(x, y, match.label, isShowMode = false)
                val before = System.currentTimeMillis()
                val ok = GestureController.clickNodeOrGesture(service, match)
                val waitMs = resolveWaitMs(args)
                if (ok && waitMs > 0L) service.awaitUiSettle(before, maxWaitMs = waitMs)
                val msg = if (ok) {
                    "Found & tapped \"${match.label}\" [${match.id}] at (${x.toInt()}, ${y.toInt()})"
                } else {
                    "Found \"${match.label}\" but tap failed"
                }
                return withOptionalScreen(msg, !ok, args, service)
            }
            if (i < attempts - 1) {
                val before = System.currentTimeMillis()
                GestureController.scroll(service, "down")
                service.awaitUiSettle(before, maxWaitMs = 240L)
            }
        }
        return withOptionalScreen("Element matching \"$query\" not found.", true, args, service)
    }

    private suspend fun toolWaitForText(args: JSONObject): McpToolResult {
        val service = requireService()
            ?: return McpToolResult.text("AccessibilityService is OFF.", isError = true)
        val query = args.optString("text").trim()
        if (query.isEmpty()) return McpToolResult.text("text parameter is required.", isError = true)

        val timeoutMs = args.optInt("timeout_ms", 4000).coerceIn(300, 15000).toLong()
        val pollMs = args.optInt("poll_ms", 120).coerceIn(60, 1000).toLong()
        val start = System.currentTimeMillis()

        while (System.currentTimeMillis() - start <= timeoutMs) {
            checkActiveGuard(service)?.let { return McpToolResult.text(it, isError = true) }
            val snap = service.snapshot().also { lastSnapshot = it }
            if (targetAppGuard.isBlocked(snap.packageName)) {
                return McpToolResult.text("Blocked by TargetAppGuard (protected app: ${snap.packageName})", isError = true)
            }
            val hit = findMatchingNode(snap.nodes, query)
            if (hit != null) {
                val elapsed = System.currentTimeMillis() - start
                val msg = "Found \"${hit.label}\" [${hit.id}] in ${elapsed}ms"
                return withOptionalScreen(msg, false, args, service, summary = "found \"$query\" (${elapsed}ms)")
            }
            delay(pollMs)
        }
        return withOptionalScreen("Timed out after ${timeoutMs}ms waiting for \"$query\".", true, args, service)
    }

    private suspend fun toolBatchActions(args: JSONObject): McpToolResult {
        val arr = args.optJSONArray("actions")
            ?: return McpToolResult.text("actions array is required.", isError = true)
        if (arr.length() == 0) return McpToolResult.text("actions array is empty.", isError = true)

        val stopOnError = args.optBoolean("stop_on_error", true)
        val count = arr.length().coerceAtMost(MAX_BATCH_STEPS)
        val lines = mutableListOf<String>()
        var anyError = false
        val started = System.currentTimeMillis()

        for (i in 0 until count) {
            val step = arr.optJSONObject(i)
            val toolName = step?.optString("tool")?.trim().orEmpty()
            val stepArgs = step?.optJSONObject("arguments") ?: JSONObject()

            if (toolName.isEmpty()) {
                anyError = true
                lines += "${i + 1}. ERROR: missing tool name"
                if (stopOnError) break
                continue
            }
            if (toolName == "phone_batch_actions") {
                anyError = true
                lines += "${i + 1}. ERROR: nested phone_batch_actions is disallowed"
                if (stopOnError) break
                continue
            }
            if (toolName == "wait") {
                val ms = stepArgs.optInt("ms", 300).coerceIn(0, 5000).toLong()
                delay(ms)
                lines += "${i + 1}. wait(${ms}ms): OK"
                continue
            }

            val res = execute(toolName, stepArgs)
            val firstText = res.content.optJSONObject(0)?.optString("text").orEmpty().replace("\n", " ").take(120)
            lines += "${i + 1}. $toolName: ${if (res.isError) "ERR" else "OK"} — $firstText"
            if (res.isError) {
                anyError = true
                if (stopOnError) break
            }
        }

        val elapsed = System.currentTimeMillis() - started
        val msg = "Batch done (${lines.size}/$count steps in ${elapsed}ms):\n" + lines.joinToString("\n")
        return withOptionalScreen(
            msg,
            anyError && stopOnError,
            args,
            AgentAccessibilityService.instance,
            summary = "${lines.size}/$count steps (${elapsed}ms)"
        )
    }

    private fun toolListApps(args: JSONObject): McpToolResult {
        val filter = args.optString("filter").trim().lowercase()
        val limit = args.optInt("limit", 80).coerceIn(1, 200)
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(mainIntent, 0)
            .map {
                val label = it.loadLabel(pm).toString()
                val pkg = it.activityInfo.packageName
                label to pkg
            }
            .distinctBy { it.second }
            .filter { (label, pkg) ->
                filter.isEmpty() || label.lowercase().contains(filter) || pkg.lowercase().contains(filter)
            }
            .sortedBy { it.first.lowercase() }
            .take(limit)

        val sb = StringBuilder()
        sb.appendLine("APPS (${apps.size}):")
        apps.forEach { (label, pkg) ->
            val guardTag = if (targetAppGuard.isBlocked(pkg)) " [GUARDED]" else ""
            sb.appendLine("- $label ($pkg)$guardTag")
        }
        return McpToolResult.text(sb.toString().trimEnd(), summary = "${apps.size} apps")
    }

    private fun toolIntentAction(args: JSONObject): McpToolResult {
        val type = args.optString("type").lowercase()
        val value = args.optString("value")
        val label = args.optString("label").ifBlank { value }
        val msg = when (type) {
            "open_url" -> IntentActions.openUrl(context, value)
            "set_alarm" -> IntentActions.setAlarm(
                context,
                args.optInt("hour", 7),
                args.optInt("minute", 0),
                label
            )
            "set_timer" -> IntentActions.setTimer(
                context,
                args.optInt("seconds", 60),
                label
            )
            "dial_number" -> {
                if (!trustPreferences.allowPhoneDialer.value) {
                    return McpToolResult.text(
                        "Blocked: Phone/Dialer auto-open is OFF in PhoneAgent Control → Safety.",
                        isError = true
                    )
                }
                IntentActions.dialNumber(context, value)
            }
            "share_text" -> IntentActions.shareText(context, value)
            "copy_text" -> IntentActions.copyToClipboard(context, value)
            "open_settings" -> IntentActions.openSettings(context)
            "open_wifi_settings" -> IntentActions.openWifiSettings(context)
            "open_bluetooth_settings" -> IntentActions.openBluetoothSettings(context)
            else -> return McpToolResult.text("Unsupported intent type: $type", isError = true)
        }
        val err = msg.startsWith("Blocked") || msg.startsWith("Failed") || msg.startsWith("Invalid")
        return McpToolResult.text(msg, isError = err)
    }

    private fun toolRunTask(args: JSONObject): McpToolResult {
        val goal = args.optString("goal").trim()
        if (goal.isEmpty()) return McpToolResult.text("goal parameter is required.", isError = true)
        if (Settings.canDrawOverlays(context) && !FloatingBubbleService.isRunning.value) {
            FloatingBubbleService.start(context)
        }
        agentLoop.start(goal)
        return McpToolResult.text("Started PhoneAgent task: $goal")
    }

    private fun resolvePackageName(query: String): String? {
        val pm = context.packageManager
        if (pm.getLaunchIntentForPackage(query) != null) return query
        val q = query.lowercase()
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(mainIntent, 0)
        return activities.firstOrNull {
            it.loadLabel(pm).toString().lowercase() == q || it.activityInfo.packageName.lowercase() == q
        }?.activityInfo?.packageName
            ?: activities.firstOrNull {
                it.loadLabel(pm).toString().lowercase().contains(q) ||
                    it.activityInfo.packageName.lowercase().contains(q)
            }?.activityInfo?.packageName
    }

    companion object {
        private const val DEFAULT_WAIT_MS = 120
        private const val MAX_BATCH_STEPS = 15
    }
}
