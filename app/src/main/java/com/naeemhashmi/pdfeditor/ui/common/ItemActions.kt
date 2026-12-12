package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/** Something that can be done to a file or task: in its ⋮ menu, its TalkBack actions, or the selection bar. */
data class ItemAction(val label: String, val icon: ImageVector, val destructive: Boolean = false, val run: () -> Unit)

/**
 * A list row that opens on tap and selects on long-press. While anything is selected, a tap
 * toggles selection. Every action in its ⋮ menu is also a TalkBack action on the row, so screen
 * reader users can open with, share, rename or delete without hunting for the menu.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SelectableCard(
    selected: Boolean,
    selecting: Boolean,
    openLabel: String,
    moreDescription: String,
    actions: List<ItemAction>,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    leading: @Composable () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val selectLabel = if (selected) "Deselect" else "Select"
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                .combinedClickable(
                    onClickLabel = if (selecting) selectLabel else openLabel,
                    onClick = { if (selecting) onToggle() else onOpen() },
                    onLongClickLabel = selectLabel,
                    onLongClick = onToggle,
                )
                .semantics(mergeDescendants = true) {
                    if (selecting) stateDescription = if (selected) "Selected" else "Not selected"
                    customActions = actions.map { a -> CustomAccessibilityAction(a.label) { a.run(); true } } +
                        CustomAccessibilityAction(selectLabel) { onToggle(); true }
                }
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selecting) Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.padding(end = 8.dp))
            leading()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), content = content)
            trailing()
            if (!selecting) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, moreDescription) }
                if (menu) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Actions", onClose = { menu = false }) {
                    actions.forEach { a ->
                        DropdownMenuItem(
                            text = { Text(a.label, color = if (a.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(a.icon, null, tint = if (a.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = { menu = false; a.run() },
                        )
                    }
                    DropdownMenuItem(text = { Text("Select") }, leadingIcon = { Icon(Icons.Outlined.SelectAll, null) }, onClick = { menu = false; onToggle() })
                }
            }
        }
    }
}

/**
 * Header while items are selected: cancel, how many, select all, and the actions for all of
 * them (the first [visible] as icons, the rest under ⋮).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionHeader(count: Int, total: Int, onClear: () -> Unit, onSelectAll: () -> Unit, actions: List<ItemAction>, visible: Int = 2) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        navigationIcon = { IconButton(onClick = onClear) { Icon(Icons.Outlined.Close, "Cancel selection") } },
        title = {
            Text("$count selected", modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite })
        },
        actions = {
            if (count < total) IconButton(onClick = onSelectAll) { Icon(Icons.Outlined.SelectAll, "Select all $total") }
            actions.take(visible).forEach { a -> IconButton(onClick = a.run) { Icon(a.icon, a.label) } }
            val rest = actions.drop(visible)
            if (rest.isNotEmpty()) Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More actions for selected") }
                if (menu) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Actions", onClose = { menu = false }) {
                    rest.forEach { a ->
                        DropdownMenuItem(
                            text = { Text(a.label, color = if (a.destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
                            leadingIcon = { Icon(a.icon, null) },
                            onClick = { menu = false; a.run() },
                        )
                    }
                }
            }
        },
    )
}
