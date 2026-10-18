package com.naeemhashmi.pdfeditor.core.render

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.core.graphics.createBitmap
import com.naeemhashmi.pdfeditor.core.pdf.PdfPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * Renders pages with Android's built-in PdfRenderer (PDFium). PdfRenderer allows one open page
 * at a time, so access is serialised with a mutex.
 */
class PdfPageRenderer(val file: File) : Closeable {

    private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try {
        PdfRenderer(descriptor)
    } catch (e: SecurityException) {
        descriptor.close()
        throw PdfPasswordException()
    }
    private val mutex = Mutex()
    private var closed = false

    val pageCount: Int get() = renderer.pageCount

    /** Page size in PDF points (1/72 inch), as displayed. */
    suspend fun pageSize(index: Int): Pair<Int, Int> = mutex.withLock {
        withContext(Dispatchers.IO) { renderer.openPage(index).use { it.width to it.height } }
    }

    /** Renders with the longest side at [longestSidePx]. */
    suspend fun renderFit(index: Int, longestSidePx: Int, forPrint: Boolean = false): Bitmap = mutex.withLock {
        withContext(Dispatchers.IO) {
            check(!closed) { "Renderer closed" }
            renderer.openPage(index).use { page ->
                val scale = longestSidePx.toFloat() / maxOf(page.width, page.height)
                draw(page, scale, forPrint)
            }
        }
    }

    /** Renders at [dpi], capped so huge pages cannot exhaust memory. */
    suspend fun renderDpi(index: Int, dpi: Int, maxSidePx: Int = 4200, forPrint: Boolean = true): Bitmap = mutex.withLock {
        withContext(Dispatchers.IO) {
            check(!closed) { "Renderer closed" }
            renderer.openPage(index).use { page ->
                var scale = dpi / 72f
                val longest = maxOf(page.width, page.height) * scale
                if (longest > maxSidePx) scale *= maxSidePx / longest
                draw(page, scale, forPrint)
            }
        }
    }

    private fun draw(page: PdfRenderer.Page, scale: Float, forPrint: Boolean): Bitmap {
        val w = (page.width * scale).toInt().coerceAtLeast(1)
        val h = (page.height * scale).toInt().coerceAtLeast(1)
        val bitmap = createBitmap(w, h)
        bitmap.eraseColor(Color.WHITE) // PdfRenderer leaves the background transparent.
        page.render(bitmap, null, null, if (forPrint) PdfRenderer.Page.RENDER_MODE_FOR_PRINT else PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }

    override fun close() {
        if (mutex.tryLock()) {
            try { closeNow() } finally { mutex.unlock() }
        } else {
            // A render is in flight; close once it finishes.
            Thread {
                kotlinx.coroutines.runBlocking { mutex.withLock { closeNow() } }
            }.start()
        }
    }

    private fun closeNow() {
        if (closed) return
        closed = true
        renderer.close()
        descriptor.close()
    }
}

/** Process-wide thumbnail cache sized to an eighth of the heap. */
object ThumbnailCache {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8 / 1024).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) { cache.put(key, bitmap) }
}
