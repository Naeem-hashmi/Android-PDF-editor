package com.naeemhashmi.pdfeditor.ui

import com.naeemhashmi.pdfeditor.core.ai.*
import java.io.IOException
import java.net.*
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import org.json.JSONException
import org.json.JSONObject

internal class PublishProblem(val kind: String, message: String) :
    IllegalArgumentException(message)

internal fun publishingError(e: Exception, uploading: Boolean = false): String {
    val uncertain = if (uploading) " Check My uploads before retrying." else " Try again."
    return when (e) {
        is PublishProblem -> e.message!!
        is LibraryHttpError -> {
            val explanation =
                when {
                    e.code == "57014" || e.message?.contains("statement timeout", true) == true ->
                        "The server ran out of time checking the book. Try again or split a large book into volumes."
                    e.status == 401 || e.message == "Google sign-in required" ->
                        "Sign in with Google again, then retry."
                    e.message == "Daily limit reached" ->
                        "Publication limit reached. Wait until a submission leaves the last 24 hours."
                    e.message == "Invalid book" ->
                        "Check the title, author, page count and length of the book details."
                    e.message == "Empty book" ->
                        "No readable text was found. Review OCR and try again."
                    e.message == "Check blank pages" ->
                        "Review blank and unusually long pages in the OCR result."
                    e.message in
                        setOf(
                            "Book text exceeds 8 MB",
                            "Reason exceeds 1000 characters",
                            "Your library contributions are suspended. Contact support.",
                        ) -> e.message!!
                    e.status == 403 -> "This account cannot publish. Contact support."
                    e.status == 413 ->
                        "The upload is too large. Split the book into smaller volumes."
                    e.status == 429 -> "Too many requests. Wait a few minutes and retry."
                    e.status >= 500 -> "The library server could not finish the request.$uncertain"
                    else -> "The library rejected the submission. Check your book details."
                }
            val code = e.code.takeIf { it.matches(Regex("[A-Z0-9_]{4,12}")) }
            "$explanation (HTTP ${e.status}" + (code?.let { ", $it" } ?: "") + ")"
        }
        is SocketTimeoutException -> "The connection timed out.$uncertain"
        is UnknownHostException,
        is ConnectException -> "Cannot reach the service. Check your internet connection and retry."
        is SSLException ->
            "A secure connection could not be established. Check the device clock and network."
        is AiApiException ->
            AiApiException(e.status)
                .message
                .orEmpty()
                .replace(
                    "Choose an image-capable model or reduce pages per request.",
                    "Check the model and its input limit.",
                )
        is AiConnectionException ->
            "Could not reach the AI provider. Check the connection and retry."
        is JSONException ->
            "The AI response was incomplete or invalid. Retry, choose another model or enter the book details manually."
        is SecurityException -> "Access was denied. Select the PDF again and allow read access."
        is IOException -> if (uploading) "Connection interrupted.$uncertain" else e.toUserMessage()
        else ->
            "Could not complete this step (${e.javaClass.simpleName}). Retry or contact support."
    }
}

// Only fixed stage names and safe codes go into the opt-in OCR diagnostic log.
internal suspend fun <T> publicationStep(
    stage: String,
    provider: AiProvider? = null,
    work: suspend () -> T,
): T {
    val started = System.nanoTime()
    fun log(status: String) =
        OcrDiagnostics.record(
            provider,
            "Library · $stage",
            status,
            (System.nanoTime() - started) / 1_000_000,
            "",
        )
    log("Started")
    try {
        val result = work()
        log("Completed")
        return result
    } catch (e: Exception) {
        val status =
            when (e) {
                is LibraryHttpError ->
                    "HTTP ${e.status} " +
                        e.code.takeIf { it.matches(Regex("[A-Z0-9_]{4,12}")) }.orEmpty()
                is AiApiException -> "HTTP ${e.status}"
                is PublishProblem -> e.kind
                is CancellationException -> "Cancelled"
                else -> e.javaClass.simpleName
            }
        log(status)
        throw e
    }
}

internal fun checkBookPage(text: String, number: Int, previousBytes: Long): Long {
    if (text.codePointCount(0, text.length) > 100000)
        throw PublishProblem(
            "page_length",
            "Page $number exceeds 100,000 characters. Split or edit this page.",
        )
    if ('\u0000' in text)
        throw PublishProblem(
            "invalid_character",
            "Page $number contains an invalid null character. Correct the page and retry.",
        )
    // JSONB renders string pages with quotes, comma-space separators and escaped controls.
    val size =
        previousBytes +
            kotlinx.serialization.json.JsonPrimitive(text).toString().toByteArray().size +
            if (number > 1) 2 else 0
    if (size > 8_000_000)
        throw PublishProblem(
            "book_size",
            "Book text exceeds 8 MB at page $number. Split the book into smaller volumes.",
        )
    return size
}

internal fun publicationResult(raw: String) =
    when (raw.trim().removeSurrounding("\"")) {
        "published" -> "Book published. Find it in My uploads."
        "pending" -> "Submitted for admin review. Check My uploads for updates."
        "reason_required" ->
            throw PublishProblem(
                "reason_required",
                "A similar book exists. Enter a reason for publishing this edition in Reason, then retry.",
            )
        else ->
            throw PublishProblem(
                "unknown_result",
                "The server did not confirm publication. Check My uploads before retrying.",
            )
    }

internal fun publicationValidation(
    values: Map<String, String>,
    confirmed: Boolean,
    reviewing: Boolean,
    reasonRequired: Boolean,
): String? =
    when {
        reviewing -> "Fill empty fields or discard the AI suggestions before publishing."
        values["title"].isNullOrBlank() -> "Enter the book title."
        values["author"].isNullOrBlank() -> "Enter the author’s name."
        reasonRequired && values["reason"].isNullOrBlank() ->
            "Enter a reason for publishing this similar edition."
        values["reason"].orEmpty().length > 1000 -> "Shorten Reason to 1,000 characters."
        JSONObject(values - "reason").toString().length > 12000 ->
            "Shorten the book details to fit the 12,000-character limit."
        !confirmed -> "Confirm your publishing rights and review all pages before publishing."
        else -> null
    }
