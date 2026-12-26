package com.alam.phoneagent.mcp

import android.content.Context
import com.alam.phoneagent.security.SecureKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class McpLogEntry(
    val time: String,
    val tool: String,
    val ok: Boolean,
    val summary: String
)

data class McpServerState(
    val isRunning: Boolean = false,
    val bindAddress: String = McpConfigStore.LOOPBACK_HOST,
    val port: Int = McpConfigStore.DEFAULT_PORT,
    val requireAuth: Boolean = true,
    val requestCount: Int = 0,
    val lastToolName: String = "",
    val lastError: String = "",
    val recentCalls: List<McpLogEntry> = emptyList()
) {
    val endpointUrl: String
        get() = "http://$bindAddress:$port/mcp"
}

/**
 * Persists local MCP server settings and keeps the Bearer token encrypted
 * inside Android Keystore AES-256-GCM via SecureKeyStore.
 */
class McpConfigStore(
    context: Context,
    private val secureKeyStore: SecureKeyStore
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private val _port = MutableStateFlow(sanitizePort(prefs.getInt(KEY_PORT, DEFAULT_PORT)))
    val port: StateFlow<Int> = _port.asStateFlow()

    private val _requireAuth = MutableStateFlow(prefs.getBoolean(KEY_REQUIRE_AUTH, true))
    val requireAuth: StateFlow<Boolean> = _requireAuth.asStateFlow()

    private val _autoStart = MutableStateFlow(prefs.getBoolean(KEY_AUTO_START, false))
    val autoStart: StateFlow<Boolean> = _autoStart.asStateFlow()

    private val _bearerToken = MutableStateFlow(ensureToken())
    val bearerToken: StateFlow<String> = _bearerToken.asStateFlow()

    private val _serverState = MutableStateFlow(
        McpServerState(
            isRunning = false,
            port = _port.value,
            requireAuth = _requireAuth.value
        )
    )
    val serverState: StateFlow<McpServerState> = _serverState.asStateFlow()

    private fun ensureToken(): String {
        val existing = secureKeyStore.getSecret(KEY_TOKEN_SECRET)
        if (existing.length >= 24) return existing
        return generateAndStoreToken()
    }

    private fun generateAndStoreToken(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        secureKeyStore.putSecret(KEY_TOKEN_SECRET, token)
        return token
    }

    fun rotateToken(): String {
        val next = generateAndStoreToken()
        _bearerToken.value = next
        return next
    }

    fun setPort(newPort: Int) {
        val clean = sanitizePort(newPort)
        _port.value = clean
        prefs.edit().putInt(KEY_PORT, clean).apply()
        if (!_serverState.value.isRunning) {
            _serverState.value = _serverState.value.copy(port = clean)
        }
    }

    fun setRequireAuth(enabled: Boolean) {
        _requireAuth.value = enabled
        prefs.edit().putBoolean(KEY_REQUIRE_AUTH, enabled).apply()
        _serverState.value = _serverState.value.copy(requireAuth = enabled)
    }

    fun setAutoStart(enabled: Boolean) {
        _autoStart.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_START, enabled).apply()
    }

    fun markRunning(running: Boolean, port: Int = _port.value, error: String? = "") {
        _serverState.value = _serverState.value.copy(
            isRunning = running,
            port = port,
            requireAuth = _requireAuth.value,
            lastError = error ?: _serverState.value.lastError
        )
    }

    fun recordCall(tool: String, ok: Boolean, summary: String) {
        val entry = McpLogEntry(
            time = timeFmt.format(Date()),
            tool = tool,
            ok = ok,
            summary = summary.replace("\n", " ").take(96)
        )
        val cur = _serverState.value
        _serverState.value = cur.copy(
            requestCount = cur.requestCount + 1,
            lastToolName = tool,
            lastError = if (ok) cur.lastError else entry.summary,
            recentCalls = (listOf(entry) + cur.recentCalls).take(20)
        )
    }

    fun clearLogs() {
        _serverState.value = _serverState.value.copy(
            recentCalls = emptyList(),
            lastError = ""
        )
    }

    /**
     * Generates a ready-to-paste `mcpServers` JSON snippet for Antigravity,
     * Hermes, Claude, or any Streamable HTTP MCP client.
     */
    fun buildClientConfigJson(): String {
        val url = "http://$LOOPBACK_HOST:${_port.value}/mcp"
        val server = JSONObject().apply {
            put("url", url)
            if (_requireAuth.value) {
                put(
                    "headers",
                    JSONObject().put("Authorization", "Bearer ${_bearerToken.value}")
                )
            }
        }
        return JSONObject()
            .put("mcpServers", JSONObject().put("phoneagent", server))
            .toString(2)
    }

    companion object {
        const val LOOPBACK_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 47831
        private const val PREFS_NAME = "mcp_server_prefs"
        private const val KEY_PORT = "mcp_port"
        private const val KEY_REQUIRE_AUTH = "mcp_require_auth"
        private const val KEY_AUTO_START = "mcp_auto_start"
        private const val KEY_TOKEN_SECRET = "mcp_bearer_token_v1"

        fun sanitizePort(raw: Int): Int = raw.coerceIn(1024, 65535)
    }
}
