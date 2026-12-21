package com.alam.phoneagent.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.accessibility.GestureController
import com.alam.phoneagent.overlay.FloatingBubbleService

/**
 * Zero-LLM, < 25ms instant command router for common English/Hindi/Hinglish intents.
 * Bypasses slow cloud API round-trips completely when the command is unambiguous!
 */
object FastCommandRouter {

    data class FastResult(
        val handled: Boolean,
        val summary: String = "",
        val launchedMedia: Boolean = false
    )

    private val FILLER_PREFIX = Regex(
        """^(?:hey\s+|ok\s+|okay\s+|hello\s+)?(?:friday|phone\s*agent|agent|bhai|yaar|प्लीज|कृपया|फ्राइडे|जरा|थोड़ा|भाई|अरे|सुनो|please|zara|thoda|abhi|ek\s+baar)\s+"""
    )
    private val FILLER_SUFFIX = Regex(
        """\s+(?:please|pls|bhai|yaar|abhi|karo|kar\s+do|kardo|kijiye|do|प्लीज|कृपया|जरा|थोड़ा|करो|कर\s+दो|कीजिए|दो|भाई)$"""
    )

    private fun normalize(rawGoal: String): String {
        var s = rawGoal.trim().lowercase()
            .replace(Regex("[.,!?।\"'`]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        repeat(3) {
            val next = s.replace(FILLER_PREFIX, "").replace(FILLER_SUFFIX, "").trim()
            if (next == s) return@repeat
            s = next
        }
        return s
    }

    /**
     * Checks whether a command is an unambiguous fast local intent (nav/scroll/open/settings)
     * so voice routing runs it IMMEDIATELY instead of feeding it to `steer()`!
     */
    fun isInstantLocalCommand(rawGoal: String): Boolean {
        val low = normalize(rawGoal)
        if (low.isEmpty()) return false
        return low in SCROLL_DOWN_SET ||
            low in SCROLL_UP_SET ||
            low in SCROLL_LEFT_SET ||
            low in SCROLL_RIGHT_SET ||
            low == "scroll" || low == "स्क्रॉल" ||
            (low.contains("scroll") && (low.contains("down") || low.contains("up") || low.contains("niche") || low.contains("neeche") || low.contains("upar") || low.contains("नीचे") || low.contains("ऊपर"))) ||
            low in BACK_SET ||
            low in HOME_SET ||
            low in RECENTS_SET ||
            low in NOTIF_SET ||
            low in QUICK_SETTINGS_SET ||
            low in SETTINGS_SET ||
            low in WIFI_SET ||
            low in BT_SET
    }

    fun tryExecute(context: Context, rawGoal: String): FastResult {
        val low = normalize(rawGoal)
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

        // 2. Simple global navigation & instant scroll commands (with visible drag cursor!)
        val svc = AgentAccessibilityService.instance
        if (svc != null) {
            val dm = svc.resources.displayMetrics
            val w = dm.widthPixels.toFloat()
            val h = dm.heightPixels.toFloat()
            val bubble = FloatingBubbleService.instance
            when {
                low in BACK_SET -> {
                    GestureController.globalBack(svc)
                    return FastResult(true, "Went back")
                }
                low in HOME_SET -> {
                    GestureController.globalHome(svc)
                    return FastResult(true, "Opened Home screen")
                }
                low in RECENTS_SET -> {
                    GestureController.globalRecents(svc)
                    return FastResult(true, "Opened recent apps")
                }
                low in NOTIF_SET -> {
                    GestureController.globalNotifications(svc)
                    return FastResult(true, "Opened notifications")
                }
                low in QUICK_SETTINGS_SET -> {
                    GestureController.globalQuickSettings(svc)
                    return FastResult(true, "Opened quick settings")
                }
                low in SCROLL_DOWN_SET || (low.contains("scroll") && (low.contains("down") || low.contains("niche") || low.contains("neeche") || low.contains("नीचे"))) -> {
                    bubble?.dragCursor(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.24f, "Scroll", 250L)
                    val ok = GestureController.scrollFireAndForget(svc, "down")
                    return FastResult(ok, "Scrolled down")
                }
                low in SCROLL_UP_SET || (low.contains("scroll") && (low.contains("up") || low.contains("upar") || low.contains("ऊपर"))) -> {
                    bubble?.dragCursor(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.74f, "Scroll up", 250L)
                    val ok = GestureController.scrollFireAndForget(svc, "up")
                    return FastResult(ok, "Scrolled up")
                }
                low in SCROLL_LEFT_SET -> {
                    bubble?.dragCursor(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f, "Swipe", 220L)
                    val ok = GestureController.scrollFireAndForget(svc, "left")
                    return FastResult(ok, "Scrolled left")
                }
                low in SCROLL_RIGHT_SET -> {
                    bubble?.dragCursor(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f, "Swipe", 220L)
                    val ok = GestureController.scrollFireAndForget(svc, "right")
                    return FastResult(ok, "Scrolled right")
                }
                low == "scroll" || low == "स्क्रॉल" -> {
                    bubble?.dragCursor(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.24f, "Scroll", 250L)
                    val ok = GestureController.scrollFireAndForget(svc, "down")
                    return FastResult(ok, "Scrolled down")
                }
            }
        }

        // 3. Settings shortcuts
        when {
            low in SETTINGS_SET -> return FastResult(true, IntentActions.openSettings(context))
            low in WIFI_SET -> return FastResult(true, IntentActions.openWifiSettings(context))
            low in BT_SET -> return FastResult(true, IntentActions.openBluetoothSettings(context))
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

    private val SCROLL_DOWN_SET = setOf(
        "scroll", "scroll down", "swipe up", "slide up", "page down", "go down", "move down",
        "niche", "neeche", "niche scroll", "neeche scroll", "niche ja", "niche jao", "neeche jao",
        "aur niche", "aur neeche", "aage", "aage badho", "down",
        "नीचे", "स्क्रॉल", "नीचे स्क्रॉल", "स्क्रॉल डाउन", "और नीचे", "नीचे करो", "नीचे जाओ", "आगे बढ़ो", "स्वाइप अप", "पेज डाउन"
    )
    private val SCROLL_UP_SET = setOf(
        "scroll up", "swipe down", "slide down", "page up", "go up", "move up",
        "upar", "oopar", "upar scroll", "oopar scroll", "upar ja", "upar jao", "aur upar", "up",
        "ऊपर", "ऊपर स्क्रॉल", "स्क्रॉल अप", "और ऊपर", "ऊपर करो", "ऊपर जाओ", "स्वाइप डाउन", "पेज अप"
    )
    private val SCROLL_LEFT_SET = setOf("scroll left", "swipe left", "left scroll", "बाएं", "बाएं स्क्रॉल")
    private val SCROLL_RIGHT_SET = setOf("scroll right", "swipe right", "right scroll", "दाएं", "दाएं स्क्रॉल")
    private val BACK_SET = setOf("back", "go back", "piche", "piche jao", "peeche", "wapas", "वापस", "बैक", "पीछे", "पीछे जाओ", "पिछे")
    private val HOME_SET = setOf("home", "go home", "home screen", "होम", "होम स्क्रीन")
    private val RECENTS_SET = setOf("recents", "recent apps", "recent", "रीसेंट")
    private val NOTIF_SET = setOf("notifications", "open notifications", "show notifications", "notification", "नोटिफिकेशन")
    private val QUICK_SETTINGS_SET = setOf("quick settings", "control panel", "क्विक सेटिंग्स")
    private val SETTINGS_SET = setOf("open settings", "settings", "settings kholo", "सेटिंग्स", "सेटिंग्स खोलो", "सेटिंग खोलो")
    private val WIFI_SET = setOf("open wifi", "wifi settings", "open wifi settings", "wifi kholo", "वाइफाई", "वाईफाई")
    private val BT_SET = setOf("open bluetooth", "bluetooth settings", "open bluetooth settings", "bluetooth kholo", "ब्लूटूथ")
}
