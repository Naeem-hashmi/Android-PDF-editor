package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import com.naeemhashmi.pdfeditor.ui.common.ItemAction
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton
import com.naeemhashmi.pdfeditor.ui.components.SearchHeader
import com.naeemhashmi.pdfeditor.ui.components.SettingsHeaderAction

@Composable
internal fun LibraryHeader(
    title: String,
    query: String,
    change: (String) -> Unit,
    searchLabel: String,
    menu: List<ItemAction>,
    filters: @Composable () -> Unit = {},
) {
    SearchHeader(title, query, change, searchLabel, searchActions = { filters() }) {
        if (menu.size == 1) {
            val item = menu.single()
            MenuIconButton(item.run) { Icon(item.icon, item.label) }
        } else if (menu.isNotEmpty()) LibraryMenu("$title options", menu)
        SettingsHeaderAction()
    }
}

@Composable
internal fun LibraryMenu(label: String, actions: List<ItemAction>) {
    var shown by remember { mutableStateOf(false) }
    MenuIconButton({ shown = true }) { Icon(Icons.Outlined.MoreVert, label) }
    if (shown)
        ActionDialog(label, { shown = false }) {
            actions.forEach { action ->
                val color =
                    if (action.destructive) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface
                DropdownMenuItem(
                    text = { Text(action.label, color = color) },
                    leadingIcon = { Icon(action.icon, null, tint = color) },
                    onClick = {
                        shown = false
                        action.run()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
}

// The overflow button stays independently focusable. TalkBack can also invoke each action
// on the main row, even when a large font pushes its visual summary onto another line.
@Composable
internal fun LibraryRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    primary: ItemAction,
    actions: List<ItemAction>,
    status: String = "",
    progress: Float? = null,
    preview: String = "",
) {
    Card(
        Modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = primary.label,
                        onClick = primary.run,
                    )
                    .semantics(mergeDescendants = true) {
                        customActions =
                            actions
                                .filterNot { it.label == primary.label }
                                .map { action ->
                                    CustomAccessibilityAction(action.label) {
                                        action.run()
                                        true
                                    }
                                }
                    }
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (preview.isNotBlank())
                        Text(
                            preview,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    if (status.isNotEmpty())
                        Text(
                            status,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    if (progress != null)
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                }
            }
            LibraryMenu("More actions for $title", actions)
        }
    }
}

@Composable
internal fun LibraryNotice(
    message: String,
    icon: ImageVector? = null,
    retry: (() -> Unit)? = null,
) {
    if (message.isBlank()) return
    Column(
        Modifier.fillMaxWidth().padding(vertical = if (icon == null) 4.dp else 24.dp).semantics {
            liveRegion = LiveRegionMode.Polite
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null)
            Icon(icon, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            message,
            style =
                if (icon == null) MaterialTheme.typography.bodyMedium
                else MaterialTheme.typography.titleMedium,
        )
        if (retry != null) TextButton(retry) { Text("Retry") }
    }
}

@Composable
internal fun InfoDialog(
    title: String,
    close: () -> Unit,
    action: ItemAction? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        },
        confirmButton = {
            if (action == null) TextButton(close) { Text("Close") }
            else
                Button({
                    close()
                    action.run()
                }) {
                    Icon(action.icon, null)
                    Spacer(Modifier.width(8.dp))
                    Text(action.label)
                }
        },
        dismissButton =
            if (action == null) null
            else {
                { TextButton(close) { Text("Close") } }
            },
    )
}

@Composable
internal fun LibraryPages(offset: Int, count: Int, change: (Int) -> Unit) {
    if (offset == 0 && count < 30) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (offset > 0) TextButton({ change(offset - 30) }) { Text("Previous") }
        if (count == 30) TextButton({ change(offset + 30) }) { Text("Next") }
    }
}
