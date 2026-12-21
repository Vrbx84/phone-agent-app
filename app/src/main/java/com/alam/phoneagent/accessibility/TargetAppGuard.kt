package com.alam.phoneagent.accessibility

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Strict package blocklist inspired by OpenDroid's TargetAppGuard.
 * Immediately pauses automation when banking, UPI, password manager,
 * or authenticator apps come into the foreground.
 */
class TargetAppGuard(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isEnabled = MutableStateFlow(prefs.getBoolean(KEY_ENABLED, true))
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _blockedPackages = MutableStateFlow(loadBlockedSet())
    val blockedPackages: StateFlow<Set<String>> = _blockedPackages.asStateFlow()

    private fun loadBlockedSet(): Set<String> {
        val saved = prefs.getStringSet(KEY_PACKAGES, null)
        return if (saved == null) DEFAULT_BLOCKED else saved.toSortedSet()
    }

    fun setEnabled(enabled: Boolean) {
        _isEnabled.value = enabled
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun addPackage(packageName: String) {
        val clean = packageName.trim().lowercase()
        if (clean.isEmpty() || !clean.contains(".")) return
        val updated = (_blockedPackages.value + clean).toSortedSet()
        _blockedPackages.value = updated
        prefs.edit().putStringSet(KEY_PACKAGES, updated).apply()
    }

    fun removePackage(packageName: String) {
        val updated = (_blockedPackages.value - packageName).toSortedSet()
        _blockedPackages.value = updated
        prefs.edit().putStringSet(KEY_PACKAGES, updated).apply()
    }

    fun resetDefaults() {
        _blockedPackages.value = DEFAULT_BLOCKED.toSortedSet()
        prefs.edit().putStringSet(KEY_PACKAGES, DEFAULT_BLOCKED).apply()
    }

    fun isBlocked(packageName: String?): Boolean {
        if (!_isEnabled.value || packageName.isNullOrBlank()) return false
        val pkg = packageName.lowercase()
        if (_blockedPackages.value.any { it.equals(pkg, ignoreCase = true) }) return true
        // Heuristic check for banking/authenticator keywords
        return BLOCKED_KEYWORDS.any { pkg.contains(it) }
    }

    companion object {
        private const val PREFS_NAME = "target_app_guard"
        private const val KEY_ENABLED = "guard_enabled"
        private const val KEY_PACKAGES = "blocked_packages"

        private val BLOCKED_KEYWORDS = listOf(
            "authenticator",
            "bitwarden",
            "keepass",
            "onepassword",
            "lastpass",
            "netbanking",
            "mobilebanking"
        )

        val DEFAULT_BLOCKED: Set<String> = sortedSetOf(
            // UPI & Payment Apps (India)
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.phonepe.app",                        // PhonePe
            "net.one97.paytm",                        // Paytm
            "in.org.npci.upiapp",                     // BHIM
            "in.amazon.mShop.android.shopping",       // Amazon (Pay)
            "com.dreamplug.androidapp",               // CRED
            "com.mobikwik_new",                       // MobiKwik
            // Major Banks
            "com.sbi.lotusintouch",                   // SBI YONO
            "com.csam.icici.bank.imobile",            // iMobile Pay
            "com.snapwork.hdfc",                      // HDFC Bank
            "com.axis.mobile",                        // Axis Mobile
            "com.msf.kbank.mobile",                   // Kotak Bank
            "com.Version1",                           // PNB One
            "com.bob.mobilebanking",                  // Bank of Baroda
            // Password Managers & 2FA
            "com.x8bit.bitwarden",
            "com.agilebits.onepassword",
            "com.lastpass.lpandroid",
            "com.google.android.apps.authenticator2",
            "com.authy.authy",
            "keepass2android.keepass2android"
        )
    }
}
