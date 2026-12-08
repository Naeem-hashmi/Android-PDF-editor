package com.naeemhashmi.pdfeditor.core.document

import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SafeDocumentSaveTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun backupFailureNeverOpensOrTruncatesTheOriginal() = runBlocking {
        val original = folder.newFile().apply { writeText("original") }
        val replacement = folder.newFile().apply { writeText("edited") }
        var opened = false
        try {
            overwriteWithBackup(original, replacement, { throw IOException("No backup space") }, {
                opened = true; original.outputStream()
            })
            fail("Backup failure must stop the save")
        } catch (_: IOException) { }
        assertFalse(opened)
        assertEquals("original", original.readText())
    }

    @Test fun failedProviderWriteRestoresOriginalFromTheImmutableRecoverySource() = runBlocking {
        val original = folder.newFile().apply { writeText("original") }
        val destination = folder.newFile().apply { writeText("original") }
        val replacement = folder.newFile().apply { writeText("edited") }
        var backedUp = false
        var opens = 0
        try {
            overwriteWithBackup(original, replacement, { backedUp = true }, {
                assertTrue(backedUp)
                if (++opens == 1) object : OutputStream() {
                    override fun write(value: Int) { destination.writeText("partial"); throw IOException("Provider failed") }
                } else destination.outputStream()
            })
            fail("The write failure must be reported")
        } catch (_: IOException) { }
        assertEquals("original", destination.readText())
        assertEquals(2, opens)
    }
}
