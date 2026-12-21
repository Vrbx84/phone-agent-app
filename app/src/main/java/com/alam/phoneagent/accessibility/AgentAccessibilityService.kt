package com.alam.phoneagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.alam.phoneagent.PhoneAgentApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first

/**
 * Core no-root AccessibilityService powering perception, event-driven
 * settle detection (Skydive-style speed boost), and gesture execution.
 */
class AgentAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg.isNotBlank()) {
            _activePackage.value = pkg
            val app = applicationContext as? PhoneAgentApp
            if (app != null && app.targetAppGuard.isBlocked(pkg)) {
                app.agentLoop.pauseForBlockedApp(pkg)
            }
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            _lastUiEventMs.value = System.currentTimeMillis()
        }
    }

    override fun onInterrupt() {
        val app = applicationContext as? PhoneAgentApp
        app?.agentLoop?.stop("Accessibility interrupted by system")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (_instance === this) _instance = null
        _isConnected.value = false
    }

    fun snapshot(): ScreenSnapshot {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: _activePackage.value.ifBlank { "unknown" }
        return NodeTreeSerializer.capture(root, pkg)
    }

    /**
     * Event-driven wait until UI settles after a gesture — avoids sluggish
     * fixed sleeps when the screen updates quickly (Skydive-style reactivity).
     */
    suspend fun awaitUiSettle(afterMs: Long, maxWaitMs: Long = 1600L) {
        withTimeoutOrNull(maxWaitMs) {
            _lastUiEventMs.first { it > afterMs }
        }
    }

    companion object {
        @Volatile
        private var _instance: AgentAccessibilityService? = null
        val instance: AgentAccessibilityService? get() = _instance

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        private val _lastUiEventMs = MutableStateFlow(0L)
        val lastUiEventMs: StateFlow<Long> = _lastUiEventMs.asStateFlow()
    }
}
