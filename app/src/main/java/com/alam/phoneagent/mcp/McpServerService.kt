package com.alam.phoneagent.mcp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.alam.phoneagent.PhoneAgentApp
import com.alam.phoneagent.ui.MainActivity

/**
 * Foreground service keeping PhoneAgent's local loopback MCP server alive
 * while switching between Antigravity, Hermes, or any other MCP client app.
 */
class McpServerService : Service() {

    private var server: McpHttpServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val app = applicationContext as PhoneAgentApp
        server = McpHttpServer(app.mcpConfigStore, app.mcpToolExecutor)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = applicationContext as PhoneAgentApp
        val port = app.mcpConfigStore.port.value
        startForegroundSafe("Listening on 127.0.0.1:$port/mcp")

        val started = server?.start(port)
        if (started?.isFailure == true) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(
                NOTIF_ID,
                buildNotification("Failed to bind port $port: ${started.exceptionOrNull()?.message}")
            )
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.destroy()
        server = null
        super.onDestroy()
    }

    private fun startForegroundSafe(text: String) {
        val notif = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(
            CHANNEL_ID,
            "PhoneAgent MCP Server",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps the local loopback MCP server running for AI clients."
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification {
        val openPi = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopPi = PendingIntent.getService(
            this,
            1,
            Intent(this, McpServerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("PhoneAgent MCP Server")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setOngoing(true)
            .setContentIntent(openPi)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Stop",
                    stopPi
                ).build()
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "phoneagent_mcp_server"
        private const val NOTIF_ID = 4783
        const val ACTION_STOP = "com.alam.phoneagent.action.STOP_MCP"

        fun start(context: Context) {
            val intent = Intent(context, McpServerService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, McpServerService::class.java))
        }
    }
}
