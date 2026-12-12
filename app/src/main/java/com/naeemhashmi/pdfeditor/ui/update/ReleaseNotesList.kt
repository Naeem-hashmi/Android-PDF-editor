package com.naeemhashmi.pdfeditor.ui.update

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal fun releaseNoteItems(notes: String): List<String> = notes.replace(Regex("\\s+•\\s+"),"\n• ")
    .lineSequence().map { it.trim().replace(Regex("^(?:[•*\\-]|[0-9]+[.)])\\s+"),"") }.filter { it.isNotBlank() }.toList()

@Composable
internal fun ReleaseNotesList(notes: String) {
    val points = releaseNoteItems(notes)
    Column(Modifier.semantics { collectionInfo = CollectionInfo(points.size,1) },verticalArrangement = Arrangement.spacedBy(8.dp)) {
        points.forEachIndexed { index,point ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { collectionItemInfo = CollectionItemInfo(index,1,0,1) },horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("•",Modifier.clearAndSetSemantics {})
                Text(point,Modifier.weight(1f))
            }
        }
    }
}
