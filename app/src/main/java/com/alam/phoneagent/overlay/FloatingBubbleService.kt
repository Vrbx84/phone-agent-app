package com.alam.phoneagent.overlay

import android.Manifest
import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.agent.ApprovalDecision
import com.alam.phoneagent.agent.PendingConfirmation
import com.alam.phoneagent.agent.PendingQuestion
import com.alam.phoneagent.agent.RiskLevel
import com.alam.phoneagent.ui.MainActivity
import com.alam.phoneagent.voice.VoiceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Skydive-grade floating glass pill overlay:
 * - Smooth spring magnetic edge-snapping when dragged
 * - Glowing live status dot + compact step counter
 * - Direct Mic button (Tap = speak, Long-press = toggle Tap ↔ Live)
 * - Pause/Resume button while running + one-tap red STOP kill-switch
 * - `setTemporarilyHidden(true)` so screenshots never include our own bubble
 * - Smooth animated concentric ripple ring for Tap & Show highlights
 */
class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var dotView: View? = null
    private var statusTextView: TextView? = null
    private var micBtnView: TextView? = null
    private var pauseBtnView: TextView? = null
    private var approvalCardView: View? = null
    private var approvalCountdownJob: Job? = null
    private var keepAwakeView: View? = null
    private var cursorView: SkydiveCursorView? = null
    private var cursorParams: WindowManager.LayoutParams? = null
    private var cursorX: Float = 540f
    private var cursorY: Float = 960f
    private var cursorMoveAnim: ValueAnimator? = null
    private var dragStartRunnable: Runnable? = null
    private var hideCursorRunnable: Runnable? = null
    private var pointerView: HighlightPointerView? = null
    private var hidePointerRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        _instance = this
        _isRunning.value = true
        createNotificationChannel()
        startForegroundSafe("Ready")

        if (Settings.canDrawOverlays(this)) {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            cursorX = resources.displayMetrics.widthPixels * 0.5f
            cursorY = resources.displayMetrics.heightPixels * 0.5f
            showBubble()
        }

        val app = applicationContext as PhoneAgentApp
        scope.launch {
            combine(app.agentLoop.uiState, app.voiceController.state) { agent, voice ->
                agent to voice
            }.collect { (agent, voice) ->
                val shortStatus = when {
                    voice.isListening && voice.partialText.isNotBlank() -> voice.partialText.take(14)
                    voice.isTranscribing -> "..."
                    voice.isListening -> if (voice.liveSessionActive) "Hearing" else "Mic"
                    voice.isVadStandby -> "LIVE"
                    voice.isSpeaking -> "TTS"
                    voice.mediaStandby -> "Standby"
                    agent.isPaused -> "Paused"
                    agent.isRunning -> "${agent.currentStep}/${agent.maxSteps}"
                    agent.pausedReason.isNotBlank() -> "Guard"
                    else -> "Ready"
                }
                statusTextView?.text = shortStatus

                val dotColor = when {
                    voice.isListening -> Color.rgb(6, 182, 212)
                    voice.isTranscribing -> Color.rgb(59, 130, 246)
                    voice.isVadStandby -> Color.rgb(16, 185, 129)
                    voice.isSpeaking -> Color.rgb(168, 85, 247)
                    voice.mediaStandby -> Color.rgb(148, 163, 184)
                    agent.isPaused -> Color.rgb(245, 158, 11)
                    agent.isRunning -> Color.rgb(59, 130, 246)
                    agent.pausedReason.isNotBlank() -> Color.rgb(245, 158, 11)
                    else -> Color.rgb(16, 185, 129)
                }
                (dotView?.background as? GradientDrawable)?.setColor(dotColor)

                val micActive = voice.isListening || voice.isVadStandby
                micBtnView?.text = if (voice.isListening) "●" else "🎙"
                (micBtnView?.background as? GradientDrawable)?.setColor(
                    if (micActive) Color.argb(230, 6, 182, 212)
                    else Color.argb(190, 30, 41, 59)
                )

                pauseBtnView?.visibility = if (agent.isRunning) View.VISIBLE else View.GONE
                pauseBtnView?.text = if (agent.isPaused) "▶" else "⏸"

                updateFloatingPromptCard(agent.pendingConfirmation, agent.pendingQuestion)

                // Keep screen awake reliably whenever Live mode is active (including Standby!) or agent runs
                val keepOn = agent.keepScreenAwake && (voice.liveSessionActive || voice.isListening || agent.isRunning)
                updateKeepScreenOn(keepOn)

                // Auto-hide moving cursor once task ends
                if (!agent.isRunning && agent.mode.shortLabel != "SHOW") {
                    hideCursorSoon(900L)
                }

                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIF_ID, buildNotification(agent.statusText.ifBlank { shortStatus }))
            }
        }
    }

    fun setTemporarilyHidden(hidden: Boolean) {
        mainHandler.post {
            val vis = if (hidden) View.INVISIBLE else View.VISIBLE
            bubbleView?.visibility = vis
            cursorView?.visibility = vis
        }
    }

    private fun updateKeepScreenOn(keepOn: Boolean) {
        val wm = windowManager ?: return
        val bp = bubbleParams
        val bv = bubbleView
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (bp != null && bv != null) {
            val hasFlag = (bp.flags and flag) != 0
            if (keepOn != hasFlag) {
                bp.flags = if (keepOn) (bp.flags or flag) else (bp.flags and flag.inv())
                runCatching { wm.updateViewLayout(bv, bp) }
            }
        }
        // Dedicated 1x1 non-touchable anchor overlay so OEMs (Samsung/Xiaomi/OnePlus)
        // never drop FLAG_KEEP_SCREEN_ON even when the bubble is hidden during screenshots!
        if (keepOn && keepAwakeView == null && Settings.canDrawOverlays(this)) {
            val anchor = View(this).apply { alpha = 0.01f }
            val ap = WindowManager.LayoutParams(
                1,
                1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
            }
            if (runCatching { wm.addView(anchor, ap) }.isSuccess) {
                keepAwakeView = anchor
            }
        } else if (!keepOn && keepAwakeView != null) {
            removeViewSafe(keepAwakeView)
            keepAwakeView = null
        }
    }

    private fun startForegroundSafe(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            var fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            if (hasMic) fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            runCatching {
                startForeground(NOTIF_ID, notification, fgsType)
            }.onFailure {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            }
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (_instance === this) _instance = null
        _isRunning.value = false
        scope.cancel()
        approvalCountdownJob?.cancel()
        hidePointerRunnable?.let { mainHandler.removeCallbacks(it) }
        hideCursorRunnable?.let { mainHandler.removeCallbacks(it) }
        dragStartRunnable?.let { mainHandler.removeCallbacks(it) }
        cursorMoveAnim?.cancel()
        removeViewSafe(bubbleView)
        removeViewSafe(approvalCardView)
        removeViewSafe(keepAwakeView)
        removeViewSafe(cursorView)
        removeViewSafe(pointerView)
        bubbleView = null
        approvalCardView = null
        keepAwakeView = null
        cursorView = null
        pointerView = null
    }

    /**
     * Smoothly glides the visible Skydive-style mouse cursor across the screen
     * from its previous position to (targetX, targetY) with pixel-accurate
     * cutout/status-bar alignment matching AccessibilityNodeInfo.getBoundsInScreen().
     */
    fun moveCursor(
        targetX: Float,
        targetY: Float,
        label: String,
        isShowMode: Boolean,
        durationMs: Long = 150L,
        clickFlash: Boolean = false
    ) {
        mainHandler.post {
            dragStartRunnable?.let { mainHandler.removeCallbacks(it) }
            dragStartRunnable = null
            moveCursorInternal(targetX, targetY, label, isShowMode, durationMs, clickFlash)
        }
    }

    /**
     * Sequential drag animation: smoothly jumps to (x1, y1), then glides to (x2, y2)
     * without cancelling itself (fixes broken swipe/scroll cursor motion!).
     */
    fun dragCursor(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        label: String,
        durationMs: Long = 260L
    ) {
        mainHandler.post {
            dragStartRunnable?.let { mainHandler.removeCallbacks(it) }
            moveCursorInternal(x1, y1, label, isShowMode = false, durationMs = 70L, clickFlash = false)
            val step = Runnable {
                moveCursorInternal(x2, y2, label, isShowMode = false, durationMs = durationMs, clickFlash = false)
            }
            dragStartRunnable = step
            mainHandler.postDelayed(step, 80L)
        }
    }

    private fun moveCursorInternal(
        targetX: Float,
        targetY: Float,
        label: String,
        isShowMode: Boolean,
        durationMs: Long,
        clickFlash: Boolean
    ) {
        val wm = windowManager ?: return
        if (!Settings.canDrawOverlays(this)) return

        hideCursorRunnable?.let { mainHandler.removeCallbacks(it) }
        val d = resources.displayMetrics.density
        val boxW = (190 * d).toInt()
        val boxH = (120 * d).toInt()
        val maxW = resources.displayMetrics.widthPixels.toFloat()
        val maxH = resources.displayMetrics.heightPixels.toFloat()
        val clampedX = targetX.coerceIn(0f, maxW)
        val clampedY = targetY.coerceIn(0f, maxH)

        if (cursorView == null) {
            val cv = SkydiveCursorView(this)
            val cp = WindowManager.LayoutParams(
                boxW,
                boxH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                x = (cursorX - 24f * d).toInt()
                y = (cursorY - 24f * d).toInt()
            }
            val added = runCatching { wm.addView(cv, cp) }.isSuccess
            if (!added) return
            cursorView = cv
            cursorParams = cp
        }

        val cv = cursorView ?: return
        val cp = cursorParams ?: return
        cv.visibility = View.VISIBLE
        cv.updateStyle(label, isShowMode)

        val startX = cursorX
        val startY = cursorY
        cursorMoveAnim?.cancel()
        cursorMoveAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs.coerceIn(60L, 500L)
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val f = anim.animatedValue as Float
                val nx = startX + (clampedX - startX) * f
                val ny = startY + (clampedY - startY) * f
                cursorX = nx
                cursorY = ny
                cp.x = (nx - 24f * d).toInt()
                cp.y = (ny - 24f * d).toInt()
                runCatching { wm.updateViewLayout(cv, cp) }
            }
            start()
        }

        if (clickFlash) {
            mainHandler.postDelayed({ cv.triggerClickFlash() }, (durationMs * 0.6f).toLong())
        }
        hideCursorSoon(if (isShowMode) 3200L else 2200L)
    }

    private fun hideCursorSoon(delayMs: Long) {
        hideCursorRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            removeViewSafe(cursorView)
            cursorView = null
            cursorParams = null
        }
        hideCursorRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    /**
     * Shows an inline Approval / Question card RIGHT OVER whichever app is currently open,
     * so the user NEVER has to switch back to PhoneAgent to tap Allow, Always, or Deny.
     */
    private fun updateFloatingPromptCard(
        pending: PendingConfirmation?,
        question: PendingQuestion?
    ) {
        val wm = windowManager ?: return
        if (!Settings.canDrawOverlays(this)) return

        approvalCountdownJob?.cancel()
        approvalCountdownJob = null
        removeViewSafe(approvalCardView)
        approvalCardView = null

        val app = applicationContext as PhoneAgentApp
        val d = resources.displayMetrics.density

        if (pending == null && question == null) return

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            background = GradientDrawable().apply {
                setColor(Color.argb(246, 10, 14, 28))
                cornerRadius = 22f * d
                setStroke(
                    (1.4f * d).toInt(),
                    if (pending != null) Color.rgb(245, 158, 11) else Color.rgb(6, 182, 212)
                )
            }
        }

        if (pending != null) {
            val headerTv = TextView(this).apply {
                val secs = ((pending.expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                text = if (pending.expiresAtMs > 0L) {
                    "Approval · ${pending.risk.label} · Auto-deny ${secs}s"
                } else {
                    "Approval · ${pending.risk.label}"
                }
                setTextColor(Color.rgb(245, 158, 11))
                textSize = 13f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            card.addView(headerTv)
            if (pending.expiresAtMs > 0L) {
                approvalCountdownJob = scope.launch {
                    while (true) {
                        val secs = ((pending.expiresAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
                        headerTv.text = "Approval · ${pending.risk.label} · Auto-deny ${secs}s"
                        if (secs <= 0L) break
                        delay(1000L)
                    }
                }
            }
            card.addView(TextView(this).apply {
                text = pending.actionDescription.take(120)
                setTextColor(Color.WHITE)
                textSize = 12f
                setPadding(0, (4 * d).toInt(), 0, (10 * d).toInt())
            })
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val allowAlwaysAllowed = pending.risk != RiskLevel.MONEY && pending.risk != RiskLevel.SECURITY
            row.addView(makeOverlayBtn("Deny", Color.rgb(239, 68, 68), d) {
                app.agentLoop.decidePending(ApprovalDecision.DENY)
            })
            if (allowAlwaysAllowed) {
                row.addView(makeOverlayBtn("Always", Color.rgb(59, 130, 246), d) {
                    app.agentLoop.decidePending(ApprovalDecision.ALLOW_ALWAYS_APP)
                })
            }
            row.addView(makeOverlayBtn("Allow", Color.rgb(16, 185, 129), d) {
                app.agentLoop.decidePending(ApprovalDecision.ALLOW_ONCE)
            })
            card.addView(row)
        } else if (question != null) {
            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, (8 * d).toInt())
            }
            topRow.addView(TextView(this).apply {
                text = question.question.take(140)
                setTextColor(Color.WHITE)
                textSize = 12.5f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            topRow.addView(TextView(this).apply {
                text = "✕"
                setTextColor(Color.rgb(226, 232, 240))
                textSize = 12f
                gravity = Gravity.CENTER
                val size = (26 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    leftMargin = (8 * d).toInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.argb(210, 51, 65, 85))
                }
                setOnClickListener { app.agentLoop.cancelQuestion() }
            })
            card.addView(topRow)
            if (question.options.isNotEmpty()) {
                val filteredOpts = question.options.filterNot {
                    val low = it.lowercase()
                    low.contains("naam bata") || low.contains("type here") || low.contains("name here")
                }
                if (filteredOpts.isNotEmpty()) {
                    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                    filteredOpts.take(3).forEach { opt ->
                        row.addView(makeOverlayBtn(opt.take(16), Color.rgb(6, 182, 212), d) {
                            app.agentLoop.answerQuestion(opt)
                        })
                    }
                    card.addView(row)
                }
            }
        }

        val params = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels - (32 * d).toInt()).coerceAtLeast(240),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            // Lift above bottom navigation bars (Phone Keypad/Recents, YouTube tabs)
            y = (104 * d).toInt()
        }

        runCatching {
            wm.addView(card, params)
            approvalCardView = card
        }
    }

    private fun makeOverlayBtn(label: String, bgColor: Int, d: Float, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                leftMargin = (4 * d).toInt()
                rightMargin = (4 * d).toInt()
            }
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = 999f
            }
            setOnClickListener { onClick() }
        }
    }

    fun showTapHighlight(x: Float, y: Float, label: String, isShowMode: Boolean, durationMs: Long = 800L) {
        // Glide the visible Skydive mouse cursor smoothly to the exact target!
        moveCursor(x, y, label, isShowMode, durationMs = 150L, clickFlash = !isShowMode)

        mainHandler.post {
            val wm = windowManager ?: return@post
            if (!Settings.canDrawOverlays(this)) return@post

            removeViewSafe(pointerView)
            hidePointerRunnable?.let { mainHandler.removeCallbacks(it) }

            val view = HighlightPointerView(this, label, isShowMode)
            val size = (190 * resources.displayMetrics.density).toInt()
            val params = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                this.x = (x - size / 2f).toInt()
                this.y = (y - size / 2f).toInt()
            }

            runCatching {
                wm.addView(view, params)
                pointerView = view
                view.startPulse()
                val runnable = Runnable {
                    removeViewSafe(pointerView)
                    pointerView = null
                }
                hidePointerRunnable = runnable
                mainHandler.postDelayed(runnable, durationMs)
            }
        }
    }

    private fun showBubble() {
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density
        val app = applicationContext as PhoneAgentApp

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (10 * density).toInt(),
                (6 * density).toInt(),
                (6 * density).toInt(),
                (6 * density).toInt()
            )
            background = GradientDrawable().apply {
                setColor(Color.argb(236, 7, 11, 22))
                cornerRadius = 999f
                setStroke((1.2f * density).toInt(), Color.argb(110, 56, 189, 248))
            }
        }

        val dot = View(this).apply {
            val s = (8 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(s, s).apply {
                rightMargin = (7 * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(16, 185, 129))
            }
        }
        dotView = dot

        val statusTv = TextView(this).apply {
            text = "Ready"
            setTextColor(Color.WHITE)
            textSize = 11.5f
            setPadding(0, 0, (7 * density).toInt(), 0)
        }
        statusTextView = statusTv

        val pauseBtn = TextView(this).apply {
            text = "⏸"
            visibility = View.GONE
            setTextColor(Color.WHITE)
            textSize = 11f
            gravity = Gravity.CENTER
            val size = (27 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                rightMargin = (5 * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(200, 51, 65, 85))
            }
            setOnClickListener { app.agentLoop.togglePause() }
        }
        pauseBtnView = pauseBtn

        val micBtn = TextView(this).apply {
            text = "🎙"
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            val size = (28 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                rightMargin = (5 * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(190, 30, 41, 59))
            }
            setOnClickListener { app.voiceController.toggleListening() }
            setOnLongClickListener {
                val next = if (app.voiceController.state.value.mode == VoiceMode.LIVE) VoiceMode.TAP else VoiceMode.LIVE
                app.voiceController.setMode(next)
                app.voiceController.speak(if (next == VoiceMode.LIVE) "Live voice mode" else "Tap mode")
                true
            }
        }
        micBtnView = micBtn

        val stopBtn = TextView(this).apply {
            text = "STOP"
            setTextColor(Color.WHITE)
            textSize = 10f
            setPadding(
                (9 * density).toInt(),
                (5 * density).toInt(),
                (9 * density).toInt(),
                (5 * density).toInt()
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = (5 * density).toInt() }
            background = GradientDrawable().apply {
                setColor(Color.rgb(239, 68, 68))
                cornerRadius = 999f
            }
            setOnClickListener {
                app.voiceController.stopAll()
                app.agentLoop.stop("Stopped via floating STOP")
            }
        }

        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.rgb(226, 232, 240))
            textSize = 12f
            gravity = Gravity.CENTER
            val size = (26 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(200, 51, 65, 85))
            }
            setOnClickListener {
                app.voiceController.stopAll()
                app.agentLoop.stop("Closed bubble")
                stopSelf()
            }
        }

        container.addView(dot)
        container.addView(statusTv)
        container.addView(pauseBtn)
        container.addView(micBtn)
        container.addView(stopBtn)
        container.addView(closeBtn)

        val screenW = resources.displayMetrics.widthPixels
        val margin = (10 * density).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = margin
            y = (130 * density).toInt()
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (kotlin.math.abs(dx) > 6 || kotlin.math.abs(dy) > 6) moved = true
                    params.x = (startX + dx).coerceIn(0, (screenW - container.width).coerceAtLeast(0))
                    params.y = (startY + dy).coerceAtLeast(0)
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(openIntent)
                    } else {
                        // Smooth magnetic snap to nearest horizontal screen edge
                        val targetX = if (params.x + container.width / 2 < screenW / 2) {
                            margin
                        } else {
                            (screenW - container.width - margin).coerceAtLeast(margin)
                        }
                        ValueAnimator.ofInt(params.x, targetX).apply {
                            duration = 220L
                            interpolator = DecelerateInterpolator()
                            addUpdateListener { anim ->
                                params.x = anim.animatedValue as Int
                                runCatching { wm.updateViewLayout(container, params) }
                            }
                            start()
                        }
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            bubbleView = container
            bubbleParams = params
        }
    }

    private fun removeViewSafe(view: View?) {
        if (view != null) {
            runCatching { windowManager?.removeView(view) }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PhoneAgent Control",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("PhoneAgent")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(openPending)
            .setOngoing(true)
            .build()
    }

    private class SkydiveCursorView(context: Context) : View(context) {
        private var label: String = ""
        private var accentColor: Int = Color.rgb(6, 182, 212)
        private var flashProgress: Float = 1f
        private val d = resources.displayMetrics.density

        private val arrowFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        private val arrowStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * d
            strokeJoin = Paint.Join.ROUND
            color = Color.WHITE
        }
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(95, 0, 0, 0)
        }
        private val flashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f * d
            color = accentColor
        }
        private val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(232, 7, 11, 22)
        }
        private val badgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
            color = accentColor
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f * d
            isFakeBoldText = true
        }

        fun updateStyle(newLabel: String, isShowMode: Boolean) {
            label = newLabel.take(16)
            accentColor = if (isShowMode) Color.rgb(16, 185, 129) else Color.rgb(6, 182, 212)
            arrowFill.color = accentColor
            flashPaint.color = accentColor
            badgeBorder.color = accentColor
            invalidate()
        }

        fun triggerClickFlash() {
            flashProgress = 0f
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 280L
                interpolator = OvershootInterpolator()
                addUpdateListener { anim ->
                    flashProgress = (anim.animatedValue as Float).coerceIn(0f, 1f)
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val tipX = 24f * d
            val tipY = 24f * d

            // Click ripple flash right at cursor tip
            if (flashProgress < 1f) {
                val r = (6f + 18f * flashProgress) * d
                flashPaint.alpha = ((1f - flashProgress) * 230f).toInt().coerceIn(0, 230)
                canvas.drawCircle(tipX, tipY, r, flashPaint)
            }

            // Crisp Skydive-style pointer triangle with subtle shadow
            val shadow = Path().apply {
                moveTo(tipX + 2f * d, tipY + 3f * d)
                lineTo(tipX + 2f * d, tipY + 28f * d)
                lineTo(tipX + 9f * d, tipY + 22f * d)
                lineTo(tipX + 14f * d, tipY + 32f * d)
                lineTo(tipX + 19f * d, tipY + 30f * d)
                lineTo(tipX + 14f * d, tipY + 20f * d)
                lineTo(tipX + 22f * d, tipY + 20f * d)
                close()
            }
            canvas.drawPath(shadow, shadowPaint)

            val arrow = Path().apply {
                moveTo(tipX, tipY)
                lineTo(tipX, tipY + 25f * d)
                lineTo(tipX + 7f * d, tipY + 19f * d)
                lineTo(tipX + 12f * d, tipY + 29f * d)
                lineTo(tipX + 17f * d, tipY + 27f * d)
                lineTo(tipX + 12f * d, tipY + 17f * d)
                lineTo(tipX + 20f * d, tipY + 17f * d)
                close()
            }
            canvas.drawPath(arrow, arrowFill)
            canvas.drawPath(arrow, arrowStroke)

            // Compact live action badge next to cursor
            if (label.isNotBlank()) {
                val tw = textPaint.measureText(label)
                val bx = tipX + 22f * d
                val by = tipY + 24f * d
                val bw = tw + 16f * d
                val bh = 22f * d
                canvas.drawRoundRect(bx, by, bx + bw, by + bh, 999f, 999f, badgeBg)
                canvas.drawRoundRect(bx, by, bx + bw, by + bh, 999f, 999f, badgeBorder)
                canvas.drawText(label, bx + 8f * d, by + 15f * d, textPaint)
            }
        }
    }

    private class HighlightPointerView(
        context: Context,
        private val label: String,
        private val isShowMode: Boolean
    ) : View(context) {
        private var pulseProgress = 0.2f
        private val ringColor = if (isShowMode) Color.rgb(16, 185, 129) else Color.rgb(6, 182, 212)
        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = ringColor
        }
        private val pulsePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = ringColor
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(52, Color.red(ringColor), Color.green(ringColor), Color.blue(ringColor))
        }
        private val textBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(238, 7, 11, 22)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 27f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }

        fun startPulse() {
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700L
                repeatCount = 2
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    pulseProgress = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = minOf(width, height) * 0.22f

            // Expanding wave ring
            val pr = r + (r * 0.9f * pulseProgress)
            pulsePaint.alpha = ((1f - pulseProgress) * 180f).toInt().coerceIn(0, 180)
            canvas.drawCircle(cx, cy, pr, pulsePaint)

            canvas.drawCircle(cx, cy, r, fillPaint)
            canvas.drawCircle(cx, cy, r, outerPaint)
            canvas.drawCircle(cx, cy, 7f, outerPaint)
            if (label.isNotBlank()) {
                val short = label.take(22)
                val tw = textPaint.measureText(short)
                val ty = (cy - r - 24f).coerceAtLeast(36f)
                canvas.drawRoundRect(
                    cx - tw / 2f - 16f,
                    ty - 28f,
                    cx + tw / 2f + 16f,
                    ty + 10f,
                    14f,
                    14f,
                    textBgPaint
                )
                canvas.drawText(short, cx, ty, textPaint)
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "phone_agent_bubble"
        private const val NOTIF_ID = 7001

        @Volatile
        private var _instance: FloatingBubbleService? = null
        val instance: FloatingBubbleService? get() = _instance

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, FloatingBubbleService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }
}
