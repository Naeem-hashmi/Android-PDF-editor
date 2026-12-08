package com.naeemhashmi.pdfeditor.ui

import android.content.Intent
import android.net.Uri
import com.naeemhashmi.pdfeditor.ui.common.fileShareIntent
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FileSharingTest {
    @Test fun multipleFilesHaveStreamsClipDataAndReadGrants() {
        val uris = listOf(Uri.parse("content://documents/1"), Uri.parse("content://documents/2"))
        val intent = fileShareIntent(uris, listOf("application/pdf", "text/plain"))
        assertEquals(Intent.ACTION_SEND_MULTIPLE, intent.action)
        assertEquals("*/*", intent.type)
        assertEquals(uris, intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals(2, intent.clipData!!.itemCount)
        assertEquals(uris[1], intent.clipData!!.getItemAt(1).uri)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun duplicatesDoNotCreateDuplicateAttachmentsAndEmptySelectionIsRejected() {
        val uri = Uri.parse("content://documents/1")
        assertEquals(Intent.ACTION_SEND, fileShareIntent(listOf(uri, uri), listOf("application/pdf")).action)
        assertThrows(IllegalArgumentException::class.java) { fileShareIntent(emptyList(), emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { fileShareIntent(listOf(Uri.parse("file:///private/file.pdf")), listOf("application/pdf")) }
    }
}
