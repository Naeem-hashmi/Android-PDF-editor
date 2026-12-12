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
        writeAtomic("${page.index}.json", json.encodeToString(stored))
        setTotal(total)
    }

    val totalPages: Int get() = runCatching { File(dir, "total").readText().trim().toInt() }.getOrDefault(0)

    fun setTotal(total: Int) { require(total >= 0); writeAtomic("total", total.toString()) }

    private fun writeAtomic(name: String, text: String) {
        val temporary = File.createTempFile("page-", ".tmp", dir)
        try {
            temporary.outputStream().use { it.write(text.toByteArray(Charsets.UTF_8)); it.fd.sync() }
            check(temporary.renameTo(File(dir, name))) { "Couldn't save the page result." }
        } finally { temporary.delete() }
    }

    /** Replace an automatically extracted footer with recognition, while retaining user edits. */
    fun discardUneditedDigital(index: Int) {
        if (page(index)?.source == TextSource.DIGITAL && edited(index) == null) {
            val result = File(dir,"$index.json")
            check(!result.exists() || result.delete()) { "Couldn't refresh the digital page result." }
        }
    }

    fun readyPages(): Int = dir.listFiles().orEmpty().count { it.name.matches(Regex("[0-9]+\\.json")) }

    fun page(index: Int): ExtractedPage? =
        runCatching { json.decodeFromString<StoredPage>(File(dir, "$index.json").readText()).toPage() }.getOrNull()

    /** The user's corrected text for a page, if they edited it. */
    fun edited(index: Int): String? = File(dir, "$index.edit.txt").takeIf { it.exists() }?.readText()

    fun saveEdit(index: Int, text: String) { writeAtomic("$index.edit.txt", text) }

    /** Text of every ready page, using the user's corrections where present. */
    fun document(): ExtractedDocument = ExtractedDocument(
        (0 until totalPages).mapNotNull { i ->
            val page = page(i) ?: return@mapNotNull null
            val edit = edited(i)
            if (edit == null) page
            else ExtractedPage(i, edit.split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }.map { TextBlock.Paragraph(it.trim()) }, page.source)
        },
    )
}
