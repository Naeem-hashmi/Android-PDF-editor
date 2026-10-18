package com.naeemhashmi.pdfeditor.ui.tasks

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.DropdownMenu
import com.naeemhashmi.pdfeditor.ui.common.AddPagesAction
import com.naeemhashmi.pdfeditor.ui.common.AddPagesMenuItems
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naeemhashmi.pdfeditor.core.storage.FileStore
import com.naeemhashmi.pdfeditor.core.storage.SavedFile
import com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.core.tasks.TaskStatus
import com.naeemhashmi.pdfeditor.ui.AppViewModel
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.SuccessNote
import com.naeemhashmi.pdfeditor.ui.common.formatDate
import com.naeemhashmi.pdfeditor.ui.common.iconFor
import com.naeemhashmi.pdfeditor.ui.common.openExternally
import com.naeemhashmi.pdfeditor.ui.common.shareFiles
import com.naeemhashmi.pdfeditor.ui.components.ActionBar
import com.naeemhashmi.pdfeditor.ui.components.InfoNote
import com.naeemhashmi.pdfeditor.ui.components.PrimaryButton
import com.naeemhashmi.pdfeditor.ui.components.SecondaryButton
import com.naeemhashmi.pdfeditor.ui.components.SectionTitle
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold

private enum class TaskFilter(val label: String) { ALL("All"), RUNNING("Running"), DONE("Done"), FAILED("Failed") }

private fun TaskRecord.tool(): Tool? = runCatching { Tool.valueOf(spec.tool) }.getOrNull()

private fun statusText(t: TaskRecord): String = when (t.status) {
    TaskStatus.QUEUED -> "Waiting"
    TaskStatus.RUNNING -> t.message + (t.progress?.let { " · ${(it * 100).toInt()}%" } ?: "")
    TaskStatus.DONE -> "Done · ${t.finishedMillis?.let(::formatDate).orEmpty()}"
    TaskStatus.FAILED -> "Failed: ${t.error.orEmpty()}"
    TaskStatus.CANCELLED -> "Cancelled"
}

