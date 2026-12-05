package com.example.bridge.http

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.util.Locale

data class HttpRequest(
    val method: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val body: String
) {
    fun bearerOrHeaderToken(): String? {
        val auth = headers["authorization"]
        if (!auth.isNullOrBlank() && auth.startsWith("Bearer ", ignoreCase = true)) {
            return auth.substring(7).trim()
        }
        return headers["x-bridge-token"]?.trim()
    }
}

data class HttpResponse(
    val statusCode: Int,
    val contentType: String,
    val bodyBytes: ByteArray
) {
    companion object {
        fun json(statusCode: Int, payload: JSONObject): HttpResponse {
            return HttpResponse(
                statusCode = statusCode,
                contentType = "application/json; charset=utf-8",
                bodyBytes = payload.toString(2).toByteArray(Charsets.UTF_8)
            )
        }

        fun error(statusCode: Int, message: String): HttpResponse {
            return json(
                statusCode,
                JSONObject().apply {
                    put("ok", false)
                    put("error", message)
                }
            )
        }

        fun png(bytes: ByteArray): HttpResponse {
            return HttpResponse(
                statusCode = 200,
                contentType = "image/png",
                bodyBytes = bytes
            )
        }
    }
}

class LocalHttpServer(
    private val port: Int = DEFAULT_PORT,
    private val handler: suspend (HttpRequest) -> HttpResponse
) {
    @Volatile
    private var serverSocket: ServerSocket? = null
    private var scope: CoroutineScope? = null
    private var acceptJob: Job? = null

    val isRunning: Boolean
        get() = serverSocket?.isClosed == false

    @Synchronized
    fun start() {
        if (isRunning) return
        val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        val socket = ServerSocket(port, 50, loopback).apply {
            reuseAddress = true
        }
        serverSocket = socket
        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope

        acceptJob = serverScope.launch {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    continue
                }
                serverScope.launch {
                    handleClient(client)
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
            // Ignore close errors.
        } finally {
            serverSocket = null
        }
        acceptJob?.cancel()
        acceptJob = null
        scope?.cancel()
        scope = null
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { client ->
            try {
                client.soTimeout = 12_000
                val input = BufferedInputStream(client.getInputStream())
                val request = parseRequest(input)
                val response = if (request == null) {
                    HttpResponse.error(400, "Requisição HTTP malformada.")
                } else {
                    client.soTimeout = 70_000
                    handler(request)
                }
                writeResponse(client, response)
            } catch (e: PayloadTooLargeException) {
                runCatching { writeResponse(client, HttpResponse.error(413, e.message ?: "Corpo muito grande.")) }
            } catch (_: Exception) {
                runCatching {
                    writeResponse(client, HttpResponse.error(500, "Erro interno na Ponte Local."))
                }
            }
        }
    }

    private fun parseRequest(input: InputStream): HttpRequest? {
        val requestLine = readAsciiLine(input) ?: return null
        if (requestLine.isBlank()) return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) return null

        val method = parts[0].uppercase(Locale.ROOT)
        val rawTarget = parts[1]
        val queryIdx = rawTarget.indexOf('?')
        val path = if (queryIdx >= 0) rawTarget.substring(0, queryIdx) else rawTarget
        val queryString = if (queryIdx >= 0) rawTarget.substring(queryIdx + 1) else ""
        val queryParams = parseQueryParams(queryString)

        val headers = LinkedHashMap<String, String>()
        var headerCount = 0
        while (headerCount < 64) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
            headerCount++
        }

        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
            throw PayloadTooLargeException("Corpo da requisição excede o limite de 2 MB.")
        }

        val bodyBytes = if (contentLength > 0) {
            val buf = ByteArray(contentLength)
            var offset = 0
            while (offset < contentLength) {
                val read = input.read(buf, offset, contentLength - offset)
                if (read <= 0) break
                offset += read
            }
            buf.copyOf(offset)
        } else {
            ByteArray(0)
        }

        return HttpRequest(
            method = method,
            path = path,
            queryParams = queryParams,
            headers = headers,
            body = bodyBytes.toString(Charsets.UTF_8)
        )
    }

    private fun readAsciiLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        var prev = -1
        var count = 0
        while (count < MAX_LINE_BYTES) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(Charsets.ISO_8859_1.name())
            }
            if (b == '\n'.code) {
                val raw = out.toByteArray()
                val length = if (prev == '\r'.code && raw.isNotEmpty()) raw.size - 1 else raw.size
                return String(raw, 0, length, Charsets.ISO_8859_1)
            }
            out.write(b)
            prev = b
            count++
        }
        return out.toString(Charsets.ISO_8859_1.name())
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (pair in query.split('&')) {
            if (pair.isBlank()) continue
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) decodeUrl(pair.substring(0, eq)) else decodeUrl(pair)
            val value = if (eq >= 0) decodeUrl(pair.substring(eq + 1)) else ""
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    private fun decodeUrl(value: String): String {
        return try {
            URLDecoder.decode(value, "UTF-8")
        } catch (_: Exception) {
            value
        }
    }

    private fun writeResponse(socket: Socket, response: HttpResponse) {
        val statusText = statusReason(response.statusCode)
        val headerBlock = buildString {
            append("HTTP/1.1 ").append(response.statusCode).append(' ').append(statusText).append("\r\n")
            append("Content-Type: ").append(response.contentType).append("\r\n")
            append("Content-Length: ").append(response.bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }
        val out = socket.getOutputStream()
        out.write(headerBlock.toByteArray(Charsets.ISO_8859_1))
        out.write(response.bodyBytes)
        out.flush()
    }

    private fun statusReason(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        408 -> "Request Timeout"
        413 -> "Payload Too Large"
        501 -> "Not Implemented"
        503 -> "Service Unavailable"
        else -> "Internal Server Error"
    }

    private class PayloadTooLargeException(message: String) : RuntimeException(message)

    companion object {
        const val HOST = "127.0.0.1"
        const val DEFAULT_PORT = 3090
        private const val MAX_BODY_BYTES = 2 * 1024 * 1024
        private const val MAX_LINE_BYTES = 8 * 1024
    }
}
