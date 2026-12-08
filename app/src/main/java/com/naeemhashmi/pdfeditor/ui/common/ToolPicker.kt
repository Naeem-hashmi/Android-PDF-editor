package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.naeemhashmi.pdfeditor.ui.Tool

/** "Use a tool on this file": a simple list of the tools that accept it. */
@Composable
fun ToolPickerDialog(title: String, tools: List<Tool>, onDismiss: () -> Unit, onPick: (Tool) -> Unit) {
    ActionDialog(title, onClose = onDismiss) {
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(tools.filter { it != Tool.OCR_PDF }) { tool ->
                ListItem(
                    headlineContent = { Text(tool.title) },
                    supportingContent = { Text(tool.description) },
                    leadingContent = { Icon(tool.icon, null) },
                    modifier = Modifier.clickable { onPick(tool) },
                )
            }
        }
    }
}
