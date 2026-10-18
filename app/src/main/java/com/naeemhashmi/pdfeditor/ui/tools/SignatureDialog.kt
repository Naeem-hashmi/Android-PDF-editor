package com.naeemhashmi.pdfeditor.ui.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import java.io.File

/** Saved signatures live privately in the app (never in shared storage). */
object Signatures {
    private fun dir(context: Context) = File(context.filesDir, "signatures").apply { mkdirs() }

    fun list(context: Context): List<File> = dir(context).listFiles { f -> f.extension == "png" }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun save(context: Context, bitmap: Bitmap): File {
        val file = File(dir(context), "signature_${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file
    }

    /** Draws strokes (pairs of points in a w×h box) into a transparent, tightly cropped image. */
    fun fromStrokes(strokes: List<List<Offset>>, w: Float, h: Float): Bitmap? {
        val points = strokes.flatten()
        if (points.isEmpty()) return null
        val scale = 1200f / w
        val pad = 16f
        val minX = points.minOf { it.x } * scale - pad
        val minY = points.minOf { it.y } * scale - pad
        val maxX = points.maxOf { it.x } * scale + pad
        val maxY = points.maxOf { it.y } * scale + pad
        val bitmap = createBitmap((maxX - minX).toInt().coerceAtLeast(1), (maxY - minY).toInt().coerceAtLeast(1))
        val canvas = android.graphics.Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(16, 32, 96); style = Paint.Style.STROKE
            strokeWidth = 7f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        for (stroke in strokes) {
            val path = android.graphics.Path()
            stroke.forEachIndexed { i, p ->
                val x = p.x * scale - minX
                val y = p.y * scale - minY
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, paint)
        }
        return bitmap
    }

    /** A typed name in a handwriting-style font. */
    fun fromText(text: String): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 140f
            color = android.graphics.Color.rgb(16, 32, 96)
            typeface = Typeface.create("cursive", Typeface.NORMAL)
        }
        val w = paint.measureText(text).toInt() + 40
        val fm = paint.fontMetrics
        val h = (fm.descent - fm.ascent).toInt() + 20
        return createBitmap(w.coerceAtLeast(1), h).also { android.graphics.Canvas(it).drawText(text, 20f, -fm.ascent + 10, paint) }
    }
}

/**
 * Create or pick a signature: draw it with a finger, type it, or reuse a saved one.
 * Typing is the accessible path for screen-reader users.
 */
@Composable
fun SignatureDialog(onDismiss: () -> Unit, onChosen: (File) -> Unit) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(if (Signatures.list(context).isEmpty()) 0 else 2) }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var typed by remember { mutableStateOf("") }
    var padSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    val saved = remember { Signatures.list(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your signature") },
        text = {
            Column {
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(tab == 0, { tab = 0 }, text = { Text("Draw") })
                    Tab(tab == 1, { tab = 1 }, text = { Text("Type") })
                    Tab(tab == 2, { tab = 2 }, text = { Text("Saved") })
                }
                when (tab) {
                    0 -> {
                        Canvas(
                            Modifier.fillMaxWidth().height(180.dp).padding(top = 12.dp)
                                .background(Color.White, RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                .semantics { contentDescription = "Signature pad. Draw your signature with one finger, or use the Type tab." }
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { current = listOf(it) },
                                        onDrag = { change, _ -> current = current + change.position },
                                        onDragEnd = { strokes += current; current = emptyList() },
                                    )
                                },
                        ) {
                            padSize = size
                            for (stroke in strokes + listOf(current)) {
                                if (stroke.size < 2) continue
                                val path = Path().apply { moveTo(stroke[0].x, stroke[0].y); stroke.drop(1).forEach { lineTo(it.x, it.y) } }
                                drawPath(path, Color(0xFF102060), style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                        TextButton(onClick = { strokes.clear() }, enabled = strokes.isNotEmpty()) { Text("Clear") }
                    }
                    1 -> {
                        OutlinedTextField(typed, { typed = it.take(40) }, label = { Text("Type your name") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                        if (typed.isNotBlank()) {
                            Image(Signatures.fromText(typed).asImageBitmap(), contentDescription = "Preview of typed signature", modifier = Modifier.height(72.dp).padding(top = 8.dp))
                        }
                    }
                    else -> {
                        if (saved.isEmpty()) Text("No saved signatures yet.", modifier = Modifier.padding(top = 16.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
                            items(saved) { file ->
                                val bmp = remember(file) { BitmapFactory.decodeFile(file.path) }
                                Box(
                                    Modifier.height(72.dp).background(Color.White, RoundedCornerShape(8.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                        .clickable(onClickLabel = "Use this signature") { onChosen(file) }.padding(8.dp),
                                ) { bmp?.let { Image(it.asImageBitmap(), contentDescription = "Saved signature") } }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (tab != 2) TextButton(
                enabled = (tab == 0 && strokes.isNotEmpty()) || (tab == 1 && typed.isNotBlank()),
                onClick = {
                    val bitmap = if (tab == 0) Signatures.fromStrokes(strokes.toList(), padSize.width, padSize.height) else Signatures.fromText(typed.trim())
                    bitmap?.let { onChosen(Signatures.save(context, it)) }
                },
            ) { Text("Use signature") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
