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
        val dm = service.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val h = dm.heightPixels.toFloat()
        val w = dm.widthPixels.toFloat()
        val (x1, y1, x2, y2, dur) = when (direction.lowercase()) {
            "up" -> listOf(cx, h * 0.26f, cx, h * 0.78f, 260f)
            "left" -> listOf(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f, 230f)
            "right" -> listOf(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f, 230f)
            else -> listOf(cx, h * 0.76f, cx, h * 0.24f, 260f)
        }
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, dur.toLong())
        return service.dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    suspend fun scroll(service: AccessibilityService, direction: String): Boolean {
        val dm = service.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val h = dm.heightPixels.toFloat()
        val w = dm.widthPixels.toFloat()
        return when (direction.lowercase()) {
            "down" -> swipe(service, cx, h * 0.76f, cx, h * 0.24f, 290L)
            "up" -> swipe(service, cx, h * 0.26f, cx, h * 0.78f, 290L)
            "left" -> swipe(service, w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f, 250L)
            "right" -> swipe(service, w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f, 250L)
            else -> swipe(service, cx, h * 0.76f, cx, h * 0.24f, 290L)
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
