package com.hafif.launcher.extended.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.Charset

internal const val MAX_HTTP_BODY_BYTES = 256 * 1024

internal class ResponseTooLargeException(val maxBytes: Int) :
    IOException("HTTP response exceeds $maxBytes bytes")

internal data class HttpResponse(
    val code: Int,
    val body: String,
    val etag: String? = null,
    val contentType: String? = null,
)

internal interface HttpFetcher {
    fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = MAX_HTTP_BODY_BYTES,
    ): HttpResponse
}

internal fun readStreamCapped(
    input: InputStream,
    maxBytes: Int = MAX_HTTP_BODY_BYTES,
    charset: Charset = Charsets.UTF_8,
): String {
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
        val remainingAllowed = (maxBytes + 1) - total
        val toRead = minOf(buffer.size, remainingAllowed)
        if (toRead <= 0) throw ResponseTooLargeException(maxBytes)
        val read = input.read(buffer, 0, toRead)
        if (read <= 0) break
        total += read
        if (total > maxBytes) throw ResponseTooLargeException(maxBytes)
        out.write(buffer, 0, read)
    }
    return out.toString(charset.name())
}

internal class HttpsUrlConnectionFetcher(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 10_000,
) : HttpFetcher {
    override fun get(
        url: String,
        headers: Map<String, String>,
        maxBytes: Int,
    ): HttpResponse {
        val parsed = URI(url)
        if (!parsed.scheme.equals("https", ignoreCase = true)) {
            throw SecurityException("Only HTTPS URLs are permitted")
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = false
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            setRequestProperty("User-Agent", "MutluLauncher-Extended/0.9.0")
            for ((k, v) in headers) {
                setRequestProperty(k, v)
            }
        }
        return try {
            val code = conn.responseCode
            val contentLength = conn.contentLengthLong
            if (contentLength > maxBytes.toLong()) {
                throw ResponseTooLargeException(maxBytes)
            }
            val etag = conn.getHeaderField("ETag")
            val contentType = conn.contentType
            val body = if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                ""
            } else {
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                stream?.use { readStreamCapped(it, maxBytes) } ?: ""
            }
            HttpResponse(code = code, body = body, etag = etag, contentType = contentType)
        } finally {
            conn.disconnect()
        }
    }
}
