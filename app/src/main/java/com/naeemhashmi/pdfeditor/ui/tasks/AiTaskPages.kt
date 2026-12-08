package com.naeemhashmi.pdfeditor.ui.tasks

import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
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

internal data class PageState(val index: Int,val saved: Boolean,val error: String?,val empty: Boolean = false)
internal enum class PageResultFilter(val label: String) { ALL("All"),SAVED("Saved"),FAILED("Failed"),PENDING("Pending"),EMPTY("No text");
    fun matches(page: PageState): Boolean = when(this) {
        ALL -> true; SAVED -> page.saved; FAILED -> !page.saved && page.error != null; PENDING -> !page.saved && page.error == null; EMPTY -> page.saved && page.empty
    }
}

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
    if (show) AiPageResults(app,task) { show = false }
}

@Composable
internal fun AiPageResults(app: AppViewModel,task: TaskRecord,anchorToTrigger: Boolean = true,onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }

        var refresh by remember { mutableIntStateOf(0) }
        val pages by produceState<List<PageState>?>(null, refresh,task.message,task.progress,task.finishedMillis) {
            value = withContext(Dispatchers.IO) {
                val dir = app.tasks.repo.dir(task.id)
                val store = ReaderStore(dir)
                (0 until store.totalPages).map { index ->
                    val error = runCatching { JSONObject(File(dir, "ai-status/$index.json").readText()).optString("error").takeIf { it.isNotBlank() } }.getOrNull()
                    store.page(index).let { PageState(index,it != null,error,it?.blocks?.isEmpty() == true) }
                }
            }
        }
        val snapshot = pages
        ActionDialog("AI OCR page results",onClose,anchorToTrigger = anchorToTrigger) {
            message?.let { Text(it,Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            var filter by remember { mutableStateOf(PageResultFilter.ALL) }
            com.naeemhashmi.pdfeditor.ui.components.CompactTabs(PageResultFilter.entries,filter,{ filter = it }) { it.label }
            if (task.status.isActive) Text("Pause recognition to retry pages.",style = MaterialTheme.typography.bodySmall)
            com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Refresh results", onClick = { refresh++ })
            if (snapshot == null) CircularProgressIndicator()
            else if (snapshot.none { filter.matches(it) }) Text("No ${filter.label.lowercase()} pages",Modifier.padding(16.dp))
            else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(snapshot.filter { filter.matches(it) }, key = { it.index }) { page ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Text("Page ${page.index + 1}: ${if (page.empty && page.saved) "No text" else if (page.saved) "Saved" else if (page.error != null) "Failed" else "Pending"}")
                        page.error?.takeIf { !page.saved }?.let { Text(it, style = MaterialTheme.typography.bodySmall,maxLines = 2,overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                        if (!page.saved) com.naeemhashmi.pdfeditor.ui.common.MenuAction(label = "Retry page ${page.index + 1}", enabled = !task.status.isActive, onClick = {
                            scope.launch {
                                try { withContext(Dispatchers.IO) { app.tasks.retryAiPage(task.id, page.index) }; onClose() }
                                catch (failure: Exception) { message = failure.message ?: "Couldn't retry this page." }
                            }
                        })
                    }
                }
            }
        }
    }
