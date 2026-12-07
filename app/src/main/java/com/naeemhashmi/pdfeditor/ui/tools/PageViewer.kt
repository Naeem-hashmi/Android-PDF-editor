@file:Suppress("DEPRECATION") // Rotate icons must not mirror in RTL: rotation direction is absolute.

package com.naeemhashmi.pdfeditor.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RotateLeft
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import android.view.SoundEffectConstants
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.ui.semantics.stateDescription
import com.naeemhashmi.pdfeditor.ui.common.pageInversionMatrix
import com.naeemhashmi.pdfeditor.ui.reader.ReaderPageNavigation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import kotlinx.coroutines.launch

/** What the page viewer may change. */
data class PageViewerFeatures(
    /** Delete and duplicate pages. */
    val structure: Boolean = true,
    /** Per-page filters and cropping. */
    val filters: Boolean = true,
)

private val Accent = Color(0xFFFF8A80)

/**
 * Full-screen page viewer and editor. Swipe or use Previous / Next; pinch or double-tap to zoom.
 * Each page can get its own filter (the suggested one is marked), be rotated, cropped, retaken,
 * duplicated, deleted or selected.
 */
@Composable
fun PageViewer(
    vm: ToolViewModel,
    startIndex: Int,
    onDismiss: () -> Unit,
    features: PageViewerFeatures = PageViewerFeatures(),
    showFiltersAtStart: Boolean = false,
    onRetake: ((PageItem) -> Unit)? = null,
) {
    if (vm.pages.isEmpty()) { onDismiss(); return }
    val announce = rememberAnnouncer()
    val scope = rememberCoroutineScope()
    var showFilters by remember { mutableStateOf(showFiltersAtStart && features.filters) }
    var inverted by rememberSaveable { mutableStateOf(false) }
    var cropping by remember { mutableStateOf<PageItem?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val announcePage = rememberAnnouncer()
        val pageView = LocalView.current
        val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, vm.pages.lastIndex)) { vm.pages.size }
        LaunchedEffect(pager) {
            var previous = pager.currentPage
            snapshotFlow { pager.settledPage }.distinctUntilChanged().collect { current ->
                if (current != previous) {
                    pageView.playSoundEffect(if (current > previous) SoundEffectConstants.NAVIGATION_RIGHT else SoundEffectConstants.NAVIGATION_LEFT)
                    announcePage("Page ${current + 1} of ${vm.pages.size}")
                    previous = current
                }
            }
        }
        LaunchedEffect(vm.pages.size) { if (vm.pages.isEmpty()) onDismiss() }
        val index = pager.currentPage.coerceIn(0, (vm.pages.size - 1).coerceAtLeast(0))
        val page = vm.pages.getOrNull(index) ?: return@Dialog
        Surface(color = Color(0xFF111111), modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    // Top: close, position, select.
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Close page view") }
                        Text(
                            "Page view",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite },
                        )
                        IconButton(
                            onClick = { inverted = !inverted },
                            modifier = Modifier.semantics { stateDescription = if (inverted) "On" else "Off" },
                        ) { Icon(Icons.Outlined.Contrast, "Invert page colors") }
                        Row(
                            Modifier.toggleable(value = page.selected, role = Role.Checkbox) { vm.toggle(page.id) }.padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = page.selected, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Accent, uncheckedColor = Color.White, checkmarkColor = Color.Black))
                            Text("Select", modifier = Modifier.padding(start = 6.dp))
                        }
                    }

                    HorizontalPager(pager, modifier = Modifier.weight(1f).fillMaxWidth(), key = { vm.pages.getOrNull(it)?.id ?: it }) { i ->
                        vm.pages.getOrNull(i)?.let { ZoomablePage(vm, it, describePage(vm, i), inverted) }
                    }

                    if (showFilters && features.filters) FilterStrip(vm, page) { filter ->
                        vm.setFilter(filter, page.id)
                        announce("${filter.label} for page ${index + 1}")
                    }

                    Surface(color = MaterialTheme.colorScheme.surface) {
                        ReaderPageNavigation(index, vm.pages.size) { target ->
                            scope.launch { pager.animateScrollToPage(target) }
                        }
                    }

                    // Page tools.
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        if (features.filters) ViewerAction(Icons.Outlined.AutoFixHigh, if (showFilters) "Hide filters" else "Filter", "Filter: ${page.filter.label}", highlighted = showFilters) { showFilters = !showFilters }
                        ViewerAction(Icons.Outlined.RotateLeft, "Left", "Rotate page left") { vm.rotate(-90, page.id); announce("Rotated left") }
                        ViewerAction(Icons.Outlined.RotateRight, "Right", "Rotate page right") { vm.rotate(90, page.id); announce("Rotated right") }
                        if (features.filters && page.isImage) ViewerAction(Icons.Outlined.Crop, "Crop", "Crop and straighten page") { cropping = page }
                        if (onRetake != null && page.isImage) ViewerAction(Icons.Outlined.CameraAlt, "Retake", "Retake this page with the camera") { onRetake(page) }
                        if (features.structure) ViewerAction(Icons.Outlined.ContentCopy, "Copy", "Duplicate page") { vm.duplicatePages(page.id); announce("Page duplicated") }
                        if (features.structure && vm.pages.size > 1) ViewerAction(Icons.Outlined.Delete, "Delete", "Delete page") {
                            vm.deletePages(page.id)
                            announce("Page deleted. ${vm.pages.size} left")
                        }
                    }
                }
            }
        }
    }

    cropping?.let { p ->
        val file = p.image ?: return@let
        CropDialog(file, p.corners, onDismiss = { cropping = null }) { corners ->
            vm.setCorners(p.id, corners)
            cropping = null
        }
    }
}

