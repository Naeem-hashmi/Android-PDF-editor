package com.naeemhashmi.pdfeditor.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.ui.document.DocumentFile
import com.naeemhashmi.pdfeditor.ui.document.DocumentViewerScreen
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows

@RunWith(RobolectricTestRunner::class)
class SourceSaveAsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    @Test fun saveAsWritesAndOpensTheNewCopyWithoutChangingOriginal() {
        val original = folder.newFile("original.txt").apply { writeText("Original") }
        val copy = folder.newFile("copy.txt")
        var opened: DocumentFile? = null
        compose.setContent { DocumentViewerScreen(DocumentFile(Uri.fromFile(original),original.name,"text/plain"),DocumentFormat.TEXT,{}, { opened = it }) }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Original").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Document options").performClick()
        compose.onNodeWithText("Edit file").performClick()
        compose.onNodeWithText("Text source").performTextReplacement("Changed copy")
        compose.onNodeWithContentDescription("Save as").assertDoesNotExist()
        compose.onNodeWithContentDescription("Document options").performClick()
        compose.onNodeWithText("Save as").performScrollTo().performClick()
        val shadow = Shadows.shadowOf(compose.activity)
        val request = shadow.nextStartedActivityForResult
        compose.runOnIdle { shadow.receiveResult(request.intent,Activity.RESULT_OK,Intent().setData(Uri.fromFile(copy))) }
        compose.waitUntil(10000) { opened != null }
        assertEquals("Original",original.readText())
        assertEquals("Changed copy",copy.readText())
        assertEquals(Uri.fromFile(copy),opened!!.uri)
    }
}
