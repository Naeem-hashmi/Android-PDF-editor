package com.naeemhashmi.pdfeditor.ui.tasks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.reader.ReaderStore
import com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private data class PageState(val index: Int, val saved: Boolean, val error: String?)

@Composable
internal fun AiTaskPages(app: AppViewModel, task: TaskRecord, onRead: (String) -> Unit, showReadAction: Boolean = true) {
    val ai = (task.spec as? ExtractTextSpec)?.ai ?: return
    var show by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Text("AI OCR · ${ai.provider.label} · ${ai.model}", style = MaterialTheme.typography.bodySmall)
    if (showReadAction) TextButton(onClick = { onRead(task.id) }) { Text("Read saved pages") }
    TextButton(onClick = { show = true }) { Text("Page results and retry") }
    if (!task.status.isActive && task.status != com.naeemhashmi.pdfeditor.core.tasks.TaskStatus.DONE) TextButton(onClick = {
        scope.launch {
            try { withContext(Dispatchers.IO) { app.tasks.resumeAiWithCurrentSettings(task.id) } }
            catch (failure: Exception) { message = failure.message ?: "Couldn't resume. Check AI OCR settings." }
        }
    }) { Text("Resume using current AI settings") }
    message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    if (show) {
        var refresh by remember { mutableIntStateOf(0) }
        val pages by produceState<List<PageState>?>(null, refresh) {
            value = withContext(Dispatchers.IO) {
                val dir = app.tasks.repo.dir(task.id)
                val store = ReaderStore(dir)
                (0 until store.totalPages).map { index ->
                    val error = runCatching { JSONObject(File(dir, "ai-status/$index.json").readText()).optString("error").takeIf { it.isNotBlank() } }.getOrNull()
                    PageState(index, store.page(index) != null, error)
                }
            }
        }
        val snapshot = pages
        ActionDialog("AI OCR page results", { show = false }) {
            Text("Completed pages are retained. Pause the task before retrying a specific page. Refresh for current results.")
            TextButton(onClick = { refresh++ }) { Text("Refresh results") }
            if (snapshot == null) CircularProgressIndicator()
            else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(snapshot, key = { it.index }) { page ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text("Page ${page.index + 1}: ${if (page.saved) "Saved" else if (page.error != null) "Failed" else "Pending"}")
                        page.error?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (!page.saved) TextButton(enabled = !task.status.isActive, onClick = {
                            scope.launch {
                                try { withContext(Dispatchers.IO) { app.tasks.retryAiPage(task.id, page.index) }; show = false }
                                catch (failure: Exception) { message = failure.message ?: "Couldn't retry this page." }
                            }
                        }) { Text("Retry page ${page.index + 1}") }
                    }
                }
            }
        }
    }
}
