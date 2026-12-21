package com.alam.phoneagent.llm

import android.content.Context
import com.alam.phoneagent.security.SecureKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores universal AI provider profiles with:
 * - Android Keystore AES-256-GCM encryption for API keys
 * - Ordered priority list for automatic failover
 * - Live latency & call counters
 */
class ProviderRepository(
    context: Context,
    private val secureKeyStore: SecureKeyStore
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _profiles = MutableStateFlow(loadProfiles())
    val profiles: StateFlow<List<ApiProviderProfile>> = _profiles.asStateFlow()

    private val _activeId = MutableStateFlow(
        prefs.getString(KEY_ACTIVE_ID, null) ?: _profiles.value.firstOrNull()?.id.orEmpty()
    )
    val activeId: StateFlow<String> = _activeId.asStateFlow()

    fun getActiveProfile(): ApiProviderProfile? {
        val list = _profiles.value
        return list.firstOrNull { it.id == _activeId.value } ?: list.firstOrNull()
    }

    /**
     * Returns the ordered failover chain: active profile first, then any other
     * configured profiles that have a valid stored API key.
     */
    fun getFailoverChain(includeBackups: Boolean): List<Pair<ApiProviderProfile, String>> {
        val active = getActiveProfile() ?: return emptyList()
        val ordered = mutableListOf(active)
        if (includeBackups) {
            for (p in _profiles.value) {
                if (p.id != active.id && hasApiKey(p.id) && p.modelId.isNotBlank()) {
                    ordered += p
                }
            }
        }
        return ordered.map { it to getApiKey(it.id) }
    }

    fun getApiKey(profileId: String): String =
        secureKeyStore.getSecret(secretKeyFor(profileId))

    fun hasApiKey(profileId: String): Boolean = getApiKey(profileId).isNotBlank()

    fun setActive(profileId: String) {
        if (_profiles.value.none { it.id == profileId }) return
        _activeId.value = profileId
        prefs.edit().putString(KEY_ACTIVE_ID, profileId).apply()
    }

    fun moveUp(profileId: String) {
        val list = _profiles.value.toMutableList()
        val idx = list.indexOfFirst { it.id == profileId }
        if (idx <= 0) return
        val item = list.removeAt(idx)
        list.add(idx - 1, item)
        _profiles.value = list
        saveProfiles(list)
    }

    fun recordCallResult(profileId: String, latencyMs: Long, errorMsg: String = "") {
        val updated = _profiles.value.map {
            if (it.id == profileId) {
                it.copy(
                    lastLatencyMs = if (latencyMs > 0) latencyMs else it.lastLatencyMs,
                    totalCalls = it.totalCalls + 1,
                    lastError = errorMsg.take(120)
                )
            } else it
        }
        _profiles.value = updated
        saveProfiles(updated)
    }

    fun upsertProfile(profile: ApiProviderProfile, apiKey: String?) {
        val current = _profiles.value.toMutableList()
        val idx = current.indexOfFirst { it.id == profile.id }
        if (idx >= 0) {
            current[idx] = profile
        } else {
            current.add(profile)
        }
        _profiles.value = current
        saveProfiles(current)

        if (apiKey != null) {
            secureKeyStore.putSecret(secretKeyFor(profile.id), apiKey.trim())
        }
        if (_activeId.value.isBlank() || current.size == 1) {
            setActive(profile.id)
        }
    }

    fun deleteProfile(profileId: String) {
        val updated = _profiles.value.filterNot { it.id == profileId }
        _profiles.value = updated
        saveProfiles(updated)
        secureKeyStore.removeSecret(secretKeyFor(profileId))
        if (_activeId.value == profileId) {
            val next = updated.firstOrNull()?.id.orEmpty()
            _activeId.value = next
            prefs.edit().putString(KEY_ACTIVE_ID, next).apply()
        }
    }

    private fun loadProfiles(): List<ApiProviderProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return defaultSeedProfiles()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<ApiProviderProfile>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val proto = runCatching {
                    ProviderProtocol.valueOf(o.optString("protocol"))
                }.getOrDefault(ProviderProtocol.OPENAI_COMPATIBLE)
                list += ApiProviderProfile(
                    id = o.getString("id"),
                    name = o.optString("name", "Custom Model"),
                    protocol = proto,
                    baseUrl = o.optString("baseUrl", ""),
                    modelId = o.optString("modelId", ""),
                    supportsVision = o.optBoolean("supportsVision", true),
                    authHeaderName = o.optString("authHeaderName", "Authorization"),
                    authPrefix = o.optString("authPrefix", "Bearer "),
                    customHeadersJson = o.optString("customHeadersJson", ""),
                    maxTokens = o.optInt("maxTokens", 1024),
                    temperature = o.optDouble("temperature", 0.2).toFloat(),
                    lastLatencyMs = o.optLong("lastLatencyMs", 0L),
                    totalCalls = o.optInt("totalCalls", 0),
                    lastError = o.optString("lastError", "")
                )
            }
            if (list.isEmpty()) defaultSeedProfiles() else list
        }.getOrElse { defaultSeedProfiles() }
    }

    private fun saveProfiles(list: List<ApiProviderProfile>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("protocol", p.protocol.name)
                    put("baseUrl", p.baseUrl)
                    put("modelId", p.modelId)
                    put("supportsVision", p.supportsVision)
                    put("authHeaderName", p.authHeaderName)
                    put("authPrefix", p.authPrefix)
                    put("customHeadersJson", p.customHeadersJson)
                    put("maxTokens", p.maxTokens)
                    put("temperature", p.temperature.toDouble())
                    put("lastLatencyMs", p.lastLatencyMs)
                    put("totalCalls", p.totalCalls)
                    put("lastError", p.lastError)
                }
            )
        }
        prefs.edit().putString(KEY_PROFILES, arr.toString()).apply()
    }

    private fun defaultSeedProfiles(): List<ApiProviderProfile> = listOf(
        ApiProviderProfile(
            id = "preset-openrouter",
            name = "OpenRouter (Any Model)",
            protocol = ProviderProtocol.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            modelId = "google/gemini-2.5-flash",
            supportsVision = true
        ),
        ApiProviderProfile(
            id = "preset-gemini",
            name = "Google Gemini",
            protocol = ProviderProtocol.GEMINI_NATIVE,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            modelId = "gemini-2.5-flash",
            supportsVision = true,
            authHeaderName = "x-goog-api-key",
            authPrefix = ""
        )
    )

    private fun secretKeyFor(profileId: String): String = "provider_key_$profileId"

    companion object {
        private const val PREFS_NAME = "llm_providers"
        private const val KEY_PROFILES = "profiles_json"
        private const val KEY_ACTIVE_ID = "active_profile_id"
    }
}
