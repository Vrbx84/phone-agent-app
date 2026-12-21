package com.alam.phoneagent.agent

import android.content.Context
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Persists user approval preferences so users never have to re-approve the same
 * app or action category repeatedly.
 */
class TrustPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _autoApproveSend = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SEND, false))
    val autoApproveSend: StateFlow<Boolean> = _autoApproveSend.asStateFlow()

    private val _autoApproveDelete = MutableStateFlow(prefs.getBoolean(KEY_AUTO_DELETE, false))
    val autoApproveDelete: StateFlow<Boolean> = _autoApproveDelete.asStateFlow()

    private val _allowPhoneDialer = MutableStateFlow(prefs.getBoolean(KEY_ALLOW_PHONE_DIALER, false))
    val allowPhoneDialer: StateFlow<Boolean> = _allowPhoneDialer.asStateFlow()

    private val _trustedPackages = MutableStateFlow(
        (prefs.getStringSet(KEY_TRUSTED_PKGS, emptySet()) ?: emptySet()).toSortedSet()
    )
    val trustedPackages: StateFlow<Set<String>> = _trustedPackages.asStateFlow()

    fun setAutoApproveSend(enabled: Boolean) {
        _autoApproveSend.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_SEND, enabled).apply()
    }

    fun setAutoApproveDelete(enabled: Boolean) {
        _autoApproveDelete.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_DELETE, enabled).apply()
    }

    fun setAllowPhoneDialer(enabled: Boolean) {
        _allowPhoneDialer.value = enabled
        prefs.edit().putBoolean(KEY_ALLOW_PHONE_DIALER, enabled).apply()
    }

    fun trustPackage(packageName: String) {
        val clean = packageName.trim().lowercase()
        if (clean.isEmpty() || !clean.contains(".")) return
        val updated = (_trustedPackages.value + clean).toSortedSet()
        _trustedPackages.value = updated
        prefs.edit().putStringSet(KEY_TRUSTED_PKGS, updated).apply()
    }

    fun untrustPackage(packageName: String) {
        val updated = (_trustedPackages.value - packageName).toSortedSet()
        _trustedPackages.value = updated
        prefs.edit().putStringSet(KEY_TRUSTED_PKGS, updated).apply()
    }

    fun isPackageTrusted(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return _trustedPackages.value.contains(packageName.trim().lowercase())
    }

    companion object {
        private const val PREFS_NAME = "trust_preferences"
        private const val KEY_AUTO_SEND = "auto_approve_send"
        private const val KEY_AUTO_DELETE = "auto_approve_delete"
        private const val KEY_ALLOW_PHONE_DIALER = "allow_phone_dialer"
        private const val KEY_TRUSTED_PKGS = "trusted_packages"
    }
}

enum class ApprovalDecision { DENY, ALLOW_ONCE, ALLOW_ALWAYS_APP }

/**
 * Human-in-the-loop safety gate using strict WHOLE-WORD regex matching on the
 * actual target label (NOT verbose LLM thought prose) to eliminate false positives
 * like "display"/"replay" matching "pay" or "opinion" matching "pin".
 */
object ConfirmPolicyGate {

    private val MONEY_REGEX = Regex(
        """\b(pay|payment|upi|transfer|checkout|buy\s+now|place\s+order|purchase|send\s+money|debit|inr)\b|₹|भुगतान|पेमेंट|खरीदें""",
        RegexOption.IGNORE_CASE
    )
    private val DELETE_REGEX = Regex(
        """\b(delete|erase|uninstall|factory\s+reset|clear\s+all|wipe|format)\b|हटाएं|डिलीट|मिटाएं|अनइंस्टॉल""",
        RegexOption.IGNORE_CASE
    )
    private val SEND_REGEX = Regex(
        """\b(send|post|publish|submit|forward|tweet)\b|भेजें|पोस्ट|सबमिट""",
        RegexOption.IGNORE_CASE
    )
    private val SECURITY_REGEX = Regex(
        """\b(password|passcode|otp|2fa|grant\s+permission|disable\s+security)\b|पासवर्ड|ओटीपी""",
        RegexOption.IGNORE_CASE
    )
    private val PHONE_APP_WORD_REGEX = Regex(
        """\b(phone|dialer|contacts?|phonebook|incallui)\b""",
        RegexOption.IGNORE_CASE
    )
    private val PHONE_APP_HI_SET = setOf(
        "फ़ोन", "फोन", "डायलर", "कॉन्टैक्ट", "कॉन्टैक्ट्स", "कांटेक्ट", "कॉल"
    )
    private val PHONE_PACKAGES = setOf(
        "com.samsung.android.dialer",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.android.phone",
        "com.samsung.android.app.contacts",
        "com.google.android.contacts",
        "com.android.contacts",
        "com.android.incallui",
        "com.samsung.android.incallui"
    )
    private val PHONE_GOAL_REGEX = Regex(
        """\b(call|calling|dial|dialer|phone|phonebook|contacts?|ring)\b|कॉल|फ़ोन|फोन|डायलर|कॉन्टैक्ट|कांटेक्ट|नंबर\s+मिला""",
        RegexOption.IGNORE_CASE
    )

