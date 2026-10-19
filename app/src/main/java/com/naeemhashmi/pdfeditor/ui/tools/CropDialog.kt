package com.naeemhashmi.pdfeditor.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.naeemhashmi.pdfeditor.core.image.Corners
import com.naeemhashmi.pdfeditor.core.image.DocumentDetector
import com.naeemhashmi.pdfeditor.core.pdf.ImageDecoder
import com.naeemhashmi.pdfeditor.ui.components.rememberAnnouncer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.roundToInt

private val CORNER_NAMES = listOf("Top-left corner", "Top-right corner", "Bottom-right corner", "Bottom-left corner")

/**
 * Adjusts the page outline in a photo. Drag the round handles, or with TalkBack focus a corner
 * and use its actions to move it. [onDone] gets the corners (null = the whole photo).
 */
@Composable
fun CropDialog(file: File, corners: List<Float>?, onDismiss: () -> Unit, onDone: (List<Float>?) -> Unit) {
    val photo by produceState<Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { runCatching { ImageDecoder.decode(file, 1600) }.getOrNull() }
    }
    val points = remember { mutableStateListOf<Float>().apply { addAll(corners?.takeIf { Corners.valid(it) } ?: Corners.FULL) } }
    val scope = rememberCoroutineScope()
    val announce = rememberAnnouncer()
    var detecting by remember { mutableStateOf(false) }

    fun move(corner: Int, dx: Float, dy: Float) {
        points[corner * 2] = (points[corner * 2] + dx).coerceIn(0f, 1f)
        points[corner * 2 + 1] = (points[corner * 2 + 1] + dy).coerceIn(0f, 1f)
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(color = Color(0xFF111111), modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Cancel crop", tint = Color.White) }
                    Text("Crop page", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                }
                Text(
                    "Drag the round handles to the corners of the page. The page is straightened when saved.",
                    color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    val bmp = photo
                    if (bmp == null) {
                        CircularProgressIndicator(color = Color.White)
                    } else {
                        // The photo fitted inside the available space.
                        val density = LocalDensity.current
                        val boxW = constraints.maxWidth.toFloat()
                        val boxH = constraints.maxHeight.toFloat()
                        val scale = minOf(boxW / bmp.width, boxH / bmp.height)
                        val imgW = bmp.width * scale
                        val imgH = bmp.height * scale
                        val wDp = with(density) { imgW.toDp() }
                        val hDp = with(density) { imgH.toDp() }
                        Box(Modifier.size(wDp, hDp)) {
                            Image(bmp.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                            var dragging by remember { mutableStateOf(-1) }
                            Canvas(
                                Modifier.fillMaxSize().pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            dragging = (0 until 4).minByOrNull { k -> hypot(points[k * 2] * size.width - start.x, points[k * 2 + 1] * size.height - start.y) }
                                                ?.takeIf { k -> hypot(points[k * 2] * size.width - start.x, points[k * 2 + 1] * size.height - start.y) < 72.dp.toPx() } ?: -1
                                        },
                                        onDragEnd = { dragging = -1 },
                                        onDrag = { change, amount ->
                                            if (dragging >= 0) { change.consume(); move(dragging, amount.x / size.width, amount.y / size.height) }
                                        },
                                    )
                                },
                            ) {
                                val path = Path().apply {
                                    moveTo(points[0] * size.width, points[1] * size.height)
                                    for (k in 1 until 4) lineTo(points[k * 2] * size.width, points[k * 2 + 1] * size.height)
                                    close()
                                }
                                drawPath(path, Color(0x3300E676))
                                drawPath(path, Color(0xFF00E676), style = Stroke(2.dp.toPx()))
                            }
                            // Handles: visible circles and TalkBack-focusable corners.
                            for (k in 0 until 4) {
                                val step = 0.02f
                                Box(
                                    Modifier
                                        .offset { IntOffset((points[k * 2] * imgW - 24.dp.toPx()).roundToInt(), (points[k * 2 + 1] * imgH - 24.dp.toPx()).roundToInt()) }
                                        .size(48.dp)
                                        .semantics {
                                            contentDescription = "${CORNER_NAMES[k]}, ${(points[k * 2] * 100).roundToInt()}% across, ${(points[k * 2 + 1] * 100).roundToInt()}% down"
                                            customActions = listOf(
                                                CustomAccessibilityAction("Move up") { move(k, 0f, -step); true },
                                                CustomAccessibilityAction("Move down") { move(k, 0f, step); true },
                                                CustomAccessibilityAction("Move left") { move(k, -step, 0f); true },
                                                CustomAccessibilityAction("Move right") { move(k, step, 0f); true },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.size(24.dp).background(Color.White, CircleShape).border(3.dp, Color(0xFF00E676), CircleShape))
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            val bmp = photo ?: return@OutlinedButton
                            detecting = true
                            scope.launch {
                                val found = withContext(Dispatchers.Default) { DocumentDetector.detect(bmp) }
                                detecting = false
                                if (found != null) { points.clear(); points.addAll(found); announce("Page edges found") }
                                else announce("No page edges found. Drag the corners yourself.")
                            }
                        },
                        enabled = !detecting,
                    ) { Text("Auto detect", color = Color.White) }
                    OutlinedButton(onClick = { points.clear(); points.addAll(Corners.FULL); announce("Using the whole photo") }) { Text("Whole photo", color = Color.White) }
                    Box(Modifier.weight(1f))
                    Button(
                        onClick = { onDone(points.toList().takeUnless { Corners.isFull(it) }) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828), contentColor = Color.White),
                    ) { Text("Done") }
                }
            }
        }
    }
}
