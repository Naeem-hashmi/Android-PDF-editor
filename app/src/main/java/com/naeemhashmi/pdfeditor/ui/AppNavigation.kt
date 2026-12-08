package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.naeemhashmi.pdfeditor.core.storage.OutputStore
import com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec
import com.naeemhashmi.pdfeditor.core.tasks.TextFormat
import com.naeemhashmi.pdfeditor.core.ocr.OcrMode
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.ui.common.ToolPickerDialog
import com.naeemhashmi.pdfeditor.ui.common.openExternally
import com.naeemhashmi.pdfeditor.ui.files.FilesScreen
import com.naeemhashmi.pdfeditor.ui.home.HomeScreen
import com.naeemhashmi.pdfeditor.ui.reader.ReaderScreen
import com.naeemhashmi.pdfeditor.ui.scan.ScanReviewScreen
import com.naeemhashmi.pdfeditor.ui.theme.LocalCtaColors
import com.naeemhashmi.pdfeditor.ui.scan.rememberScanLauncher
import com.naeemhashmi.pdfeditor.ui.scan.ScanBatch
import com.naeemhashmi.pdfeditor.ui.settings.LicensesScreen
import com.naeemhashmi.pdfeditor.ui.settings.PrivacyScreen
import com.naeemhashmi.pdfeditor.ui.settings.SettingsScreen
import com.naeemhashmi.pdfeditor.ui.tasks.TaskDetailScreen
import com.naeemhashmi.pdfeditor.ui.tasks.TasksScreen
import com.naeemhashmi.pdfeditor.ui.tools.CompareScreen
import com.naeemhashmi.pdfeditor.ui.tools.CompressScreen
import com.naeemhashmi.pdfeditor.ui.tools.ConsumeHandoff
import com.naeemhashmi.pdfeditor.ui.tools.CropScreen
import com.naeemhashmi.pdfeditor.ui.tools.EditorScreen
import com.naeemhashmi.pdfeditor.ui.tools.ExtractTextScreen
import com.naeemhashmi.pdfeditor.ui.tools.FillFormScreen
import com.naeemhashmi.pdfeditor.ui.tools.ImagesToPdfScreen
import com.naeemhashmi.pdfeditor.ui.tools.MergeScreen
import com.naeemhashmi.pdfeditor.ui.tools.MetadataScreen
import com.naeemhashmi.pdfeditor.ui.tools.OcrPdfScreen
import com.naeemhashmi.pdfeditor.ui.tools.OfficeToPdfScreen
import com.naeemhashmi.pdfeditor.ui.tools.OrganizeScreen
import com.naeemhashmi.pdfeditor.ui.tools.PageNumbersScreen
import com.naeemhashmi.pdfeditor.ui.tools.PageSelectScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfAScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfToExcelScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfToImagesScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfToPowerPointScreen
import com.naeemhashmi.pdfeditor.ui.tools.ProtectScreen
import com.naeemhashmi.pdfeditor.ui.tools.RedactScreen
import com.naeemhashmi.pdfeditor.ui.tools.RepairScreen
import com.naeemhashmi.pdfeditor.ui.tools.SplitScreen
import com.naeemhashmi.pdfeditor.ui.tools.ToolHost
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
import com.naeemhashmi.pdfeditor.ui.tools.UnlockScreen
import com.naeemhashmi.pdfeditor.ui.tools.WatermarkScreen
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.ui.document.DocumentFile
import com.naeemhashmi.pdfeditor.ui.document.DocumentViewerScreen
import com.naeemhashmi.pdfeditor.ui.viewer.ViewerScreen
import java.io.File

object Routes {
    const val TOOLS = "tab/tools"
    const val FILES = "tab/files"
    const val TASKS = "tab/tasks"
    const val SETTINGS = "tab/settings"
    const val SCAN = "scan"
    const val PRIVACY = "privacy"
    const val LICENSES = "licenses"
    fun tool(tool: Tool) = "tool/${tool.name}"
    fun task(id: String) = "task/$id"
    fun reader(id: String) = "reader/$id"
    fun viewer(uri: Uri, name: String) = "viewer?uri=${Uri.encode(uri.toString())}&name=${Uri.encode(name)}"
    fun document(uri: Uri, name: String, mime: String, edit: Boolean = false) =
        "document?uri=${Uri.encode(uri.toString())}&name=${Uri.encode(name)}&mime=${Uri.encode(mime)}&edit=$edit"
    val tabs = setOf(TOOLS, FILES, TASKS, SETTINGS)
}

