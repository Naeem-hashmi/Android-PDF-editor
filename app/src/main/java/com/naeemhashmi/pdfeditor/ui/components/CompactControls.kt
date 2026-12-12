package com.naeemhashmi.pdfeditor.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> SettingSelect(label: String,selected: T,choices: List<T>,onSelect: (T) -> Unit,enabled: Boolean = true,text: (T) -> String) {
    var expanded by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val origin = com.naeemhashmi.pdfeditor.ui.common.LocalMenuOrigin.current
    ExposedDropdownMenuBox(expanded, { if (enabled) {
        if (!expanded) origin?.value = anchor
        expanded = !expanded
    } },Modifier.fillMaxWidth()) {
        OutlinedTextField(text(selected),{},readOnly = true,singleLine = true,enabled = enabled,
            label = { Text(label) },leadingIcon = { Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon(label),null,tint = MaterialTheme.colorScheme.onSurface) },
            trailingIcon = { Box(Modifier.size(48.dp).onGloballyPositioned { anchor = it.boundsInWindow() },contentAlignment = Alignment.Center) {
                Icon(if (expanded) Icons.Outlined.Close else Icons.Outlined.ArrowDropDown,null)
            } },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable))
        if (expanded) com.naeemhashmi.pdfeditor.ui.common.ActionDialog(label,{ expanded = false }) {
            choices.forEach { value -> DropdownMenuItem(text = { Text(text(value)) },onClick = { onSelect(value); expanded = false },
                leadingIcon = { Icon(if (selected == value) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,null) },
                modifier = Modifier.semantics { role = Role.RadioButton; this.selected = selected == value }) }
            DropdownMenuItem(text = { Text("Close menu") },onClick = { expanded = false },leadingIcon = { Icon(Icons.Outlined.Close,null) })
        }
    }
}

@Composable
internal fun <T> CompactTabs(choices: List<T>,selected: T,onSelect: (T) -> Unit,label: (T) -> String) {
    ScrollableTabRow(choices.indexOf(selected).coerceAtLeast(0),edgePadding = 0.dp,containerColor = MaterialTheme.colorScheme.surface) {
        choices.forEach { value -> Tab(selected == value,onClick = { onSelect(value) },text = { Text(label(value),maxLines = 1,overflow = TextOverflow.Ellipsis) }) }
    }
}

@Composable
internal fun FontStepper(value: Float,onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp),verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.TextFields,null)
        Text("Text size",Modifier.weight(1f).padding(start = 12.dp))
        IconButton(onClick = { onChange((value - 2).coerceAtLeast(12f)) },enabled = value > 12f,modifier = Modifier.semantics { stateDescription = "Text size ${value.toInt()}" }) { Icon(Icons.Outlined.Remove,"Smaller text") }
        Text("${value.toInt()}",Modifier.semantics { contentDescription = "Text size ${value.toInt()}" })
        IconButton(onClick = { onChange((value + 2).coerceAtMost(36f)) },enabled = value < 36f,modifier = Modifier.semantics { stateDescription = "Text size ${value.toInt()}" }) { Icon(Icons.Outlined.Add,"Larger text") }
    }
}

@Composable
internal fun SettingActionRow(label: String,summary: String? = null,expanded: Boolean? = null,recordOrigin: Boolean = false,enabled: Boolean = true,onClick: () -> Unit) {
    var bounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val origin = com.naeemhashmi.pdfeditor.ui.common.LocalMenuOrigin.current
    Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).onGloballyPositioned { bounds = it.boundsInWindow() }
        .semantics { expanded?.let { stateDescription = if (it) "Expanded" else "Collapsed" } }
        .clickable(enabled = enabled,role = Role.Button) { if (recordOrigin) origin?.value = bounds;onClick() }
        .padding(horizontal = 16.dp,vertical = 12.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(com.naeemhashmi.pdfeditor.ui.common.menuIcon(label),null,tint = MaterialTheme.colorScheme.onSurface,modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label,style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it,style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.onSurfaceVariant,maxLines = 1,overflow = TextOverflow.Ellipsis) }
        }
        Icon(if (expanded == true) Icons.Outlined.ExpandLess else if (expanded == false) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight,null)
    }
}

@Composable
internal fun LoadingState(label: String,modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(16.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(24.dp),strokeWidth = 2.dp)
        Text(label,style = MaterialTheme.typography.bodyMedium,modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}
