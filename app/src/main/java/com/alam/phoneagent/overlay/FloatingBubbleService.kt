package com.alam.phoneagent.overlay

import android.Manifest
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
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.ui.MainActivity
import com.alam.phoneagent.voice.VoiceMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Skydive-style sleek floating glass pill overlay:
 * - Glowing state dot (Idle / Listening / Thinking / Guard)
 * - Direct Mic button (Tap or Live toggle right over any app!)
 * - Visual glowing Tap/Show highlight pointer
 * - One-tap red STOP kill-switch
 */
class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var dotView: View? = null
    private var statusTextView: TextView? = null
    private var micBtnView: TextView? = null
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
            showBubble()
        }

        val app = applicationContext as PhoneAgentApp
        scope.launch {
            combine(app.agentLoop.uiState, app.voiceController.state) { agent, voice ->
                agent to voice
            }.collect { (agent, voice) ->
                val shortStatus = when {
                    voice.isListening && voice.partialText.isNotBlank() -> voice.partialText.take(16)
                    voice.isListening && voice.liveSessionActive -> "LIVE ●"
                    voice.isListening -> "Listening..."
                    voice.isSpeaking -> "Speaking..."
                    agent.isRunning -> "${agent.currentStep}/${agent.maxSteps} · ${agent.mode.shortLabel}"
                    agent.pausedReason.isNotBlank() -> "Guard"
                    else -> "Ready"
                }
                statusTextView?.text = shortStatus

                val dotColor = when {
                    voice.isListening -> Color.rgb(6, 182, 212)   // Cyan
                    voice.isSpeaking -> Color.rgb(168, 85, 247)   // Violet
                    agent.isRunning -> Color.rgb(59, 130, 246)    // Blue
                    agent.pausedReason.isNotBlank() -> Color.rgb(245, 158, 11) // Amber
                    else -> Color.rgb(16, 185, 129)               // Emerald
                }
                (dotView?.background as? GradientDrawable)?.setColor(dotColor)

                val micActive = voice.isListening || voice.liveSessionActive
                micBtnView?.text = if (micActive) "●" else "🎙"
                (micBtnView?.background as? GradientDrawable)?.setColor(
                    if (micActive) Color.argb(220, 6, 182, 212)
                    else Color.argb(180, 30, 41, 59)
                )

                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIF_ID, buildNotification(agent.statusText.ifBlank { shortStatus }))
            }
        }
    }

    private fun startForegroundSafe(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            var fgsType = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            if (hasMic) {
                fgsType = fgsType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            runCatching {
                startForeground(NOTIF_ID, notification, fgsType)
            }.onFailure {
                // Fallback if OS rejects microphone FGS from background launch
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
        hidePointerRunnable?.let { mainHandler.removeCallbacks(it) }
        removeViewSafe(bubbleView)
        removeViewSafe(pointerView)
        bubbleView = null
        pointerView = null
    }

    fun showTapHighlight(x: Float, y: Float, label: String, isShowMode: Boolean, durationMs: Long = 950L) {
        mainHandler.post {
            val wm = windowManager ?: return@post
            if (!Settings.canDrawOverlays(this)) return@post

            removeViewSafe(pointerView)
            hidePointerRunnable?.let { mainHandler.removeCallbacks(it) }

            val view = HighlightPointerView(this, label, isShowMode)
            val size = (176 * resources.displayMetrics.density).toInt()
            val params = WindowManager.LayoutParams(
                size,
                size,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                this.x = (x - size / 2f).toInt()
                this.y = (y - size / 2f).toInt()
            }

            runCatching {
                wm.addView(view, params)
                pointerView = view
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
                setColor(Color.argb(232, 9, 13, 24))
                cornerRadius = 999f
                setStroke((1.2f * density).toInt(), Color.argb(120, 99, 102, 241))
            }
        }

        val dot = View(this).apply {
            val s = (9 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(s, s).apply {
                rightMargin = (8 * density).toInt()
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
            setPadding(0, 0, (8 * density).toInt(), 0)
        }
        statusTextView = statusTv

        val micBtn = TextView(this).apply {
            text = "🎙"
            setTextColor(Color.WHITE)
            textSize = 12f
            gravity = Gravity.CENTER
            val size = (28 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(size, size).apply {
                rightMargin = (6 * density).toInt()
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(180, 30, 41, 59))
            }
            setOnClickListener {
                app.voiceController.toggleListening()
            }
            setOnLongClickListener {
                val next = if (app.voiceController.state.value.mode == VoiceMode.LIVE) VoiceMode.TAP else VoiceMode.LIVE
                app.voiceController.setMode(next)
                app.voiceController.speak(if (next == VoiceMode.LIVE) "लाइव वॉइस मोड" else "टैप मोड")
                true
            }
        }
        micBtnView = micBtn

        val stopBtn = TextView(this).apply {
            text = "STOP"
            setTextColor(Color.WHITE)
            textSize = 10.5f
            setPadding(
                (10 * density).toInt(),
                (5 * density).toInt(),
                (10 * density).toInt(),
                (5 * density).toInt()
            )
            background = GradientDrawable().apply {
                setColor(Color.rgb(239, 68, 68))
                cornerRadius = 999f
            }
            setOnClickListener {
                app.voiceController.stopAll()
                app.agentLoop.stop("Stopped via floating STOP button")
            }
        }

        container.addView(dot)
        container.addView(statusTv)
        container.addView(micBtn)
        container.addView(stopBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (14 * density).toInt()
            y = (140 * density).toInt()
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
                    params.x = startX + dx
                    params.y = startY + dy
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(openIntent)
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            bubbleView = container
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

    private class HighlightPointerView(
        context: Context,
        private val label: String,
        private val isShowMode: Boolean
    ) : View(context) {
        private val ringColor = if (isShowMode) Color.rgb(16, 185, 129) else Color.rgb(6, 182, 212)
        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = ringColor
        }
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 14f
            color = Color.argb(60, Color.red(ringColor), Color.green(ringColor), Color.blue(ringColor))
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(55, Color.red(ringColor), Color.green(ringColor), Color.blue(ringColor))
        }
        private val textBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(235, 9, 13, 24)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = (minOf(width, height) * 0.24f)
            canvas.drawCircle(cx, cy, r + 5f, haloPaint)
            canvas.drawCircle(cx, cy, r, fillPaint)
            canvas.drawCircle(cx, cy, r, outerPaint)
            canvas.drawCircle(cx, cy, 8f, outerPaint)
            if (label.isNotBlank()) {
                val short = label.take(20)
                val tw = textPaint.measureText(short)
                val ty = (cy - r - 22f).coerceAtLeast(36f)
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
