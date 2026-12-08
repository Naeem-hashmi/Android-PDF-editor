package com.naeemhashmi.pdfeditor.ui.document

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.text.CopyUnit
import com.naeemhashmi.pdfeditor.core.text.segmentText

/** Normal editing retains Android's native selection; unit editing limits each focus target. */
@Composable
internal fun AccessibleSourceEditor(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
) {
    var unit by remember { mutableStateOf<CopyUnit?>(null) }
    var choose by remember { mutableStateOf(false) }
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
        TextButton(onClick = { choose = true }) { Text("Editing: ${unit?.label ?: "Normal"}") }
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
    if (choose) AlertDialog(
        onDismissRequest = { choose = false },
        title = { Text("Editing mode") },
        text = { Column {
            TextButton(onClick = { unit = null; choose = false }) { Text("Normal") }
            CopyUnit.entries.forEach { mode -> TextButton(onClick = { unit = mode; choose = false }) { Text(mode.label) } }
        } },
        confirmButton = { TextButton(onClick = { choose = false }) { Text("Close") } },
    )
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
