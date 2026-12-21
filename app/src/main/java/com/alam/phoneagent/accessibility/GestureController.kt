package com.alam.phoneagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Executes fast native Accessibility actions (ACTION_CLICK, ACTION_SET_TEXT,
 * ACTION_IME_ENTER) with smooth dispatchGesture() fallback for custom/canvas views.
 */
object GestureController {

    suspend fun clickNodeOrGesture(service: AccessibilityService, item: UiNodeItem): Boolean {
        val live = NodeTreeSerializer.findLiveNode(service.rootInActiveWindow, item)
        if (live != null) {
            var cursor: AccessibilityNodeInfo? = live
            repeat(3) {
                val current = cursor
                if (current != null && current.isClickable) {
                    val ok = runCatching { current.performAction(AccessibilityNodeInfo.ACTION_CLICK) }.getOrDefault(false)
                    if (ok) return true
                }
                cursor = current?.parent
            }
        }
        return tap(service, item.bounds.centerX().toFloat(), item.bounds.centerY().toFloat())
    }

    suspend fun tap(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 55L)
        return dispatch(service, GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun doubleTap(service: AccessibilityService, x: Float, y: Float): Boolean {
        val first = tap(service, x, y)
        if (!first) return false
        delay(95L)
        return tap(service, x, y)
    }

    suspend fun longPress(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 620L)
        return dispatch(service, GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun swipe(
        service: AccessibilityService,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long = 290L
    ): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(90L, 1400L))
        return dispatch(service, GestureDescription.Builder().addStroke(stroke).build())
    }

    fun scrollFireAndForget(service: AccessibilityService, direction: String): Boolean {
        val dir = direction.lowercase()
        val root = service.rootInActiveWindow
        val scrollable = findBestScrollable(root)
        if (scrollable != null && (dir == "down" || dir == "up")) {
            val actionId = if (dir == "down") {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            val ok = runCatching { scrollable.performAction(actionId) }.getOrDefault(false)
            if (ok) return true
        }
        val dm = service.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val h = dm.heightPixels.toFloat()
        val w = dm.widthPixels.toFloat()
        val (x1, y1, x2, y2, dur) = when (dir) {
            "up" -> listOf(cx, h * 0.28f, cx, h * 0.74f, 280f)
            "left" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f, 240f)
            "right" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f, 240f)
            else -> listOf(cx, h * 0.72f, cx, h * 0.24f, 280f)
        }
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur.toLong())
        return service.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun findBestScrollable(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (root == null) return null
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 22) return
            if (node.isVisibleToUser && node.isScrollable) {
                val r = android.graphics.Rect()
                node.getBoundsInScreen(r)
                val area = r.width().toLong() * r.height().toLong()
                if (area > bestArea && r.height() > 160) {
                    best = node
                    bestArea = area
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)
        return best
    }

    suspend fun scroll(service: AccessibilityService, direction: String): Boolean {
        val dir = direction.lowercase()
        val scrollable = findBestScrollable(service.rootInActiveWindow)
        if (scrollable != null && (dir == "down" || dir == "up")) {
            val actionId = if (dir == "down") {
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            } else {
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            }
            val ok = runCatching { scrollable.performAction(actionId) }.getOrDefault(false)
            if (ok) return true
        }
        val dm = service.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val h = dm.heightPixels.toFloat()
        val w = dm.widthPixels.toFloat()
        return when (dir) {
            "down" -> swipe(service, cx, h * 0.72f, cx, h * 0.24f, 280L)
            "up" -> swipe(service, cx, h * 0.28f, cx, h * 0.74f, 280L)
            "left" -> swipe(service, w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f, 240L)
            "right" -> swipe(service, w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f, 240L)
            else -> swipe(service, cx, h * 0.72f, cx, h * 0.24f, 280L)
        }
    }

    fun globalBack(service: AccessibilityService): Boolean =
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)

    fun globalHome(service: AccessibilityService): Boolean =
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)

    fun globalRecents(service: AccessibilityService): Boolean =
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)

    fun globalNotifications(service: AccessibilityService): Boolean =
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)

    fun globalQuickSettings(service: AccessibilityService): Boolean =
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS)

    fun setTextOnNodeOrFocused(
        service: AccessibilityService,
        target: UiNodeItem?,
        text: String,
        pressEnter: Boolean = false
    ): Boolean {
        val root = service.rootInActiveWindow
        val node = (target?.let { NodeTreeSerializer.findLiveNode(root, it) }?.takeIf { it.isEditable })
            ?: service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: service.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)?.takeIf { it.isEditable }
            ?: findFirstEditable(root)
            ?: return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = runCatching { node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) }.getOrDefault(false)
        if (ok && pressEnter) {
            performImeEnter(node)
        }
        return ok
    }

    fun pressEnterOnFocused(service: AccessibilityService): Boolean {
        val node = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findFirstEditable(service.rootInActiveWindow)
            ?: return false
        return performImeEnter(node)
    }

    private fun performImeEnter(node: AccessibilityNodeInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            }.getOrDefault(false)
        } else {
            false
        }
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser && !node.isPassword) return node
        for (i in 0 until node.childCount) {
            val found = findFirstEditable(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private suspend fun dispatch(
        service: AccessibilityService,
        gesture: GestureDescription
    ): Boolean = suspendCancellableCoroutine { cont ->
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (cont.isActive) cont.resume(false)
            }
        }
        val started = service.dispatchGesture(gesture, callback, null)
        if (!started && cont.isActive) cont.resume(false)
    }
}
