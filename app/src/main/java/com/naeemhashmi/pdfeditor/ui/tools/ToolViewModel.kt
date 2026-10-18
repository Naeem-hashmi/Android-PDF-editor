package com.naeemhashmi.pdfeditor.ui.tools

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import com.naeemhashmi.pdfeditor.core.tasks.BoxDto
import com.naeemhashmi.pdfeditor.core.tasks.EditItem
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.storage.PickedFile
import com.naeemhashmi.pdfeditor.core.pdf.ImagesToPdfOptions
import com.naeemhashmi.pdfeditor.core.pdf.PageRanges
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.pdf.ImageInput
import com.naeemhashmi.pdfeditor.core.tasks.PageDto
import com.naeemhashmi.pdfeditor.core.image.ImageFilter
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.pdf.normalizeRotation
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.ui.Tool
import com.naeemhashmi.pdfeditor.ui.toUserMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class PdfItem(val id: Long, val picked: PickedFile, val pageCount: Int, val locked: Boolean)

data class ImageItem(val id: Long, val picked: PickedFile, val rotation: Int = 0, val filter: ImageFilter = ImageFilter.ORIGINAL)

/** One tile in a page grid. [source] is -1 for an inserted blank page. */
data class PageItem(
    val id: Long,
    val source: Int,
    val pageIndex: Int,
    val rotation: Int = 0,
    val selected: Boolean = false,
) {
    val isBlank: Boolean get() = source < 0
}

/**
 * Inputs and editing state for one tool screen. Picked files are copied into app storage
 * immediately, so they stay readable however long the user takes.
 */
class ToolViewModel(application: Application, val tool: Tool) : AndroidViewModel(application) {

    private val store = (application as PdfEditorApp).fileStore
    private val ids = AtomicLong()

    val pdfs = mutableStateListOf<PdfItem>()
    val images = mutableStateListOf<ImageItem>()
    val pages = mutableStateListOf<PageItem>()
    private val renderers = mutableMapOf<Int, PdfPageRenderer>()

    var importing by mutableStateOf(false)
        private set

    /** Word / PowerPoint / Excel input for the "… to PDF" tools. */
    var office by mutableStateOf<PickedFile?>(null)
        private set

    /** One-off message for the snackbar (TalkBack announces it). */
    var message by mutableStateOf<String?>(null)

    private val allowLocked get() = tool == Tool.UNLOCK

    val pdf: PdfItem? get() = pdfs.firstOrNull()

    fun renderer(source: Int): PdfPageRenderer? = renderers[source]

