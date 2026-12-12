package com.naeemhashmi.pdfeditor.ui.common

import com.naeemhashmi.pdfeditor.ui.common.MenuIconButton as IconButton
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.outlined.Close
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import com.naeemhashmi.pdfeditor.ui.common.MenuTextButton as TextButton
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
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

/** Focusable menu window: compact visual panel, modal accessibility and explicit dismissal. */
@Composable
internal fun ActionDialog(title: String, onClose: () -> Unit, anchorToTrigger: Boolean = true, content: @Composable () -> Unit) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val height = configuration.screenHeightDp.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val originState = LocalMenuOrigin.current
    val origin = remember { if (anchorToTrigger) originState?.value else null }
    SideEffect { if (originState?.value == origin) originState?.value = null }
    val topInset = WindowInsets.safeDrawing.getTop(density)
    val anchorTop = with(density) { ((origin?.top ?: 0f) - topInset).coerceAtLeast(0f).toDp() }
    val anchorBottom = with(density) { ((origin?.bottom ?: 0f) - topInset).coerceAtLeast(0f).toDp() }
    val above = origin != null && anchorTop > height / 2
    val endPadding = with(density) { (configuration.screenWidthDp.dp.toPx() - (origin?.right ?: configuration.screenWidthDp.dp.toPx())).coerceAtLeast(0f).toDp() }
    val menuSpace = if (origin == null) height - 100.dp else if (above) anchorTop - 8.dp else height - anchorBottom - 32.dp
    androidx.compose.ui.window.Popup(
        popupPositionProvider = remember { object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect,windowSize: androidx.compose.ui.unit.IntSize,layoutDirection: androidx.compose.ui.unit.LayoutDirection,popupContentSize: androidx.compose.ui.unit.IntSize) = androidx.compose.ui.unit.IntOffset.Zero
        } }, onDismissRequest = onClose,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true,clippingEnabled = false),
    ) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding().semantics { isTraversalGroup = true }) {
            Box(Modifier.fillMaxSize().semantics {
                contentDescription = "Outside menu. Double tap to close"; traversalIndex = 1f
            }.clickable(role = Role.Button,onClickLabel = "Close menu",onClick = onClose))
            androidx.compose.material3.IconButton(onClick = onClose,modifier = (if (origin == null) Modifier.align(Alignment.TopEnd).padding(end = 4.dp) else Modifier.offset { androidx.compose.ui.unit.IntOffset((origin.center.x - with(density) { 24.dp.toPx() }).toInt(),(origin.center.y - with(density) { 24.dp.toPx() } - topInset).toInt().coerceAtLeast(0)) }).size(48.dp).background(MaterialTheme.colorScheme.surface,CircleShape).semantics { traversalIndex = -1f }) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Close,"Close menu",tint = MaterialTheme.colorScheme.onSurface)
            }
            Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                tonalElevation = 3.dp,shadowElevation = 6.dp,
                modifier = Modifier.align(if (above) Alignment.BottomEnd else Alignment.TopEnd).padding(top = if (above) 0.dp else if (origin == null) 52.dp else anchorBottom,bottom = if (above) height - anchorTop else 0.dp,end = endPadding.coerceAtLeast(8.dp),start = 8.dp)
                    .widthIn(max = 320.dp).fillMaxWidth(0.88f).heightIn(max = menuSpace.coerceAtLeast(120.dp))
                    .semantics { paneTitle = title; traversalIndex = 0f }
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(title,Modifier.padding(horizontal = 16.dp,vertical = 8.dp).semantics { heading() },style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.weight(1f,fill = false).verticalScroll(rememberScrollState())) { content() }
                }
            }
        }
    }
}

@Composable
internal fun AddPagesButton(onPick: (AddPagesAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val origin = LocalMenuOrigin.current
    FloatingActionButton(
        onClick = { origin?.value = bounds; open = true },
        modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow() },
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
