package com.naeemhashmi.pdfeditor.core.reader

import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.core.text.ExtractedPage
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import com.naeemhashmi.pdfeditor.core.text.TextSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class StoredBlock(val text: String, val heading: Int = 0, val bold: Boolean = false, val uncertain: List<Int> = emptyList())

@Serializable
data class StoredPage(val index: Int, val source: String, val blocks: List<StoredBlock>) {
    fun toPage(): ExtractedPage = ExtractedPage(
        index,
        blocks.map { b ->
            if (b.heading > 0) TextBlock.Heading(b.text, b.heading)
            else TextBlock.Paragraph(b.text, b.bold, b.uncertain.chunked(2).filter { it.size == 2 }.map { it[0]..it[1] })
        },
        TextSource.valueOf(source),
    )
}

/**
 * Page-by-page text results for the reader, written as each page finishes so the first pages
 * can be read while later ones are still being processed. User corrections are kept beside them.
 */
class ReaderStore(taskDir: File) {
    private val dir = File(taskDir, "pages").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }

    fun save(page: ExtractedPage, total: Int) {
        val stored = StoredPage(
            page.index, page.source.name,
            page.blocks.map { b ->
                when (b) {
                    is TextBlock.Heading -> StoredBlock(b.text, heading = b.level)
                    is TextBlock.Paragraph -> StoredBlock(b.text, bold = b.bold, uncertain = b.uncertain.flatMap { listOf(it.first, it.last) })
                }
            },
        )
        File(dir, "${page.index}.json").writeText(json.encodeToString(stored))
        File(dir, "total").writeText(total.toString())
    }

    val totalPages: Int get() = runCatching { File(dir, "total").readText().trim().toInt() }.getOrDefault(0)

    fun readyPages(): Int {
        var n = 0
        while (File(dir, "$n.json").exists()) n++
        return n
    }

    fun page(index: Int): ExtractedPage? =
        runCatching { json.decodeFromString<StoredPage>(File(dir, "$index.json").readText()).toPage() }.getOrNull()

    /** The user's corrected text for a page, if they edited it. */
    fun edited(index: Int): String? = File(dir, "$index.edit.txt").takeIf { it.exists() }?.readText()

    fun saveEdit(index: Int, text: String) { File(dir, "$index.edit.txt").writeText(text) }

    /** Text of every ready page, using the user's corrections where present. */
    fun document(): ExtractedDocument = ExtractedDocument(
        (0 until readyPages()).mapNotNull { i ->
            val page = page(i) ?: return@mapNotNull null
            val edit = edited(i)
            if (edit == null) page
            else ExtractedPage(i, edit.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }.map { TextBlock.Paragraph(it.trim()) }, page.source)
        },
    )
}
