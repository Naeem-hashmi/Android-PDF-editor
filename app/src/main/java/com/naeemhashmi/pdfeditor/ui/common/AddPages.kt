package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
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
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().semantics { isTraversalGroup = true }, contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxSize()
                    .semantics { contentDescription = "Outside menu. Double tap to close"; traversalIndex = 1f }
                    .clickable(role = Role.Button, onClickLabel = "Close menu", onClick = onClose),
            )
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth().padding(24.dp)
                    .semantics { paneTitle = title; traversalIndex = 0f }
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() }
                    TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) { Text("Close") }
                }
            }
        }
    }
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