private data class Tab(val route: String?, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

@Composable
fun AppNavigation(app: AppViewModel, nav: NavHostController = rememberNavController()) {
    val context = LocalContext.current
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val tasks by app.taskList.collectAsStateWithLifecycle()
    val incoming by app.incoming.collectAsStateWithLifecycle()
    val openTask by app.openTask.collectAsStateWithLifecycle()
    val startError by app.startError.collectAsStateWithLifecycle()
    val running = tasks.count { it.status.isActive }

    fun goTab(tab: String) = nav.navigate(tab) {
        popUpTo(Routes.TOOLS) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
    val startScan = rememberScanLauncher { batch -> app.pendingScan = batch; nav.navigate(Routes.SCAN) }
    fun openTool(tool: Tool, uris: List<Uri> = emptyList()) {
        if (tool == Tool.SCAN) { if (uris.isEmpty()) startScan() else { app.pendingScan = ScanBatch(uris, detectEdges = false); nav.navigate(Routes.SCAN) }; return }
        app.handOff(uris)
        nav.navigate(Routes.tool(tool))
    }
    fun openDocument(file: DocumentFile) {
        when {
            com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime(file.mime) || (android.provider.DocumentsContract.isTreeUri(file.uri) && !file.uri.pathSegments.contains("document")) ||
                (file.uri.scheme == "file" && File(file.uri.path.orEmpty()).isDirectory) -> { app.browseFolder(file.uri); goTab(Routes.FILES) }
            FileKind.of(file.mime, file.name) == FileKind.PDF -> nav.navigate(Routes.viewer(file.uri, file.name))
            DocumentFormat.detect(file.name, file.mime) != null -> nav.navigate(Routes.document(file.uri, file.name, file.mime))
            else -> openExternally(context, file.uri, file.mime)
        }
    }
    fun showTask(id: String) = nav.navigate(Routes.task(id)) { popUpTo(Routes.TOOLS) }
    fun readText(file: File, name: String) {
        app.start(onStarted = { id -> nav.navigate(Routes.reader(id)) }) { stage ->
            ExtractTextSpec(Tool.PDF_TO_TEXT.name, "Read $name", stage.stage(file, name), OcrMode.AUTO.name, app.settings.ocrLanguage.value.name, TextFormat.READER.name, FileStore.baseName(name))
        }
    }

    LaunchedEffect(openTask) { openTask?.let { nav.navigate(Routes.task(it)); app.requestOpenTask(null) } }

    val tabs = listOf(
        Tab(Routes.TOOLS, "Tools", Icons.Outlined.Apps, Icons.Filled.Apps),
        Tab(Routes.FILES, "Files", Icons.Outlined.Folder, Icons.Filled.Folder),
        Tab(null, "Scan", Icons.Outlined.DocumentScanner, Icons.Outlined.DocumentScanner),
        Tab(Routes.TASKS, "Tasks", Icons.Outlined.TaskAlt, Icons.Filled.TaskAlt),
        Tab(Routes.SETTINGS, "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
    )

    // The outer scaffold only reserves room for the bottom bar. Inner screens handle the status
    // bar themselves, so no insets may be consumed here (that pushed headers under the status bar).
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (route in Routes.tabs) {
                NavigationBar {
                    tabs.forEach { tab ->
                        if (tab.route == null) {
                            // Centre scan button: launches the camera scanner directly.
                            NavigationBarItem(
                                selected = false, onClick = startScan,
                                icon = {
                                    val cta = LocalCtaColors.current
                                    Surface(shape = RoundedCornerShape(16.dp), color = cta?.container ?: MaterialTheme.colorScheme.primary, modifier = Modifier.size(width = 56.dp, height = 40.dp)) {
                                        Box(contentAlignment = Alignment.Center) { Icon(tab.icon, null, tint = cta?.content ?: MaterialTheme.colorScheme.onPrimary) }
                                    }
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.semantics { contentDescription = "Scan a document with the camera" },
                            )
                        } else {
                            val selected = route == tab.route
                            NavigationBarItem(
                                selected = selected, onClick = { goTab(tab.route) },
                                icon = {
                                    if (tab.route == Routes.TASKS && running > 0) {
                                        BadgedBox(badge = { Badge { Text("$running") } }) { Icon(if (selected) tab.selectedIcon else tab.icon, null) }
                                    } else Icon(if (selected) tab.selectedIcon else tab.icon, null)
                                },
                                label = { Text(tab.label) },
                                modifier = if (tab.route == Routes.TASKS && running > 0) Modifier.semantics { contentDescription = "Tasks, $running running" } else Modifier,
                            )
                        }
                    }
                }
            }
        },
    ) { outer ->
        NavHost(
            nav, startDestination = Routes.TOOLS,
            modifier = Modifier.padding(bottom = outer.calculateBottomPadding())
                .consumeWindowInsets(PaddingValues(bottom = outer.calculateBottomPadding())),
        ) {
            composable(Routes.TOOLS) { HomeScreen(tasks, onOpenTool = { openTool(it) }, onOpenTask = { nav.navigate(Routes.task(it)) }, onOpenDocument = ::openDocument) }
            composable(Routes.FILES) {
                FilesScreen(app, onOpenDocument = ::openDocument, onUseTool = { tool, uri -> openTool(tool, listOf(uri)) })
            }
            composable(Routes.TASKS) {
                TasksScreen(
                    app,
                    onOpen = { nav.navigate(Routes.task(it)) },
                    onOpenPdf = { nav.navigate(Routes.viewer(Uri.parse(it.uri), it.name)) },
                    onArrangePages = { openTool(Tool.ORGANIZE, listOf(Uri.parse(it.uri))) },
                    onOpenDocument = { openDocument(DocumentFile(Uri.parse(it.uri), it.name, it.mimeType)) },
                )
            }
            composable(Routes.SETTINGS) { SettingsScreen(app, onPrivacy = { nav.navigate(Routes.PRIVACY) }, onLicenses = { nav.navigate(Routes.LICENSES) }) }
            composable(Routes.PRIVACY) { PrivacyScreen { nav.popBackStack() } }
            composable(Routes.LICENSES) { LicensesScreen { nav.popBackStack() } }
            composable(Routes.SCAN) { ScanReviewScreen(app, onBack = { nav.popBackStack() }, onStarted = ::showTask) }
            composable("tool/{name}") { entry ->
                val tool = Tool.valueOf(entry.arguments?.getString("name") ?: return@composable)
                val application = LocalContext.current.applicationContext as Application
                val vm: ToolViewModel = viewModel(key = tool.name) { ToolViewModel(application, tool) }
                ConsumeHandoff(app, vm)
                val host = remember(tool) { ToolHost(app, onBack = { nav.popBackStack() }, onStarted = ::showTask) }
                ToolScreen(tool, host, vm)
            }
            composable("task/{id}") { entry ->
                val id = entry.arguments?.getString("id") ?: return@composable
                TaskDetailScreen(
                    app, id, onBack = { nav.popBackStack() },
                    onOpenPdf = { nav.navigate(Routes.viewer(Uri.parse(it.uri), it.name)) },
                    onRead = { nav.navigate(Routes.reader(it)) }, onOpenDocument = { openDocument(DocumentFile(Uri.parse(it.uri), it.name, it.mimeType)) },
                    onAddPages = { saved, action -> app.pendingAddPages = action; openTool(Tool.ORGANIZE, listOf(Uri.parse(saved.uri))) },
                )
            }
            composable("reader/{id}") { entry -> ReaderScreen(app, entry.arguments?.getString("id") ?: return@composable) { nav.popBackStack() } }
            composable(
                "document?uri={uri}&name={name}&mime={mime}&edit={edit}",
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType },
                    navArgument("name") { type = NavType.StringType },
                    navArgument("mime") { type = NavType.StringType },
                    navArgument("edit") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { entry ->
                val arguments = entry.arguments ?: return@composable
                val uri = Uri.parse(arguments.getString("uri") ?: return@composable)
                val name = arguments.getString("name") ?: return@composable
                val mime = arguments.getString("mime") ?: return@composable
                val format = DocumentFormat.detect(name, mime) ?: return@composable
                DocumentViewerScreen(DocumentFile(uri, name, mime), format, initialEdit = arguments.getBoolean("edit"), onBack = { nav.popBackStack() }, onOpenAnother = {
                    app.recentFiles.add(it.uri, it.name, it.mime, 0)
                    openDocument(it)
                })
            }
            composable(
                "viewer?uri={uri}&name={name}",
                arguments = listOf(navArgument("uri") { type = NavType.StringType }, navArgument("name") { type = NavType.StringType; defaultValue = "Document.pdf" }),
            ) { entry ->
                val uri = Uri.parse(entry.arguments?.getString("uri") ?: return@composable)
                ViewerScreen(
                    uri, entry.arguments?.getString("name") ?: "Document.pdf",
                    onBack = { nav.popBackStack() },
                    onUseTool = { tool, file -> openTool(tool, listOf(Uri.fromFile(file))) },
                    onReadText = { file, name -> readText(file, name) },
                    onAddPages = { action, file -> app.pendingAddPages = action; openTool(Tool.ORGANIZE, listOf(Uri.fromFile(file))) },
                )
            }
        }
    }

    // "Open with" / "Share to" chooser.
    incoming?.let { files ->
        var pickDocument by remember(files) { mutableStateOf(false) }
        var pickTool by remember(files) { mutableStateOf(false) }
        val first = files.uris.first()
        val name = files.names.firstOrNull() ?: "Document"
        val readable = remember(files) {
            files.uris.mapIndexedNotNull { index, uri ->
                val displayName = files.names.getOrNull(index) ?: "Document"
                val mime = context.contentResolver.getType(uri) ?: OutputStore.guessMime(displayName)
                DocumentFile(uri, displayName, mime).takeIf {
                    FileKind.of(mime, displayName) == FileKind.PDF || DocumentFormat.detect(displayName, mime) != null
                }
            }
        }
        fun readIncoming() {
            val single = readable.singleOrNull()
            if (single == null) pickDocument = true
            else {
                app.dismissIncoming()
                openDocument(single)
            }
        }
        if (pickDocument) {
            AlertDialog(
                onDismissRequest = { pickDocument = false },
                title = { Text("Choose a document") },
                text = {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(readable) { file ->
                            TextButton(onClick = { app.dismissIncoming(); openDocument(file) }) { Text(file.name) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { pickDocument = false }) { Text("Back") } },
            )
        } else if (pickTool) {
            val tools = when (files.kind) {
                FileKind.PDF -> if (files.uris.size > 1) listOf(Tool.MERGE) + Tool.forPdf.filter { it != Tool.MERGE } else Tool.forPdf
                FileKind.IMAGE -> listOf(Tool.IMAGES_TO_PDF, Tool.SCAN)
                FileKind.OFFICE -> Tool.entries.filter { it.input == ToolInput.OFFICE }
                FileKind.OTHER -> emptyList()
            }
            ToolPickerDialog("Choose a tool", tools, { app.dismissIncoming() }) { tool -> app.dismissIncoming(); openTool(tool, files.uris) }
        } else {
            AlertDialog(
                onDismissRequest = { app.dismissIncoming() },
                title = { Text(if (files.uris.size == 1) name else "${files.uris.size} files received") },
                text = {
                    Text(
                        when (files.kind) {
                            FileKind.PDF -> "Read it now, or choose a tool to work on it."
                            FileKind.IMAGE -> "Turn the photos into a PDF, or clean them up like a scan."
                            FileKind.OFFICE -> if (readable.isNotEmpty()) "Read the document or convert it to PDF." else "Convert this document to PDF on your phone."
                            FileKind.OTHER -> if (readable.isNotEmpty()) "Read the document in Pagewell." else "This file type isn't supported."
                        },
                    )
                },
                confirmButton = {
                    Column(horizontalAlignment = Alignment.End) {
                        if (readable.isNotEmpty()) {
                            TextButton(onClick = ::readIncoming) { Icon(Icons.Outlined.Description, null); Text(if (readable.size > 1) "Choose document to read" else "Read / preview") }
                        }
                        readable.singleOrNull()?.let { document ->
                            val format = DocumentFormat.detect(document.name, document.mime)
                            if (format != null) TextButton(onClick = {
                                app.dismissIncoming()
                                nav.navigate(Routes.document(document.uri, document.name, document.mime, edit = true))
                            }) { Icon(Icons.Outlined.Edit, null); Text("Edit document") }
                            else if (files.kind == FileKind.PDF) TextButton(onClick = {
                                app.dismissIncoming(); openTool(Tool.EDIT_PDF, listOf(document.uri))
                            }) { Icon(Icons.Outlined.Edit, null); Text("Edit PDF") }
                        }
                        when (files.kind) {
                            FileKind.PDF -> Unit
                            FileKind.IMAGE -> TextButton(onClick = { app.dismissIncoming(); openTool(Tool.IMAGES_TO_PDF, files.uris) }) { Text("Images to PDF") }
                            FileKind.OFFICE -> {
                                val ext = name.substringAfterLast('.', "").lowercase()
                                val tool = when { ext.startsWith("ppt") -> Tool.PPT_TO_PDF; ext.startsWith("xls") -> Tool.EXCEL_TO_PDF; else -> Tool.WORD_TO_PDF }
                                TextButton(onClick = { app.dismissIncoming(); openTool(tool, listOf(first)) }) { Text("Convert to PDF") }
                            }
                            FileKind.OTHER -> Unit
                        }
                        if (files.kind != FileKind.OTHER && files.kind != FileKind.OFFICE) TextButton(onClick = { pickTool = true }) { Icon(Icons.Outlined.Build, null); Text("Use a tool…") }
                    }
                },
                dismissButton = { TextButton(onClick = { app.dismissIncoming() }) { Text("Cancel") } },
            )
        }
    }
    startError?.let { message ->
        AlertDialog(
            onDismissRequest = app::clearStartError,
            title = { Text("Couldn't start") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = app::clearStartError) { Text("OK") } },
        )
    }
}

@Composable
private fun ToolScreen(tool: Tool, host: ToolHost, vm: ToolViewModel) {
    when (tool) {
        Tool.ORGANIZE -> OrganizeScreen(host, vm)
        Tool.MERGE -> MergeScreen(host, vm)
        Tool.SPLIT -> SplitScreen(host, vm)
        Tool.REMOVE_PAGES, Tool.EXTRACT_PAGES, Tool.ROTATE -> PageSelectScreen(host, vm, tool)
        Tool.COMPARE -> CompareScreen(host, vm)
        Tool.COMPRESS -> CompressScreen(host, vm)
        Tool.OCR_PDF -> OcrPdfScreen(host, vm)
        Tool.REPAIR -> RepairScreen(host, vm)
        Tool.SCAN -> Unit // opened through the scanner, never as a tool screen
        Tool.IMAGES_TO_PDF -> ImagesToPdfScreen(host, vm)
        Tool.WORD_TO_PDF, Tool.PPT_TO_PDF, Tool.EXCEL_TO_PDF -> OfficeToPdfScreen(host, vm, tool)
        Tool.PDF_TO_TEXT, Tool.PDF_TO_WORD -> ExtractTextScreen(host, vm, tool)
        Tool.PDF_TO_PPT -> PdfToPowerPointScreen(host, vm)
        Tool.PDF_TO_EXCEL -> PdfToExcelScreen(host, vm)
        Tool.PDF_TO_IMAGES -> PdfToImagesScreen(host, vm)
        Tool.PDF_TO_PDFA -> PdfAScreen(host, vm)
        Tool.EDIT_PDF, Tool.SIGN -> EditorScreen(host, vm, tool)
        Tool.FILL_FORM -> FillFormScreen(host, vm)
        Tool.PAGE_NUMBERS -> PageNumbersScreen(host, vm)
        Tool.WATERMARK -> WatermarkScreen(host, vm)
        Tool.CROP -> CropScreen(host, vm)
        Tool.PROTECT -> ProtectScreen(host, vm)
        Tool.UNLOCK -> UnlockScreen(host, vm)
        Tool.REDACT -> RedactScreen(host, vm)
        Tool.METADATA -> MetadataScreen(host, vm)
    }
}
