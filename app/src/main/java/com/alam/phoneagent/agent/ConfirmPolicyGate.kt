package com.alam.phoneagent.agent

import kotlinx.coroutines.CompletableDeferred

/**
 * Mandatory human-in-the-loop gate modeled after OpenPhoneUse's ConfirmPolicyGate.
 * Checks both LLM-declared risk AND deterministic keyword heuristics (English + Hindi).
 */
object ConfirmPolicyGate {

    private val MONEY_WORDS = listOf(
        "pay", "payment", "upi", "transfer", "checkout", "buy now", "place order",
        "purchase", "send money", "debit", "credit", "₹", "rs.", "inr",
        "भुगतान", "पेमेंट", "खरीदें", "पैसे"
    )
    private val DELETE_WORDS = listOf(
        "delete", "remove", "erase", "uninstall", "factory reset", "clear all",
        "wipe", "format", "trash", "हटाएं", "डिलीट", "मिटाएं", "अनइंस्टॉल"
    )
    private val SEND_WORDS = listOf(
        "send", "post", "publish", "submit", "reply", "forward", "tweet", "share",
        "भेजें", "पोस्ट", "सबमिट"
    )
    private val SECURITY_WORDS = listOf(
        "password", "passcode", "pin", "otp", "2fa", "grant permission", "allow all",
        "developer", "disable", "turn off security", "पासवर्ड", "ओटीपी"
    )

    fun evaluateRisk(action: AgentAction, targetLabel: String): RiskLevel {
        val declared = action.risk
        if (declared != RiskLevel.SAFE) return declared

        if (action.action in setOf("share_text", "dial_number")) {
            return RiskLevel.EXTERNAL_SEND
        }

        if (action.action !in setOf("tap_node", "tap_xy", "double_tap", "long_press", "type", "open_url")) {
            return RiskLevel.SAFE
        }

        val combined = "$targetLabel ${action.text} ${action.thought}".lowercase()
        return when {
            MONEY_WORDS.any { combined.contains(it) } -> RiskLevel.MONEY
            DELETE_WORDS.any { combined.contains(it) } -> RiskLevel.DELETE
            SECURITY_WORDS.any { combined.contains(it) } -> RiskLevel.SECURITY
            SEND_WORDS.any { combined.contains(it) } &&
                action.action in setOf("tap_node", "tap_xy", "double_tap") -> RiskLevel.EXTERNAL_SEND
            else -> RiskLevel.SAFE
        }
    }

    fun requiresUserApproval(risk: RiskLevel): Boolean = risk != RiskLevel.SAFE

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