    fun isPhoneAppName(rawApp: String): Boolean {
        val clean = rawApp.trim().lowercase()
        if (clean.isEmpty()) return false
        return clean in PHONE_PACKAGES ||
            clean in PHONE_APP_HI_SET ||
            PHONE_APP_WORD_REGEX.containsMatchIn(clean) ||
            PHONE_APP_HI_SET.any { clean == it || clean.startsWith("$it ") || clean.endsWith(" $it") } ||
            clean.contains(".dialer") ||
            clean.contains(".incallui") ||
            clean.contains(".android.contacts") ||
            clean.contains(".android.phone") ||
            clean.contains(".app.contacts")
    }

    fun isPhoneDialerAction(action: AgentAction): Boolean {
        val act = action.action.lowercase()
        if (act == "dial_number") return true
        if (act == "open_app") {
            return isPhoneAppName(action.app.ifBlank { action.text })
        }
        return false
    }

    fun goalExplicitlyRequestsPhone(goal: String): Boolean =
        PHONE_GOAL_REGEX.containsMatchIn(goal)

    fun evaluateRisk(action: AgentAction, targetLabel: String): RiskLevel {
        val declared = action.risk
        if (declared != RiskLevel.SAFE) return declared

        if (action.action in setOf("share_text", "dial_number") || isPhoneDialerAction(action)) {
            return RiskLevel.EXTERNAL_SEND
        }

        if (action.action !in setOf("tap_node", "tap_xy", "double_tap", "long_press", "open_url")) {
            return RiskLevel.SAFE
        }

        // Only inspect actual visible control label (never noisy LLM thought prose)
        val label = targetLabel.trim()
        if (label.isEmpty()) return RiskLevel.SAFE

        return when {
            MONEY_REGEX.containsMatchIn(label) -> RiskLevel.MONEY
            DELETE_REGEX.containsMatchIn(label) -> RiskLevel.DELETE
            SECURITY_REGEX.containsMatchIn(label) -> RiskLevel.SECURITY
            SEND_REGEX.containsMatchIn(label) -> RiskLevel.EXTERNAL_SEND
            else -> RiskLevel.SAFE
        }
    }

    /**
     * Checks whether this risk still requires asking the user, respecting their
     * saved TrustPreferences ("once allowed, don't keep asking").
     * MONEY & SECURITY always ask unless explicitly approved per action.
     */
    fun requiresUserApproval(
        risk: RiskLevel,
        packageName: String,
        trustPrefs: TrustPreferences
    ): Boolean {
        if (risk == RiskLevel.SAFE) return false
        if (risk == RiskLevel.MONEY || risk == RiskLevel.SECURITY) return true

        val appTrusted = trustPrefs.isPackageTrusted(packageName)
        return when (risk) {
            RiskLevel.EXTERNAL_SEND -> !appTrusted && !trustPrefs.autoApproveSend.value
            RiskLevel.DELETE -> !appTrusted && !trustPrefs.autoApproveDelete.value
            else -> true
        }
    }

    class PendingGate<T> {
        @Volatile
        private var current: CompletableDeferred<T>? = null

        fun create(): CompletableDeferred<T> {
            current?.cancel()
            return CompletableDeferred<T>().also { current = it }
        }

        fun resolve(value: T) {
            current?.complete(value)
            current = null
        }

        fun cancel() {
            current?.cancel()
            current = null
        }
    }
}
