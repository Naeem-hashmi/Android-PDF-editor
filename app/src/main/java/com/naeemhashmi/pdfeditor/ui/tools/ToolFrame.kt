package com.naeemhashmi.pdfeditor.ui.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.files.FileStore
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.ToolInput
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.EmptyPicker
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SecondaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold

private val PDF_TYPES = arrayOf("application/pdf")

/** System document picker for PDFs (accessible, no storage permission needed). */
@Composable
fun rememberPdfPicker(multiple: Boolean, onPicked: (List<Uri>) -> Unit): () -> Unit {
    val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> onPicked(listOfNotNull(uri)) }
    val many = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> onPicked(uris) }
    return { if (multiple) many.launch(PDF_TYPES) else single.launch(PDF_TYPES) }
}

/** Android photo picker plus a files option for images stored elsewhere. */
@Composable
fun rememberImagePickers(onPicked: (List<Uri>) -> Unit): Pair<() -> Unit, () -> Unit> {
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { onPicked(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { onPicked(it) }
    return { photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } to
        { files.launch(arrayOf("image/*")) }
}

/** Picks up files shared to the app (Open with / Share) once, when the tool opens. */
@Composable
fun ConsumeIncoming(app: AppViewModel, vm: ToolViewModel) {
    LaunchedEffect(vm) {
        val images = vm.tool.input == ToolInput.IMAGES
        val uris = app.takeIncoming(images)
        if (uris.isEmpty()) return@LaunchedEffect
        when {
            images -> vm.importImages(uris)
            vm.tool.input == ToolInput.MULTIPLE_PDFS -> vm.importPdfs(uris, append = true)
            else -> vm.importPdfs(uris.take(1))
        }
    }
}

/**
 * Frame for tools that work on one PDF: shows a big picker first, then the chosen file,
 * the tool's options and a sticky main action button.
 */
@Composable
fun SinglePdfTool(
    tool: Tool,
    vm: ToolViewModel,
    onBack: () -> Unit,
    actionLabel: String,
    actionEnabled: Boolean = true,
    onAction: () -> Unit,
    options: @Composable ColumnScope.() -> Unit,
) {
    val pick = rememberPdfPicker(multiple = false) { vm.importPdfs(it) }
    val pdf = vm.pdf
    ToolScaffold(
        title = tool.title,
        onBack = onBack,
        message = vm.message,
        onMessageShown = { vm.message = null },
        bottomBar = { if (pdf != null) ActionBar { PrimaryButton(actionLabel, onAction, enabled = actionEnabled && !vm.importing) } },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Opening file" })
            if (pdf == null) {
                EmptyPicker(tool.icon, tool.title, tool.description) {
                    PrimaryButton("Choose PDF", pick, icon = Icons.Outlined.FolderOpen)
                }
            } else {
                FileCard(pdf.picked.displayName, fileDetails(pdf), onChange = pick)
                options()
                Spacer(Modifier.padding(bottom = 24.dp))
            }
        }
    }
}

fun fileDetails(pdf: PdfItem): String = buildString {
    if (pdf.locked) append("Password-protected") else append("${pdf.pageCount} page${if (pdf.pageCount == 1) "" else "s"}")
    append(" · ").append(FileStore.formatSize(pdf.picked.sizeBytes))
}

@Composable
fun FileCard(name: String, details: String, onChange: (() -> Unit)? = null) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (onChange != null) TextButton(onClick = onChange) { Text("Change") }
        }
    }
}

/** Empty state for page-grid tools. */
@Composable
fun PickPdfPrompt(tool: Tool, onPick: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.Center) {
        EmptyPicker(tool.icon, tool.title, tool.description) {
            PrimaryButton("Choose PDF", onPick, icon = Icons.Outlined.FolderOpen)
        }
    }
}

@Composable
fun ImagePickButtons(onPhotos: () -> Unit, onFiles: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SecondaryButton("Photos", onPhotos, icon = Icons.Outlined.PhotoLibrary, modifier = Modifier.weight(1f))
        SecondaryButton("Files", onFiles, icon = Icons.Outlined.FolderOpen, modifier = Modifier.weight(1f))
    }
}
