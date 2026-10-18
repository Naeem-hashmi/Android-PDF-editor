package com.naeemhashmi.pdfeditor.core.office

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Small helpers for writing Office Open XML packages (they are ZIP files of XML parts). */
internal class OoxmlPackage(file: File) : AutoCloseable {
    private val zip = ZipOutputStream(file.outputStream().buffered())

    fun xml(path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n" + content).toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    fun binary(path: String, source: File) {
        zip.putNextEntry(ZipEntry(path))
        source.inputStream().use { it.copyTo(zip) }
        zip.closeEntry()
    }

    override fun close() = zip.close()
}

/** Escapes text for XML and drops characters XML 1.0 forbids. */
internal fun String.xmlEscape(): String {
    val sb = StringBuilder(length)
    for (c in this) {
        when {
            c == '&' -> sb.append("&amp;")
            c == '<' -> sb.append("&lt;")
            c == '>' -> sb.append("&gt;")
            c == '"' -> sb.append("&quot;")
            c == '\t' || c == '\n' || c == '\r' -> sb.append(c)
            c < ' ' || c == '\uFFFE' || c == '\uFFFF' -> Unit
            else -> sb.append(c)
        }
    }
    return sb.toString()
}
