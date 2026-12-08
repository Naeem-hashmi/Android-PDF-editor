package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.core.TestPdfs
import com.naeemhashmi.pdfeditor.core.storage.PickedFile
import com.naeemhashmi.pdfeditor.ui.tools.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OcrExportChoiceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()
    @Test fun textSelectionClearsSearchablePdfAndUpdatesTheActualAction() {
        val app = ApplicationProvider.getApplicationContext<PdfEditorApp>()
        val pdf = TestPdfs.textPdf(folder.newFile("sample.pdf"),1)
        val vm = ToolViewModel(app,Tool.PDF_TO_TEXT)
        vm.pdfs += PdfItem(1,PickedFile(pdf,pdf.name,pdf.length()),1,false)
        val host = ToolHost(AppViewModel(app),{}, {})
        compose.setContent { ExtractTextScreen(host,vm,Tool.PDF_TO_TEXT) }
        compose.onNodeWithText("Document language").assertDoesNotExist()
        compose.onNodeWithText("Export options").performClick()
        compose.onNodeWithText("Searchable PDF (offline)").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Make searchable PDF").assertExists()
        compose.onNodeWithText("Text file (.txt)").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithText("Searchable PDF (offline)").assertIsNotSelected()
        compose.onNodeWithText("Make searchable PDF").assertDoesNotExist()
        compose.onNodeWithText("Extract text").assertExists()
    }
}
