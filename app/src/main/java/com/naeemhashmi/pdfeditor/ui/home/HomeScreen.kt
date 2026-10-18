package com.naeemhashmi.pdfeditor.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.tasks.TaskRecord
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.ToolCategory

/** Container / content colour pair per category, readable in both themes. */
@Composable
private fun categoryColors(category: ToolCategory): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when (category) {
        ToolCategory.ORGANIZE -> primaryContainer to onPrimaryContainer
        ToolCategory.OPTIMIZE -> tertiaryContainer to onTertiaryContainer
        ToolCategory.CONVERT_TO -> secondaryContainer to onSecondaryContainer
        ToolCategory.CONVERT_FROM -> tertiaryContainer to onTertiaryContainer
        ToolCategory.EDIT -> primaryContainer to onPrimaryContainer
        ToolCategory.SECURITY -> secondaryContainer to onSecondaryContainer
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(recentTasks: List<TaskRecord>, onOpenTool: (Tool) -> Unit, onOpenTask: (String) -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var query by rememberSaveable { mutableStateOf("") }
    val tools = Tool.entries.filter { query.isBlank() || it.title.contains(query, true) || it.description.contains(query, true) }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = { LargeTopAppBar(title = { Text("Kaghaz", Modifier.semantics { heading() }) }, scrollBehavior = scroll) },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Everything happens on your phone. No internet, no uploads.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedTextField(
                        query, { query = it }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        label = { Text("Search ${Tool.entries.size} tools") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            val active = recentTasks.filter { it.status.isActive }.take(3)
            if (query.isBlank() && active.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text("Running now", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) }
                active.forEach { task ->
                    item(span = { GridItemSpan(maxLineSpan) }, key = "task-${task.id}") {
                        Card(onClick = { onOpenTask(task.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                            Column(Modifier.padding(16.dp)) {
                                Text(task.spec.title, style = MaterialTheme.typography.titleSmall)
                                Text(task.message, style = MaterialTheme.typography.bodySmall)
                                val p = task.progress
                                if (p != null) LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                                else LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
            ToolCategory.entries.forEach { category ->
                val inCategory = tools.filter { it.category == category }
                if (inCategory.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "header-${category.name}") {
                        Text(category.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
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
        modifier = Modifier.fillMaxWidth().heightIn(min = 156.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(shape = RoundedCornerShape(14.dp), color = container, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(tool.icon, contentDescription = null, tint = content) }
            }
            Text(tool.title, style = MaterialTheme.typography.titleMedium)
            Text(tool.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
