package com.alam.phoneagent.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.accessibility.GestureController

/**
 * Zero-LLM, < 40ms instant command router for common English/Hindi/Hinglish intents.
 * Bypasses slow cloud API round-trips completely when the command is unambiguous!
 */
object FastCommandRouter {

    data class FastResult(
        val handled: Boolean,
        val summary: String = "",
        val launchedMedia: Boolean = false
    )

    fun tryExecute(context: Context, rawGoal: String): FastResult {
        val text = rawGoal.trim()
        val low = text.lowercase()
            .replace(Regex("[.,!?]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (low.isEmpty()) return FastResult(false)

        // 1. Direct YouTube search ("search youtube for X" / "youtube par X chalao")
        val ytSearch = Regex("""^(?:search\s+youtube\s+(?:for\s+)?|youtube\s+(?:par|pe|mein)\s+)(.+?)(?:\s+(?:chalao|search\s+karo|play\s+karo|dekho|lagao))?$""")
            .find(low)?.groupValues?.getOrNull(1)?.trim()
        if (!ytSearch.isNullOrBlank() && ytSearch.length >= 2) {
            val encoded = URLEncoder.encode(ytSearch, "UTF-8")
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(intent)
                FastResult(true, "Opened YouTube search: $ytSearch", launchedMedia = true)
            }.getOrDefault(FastResult(false))
        }

        // 2. Simple global navigation commands
        val svc = AgentAccessibilityService.instance
        if (svc != null) {
            when (low) {
                "back", "go back", "piche", "piche jao", "पीछे", "पीछे जाओ" -> {
                    GestureController.globalBack(svc)
                    return FastResult(true, "Went back")
                }
                "home", "go home", "home screen", "होम" -> {
                    GestureController.globalHome(svc)
                    return FastResult(true, "Opened Home screen")
                }
                "recents", "recent apps" -> {
                    GestureController.globalRecents(svc)
                    return FastResult(true, "Opened recent apps")
                }
                "notifications", "open notifications", "show notifications" -> {
                    GestureController.globalNotifications(svc)
                    return FastResult(true, "Opened notifications")
                }
                "quick settings" -> {
                    GestureController.globalQuickSettings(svc)
                    return FastResult(true, "Opened quick settings")
                }
                "scroll down", "niche scroll karo", "neeche scroll karo", "नीचे स्क्रॉल", "नीचे जाओ" -> {
                    val ok = GestureController.scrollFireAndForget(svc, "down")
                    return FastResult(ok, "Scrolled down")
                }
                "scroll up", "upar scroll karo", "ऊपर स्क्रॉल", "ऊपर जाओ" -> {
                    val ok = GestureController.scrollFireAndForget(svc, "up")
                    return FastResult(ok, "Scrolled up")
                }
            }
        }

        // 3. Settings shortcuts
        when (low) {
            "open settings", "settings", "settings kholo", "सेटिंग्स खोलो" ->
                return FastResult(true, IntentActions.openSettings(context))
            "open wifi", "wifi settings", "open wifi settings", "wifi kholo" ->
                return FastResult(true, IntentActions.openWifiSettings(context))
            "open bluetooth", "bluetooth settings", "open bluetooth settings", "bluetooth kholo" ->
                return FastResult(true, IntentActions.openBluetoothSettings(context))
        }

        // 4. Quick alarm ("set alarm 7 am" / "set alarm for 7:30 am" / "7 baje ka alarm")
        val alarmRegex = Regex("""(?:set\s+(?:an?\s+)?alarm\s+(?:for\s+)?|^)(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje)?(?:\s+(?:ka\s+)?alarm)?$""")
        if (low.contains("alarm")) {
            val m = alarmRegex.find(low)
            if (m != null) {
                var hr = m.groupValues[1].toIntOrNull() ?: -1
                val min = m.groupValues[2].toIntOrNull() ?: 0
                val meridiem = m.groupValues[3]
                if (hr in 0..23 && min in 0..59) {
                    if (meridiem == "pm" && hr in 1..11) hr += 12
                    if (meridiem == "am" && hr == 12) hr = 0
                    return FastResult(true, IntentActions.setAlarm(context, hr, min, ""))
                }
            }
        }

        // 5. Simple timer ("set timer 5 minutes" / "timer 30 seconds")
        if (low.contains("timer")) {
            val tm = Regex("""(\d+)\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr)""").find(low)
            if (tm != null) {
                val n = tm.groupValues[1].toIntOrNull() ?: 0
                val unit = tm.groupValues[2]
                val secs = when {
                    unit.startsWith("h") -> n * 3600
                    unit.startsWith("m") -> n * 60
                    else -> n
                }
                if (secs > 0) return FastResult(true, IntentActions.setTimer(context, secs, ""))
            }
        }

        // 6. Simple app launch ("open youtube", "youtube chalao", "youtube kholo", "यूट्यूब चलाओ")
        val openMatch = Regex("""^(?:open|launch|start)\s+([a-z0-9\s._-]+)$""").find(low)
            ?: Regex("""^([a-z0-9\s._-]+?)\s+(?:chalao|chala\s+do|kholo|khol\s+do|open\s+karo)$""").find(low)
            ?: Regex("""^(.+?)\s+(?:चलाओ|खोलो|ओपन\s+करो)$""").find(low)

        if (openMatch != null) {
            val rawApp = openMatch.groupValues[1].trim()
            // Avoid intercepting compound commands like "open youtube and search ..."
            if (!rawApp.contains(" and ") && !rawApp.contains(" aur ") && !rawApp.contains(" और ") && rawApp.length in 2..28) {
                val mapped = normalizeAppAlias(rawApp)
                val out = IntentActions.openApp(context, mapped)
                if (out.startsWith("Opened ")) {
                    val isMedia = mapped.lowercase() in setOf("youtube", "spotify", "netflix", "youtube music", "prime video", "hotstar", "vlc")
                    return FastResult(true, out, launchedMedia = isMedia)
                }
            }
        }

        return FastResult(false)
    }

    private fun normalizeAppAlias(raw: String): String {
        return when (raw.lowercase()) {
            "यूट्यूब", "yt", "you tube" -> "YouTube"
            "व्हाट्सएप", "whatsapp", "wa" -> "WhatsApp"
            "इंस्टाग्राम", "insta" -> "Instagram"
            "कैमरा", "cam" -> "Camera"
            "क्रोम" -> "Chrome"
            "स्पॉटिफ़ाई", "स्पोटिफाई" -> "Spotify"
            "मैप्स", "google maps" -> "Maps"
            "घड़ी", "अलार्म" -> "Clock"
            "प्ले स्टोर", "playstore" -> "Play Store"
            "गैलरी", "photos" -> "Photos"
            "फ़ोन", "फोन", "dialer", "phone" -> "Phone"
            else -> raw
        }
    }
}
