package com.naeemhashmi.pdfeditor.ui

import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.ui.files.FilesScreen
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class FolderTabRaceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    class SlowFolderProvider : ContentProvider() {
        companion object { var started = CountDownLatch(1);var gate = CountDownLatch(1) }
        override fun onCreate() = true
        override fun query(uri: Uri,projection: Array<out String>?,selection: String?,args: Array<out String>?,sort: String?): android.database.Cursor {
            val columns = projection ?: arrayOf("mime_type")
            if (!uri.path.orEmpty().endsWith("children")) { started.countDown();check(gate.await(10,TimeUnit.SECONDS)) }
            return MatrixCursor(columns).apply { addRow(columns.map { when (it) {
                "mime_type" -> if (uri.path.orEmpty().endsWith("children")) "text/plain" else "vnd.android.document/directory"
                "document_id" -> "child"
                "_display_name" -> "inside-slow-folder.txt"
                "_size","last_modified" -> 0
                else -> null
            } }.toTypedArray()) }
        }
        override fun getType(uri: Uri) = "application/octet-stream"
        override fun insert(uri: Uri,values: ContentValues?): Uri? = null
        override fun update(uri: Uri,values: ContentValues?,selection: String?,args: Array<out String>?) = 0
        override fun delete(uri: Uri,selection: String?,args: Array<out String>?) = 0
    }
    @Test fun delayedDirectoryResolutionBelongsToTheTabWhereItWasRequested() {
        SlowFolderProvider.started = CountDownLatch(1);SlowFolderProvider.gate = CountDownLatch(1)
        Robolectric.buildContentProvider(SlowFolderProvider::class.java).create("com.pagewell.slowfolder").get()
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val uri = Uri.parse("content://com.pagewell.slowfolder/document/folder")
        app.recentFiles.add(uri,"slow.folder","application/octet-stream",0)
        val model = AppViewModel(app)
        try {
            compose.setContent { FilesScreen(model,{}, { _,_ -> }) }
            compose.onNodeWithText("Recent").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("slow.folder").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("slow.folder").performClick()
            compose.waitUntil(5000) { SlowFolderProvider.started.count == 0L }
            compose.onNodeWithText("Saved").performClick()
            SlowFolderProvider.gate.countDown()
            compose.waitForIdle()
            compose.onNodeWithText("Saved").assertIsSelected()
            compose.onNodeWithText("inside-slow-folder.txt").assertDoesNotExist()
            compose.onNodeWithText("Recent").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("inside-slow-folder.txt").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Recent").assertIsSelected()
        } finally { SlowFolderProvider.gate.countDown();app.recentFiles.remove(uri.toString()) }
    }
}
