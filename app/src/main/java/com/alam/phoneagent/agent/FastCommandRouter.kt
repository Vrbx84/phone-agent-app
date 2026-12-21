package com.alam.phoneagent.agent

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import java.net.URLEncoder
import com.alam.phoneagent.accessibility.AgentAccessibilityService
import com.alam.phoneagent.accessibility.GestureController
import com.alam.phoneagent.overlay.FloatingBubbleService

/**
 * Zero-LLM, < 25ms instant command router tuned for natural everyday English,
 * Hinglish, Devanagari Hindi, and mixed Hindi-English phrases.
 * Bypasses slow cloud API round-trips completely for unambiguous actions!
 */
object FastCommandRouter {

    data class FastResult(
        val handled: Boolean,
        val summary: String = "",
        val launchedMedia: Boolean = false,
        val blocked: Boolean = false
    )

    private val FILLER_PREFIX = Regex(
        """^(?:hey\s+|hi\s+|ok\s+|okay\s+|hello\s+|sun\s+|suno\s+|are\s+|arre\s+|अरे\s+|सुनो\s+|हेलो\s+|हैलो\s+|ओके\s+)?(?:friday|phone\s*agent|agent|bhai|yaar|boss|sir|प्लीज|कृपया|फ्राइडे|फ़्राइडे|भाई|यार|जरा|ज़रा|थोड़ा|थोड़ा\s+सा|एक\s+बार|एक\s+काम\s+करो|अभी|बस|तो|और|फिर|please|pls|plz|zara|jara|thoda|thoda\s+sa|ek\s+baar|ek\s+kaam\s+karo|abhi|bas|toh|to|aur|phir|fir|iska|isko|ise|is|ye|yeh)\s+"""
    )
    private val FILLER_SUFFIX = Regex(
        """\s+(?:please|pls|plz|bhai|yaar|abhi|na|ya|toh|to|karo|kar\s+do|kardo|kar\s+dena|kijiye|karna|do|de|dena|hai|ho|raha|प्लीज|कृपया|जरा|ज़रा|थोड़ा|करो|कर\s+दो|कर\s+देना|कीजिए|करना|दो|दे|देना|भाई|यार|ना|है|हो|भी|ही)$"""
    )

    private fun normalize(rawGoal: String): String {
        var s = rawGoal.trim().lowercase()
            .replace(Regex("[.,!?।\"'`~:;()\\[\\]]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        repeat(4) {
            val next = s.replace(FILLER_PREFIX, "").replace(FILLER_SUFFIX, "").trim()
            if (next == s) return@repeat
            s = next
        }
        return s
    }

    /**
     * Checks whether a command is an unambiguous fast local intent so voice
     * routing runs it IMMEDIATELY instead of feeding it into `steer()`!
     */
    fun isInstantLocalCommand(rawGoal: String): Boolean {
        val low = normalize(rawGoal)
        if (low.isEmpty()) return false
        return low in SCROLL_DOWN_SET ||
            low in SCROLL_UP_SET ||
            low in SCROLL_TOP_SET ||
            low in SCROLL_BOTTOM_SET ||
            low in SCROLL_LEFT_SET ||
            low in SCROLL_RIGHT_SET ||
            low in BACK_SET ||
            low in HOME_SET ||
            low in RECENTS_SET ||
            low in NOTIF_SET ||
            low in QUICK_SETTINGS_SET ||
            low in SETTINGS_SET ||
            low in WIFI_SET ||
            low in BT_SET ||
            low in VOL_UP_SET ||
            low in VOL_DOWN_SET ||
            low in MUTE_SET ||
            low in UNMUTE_SET ||
            hasFuzzyScroll(low) != null ||
            matchSimpleOpenApp(low) != null
    }

    private fun hasFuzzyScroll(low: String): String? {
        val mentionsScroll = low.contains("scroll") || low.contains("swipe") ||
            low.contains("slide") || low.contains("khiskao") ||
            low.contains("स्क्रॉल") || low.contains("स्वाइप") || low.contains("खिसकाओ")
        if (!mentionsScroll) return null
        return when {
            low.contains("up") || low.contains("upar") || low.contains("oopar") || low.contains("ऊपर") -> "up"
            low.contains("left") || low.contains("bay") || low.contains("बाएं") || low.contains("बाएँ") -> "left"
            low.contains("right") || low.contains("day") || low.contains("दाएं") || low.contains("दाएँ") -> "right"
            else -> "down"
        }
    }

    private fun matchSimpleOpenApp(low: String): String? {
        val openMatch = Regex("""^(?:open|launch|start|play|show)\s+([a-z0-9\s._-]+)$""").find(low)
            ?: Regex("""^([a-z0-9\s._-]+?)\s+(?:chalao|chala\s+do|kholo|khol\s+do|open\s+karo|chalu\s+karo|shuru\s+karo|start\s+karo|lagao|laga\s+do|nikalo|dikhao|dikhayo)$""").find(low)
            ?: Regex("""^(.+?)\s+(?:चलाओ|चला\s+दो|खोलो|खोल\s+दो|ओपन\s+करो|चालू\s+करो|चालु\s+करो|शुरू\s+करो|लगाओ|लगा\s+दो|दिखाओ|निकालो)$""").find(low)
            ?: return null
        val rawApp = openMatch.groupValues[1].trim()
        if (rawApp.length !in 2..28) return null
        // Never intercept compound multi-step commands like "youtube kholo aur gaana search karo"
        if (listOf(" and ", " aur ", " phir ", " fir ", " then ", " और ", " फिर ", " उसके बाद ").any { rawApp.contains(it) }) {
            return null
        }
        return rawApp
    }

    fun tryExecute(context: Context, rawGoal: String, allowPhoneDialer: Boolean = false): FastResult {
        val low = normalize(rawGoal)
        if (low.isEmpty()) return FastResult(false)

        // 0. Instant device volume controls (0ms, zero API tokens!)
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when {
            low in VOL_UP_SET -> {
                repeat(2) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                }
                return FastResult(true, "Volume up")
            }
            low in VOL_DOWN_SET -> {
                repeat(2) {
                    audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                }
                return FastResult(true, "Volume down")
            }
            low in MUTE_SET -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                return FastResult(true, "Muted media")
            }
            low in UNMUTE_SET -> {
                audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                return FastResult(true, "Unmuted media")
            }
        }

