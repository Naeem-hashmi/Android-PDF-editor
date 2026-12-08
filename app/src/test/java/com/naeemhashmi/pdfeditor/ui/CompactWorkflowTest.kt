package com.naeemhashmi.pdfeditor.ui

import androidx.compose.foundation.layout.fillMaxSize
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.storage.*
import com.naeemhashmi.pdfeditor.core.update.*
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import com.naeemhashmi.pdfeditor.ui.common.MenuAction
import com.naeemhashmi.pdfeditor.ui.tasks.PageState
import com.naeemhashmi.pdfeditor.ui.tasks.PageResultFilter
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CompactWorkflowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    @Test fun selectorsExposeOutsideCloseAndSelectedRadioState() {
        var selected by androidx.compose.runtime.mutableStateOf("Gemini")
        compose.setContent { com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme {
            com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Provider",selected,listOf("Gemini","OpenRouter"),{ selected = it }) { it }
        } }
        compose.onNodeWithText("Gemini").performClick()
        compose.onNodeWithText("OpenRouter").assertExists()
        compose.onNode(hasText("Gemini") and isSelected()).assertExists()
        compose.onNodeWithContentDescription("Outside menu. Double tap to close").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
        compose.onNodeWithText("OpenRouter").assertDoesNotExist()
        compose.onNodeWithText("Gemini").performClick()
        compose.onNodeWithText("OpenRouter").performClick()
        compose.onNodeWithText("OpenRouter").assertExists()
        compose.onNodeWithContentDescription("Close menu").assertDoesNotExist()
        assertEquals("OpenRouter",selected)
    }
    @Test fun fileSourcesUseCompactLabelsAndSelectableTabs() {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val model = AppViewModel(app)
        compose.setContent { com.naeemhashmi.pdfeditor.ui.files.FilesScreen(model,{}, { _,_ -> }) }
        compose.onNodeWithText("Saved").assertIsSelected()
        compose.onNodeWithText("Recent").performClick().assertIsSelected()
        compose.onNodeWithText("Indexed documents on phone").assertDoesNotExist()
        compose.onNodeWithText("On phone").assertExists()
    }
    @Test fun compactDownloadNumbersRetainFullAccessibleDetails() {
        val value = DownloadProgress(2_000_000,10_000_000,20_000)
        assertEquals("2.0 / 10.0 MB",value.compactAmount())
        assertEquals("1m 20s",value.compactEta())
        assertTrue(value.accessibleSummary().contains("8.0 MB remaining"))
        assertTrue(value.accessibleSummary().contains("1 minutes 20 seconds"))
        assertEquals("Estimating…",DownloadProgress(0,null,0).compactEta())
    }
    @Test fun filtersDistinguishSavedEmptyFailedAndPendingPages() {
        val pages = listOf(PageState(0,true,null),PageState(1,true,null,true),PageState(2,false,"HTTP 403"),PageState(3,false,null))
        assertEquals(listOf(0,1),pages.filter(PageResultFilter.SAVED::matches).map { it.index })
        assertEquals(listOf(1),pages.filter(PageResultFilter.EMPTY::matches).map { it.index })
        assertEquals(listOf(2),pages.filter(PageResultFilter.FAILED::matches).map { it.index })
        assertEquals(listOf(3),pages.filter(PageResultFilter.PENDING::matches).map { it.index })
    }
    @Test fun rawDirectoriesAreRecognizedRegardlessOfDeclaredMime() {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val directory = folder.newFolder("Notes")
        assertEquals(Uri.fromFile(directory),directoryForOpening(app,Uri.fromFile(directory),"application/octet-stream"))
        val file = folder.newFile("notes.txt")
        assertNull(directoryForOpening(app,Uri.fromFile(file),"text/plain"))
    }
    @Test fun pdfDefaultsPersistTogetherAcrossSettingsInstances() {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val settings = AppSettings(app);settings.setPdfSinglePage(true);settings.setPdfInverted(true)
        val loaded = AppSettings(app)
        assertTrue(loaded.pdfSinglePage.value);assertTrue(loaded.pdfInverted.value)
        settings.setPdfSinglePage(false);settings.setPdfInverted(false)
    }
    @Test fun menuUsesPopupWithExplicitOutsideAndCrossDismissal() {
        var show by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent { if (show) ActionDialog("Document options",{ show = false }) { MenuAction("Edit file",{}) } else Text("Closed") }
        compose.onNodeWithText("Edit file").assertExists()
        compose.onNode(isPopup()).assertExists()
        compose.onNodeWithContentDescription("Outside menu. Double tap to close").assertHasClickAction()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onNodeWithText("Closed").assertExists()
    }
    @Test fun addPagesCrossReplacesTheFabAndDoesNotLeakItsOrigin() {
        var external by androidx.compose.runtime.mutableStateOf(false)
        compose.setContent {
            com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomEnd)) {
                        com.naeemhashmi.pdfeditor.ui.common.AddPagesButton {}
                    }
                    if (external) ActionDialog("External file",{ external = false },anchorToTrigger = false) { Text("Choose a file") }
                }
            }
        }
        val before = compose.onNodeWithContentDescription("Add pages").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithContentDescription("Add pages").performClick()
        val close = compose.onNodeWithContentDescription("Close menu").fetchSemanticsNode().boundsInRoot
        assertEquals(before.center.x,close.center.x,8f);assertEquals(before.center.y,close.center.y,8f)
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.runOnIdle { external = true }
        assertTrue(compose.onNodeWithContentDescription("Close menu").fetchSemanticsNode().boundsInRoot.top < before.top)
    }

}
