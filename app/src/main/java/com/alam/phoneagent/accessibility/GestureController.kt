package com.alam.phoneagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Executes real touch gestures and global actions via AccessibilityService.
 */
object GestureController {

    suspend fun tap(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        return dispatch(service, GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun longPress(service: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 650L)
        return dispatch(service, GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun swipe(
        service: AccessibilityService,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        durationMs: Long = 320L
    ): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(100L, 1500L))
        return dispatch(service, GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun scroll(service: AccessibilityService, direction: String): Boolean {
        val dm = service.resources.displayMetrics
        val cx = dm.widthPixels * 0.5f
        val h = dm.heightPixels.toFloat()
        val w = dm.widthPixels.toFloat()
        return when (direction.lowercase()) {
            "down" -> swipe(service, cx, h * 0.75f, cx, h * 0.25f, 320L)
            "up" -> swipe(service, cx, h * 0.28f, cx, h * 0.78f, 320L)
            "left" -> swipe(service, w * 0.20f, h * 0.5f, w * 0.80f, h * 0.5f, 280L)
            "right" -> swipe(service, w * 0.80f, h * 0.5f, w * 0.20f, h * 0.5f, 280L)
            else -> swipe(service, cx, h * 0.75f, cx, h * 0.25f, 320L)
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

    fun setTextOnFocused(service: AccessibilityService, text: String): Boolean {
        val focused = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: service.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
            ?: findFirstEditable(service.rootInActiveWindow)
            ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFirstEditable(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.isVisibleToUser) return node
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
