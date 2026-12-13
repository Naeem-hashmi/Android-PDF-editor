package com.naeemhashmi.pdfeditor.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.naeemhashmi.pdfeditor.BuildConfig
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal fun String.digest() = MessageDigest.getInstance("SHA-256").digest(toByteArray())

internal fun String.sha256() = digest().joinToString("") { "%02x".format(it) }

internal fun ReaderStore.publishablePages(
    progress: (Int, Int) -> Unit = { _, _ -> }
): List<String> {
    var size = 2L
    val count = totalPages
    if (count !in 1..5000)
        throw PublishProblem(
            "page_count",
            if (count > 5000) "The library accepts at most 5,000 pages. Split the book."
            else "OCR pages are unavailable. Run Recognize text again.",
        )
    return List(count) { i ->
            val page =
                page(i)?.takeIf { it.index == i }
                    ?: throw PublishProblem(
                        "missing_page",
                        "Page ${i+1} is missing or unreadable. Retry it in Tasks before publishing.",
                    )
            val text = edited(i) ?: page.text
            size = checkBookPage(text, i + 1, size)
            progress(i + 1, count)
            text
        }
        .also { pages ->
            if (pages.all { it.isBlank() })
                throw PublishProblem(
                    "blank_book",
                    "All pages are blank. Check the OCR language and run recognition again.",
                )
        }
}

internal data class LibraryBook(val json: JSONObject) {
    val id = UUID.fromString(json.getString("id")).toString()
    val meta = json.getJSONObject("metadata")
    val count = json.getInt("page_count")
    val label = meta.getString("title") + " · " + meta.getString("author")
    val localId = (if (BuildConfig.DEBUG) "test-" else "") + "library-$id"

    fun dir(app: AppViewModel) = File(app.tasks.repo.root, localId)
}

internal fun readerBook(dir: File): LibraryBook? {
    val file = File(dir, "library.json").takeIf { it.isFile } ?: File(dir, "online.json")
    if (!file.isFile) return null
    return runCatching { LibraryBook(JSONObject(file.readText())) }
        .getOrNull()
        ?.takeIf { it.localId == dir.name && it.count > 0 }
}

internal fun LibraryBook.prepareOnline(dir: File) {
    require(dir.name == localId && count > 0)
    ReaderStore(dir).setTotal(count)
    val tmp = File.createTempFile("online", ".tmp", dir)
    try {
        tmp.writeText(
            JSONObject()
                .put("id", id)
                .put("page_count", count)
                .put(
                    "metadata",
                    JSONObject()
                        .put("title", meta.getString("title"))
                        .put("author", meta.getString("author")),
                )
                .toString()
        )
        check(tmp.renameTo(File(dir, "online.json"))) {
            "Could not open the book. Check device storage."
        }
    } finally {
        tmp.delete()
    }
}

internal object LibraryApi {
    private val redirect =
        if (BuildConfig.DEBUG) "pagewell-test://auth/callback" else "pagewell://auth/callback"

    private fun encode(bytes: ByteArray) =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    private var verifier: String? = null
    private lateinit var session: LibrarySession
    private lateinit var appScope: CoroutineScope
    private lateinit var ready: Job
    val admin
        get() = session.admin

    val signedIn
        get() = session.signedIn

    val authMessage
        get() = session.message

    fun initialize(context: Context, scope: CoroutineScope) {
        appScope = scope
        session =
            LibrarySession(
                SessionVault(
                    File(context.noBackupFilesDir, "library-" + BuildConfig.LIBRARY_URL.sha256())
                )
            ) { refresh ->
                JSONObject(
                    request(
                        "/auth/v1/token?grant_type=refresh_token",
                        JSONObject().put("refresh_token", refresh),
                    )
                )
            }
        ready = scope.launch(Dispatchers.IO) { session.restore() }
    }

    suspend fun refreshRole() {
        val epoch = session.generation
        if (!signedIn.value) return
        try {
            val allowed = rpc("library_is_admin", JSONObject()).trim() == "true"
            if (epoch == session.generation) admin.value = allowed
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            if (epoch == session.generation) {
                admin.value = false
                authMessage.value = "Could not check account permissions. Reopen Library to retry."
            }
        }
    }

