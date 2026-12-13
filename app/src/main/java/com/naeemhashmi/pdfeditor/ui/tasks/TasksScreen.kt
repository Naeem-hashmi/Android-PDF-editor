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
import androidx.compose.ui.platform.testTag
import com.naeemhashmi.pdfeditor.ui.components.swipeTabs
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.DropdownMenu
import com.naeemhashmi.pdfeditor.ui.common.ItemAction
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.AlertDialog
import com.naeemhashmi.pdfeditor.ui.common.SelectableCard
import com.naeemhashmi.pdfeditor.ui.common.SelectionHeader
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlaylistRemove
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.naeemhashmi.pdfeditor.ui.components.FilterGroup
import com.naeemhashmi.pdfeditor.ui.components.FilterMenuButton
import com.naeemhashmi.pdfeditor.ui.components.FilterOption
import com.naeemhashmi.pdfeditor.ui.components.SearchHeader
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
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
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

private enum class TaskFilter(val label: String) { ALL("All"), RUNNING("Running"), DONE("Completed"), FAILED("Failed") }

private fun TaskRecord.tool(): Tool? = runCatching { Tool.valueOf(spec.tool) }.getOrNull()

private fun statusText(t: TaskRecord): String = when (t.status) {
    TaskStatus.QUEUED -> "Waiting"
    TaskStatus.RUNNING -> t.message + (t.progress?.let { " · ${(it * 100).toInt()}%" } ?: "")
    TaskStatus.DONE -> "Done · ${t.finishedMillis?.let(::formatDate).orEmpty()}"
    TaskStatus.FAILED -> "Failed: ${t.error.orEmpty()}"
    TaskStatus.CANCELLED -> if ((t.spec as? ExtractTextSpec)?.ai != null) "Paused" else "Cancelled"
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
fun TasksScreen(
    app: AppViewModel,
    onOpen: (String) -> Unit,
    onOpenPdf: (SavedFile) -> Unit = {},
    onArrangePages: (SavedFile) -> Unit = {},
    onOpenDocument: ((SavedFile) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val selected = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var deletionBusy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<List<TaskRecord>?>(null) }
    val tasks by app.taskList.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(TaskFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var toolFilter by rememberSaveable { mutableStateOf<String?>(null) }

    val shown = tasks.filter { t ->
        when (filter) {
            TaskFilter.ALL -> true
            TaskFilter.RUNNING -> t.status.isActive
            TaskFilter.DONE -> t.status == TaskStatus.DONE
            TaskFilter.FAILED -> t.status == TaskStatus.FAILED
        } && (toolFilter == null || t.spec.tool == toolFilter) &&
            (query.isBlank() || t.spec.title.contains(query, true) || t.outputs.any { it.name.contains(query, true) })
    }
    val toolsUsed = tasks.mapNotNull { it.tool() }.distinct()

    fun count(f: TaskFilter) = when (f) {
        TaskFilter.ALL -> tasks.size
        TaskFilter.RUNNING -> tasks.count { it.status.isActive }
        TaskFilter.DONE -> tasks.count { it.status == TaskStatus.DONE }
        TaskFilter.FAILED -> tasks.count { it.status == TaskStatus.FAILED }
    }
    val groups = buildList {
        if (toolsUsed.size > 1) add(FilterGroup("Tool", listOf(FilterOption("All tools", toolFilter == null) { toolFilter = null }) + toolsUsed.map { t -> FilterOption(t.title, toolFilter == t.name) { toolFilter = t.name } }))
    }
    val filtersActive = toolFilter != null

    LaunchedEffect(shown.map { it.id }) { selected.retainAll(shown.map { it.id }.toSet()) }
    androidx.activity.compose.BackHandler(enabled = selected.isNotEmpty()) { selected.clear() }
    fun toggle(task: TaskRecord) { if (!selected.remove(task.id)) selected += task.id }
    val chosen = shown.filter { it.id in selected }

    /** A finished task opens its file straight away; anything else shows the task. */
    fun open(task: TaskRecord) {
        val only = task.outputs.singleOrNull()
        when {
            task.status != TaskStatus.DONE || only == null -> onOpen(task.id)
            only.mimeType == PDF -> onOpenPdf(only)
            com.naeemhashmi.pdfeditor.core.document.DocumentFormat.detect(only.name, only.mimeType) != null && onOpenDocument != null -> onOpenDocument(only)
            else -> openExternally(context, Uri.parse(only.uri), only.mimeType)
        }
    }

    fun actionsFor(task: TaskRecord): List<ItemAction> = buildList {
        val only = task.outputs.singleOrNull()
        if (task.outputs.isNotEmpty()) add(ItemAction("Share", Icons.Outlined.Share) { shareFiles(context, task.outputs.map { Uri.parse(it.uri) }, task.outputs.map { it.mimeType }) })
        if (only?.mimeType == PDF) add(ItemAction("Add or arrange pages", Icons.Outlined.Add) { onArrangePages(only) })
        add(ItemAction("Task details", Icons.Outlined.Info) { onOpen(task.id) })
        if (task.status.isActive) add(ItemAction("Cancel task", Icons.Outlined.Cancel) { app.tasks.cancel(task.id) })
        if (task.status == TaskStatus.FAILED || task.status == TaskStatus.CANCELLED) add(ItemAction("Try again", Icons.Outlined.Refresh) { app.tasks.retry(task.id) })
        if (task.outputs.isNotEmpty()) add(ItemAction("Delete file from phone", Icons.Outlined.Delete, destructive = true) { deleting = listOf(task) })
        if (task.outputs.isEmpty()) add(ItemAction("Delete task data",Icons.Outlined.Delete,destructive = true) { deleting = listOf(task) })
        if (!task.status.isActive) add(ItemAction("Remove from list (keep file)", Icons.Outlined.PlaylistRemove) { app.tasks.delete(task.id) })
    }

    Scaffold(snackbarHost = { androidx.compose.material3.SnackbarHost(snackbar) },topBar = {
        if (selected.isNotEmpty()) SelectionHeader(
            count = chosen.size, total = shown.size,
            onClear = { selected.clear() }, onSelectAll = { selected.clear(); selected += shown.map { it.id } },
            actions = buildList {
                if (chosen.any { it.outputs.isNotEmpty() }) add(ItemAction("Share files", Icons.Outlined.Share) {
                    val files = chosen.flatMap { it.outputs }
                    shareFiles(context, files.map { Uri.parse(it.uri) }, files.map { it.mimeType })
                })
                add(ItemAction("Delete selected tasks", Icons.Outlined.Delete, destructive = true) { deleting = chosen.toList() })
                add(ItemAction("Remove from list (keep files)", Icons.Outlined.PlaylistRemove) {
                    chosen.filter { !it.status.isActive }.forEach { app.tasks.delete(it.id) }; selected.clear()
                })
            },
        ) else SearchHeader("Tasks", query, { query = it }, "Search tasks and files",searchActions = { FilterMenuButton(groups,filtersActive);com.naeemhashmi.pdfeditor.ui.components.SettingsHeaderAction() }) { FilterMenuButton(groups, filtersActive);com.naeemhashmi.pdfeditor.ui.components.SettingsHeaderAction() }
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("tasks_content").swipeTabs(TaskFilter.entries,filter,{ selected.clear();filter = it }),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { com.naeemhashmi.pdfeditor.ui.components.CompactTabs(TaskFilter.entries,filter,{ selected.clear();filter = it }) { it.label } }
            if (filtersActive) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOfNotNull(filter.label.takeIf { filter != TaskFilter.ALL }, toolFilter?.let { runCatching { Tool.valueOf(it).title }.getOrNull() })
                            .joinToString(" · ") + " · ${shown.size} task${if (shown.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { filter = TaskFilter.ALL; toolFilter = null }) { Text("Reset") }
                }
            }
            if (shown.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Outlined.TaskAlt, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(if (tasks.isEmpty()) "No tasks yet" else "No tasks match", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
                    Text("Everything you create appears here. Tasks keep running when you leave the app.", style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(shown, key = { it.id }) { task ->
                TaskCard(task, selected = task.id in selected, selecting = selected.isNotEmpty(), actions = actionsFor(task), onOpen = { open(task) }, onToggle = { toggle(task) })
            }
        }
    }

    deleting?.let { list ->
        val files = list.flatMap { it.outputs }
        AlertDialog(
            onDismissRequest = { if (!deletionBusy) deleting = null },
            title = { Text(if (files.isEmpty()) "Delete task data?" else if (files.size == 1) "Delete ${files[0].name}?" else "Delete ${files.size} files?") },
            text = { Text(if (files.isEmpty()) "Stops the selected tasks and deletes recognition results, corrections and private input copies. Your original documents and notes are kept." else "Stops the selected tasks and deletes their saved files, recognition results and private input copies. Original imported documents and notes are kept. This cannot be undone.") },
            confirmButton = {
                TextButton(enabled = !deletionBusy,onClick = {
                    deletionBusy = true
                    scope.launch {
                      try {
                        var failed = 0
                        var reason: String? = null
                        list.forEach { task ->
                            try {
                                app.tasks.stopForDeletion(task.id)
                                val remaining = task.outputs.filterNot {
                                    val removed = app.outputStore.delete(Uri.parse(it.uri))
                                    if (removed) { app.recentFiles.remove(it.uri);com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context).forgetFile(it.uri) }
                                    removed
                                }
                                if (remaining.isEmpty()) {
                                    if (!app.tasks.deleteCompletely(task.id)) failed++
                                } else {
                                    failed++
                                    app.tasks.repo.updateNow(task.id) { it.copy(outputs = remaining) }
                                }
                            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                            catch (failure: Exception) { failed++;reason = failure.message }
                        }
                        selected.clear(); deleting = null
                        snackbar.showSnackbar(if (failed == 0) if (files.isEmpty()) "Task data deleted." else "Files deleted." else "$failed tasks could not be fully deleted. ${reason ?: "Check storage access and retry."}")
                      } finally { deletionBusy = false }
                    }
                }) { Text(if (deletionBusy) "Deleting…" else "Delete",Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !deletionBusy,onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private const val PDF = "application/pdf"

@Composable
private fun TaskCard(task: TaskRecord, selected: Boolean, selecting: Boolean, actions: List<ItemAction>, onOpen: () -> Unit, onToggle: () -> Unit) {
    val tool = task.tool()
    val openLabel = when {
        task.status == TaskStatus.DONE && task.outputs.singleOrNull()?.mimeType == PDF -> "Open PDF"
        task.status == TaskStatus.DONE && task.outputs.size == 1 -> "Open file"
        else -> "Show task"
    }
    SelectableCard(
        selected = selected, selecting = selecting, openLabel = openLabel,
        moreDescription = "More actions for ${task.spec.title}", actions = actions, onOpen = onOpen, onToggle = onToggle,
        leading = {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) { tool?.let { Icon(it.icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) } }
            }
        },
        trailing = { StatusIcon(task.status) },
    ) {
        Text(task.spec.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
        Text(statusText(task), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        if (task.status.isActive) {
            val p = task.progress
            if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
            else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
        }
    }
}

/** One task: live progress while running, then the saved files with Open / Share. */
@Composable
fun TaskDetailScreen(
    app: AppViewModel, taskId: String, onBack: () -> Unit, onOpenPdf: (SavedFile) -> Unit, onRead: (String) -> Unit,
    onAddPages: (SavedFile, AddPagesAction) -> Unit = { _, _ -> },
    onOpenDocument: ((SavedFile) -> Unit)? = null,
) {
    val tasks by app.taskList.collectAsStateWithLifecycle()
    val persistenceError by app.tasks.repo.persistenceError.collectAsStateWithLifecycle()
    val task = tasks.firstOrNull { it.id == taskId }
    val context = LocalContext.current
    ToolScaffold(
        title = task?.spec?.title ?: "Task",
        onBack = onBack,
        bottomBar = {
            task ?: return@ToolScaffold
            ActionBar {
                when {
                    task.status.isActive -> SecondaryButton(if ((task.spec as? ExtractTextSpec)?.ai != null) "Pause AI OCR" else "Cancel task", { app.tasks.cancel(task.id) }, Modifier.fillMaxWidth(), Icons.Outlined.Cancel)
                    task.status == TaskStatus.FAILED || task.status == TaskStatus.CANCELLED ->
                        PrimaryButton(if ((task.spec as? ExtractTextSpec)?.ai != null) "Resume unfinished pages" else "Try again", { app.tasks.retry(task.id) }, icon = Icons.Outlined.Refresh)
                    task.spec is ExtractTextSpec -> PrimaryButton("Read & edit text", { onRead(task.id) }, icon = Icons.AutoMirrored.Outlined.MenuBook)
                    task.outputs.size == 1 && task.outputs[0].mimeType == "application/pdf" -> {
                        var addMenu by remember { mutableStateOf(false) }
                        Box(Modifier.fillMaxWidth()) {
                            SecondaryButton("Add more pages", { addMenu = true }, Modifier.fillMaxWidth(), Icons.Outlined.Add)
                            if (addMenu) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Add pages", onClose = { addMenu = false }) {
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
                        TaskStatus.CANCELLED -> if ((task.spec as? ExtractTextSpec)?.ai != null) "Paused" else "Cancelled"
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
                    persistenceError?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
                    task.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp)) }
                    if ((task.spec as? ExtractTextSpec)?.ai != null) AiTaskPages(app, task, onRead)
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
                                if (output.mimeType == "application/pdf") onOpenPdf(output)
                                else if (com.naeemhashmi.pdfeditor.core.document.DocumentFormat.detect(output.name, output.mimeType) != null && onOpenDocument != null) onOpenDocument(output)
                                else openExternally(context, Uri.parse(output.uri), output.mimeType)
                            }, modifier = Modifier.semantics { contentDescription = "Open ${output.name}" }) { Text("Open") }
                            TextButton(onClick = { shareFiles(context, listOf(Uri.parse(output.uri)), listOf(output.mimeType)) }, modifier = Modifier.semantics { contentDescription = "Share ${output.name}" }) { Text("Share") }
                        }
                    }
                }
            }
            item {
                var confirmDelete by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!task.status.isActive) TextButton(onClick = { app.tasks.delete(task.id); onBack() }) {
                        Icon(Icons.Outlined.PlaylistRemove, null); Text(" Remove from list")
                    }
                    if (task.outputs.isNotEmpty()) TextButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                        Text(if (task.outputs.size == 1) " Delete file from phone" else " Delete files from phone", color = MaterialTheme.colorScheme.error)
                    }
                }
                Text("Remove from list keeps the saved file in Documents.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (confirmDelete) AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text(if (task.outputs.size == 1) "Delete ${task.outputs[0].name}?" else "Delete ${task.outputs.size} files?") },
                    text = { Text("The saved file is removed from your phone. This cannot be undone.") },
                    confirmButton = {
                        TextButton(onClick = {
                            scope.launch { task.outputs.forEach { app.outputStore.delete(Uri.parse(it.uri)) }; app.tasks.delete(task.id); confirmDelete = false; onBack() }
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
                )
            }
        }
    }
}
