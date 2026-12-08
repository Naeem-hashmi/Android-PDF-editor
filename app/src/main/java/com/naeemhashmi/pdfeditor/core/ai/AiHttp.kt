package com.naeemhashmi.pdfeditor.core.ai

import java.net.URL
import java.util.concurrent.Executors
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal fun interface AiTransport {
    suspend fun request(provider: AiProvider, path: String, key: String, body: String?): String
}

/** Fixed vendor endpoints; credentials never appear in URLs or logs, and redirects are rejected. */
internal object ProviderHttp : AiTransport {
    private val executor = Executors.newFixedThreadPool(2) { runnable -> Thread(runnable, "pagewell-ai-http").apply { isDaemon = true } }
    override suspend fun request(provider: AiProvider, path: String, key: String, body: String?): String = suspendCancellableCoroutine { continuation ->
        require(path.startsWith('/') && !path.contains(".."))
        require(key.isNotBlank() && key.none { it.isWhitespace() || it.isISOControl() }) { "Enter an API key without spaces or line breaks." }
        val connection = URL(provider.base + path).openConnection() as HttpsURLConnection
        connection.apply {
            instanceFollowRedirects = false
            connectTimeout = 20_000
            readTimeout = 120_000
            requestMethod = if (body == null) "GET" else "POST"
            setRequestProperty("Accept", "application/json")
            if (provider == AiProvider.GEMINI) setRequestProperty("x-goog-api-key", key)
            else setRequestProperty("Authorization", "Bearer $key")
        }
        val future = executor.submit {
            try {
                if (body != null) {
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    require(bytes.size <= 24 * 1024 * 1024) { "This page batch is too large. Reduce pages per request." }
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                }
                val status = connection.responseCode
                if (status !in 200..299) throw AiApiException(status, connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(0, 300))
                val result = connection.inputStream.use { stream ->
                    val bytes = com.naeemhashmi.pdfeditor.core.document.readDocumentBytes(stream, 16 * 1024 * 1024) {
                        if (!continuation.isActive) throw kotlinx.coroutines.CancellationException()
                    }
                    bytes.toString(Charsets.UTF_8)
                }
                if (continuation.isActive) continuation.resume(result)
            } catch (failure: Exception) {
                if (continuation.isActive) continuation.resumeWithException(
                    if (failure is java.io.IOException && failure !is AiApiException) AiConnectionException("Couldn’t reach the AI provider. Check your connection and retry. Completed pages are retained.") else failure
                )
            } finally { connection.disconnect() }
        }
        continuation.invokeOnCancellation { connection.disconnect(); future.cancel(true) }
    }
}
