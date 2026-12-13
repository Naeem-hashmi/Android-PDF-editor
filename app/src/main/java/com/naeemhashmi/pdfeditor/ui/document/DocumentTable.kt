package com.naeemhashmi.pdfeditor.ui.document

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.naeemhashmi.pdfeditor.core.document.DocumentBlock

/** Coordinates are semantics, never inserted into document/copy/speech text. */
@Composable
internal fun AccessibleDocumentTable(entries: List<DocumentBlock>,fontSize: Float) {
    val cells = remember(entries) { entries.groupBy { it.cell!!.row to it.cell.column }.values.map { parts -> parts.first().copy(text = parts.joinToString("") { it.text }) } }
    val rows = cells.maxOfOrNull { it.cell!!.rows } ?: return
    val columns = cells.maxOf { it.cell!!.columns }.coerceAtLeast(1)
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (cells.first().cell!!.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxOf(140.dp * density.fontScale,maxWidth / columns).coerceAtMost(with(density) { (60_000f/columns).toDp() })
        val pixels = with(density) { width.roundToPx() }
        val padding = with(density) { 12.dp.roundToPx() }
        val rowHeights = remember(cells) { IntArray(rows) { padding*4 } }
        val horizontal = rememberScrollState()
        Box(Modifier.fillMaxWidth().horizontalScroll(horizontal).semantics { collectionInfo = CollectionInfo(rows,columns) }) {
            if (cells.size > 256 || rows > 64 || columns > 16) {
                val grouped = remember(cells) { cells.groupBy { it.cell!!.row }.toSortedMap() }
                LazyColumn(Modifier.width(width*columns).heightIn(max = 480.dp)) {
                    items(grouped.entries.toList(),key = { it.key }) { (_,row) ->
                        Row {
                            var column = 0
                            row.forEach { block ->
                                val cell = block.cell!!
                                if (cell.column > column) Spacer(Modifier.width(width*(cell.column-column)))
                                Surface(Modifier.width(width*cell.columnSpan),color = if (cell.header) scheme.surfaceVariant else scheme.surface,border = androidx.compose.foundation.BorderStroke(1.dp,scheme.outline)) {
                                    TableCell(block,fontSize,Modifier.padding(12.dp))
                                }
                                column = cell.column+cell.columnSpan
                            }
                        }
                    }
                }
            } else Layout(content = { cells.forEach { TableCell(it,fontSize,Modifier.padding(12.dp)) } },modifier = Modifier.width(width*columns).drawBehind {
                cells.forEach { block ->
                    val c = block.cell!!
                    val y = rowHeights.take(c.row).sum().toFloat()
                    val height = rowHeights.drop(c.row).take(c.rowSpan).sum().toFloat()
                    val origin = Offset((c.column*pixels).toFloat(),y)
                    val size = Size((c.columnSpan*pixels).toFloat(),height)
                    drawRect(if (c.header) scheme.surfaceVariant else if (c.row%2 == 0) scheme.surface else scheme.surfaceContainerLow,origin,size)
                    drawRect(scheme.outline,origin,size,style = Stroke(1.dp.toPx()))
                }
            }) { measurables,_ ->
                rowHeights.fill(padding*4)
                val placeables = measurables.mapIndexed { i,measurable -> measurable.measure(Constraints.fixedWidth(pixels*cells[i].cell!!.columnSpan)) }
                cells.forEachIndexed { i,block -> val c = block.cell!!;if (c.rowSpan == 1) rowHeights[c.row] = maxOf(rowHeights[c.row],placeables[i].height) }
                cells.forEachIndexed { i,block ->
                    val c = block.cell!!
                    val end = (c.row+c.rowSpan).coerceAtMost(rows)
                    val current = (c.row until end).sumOf { rowHeights[it] }
                    if (placeables[i].height > current) rowHeights[end-1] += placeables[i].height-current
                }
                layout(pixels*columns,rowHeights.sum()) { placeables.forEachIndexed { i,placeable -> val c = cells[i].cell!!;placeable.placeRelative(c.column*pixels,rowHeights.take(c.row).sum()) } }
            }
        }
    }
    }
}

@Composable
private fun TableCell(block: DocumentBlock,fontSize: Float,modifier: Modifier) {
    val cell = block.cell!!
    val semantics = modifier.semantics { collectionItemInfo = CollectionItemInfo(cell.row,cell.rowSpan,cell.column,cell.columnSpan);if (cell.header) heading() }
    val style = MaterialTheme.typography.bodyLarge.copy(color = if (cell.header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,fontSize = fontSize.sp,lineHeight = (fontSize*1.5f).sp,fontWeight = if (cell.header) FontWeight.SemiBold else FontWeight.Normal)
    if (block.text.length > 256) {
        val paragraphs = remember(block.text) { com.naeemhashmi.pdfeditor.core.speech.speechChunks(block.text,4096) }
        LazyColumn(semantics.heightIn(max = 360.dp)) { items(paragraphs) { Text(it,style = style) } }
    } else Text(block.text,semantics,style = style)
}
