package com.alam.phoneagent.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.alam.phoneagent.PhoneAgentApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Core no-root AccessibilityService with:
 * - Instant TargetAppGuard auto-pause on blocked apps
 * - Password-safe ScreenSnapshot serialization
 * - Event-driven stability waiter (waits just long enough for animations to finish)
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

        val app = applicationContext as? PhoneAgentApp
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg.isNotBlank()) {
            _activePackage.value = pkg
            if (app != null) {
                app.voiceController.onForegroundAppChanged(pkg)
                if (app.targetAppGuard.isBlocked(pkg)) {
                    app.agentLoop.pauseForBlockedApp(pkg)
                }
            }
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            val now = System.currentTimeMillis()
            if (now - _lastUiEventMs.value > 35L) {
                _lastUiEventMs.value = now
            }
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
        val dm = resources.displayMetrics
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString() ?: _activePackage.value.ifBlank { "unknown" }
        return NodeTreeSerializer.capture(root, pkg, dm.widthPixels, dm.heightPixels)
    }

    /**
     * Event-driven settle waiter: waits for the first UI event after `afterMs`,
     * then gives animations a brief quiet window so the next snapshot isn't mid-transition.
     */
    suspend fun awaitUiSettle(afterMs: Long, maxWaitMs: Long = 950L) {
        val changed = withTimeoutOrNull(maxWaitMs) {
            _lastUiEventMs.first { it > afterMs }
        }
        delay(if (changed != null) 90L else 60L)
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
