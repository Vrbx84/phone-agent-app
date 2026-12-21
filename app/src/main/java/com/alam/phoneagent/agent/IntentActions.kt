package com.alam.phoneagent.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings

/**
 * Fast-path native Android Intents — way faster and more reliable than tapping through UI.
 */
object IntentActions {

    fun openApp(context: Context, appQuery: String): String {
        val q = appQuery.trim().lowercase()
        if (q.isEmpty()) return "Empty app name"

        val pm = context.packageManager

        // Direct package match first
        val direct = pm.getLaunchIntentForPackage(appQuery.trim())
        if (direct != null) {
            direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(direct)
            return "Opened $appQuery"
        }

        // Fuzzy match installed launcher labels
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(mainIntent, 0)
        val match = activities.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase()
            val pkg = it.activityInfo.packageName.lowercase()
            label == q || pkg == q
        } ?: activities.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase()
            val pkg = it.activityInfo.packageName.lowercase()
            label.contains(q) || pkg.contains(q)
        }

        if (match != null) {
            val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return "Opened ${match.loadLabel(pm)} (${match.activityInfo.packageName})"
            }
        }
        return "App not found: $appQuery"
    }

    fun openUrl(context: Context, url: String): String {
        val clean = url.trim()
        if (!clean.startsWith("https://") && !clean.startsWith("http://")) {
            return "Blocked non-HTTP URL: $clean"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened URL: $clean"
    }

    fun setAlarm(context: Context, hour: Int, minute: Int, label: String): String {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            if (label.isNotBlank()) putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "Alarm intent launched for %02d:%02d".format(hour, minute)
        }.getOrElse { "Failed to set alarm: ${it.message}" }
    }

    fun openSettings(context: Context): String {
        val intent = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return "Opened Settings"
    }
}
