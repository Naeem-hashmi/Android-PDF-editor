package com.naeemhashmi.pdfeditor.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.IconButton
import com.naeemhashmi.pdfeditor.ui.document.DocumentFile
import com.naeemhashmi.pdfeditor.ui.document.pickedDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.ui.components.SearchHeader
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.ToolCategory
import com.naeemhashmi.pdfeditor.ui.shortDescription

/** Container / content colour pair per category, readable in both themes. */
@Composable
private fun categoryColors(category: ToolCategory): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when (category) {
        ToolCategory.ORGANIZE, ToolCategory.EDIT -> primaryContainer to onPrimaryContainer
        ToolCategory.OPTIMIZE, ToolCategory.CONVERT_FROM -> tertiaryContainer to onTertiaryContainer
        ToolCategory.CONVERT_TO, ToolCategory.SECURITY -> secondaryContainer to onSecondaryContainer
    }
}

/**
 * The Tools tab: compact header (search opens inside it), a short greeting, and three tools per
 * row so most of them fit on screen at once.
 */
@Composable
internal fun HomeScreen(recentTasks: List<TaskRecord>, onOpenTool: (Tool) -> Unit, onOpenTask: (String) -> Unit, onOpenDocument: (DocumentFile) -> Unit = {}) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onOpenDocument(pickedDocument(context, it)) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val tools = com.naeemhashmi.pdfeditor.ui.discoverableTools.filter { query.isBlank() || it.title.contains(query, true) || it.description.contains(query, true) }

    Scaffold(
        topBar = {
            SearchHeader("Pagewell", query, { query = it }, "Search tools",searchActions = { com.naeemhashmi.pdfeditor.ui.components.SettingsHeaderAction() }) {
                IconButton(onClick = { picker.launch(arrayOf("*/*")) }) { Icon(Icons.Outlined.FolderOpen, "Open file") }
                com.naeemhashmi.pdfeditor.ui.components.SettingsHeaderAction()
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f,1.6f)),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val active = recentTasks.filter { it.status.isActive }.take(2)
            if (query.isBlank()) active.forEach { task ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "task-${task.id}") {
                    Card(onClick = { onOpenTask(task.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text("${task.spec.title} · ${task.message}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val p = task.progress
                            if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                            else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                        }
                    }
                }
            }
            ToolCategory.entries.forEach { category ->
                val inCategory = tools.filter { it.category == category }
                if (inCategory.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header-${category.name}") {
                        Text(
                            category.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp).semantics { heading() },
                        )
                    }
                    items(inCategory, key = { it.name }) { tool -> ToolCard(tool) { onOpenTool(tool) } }
                }
            }
            if (tools.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("No tools match \"$query\"", Modifier.padding(16.dp)) }
        }
    }
}

@Composable
private fun ToolCard(tool: Tool, onClick: () -> Unit) {
    val (container, content) = categoryColors(tool.category)
    Card(
        onClick = onClick,
        // TalkBack reads the full description; the card shows a short one.
        modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp).semantics { contentDescription = "${tool.title}. ${tool.description}" },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = container, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(tool.icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp)) }
            }
            Text(
                tool.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                tool.shortDescription, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