        // 1. Direct YouTube search (English + Hinglish + Devanagari!)
        val ytSearch = Regex(
            """^(?:search\s+youtube\s+(?:for\s+)?|youtube\s+(?:par|pe|mein|me)\s+|यूट्यूब\s+(?:पर|पे|में)\s+)(.+?)(?:\s+(?:chalao|chala\s+do|search\s+karo|play\s+karo|dekho|lagao|laga\s+do|dhundo|khojo|चलाओ|चला\s+दो|खोजो|ढूंढो|ढूँढो|सर्च\s+करो|लगाओ|देखो))?$"""
        ).find(low)?.groupValues?.getOrNull(1)?.trim()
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
            val fuzzyDir = hasFuzzyScroll(low)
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
                low in SCROLL_BOTTOM_SET -> {
                    bubble?.dragCursor(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.20f, "Scroll bottom", 260L)
                    GestureController.scrollFireAndForget(svc, "down")
                    GestureController.scrollFireAndForget(svc, "down")
                    return FastResult(true, "Scrolled down")
                }
                low in SCROLL_TOP_SET -> {
                    bubble?.dragCursor(w * 0.5f, h * 0.26f, w * 0.5f, h * 0.78f, "Scroll top", 260L)
                    GestureController.scrollFireAndForget(svc, "up")
                    GestureController.scrollFireAndForget(svc, "up")
                    return FastResult(true, "Scrolled up")
                }
                low in SCROLL_DOWN_SET || fuzzyDir == "down" -> {
                    bubble?.dragCursor(w * 0.5f, h * 0.72f, w * 0.5f, h * 0.24f, "Scroll", 240L)
                    val ok = GestureController.scrollFireAndForget(svc, "down")
                    return FastResult(ok, "Scrolled down")
                }
                low in SCROLL_UP_SET || fuzzyDir == "up" -> {
                    bubble?.dragCursor(w * 0.5f, h * 0.28f, w * 0.5f, h * 0.74f, "Scroll up", 240L)
                    val ok = GestureController.scrollFireAndForget(svc, "up")
                    return FastResult(ok, "Scrolled up")
                }
                low in SCROLL_LEFT_SET || fuzzyDir == "left" -> {
                    bubble?.dragCursor(w * 0.18f, h * 0.5f, w * 0.82f, h * 0.5f, "Swipe", 220L)
                    val ok = GestureController.scrollFireAndForget(svc, "left")
                    return FastResult(ok, "Scrolled left")
                }
                low in SCROLL_RIGHT_SET || fuzzyDir == "right" -> {
                    bubble?.dragCursor(w * 0.82f, h * 0.5f, w * 0.18f, h * 0.5f, "Swipe", 220L)
                    val ok = GestureController.scrollFireAndForget(svc, "right")
                    return FastResult(ok, "Scrolled right")
                }
            }
        }

        // 3. Settings shortcuts (English + Hinglish + Devanagari)
        when {
            low in SETTINGS_SET -> return FastResult(true, IntentActions.openSettings(context))
            low in WIFI_SET -> return FastResult(true, IntentActions.openWifiSettings(context))
            low in BT_SET -> return FastResult(true, IntentActions.openBluetoothSettings(context))
        }

        // 4. Quick alarm ("set alarm 7 am" / "7 baje ka alarm" / "7 बजे का अलार्म")
        val alarmRegex = Regex("""(?:set\s+(?:an?\s+)?alarm\s+(?:for\s+)?|^)(\d{1,2})(?::(\d{2}))?\s*(am|pm|baje|बजे)?(?:\s+(?:ka\s+|का\s+)?(?:alarm|अलार्म))?$""")
        if (low.contains("alarm") || low.contains("अलार्म")) {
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

        // 5. Simple timer ("set timer 5 minutes" / "timer 30 seconds" / "5 मिनट का टाइमर")
        if (low.contains("timer") || low.contains("टाइमर")) {
            val tm = Regex("""(\d+)\s*(second|seconds|sec|minute|minutes|min|hour|hours|hr|सेकंड|मिनट|घंटा|घंटे)""").find(low)
            if (tm != null) {
                val n = tm.groupValues[1].toIntOrNull() ?: 0
                val unit = tm.groupValues[2]
                val secs = when {
                    unit.startsWith("h") || unit.startsWith("घं") -> n * 3600
                    unit.startsWith("m") || unit.startsWith("मि") -> n * 60
                    else -> n
                }
                if (secs > 0) return FastResult(true, IntentActions.setTimer(context, secs, ""))
            }
        }

        // 6. Simple app launch ("open youtube", "youtube chalao", "यूट्यूब खोलो", "व्हाट्सएप चलाओ")
        val rawApp = matchSimpleOpenApp(low)
        if (rawApp != null) {
            val mapped = normalizeAppAlias(rawApp)
            if (!allowPhoneDialer && ConfirmPolicyGate.isPhoneAppName(mapped)) {
                return FastResult(
                    handled = true,
                    summary = "Blocked $mapped — enable 'Allow Auto-Open Phone / Dialer' in Control → Safety",
                    blocked = true
                )
            }
            val out = IntentActions.openApp(context, mapped)
            if (out.startsWith("Opened ")) {
                val isMedia = mapped.lowercase() in setOf(
                    "youtube", "spotify", "netflix", "youtube music", "prime video", "hotstar", "vlc"
                )
                return FastResult(true, out, launchedMedia = isMedia)
            }
        }

        return FastResult(false)
    }

    private fun normalizeAppAlias(raw: String): String {
        return when (raw.lowercase()) {
            "यूट्यूब", "यूटुब", "yt", "you tube", "utube" -> "YouTube"
            "व्हाट्सएप", "वाट्सएप", "वॉट्सऐप", "whatsapp", "wa", "whatapp" -> "WhatsApp"
            "इंस्टाग्राम", "इंस्टा", "insta" -> "Instagram"
            "कैमरा", "cam", "फोटो", "फ़ोटो" -> "Camera"
            "क्रोम", "ब्राउज़र", "browser" -> "Chrome"
            "गूगल", "google" -> "Google"
            "स्पॉटिफ़ाई", "स्पोटिफाई", "गाना" -> "Spotify"
            "मैप्स", "मैप", "google maps", "नक्शा" -> "Maps"
            "घड़ी", "अलार्म", "टाइमर" -> "Clock"
            "प्ले स्टोर", "प्लेस्टोर", "playstore" -> "Play Store"
            "गैलरी", "photos", "फ़ोटोज़", "तस्वीरें" -> "Photos"
            "फ़ोन", "फोन", "डायलर", "dialer", "phone" -> "Phone"
            "कैलकुलेटर", "हिसाब" -> "Calculator"
            "कैलेंडर" -> "Calendar"
            "कांटेक्ट", "कॉन्टैक्ट", "कॉन्टैक्ट्स" -> "Contacts"
            "मैसेज", "एसएमएस", "sms" -> "Messages"
            "टेलीग्राम" -> "Telegram"
            "फेसबुक", "फ़ेसबुक", "fb" -> "Facebook"
            "ट्विटर", "एक्स", "twitter" -> "X"
            "जीमेल", "ईमेल", "email" -> "Gmail"
            "फाइल", "फ़ाइल", "फाइल्स" -> "Files"
            "सेटिंग", "सेटिंग्स" -> "Settings"
            else -> raw
        }
    }

    private val SCROLL_DOWN_SET = setOf(
        "scroll", "scroll down", "swipe up", "slide up", "page down", "go down", "move down", "down",
        "niche", "neeche", "niche scroll", "neeche scroll", "niche khiskao", "neeche khiskao",
        "niche ja", "niche jao", "neeche jao", "niche chalo", "aur niche", "aur neeche",
        "aage", "aage badho", "aage badhao", "dusra dikhao", "doosra dikhao", "next page", "agla", "next",
        "नीचे", "स्क्रॉल", "स्क्रॉल डाउन", "नीचे स्क्रॉल", "नीचे खिसकाओ", "नीचे जाओ", "नीचे चलो",
        "और नीचे", "आगे", "आगे बढ़ो", "आगे बढ़ाओ", "दूसरा दिखाओ", "अगला", "स्वाइप अप", "पेज डाउन"
    )
    private val SCROLL_UP_SET = setOf(
        "scroll up", "swipe down", "slide down", "page up", "go up", "move up", "up",
        "upar", "oopar", "upar scroll", "oopar scroll", "upar khiskao",
        "upar ja", "upar jao", "upar chalo", "aur upar", "pichla", "previous",
        "ऊपर", "स्क्रॉल अप", "ऊपर स्क्रॉल", "ऊपर खिसकाओ", "ऊपर जाओ", "ऊपर चलो",
        "और ऊपर", "पिछला", "स्वाइप डाउन", "पेज अप"
    )
    private val SCROLL_TOP_SET = setOf("top", "scroll top", "go to top", "sabse upar", "shuru mein", "सबसे ऊपर", "शुरू में")
    private val SCROLL_BOTTOM_SET = setOf("bottom", "scroll bottom", "go to bottom", "sabse niche", "sabse neeche", "aakhir mein", "सबसे नीचे", "आखिर में")
    private val SCROLL_LEFT_SET = setOf("scroll left", "swipe left", "slide left", "left", "left scroll", "idhar", "bayein", "baye", "बाएं", "बाएँ", "इधर", "बाएं स्क्रॉल")
    private val SCROLL_RIGHT_SET = setOf("scroll right", "swipe right", "slide right", "right", "right scroll", "udhar", "dayein", "daye", "दाएं", "दाएँ", "उधर", "दाएं स्क्रॉल")
    private val BACK_SET = setOf("back", "go back", "piche", "piche jao", "piche chalo", "peeche", "peeche jao", "wapas", "waapis", "wapas jao", "waapis jao", "वापस", "वापस जाओ", "बैक", "पीछे", "पीछे जाओ", "पीछे चलो", "पिछे")
    private val HOME_SET = setOf("home", "go home", "home screen", "home pe", "home par", "bahar niklo", "main screen", "होम", "होम स्क्रीन", "होम पर", "होम पे", "बाहर निकलो", "मेन स्क्रीन")
    private val RECENTS_SET = setOf("recents", "recent apps", "recent", "background apps", "khule apps", "रीसेंट", "रीसेंट ऐप", "बैकग्राउंड ऐप", "खुले ऐप")
    private val NOTIF_SET = setOf("notifications", "open notifications", "show notifications", "notification", "नोटिफिकेशन", "नोटिफ़िकेशन")
    private val QUICK_SETTINGS_SET = setOf("quick settings", "control panel", "toggle panel", "क्विक सेटिंग्स", "कंट्रोल पैनल")
    private val SETTINGS_SET = setOf("open settings", "settings", "setting", "settings kholo", "setting kholo", "सेटिंग", "सेटिंग्स", "सेटिंग खोलो", "सेटिंग्स खोलो")
    private val WIFI_SET = setOf("open wifi", "wifi", "wi-fi", "wifi settings", "open wifi settings", "wifi kholo", "वाईफाई", "वाई-फाई", "वाइफाई")
    private val BT_SET = setOf("open bluetooth", "bluetooth", "bluetooth settings", "open bluetooth settings", "bluetooth kholo", "ब्लूटूथ")
    private val VOL_UP_SET = setOf("volume up", "volume badhao", "awaaz badhao", "awaz badhao", "sound badhao", "tej", "tej karo", "आवाज़ बढ़ाओ", "आवाज बढ़ाओ", "वॉल्यूम बढ़ाओ", "साउंड बढ़ाओ", "तेज़", "तेज")
    private val VOL_DOWN_SET = setOf("volume down", "volume kam", "awaaz kam", "awaz kam", "sound kam", "dheema", "dheere", "आवाज़ कम", "आवाज कम", "वॉल्यूम कम", "साउंड कम", "धीमा")
    private val MUTE_SET = setOf("mute", "silent", "awaaz band", "awaz band", "sound off", "म्यूट", "साइलेंट", "आवाज़ बंद", "आवाज बंद", "चुप")
    private val UNMUTE_SET = setOf("unmute", "sound on", "awaaz chalu", "awaz chalu", "अनम्यूट", "आवाज़ चालू", "आवाज चालू")
}
