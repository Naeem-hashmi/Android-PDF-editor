package com.naeemhashmi.pdfeditor.core

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.core.pdf.CompressionLevel
import com.naeemhashmi.pdfeditor.core.pdf.ImageInput
import com.naeemhashmi.pdfeditor.core.pdf.ImagesToPdfOptions
import com.naeemhashmi.pdfeditor.core.pdf.NumberFormat
import com.naeemhashmi.pdfeditor.core.pdf.PageNumberOptions
import com.naeemhashmi.pdfeditor.core.pdf.PageOrientation
import com.naeemhashmi.pdfeditor.core.pdf.PageSize
import com.naeemhashmi.pdfeditor.core.pdf.PageSpec
import com.naeemhashmi.pdfeditor.core.pdf.PdfCompressor
import com.naeemhashmi.pdfeditor.core.pdf.PdfEngine
import com.naeemhashmi.pdfeditor.core.pdf.PdfPasswordException
import com.naeemhashmi.pdfeditor.core.pdf.WatermarkOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class PdfEngineTest {

    @get:Rule val tmp = TemporaryFolder()
    private lateinit var a: File
    private lateinit var b: File

    @Before fun setUp() {
        ApplicationProvider.getApplicationContext<android.content.Context>() // PdfEditorApp.onCreate initialises PdfBox
        a = TestPdfs.textPdf(tmp.newFile("a.pdf"), 3, "Alpha")
        b = TestPdfs.textPdf(tmp.newFile("b.pdf"), 2, "Beta")
    }

    private fun out(name: String) = File(tmp.root, name)

    @Test fun mergeKeepsOrderOfFiles() = runTest {
        val out = out("merged.pdf")
        PdfEngine.merge(listOf(b, a), out)
        assertEquals(listOf("Beta 1", "Beta 2", "Alpha 1", "Alpha 2", "Alpha 3"), TestPdfs.pageTexts(out))
    }

    @Test fun assembleReordersRotatesDuplicatesAndInsertsBlank() = runTest {
        val out = out("organized.pdf")
        val specs = listOf(
            PageSpec.Source(1, 1),
            PageSpec.Source(0, 0, extraRotation = 90),
            PageSpec.Blank(595f, 842f),
            PageSpec.Source(0, 0),
        )
        var lastProgress = 0
        PdfEngine.assemble(listOf(a, b), specs, out) { done, _ -> lastProgress = done }
        // Text on rotated pages is extracted with odd spacing, so compare without whitespace.
        assertEquals(listOf("Beta2", "Alpha1", "", "Alpha1"), TestPdfs.pageTexts(out).map { it.withoutSpaces() })
        PDDocument.load(out).use { doc ->
            assertEquals(90, doc.getPage(1).rotation)
            assertEquals(0, doc.getPage(3).rotation)
        }
        assertEquals(4, lastProgress)
    }

    @Test fun rotationAddsToExistingRotationAndWraps() = runTest {
        val rotated = out("r.pdf")
        PdfEngine.assemble(listOf(a), listOf(PageSpec.Source(0, 0, 270)), rotated)
        val again = out("r2.pdf")
        PdfEngine.assemble(listOf(rotated), listOf(PageSpec.Source(0, 0, 180)), again)
        PDDocument.load(again).use { assertEquals(90, it.getPage(0).rotation) }
    }

    @Test fun splitWritesEachGroup() = runTest {
        val outs = listOf(out("s1.pdf"), out("s2.pdf"))
        PdfEngine.split(a, listOf(listOf(0, 1), listOf(2)), outs)
        assertEquals(listOf("Alpha 1", "Alpha 2"), TestPdfs.pageTexts(outs[0]))
        assertEquals(listOf("Alpha 3"), TestPdfs.pageTexts(outs[1]))
    }

    @Test fun pageNumbersAreStampedOnEveryPage() = runTest {
        val out = out("numbered.pdf")
        PdfEngine.addPageNumbers(a, out, PageNumberOptions(format = NumberFormat.PAGE_N_OF_TOTAL, startAt = 1))
        val texts = TestPdfs.pageTexts(out)
        assertTrue(texts[0].contains("Page 1 of 3"))
        assertTrue(texts[2].contains("Page 3 of 3"))
    }

    @Test fun pageNumbersWorkOnRotatedPages() = runTest {
        val rotated = out("rot.pdf")
        PdfEngine.assemble(listOf(a), listOf(PageSpec.Source(0, 0, 90)), rotated)
        val out = out("rot_numbered.pdf")
        PdfEngine.addPageNumbers(rotated, out, PageNumberOptions(format = NumberFormat.NUMBER, startAt = 7))
        assertTrue(TestPdfs.pageTexts(out)[0].contains("7"))
    }

    @Test fun watermarkIsAddedToAllPages() = runTest {
        val out = out("wm.pdf")
        PdfEngine.addWatermark(a, out, WatermarkOptions("DRAFT"))
        TestPdfs.pageTexts(out).forEach { assertTrue(it, it.withoutSpaces().contains("DRAFT")) }
    }

    @Test fun urduWatermarkIsStampedAsShapedImage() = runTest {
        assertFalse(PdfEngine.isStandardFontText("خفیہ"))
        val out = out("urdu_wm.pdf")
        PdfEngine.addWatermark(a, out, WatermarkOptions("خفیہ دستاویز"))
        PDDocument.load(out).use { doc ->
            val images = doc.getPage(0).resources.xObjectNames.count { doc.getPage(0).resources.isImageXObject(it) }
            assertEquals(1, images)
        }
        // The original text is still there and unchanged.
        assertTrue(TestPdfs.pageTexts(out)[0].contains("Alpha 1"))
    }

    @Test fun urduPageNumbersUseUrduDigits() = runTest {
        val out = out("urdu_numbers.pdf")
        PdfEngine.addPageNumbers(a, out, PageNumberOptions(format = NumberFormat.URDU))
        PDDocument.load(out).use { doc ->
            assertTrue(doc.getPage(2).resources.xObjectNames.any { doc.getPage(2).resources.isImageXObject(it) })
        }
    }

    @Test fun removeTextKeepsPagesButDropsText() = runTest {
        val out = out("textless.pdf")
        PdfEngine.removeText(a, out)
        assertEquals(listOf("", "", ""), TestPdfs.pageTexts(out))
    }

    @Test fun protectThenUnlockRoundTrip() = runTest {
        val locked = out("locked.pdf")
        PdfEngine.protect(a, locked, "s3cret")
        assertTrue(PdfEngine.inspect(locked).needsPassword)
        PDDocument.load(locked, "s3cret").use { doc ->
            assertTrue(doc.isEncrypted)
            assertEquals(256, doc.encryption.length)
        }

        val unlocked = out("unlocked.pdf")
        PdfEngine.unlock(locked, unlocked, "s3cret")
        assertFalse(PdfEngine.inspect(unlocked).needsPassword)
        assertEquals(listOf("Alpha 1", "Alpha 2", "Alpha 3"), TestPdfs.pageTexts(unlocked))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unlockWithWrongPasswordFails() = runTest {
        val locked = out("locked2.pdf")
        PdfEngine.protect(a, locked, "right")
        PdfEngine.unlock(locked, out("x.pdf"), "wrong")
    }

    @Test(expected = PdfPasswordException::class)
    fun lockedFilesAreRejectedByOtherTools() = runTest {
        val locked = out("locked3.pdf")
        PdfEngine.protect(a, locked, "pw")
        PdfEngine.assemble(listOf(locked), listOf(PageSpec.Source(0, 0)), out("y.pdf"))
    }

    @Test fun imagesToPdfMakesOnePagePerImageWithChosenSize() = runTest {
        val wide = tmp.newFile("wide.png").also { f ->
            val bmp = TestPdfs.noisyBitmap(1600, 900)
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val tall = tmp.newFile("tall.jpg").also { f ->
            val bmp = TestPdfs.noisyBitmap(900, 1600)
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        val out = out("images.pdf")
        PdfEngine.imagesToPdf(listOf(ImageInput(wide), ImageInput(tall)), out, ImagesToPdfOptions(PageSize.A4, PageOrientation.AUTO, marginPt = 18f))
        PDDocument.load(out).use { doc ->
            assertEquals(2, doc.numberOfPages)
            val first = doc.getPage(0).mediaBox
            val second = doc.getPage(1).mediaBox
            assertTrue("wide image gets a landscape page", first.width > first.height)
            assertTrue("tall image gets a portrait page", second.height > second.width)
        }
    }

    @Test fun compressionShrinksImageHeavyPdf() = runTest {
        val input = TestPdfs.imagePdf(tmp.newFile("photo.pdf"))
        val out = out("small.pdf")
        val result = PdfCompressor.compress(input, out, CompressionLevel.RECOMMENDED)
        assertTrue("expected a smaller file, got ${result.compressedBytes} from ${result.originalBytes}", result.compressedBytes < result.originalBytes / 2)
        assertEquals(1, result.imagesRecompressed)
        PDDocument.load(out).use { assertEquals(1, it.numberOfPages) }
    }

    @Test fun compressionNeverMakesFilesBigger() = runTest {
        val out = out("text_compressed.pdf")
        val result = PdfCompressor.compress(a, out, CompressionLevel.EXTREME)
        assertTrue(result.compressedBytes <= result.originalBytes)
        assertEquals(listOf("Alpha 1", "Alpha 2", "Alpha 3"), TestPdfs.pageTexts(out))
    }

    private fun String.withoutSpaces() = replace(Regex("\\s"), "")
}