    fun login(context: Context) {
        val secret = encode(ByteArray(48).also { SecureRandom().nextBytes(it) })
        verifier = secret
        val uri =
            Uri.parse(BuildConfig.LIBRARY_URL + "/auth/v1/authorize")
                .buildUpon()
                .appendQueryParameter("provider", "google")
                .appendQueryParameter("redirect_to", redirect)
                .appendQueryParameter("code_challenge", encode(secret.digest()))
                .appendQueryParameter("code_challenge_method", "s256")
                .build()
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    fun logout() {
        verifier = null
        val bearer = session.clear() ?: return
        appScope.launch {
            runCatching { request("/auth/v1/logout?scope=local", JSONObject(), bearer) }
        }
    }

    fun callback(uri: Uri?): Boolean {
        if (uri == null || uri.toString().substringBefore('?').substringBefore('#') != redirect)
            return false
        val secret = verifier ?: return true
        verifier = null
        val epoch = session.generation
        appScope.launch(Dispatchers.IO) {
            ready.join()
            try {
                val payload =
                    JSONObject()
                        .put("auth_code", requireNotNull(uri.getQueryParameter("code")))
                        .put("code_verifier", secret)
                session.accept(
                    JSONObject(request("/auth/v1/token?grant_type=pkce", payload)),
                    epoch,
                )
            } catch (_: Exception) {
                authMessage.value = "Sign-in failed. Please try again."
            }
        }
        return true
    }

    private suspend fun request(
        path: String,
        data: JSONObject,
        bearer: String? = null,
        upload: ((Int, Int) -> Unit)? = null,
    ): String =
        withContext(Dispatchers.IO) {
            val c = URL(BuildConfig.LIBRARY_URL + path).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 12000
                c.readTimeout = 45000
                c.instanceFollowRedirects = false
                c.requestMethod = "POST"
                c.setRequestProperty("apikey", BuildConfig.LIBRARY_KEY)
                bearer?.let { c.setRequestProperty("Authorization", "Bearer $it") }
                c.setRequestProperty("Content-Type", "application/json")
                c.doOutput = true
                val bytes = data.toString().toByteArray()
                if (upload != null) c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { stream ->
                    var sent = 0
                    while (sent < bytes.size) {
                        ensureActive()
                        val length = minOf(bytes.size - sent, 65536)
                        stream.write(bytes, sent, length)
                        sent += length
                        upload?.invoke(sent, bytes.size)
                    }
                }
                if (c.responseCode !in 200..299) {
                    val error =
                        runCatching {
                                JSONObject(c.errorStream.bufferedReader().use { it.readText() })
                            }
                            .getOrNull()
                    val code =
                        error
                            ?.optString("error_code")
                            ?.ifBlank {
                                error.optString("code").ifBlank { error.optString("error") }
                            }
                            .orEmpty()
                    throw LibraryHttpError(
                        c.responseCode,
                        code,
                        error?.optString("message")?.takeIf { it.isNotBlank() }
                            ?: "Library unavailable. Try again.",
                    )
                }
                c.inputStream.bufferedReader().use { it.readText() }
            } finally {
                c.disconnect()
            }
        }

    suspend fun rpc(name: String, data: JSONObject, upload: ((Int, Int) -> Unit)? = null): String {
        ready.join()
        return session.authorized { request("/rest/v1/rpc/$name", data, it, upload) }
    }

    suspend fun catalog(
        mode: String,
        query: String,
        offset: Int,
        filters: JSONObject,
    ): List<LibraryBook> {
        val rows =
            JSONArray(
                rpc(
                    "library_catalog",
                    JSONObject()
                        .put("mode", mode)
                        .put("q", query)
                        .put("skip", offset)
                        .put("filters", filters),
                )
            )
        return List(rows.length()) { LibraryBook(rows.getJSONObject(it)) }
    }

    suspend fun page(id: String, index: Int): String {
        val result = JSONObject(rpc("library_page", JSONObject().put("book", id).put("idx", index)))
        return result.getString("text").also {
            check(it.sha256() == result.getString("sha256")) { "Integrity check failed." }
        }
    }

    private suspend fun fetchWithRetry(id: String, index: Int): String {
        repeat(2) { attempt ->
            try {
                return page(id, index)
            } catch (_: IOException) {
                delay(500L * (attempt + 1))
            }
        }
        return page(id, index)
    }

    suspend fun loadReaderPage(
        store: ReaderStore,
        book: LibraryBook,
        index: Int,
        fetch: suspend (String, Int) -> String = ::fetchWithRetry,
    ) {
        require(index in 0 until book.count)
        if (store.page(index) != null) return
        val text = fetch(book.id, index)
        currentCoroutineContext().ensureActive()
        store.save(
            ExtractedPage(
                index,
                text.split("\n\n").map { TextBlock.Paragraph(it) },
                TextSource.OCR,
            ),
            book.count,
        )
    }

    suspend fun download(app: AppViewModel, book: LibraryBook, progress: (Int) -> Unit) =
        withContext(Dispatchers.IO) {
            val dir = book.dir(app)
            val store = ReaderStore(dir)
            for (i in 0 until book.count) {
                ensureActive()
                loadReaderPage(store, book, i)
                progress(i + 1)
            }
            val tmp = File(dir, "library.tmp")
            tmp.writeText(book.json.toString())
            check(tmp.renameTo(File(dir, "library.json")))
        }
}
