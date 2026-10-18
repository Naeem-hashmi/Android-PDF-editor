package com.naeemhashmi.pdfeditor.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer

/** Renders one page large enough to edit on. */
@Composable
fun rememberPageBitmap(renderer: PdfPageRenderer?, pageIndex: Int, longestSide: Int = 1800): Bitmap? {
    val bitmap by produceState<Bitmap?>(null, renderer, pageIndex) {
        value = renderer?.let { runCatching { it.renderFit(pageIndex, longestSide) }.getOrNull() }
    }
    return bitmap
}

/**
 * A page image with an overlay drawn in the same coordinate space. [gestures] receives the
 * pointer input; [overlay] draws items using the canvas size (fractions × size = pixels).
 */
@Composable
fun PageWorkArea(
    bitmap: Bitmap?,
    description: String,
    modifier: Modifier = Modifier,
    gestures: Modifier = Modifier,
    overlay: DrawScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (bitmap == null) {
            CircularProgressIndicator(Modifier.padding(48.dp))
        } else {
            Box(Modifier.aspectRatio(bitmap.width.toFloat() / bitmap.height).background(Color.White)) {
                Image(bitmap.asImageBitmap(), contentDescription = description, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                Canvas(Modifier.fillMaxSize().then(gestures)) { overlay() }
            }
        }
    }
}

/** Previous / next page buttons with an announced page label. */
@Composable
fun PageSwitcher(page: Int, count: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(page - 1) }, enabled = page > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous page") }
        Text(
            "Page ${page + 1} of $count",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        IconButton(onClick = { onChange(page + 1) }, enabled = page < count - 1) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next page") }
    }
}
