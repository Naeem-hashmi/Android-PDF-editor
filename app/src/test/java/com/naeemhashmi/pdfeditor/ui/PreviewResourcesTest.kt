package com.naeemhashmi.pdfeditor.ui

import android.net.Uri
import com.naeemhashmi.pdfeditor.ui.document.*
import com.naeemhashmi.pdfeditor.core.storage.isDirectoryMime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PreviewResourcesTest {
    @Test fun offlinePreviewAllowsInlineAndScopedAssetsButBlocksRemoteAndDeviceFiles() {
        assertEquals(PreviewResource.INLINE, previewResource(Uri.parse("data:image/png;base64,AA=="),false))
        assertEquals(PreviewResource.LOCAL, previewResource(Uri.parse("https://pagewell.local/style.css"),false))
        for (address in listOf("https://example.com/a", "http://example.com/a", "file:///sdcard/key", "content://private/key", "javascript:alert(1)"))
            assertEquals(PreviewResource.BLOCKED,previewResource(Uri.parse(address),false))
        assertEquals(PreviewResource.ONLINE,previewResource(Uri.parse("https://example.com/style.css"),true))
        assertEquals(PreviewResource.BLOCKED,previewResource(Uri.parse("https://user:pass@example.com/a"),true))
    }
    @Test fun folderAliasesAreRecognizedWithoutMisclassifyingDocuments() {
        for (mime in listOf("vnd.android.document/directory","inode/directory","resource/folder","application/x-directory")) assertTrue(isDirectoryMime(mime))
        assertFalse(isDirectoryMime("application/pdf"))
        assertFalse(isDirectoryMime("application/vnd.openxmlformats-officedocument.presentationml.presentation"))
    }
}
