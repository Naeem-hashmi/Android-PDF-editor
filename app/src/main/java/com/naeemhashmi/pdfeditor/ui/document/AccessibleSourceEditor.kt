package com.naeemhashmi.pdfeditor.ui.document

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import com.naeemhashmi.pdfeditor.core.text.CopyUnit
import com.naeemhashmi.pdfeditor.core.text.segmentText

internal class EditorModeState(initial: CopyUnit? = null) {
    var unit by mutableStateOf<CopyUnit?>(initial)
    var choose by mutableStateOf(false)
}

@Composable
internal fun EditorModePicker(state: EditorModeState) {
    IconButton(onClick = { state.choose = true }, modifier = Modifier.semantics {
        contentDescription = "Editing mode"
        stateDescription = state.unit?.label ?: "Normal"
    }) { Icon(Icons.Outlined.Tune,null) }
    if (state.choose) com.naeemhashmi.pdfeditor.ui.common.ActionDialog("Editing mode", { state.choose = false }) {
        TextButton(onClick = { state.unit = null; state.choose = false },modifier = Modifier.semantics { selected = state.unit == null }) { Text("Normal") }
        CopyUnit.entries.forEach { mode -> TextButton(onClick = { state.unit = mode; state.choose = false },modifier = Modifier.semantics { selected = state.unit == mode }) { Text(mode.label) } }
    }
}

/** Normal editing retains Android's native selection; unit editing limits each focus target. */
@Composable
internal fun AccessibleSourceEditor(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
    mode: EditorModeState? = null,
    showModePicker: Boolean = true,
) {
    val editingMode = mode ?: remember { EditorModeState() }
    val unit = editingMode.unit
    var selected by remember(unit) { mutableStateOf<Int?>(null) }
    var draft by remember { mutableStateOf("") }
    val source = value
    val segments by produceState<com.naeemhashmi.pdfeditor.core.text.TextSegments?>(null, value, unit) {
        this.value = null
        this.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            unit?.let { segmentText(source, it) }
        }
    }
    Column(modifier) {
        if (showModePicker) EditorModePicker(editingMode)
        if (unit == null) OutlinedTextField(value, onValueChange, Modifier.fillMaxWidth().weight(1f), label = label, textStyle = textStyle)
        else if (segments == null) CircularProgressIndicator()
        else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(segments?.size ?: 0) { index ->
                TextButton(onClick = { draft = segments!!.part(index); selected = index }, modifier = Modifier.fillMaxWidth()) {
                    Text("${index + 1}. ${segments!!.part(index)}", Modifier.fillMaxWidth(), style = textStyle)
                }
            }
        }
    }
    selected?.let { index ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("Edit ${unit?.label?.lowercase()} ${index + 1}") },
            text = { OutlinedTextField(draft, { draft = it }, label = { Text("Text") }, modifier = Modifier.heightIn(max = 320.dp)) },
            confirmButton = { TextButton(onClick = { onValueChange(segments!!.replace(index, draft)); selected = null }) { Text("Apply") } },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Cancel") } },
        )
    }
}
