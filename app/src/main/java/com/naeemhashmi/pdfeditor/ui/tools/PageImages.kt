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
import androidx.core.graphics.scale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A page as it will be saved (crop and [filter] applied, rotation not applied), at most
 * [maxSide] px. [filter] overrides the page's own filter, for filter previews.
 */
@Composable
fun rememberPageBitmap(vm: ToolViewModel, page: PageItem, maxSide: Int, filter: ImageFilter = page.filter): Bitmap? =
    rememberPageImage(vm, page, maxSide, filter).bitmap

/**
 * A page picture. [current]: it shows the latest filter, crop and page at full sharpness.
 * [quick]: it already shows the latest choice, as a fast low-resolution preview.
 * Otherwise the previous picture is still on screen while the new one is prepared.
 */
class PageImage(val bitmap: Bitmap?, val current: Boolean, val quick: Boolean = false) {
    val stale: Boolean get() = bitmap != null && !current && !quick
}

/**
 * Loads a page in up to two steps: a fast low-resolution preview (when [progressive]) and then
 * the full picture. The decoded, cropped page is cached separately from the filtered one, so
 * switching filters only re-runs the filter.
 */
@Composable
fun rememberPageImage(vm: ToolViewModel, page: PageItem, maxSide: Int, filter: ImageFilter = page.filter, progressive: Boolean = false): PageImage {
    val renderer = if (page.isImage || page.isBlank) null else vm.renderer(page.source)
    val base = when {
        page.image != null -> "base:${page.image.path}:${page.corners?.hashCode()}:$maxSide"
        renderer != null -> "base:${renderer.file.path}#${page.pageIndex}:$maxSide"
        else -> null
    }
    val key = base?.let { "$it:${filter.name}" }
    // produceState keeps the previous bitmap when the key changes (new filter, crop or page), so
    // the new key is always looked up: the old picture stays only until the new one is ready.
    val loaded by produceState(Loaded(key, key?.let { ThumbnailCache.get(it) }, false), key) {
        if (key == null || base == null) { value = Loaded(null, null, false); return@produceState }
        ThumbnailCache.get(key)?.let { value = Loaded(key, it, false); return@produceState }
        val source = withContext(Dispatchers.Default) {
            ThumbnailCache.get(base) ?: runCatching { decodePage(page, renderer, maxSide) }.getOrNull()?.also { ThumbnailCache.put(base, it) }
        } ?: return@produceState
        if (progressive && filter != ImageFilter.ORIGINAL && max(source.width, source.height) > QUICK_SIDE * 1.5f) {
            val quick = withContext(Dispatchers.Default) {
                runCatching {
                    val s = QUICK_SIDE.toFloat() / max(source.width, source.height)
                    val small = source.scale((source.width * s).roundToInt().coerceAtLeast(1), (source.height * s).roundToInt().coerceAtLeast(1))
                    ImageFilters.apply(small, filter).also { if (it !== small) small.recycle() }
                }.getOrNull()
            }
            if (quick != null) value = Loaded(key, quick, true)
        }
        val full = withContext(Dispatchers.Default) { runCatching { ImageFilters.apply(source, filter) }.getOrNull() }
        if (full != null) {
            ThumbnailCache.put(key, full)
            value = Loaded(key, full, false)
        }
    }
    val fresh = loaded.key == key && loaded.bitmap != null
    return PageImage(loaded.bitmap, current = fresh && !loaded.quick, quick = fresh && loaded.quick)
}

private class Loaded(val key: String?, val bitmap: Bitmap?, val quick: Boolean)

/** Side of the fast preview: small enough to filter in a fraction of a second. */
private const val QUICK_SIDE = 640

/** The page as saved before filtering: decoded upright and cropped, or rendered from the PDF. */
private suspend fun decodePage(page: PageItem, renderer: PdfPageRenderer?, maxSide: Int): Bitmap? = when {
    page.image != null -> ImageDecoder.decode(page.image, maxSide, 0, page.corners)
    renderer != null -> renderer.renderFit(page.pageIndex, maxSide)
    else -> null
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
