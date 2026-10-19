package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
