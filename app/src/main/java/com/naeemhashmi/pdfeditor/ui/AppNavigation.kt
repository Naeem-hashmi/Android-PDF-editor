package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.clickable
import android.app.Application
import android.net.Uri
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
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
    const val SETTINGS = "settings"
    const val NOTES = "tab/notes"
    fun settings(section: String? = null) = "settings" + (section?.let { "?section=${Uri.encode(it)}" } ?: "")
    const val SCAN = "scan"
    const val PRIVACY = "privacy"
    const val LICENSES = "licenses"
    fun tool(tool: Tool) = "tool/${tool.name}"
    fun task(id: String) = "task/$id"
    fun reader(id: String, page: Int = 0) = "reader/$id?page=$page"
    fun viewer(uri: Uri, name: String) = "viewer?uri=${Uri.encode(uri.toString())}&name=${Uri.encode(name)}"
    fun document(uri: Uri, name: String, mime: String, edit: Boolean = false) =
        "document?uri=${Uri.encode(uri.toString())}&name=${Uri.encode(name)}&mime=${Uri.encode(mime)}&edit=$edit"
    val tabs = setOf(TOOLS, FILES, TASKS, NOTES)
}

private data class Tab(val route: String?, val label: String, val icon: ImageVector, val selectedIcon: ImageVector)

