package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*

internal fun menuIcon(label: String): ImageVector = when {
    label.contains("provider",true) || label.contains("model",true) -> Icons.Outlined.Cloud
    label.contains("storage",true) || label.contains("folder",true) -> Icons.Outlined.Folder
    label.contains("notification",true) -> Icons.Outlined.Notifications
    label.contains("theme",true) || label.contains("appearance",true) -> Icons.Outlined.DarkMode
    label.contains("update",true) -> Icons.Outlined.SystemUpdate
    label.contains("scan",true) -> Icons.Outlined.DocumentScanner
    label.contains("edit",true) -> Icons.Outlined.Edit
    label.contains("copy",true) -> Icons.Outlined.ContentCopy
    label.contains("share",true) -> Icons.Outlined.Share
    label.contains("save",true) || label.contains("export",true) -> Icons.Outlined.SaveAlt
    label.contains("print",true) -> Icons.Outlined.Print
    label.contains("web",true) || label.contains("JavaScript",true) -> Icons.Outlined.Language
    label.contains("read",true) || label.contains("text view",true) -> Icons.AutoMirrored.Outlined.MenuBook
    label.contains("search",true) || label.contains("find",true) -> Icons.Outlined.Search
    label.contains("pause",true) -> Icons.Outlined.Pause
    label.contains("retry",true) || label.contains("resume",true) || label.contains("refresh",true) -> Icons.Outlined.Refresh
    label.contains("page",true) || label.contains("section",true) -> Icons.Outlined.Layers
    label.contains("delete",true) || label.contains("clear",true) -> Icons.Outlined.DeleteOutline
    label.contains("tool",true) -> Icons.Outlined.Build
    label.contains("OCR",true) || label.contains("recogn",true) -> Icons.Outlined.DocumentScanner
    label.contains("rename",true) -> Icons.Outlined.DriveFileRenameOutline
    label.contains("document",true) || label.contains("(.txt)") || label.contains("(.docx)") || label.contains("(.md)") -> Icons.Outlined.Description
    label in setOf("Characters","Words","Lines","Paragraphs") -> Icons.Outlined.TextFields
    else -> Icons.Outlined.Tune
}

@Composable
internal fun MenuAction(label: String,onClick: () -> Unit,modifier: Modifier = Modifier,enabled: Boolean = true,icon: ImageVector = menuIcon(label)) {
    DropdownMenuItem(text = { Text(label) },onClick = onClick,modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),enabled = enabled,
        leadingIcon = { Icon(icon,null) })
}

@Composable
internal fun MenuSwitch(label: String,checked: Boolean,onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) },onClick = onClick,leadingIcon = { Icon(if (label.contains("Read",true)) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.ViewCarousel,null) },
        trailingIcon = { Switch(checked,null) },modifier = Modifier.fillMaxWidth().semantics {
            role = androidx.compose.ui.semantics.Role.Switch
            toggleableState = if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off
        })
}
