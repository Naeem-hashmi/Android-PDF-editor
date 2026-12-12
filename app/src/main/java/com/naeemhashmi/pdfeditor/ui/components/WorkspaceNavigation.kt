package com.naeemhashmi.pdfeditor.ui.components

import androidx.compose.runtime.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton

internal val LocalOpenSettings = staticCompositionLocalOf<(String?) -> Unit> { {} }
@Composable
internal fun SettingsHeaderAction() {
    val open = LocalOpenSettings.current
    MenuIconButton(onClick = { open(null) }) { Icon(Icons.Outlined.Settings,"Settings") }
}
