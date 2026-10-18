package com.naeemhashmi.pdfeditor.ui

import android.app.Application
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.naeemhashmi.pdfeditor.ui.components.ProgressDialog
import com.naeemhashmi.pdfeditor.ui.home.HomeScreen
import com.naeemhashmi.pdfeditor.ui.result.ResultScreen
import com.naeemhashmi.pdfeditor.ui.tools.CompressScreen
import com.naeemhashmi.pdfeditor.ui.tools.ConsumeIncoming
import com.naeemhashmi.pdfeditor.ui.tools.ExtractTextScreen
import com.naeemhashmi.pdfeditor.ui.tools.ImagesToPdfScreen
import com.naeemhashmi.pdfeditor.ui.tools.MergeScreen
import com.naeemhashmi.pdfeditor.ui.tools.OrganizeScreen
import com.naeemhashmi.pdfeditor.ui.tools.PageNumbersScreen
import com.naeemhashmi.pdfeditor.ui.tools.PageSelectScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfToImagesScreen
import com.naeemhashmi.pdfeditor.ui.tools.PdfToPowerPointScreen
import com.naeemhashmi.pdfeditor.ui.tools.ProtectScreen
import com.naeemhashmi.pdfeditor.ui.tools.SplitScreen
import com.naeemhashmi.pdfeditor.ui.tools.ToolViewModel
import com.naeemhashmi.pdfeditor.ui.tools.UnlockScreen
import com.naeemhashmi.pdfeditor.ui.tools.WatermarkScreen

private const val HOME = "home"
private const val RESULT = "result"
private fun toolRoute(tool: Tool) = "tool/${tool.name}"

@Composable
fun AppNavigation(app: AppViewModel, nav: NavHostController = rememberNavController()) {
    val job by app.job.collectAsStateWithLifecycle()
    val incoming by app.incoming.collectAsStateWithLifecycle()

    NavHost(nav, startDestination = HOME) {
        composable(HOME) {
            HomeScreen(incoming, onDismissIncoming = app::dismissIncoming, onOpenTool = { nav.navigate(toolRoute(it)) })
        }
        composable("tool/{name}") { entry ->
            val tool = Tool.valueOf(entry.arguments?.getString("name") ?: return@composable)
            val application = LocalContext.current.applicationContext as Application
            val vm: ToolViewModel = viewModel(key = tool.name) { ToolViewModel(application, tool) }
            ConsumeIncoming(app, vm)
            ToolScreen(tool, app, vm, onBack = { nav.popBackStack() })
        }
        composable(RESULT) {
            val result = app.lastResult
            if (result == null) {
                LaunchedEffect(Unit) { nav.popBackStack(HOME, inclusive = false) }
            } else {
                ResultScreen(result, app.fileStore, onDone = { nav.popBackStack(HOME, inclusive = false) })
            }
        }
    }

    when (val state = job) {
        is JobState.Running -> ProgressDialog(state.title, state.fraction, state.message, onCancel = app::cancel)
        is JobState.Finished -> LaunchedEffect(state) {
            app.acknowledge()
            nav.navigate(RESULT) { launchSingleTop = true }
        }
        is JobState.Failed -> AlertDialog(
            onDismissRequest = app::acknowledge,
            title = { Text("Couldn't finish") },
            text = { Text(state.message) },
            confirmButton = { TextButton(onClick = app::acknowledge) { Text("OK") } },
        )
        JobState.Idle -> Unit
    }
}

@Composable
private fun ToolScreen(tool: Tool, app: AppViewModel, vm: ToolViewModel, onBack: () -> Unit) {
    when (tool) {
        Tool.ORGANIZE -> OrganizeScreen(app, vm, onBack)
        Tool.MERGE -> MergeScreen(app, vm, onBack)
        Tool.SPLIT -> SplitScreen(app, vm, onBack)
        Tool.REMOVE_PAGES, Tool.EXTRACT_PAGES, Tool.ROTATE -> PageSelectScreen(app, vm, tool, onBack)
        Tool.COMPRESS -> CompressScreen(app, vm, onBack)
        Tool.IMAGES_TO_PDF -> ImagesToPdfScreen(app, vm, onBack)
        Tool.PDF_TO_WORD, Tool.PDF_TO_TEXT -> ExtractTextScreen(app, vm, tool, onBack)
        Tool.PDF_TO_PPT -> PdfToPowerPointScreen(app, vm, onBack)
        Tool.PDF_TO_IMAGES -> PdfToImagesScreen(app, vm, onBack)
        Tool.PAGE_NUMBERS -> PageNumbersScreen(app, vm, onBack)
        Tool.WATERMARK -> WatermarkScreen(app, vm, onBack)
        Tool.PROTECT -> ProtectScreen(app, vm, onBack)
        Tool.UNLOCK -> UnlockScreen(app, vm, onBack)
    }
}
