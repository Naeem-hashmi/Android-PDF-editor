package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector

/** Ways to add pages to a PDF, offered wherever a PDF is open. */
enum class AddPagesAction(val label: String, val icon: ImageVector) {
    SCAN("Scan pages", Icons.Outlined.DocumentScanner),
    PHOTOS("Photos as pages", Icons.Outlined.AddPhotoAlternate),
    PDF("Pages from another PDF", Icons.Outlined.PictureAsPdf),
    BLANK("Blank page", Icons.AutoMirrored.Outlined.NoteAdd),
}

/** The "add pages" choices as menu items. */
@Composable
fun AddPagesMenuItems(actions: List<AddPagesAction> = AddPagesAction.entries, onPick: (AddPagesAction) -> Unit) {
    actions.forEach { action ->
        DropdownMenuItem(text = { Text(action.label) }, leadingIcon = { Icon(action.icon, null) }, onClick = { onPick(action) })
    }
}

@Composable
internal fun ActionDialog(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title, Modifier.semantics { heading() }) },
        text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) { content() } },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
    )
}

@Composable
internal fun AddPagesButton(onPick: (AddPagesAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FloatingActionButton(
        onClick = { open = true },
        shape = CircleShape,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) { Icon(Icons.Outlined.Add, "Add pages") }
    if (open) ActionDialog("Add pages", onClose = { open = false }) {
        AddPagesMenuItems { action ->
            open = false
            onPick(action)
        }
    }
}
