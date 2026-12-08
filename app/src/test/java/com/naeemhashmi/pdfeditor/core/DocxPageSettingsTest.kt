package com.naeemhashmi.pdfeditor.core

import com.naeemhashmi.pdfeditor.core.office.BitmapPageSink
import com.naeemhashmi.pdfeditor.core.office.FlowWriter
import com.naeemhashmi.pdfeditor.core.office.OfficeToPdf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class DocxPageSettingsTest {
    @get:Rule val folder = TemporaryFolder()
    @Test fun printLayoutHonorsPageSizeAndIndependentMargins() = runBlocking {
        val file = folder.newFile("margins.docx")
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Document print geometry</w:t></w:r></w:p><w:sectPr><w:pgSz w:w="14400" w:h="10800"/><w:pgMar w:left="1440" w:right="720" w:top="2160" w:bottom="360"/></w:sectPr></w:body></w:document>""".toByteArray())
            zip.closeEntry()
        }
        val sink = BitmapPageSink()
        OfficeToPdf.render(file,file.name,sink)
        assertEquals(1,sink.pageCount)
        assertEquals(720,sink.pages.single().width);assertEquals(540,sink.pages.single().height)
        val flow = FlowWriter(BitmapPageSink(),720,540,72f,36f,108f,18f)
        assertEquals(612f,flow.contentWidth,0.01f)
        assertEquals(108f,flow.y,0.01f)
        flow.newPage();flow.space(400f);flow.ensure(30f)
        assertEquals(108f,flow.y,0.01f) // bottom margin forces the next page, not the left margin
        sink.pages.forEach { it.recycle() }
    }
    @Test fun sectionBreakUsesEachSectionsOwnPaperSize() = runBlocking {
        val file = folder.newFile("sections.docx")
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:pPr><w:sectPr><w:pgSz w:w="14400" w:h="10800"/></w:sectPr></w:pPr><w:r><w:t>First section</w:t></w:r></w:p><w:p><w:r><w:t>Second section</w:t></w:r></w:p><w:sectPr><w:pgSz w:w="12240" w:h="15840"/></w:sectPr></w:body></w:document>""".toByteArray())
            zip.closeEntry()
        }
        val sink = BitmapPageSink();OfficeToPdf.render(file,file.name,sink)
        assertEquals(listOf(720 to 540,612 to 792),sink.pages.map { it.width to it.height })
        sink.pages.forEach { it.recycle() }
    }

}