@Composable
fun AppNavigation(app: AppViewModel, nav: NavHostController = rememberNavController()) {
    val context = LocalContext.current
    val expandedNavigation = LocalConfiguration.current.screenWidthDp >= 600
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
    fun showTask(id: String) {
        val record = app.tasks.repo.get(id)
        if (taskOpenMode(record) == TaskOpenMode.READER) nav.navigate(Routes.reader(id)) { launchSingleTop = true }
        else if (taskOpenMode(record) == TaskOpenMode.OUTPUT) {
            val output = requireNotNull(record).outputs.single()
            openDocument(DocumentFile(Uri.parse(output.uri),output.name,output.mimeType))
        } else nav.navigate(Routes.task(id)) { launchSingleTop = true }
    }
    fun readText(file: File, name: String, ai: com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig? = com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).activeConfig()) {
        app.start(onStarted = { id -> nav.navigate(Routes.reader(id)) }) { stage ->
            ExtractTextSpec(Tool.PDF_TO_TEXT.name, "Read $name", stage.stage(file, name), OcrMode.AUTO.name, app.settings.ocrLanguage.value.name, TextFormat.READER.name, FileStore.baseName(name), ai = ai,useDefaultAi = false)
        }
    }

    LaunchedEffect(openTask, backStack != null) {
        if (backStack != null) openTask?.let { showTask(it); app.requestOpenTask(null) }
    }

    val tabs = listOf(
        Tab(Routes.TOOLS, "Tools", Icons.Outlined.Apps, Icons.Filled.Apps),
        Tab(Routes.FILES, "Files", Icons.Outlined.Folder, Icons.Filled.Folder),
        Tab(null, "Scan", Icons.Outlined.DocumentScanner, Icons.Outlined.DocumentScanner),
        Tab(Routes.TASKS, "Tasks", Icons.Outlined.TaskAlt, Icons.Filled.TaskAlt),
        Tab(Routes.NOTES, "Notes", androidx.compose.material.icons.Icons.Outlined.StickyNote2, androidx.compose.material.icons.Icons.Outlined.StickyNote2),
    )

    // The outer scaffold only reserves room for the bottom bar. Inner screens handle the status
    // bar themselves, so no insets may be consumed here (that pushed headers under the status bar).
    androidx.compose.runtime.CompositionLocalProvider(com.naeemhashmi.pdfeditor.ui.components.LocalOpenSettings provides { section -> nav.navigate(Routes.settings(section)) { launchSingleTop = true } }) {
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (route in Routes.tabs && !expandedNavigation) {
                NavigationBar(Modifier.testTag("primary_navigation_bar")) {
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
        Row(Modifier.fillMaxSize()) {
        if (route in Routes.tabs && expandedNavigation) NavigationRail(Modifier.testTag("primary_navigation_rail")) {
            tabs.forEach { tab ->
                val selected = tab.route != null && route == tab.route
                NavigationRailItem(
                    selected = selected,
                    onClick = { if (tab.route == null) startScan() else goTab(tab.route) },
                    icon = {
                        if (tab.route == Routes.TASKS && running > 0) BadgedBox(badge = { Badge { Text("$running") } }) { Icon(if (selected) tab.selectedIcon else tab.icon,null) }
                        else Icon(if (selected) tab.selectedIcon else tab.icon,null)
                    },
                    label = { Text(tab.label) },
                    modifier = when { tab.route == null -> Modifier.semantics { contentDescription = "Scan a document with the camera" }; tab.route == Routes.TASKS && running > 0 -> Modifier.semantics { contentDescription = "Tasks, $running running" }; else -> Modifier },
                )
            }
        }
        NavHost(
            nav, startDestination = Routes.TOOLS,
            modifier = Modifier.weight(1f).padding(bottom = outer.calculateBottomPadding())
                .consumeWindowInsets(PaddingValues(bottom = outer.calculateBottomPadding())),
        ) {
            composable(Routes.TOOLS) { HomeScreen(tasks, onOpenTool = { openTool(it) }, onOpenTask = ::showTask, onOpenDocument = ::openDocument) }
            composable(Routes.FILES) {
                FilesScreen(app, onOpenDocument = ::openDocument, onUseTool = { tool, uri -> openTool(tool, listOf(uri)) })
            }
            composable(Routes.TASKS) {
                TasksScreen(
                    app,
                    onOpen = ::showTask,
                    onOpenPdf = { nav.navigate(Routes.viewer(Uri.parse(it.uri), it.name)) },
                    onArrangePages = { openTool(Tool.ORGANIZE, listOf(Uri.parse(it.uri))) },
                    onOpenDocument = { openDocument(DocumentFile(Uri.parse(it.uri), it.name, it.mimeType)) },
                )
            }
            composable("settings?section={section}",arguments = listOf(navArgument("section") { type = NavType.StringType;nullable = true;defaultValue = null })) { entry ->
                SettingsScreen(app,onPrivacy = { nav.navigate(Routes.PRIVACY) },onLicenses = { nav.navigate(Routes.LICENSES) },initialSection = entry.arguments?.getString("section"),onBack = { nav.popBackStack() })
            }
            composable(Routes.NOTES) {
                com.naeemhashmi.pdfeditor.ui.notes.NotesScreen(onBack = { goTab(Routes.TOOLS) },onSettings = { nav.navigate(Routes.SETTINGS) },onOpenOrigin = { origin ->
                    when {
                        origin.taskId != null && app.tasks.repo.get(origin.taskId) != null -> nav.navigate(Routes.reader(origin.taskId,origin.page ?: 0))
                        origin.uri != null -> openDocument(DocumentFile(Uri.parse(origin.uri),origin.title,OutputStore.guessMime(origin.title)))
                        else -> android.widget.Toast.makeText(context,"The source document is no longer available.",android.widget.Toast.LENGTH_LONG).show()
                    }
                })
            }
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
            composable("reader/{id}?page={page}",arguments = listOf(navArgument("page") { type = NavType.IntType;defaultValue = -1 })) { entry -> ReaderScreen(app, entry.arguments?.getString("id") ?: return@composable,initialPage = entry.arguments?.getInt("page") ?: -1) { nav.popBackStack() } }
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
                    onRecognizeWithMethod = { file,name,ai -> readText(file,name,ai) },
                    onAddPages = { action, file -> app.pendingAddPages = action; openTool(Tool.ORGANIZE, listOf(Uri.fromFile(file))) },
                )
            }
        }
    }

    }

    }

    // The Android app choice already means Open: avoid a second action-selection screen.
    incoming?.let { files ->
        val documents = remember(files) { files.uris.mapIndexed { index, uri ->
            val name = files.names.getOrNull(index) ?: uri.lastPathSegment ?: "Document"
            DocumentFile(uri,name,files.mimeTypes.getOrNull(index) ?: runCatching { context.contentResolver.getType(uri) }.getOrNull() ?: OutputStore.guessMime(name))
        }.distinctBy { it.uri } }
        fun supported(file: DocumentFile): Boolean = FileKind.of(file.mime,file.name) in setOf(FileKind.PDF,FileKind.IMAGE) ||
            DocumentFormat.detect(file.name,file.mime) != null || com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime(file.mime)
        fun openReceived(file: DocumentFile) {
            app.dismissIncoming()
            if (FileKind.of(file.mime,file.name) == FileKind.IMAGE) {
                app.pendingScan = ScanBatch(listOf(file.uri),detectEdges = false)
                nav.navigate(Routes.SCAN)
            } else openDocument(file)
        }
        val allImages = documents.isNotEmpty() && documents.all { FileKind.of(it.mime,it.name) == FileKind.IMAGE }
        val single = documents.singleOrNull()
        LaunchedEffect(files, backStack != null) {
            if (backStack == null) return@LaunchedEffect
            when {
                allImages -> { app.dismissIncoming(); app.pendingScan = ScanBatch(documents.map { it.uri },detectEdges = false); nav.navigate(Routes.SCAN) }
                single != null && supported(single) -> openReceived(single)
            }
        }
        if (!allImages && !(single != null && supported(single))) {
            com.naeemhashmi.pdfeditor.ui.common.ActionDialog(if (single == null) "Choose a file" else "Unsupported file", { app.dismissIncoming() },anchorToTrigger = false) {
                if (single != null) Text("Pagewell can't open this format. Choose a PDF, Office document, HTML, Markdown, text, code or image file.")
                else {
                    Text("Choose a file to open. Its actions are available in the document menu.",style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        items(documents,key = { it.uri.toString() }) { file ->
                            val canOpen = supported(file)
                            androidx.compose.material3.ListItem(
                                headlineContent = { Text(file.name,maxLines = 2,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                                supportingContent = { Text(if (canOpen) DocumentFormat.detect(file.name,file.mime)?.label ?: if (FileKind.of(file.mime,file.name) == FileKind.PDF) "PDF" else "Image or folder" else "Unsupported format") },
                                leadingContent = { Icon(Icons.Outlined.Description,null) },
                                modifier = Modifier.clickable(enabled = canOpen,role = androidx.compose.ui.semantics.Role.Button,onClickLabel = "Open file") { openReceived(file) },
                            )
                        }
                    }
                    if (documents.size > 1 && documents.all { FileKind.of(it.mime,it.name) == FileKind.PDF }) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Merge PDFs", onClick = { app.dismissIncoming(); openTool(Tool.MERGE,documents.map { it.uri }) })
                }
            }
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
        Tool.OCR_PDF -> ExtractTextScreen(host, vm, Tool.PDF_TO_TEXT)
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
