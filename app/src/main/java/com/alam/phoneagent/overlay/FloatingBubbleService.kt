package com.alam.phoneagent.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Skydive-style floating status pill, visual tap/highlight pointer (for both
 * Do mode tap feedback and Show mode visual guidance), and one-tap red STOP kill-switch.
 */
class FloatingBubbleService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var statusTextView: TextView? = null
    private var pointerView: HighlightPointerView? = null
    private var hidePointerRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        _instance = this
        _isRunning.value = true
        createNotificationChannel()
        startForeground(NOTIF_ID, buildNotification("Ready"))

        if (Settings.canDrawOverlays(this)) {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            showBubble()
        }

        val app = applicationContext as PhoneAgentApp
        scope.launch {
            app.agentLoop.uiState.collect { state ->
                val shortStatus = when {
                    state.isRunning -> "⚡ ${state.currentStep}/${state.maxSteps} · ${state.mode.shortLabel}"
                    state.pausedReason.isNotBlank() -> "⏸ Guard"
                    else -> "● Ready"
                }
                statusTextView?.text = shortStatus
                val nm = getSystemService(NotificationManager::class.java)
                nm.notify(NOTIF_ID, buildNotification(state.statusText.ifBlank { shortStatus }))
            }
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

    /**
     * Draws a glowing ring + label at (x, y) on top of any app.
     * Used right before tapping in DO mode, and as the highlight guide in SHOW mode.
     */
    fun showTapHighlight(x: Float, y: Float, label: String, isShowMode: Boolean, durationMs: Long = 900L) {
        mainHandler.post {
            val wm = windowManager ?: return@post
            if (!Settings.canDrawOverlays(this)) return@post

            removeViewSafe(pointerView)
            hidePointerRunnable?.let { mainHandler.removeCallbacks(it) }

            val view = HighlightPointerView(this, label, isShowMode)
            val size = (160 * resources.displayMetrics.density).toInt()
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

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(
                (12 * density).toInt(),
                (7 * density).toInt(),
                (8 * density).toInt(),
                (7 * density).toInt()
            )
            background = GradientDrawable().apply {
                setColor(Color.argb(235, 15, 23, 42))
                cornerRadius = 999f
                setStroke((1 * density).toInt(), Color.argb(200, 59, 130, 246))
            }
        }

        val statusTv = TextView(this).apply {
            text = "● Ready"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, 0, (10 * density).toInt(), 0)
        }
        statusTextView = statusTv

        val stopBtn = TextView(this).apply {
            text = "STOP"
            setTextColor(Color.WHITE)
            textSize = 11f
            setPadding(
                (10 * density).toInt(),
                (4 * density).toInt(),
                (10 * density).toInt(),
                (4 * density).toInt()
            )
            background = GradientDrawable().apply {
                setColor(Color.rgb(239, 68, 68))
                cornerRadius = 999f
            }
            setOnClickListener {
                (applicationContext as PhoneAgentApp).agentLoop.stop("Stopped via floating STOP button")
            }
        }

        container.addView(statusTv)
        container.addView(stopBtn)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (160 * density).toInt()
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
        private val ringColor = if (isShowMode) Color.rgb(16, 185, 129) else Color.rgb(59, 130, 246)
        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = ringColor
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(65, Color.red(ringColor), Color.green(ringColor), Color.blue(ringColor))
        }
        private val textBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(230, 15, 23, 42)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f
            isFakeBoldText = true
            textAlign = Paint.Align.CENTER
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = (minOf(width, height) * 0.24f)
            canvas.drawCircle(cx, cy, r, fillPaint)
            canvas.drawCircle(cx, cy, r, outerPaint)
            canvas.drawCircle(cx, cy, 8f, outerPaint)
            if (label.isNotBlank()) {
                val short = label.take(20)
                val tw = textPaint.measureText(short)
                val ty = (cy - r - 18f).coerceAtLeast(36f)
                canvas.drawRoundRect(
                    cx - tw / 2f - 14f,
                    ty - 28f,
                    cx + tw / 2f + 14f,
                    ty + 10f,
                    12f,
                    12f,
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
