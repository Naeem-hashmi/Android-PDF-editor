package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.naeemhashmi.pdfeditor.core.files.OutputFile
import com.naeemhashmi.pdfeditor.core.pdf.PageRanges
import com.naeemhashmi.pdfeditor.core.pdf.PdfPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

data class JobResult(val title: String, val summary: String, val outputs: List<OutputFile>)

sealed interface JobState {
    data object Idle : JobState
    data class Running(val title: String, val fraction: Float?, val message: String) : JobState
    data class Finished(val result: JobResult) : JobState
    data class Failed(val message: String) : JobState
}

/** Handed to a running job so it can report progress. */
fun interface JobReporter {
    fun report(fraction: Float?, message: String)

    fun step(done: Int, total: Int, message: String) =
        report(if (total > 0) done.toFloat() / total else null, message)
}

/** Files sent to the app from "Open with" or "Share". */
data class IncomingFiles(val uris: List<Uri>, val images: Boolean)

/** Activity-wide state: the one running job and files received from other apps. */
class AppViewModel(application: Application) : AndroidViewModel(application) {

    val fileStore: FileStore = (application as PdfEditorApp).fileStore

    private val _job = MutableStateFlow<JobState>(JobState.Idle)
    val job: StateFlow<JobState> = _job.asStateFlow()
    private var running: Job? = null

    private val _incoming = MutableStateFlow<IncomingFiles?>(null)
    val incoming: StateFlow<IncomingFiles?> = _incoming.asStateFlow()

    /** The latest finished result, kept for the result screen after the job state is reset. */
    var lastResult: JobResult? = null
        private set

    fun start(title: String, work: suspend JobReporter.() -> JobResult) {
        if (_job.value is JobState.Running) return
        _job.value = JobState.Running(title, null, "Starting")
        running = viewModelScope.launch(Dispatchers.Default) {
            try {
                val reporter = JobReporter { fraction, message -> _job.value = JobState.Running(title, fraction, message) }
                val result = reporter.work()
                lastResult = result
                _job.value = JobState.Finished(result)
            } catch (e: CancellationException) {
                _job.value = JobState.Idle
                throw e
            } catch (e: Throwable) {
                _job.value = JobState.Failed(e.toUserMessage())
            }
        }
    }

    fun cancel() {
        running?.cancel()
        _job.value = JobState.Idle
    }

    fun acknowledge() {
        if (_job.value !is JobState.Running) _job.value = JobState.Idle
    }

    fun receive(files: IncomingFiles?) { _incoming.value = files }

    /** Hands incoming files to the first tool that wants them. */
    fun takeIncoming(images: Boolean): List<Uri> {
        val current = _incoming.value ?: return emptyList()
        if (current.images != images) return emptyList()
        _incoming.value = null
        return current.uris
    }

    fun dismissIncoming() { _incoming.value = null }
}

fun Throwable.toUserMessage(): String = when (this) {
    is PdfPasswordException -> message!!
    is PageRanges.InvalidRangeException -> message!!
    is IllegalArgumentException, is IllegalStateException -> message ?: "This file can't be processed"
    is OutOfMemoryError -> "This file is too large for your phone's memory. Try a smaller file or a lower quality setting."
    is IOException -> "The file could not be read or written. It may be damaged. (${message ?: "I/O error"})"
    else -> "Something went wrong: ${message ?: javaClass.simpleName}"
}
