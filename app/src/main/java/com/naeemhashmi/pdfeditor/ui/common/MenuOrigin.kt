package com.naeemhashmi.pdfeditor.ui.common

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonColors

internal val LocalMenuOrigin = staticCompositionLocalOf<MutableState<Rect?>?> { null }

/** Records the actual activating control so the menu's dismiss affordance replaces it. */
@Composable
internal fun MenuIconButton(onClick: () -> Unit,modifier: Modifier = Modifier,enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onSurface),content: @Composable () -> Unit) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val origin = LocalMenuOrigin.current
    androidx.compose.material3.IconButton(onClick = { origin?.value = bounds; onClick() },modifier = modifier.onGloballyPositioned { bounds = it.boundsInWindow() },enabled = enabled,colors = colors,content = content)
}

@Composable
internal fun MenuTextButton(onClick: () -> Unit,modifier: Modifier = Modifier,enabled: Boolean = true,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    val origin = LocalMenuOrigin.current
    androidx.compose.material3.TextButton(onClick = { origin?.value = bounds; onClick() },modifier = modifier.onGloballyPositioned { bounds = it.boundsInWindow() },enabled = enabled,content = content)
}