@Composable
private fun StatusIcon(status: TaskStatus, modifier: Modifier = Modifier) {
    val (icon, tint) = when (status) {
        TaskStatus.DONE -> Icons.Outlined.CheckCircle to Color(0xFF2E7D32)
        TaskStatus.FAILED -> Icons.Outlined.ErrorOutline to MaterialTheme.colorScheme.error
        TaskStatus.CANCELLED -> Icons.Outlined.Cancel to MaterialTheme.colorScheme.onSurfaceVariant
        else -> Icons.Outlined.HourglassTop to MaterialTheme.colorScheme.primary
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(app: AppViewModel, onOpen: (String) -> Unit) {
    val tasks by app.taskList.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(TaskFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var toolFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var toolMenu by remember { mutableStateOf(false) }

    val shown = tasks.filter { t ->
        when (filter) {
            TaskFilter.ALL -> true
            TaskFilter.RUNNING -> t.status.isActive
            TaskFilter.DONE -> t.status == TaskStatus.DONE
            TaskFilter.FAILED -> t.status == TaskStatus.FAILED || t.status == TaskStatus.CANCELLED
        } && (toolFilter == null || t.spec.tool == toolFilter) &&
            (query.isBlank() || t.spec.title.contains(query, true) || t.outputs.any { it.name.contains(query, true) })
    }
    val toolsUsed = tasks.mapNotNull { it.tool() }.distinct()

    Scaffold(topBar = { TopAppBar(title = { Text("Tasks", Modifier.semantics { heading() }) }) }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    query, { query = it }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    label = { Text("Search tasks and files") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TaskFilter.entries) { f ->
                        val count = when (f) {
                            TaskFilter.ALL -> tasks.size
                            TaskFilter.RUNNING -> tasks.count { it.status.isActive }
                            TaskFilter.DONE -> tasks.count { it.status == TaskStatus.DONE }
                            TaskFilter.FAILED -> tasks.count { it.status == TaskStatus.FAILED || it.status == TaskStatus.CANCELLED }
                        }
                        FilterChip(
                            selected = filter == f, onClick = { filter = f }, label = { Text("${f.label} ($count)") },
                            modifier = Modifier.semantics { role = Role.RadioButton; selected = filter == f },
                        )
                    }
                }
            }
            if (toolsUsed.size > 1) item {
                ExposedDropdownMenuBox(toolMenu, { toolMenu = it }) {
                    OutlinedTextField(
                        toolFilter?.let { runCatching { Tool.valueOf(it).title }.getOrNull() } ?: "All tools", {}, readOnly = true,
                        label = { Text("Tool") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(toolMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                    )
                    androidx.compose.material3.DropdownMenu(toolMenu, { toolMenu = false }) {
                        DropdownMenuItem(text = { Text("All tools") }, onClick = { toolFilter = null; toolMenu = false })
                        toolsUsed.forEach { t -> DropdownMenuItem(text = { Text(t.title) }, onClick = { toolFilter = t.name; toolMenu = false }) }
                    }
                }
            }
            if (shown.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.TaskAlt, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(if (tasks.isEmpty()) "No tasks yet" else "No tasks match", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                    Text("Everything you create appears here. Tasks keep running when you leave the app.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(shown, key = { it.id }) { task -> TaskCard(task) { onOpen(task.id) } }
        }
    }
}

@Composable
private fun TaskCard(task: TaskRecord, onClick: () -> Unit) {
    val tool = task.tool()
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) { tool?.let { Icon(it.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) } }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(task.spec.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                Text(statusText(task), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                if (task.status.isActive) {
                    val p = task.progress
                    if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            StatusIcon(task.status)
        }
    }
}

/** One task: live progress while running, then the saved files with Open / Share. */
@Composable
fun TaskDetailScreen(
    app: AppViewModel, taskId: String, onBack: () -> Unit, onOpenPdf: (SavedFile) -> Unit, onRead: (String) -> Unit,
    onAddPages: (SavedFile, AddPagesAction) -> Unit = { _, _ -> },
) {
    val tasks by app.taskList.collectAsStateWithLifecycle()
    val task = tasks.firstOrNull { it.id == taskId }
    val context = LocalContext.current
    ToolScaffold(
        title = task?.spec?.title ?: "Task",
        onBack = onBack,
        bottomBar = {
            task ?: return@ToolScaffold
            ActionBar {
                when {
                    task.status.isActive -> SecondaryButton("Cancel task", { app.tasks.cancel(task.id) }, Modifier.fillMaxWidth(), Icons.Outlined.Cancel)
                    task.status == TaskStatus.FAILED || task.status == TaskStatus.CANCELLED ->
                        PrimaryButton("Try again", { app.tasks.retry(task.id) }, icon = Icons.Outlined.Refresh)
                    task.spec is ExtractTextSpec -> PrimaryButton("Read & edit text", { onRead(task.id) }, icon = Icons.AutoMirrored.Outlined.MenuBook)
                    task.outputs.size == 1 && task.outputs[0].mimeType == "application/pdf" -> {
                        var addMenu by remember { mutableStateOf(false) }
                        Box(Modifier.fillMaxWidth()) {
                            SecondaryButton("Add more pages", { addMenu = true }, Modifier.fillMaxWidth(), Icons.Outlined.Add)
                            DropdownMenu(addMenu, { addMenu = false }) {
                                AddPagesMenuItems { action -> addMenu = false; onAddPages(task.outputs[0], action) }
                            }
                        }
                        PrimaryButton("Open PDF", { onOpenPdf(task.outputs[0]) }, icon = Icons.AutoMirrored.Outlined.OpenInNew)
                    }
                    else -> {}
                }
            }
        },
    ) { padding ->
        if (task == null) {
            Text("This task was deleted.", Modifier.padding(padding).padding(24.dp))
            return@ToolScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    StatusIcon(task.status, Modifier.size(64.dp))
                    val headline = when (task.status) {
                        TaskStatus.QUEUED -> "Waiting to start"
                        TaskStatus.RUNNING -> "Working on it"
                        TaskStatus.DONE -> "Ready"
                        TaskStatus.FAILED -> "Couldn't finish"
                        TaskStatus.CANCELLED -> "Cancelled"
                    }
                    Text(headline, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp).semantics { heading() })
                    if (task.status.isActive) {
                        val p = task.progress
                        val bar = Modifier.fillMaxWidth().padding(vertical = 12.dp).clearAndSetSemantics {
                            contentDescription = p?.let { "${(it * 100).toInt()} percent" } ?: "Working"
                            progressBarRangeInfo = if (p != null) ProgressBarRangeInfo(p, 0f..1f) else ProgressBarRangeInfo.Indeterminate
                        }
                        if (p != null) LinearProgressIndicator(progress = { p }, modifier = bar) else LinearProgressIndicator(bar)
                        Text(task.message, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        InfoNote("You can leave this screen or close the app; the task keeps running and a notification tells you when it is ready.")
                    }
                    if (task.summary.isNotBlank()) Text(task.summary, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp))
                    if (task.status == TaskStatus.DONE) Box(Modifier.padding(top = 12.dp)) { SuccessNote(task.id) }
                    task.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp)) }
                }
            }
            if (task.outputs.isNotEmpty()) {
                item {
                    SectionTitle("Saved to Documents/${app.outputStore.rootRelativePath.removePrefix("Documents/").trimEnd('/')}/${task.outputs.first().folder}")
                }
                if (task.outputs.size > 1) item {
                    SecondaryButton("Share all ${task.outputs.size} files", { shareFiles(context, task.outputs.map { Uri.parse(it.uri) }, task.outputs.map { it.mimeType }) }, Modifier.fillMaxWidth(), Icons.Outlined.Share)
                }
                items(task.outputs, key = { it.uri }) { output ->
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(iconFor(output.mimeType, output.name), null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(output.name, style = MaterialTheme.typography.titleSmall)
                                Text(FileStore.formatSize(output.sizeBytes), style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = {
                                if (output.mimeType == "application/pdf") onOpenPdf(output) else openExternally(context, Uri.parse(output.uri), output.mimeType)
                            }, modifier = Modifier.semantics { contentDescription = "Open ${output.name}" }) { Text("Open") }
                            TextButton(onClick = { shareFiles(context, listOf(Uri.parse(output.uri)), listOf(output.mimeType)) }, modifier = Modifier.semantics { contentDescription = "Share ${output.name}" }) { Text("Share") }
                        }
                    }
                }
            }
            item {
                TextButton(onClick = { app.tasks.delete(task.id); onBack() }) {
                    Icon(Icons.Outlined.Delete, null); Text(" Remove from task list")
                }
                Text("Removing a task keeps its saved files in Documents.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
