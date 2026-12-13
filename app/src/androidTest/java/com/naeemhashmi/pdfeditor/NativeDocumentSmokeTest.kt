package com.naeemhashmi.pdfeditor

import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.mutableStateOf
import androidx.activity.enableEdgeToEdge
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.naeemhashmi.pdfeditor.core.document.DocumentFormat
import com.naeemhashmi.pdfeditor.core.ocr.TesseractOcrEngine
import com.naeemhashmi.pdfeditor.core.render.PdfPageRenderer
import com.naeemhashmi.pdfeditor.ui.document.configureLocalPreview
import com.naeemhashmi.pdfeditor.ui.document.localPreviewHtml
import com.naeemhashmi.pdfeditor.ui.viewer.ViewerScreen
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real framework/native-library checks on the GitHub emulator matrix; no Robolectric shadows. */
@RunWith(AndroidJUnit4::class)
class NativeDocumentSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun readerEditingSettingsAndAdaptiveNavigationAreAccessible() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync { compose.activity.enableEdgeToEdge() }
        val app = context.applicationContext as PdfEditorApp
        val id = "visual-qa-fixture"
        app.tasks.repo.add(com.naeemhashmi.pdfeditor.core.tasks.TaskRecord(id,
            com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec("PDF_TO_TEXT","Sample OCR result","","AUTO","ENGLISH","READER","sample",com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig(com.naeemhashmi.pdfeditor.core.ai.AiProvider.GEMINI,"models/sample-fixture")),
            com.naeemhashmi.pdfeditor.core.tasks.TaskStatus.FAILED,error = "Sample OCR failure"))
        com.naeemhashmi.pdfeditor.core.reader.ReaderStore(app.tasks.repo.dir(id)).save(
            com.naeemhashmi.pdfeditor.core.text.ExtractedPage(0,listOf(
                com.naeemhashmi.pdfeditor.core.text.TextBlock.Heading("Sample heading",1),
                com.naeemhashmi.pdfeditor.core.text.TextBlock.Paragraph("Sample document text for accessibility and layout verification.")),
                com.naeemhashmi.pdfeditor.core.text.TextSource.OCR),4)
        val fixtureStore = com.naeemhashmi.pdfeditor.core.reader.ReaderStore(app.tasks.repo.dir(id))
        fixtureStore.save(com.naeemhashmi.pdfeditor.core.text.ExtractedPage(1,emptyList(),com.naeemhashmi.pdfeditor.core.text.TextSource.EMPTY),4)
        File(app.tasks.repo.dir(id),"ai-status").apply { mkdirs() }.let { File(it,"2.json").writeText("""{"page":2,"error":"Sample OCR failure"}""") }
        val model = com.naeemhashmi.pdfeditor.ui.AppViewModel(app)
        val surface = mutableStateOf("reader")
        val previousSpeech = com.naeemhashmi.pdfeditor.core.speech.SpeechPreferences(context).read()
        com.naeemhashmi.pdfeditor.core.speech.SpeechPreferences(context).save(com.naeemhashmi.pdfeditor.core.speech.SpeechOptions(engine = InstrumentationRegistry.getInstrumentation().context.packageName,voice = "test-en",language = "en-US"))
        var createdNoteId: String? = null
        val previousAi = com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).savedConfig()
        val previousAiEnabled = com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).enabled()
        val fixtureClient = com.naeemhashmi.pdfeditor.core.ai.AiOcrClient { _,_,_,body ->
            if (body == null) """{"models":[{"name":"models/sample-vision-a","displayName":"Sample vision A","outputTokenLimit":8192,"supportedGenerationMethods":["generateContent"]},{"name":"models/sample-vision-b","displayName":"Sample vision B","supportedGenerationMethods":["generateContent"]}]}"""
            else {
                val parts = org.json.JSONObject(body).getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
                val ids = (0 until parts.length()).mapNotNull { Regex("^Page (\\d+)$").matchEntire(parts.getJSONObject(it).optString("text"))?.groupValues?.get(1)?.toInt() }
                val pages = org.json.JSONArray().apply { ids.forEach { put(org.json.JSONObject().put("number",it).put("text","PAGEWELL 123")) } }
                org.json.JSONObject().put("candidates",org.json.JSONArray().put(org.json.JSONObject().put("finishReason","STOP").put("content",org.json.JSONObject().put("parts",org.json.JSONArray().put(org.json.JSONObject().put("text",org.json.JSONObject().put("pages",pages).toString())))))).toString()
            }
        }
        compose.setContent {
            com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme(dynamicColor = false) {
                when (surface.value) {
                    "table" -> androidx.compose.material3.Surface { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().windowInsetsPadding(androidx.compose.foundation.layout.WindowInsets.safeDrawing).padding(16.dp)) {
                        androidx.compose.material3.Text("Document table sample")
                        com.naeemhashmi.pdfeditor.ui.document.DocumentContent(listOf(
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Student",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,0,0,3,3,header = true)),
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Language",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,0,1,3,3,header = true)),
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Status",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,0,2,3,3,header = true)),
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Ada",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,1,0,3,3,rowSpan = 2)),
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Urdu",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,1,1,3,3)),
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Saved",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,1,2,3,3)),
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("English",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,2,1,3,3)),
                            com.naeemhashmi.pdfeditor.core.document.DocumentBlock("Reviewed",cell = com.naeemhashmi.pdfeditor.core.document.DocumentCell(0,2,2,3,3))
                        ),androidx.compose.ui.Modifier.weight(1f),showControls = false)
                    }
                    }
                    "reader" -> com.naeemhashmi.pdfeditor.ui.reader.ReaderScreen(model,id) {}
                    "tasks" -> com.naeemhashmi.pdfeditor.ui.tasks.TasksScreen(model,{})
                    "files" -> com.naeemhashmi.pdfeditor.ui.files.FilesScreen(model,{}, { _,_ -> })
                    "settings" -> com.naeemhashmi.pdfeditor.ui.settings.SettingsScreen(model,{}, {},aiClient = fixtureClient)
                    else -> com.naeemhashmi.pdfeditor.ui.AppNavigation(model)
                }
            }
        }
        fun capture(name: String) {
            compose.waitForIdle()
            // Semantics can settle before RenderThread presents the updated toolbar.
            val committed = CountDownLatch(1)
            compose.runOnIdle {
                val decor = compose.activity.window.decorView
                decor.viewTreeObserver.registerFrameCommitCallback { committed.countDown() }
                decor.invalidate()
            }
            assertTrue("The capture frame did not commit", committed.await(5,TimeUnit.SECONDS))
            // Gradle removes the app after connected tests; shell-owned captures survive it.
            fun shell(command: String) {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(
                    InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
                ).use { output -> check(output.readBytes().isEmpty()) { "Capture command failed: $command" } }
            }
            // executeShellCommand runs one executable; it does not interpret && or pipes.
            shell("mkdir -p /sdcard/Download/PagewellVisual")
            shell("screencap -p /sdcard/Download/PagewellVisual/$name.png")
        }
        try {
            compose.onNodeWithText("Sample heading").assertExists()
            compose.onNodeWithContentDescription("Editing mode").assertDoesNotExist()
            compose.onNodeWithTag("reader_content").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width*0.8f,height*0.85f),androidx.compose.ui.geometry.Offset(width*0.2f,height*0.85f),400) }
            compose.onNodeWithContentDescription("Next page").assert(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"Page 2 of 4"))
            compose.onNodeWithTag("reader_content").performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width*0.2f,height*0.85f),androidx.compose.ui.geometry.Offset(width*0.8f,height*0.85f),400) }
            compose.onNodeWithText("Sample heading").assertExists()
            capture("01-reader")
            val menuBounds = compose.onNodeWithContentDescription("Reader options").fetchSemanticsNode().boundsInRoot
            compose.onNodeWithContentDescription("Reader options").performClick()
            compose.onNodeWithContentDescription("Outside menu. Double tap to close").assertHasClickAction()
            compose.onNodeWithContentDescription("Close menu").assertIsDisplayed()
            val closeBounds = compose.onNodeWithContentDescription("Close menu").fetchSemanticsNode().boundsInRoot
            assertEquals(menuBounds.center.x,closeBounds.center.x,8f)
            assertEquals(menuBounds.center.y,closeBounds.center.y,8f)
            capture("09-reader-menu")
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            // Compose exposes virtual accessibility nodes; its provider does not implement
            // findAccessibilityNodeInfosByText. Traverse the actual active-window tree.
            fun activeText(): List<String> {
                val result = mutableListOf<String>()
                fun visit(node: android.view.accessibility.AccessibilityNodeInfo) {
                    node.text?.toString()?.let(result::add)
                    node.contentDescription?.toString()?.let(result::add)
                    repeat(node.childCount) { index -> node.getChild(index)?.let(::visit) }
                }
                automation.rootInActiveWindow?.let(::visit)
                return result
            }
            compose.waitUntil(15000) { "Edit file" in activeText() }
            assertFalse("Background content must not enter the active menu window: ${activeText()}","Sample heading" in activeText())
            compose.onNodeWithText("Reading options").performScrollTo().performClick()
            compose.onNodeWithContentDescription("Smaller text").assertExists()
            compose.onNodeWithContentDescription("Larger text").assertExists()
            compose.onNodeWithContentDescription("Larger text").performClick()
            compose.onNodeWithContentDescription("Larger text").assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"Text size 20"))
            capture("10-reader-controls")
            compose.onNodeWithContentDescription("Close menu").performClick()
            compose.onNodeWithContentDescription("Reader options").performClick()
            compose.onNodeWithText("Page results and retry").performScrollTo().performClick()
            compose.onNodeWithText("Saved").assertExists()
            compose.onNodeWithText("Pending").assertExists()
            compose.onNodeWithText("No text").assertExists()
            capture("13-page-results")
            compose.onNodeWithText("Failed").performClick()
            compose.onNodeWithText("Page 3: Failed").assertExists()
            compose.onNodeWithText("Page 1: Saved").assertDoesNotExist()
            capture("14-failed-pages")
            compose.onNodeWithContentDescription("Close menu").performClick()
            compose.onNodeWithContentDescription("Next page").performClick()
            compose.onNodeWithContentDescription("Next page").performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Retry page 3").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Retry page 3").assertIsEnabled()
            capture("15-page-retry")
            compose.onNodeWithContentDescription("Previous page").performClick()
            compose.onNodeWithContentDescription("Previous page").performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Sample heading").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Edit file").performClick()
            compose.onNodeWithContentDescription("Editing mode").assertExists()
            compose.onNodeWithContentDescription("Save changes").assertExists()
            compose.onNodeWithContentDescription("Text view").assertExists()
            compose.onNodeWithContentDescription("Edit file").assertDoesNotExist()
            compose.onNodeWithContentDescription("Save as").assertDoesNotExist()
            compose.onNodeWithText("Sample OCR result").assertIsDisplayed()
            val titleBounds = compose.onNodeWithText("Sample OCR result").fetchSemanticsNode().boundsInRoot
            assertTrue("Editor title must retain visible bounds",titleBounds.width > 0 && titleBounds.height > 0)
            capture("02-editor")
            compose.onNodeWithContentDescription("Reader options").performClick()
            compose.onNodeWithText("Edit file").assertDoesNotExist()
            compose.onNodeWithText("Text view").assertExists()
            compose.onNodeWithText("Save as").assertExists()
            compose.onNodeWithContentDescription("Close menu").performClick()
            compose.onNodeWithContentDescription("Editing mode").performClick()
            compose.onNodeWithText("Normal").assertIsSelected()
            capture("16-editing-modes")
            compose.onNodeWithContentDescription("Close menu").performClick()
            compose.runOnIdle { surface.value = "settings" }
            capture("03-settings")
            compose.onNodeWithText("Documents").performClick()
            capture("04-document-defaults")
            compose.onNodeWithContentDescription("Back to settings").performClick()
            compose.onNodeWithText("Text recognition (OCR)").performClick()
            compose.onNodeWithText("AI provider and model").performClick()
            capture("18-ai-overview")
            compose.onNodeWithText("OCR diagnostics").performClick()
            capture("19-diagnostics")
            compose.onNodeWithContentDescription("Back to AI OCR").performClick()
            compose.onNodeWithText("Model setup and testing").performClick()
            capture("05-ai-setup")
            compose.onNodeWithText("Provider").performClick()
            compose.onNodeWithContentDescription("Outside menu. Double tap to close").assertHasClickAction()
            compose.onNodeWithText("OpenRouter").assertExists()
            compose.waitUntil(15000) { "OpenRouter" in activeText() }
            assertFalse("Selector must exclude underlying settings",activeText().any { it.startsWith("Default:") })
            capture("17-provider-menu")
            compose.onNodeWithContentDescription("Outside menu. Double tap to close").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
            compose.onNodeWithText("OpenRouter").assertDoesNotExist()
            compose.onNodeWithText("Batch and images").performScrollTo().performClick()
            compose.onNodeWithText("Recover failed batches").performScrollTo()
            capture("20-batch-recovery-settings")
            compose.onNodeWithContentDescription("Back to model setup").performClick()
            com.naeemhashmi.pdfeditor.core.ai.ProviderKeyVault(context).save(com.naeemhashmi.pdfeditor.core.ai.AiProvider.GEMINI,"synthetic-instrumentation-only")
            compose.onNodeWithContentDescription("Back to AI OCR").performClick()
            compose.onNodeWithText("Model setup and testing").performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("OCR model").fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) } }
            compose.onNodeWithText("OCR model").performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Sample vision A").fetchSemanticsNodes().isNotEmpty() }
            capture("21-model-discovery")
            compose.onNodeWithText("Sample vision A").performClick()
            compose.onNodeWithText("Continue to model test").performScrollTo().performClick()
            compose.onNodeWithText("Batch and images").performScrollTo().performClick()
            compose.onNodeWithText("Pages per request").performScrollTo().performClick()
            compose.onNodeWithText("10 pages").performClick()
            compose.onNodeWithContentDescription("Back to model setup").performClick()
            compose.onNodeWithText("Test OCR").performScrollTo().performClick()
            compose.waitUntil(20000) { compose.onAllNodesWithText("OCR test passed for 10 pages",substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().performClick()
            compose.waitUntil(15000) { com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).activeConfig()?.pagesPerRequest == 10 }
            compose.waitUntil(15000) { runCatching { compose.onNodeWithText("Applied").assertIsDisplayed();true }.getOrDefault(false) }
            compose.onNodeWithText("Applied").assertIsDisplayed().assertIsNotEnabled()
            capture("22-model-test-applied")
            compose.runOnIdle { surface.value = "reader" }
            compose.onNodeWithContentDescription("Reader options").performClick()
            compose.onNodeWithText("Recognition method").performScrollTo().performClick()
            compose.waitUntil(15000) { compose.onAllNodesWithText("Offline OCR").fetchSemanticsNodes().isNotEmpty() }
            capture("26-recognition-method")
            compose.onNodeWithContentDescription("Close menu").performClick()
            compose.runOnIdle { surface.value = "home" }
            val expanded = context.resources.configuration.screenWidthDp >= 600
            compose.onNodeWithTag(if (expanded) "primary_navigation_rail" else "primary_navigation_bar").assertExists()
            capture("06-home")
            compose.onNodeWithText("Notes").performClick()
            capture("23-notes")
            compose.onNodeWithContentDescription("Create note").performClick()
            compose.onNodeWithText("Title").performTextInput("Native note fixture")
            compose.onNodeWithText("Note text").performTextInput("A saved reading note for native accessibility verification.")
            capture("24-note-editor")
            compose.onNodeWithContentDescription("Save note").performClick()
            compose.waitUntil(15000) { app.notes.notes.value.any { it.title == "Native note fixture" } }
            compose.waitUntil(15000) { compose.onAllNodesWithContentDescription("Save note").fetchSemanticsNodes().isEmpty() }
            createdNoteId = app.notes.notes.value.first { it.title == "Native note fixture" }.id
            com.naeemhashmi.pdfeditor.core.speech.SpeechPreferences(context).save(com.naeemhashmi.pdfeditor.core.speech.SpeechOptions(engine = InstrumentationRegistry.getInstrumentation().context.packageName,voice = "test-en",language = "en-US"))
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Read aloud").performScrollTo().performClick()
            compose.waitUntil(30000) { compose.onAllNodesWithText("English (United States)",substring = true).fetchSemanticsNodes().isNotEmpty() }
            capture("25-speech-settings")
            compose.onNodeWithText("Test voice").performScrollTo().assertIsDisplayed()
            capture("30-voice-test")
            compose.onNodeWithContentDescription("Back to settings").performClick()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Tools").performClick()
            val incomingFile = File(context.cacheDir,"open-with-sample.txt").apply { writeText("Opened directly from Android") }
            compose.runOnIdle { model.receive(com.naeemhashmi.pdfeditor.ui.IncomingFiles(listOf(Uri.fromFile(incomingFile)),com.naeemhashmi.pdfeditor.ui.FileKind.OFFICE,listOf(incomingFile.name),listOf("text/plain"))) }
            compose.waitUntil(10000) { compose.onAllNodesWithText("Opened directly from Android").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Read / preview").assertDoesNotExist()
            capture("07-open-with-document")
            val secondFile = File(context.cacheDir,"second-file.txt").apply { writeText("Second incoming document") }
            compose.runOnIdle { model.receive(com.naeemhashmi.pdfeditor.ui.IncomingFiles(listOf(Uri.fromFile(incomingFile),Uri.fromFile(secondFile)),com.naeemhashmi.pdfeditor.ui.FileKind.OFFICE,listOf(incomingFile.name,secondFile.name),listOf("text/plain","text/plain"))) }
            compose.onNodeWithText("Choose a file").assertExists()
            compose.onNodeWithContentDescription("Close menu").assertExists()
            capture("08-open-with-files")
            compose.onNodeWithText(secondFile.name).performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("Second incoming document").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Choose a file").assertDoesNotExist()
            compose.runOnIdle { surface.value = "tasks" }
            compose.onNodeWithText("Running").assertExists()
            compose.onNodeWithText("Completed").assertExists()
            capture("11-task-tabs")
            compose.onNodeWithTag("tasks_content").performTouchInput { swipeLeft() }
            compose.onNodeWithText("Running").assertIsSelected()
            compose.onNodeWithTag("tasks_content").performTouchInput { swipeRight() }
            compose.onNodeWithText("All").assertIsSelected()
            compose.runOnIdle { surface.value = "files" }
            capture("12-file-tabs")
            compose.onNodeWithContentDescription("Search files by name").performClick()
            compose.onNodeWithContentDescription("Search files by name").performTextInput("sample")
            compose.onNodeWithContentDescription("Open a file from anywhere").assertDoesNotExist()
            compose.onNodeWithContentDescription("Browse a folder").assertDoesNotExist()
            capture("27-files-search")
            compose.onNodeWithContentDescription("Close search").performClick()
            compose.onNodeWithTag("files_content").performTouchInput { swipeLeft() }
            compose.onNodeWithText("Recent").assertIsSelected()
            compose.onNodeWithTag("files_content").performTouchInput { swipeRight() }
            compose.onNodeWithText("Saved").assertIsSelected()
            compose.runOnIdle {
                app.tasks.repo.add(com.naeemhashmi.pdfeditor.core.tasks.TaskRecord(id+"-unselected",(app.tasks.repo.get(id)!!.spec as com.naeemhashmi.pdfeditor.core.tasks.ExtractTextSpec).copy(title = "Unselected task"),com.naeemhashmi.pdfeditor.core.tasks.TaskStatus.DONE))
                surface.value = "tasks"
            }
            compose.onNodeWithText("Sample OCR result").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnLongClick) { it() }
            compose.onNodeWithContentDescription("Delete selected tasks").assertExists()
            compose.onNodeWithContentDescription("Select all 2").assertExists()
            capture("29-task-selection")
            compose.onNodeWithContentDescription("Cancel selection").performClick()
            compose.runOnIdle { surface.value = "table" }
            compose.onNodeWithText("Ada").assert(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.CollectionItemInfo))
            capture("28-document-table")
            val remembered = com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(context).read("ocr:$id").index
            compose.runOnIdle { surface.value = "reader" }
            compose.onNodeWithContentDescription("Next page").assert(androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"Page ${remembered+1} of 4"))
        } finally {
            com.naeemhashmi.pdfeditor.core.ai.ProviderKeyVault(context).remove(com.naeemhashmi.pdfeditor.core.ai.AiProvider.GEMINI)
            context.getSharedPreferences("ai-ocr",android.content.Context.MODE_PRIVATE).edit().clear().commit()
            if (previousAi != null) com.naeemhashmi.pdfeditor.core.ai.AiPreferences(context).save(previousAi,previousAiEnabled)
            createdNoteId?.let { app.notes.delete(it) }
            com.naeemhashmi.pdfeditor.core.speech.SpeechPreferences(context).save(previousSpeech)
            app.tasks.repo.remove(id)
            app.tasks.repo.remove(id+"-unselected")
        }
    }

    @Test fun nativeRecentFolderWithGenericMimeOpensInsidePagewell() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        fun shell(command: String) { android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() } }
        val app = context.applicationContext as PdfEditorApp
        val folder = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),"Pagewell-folder-fixture")
        var cleanupUri: Uri? = null
        try {
            shell("appops set ${context.packageName} MANAGE_EXTERNAL_STORAGE allow")
            assertTrue(com.naeemhashmi.pdfeditor.core.storage.DeviceFiles.hasAllFilesAccess)
            check(folder.mkdirs() || folder.isDirectory)
            val child = File(folder,"inside-folder.txt").apply { writeText("Folder contents") }
            val folderUri = androidx.core.content.FileProvider.getUriForFile(context,"${context.packageName}.files",folder)
            cleanupUri = folderUri
            app.recentFiles.add(folderUri,folder.name,"application/octet-stream",0)
            val model = com.naeemhashmi.pdfeditor.ui.AppViewModel(app)
            val externalOpens = mutableListOf<String>()
            compose.setContent { com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme { com.naeemhashmi.pdfeditor.ui.files.FilesScreen(model,{ externalOpens += it.name },{ _,_ -> }) } }
            compose.onNodeWithText("Recent").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText(folder.name).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(folder.name).performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText(child.name).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(child.name).assertExists()
            compose.onNodeWithText("Recent").assertIsSelected()
            compose.onNodeWithText("Saved").performClick()
            compose.onNodeWithText("Recent").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText(child.name).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Recent").assertIsSelected()
            val scanned = java.util.concurrent.CountDownLatch(1)
            android.media.MediaScannerConnection.scanFile(context,arrayOf(child.absolutePath),arrayOf("text/plain")) { _,_ -> scanned.countDown() }
            assertTrue("Fixture must be indexed",scanned.await(30,java.util.concurrent.TimeUnit.SECONDS))
            compose.onNodeWithText("On phone").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("Download").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Download").performClick()
            compose.onNodeWithText(folder.name).performClick()
            compose.onNodeWithText(child.name).assertExists()
            compose.onNodeWithText("Saved").performClick()
            compose.onNodeWithText("On phone").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText(child.name).fetchSemanticsNodes().isNotEmpty() }
            val nested = File(folder,"Nested").apply { mkdirs() }
            val nestedFile = File(nested,"nested-note.txt").apply { writeText("Nested fixture") }
            compose.runOnIdle { model.browseFolder(Uri.fromFile(folder)) }
            compose.waitUntil(10000) { compose.onAllNodesWithText("Nested").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Nested").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText(nestedFile.name).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Saved").performClick()
            compose.onNodeWithText("Folder").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText(nestedFile.name).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Up one folder").performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("Nested").fetchSemanticsNodes().isNotEmpty() }
            assertTrue("A folder must not be sent to a document or external app opener",externalOpens.isEmpty())
        } finally {
            cleanupUri?.let { app.recentFiles.remove(it.toString()) };folder.deleteRecursively()
            // Revoking all-files access kills this instrumented process on Android.
            // Gradle uninstalls the test app at the end of the run, removing the grant.
        }
    }

    @Test fun nativeCloudOcrUsesContinuousTenPageRequests() = runBlocking<Unit> {
        val input = File.createTempFile("native-batch-",".pdf",context.cacheDir)
        val directory = File(context.cacheDir,"native-batch-results").apply { deleteRecursively(); mkdirs() }
        try {
            val pdf = PdfDocument()
            try {
                repeat(25) { index ->
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(300,400,index+1).create())
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawText("Page ${index+1}",20f,50f,Paint().apply { color = Color.BLACK; textSize = 20f })
                    pdf.finishPage(page)
                }
                input.outputStream().use { pdf.writeTo(it) }
            } finally { pdf.close() }
            val requests = mutableListOf<List<Int>>()
            var failBatch = false
            val client = com.naeemhashmi.pdfeditor.core.ai.AiOcrClient { _,_,_,body ->
                val content = org.json.JSONObject(body!!).getJSONArray("messages").getJSONObject(0).getJSONArray("content")
                val pages = (0 until content.length()).mapNotNull { index -> Regex("^Page (\\d+)$").matchEntire(content.getJSONObject(index).optString("text"))?.groupValues?.get(1)?.toInt() }
                requests += pages
                val selected = if (failBatch && pages.size > 1) { failBatch = false;emptyList() } else pages
                val result = org.json.JSONObject().put("pages",org.json.JSONArray().apply { selected.forEach { put(org.json.JSONObject().put("number",it).put("text","Sample page $it")) } })
                org.json.JSONObject().put("choices",org.json.JSONArray().put(org.json.JSONObject().put("finish_reason","stop").put("message",org.json.JSONObject().put("content",result.toString())))).toString()
            }
            val runner = com.naeemhashmi.pdfeditor.core.ai.CloudOcrRunner(context,client) { "test-only-key" }
            val result = runner.extract(input,directory,com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig(com.naeemhashmi.pdfeditor.core.ai.AiProvider.OPENAI,"sample-test-model",10,1200),com.naeemhashmi.pdfeditor.core.ocr.OcrMode.ALWAYS) { _,_,_ -> }
            assertEquals(listOf(10,10,5),requests.map { it.size })
            assertEquals((1..10).toList() + (1..10).toList() + (1..5).toList(),requests.flatten())
            assertEquals((0..24).toList(),result.pages.map { it.index })
            assertEquals(25,result.pages.size)
            requests.clear();failBatch = true
            val recovered = runner.extract(input,File(directory,"recovery"),com.naeemhashmi.pdfeditor.core.ai.AiOcrConfig(com.naeemhashmi.pdfeditor.core.ai.AiProvider.OPENAI,"sample-test-model",10,1200,recoverFailedBatches = true),com.naeemhashmi.pdfeditor.core.ocr.OcrMode.ALWAYS) { _,_,_ -> }
            assertEquals(listOf(10) + List(10) { 1 } + listOf(10,5),requests.map { it.size })
            assertEquals((0..24).toList(),recovered.pages.map { it.index })
        } finally { input.delete(); directory.deleteRecursively() }
    }

    @Test fun nativePdfRenderingAndSinglePageNavigation() = runBlocking<Unit> {
        val file = File.createTempFile("native-pages-", ".pdf", context.cacheDir)
        try {
            val document = PdfDocument()
            try {
                repeat(2) { index ->
                    val page = document.startPage(PdfDocument.PageInfo.Builder(600, 800, index + 1).create())
                    page.canvas.drawColor(Color.WHITE)
                    page.canvas.drawText("Pagewell page ${index + 1}", 60f, 160f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 48f })
                    document.finishPage(page)
                }
                file.outputStream().use { document.writeTo(it) }
            } finally { document.close() }
            PdfPageRenderer(file).use { renderer ->
                assertEquals(2, renderer.pageCount)
                val bitmap = renderer.renderFit(0, 800)
                try {
                    var ink = 0
                    for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) {
                        if (Color.red(bitmap.getPixel(x, y)) < 100) ink++
                    }
                    assertTrue("Native PDFium must render the page text", ink > 20)
                } finally { bitmap.recycle() }
            }
            compose.setContent { ViewerScreen(Uri.fromFile(file), file.name, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }) }
            compose.waitUntil(20_000) { compose.onAllNodesWithContentDescription("More options").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Next page").assertDoesNotExist()
            compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("One page at a time").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Close menu").performClick()
            compose.onNodeWithText("1 / 2").assertExists()
            compose.onNodeWithContentDescription("Next page").performClick()
            compose.onNodeWithText("2 / 2").assertExists()
            compose.onNodeWithContentDescription("Next page").assertIsNotEnabled()
        } finally { file.delete() }
    }

    @Test fun bundledEnglishOcrRecognizesTextAndUrduModelLoads() = runBlocking<Unit> {
        val bitmap = Bitmap.createBitmap(1600, 500, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 90f; typeface = Typeface.DEFAULT_BOLD }
            canvas.drawText("Accessible documents", 60f, 180f, paint)
            canvas.drawText("Pagewell OCR", 60f, 340f, paint)
            TesseractOcrEngine(context, "eng").use { engine ->
                val text = engine.recognize(bitmap).words.joinToString(" ") { it.text }.lowercase()
                assertTrue(text, text.contains("accessible"))
                assertTrue(text, text.contains("documents"))
            }
            TesseractOcrEngine(context, "urd").use { /* Initialization proves native/model compatibility. */ }
        } finally { bitmap.recycle() }
    }

    @Test fun installedSpeechEngineListsVoicesAndExportsBoundedWavChunks() = runBlocking<Unit> {
        val engine = InstrumentationRegistry.getInstrumentation().context.packageName
        assertTrue("The requested test engine must be discoverable by Android",com.naeemhashmi.pdfeditor.core.speech.installedSpeechEngines(context).any { it.id == engine })
        val output = File(context.cacheDir,"native-speech.wav")
        var languages = emptySet<String>()
        try {
            com.naeemhashmi.pdfeditor.core.speech.exportSpeech(context,"x".repeat(4501),
                com.naeemhashmi.pdfeditor.core.speech.SpeechOptions(engine = engine,voice = "test-ur",language = "ur-PK",rate = 1.25f),output,onProgress = { _,_ -> },
                factory = { selected,callback -> com.naeemhashmi.pdfeditor.core.speech.AndroidSpeechBackend(context,selected,object : com.naeemhashmi.pdfeditor.core.speech.SpeechCallbacks {
                    override fun ready(engineId: String,engines: List<com.naeemhashmi.pdfeditor.core.speech.SpeechEngineInfo>,voices: List<com.naeemhashmi.pdfeditor.core.speech.SpeechVoiceInfo>,defaultVoice: String?) {
                        languages = voices.map { it.languageTag }.toSet();callback.ready(engineId,engines,voices,defaultVoice)
                    }
                    override fun done(id: String) = callback.done(id)
                    override fun range(id: String,start: Int) = callback.range(id,start)
                    override fun error(id: String,message: String) = callback.error(id,message)
                }) })
            assertTrue(languages.containsAll(setOf("en-US","ur-PK")))
            assertEquals(44L+12*1600,output.length())
            assertEquals("RIFF",output.inputStream().use { String(ByteArray(4).also { bytes -> assertEquals(4,it.read(bytes)) }) })
        } finally { output.delete() }
    }

    @Test fun providerKeyUsesRealAndroidKeystoreAndCanBeRemoved() {
        val vault = com.naeemhashmi.pdfeditor.core.ai.ProviderKeyVault(context)
        val provider = com.naeemhashmi.pdfeditor.core.ai.AiProvider.OPENAI
        try {
            vault.save(provider,"instrumentation-example-key")
            assertEquals("instrumentation-example-key",vault.read(provider))
            val bytes = File(context.noBackupFilesDir,"provider-keys/OPENAI").readBytes()
            assertFalse(bytes.toString(Charsets.UTF_8).contains("instrumentation-example-key"))
        } finally { vault.remove(provider) }
        assertNull(vault.read(provider))
    }

    @Test fun offlineHtmlLoadsInterceptedStylesAndInlineImages() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val complete = CountDownLatch(1)
        val result = AtomicReference<String>()
        lateinit var web: WebView
        instrumentation.runOnMainSync {
            web = WebView(compose.activity)
            configureLocalPreview(web)
            compose.activity.setContentView(web)
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                    if (request.url.path == "/style.css") return android.webkit.WebResourceResponse("text/css","UTF-8",
                        "h1 { color: rgb(12, 34, 56); }".byteInputStream())
                    return null
                }
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript("JSON.stringify([getComputedStyle(document.querySelector('h1')).color,document.querySelector('img').naturalWidth])") {
                        result.set(it); complete.countDown()
                    }
                }
            }
            web.loadDataWithBaseURL("https://pagewell.local/index.html",
                """<html><head><link rel="stylesheet" href="style.css"></head><body><h1>Offline preview</h1><img alt="Inline pixel" src="data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="></body></html>""",
                "text/html","UTF-8",null)
        }
        try {
            assertTrue("Offline assets did not finish loading",complete.await(30,TimeUnit.SECONDS))
            assertTrue(result.get(),result.get().contains("12, 34, 56"))
            assertTrue(result.get(),result.get().contains(",1]"))
        } finally { instrumentation.runOnMainSync { web.destroy() } }
    }

    @Test fun localWebViewRendersAndExecutesWithoutNetworkOrFileAccess() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val complete = CountDownLatch(1)
        val result = AtomicReference<String>()
        lateinit var web: WebView
        instrumentation.runOnMainSync {
            web = WebView(compose.activity)
            configureLocalPreview(web)
            assertTrue(web.settings.blockNetworkLoads)
            assertFalse(web.settings.allowFileAccess)
            assertFalse(web.settings.allowContentAccess)
            compose.activity.setContentView(web)
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    view.evaluateJavascript("document.querySelector('h1').textContent") { value -> result.set(value); complete.countDown() }
                }
            }
            web.loadDataWithBaseURL("about:blank", localPreviewHtml("# Native preview", DocumentFormat.MARKDOWN), "text/html", "UTF-8", null)
        }
        try {
            assertTrue("Local WebView did not finish rendering", complete.await(30, TimeUnit.SECONDS))
            assertEquals("\"Native preview\"", result.get())
        } finally { instrumentation.runOnMainSync { web.destroy() } }
    }
}
