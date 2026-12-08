package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.pdf.PageRanges
import com.naeemhashmi.pdfeditor.core.pdf.PdfPasswordException
import com.naeemhashmi.pdfeditor.core.tasks.InputStager
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.core.tasks.TaskSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException

enum class FileKind { PDF, IMAGE, OFFICE, OTHER;
    companion object {
        fun of(mimeType: String?, name: String = ""): FileKind {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when {
                mimeType == "application/pdf" || ext == "pdf" -> PDF
                mimeType?.startsWith("image/") == true || ext in setOf("jpg", "jpeg", "png", "webp", "heic") -> IMAGE
                ext in setOf("docx", "pptx", "xlsx", "doc", "ppt", "xls", "txt") ||
                    mimeType?.contains("officedocument") == true || mimeType == "text/plain" -> OFFICE
                else -> OTHER
            }
        }
    }
}

/** Files sent to the app from "Open with" or "Share". */
data class IncomingFiles(val uris: List<Uri>, val kind: FileKind, val names: List<String> = emptyList(), val mimeTypes: List<String> = emptyList())

/**
 * Activity-wide state: files received from other apps, files handed from one screen to a tool,
 * scanned pages awaiting review, and access to the task system.
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PdfEditorApp
    val fileStore = app.fileStore
    val outputStore = app.outputStore
    val settings = app.settings
    val recentFiles = app.recentFiles
    val tasks = app.tasks
    val taskList: StateFlow<List<TaskRecord>> = app.tasks.repo.tasks

    private val _folderToBrowse = MutableStateFlow<Uri?>(null)
    val folderToBrowse = _folderToBrowse.asStateFlow()
    fun browseFolder(uri: Uri?) { _folderToBrowse.value = uri }

    private val _incoming = MutableStateFlow<IncomingFiles?>(null)
    val incoming: StateFlow<IncomingFiles?> = _incoming.asStateFlow()

    /** Task to open, e.g. after tapping a notification. */
    private val _openTask = MutableStateFlow<String?>(null)
    val openTask: StateFlow<String?> = _openTask.asStateFlow()

    /** Files handed to the next tool screen (from the viewer, Files tab or a share). */
    private var handoff: List<Uri> = emptyList()

    /** Photos from the camera (or shared photos) waiting for the scan screen. */
    var pendingScan: com.naeemhashmi.pdfeditor.ui.scan.ScanBatch? = null

    /** "+ Add pages" chosen in the viewer or a task; Organize runs it once the PDF has loaded. */
    var pendingAddPages: com.naeemhashmi.pdfeditor.ui.common.AddPagesAction? = null

    private var incomingLoad: kotlinx.coroutines.Job? = null
    fun receive(files: IncomingFiles?) { incomingLoad?.cancel(); _incoming.value = files }

    /** Provider metadata can be remote; resolve off the UI thread and survive rotation. */
    fun receiveUris(uris: List<Uri>, declaredMime: String?) {
        incomingLoad?.cancel()
        incomingLoad = viewModelScope.launch {
            val unique = uris.distinct()
            val metadata = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val resolver = app.contentResolver
                unique.map { uri ->
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    val name = runCatching {
                        resolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { if (it.moveToFirst()) it.getString(0) else null }
                    }.getOrNull() ?: uri.lastPathSegment ?: "Document"
                    val type = runCatching { resolver.getType(uri) }.getOrNull()?.takeIf { it !in setOf("*/*","application/octet-stream") }
                        ?: declaredMime?.takeIf { it !in setOf("*/*","application/octet-stream") }
                        ?: com.naeemhashmi.pdfeditor.core.storage.OutputStore.guessMime(name)
                    recentFiles.add(uri,name,type,0)
                    name to type
                }
            }
            if (unique.isNotEmpty()) _incoming.value = IncomingFiles(unique,FileKind.of(metadata.first().second,metadata.first().first),metadata.map { it.first },metadata.map { it.second })
        }
    }
    fun dismissIncoming() { _incoming.value = null }
    fun requestOpenTask(id: String?) { _openTask.value = id }

    fun handOff(uris: List<Uri>) { handoff = uris }

    fun takeHandoff(): List<Uri> = handoff.also { handoff = emptyList() }

    /**
     * Starts a background task. Runs in the activity's scope so it is not cancelled when the
     * tool screen closes; [onStarted] gets the task id on the main thread.
     */
    fun start(secret: String? = null, onStarted: (String) -> Unit, build: suspend (InputStager) -> TaskSpec) {
        viewModelScope.launch {
            val id = runCatching { tasks.submit(secret, build) }
                .onFailure { _startError.value = it.toUserMessage() }
                .getOrNull() ?: return@launch
            onStarted(id)
        }
    }

    private val _startError = MutableStateFlow<String?>(null)
    /** Shown if a task could not even be queued (e.g. storage full while copying inputs). */
    val startError: StateFlow<String?> = _startError.asStateFlow()
    fun clearStartError() { _startError.value = null }
}

fun Throwable.toUserMessage(): String = when (this) {
    is com.naeemhashmi.pdfeditor.core.ai.AiApiException, is com.naeemhashmi.pdfeditor.core.ai.AiResponseException, is com.naeemhashmi.pdfeditor.core.ai.AiConnectionException -> message ?: "AI OCR failed. Completed pages are retained."
    is PdfPasswordException -> message!!
    is PageRanges.InvalidRangeException -> message!!
    is IllegalArgumentException, is IllegalStateException -> message ?: "This file can't be processed"
    is OutOfMemoryError -> "This file is too large for your phone's memory. Try a smaller file or a lower quality setting."
    is IOException -> "The file could not be read or written. It may be damaged. (${message ?: "I/O error"})"
    else -> "Something went wrong: ${message ?: javaClass.simpleName}"
}
