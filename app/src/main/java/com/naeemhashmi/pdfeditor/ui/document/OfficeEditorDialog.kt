package com.naeemhashmi.pdfeditor.ui.document

import androidx.compose.material.icons.outlined.MoreVert

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.core.document.DocumentLimitException
import com.naeemhashmi.pdfeditor.core.document.OfficeEditSession
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import com.naeemhashmi.pdfeditor.PdfEditorApp
import kotlinx.coroutines.NonCancellable
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OfficeEditorDialog(
    file: DocumentFile,
    format: DocumentFormat,
    selectedSlide: Int? = null,
    onClose: () -> Unit,
    onSaved: (DocumentFile) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val temporary = remember(file) { File.createTempFile("office-edit-", ".zip", context.cacheDir) }
    var session by remember { mutableStateOf<OfficeEditSession?>(null) }
    val editorMode = remember { EditorModeState((context.applicationContext as PdfEditorApp).settings.editingUnit.value) }
    val changes = remember { mutableStateMapOf<String, String>() }
    var message by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var previewCopy by remember { mutableStateOf<File?>(null) }
    DisposableEffect(previewCopy) { val current = previewCopy; onDispose { current?.delete() } }
    previewCopy?.let { copy -> OfficePrintPreview(DocumentFile(android.net.Uri.fromFile(copy),file.name,file.mime),format,selectedSlide ?: 0) { previewCopy = null } }
    fun preview() {
        val current = session ?: return
        val snapshot = changes.toMap()
        saving = true
        scope.launch {
            var generated: File? = null
            try {
                previewCopy = withContext(Dispatchers.IO) {
                    val output = File.createTempFile("office-preview-",".${format.extensions.first()}",context.cacheDir)
                    generated = output
                    val job = currentCoroutineContext()
                    try { current.saveCopy(snapshot,output) { job.ensureActive() };output } catch (failure: Exception) { output.delete();throw failure }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { message = "Couldn't preview these edits. Your changes are still here." }
            finally { if (previewCopy != generated) generated?.delete();saving = false }
        }
    }
    var unitEditId by remember { mutableStateOf<String?>(null) }
    var unitDraft by remember { mutableStateOf("") }
    val close = { if (!saving) { if (changes.isEmpty()) onClose() else discard = true } }
    DisposableEffect(temporary) { onDispose { temporary.delete() } }

    LaunchedEffect(file) {
        try {
            session = withContext(Dispatchers.IO) {
                val job = currentCoroutineContext()
                val input = context.contentResolver.openInputStream(file.uri) ?: throw IOException()
                input.use { source ->
                    temporary.outputStream().buffered().use { output ->
                        var size = 0L
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            job.ensureActive()
                            val count = source.read(buffer)
                            if (count < 0) break
                            size += count
                            if (size > 64L * 1024 * 1024) throw DocumentLimitException()
                            output.write(buffer, 0, count)
                        }
                    }
                }
                OfficeEditSession.open(temporary, format) { job.ensureActive() }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            message = failure.message ?: "Couldn't open this file for editing."
        }
    }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(format.mime)) { uri ->
        val current = session
        if (uri != null && current != null) {
            if (uri == file.uri) message = "Choose a new file to save an edited copy."
            else {
                val snapshot = changes.toMap()
                saving = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val job = currentCoroutineContext()
                            val output = File.createTempFile("office-copy-", ".zip", context.cacheDir)
                            try {
                                current.saveCopy(snapshot, output) { job.ensureActive() }
                                val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                                stream.use { target ->
                                    output.inputStream().use { source ->
                                        val buffer = ByteArray(64 * 1024)
                                        while (true) {
                                            job.ensureActive()
                                            val size = source.read(buffer)
                                            if (size < 0) break
                                            target.write(buffer, 0, size)
                                        }
                                    }
                                }
                            } finally {
                                output.delete()
                            }
                        }
                        android.widget.Toast.makeText(context, "Document copy saved.", android.widget.Toast.LENGTH_LONG).show()
                        onSaved(pickedDocument(context, uri))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        message = "Couldn't save this copy. Your edits are still here. Choose another location and try again."
                    } finally {
                        saving = false
                    }
                }
            }
        }
    }

    val canSaveCurrent = remember(file) {
        file.uri.scheme == "content" && context.checkUriPermission(
            file.uri, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        ) == PackageManager.PERMISSION_GRANTED
    }
    fun saveCurrent() {
        val current = session ?: return
        val snapshot = changes.toMap()
        saving = true
        scope.launch {
            var backupName: String? = null
            try {
                withContext(Dispatchers.IO) {
                    val job = currentCoroutineContext()
                    val output = File.createTempFile("office-current-", ".zip", context.cacheDir)
                    try {
                        current.saveCopy(snapshot, output) { job.ensureActive() }
                        com.naeemhashmi.pdfeditor.core.document.overwriteWithBackup(
                            temporary, output,
                            backup = {
                                backupName = (context.applicationContext as PdfEditorApp).outputStore
                                    .publish(temporary, "Backups", file.name, format.mime).name
                            },
                            openOutput = { context.contentResolver.openOutputStream(file.uri, "wt") ?: throw IOException() },
                        )
                    } finally { output.delete() }
                }
                android.widget.Toast.makeText(context, "Document saved. Original backup kept in Pagewell/Backups.", android.widget.Toast.LENGTH_LONG).show()
                onSaved(file)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = if (backupName == null) "Couldn't save. Your original file and edits are unchanged. Try Save a copy."
                    else "Couldn't finish saving. The original is backed up in Documents/Pagewell/Backups/$backupName. Your edits are still here."
            } finally { saving = false }
        }
    }

    var more by remember { mutableStateOf(false) }
    if (more) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Editing options",{ more = false }) {
        com.naeemhashmi.pdfeditor.ui.common.MenuAction("Save as",{ more = false;save.launch(file.name) },enabled = session != null && !saving && changes.isNotEmpty())
    }
    val loadedSession = session
    val visibleMessage = message
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    IconButton(onClick = close, enabled = !saving) { Icon(Icons.Outlined.Close, "Close Office editor") }
                    Text(file.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    IconButton(onClick = ::preview,enabled = loadedSession != null && !saving) { Icon(Icons.Outlined.Visibility,"Preview edits") }
                    EditorModePicker(editorMode)
                    IconButton(onClick = ::saveCurrent, enabled = canSaveCurrent && loadedSession != null && !saving && changes.isNotEmpty()) { Icon(Icons.Outlined.Save,"Save document") }
                    IconButton(onClick = { more = true }, enabled = !saving) {
                        Icon(Icons.Outlined.MoreVert, "Editing options")
                    }
                }
                if (format != DocumentFormat.EXCEL) Text(
                    "Edited paragraphs use their first text style.",
                    Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
                visibleMessage?.let { Text(it, Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                val loaded = loadedSession
                if (loaded == null && visibleMessage == null) CircularProgressIndicator(Modifier.padding(16.dp))
                if (loaded != null) LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (loaded.fields.isEmpty()) item { Text("This document has no editable text.") }
                    items(loaded.fields.filter { selectedSlide == null || it.label.startsWith("Slide ${selectedSlide + 1},") }, key = { it.id }) { field ->
                        if (editorMode.unit != null && field.editable) TextButton(onClick = {
                            unitDraft = changes[field.id] ?: field.text; unitEditId = field.id
                        }, enabled = !saving, modifier = Modifier.fillMaxWidth()) {
                            Text("${field.label}: ${changes[field.id] ?: field.text}", Modifier.fillMaxWidth())
                        } else OutlinedTextField(
                            value = changes[field.id] ?: field.text,
                            onValueChange = { text ->
                                if (text.length <= 64_000) {
                                    if (text == field.text) changes.remove(field.id) else changes[field.id] = text
                                } else message = "Each text field supports up to 64,000 characters."
                            },
                            label = { Text(field.label) },
                            readOnly = !field.editable,
                            enabled = !saving,
                            supportingText = if (!field.editable) { { Text("Read only") } } else null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
        if (discard) AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text("Discard your edits?") },
            confirmButton = { TextButton(onClick = onClose) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { discard = false }) { Text("Keep editing") } },
        )
    }
    unitEditId?.let { id ->
        Dialog(onDismissRequest = { unitEditId = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { unitEditId = null }) { Text("Cancel") }
                        EditorModePicker(editorMode)
                        TextButton(onClick = {
                            val original = session?.fields?.firstOrNull { it.id == id }?.text
                            if (unitDraft.length > 64_000) message = "Each text field supports up to 64,000 characters."
                            else { if (unitDraft == original) changes.remove(id) else changes[id] = unitDraft; unitEditId = null }
                        }) { Text("Apply edits") }
                    }
                    AccessibleSourceEditor(unitDraft, { unitDraft = it }, Modifier.fillMaxWidth().weight(1f), label = { Text("Document text") }, mode = editorMode, showModePicker = false)
                }
            }
        }
    }


}
