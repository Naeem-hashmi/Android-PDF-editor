package com.naeemhashmi.pdfeditor.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.tasks.*
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import kotlinx.coroutines.*

internal suspend fun preparePdf(app: AppViewModel, uri: Uri, language: OcrLanguage): String =
    withContext(Dispatchers.IO) {
        publicationStep("Import PDF for offline recognition") {
            val pdf = app.fileStore.import(uri)
            try {
                if (pdf.sizeBytes == 0L)
                    throw PublishProblem("empty_pdf", "This PDF is empty. Choose a different file.")
                app.tasks.submit { stage ->
                    ExtractTextSpec(
                        Tool.PDF_TO_TEXT.name,
                        "Read " + pdf.displayName,
                        stage.stage(pdf.file, pdf.displayName),
                        OcrMode.AUTO.name,
                        language.name,
                        TextFormat.READER.name,
                        FileStore.baseName(pdf.displayName),
                        ai = null,
                        useDefaultAi = false,
                    )
                }
            } finally {
                pdf.file.delete()
            }
        }
    }

@Composable
internal fun PublicationProgress(label: String, fraction: Float? = null) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (fraction == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        else
            LinearProgressIndicator(
                progress = { fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
    }
}

@Composable
internal fun PublishSource(
    language: OcrLanguage,
    choose: (OcrLanguage) -> Unit,
    pick: () -> Unit,
    importing: Boolean,
    error: String,
    task: TaskRecord?,
    retry: () -> Unit,
    review: () -> Unit,
    continueWithBook: () -> Unit,
) {
    Text(
        "Start with a PDF",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        "Recognize the full document on this device. Only reviewed text and book details will be published.",
        style = MaterialTheme.typography.bodySmall,
    )
    if (!importing && task?.status?.isActive != true) {
        ChoiceChips("Document language", OcrLanguage.entries, language, choose) { it.label }
        OutlinedButton(pick) {
            Icon(Icons.Outlined.PictureAsPdf, null)
            Spacer(Modifier.width(8.dp))
            Text("Choose PDF")
        }
    }
    if (importing) PublicationProgress("Copying PDF and starting recognition…")
    LibraryNotice(error)
    if (task != null && !importing) {
        Text(task.spec.title, style = MaterialTheme.typography.labelLarge)
        when (task.status) {
            TaskStatus.QUEUED,
            TaskStatus.RUNNING ->
                PublicationProgress("Offline OCR · " + task.message, task.progress)
            TaskStatus.FAILED,
            TaskStatus.CANCELLED -> {
                LibraryNotice(task.error ?: task.message)
                TextButton(retry) { Text("Retry OCR") }
            }
            TaskStatus.DONE -> {
                LibraryNotice("Recognition complete. Review the pages before publishing.")
                TextButton(review) { Text("Review text") }
                Button(continueWithBook) { Text("Continue to book details") }
            }
        }
    }
}
