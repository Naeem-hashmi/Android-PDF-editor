package com.naeemhashmi.pdfeditor.core.ocr

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BundledModelTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun compressedStreamsProduceTheOriginalModelAndRepairSameLengthDamage() {
        val original = "Original OCR model bytes".toByteArray()
        val compressed = ByteArrayOutputStream().also { bytes ->
            GZIPOutputStream(bytes).use { it.write(original) }
        }.toByteArray()
        val target = folder.newFile()
        target.writeBytes(ByteArray(original.size))
        materializeBundledModel(target) { GZIPInputStream(compressed.inputStream()) }
        assertArrayEquals(original, target.readBytes())
        val timestamp = target.lastModified()
        materializeBundledModel(target) { GZIPInputStream(compressed.inputStream()) }
        assertEquals(timestamp, target.lastModified())
        assertArrayEquals(original, target.readBytes())
    }

    @Test fun failedCopyKeepsThePreviousModelAndRemovesTemporaryFiles() {
        val target = folder.newFile("model.traineddata").apply { writeText("Previous model") }
        var opens = 0
        assertThrows(IOException::class.java) {
            materializeBundledModel(target) {
                opens++
                if (opens == 2) throw IOException("Read failed")
                "Updated model".byteInputStream()
            }
        }
        assertEquals("Previous model", target.readText())
        assertEquals(listOf(target.name), folder.root.listFiles().orEmpty().map { it.name })
    }
}