    /** Replaces (single-file tools) or appends (merge, organize "add pages") PDFs. */
    fun importPdfs(uris: List<Uri>, append: Boolean = false, addPages: Boolean = usesPages()) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true
            try {
                for (uri in uris) {
                    val item = withContext(Dispatchers.IO) {
                        val picked = store.import(uri)
                        val info = PdfEngine.inspect(picked.file)
                        PdfItem(ids.incrementAndGet(), picked, info.pageCount, info.needsPassword)
                    }
                    if (item.locked && !allowLocked) {
                        message = "${item.picked.displayName} is password-protected. Use Unlock PDF first."
                        continue
                    }
                    if (!append) clearAll()
                    addSource(item, addPages)
                }
            } catch (e: Throwable) {
                message = e.toUserMessage()
            } finally {
                importing = false
            }
        }
    }

    private suspend fun addSource(item: PdfItem, addPages: Boolean) {
        pdfs += item
        if (addPages) {
            val source = pdfs.size - 1
            renderers[source] = withContext(Dispatchers.IO) { PdfPageRenderer(item.picked.file) }
            pages += (0 until item.pageCount).map { PageItem(ids.incrementAndGet(), source, it) }
        }
    }

    /** Organize: images become A4 pages appended to the document. */
    fun importImagesAsPages(uris: List<Uri>, filter: ImageFilter = ImageFilter.ORIGINAL) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true
            try {
                val item = withContext(Dispatchers.Default) {
                    val images = uris.map { ImageInput(store.import(it).file, filter = filter) }
                    val out = store.newTempFile(".pdf")
                    PdfEngine.imagesToPdf(images, out, ImagesToPdfOptions(pageSize = PageSize.A4, marginPt = 0f))
                    PdfItem(ids.incrementAndGet(), PickedFile(out, if (filter == ImageFilter.ORIGINAL) "Added photos" else "Scanned pages", out.length()), images.size, locked = false)
                }
                addSource(item, addPages = true)
            } catch (e: Throwable) {
                message = e.toUserMessage()
            } finally {
                importing = false
            }
        }
    }

    fun importOffice(uri: Uri) {
        viewModelScope.launch {
            importing = true
            try {
                office = withContext(Dispatchers.IO) { store.import(uri) }
            } catch (e: Throwable) {
                message = e.toUserMessage()
            } finally {
                importing = false
            }
        }
    }

    fun importImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            importing = true
            try {
                for (uri in uris) {
                    val picked = withContext(Dispatchers.IO) { store.import(uri) }
                    images += ImageItem(ids.incrementAndGet(), picked)
                }
            } catch (e: Throwable) {
                message = e.toUserMessage()
            } finally {
                importing = false
            }
        }
    }

    private fun usesPages() = tool in setOf(Tool.ORGANIZE, Tool.REMOVE_PAGES, Tool.EXTRACT_PAGES, Tool.ROTATE, Tool.CROP, Tool.REDACT, Tool.EDIT_PDF, Tool.SIGN)

    private fun clearAll() {
        pdfs.clear()
        pages.clear()
        renderers.values.forEach { it.close() }
        renderers.clear()
    }

    // ---- Generic list moves (pages, files, images) ----

    fun <T> move(list: MutableList<T>, from: Int, to: Int) {
        if (from == to || from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
    }

    fun removePdf(id: Long) { pdfs.removeAll { it.id == id } }

    fun removeImage(id: Long) { images.removeAll { it.id == id } }

    fun rotateImage(id: Long, delta: Int) {
        val i = images.indexOfFirst { it.id == id }
        if (i >= 0) images[i] = images[i].copy(rotation = normalizeRotation(images[i].rotation + delta))
    }

    // ---- Page grid editing ----

    val selectedCount: Int get() = pages.count { it.selected }

    fun toggle(id: Long) {
        val i = pages.indexOfFirst { it.id == id }
        if (i >= 0) pages[i] = pages[i].copy(selected = !pages[i].selected)
    }

    fun selectAll(selected: Boolean) {
        for (i in pages.indices) if (pages[i].selected != selected) pages[i] = pages[i].copy(selected = selected)
    }

    /** Selects pages typed as ranges ("1-3, 5"), positions as currently shown. */
    fun selectRanges(text: String): Boolean = try {
        val wanted = PageRanges.parsePages(text, pages.size).toSet()
        for (i in pages.indices) pages[i] = pages[i].copy(selected = i in wanted)
        true
    } catch (e: PageRanges.InvalidRangeException) {
        message = e.message
        false
    }

    /** Rotates the given pages, or the selection, or everything if nothing is selected. */
    fun rotate(delta: Int, onlyId: Long? = null) {
        val targetAll = onlyId == null && selectedCount == 0
        for (i in pages.indices) {
            val p = pages[i]
            if (targetAll || p.id == onlyId || (onlyId == null && p.selected)) {
                pages[i] = p.copy(rotation = normalizeRotation(p.rotation + delta))
            }
        }
    }

    fun deletePages(onlyId: Long? = null) {
        pages.removeAll { if (onlyId != null) it.id == onlyId else it.selected }
    }

    fun duplicatePages(onlyId: Long? = null) {
        var i = 0
        while (i < pages.size) {
            val p = pages[i]
            if (if (onlyId != null) p.id == onlyId else p.selected) {
                pages.add(i + 1, p.copy(id = ids.incrementAndGet(), selected = false))
                i++
            }
            i++
        }
    }

    fun addBlankPage() {
        val at = pages.indexOfLast { it.selected }.let { if (it < 0) pages.size else it + 1 }
        pages.add(at, PageItem(ids.incrementAndGet(), source = -1, pageIndex = 0))
    }

    /** Page size of the first real page, for sizing inserted blank pages. */
    suspend fun blankPageSize(): Pair<Float, Float> {
        val first = pages.firstOrNull { !it.isBlank } ?: return 595.28f to 841.89f
        val r = renderers[first.source] ?: return 595.28f to 841.89f
        val (w, h) = r.pageSize(first.pageIndex)
        return w.toFloat() to h.toFloat()
    }

    /** Pages as task data. Blank pages take the size of the document's first page. */
    suspend fun pageDtos(items: List<PageItem> = pages.toList()): List<PageDto> {
        val blank = blankPageSize()
        return items.map {
            if (it.isBlank) PageDto(-1, 0, 0, blank.first, blank.second) else PageDto(it.source, it.pageIndex, it.rotation)
        }
    }

    /** True once the user has picked files or changed something worth protecting from an accidental back. */
    val hasWork: Boolean get() = pdfs.isNotEmpty() || images.isNotEmpty() || office != null || editItems.isNotEmpty()

    fun setFilterForAll(filter: ImageFilter) {
        for (i in images.indices) images[i] = images[i].copy(filter = filter)
    }

    // ---- Edit / Sign / Redact state ----

    val editItems = mutableStateListOf<EditItem>()
    private val redoStack = mutableListOf<EditItem>()
    var editPage by mutableIntStateOf(0)
    val redactBoxes = mutableStateListOf<BoxDto>()

    fun addItem(item: EditItem) { editItems += item; redoStack.clear() }

    fun undo() { editItems.removeLastOrNull()?.let { redoStack += it } }

    fun redo() { redoStack.removeLastOrNull()?.let { editItems += it } }

    val canRedo: Boolean get() = redoStack.isNotEmpty()

    override fun onCleared() {
        renderers.values.forEach { it.close() }
    }
}
