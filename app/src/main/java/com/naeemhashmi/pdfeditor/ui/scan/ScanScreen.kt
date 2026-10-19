package com.naeemhashmi.pdfeditor.ui.scan

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.ocr.OcrLanguage
import com.naeemhashmi.pdfeditor.core.pdf.PageOrientation
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.tasks.Folders
import com.naeemhashmi.pdfeditor.core.tasks.ImageDto
import com.naeemhashmi.pdfeditor.core.tasks.ImagesToPdfSpec
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.common.AddPagesAction
import com.naeemhashmi.pdfeditor.ui.common.AddPagesMenuItems
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.ChoiceChips
import com.naeemhashmi.pdfeditor.ui.components.EmptyPicker
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import com.naeemhashmi.pdfeditor.ui.help
import com.naeemhashmi.pdfeditor.ui.tools.PageActions
import com.naeemhashmi.pdfeditor.ui.tools.PageGrid
import com.naeemhashmi.pdfeditor.ui.tools.SelectionBar
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
import com.naeemhashmi.pdfeditor.ui.tools.rememberPhotoPicker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Photos from a scan, in page order. [detectEdges]: raw camera photos whose page outline still has
 * to be found; [fromGallery] were picked from the gallery and are kept whole.
 */
data class ScanBatch(val uris: List<Uri>, val detectEdges: Boolean, val fromGallery: Set<Uri> = emptySet()) {
    fun detects(uri: Uri) = detectEdges && uri !in fromGallery
}

/**
 * Starts a scan with the built-in camera (manual shutter by default), or with Google's document
 * scanner when chosen in Settings (falling back to the built-in camera without Google Play
 * services). [maxPages] = 1 retakes a single page.
 */
@Composable
fun rememberScanLauncher(maxPages: Int = 100, onScanned: (ScanBatch) -> Unit): () -> Unit {
    val context = LocalContext.current
    val settings = (context.applicationContext as PdfEditorApp).settings
    val camera = rememberLauncherForActivityResult(CameraActivity.Contract()) { result ->
        if (result.uris.isNotEmpty()) onScanned(ScanBatch(result.uris, detectEdges = true, result.fromGallery))
    }
    val google = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty()
            if (pages.isNotEmpty()) onScanned(ScanBatch(pages.map { it.imageUri }, detectEdges = false))
        }
    }
    return {
        if (!settings.googleScanner.value) {
            camera.launch(maxPages)
        } else {
            val options = GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(maxPages > 1)
                .setPageLimit(maxPages)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                // Edges and crop only: Pagewell's own filters are applied afterwards.
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE)
                .build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(context as Activity)
                .addOnSuccessListener { sender -> google.launch(IntentSenderRequest.Builder(sender).build()) }
                .addOnFailureListener { camera.launch(maxPages) }
        }
    }
}

/**
 * The scanned document: the same page editor as Organize. After each scan the page viewer opens
 * on the new pages with filters showing, each page already set to the filter recommended for it.
 */
@Composable
fun ScanReviewScreen(app: AppViewModel, onBack: () -> Unit, onStarted: (String) -> Unit) {
    val application = LocalContext.current.applicationContext as Application
    val vm: ToolViewModel = viewModel(key = "scan") { ToolViewModel(application, Tool.SCAN) }
    var openAt by remember { mutableStateOf<Int?>(null) }
    fun add(batch: ScanBatch) = vm.importImagesAsPages(batch, scanned = true) { first -> openAt = first }
    LaunchedEffect(Unit) { app.pendingScan?.let { app.pendingScan = null; add(it) } }
    val scanMore = rememberScanLauncher { add(it) }
    val photos = rememberPhotoPicker { uris -> add(ScanBatch(uris, detectEdges = false)) }
    var retakeId by remember { mutableStateOf<Long?>(null) }
    val retake = rememberScanLauncher(maxPages = 1) { batch ->
        val id = retakeId ?: return@rememberScanLauncher
        batch.uris.firstOrNull()?.let { vm.replaceImage(id, it, batch.detects(it)) }
    }
    var menuOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    ToolScaffold(
        title = "Your scan", onBack = onBack, help = Tool.SCAN.help,
        message = vm.message, onMessageShown = { vm.message = null },
        confirmDiscard = vm.pages.isNotEmpty(),
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Outlined.Add, "Add pages") }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    AddPagesMenuItems(listOf(AddPagesAction.SCAN, AddPagesAction.PHOTOS)) {
                        menuOpen = false
                        if (it == AddPagesAction.SCAN) scanMore() else photos()
                    }
                }
            }
        },
        bottomBar = {
            if (vm.pages.isNotEmpty()) ActionBar {
                PageActions(vm, structure = true, filters = true)
                PrimaryButton(
                    "Save · ${vm.pages.size} page${if (vm.pages.size == 1) "" else "s"}",
                    enabled = !vm.importing, icon = Icons.Outlined.Save, onClick = { saving = true },
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Preparing pages" })
            if (vm.pages.isEmpty()) {
                if (!vm.importing) EmptyPicker(Icons.Outlined.DocumentScanner, "Scan a document", "Take a photo of each page. You can add, reorder and clean pages afterwards.") {
                    PrimaryButton("Open camera", scanMore, icon = Icons.Outlined.AddAPhoto)
                }
            } else {
                SelectionBar(vm, Modifier.padding(horizontal = 8.dp))
                PageGrid(
                    vm, reorderable = true, contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 16.dp),
                    onRetake = { retakeId = it.id; retake() },
                    openViewerAt = openAt, viewerShowsFilters = true, onViewerOpened = { openAt = null },
                )
            }
        }
    }

    if (saving) SaveScanDialog(app, onDismiss = { saving = false }) { name, mode, language ->
        saving = false
        val pages = vm.pages.toList()
        app.start(onStarted = onStarted) { stage ->
            ImagesToPdfSpec(
                Tool.SCAN.name, "Scan: $name",
                pages.mapNotNull { p -> p.image?.let { ImageDto(stage.stage(it, it.name), p.rotation, p.filter.name, p.corners) } },
                PageSize.FIT.name, PageOrientation.AUTO.name, 0f, "$name.pdf", Folders.SCANS,
                ocrLanguage = if (mode == 1) language.name else null, saveAsImages = mode == 2,
            )
        }
    }
}

/** Name and format, asked only when saving so the page editor stays uncluttered. */
@Composable
private fun SaveScanDialog(app: AppViewModel, onDismiss: () -> Unit, onSave: (String, Int, OcrLanguage) -> Unit) {
    val savedLanguage by app.settings.ocrLanguage.collectAsState()
    var name by rememberSaveable { mutableStateOf("Scan " + SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US).format(Date())) }
    var output by rememberSaveable { mutableStateOf(0) }
    var language by remember { mutableStateOf(savedLanguage) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save scan") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it }, label = { Text("File name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ChoiceChips("Save as", listOf(0, 1, 2), output, { output = it }) {
                    when (it) { 0 -> "PDF"; 1 -> "Searchable PDF"; else -> "Images" }
                }
                if (output == 1) ChoiceChips("Document language", OcrLanguage.entries, language, { language = it; app.settings.setOcrLanguage(it) }) { it.label }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(name.trim().ifEmpty { "Scan" }, output, language) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
