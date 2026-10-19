package com.naeemhashmi.pdfeditor.ui.tools

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.image.ImageFilters
import com.naeemhashmi.pdfeditor.core.pdf.ImageDecoder
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.core.render.ThumbnailCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A page as it will be saved (crop and [filter] applied, rotation not applied), at most
 * [maxSide] px. [filter] overrides the page's own filter, for filter previews.
 */
@Composable
fun rememberPageBitmap(vm: ToolViewModel, page: PageItem, maxSide: Int, filter: ImageFilter = page.filter): Bitmap? =
    rememberPageImage(vm, page, maxSide, filter).bitmap

/** A page picture and whether it already shows the latest filter, crop and page ([current]). */
class PageImage(val bitmap: Bitmap?, val current: Boolean)

@Composable
fun rememberPageImage(vm: ToolViewModel, page: PageItem, maxSide: Int, filter: ImageFilter = page.filter): PageImage {
    val renderer = if (page.isImage || page.isBlank) null else vm.renderer(page.source)
    val key = when {
        page.image != null -> "page:${page.image.path}:${page.corners?.hashCode()}:${filter.name}:$maxSide"
        renderer != null -> "page:${renderer.file.path}#${page.pageIndex}:${filter.name}:$maxSide"
        else -> null
    }
    // produceState keeps the previous bitmap when the key changes (new filter, crop or page), so
    // always look the new key up: the old picture stays on screen only until the new one is ready.
    val loaded by produceState(key to key?.let { ThumbnailCache.get(it) }, key) {
        if (key == null) { value = null to null; return@produceState }
        ThumbnailCache.get(key)?.let { value = key to it; return@produceState }
        val fresh = withContext(Dispatchers.Default) {
            runCatching { renderPage(page, renderer, maxSide, filter) }.getOrNull()
        }?.also { ThumbnailCache.put(key, it) }
        value = key to (fresh ?: value.second)
    }
    return PageImage(loaded.second, current = loaded.first == key && loaded.second != null)
}

private suspend fun renderPage(page: PageItem, renderer: PdfPageRenderer?, maxSide: Int, filter: ImageFilter): Bitmap? {
    val raw = when {
        page.image != null -> ImageDecoder.decode(page.image, maxSide, 0, page.corners)
        renderer != null -> renderer.renderFit(page.pageIndex, maxSide)
        else -> return null
    }
    val filtered = ImageFilters.apply(raw, filter)
    if (filtered !== raw) raw.recycle()
    return filtered
}

/** Square thumbnail of a page with its rotation, filter and crop. */
@Composable
fun PageThumbnail(vm: ToolViewModel, page: PageItem, modifier: Modifier = Modifier, filter: ImageFilter = page.filter, maxSide: Int = 360) {
    val bitmap = if (page.isBlank) null else rememberPageBitmap(vm, page, maxSide, filter)
    Box(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            page.isBlank -> Box(Modifier.fillMaxSize(0.7f).aspectRatio(0.707f).rotate(page.rotation.toFloat()).background(Color.White))
            bitmap != null -> Image(
                bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp).rotate(page.rotation.toFloat()),
            )
            else -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}
