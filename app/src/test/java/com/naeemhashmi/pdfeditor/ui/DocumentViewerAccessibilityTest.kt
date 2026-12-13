package com.naeemhashmi.pdfeditor.ui

import android.net.Uri
import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.sharedTextDocument
import com.naeemhashmi.pdfeditor.core.document.DocumentBlock
import com.naeemhashmi.pdfeditor.core.document.DocumentRole
import com.naeemhashmi.pdfeditor.ui.document.DocumentContent
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DocumentViewerAccessibilityTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    @Test fun documentExposesHeadingsAndLinksAndCanJumpAcrossLongContent() {
        var opened: String? = null
        val handler = object : UriHandler {
            override fun openUri(uri: String) { opened = uri }
        }
        val content = listOf(
            DocumentBlock("Introduction", DocumentRole.HEADING),
            DocumentBlock("Reference", DocumentRole.LINK, "https://example.com"),
        ) + List(300) { DocumentBlock("Paragraph ${it + 1}") } +
            DocumentBlock("Appendix", DocumentRole.HEADING)

        compose.setContent {
            PdfEditorTheme {
                CompositionLocalProvider(LocalUriHandler provides handler) { DocumentContent(content) }
            }
        }
        compose.onNodeWithText("Introduction").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Link: Reference").assertHasClickAction().performClick()
        compose.runOnIdle { assertEquals("https://example.com", opened) }
        compose.onNodeWithText("Go to section").performClick()
        compose.onNodeWithText("Appendix").performClick()
        compose.onNodeWithText("Appendix").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test fun flowDocumentsDoNotInventPageNavigation() {
        val blocks = listOf(DocumentBlock("a".repeat(4000)), DocumentBlock("b".repeat(4000)))
        compose.setContent { PdfEditorTheme { DocumentContent(blocks) } }
        compose.onNodeWithText("Next").assertDoesNotExist()
        compose.onNodeWithText("Previous").assertDoesNotExist()
    }

    @Test fun presentationShowsOneSlideAndHasCenteredSlideNavigation() {
        val blocks = listOf(DocumentBlock("Slide 1 of 2", DocumentRole.HEADING), DocumentBlock("First slide content"),
            DocumentBlock("Slide 2 of 2", DocumentRole.HEADING), DocumentBlock("Second slide content"))
        compose.setContent { PdfEditorTheme { DocumentContent(blocks, format = com.naeemhashmi.pdfeditor.core.document.DocumentFormat.POWERPOINT) } }
        compose.onNodeWithText("First slide content").assertExists()
        compose.onNodeWithText("Second slide content").assertDoesNotExist()
        compose.onNodeWithContentDescription("Next slide").performClick()
        compose.onNodeWithText("2 / 2").assertExists()
        compose.onNodeWithText("Second slide content").assertExists()
    }

    @Test fun tableProvidesCollectionAndCellCoordinates() {
        val cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0, 0, 0, 1, 2)
        val blocks = listOf(DocumentBlock("First cell", cell = cell), DocumentBlock("Second cell", cell = cell.copy(column = 1)))
        compose.setContent { PdfEditorTheme { DocumentContent(blocks) } }
        compose.onNodeWithText("First cell").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
        compose.onNodeWithText("Second cell").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))
    }

    @Test fun sharedCodeTextKeepsItsFormatForTheSourceEditor() {
        for ((mime, extension) in listOf("application/json" to "json", "text/css" to "css", "text/javascript" to "js", "application/javascript" to "js", "TEXT/JAVASCRIPT ; charset=UTF-8" to "js")) {
            val incoming = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_TEXT, "source content")
            assertEquals(extension, sharedTextDocument(incoming)?.extension)
            assertEquals("source content", sharedTextDocument(incoming)?.content)
        }
    }

    @Test fun AndroidTextSharesPreservePlainTextAndPreferExplicitHtml() {
        val plain = Intent(Intent.ACTION_SEND).setType("text/html").putExtra(Intent.EXTRA_TEXT, "2 < 3")
        assertEquals("txt", sharedTextDocument(plain)?.extension)
        assertEquals("2 < 3", sharedTextDocument(plain)?.content)
        plain.putExtra(Intent.EXTRA_HTML_TEXT, "<h1>Heading</h1>")
        assertEquals("html", sharedTextDocument(plain)?.extension)
        assertEquals("<h1>Heading</h1>", sharedTextDocument(plain)?.content)
    }

    @Test fun incomingDocumentsCanBeChosenAndReadInTheInternalViewer() {
        val app = AppViewModel(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        val first = folder.newFile("notes.txt").apply { writeText("Notes from the file.") }
        val second = folder.newFile("detail.html").apply { writeText("<h1>Document details</h1><p>Body content</p>") }
        app.receive(IncomingFiles(listOf(Uri.fromFile(first), Uri.fromFile(second)), FileKind.OFFICE, listOf(first.name, second.name)))

        compose.setContent { PdfEditorTheme { AppNavigation(app) } }
        compose.onNodeWithText("Choose a file").assertExists()
        compose.onNodeWithText("detail.html").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Document details").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Document details").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Body content").assertExists()
    }
}
