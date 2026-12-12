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
    label.contains("export as audio",true) -> Icons.Outlined.AudioFile
    label.contains("read aloud",true) || label.contains("text and audio",true) -> Icons.Outlined.Headphones
    label.contains("speech engine",true) || label.contains("speech settings",true) -> Icons.Outlined.RecordVoiceOver
    label.contains("voice",true) -> Icons.Outlined.GraphicEq
    label.contains("speech speed",true) -> Icons.Outlined.Speed
    label.contains("note",true) -> Icons.Outlined.StickyNote2
    label.contains("usage",true) -> Icons.Outlined.DataUsage
    label.contains("diagnostic",true) || label.contains("logs",true) -> Icons.Outlined.BugReport
    label.contains("API key",true) -> Icons.Outlined.Key
    label.contains("provider",true) -> Icons.Outlined.Cloud
    label.contains("model",true) -> Icons.Outlined.Memory
    label.contains("recogn",true) || label.contains("OCR",true) -> Icons.Outlined.TextSnippet
    label.contains("General",true) -> Icons.Outlined.Settings
    label.contains("language",true) -> Icons.Outlined.Translate
    label.contains("resolution",true) || label.contains("quality",true) -> Icons.Outlined.HighQuality
    label.contains("usage",true) -> Icons.Outlined.DataUsage
    label.contains("test",true) -> Icons.Outlined.Science
    label.contains("batch",true) || label.contains("request",true) -> Icons.Outlined.Collections
    label.contains("preview",true) -> Icons.Outlined.Visibility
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
    label.contains("OCR",true) || label.contains("recogn",true) -> Icons.Outlined.TextSnippet
    label.contains("rename",true) -> Icons.Outlined.DriveFileRenameOutline
    label.contains("document",true) || label.contains("(.txt)") || label.contains("(.docx)") || label.contains("(.md)") -> Icons.Outlined.Description
    label == "Characters" -> Icons.Outlined.TextFields
    label == "Words" -> Icons.Outlined.SpaceBar
    label == "Lines" -> Icons.Outlined.ViewHeadline
    label == "Paragraphs" -> Icons.Outlined.FormatAlignLeft
    else -> Icons.Outlined.Tune
}

@Composable
internal fun MenuAction(label: String,onClick: () -> Unit,modifier: Modifier = Modifier,enabled: Boolean = true,icon: ImageVector = menuIcon(label)) {
    DropdownMenuItem(text = { Text(label) },onClick = onClick,modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),enabled = enabled,
        leadingIcon = { Icon(icon,null,tint = MaterialTheme.colorScheme.onSurface) })
}

@Composable
internal fun MenuSwitch(label: String,checked: Boolean,onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(label) },onClick = onClick,leadingIcon = { Icon(if (label.contains("Invert",true)) Icons.Outlined.Contrast else if (label.contains("Read",true)) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.ViewCarousel,null) },
        trailingIcon = { Switch(checked,null) },modifier = Modifier.fillMaxWidth().semantics {
            role = androidx.compose.ui.semantics.Role.Switch
            toggleableState = if (checked) androidx.compose.ui.state.ToggleableState.On else androidx.compose.ui.state.ToggleableState.Off
        })
}
