package com.naeemhashmi.pdfeditor.core.storage

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
class DeviceFolderTest {
    @Test fun selectedFoldersListDirectoriesAndUnindexedFilesUsingProviderUris() = runBlocking {
        val provider = object : ContentProvider() {
            override fun onCreate() = true
            override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
                assertTrue(uri.toString().endsWith("/children"))
                return MatrixCursor(projection!!).apply {
                    addRow(arrayOf<Any>("root:Notes", "Notes", DocumentsContract.Document.MIME_TYPE_DIR, 0L, 1L))
                    addRow(arrayOf<Any>("root:code.json", "code.json", "application/json", 42L, 2L))
                }
            }
            override fun getType(uri: Uri) = "application/json"
            override fun insert(uri: Uri, values: ContentValues?): Uri? = null
            override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
            override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
        }
        ShadowContentResolver.registerProviderInternal("pagewell.test.files", provider)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val root = Uri.parse("content://pagewell.test.files/tree/root%3A")
        val files = DeviceFiles.listFolder(context, root, null)
        assertEquals(listOf("Notes", "code.json"), files.map { it.name })
        assertEquals(DocumentsContract.Document.MIME_TYPE_DIR, files[0].mimeType)
        assertEquals("root:code.json", DocumentsContract.getDocumentId(Uri.parse(files[1].uri)))
        assertEquals(42L, files[1].sizeBytes)
    }
}
