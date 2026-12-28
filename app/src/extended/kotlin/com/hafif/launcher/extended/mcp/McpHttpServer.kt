package com.hafif.launcher.extended.mcp

import com.hafif.launcher.extended.core.ExtendedPreferences
import com.hafif.launcher.extended.core.MAX_HTTP_BODY_BYTES
import com.hafif.launcher.extended.core.MiniJson
import com.hafif.launcher.extended.core.optObject
import com.hafif.launcher.extended.core.optString
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URI
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal class McpHttpServer(
    private val dispatcher: McpToolDispatcher,
    private val verifyToken: (String?) -> Boolean,
    private val bindHost: String = LOOPBACK_HOST,
    private val requestedPort: Int = ExtendedPreferences.DEFAULT_MCP_PORT,
    private val allowEphemeralPortForTests: Boolean = false,
    private val serverVersion: String = "0.8.1",
) {
    private val running = AtomicBoolean(false)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var boundPort: Int = -1

    private var acceptThread: Thread? = null
    private var workerPool: ThreadPoolExecutor? = null

    fun isRunning(): Boolean = running.get()

    fun getBoundPort(): Int = boundPort

    fun start(): Int {
        require(bindHost == LOOPBACK_HOST) {
            "MCP server must bind strictly to $LOOPBACK_HOST"
        }
        val validPort = requestedPort in ExtendedPreferences.MIN_MCP_PORT..ExtendedPreferences.MAX_MCP_PORT ||
            (allowEphemeralPortForTests && requestedPort == 0)
        require(validPort) {
            "MCP port must be in ${ExtendedPreferences.MIN_MCP_PORT}..${ExtendedPreferences.MAX_MCP_PORT}"
        }
        if (!running.compareAndSet(false, true)) return boundPort

        val socket = ServerSocket(requestedPort, 8, InetAddress.getByName(LOOPBACK_HOST))
        socket.reuseAddress = true
        serverSocket = socket
        boundPort = socket.localPort

        val pool = ThreadPoolExecutor(
            2,
            MAX_WORKERS,
            30L,
            TimeUnit.SECONDS,
            ArrayBlockingQueue(MAX_QUEUED),
        )
        workerPool = pool

        val thread = Thread({
            while (running.get()) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    if (!running.get()) break
                    continue
                }
                try {
                    pool.execute { handleConnection(client) }
                } catch (_: RejectedExecutionException) {
                    runCatching {
                        client.soTimeout = 1000
                        writeResponse(client.getOutputStream(), 503, "Service Unavailable", """{"error":"busy"}""")
                    }
                    runCatching { client.close() }
                }
            }
        }, "mutlu-mcp-accept").apply { isDaemon = true }
        acceptThread = thread
        thread.start()
        return boundPort
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { serverSocket?.close() }
        serverSocket = null
        boundPort = -1
        workerPool?.shutdownNow()
        workerPool = null
        acceptThread?.interrupt()
        acceptThread = null
    }

    private fun handleConnection(socket: Socket) {
        socket.use { client ->
            try {
                client.soTimeout = READ_TIMEOUT_MS
                val input = BufferedInputStream(client.getInputStream())
                val out = client.getOutputStream()

                val requestLine = readLineLimited(input, MAX_LINE_BYTES) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    writeResponse(out, 400, "Bad Request", jsonRpcError(null, -32600, "Malformed request line"))
                    return
                }
                val method = parts[0].uppercase()
                val path = parts[1].substringBefore('?')

                val headers = LinkedHashMap<String, String>()
                var headerCount = 0
                while (true) {
                    val line = readLineLimited(input, MAX_LINE_BYTES) ?: return
                    if (line.isEmpty()) break
                    if (++headerCount > MAX_HEADERS) {
                        writeResponse(out, 431, "Request Header Fields Too Large", """{"error":"too many headers"}""")
                        return
                    }
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val key = line.substring(0, colon).trim().lowercase()
                        val value = line.substring(colon + 1).trim()
                        headers[key] = value
                    }
                }

                // 1. Strict path & method check (no wildcard CORS OPTIONS).
                if (path != MCP_PATH) {
                    writeResponse(out, 404, "Not Found", """{"error":"not found"}""")
                    return
                }
                if (method == "OPTIONS") {
                    writeResponse(out, 403, "Forbidden", """{"error":"cors disabled"}""")
                    return
                }

                // 2. Host header validation (DNS rebinding defense).
                val host = headers["host"]
                if (!isAllowedHost(host, boundPort)) {
                    writeResponse(out, 403, "Forbidden", """{"error":"forbidden host"}""")
                    return
                }

                // 3. Optional Origin header validation (browser CSRF / DNS rebinding defense).
                val origin = headers["origin"]
                if (!origin.isNullOrBlank() && !isAllowedOrigin(origin)) {
                    writeResponse(out, 403, "Forbidden", """{"error":"forbidden origin"}""")
                    return
                }

                // 4. Constant-time Bearer token check.
                val auth = headers["authorization"]
                val bearer = extractBearer(auth)
                if (!verifyToken(bearer)) {
                    writeResponse(
                        out,
                        401,
                        "Unauthorized",
                        """{"error":"unauthorized"}""",
                        extraHeaders = mapOf("WWW-Authenticate" to "Bearer"),
                    )
                    return
                }

                if (method == "DELETE") {
                    writeResponse(out, 204, "No Content", "")
                    return
                }
                if (method != "POST") {
                    writeResponse(
                        out,
                        405,
                        "Method Not Allowed",
                        """{"error":"method not allowed"}""",
                        extraHeaders = mapOf("Allow" to "POST, DELETE"),
                    )
                    return
                }

                // 5. Strict body size cap (256 KiB).
                val transferEncoding = headers["transfer-encoding"]?.lowercase()
                val rawBody = if (transferEncoding == "chunked") {
                    readChunkedBodyCapped(input, MAX_HTTP_BODY_BYTES)
                } else {
                    val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
                    if (contentLength > MAX_HTTP_BODY_BYTES.toLong()) {
                        writeResponse(out, 413, "Payload Too Large", """{"error":"body too large"}""")
                        return
                    }
                    if (contentLength < 0L) {
                        writeResponse(out, 411, "Length Required", """{"error":"content-length required"}""")
                        return
                    }
                    readFixedBody(input, contentLength.toInt())
                }

                if (rawBody == null) {
                    writeResponse(out, 413, "Payload Too Large", """{"error":"body too large"}""")
                    return
                }

                val rpcResponse = handleJsonRpc(rawBody.toString(Charsets.UTF_8))
                if (rpcResponse == null) {
                    writeResponse(out, 202, "Accepted", "")
                } else {
                    writeResponse(out, 200, "OK", rpcResponse)
                }
            } catch (_: Exception) {
                // Close connection cleanly on timeout or malformed stream.
            }
        }
    }

    private fun handleJsonRpc(bodyText: String): String? {
        val req = try {
            MiniJson.parseObject(bodyText)
        } catch (_: Exception) {
            return jsonRpcError(null, -32700, "Parse error")
        }
        val jsonrpc = req.optString("jsonrpc")
        val id = req["id"]
        val hasId = req.containsKey("id")
        val method = req.optString("method")
        if (jsonrpc != "2.0" || method.isNullOrBlank()) {
            return jsonRpcError(id, -32600, "Invalid Request")
        }
        val params = req.optObject("params") ?: emptyMap()

        return when (method) {
            "notifications/initialized", "notifications/cancelled" -> null
            "initialize" -> {
                val result = linkedMapOf<String, Any?>(
                    "protocolVersion" to PROTOCOL_VERSION,
                    "capabilities" to linkedMapOf(
                        "tools" to linkedMapOf("listChanged" to false),
                    ),
                    "serverInfo" to linkedMapOf(
                        "name" to "mutlu-launcher-extended",
                        "version" to serverVersion,
                    ),
                )
                jsonRpcResult(id, result)
            }
            "ping" -> jsonRpcResult(id, emptyMap<String, Any?>())
            "tools/list" -> jsonRpcResult(
                id,
                linkedMapOf("tools" to dispatcher.listTools().map { it.toJsonMap() }),
            )
            "tools/call" -> {
                val toolName = params.optString("name")
                if (toolName.isNullOrBlank()) {
                    return jsonRpcError(id, -32602, "Missing tool name")
                }
                val args = params.optObject("arguments") ?: emptyMap()
                val outcome = dispatcher.callTool(toolName, args)
                val result = linkedMapOf<String, Any?>(
                    "content" to listOf(
                        linkedMapOf(
                            "type" to "text",
                            "text" to MiniJson.stringify(outcome.payload),
                        ),
                    ),
                    "structuredContent" to outcome.payload,
                    "isError" to outcome.isError,
                )
                jsonRpcResult(id, result)
            }
            else -> {
                if (!hasId) null else jsonRpcError(id, -32601, "Method not found: $method")
            }
        }
    }

    private fun jsonRpcResult(id: Any?, result: Any?): String = MiniJson.stringify(
        linkedMapOf(
            "jsonrpc" to "2.0",
            "id" to id,
            "result" to result,
        ),
    )

    private fun jsonRpcError(id: Any?, code: Int, message: String): String = MiniJson.stringify(
        linkedMapOf(
            "jsonrpc" to "2.0",
            "id" to id,
            "error" to linkedMapOf("code" to code, "message" to message),
        ),
    )

    private fun writeResponse(
        out: OutputStream,
        status: Int,
        reason: String,
        body: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val sb = StringBuilder(256)
        sb.append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
        if (bodyBytes.isNotEmpty()) {
            sb.append("Content-Type: application/json; charset=utf-8\r\n")
        }
        sb.append("Content-Length: ").append(bodyBytes.size).append("\r\n")
        sb.append("Cache-Control: no-store\r\n")
        sb.append("X-Content-Type-Options: nosniff\r\n")
        sb.append("Connection: close\r\n")
        for ((k, v) in extraHeaders) {
            sb.append(k).append(": ").append(v).append("\r\n")
        }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.US_ASCII))
        if (bodyBytes.isNotEmpty()) {
            out.write(bodyBytes)
        }
        out.flush()
    }

    private fun readLineLimited(input: InputStream, maxLen: Int): String? {
        val out = ByteArrayOutputStream()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString(Charsets.US_ASCII.name())
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val end = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, end, Charsets.US_ASCII)
            }
            if (out.size() >= maxLen) throw IllegalArgumentException("Header line too long")
            out.write(b)
            prev = b
        }
    }

    private fun readFixedBody(input: InputStream, length: Int): ByteArray? {
        if (length > MAX_HTTP_BODY_BYTES) return null
        val buf = ByteArray(length)
        var off = 0
        while (off < length) {
            val read = input.read(buf, off, length - off)
            if (read <= 0) break
            off += read
        }
        return if (off == length) buf else buf.copyOf(off)
    }

    private fun readChunkedBodyCapped(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLineLimited(input, 64) ?: return null
            val chunkSize = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: return null
            if (chunkSize == 0) {
                // Consume trailing CRLF
                readLineLimited(input, 64)
                return out.toByteArray()
            }
            if (chunkSize < 0 || out.size() + chunkSize > maxBytes) return null
            var remaining = chunkSize
            val tmp = ByteArray(minOf(remaining, 4096))
            while (remaining > 0) {
                val read = input.read(tmp, 0, minOf(tmp.size, remaining))
                if (read <= 0) return null
                out.write(tmp, 0, read)
                remaining -= read
            }
            readLineLimited(input, 64)
        }
    }

    companion object {
        const val LOOPBACK_HOST = "127.0.0.1"
        const val MCP_PATH = "/mcp"
        const val PROTOCOL_VERSION = "2025-03-26"
        private const val MAX_WORKERS = 4
        private const val MAX_QUEUED = 8
        private const val MAX_HEADERS = 48
        private const val MAX_LINE_BYTES = 8192
        private const val READ_TIMEOUT_MS = 5_000

        fun isAllowedHost(hostHeader: String?, port: Int): Boolean {
            if (hostHeader.isNullOrBlank()) return false
            val h = hostHeader.lowercase()
            return h == "127.0.0.1:$port" || h == "localhost:$port"
        }

        fun isAllowedOrigin(originHeader: String): Boolean = runCatching {
            val uri = URI(originHeader)
            val host = uri.host?.lowercase() ?: return false
            host == "127.0.0.1" || host == "localhost"
        }.getOrDefault(false)

        fun extractBearer(authHeader: String?): String? {
            if (authHeader.isNullOrBlank()) return null
            if (!authHeader.startsWith("Bearer ", ignoreCase = true)) return null
            return authHeader.substring(7).trim().takeIf { it.isNotEmpty() }
        }
    }
}
