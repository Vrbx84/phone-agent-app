package com.alam.phoneagent.mcp

import com.alam.phoneagent.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.util.UUID

/**
 * Zero-dependency loopback-only (127.0.0.1) Streamable HTTP MCP Server.
 * Supports JSON-RPC 2.0 single & batch messages (`initialize`, `ping`,
 * `tools/list`, `tools/call`) with constant-time Bearer token auth and
 * strict rejection of browser cross-origin requests.
 */
class McpHttpServer(
    private val configStore: McpConfigStore,
    private val toolExecutor: McpToolExecutor
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var sessionId: String = UUID.randomUUID().toString()

    fun start(port: Int): Result<Unit> = runCatching {
        stop()
        val bindAddr = InetAddress.getByName(McpConfigStore.LOOPBACK_HOST)
        val socket = ServerSocket(port, 32, bindAddr)
        serverSocket = socket
        running = true
        sessionId = UUID.randomUUID().toString()
        configStore.markRunning(true, port = socket.localPort)

        scope.launch {
            while (running) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    continue
                }
                launch { handleClient(client) }
            }
        }
        Unit
    }.onFailure { err ->
        running = false
        configStore.markRunning(false, port = port, error = err.message ?: "Bind failed")
    }

    fun stop() {
        val wasRunning = running
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        configStore.markRunning(
            running = false,
            port = configStore.port.value,
            error = if (wasRunning) "" else null
        )
    }

    fun destroy() {
        stop()
        scope.cancel()
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = KEEP_ALIVE_TIMEOUT_MS
            runCatching { s.tcpNoDelay = true }
            val input = BufferedInputStream(s.getInputStream())
            val output = s.getOutputStream()

            var requestsHandled = 0
            while (running && requestsHandled < MAX_KEEP_ALIVE_REQUESTS) {
                val request = try {
                    readHttpRequest(input)
                } catch (_: Exception) {
                    null
                } ?: break
                requestsHandled++

                val connHeader = request.headers["connection"]?.lowercase().orEmpty()
                val shouldKeepAlive = running &&
                    requestsHandled < MAX_KEEP_ALIVE_REQUESTS &&
                    request.httpVersion != "HTTP/1.0" &&
                    !connHeader.contains("close")

                val path = request.path.substringBefore("?")

                // Block browser-based cross-origin / DNS-rebinding calls
                val origin = request.headers["origin"]
                if (!origin.isNullOrBlank()) {
                    writeJson(
                        output,
                        403,
                        "Forbidden",
                        JSONObject().put("error", "Cross-origin requests are blocked."),
                        keepAlive = false
                    )
                    break
                }

                // Lightweight health probe (no secrets, no screen data)
                if (request.method == "GET" && path == "/health") {
                    val health = JSONObject()
                        .put("ok", true)
                        .put("service", "phoneagent-mcp")
                        .put("version", BuildConfig.VERSION_NAME)
                        .put("bind", McpConfigStore.LOOPBACK_HOST)
                        .put("port", configStore.serverState.value.port)
                        .put("auth_required", configStore.requireAuth.value)
                        .put("keep_alive", true)
                    writeJson(output, 200, "OK", health, keepAlive = shouldKeepAlive)
                    if (!shouldKeepAlive) break
                    continue
                }

                if (path != "/mcp") {
                    writeJson(
                        output,
                        404,
                        "Not Found",
                        JSONObject().put("error", "Use POST /mcp or GET /health"),
                        keepAlive = shouldKeepAlive
                    )
                    if (!shouldKeepAlive) break
                    continue
                }

                // Constant-time Bearer token check when auth is enabled
                if (configStore.requireAuth.value && !isAuthorized(request.headers["authorization"])) {
                    writeJson(
                        output,
                        401,
                        "Unauthorized",
                        JSONObject().put("error", "Missing or invalid Bearer token"),
                        keepAlive = false
                    )
                    break
                }

                when (request.method) {
                    "DELETE" -> {
                        writeEmpty(output, 204, "No Content", keepAlive = shouldKeepAlive)
                    }
                    "GET" -> {
                        val info = JSONObject()
                            .put("name", "phoneagent-mcp")
                            .put("transport", "streamable-http")
                            .put("endpoint", "/mcp")
                            .put("keep_alive", true)
                            .put("tools_count", McpToolRegistry.toolSummaries.size)
                        writeJson(output, 200, "OK", info, keepAlive = shouldKeepAlive)
                    }
                    "POST" -> {
                        handleMcpPost(request.body, output, keepAlive = shouldKeepAlive)
                    }
                    else -> {
                        writeJson(
                            output,
                            405,
                            "Method Not Allowed",
                            JSONObject().put("error", "Method not allowed: ${request.method}"),
                            keepAlive = shouldKeepAlive
                        )
                    }
                }

                if (!shouldKeepAlive) break
            }
        }
    }

    private suspend fun handleMcpPost(body: String, output: OutputStream, keepAlive: Boolean) {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) {
            writeJson(
                output,
                400,
                "Bad Request",
                jsonRpcError(JSONObject.NULL, -32700, "Empty body"),
                keepAlive = keepAlive
            )
            return
        }

        val extraHeaders = mapOf("Mcp-Session-Id" to sessionId)

        if (trimmed.startsWith("[")) {
            val batch = runCatching { JSONArray(trimmed) }.getOrNull()
                ?: run {
                    writeJson(
                        output,
                        400,
                        "Bad Request",
                        jsonRpcError(JSONObject.NULL, -32700, "Invalid JSON array"),
                        keepAlive = keepAlive
                    )
                    return
                }
            val responses = JSONArray()
            for (i in 0 until batch.length()) {
                val obj = batch.optJSONObject(i) ?: continue
                val resp = processRpcMessage(obj)
                if (resp != null) responses.put(resp)
            }
            if (responses.length() == 0) {
                writeEmpty(output, 202, "Accepted", extraHeaders, keepAlive = keepAlive)
            } else {
                writeRawJson(output, 200, "OK", responses.toString(), extraHeaders, keepAlive = keepAlive)
            }
            return
        }

        val msg = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: run {
                writeJson(
                    output,
                    400,
                    "Bad Request",
                    jsonRpcError(JSONObject.NULL, -32700, "Parse error"),
                    keepAlive = keepAlive
                )
                return
            }

        val response = processRpcMessage(msg)
        if (response == null) {
            writeEmpty(output, 202, "Accepted", extraHeaders, keepAlive = keepAlive)
        } else {
            writeRawJson(output, 200, "OK", response.toString(), extraHeaders, keepAlive = keepAlive)
        }
    }

    private suspend fun processRpcMessage(msg: JSONObject): JSONObject? {
        val hasId = msg.has("id") && !msg.isNull("id")
        val id = if (hasId) msg.get("id") else JSONObject.NULL
        val method = msg.optString("method")
        val params = msg.optJSONObject("params") ?: JSONObject()

        // JSON-RPC notifications (no id) require no response payload
        if (!hasId || method.startsWith("notifications/")) {
            return null
        }

        return when (method) {
            "initialize" -> {
                val clientProto = params.optString("protocolVersion", "2025-03-26")
                val negotiated = if (clientProto == "2024-11-05") "2024-11-05" else "2025-03-26"
                val result = JSONObject()
                    .put("protocolVersion", negotiated)
                    .put(
                        "capabilities",
                        JSONObject().put("tools", JSONObject().put("listChanged", false))
                    )
                    .put(
                        "serverInfo",
                        JSONObject()
                            .put("name", "phoneagent-mcp")
                            .put("version", BuildConfig.VERSION_NAME)
                    )
                jsonRpcResult(id, result)
            }
            "ping" -> jsonRpcResult(id, JSONObject())
            "tools/list" -> {
                val result = JSONObject().put("tools", McpToolRegistry.buildToolsListJson())
                jsonRpcResult(id, result)
            }
            "tools/call" -> {
                val toolName = params.optString("name")
                val toolArgs = params.optJSONObject("arguments") ?: JSONObject()
                if (toolName.isBlank()) {
                    jsonRpcError(id, -32602, "Missing tool name")
                } else {
                    val toolResult = toolExecutor.execute(toolName, toolArgs)
                    jsonRpcResult(id, toolResult.toJson())
                }
            }
            else -> jsonRpcError(id, -32601, "Method not found: $method")
        }
    }

    private fun isAuthorized(authHeader: String?): Boolean {
        val expected = configStore.bearerToken.value
        if (expected.isBlank()) return false
        val provided = authHeader?.trim().orEmpty()
        if (!provided.startsWith("Bearer ", ignoreCase = true)) return false
        val token = provided.substring(7).trim()
        return MessageDigest.isEqual(
            token.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    private data class HttpRequest(
        val method: String,
        val path: String,
        val httpVersion: String,
        val headers: Map<String, String>,
        val body: String
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val headerBytes = ByteArrayOutputStream()
        var state = 0
        while (true) {
            val b = input.read()
            if (b == -1) return null
            headerBytes.write(b)
            if (headerBytes.size() > MAX_HEADER_BYTES) return null
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> 4
                b == '\r'.code -> 1
                else -> 0
            }
            if (state == 4) break
        }

        val headerText = headerBytes.toString(Charsets.UTF_8.name())
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val reqParts = lines[0].split(" ")
        if (reqParts.size < 2) return null
        val method = reqParts[0].uppercase()
        val path = reqParts[1]
        val httpVersion = if (reqParts.size >= 3) reqParts[2].uppercase() else "HTTP/1.1"

        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val idx = lines[i].indexOf(':')
            if (idx > 0) {
                headers[lines[i].substring(0, idx).trim().lowercase()] =
                    lines[i].substring(idx + 1).trim()
            }
        }

        val bodyBytes = when {
            headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true -> {
                readChunkedBody(input) ?: return null
            }
            else -> {
                val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
                if (contentLen < 0 || contentLen > MAX_BODY_BYTES) return null
                val buf = ByteArray(contentLen)
                var readTotal = 0
                while (readTotal < contentLen) {
                    val n = input.read(buf, readTotal, contentLen - readTotal)
                    if (n == -1) break
                    readTotal += n
                }
                buf.copyOf(readTotal)
            }
        }

        return HttpRequest(method, path, httpVersion, headers, String(bodyBytes, Charsets.UTF_8))
    }

    private fun readChunkedBody(input: BufferedInputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLineCrlf(input) ?: return null
            val chunkSize = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: return null
            if (chunkSize == 0) {
                readLineCrlf(input)
                break
            }
            if (out.size() + chunkSize > MAX_BODY_BYTES) return null
            val buf = ByteArray(chunkSize)
            var got = 0
            while (got < chunkSize) {
                val n = input.read(buf, got, chunkSize - got)
                if (n == -1) return null
                got += n
            }
            out.write(buf)
            readLineCrlf(input)
        }
        return out.toByteArray()
    }

    private fun readLineCrlf(input: BufferedInputStream): String? {
        val line = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) return if (line.size() == 0) null else line.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) break
            if (b != '\r'.code) line.write(b)
            if (line.size() > 8192) return null
        }
        return line.toString(Charsets.UTF_8.name())
    }

    private fun writeJson(
        output: OutputStream,
        code: Int,
        reason: String,
        body: JSONObject,
        extraHeaders: Map<String, String> = emptyMap(),
        keepAlive: Boolean = false
    ) = writeRawJson(output, code, reason, body.toString(), extraHeaders, keepAlive = keepAlive)

    private fun writeRawJson(
        output: OutputStream,
        code: Int,
        reason: String,
        jsonText: String,
        extraHeaders: Map<String, String> = emptyMap(),
        keepAlive: Boolean = false
    ) {
        val bytes = jsonText.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            if (keepAlive) {
                append("Connection: keep-alive\r\n")
                append("Keep-Alive: timeout=30, max=$MAX_KEEP_ALIVE_REQUESTS\r\n\r\n")
            } else {
                append("Connection: close\r\n\r\n")
            }
        }
        output.write(headers.toByteArray(Charsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private fun writeEmpty(
        output: OutputStream,
        code: Int,
        reason: String,
        extraHeaders: Map<String, String> = emptyMap(),
        keepAlive: Boolean = false
    ) {
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Length: 0\r\n")
            append("Cache-Control: no-store\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            if (keepAlive) {
                append("Connection: keep-alive\r\n")
                append("Keep-Alive: timeout=30, max=$MAX_KEEP_ALIVE_REQUESTS\r\n\r\n")
            } else {
                append("Connection: close\r\n\r\n")
            }
        }
        output.write(headers.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun jsonRpcResult(id: Any, result: JSONObject): JSONObject = JSONObject()
        .put("jsonrpc", "2.0")
        .put("id", id)
        .put("result", result)

    private fun jsonRpcError(id: Any, code: Int, message: String): JSONObject = JSONObject()
        .put("jsonrpc", "2.0")
        .put("id", id)
        .put("error", JSONObject().put("code", code).put("message", message))

    companion object {
        private const val MAX_HEADER_BYTES = 32 * 1024
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024
        private const val KEEP_ALIVE_TIMEOUT_MS = 30_000
        private const val MAX_KEEP_ALIVE_REQUESTS = 64
    }
}