fun describePage(vm: ToolViewModel, index: Int): String {
    val item = vm.pages[index]
    return buildString {
        append("Page ${index + 1} of ${vm.pages.size}")
        when {
            item.isBlank -> append(", blank page")
            item.isImage -> append(", photo")
            vm.pdfs.size > 1 -> append(", from ${vm.pdfs.getOrNull(item.source)?.picked?.displayName ?: "another file"} page ${item.pageIndex + 1}")
            item.pageIndex != index -> append(", originally page ${item.pageIndex + 1}")
        }
        if (item.filter != ImageFilter.ORIGINAL) append(", ${item.filter.label}")
        if (item.rotation != 0) append(", rotated ${item.rotation} degrees")
    }
}

@Composable
private fun FilterStrip(vm: ToolViewModel, page: PageItem, onPick: (ImageFilter) -> Unit) {
    val listState = rememberLazyListState()
    // Keep the page's current filter in view when moving between pages.
    LaunchedEffect(page.id) { listState.animateScrollToItem((page.filter.ordinal - 1).coerceAtLeast(0)) }
    Column(Modifier.fillMaxWidth().background(Color(0xFF1E1E1E)).padding(top = 8.dp)) {
        LazyRow(
            Modifier.fillMaxWidth().selectableGroup(),
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
        ) {
            items(ImageFilter.entries, key = { it.name }) { filter ->
                val selected = page.filter == filter
                val recommended = page.recommended == filter
                Column(
                    Modifier.width(92.dp)
                        .selectable(selected = selected, role = Role.RadioButton) { onPick(filter) }
                        .semantics(mergeDescendants = true) {
                            contentDescription = filter.label + (if (recommended) ", recommended" else "") + ". " + filter.description
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(80.dp, 100.dp).border(if (selected) 3.dp else 1.dp, if (selected) Accent else Color.Gray, RoundedCornerShape(8.dp)).padding(3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PageThumbnail(vm, page, Modifier.fillMaxSize(), filter = filter, maxSide = 240)
                    }
                    Text(filter.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                    Text(if (recommended) "Recommended" else "", style = MaterialTheme.typography.labelSmall, color = Accent, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(page.filter.description, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f).padding(start = 4.dp))
            TextButton(onClick = { vm.setFilterForAllPages(page.filter) }) { Text("Use for all pages", color = Accent) }
        }
    }
}

@Composable
private fun ViewerAction(icon: ImageVector, label: String, description: String, highlighted: Boolean = false, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 56.dp).semantics { contentDescription = description },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = if (highlighted) Accent else Color.White)
            Text(label, color = if (highlighted) Accent else Color.White, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun ZoomablePage(vm: ToolViewModel, page: PageItem, description: String, inverted: Boolean) {
    val image = if (page.isBlank) null else rememberPageImage(vm, page, 1800, progressive = true)
    val bitmap: Bitmap? = image?.bitmap
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    Box(
        Modifier.fillMaxSize()
            .semantics { contentDescription = description }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f }) }
            .transformable(state, canPan = { scale > 1f }),
        contentAlignment = Alignment.Center,
    ) {
        when {
            page.isBlank -> Box(Modifier.fillMaxSize(0.8f).aspectRatio(0.707f).graphicsLayer { rotationZ = page.rotation.toFloat() }.background(if (inverted) Color.Black else Color.White))
            bitmap == null -> CircularProgressIndicator(color = Color.White)
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Image(
                    bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit,
                    colorFilter = if (inverted) ColorFilter.colorMatrix(ColorMatrix(pageInversionMatrix())) else null,
                    modifier = Modifier.fillMaxSize().padding(8.dp).graphicsLayer {
                        scaleX = scale; scaleY = scale
                        translationX = offset.x; translationY = offset.y
                        rotationZ = page.rotation.toFloat()
                    },
                )
                FilterProgressOverlay(image, page.filter)
            }
        }
    }
}

/**
 * While a new filter is prepared: the previous picture is dimmed under a card naming the filter
 * being applied; once the fast preview of the new filter shows, only a small "Sharpening" pill
 * stays until the full-quality picture is ready. Both are announced to TalkBack.
 */
@Composable
private fun FilterProgressOverlay(image: PageImage?, filter: ImageFilter) {
    image ?: return
    AnimatedVisibility(visible = image.stale, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(16.dp), color = Color(0xEE1E1E1E)) {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 14.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                    Text("Applying ${filter.label}…", color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 14.dp))
                }
            }
        }
    }
    AnimatedVisibility(visible = image.quick, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopCenter) {
            Surface(shape = RoundedCornerShape(50), color = Color(0xCC1E1E1E)) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    Text("Sharpening…", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}
