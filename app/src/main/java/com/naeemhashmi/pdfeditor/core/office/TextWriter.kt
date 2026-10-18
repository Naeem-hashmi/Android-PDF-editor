package com.naeemhashmi.pdfeditor.core.office

import com.naeemhashmi.pdfeditor.core.text.ExtractedDocument
import com.naeemhashmi.pdfeditor.core.text.TextBlock
import java.io.File

/** Plain UTF-8 text, or Markdown keeping headings. Pages are separated by a form feed in text mode. */
object TextWriter {
    fun write(document: ExtractedDocument, output: File, markdown: Boolean = false) {
        output.bufferedWriter(Charsets.UTF_8).use { w ->
            document.pages.forEachIndexed { i, page ->
                if (i > 0) w.write(if (markdown) "\n---\n\n" else "\u000C\n")
                for (block in page.blocks) {
                    when {
                        markdown && block is TextBlock.Heading -> w.write("#".repeat(block.level) + " " + block.text)
                        markdown && block is TextBlock.Paragraph && block.bold -> w.write("**${block.text}**")
                        else -> w.write(block.text)
                    }
                    w.write("\n\n")
                }
            }
        }
    }
}
