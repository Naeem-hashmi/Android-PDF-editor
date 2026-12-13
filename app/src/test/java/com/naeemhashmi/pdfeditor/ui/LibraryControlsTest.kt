package com.naeemhashmi.pdfeditor.ui

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.ui.common.ItemAction
import com.naeemhashmi.pdfeditor.ui.components.CompactTabs
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h760dp-xhdpi")
class LibraryControlsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val menu = List(2) { ItemAction("Refresh $it", Icons.Outlined.Refresh) {} }

    private fun capture(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bitmap))
        val folder = File(System.getProperty("user.dir"), "build/screenshots").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun onlineBookOpensInReaderAndReusesPagesOffline() {
        val app = AppViewModel(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        val book =
            LibraryBook(
                JSONObject(
                    """{"id":"79262800-052f-4957-a2ad-ed5f151c2559","metadata":{"title":"Oak trees","author":"Example"},"page_count":3}"""
                )
            )
        val dir = book.dir(app)
        book.prepareOnline(dir)
        val store = com.naeemhashmi.pdfeditor.core.reader.ReaderStore(dir)
        assertEquals(book.localId, readerBook(dir)?.localId)
        assertFalse(File(dir, "library.json").exists())
        kotlinx.coroutines.runBlocking {
            LibraryApi.loadReaderPage(store, book, 1) { _, i ->
                assertEquals(1, i)
                "A growing oak"
            }
            LibraryApi.loadReaderPage(store, book, 1) { _, _ ->
                error("Unexpected network request")
            }
        }
        assertEquals(1, store.readyPages())
        kotlinx.coroutines.runBlocking {
            LibraryApi.loadReaderPage(store, book, 2) { _, _ -> "Acorns" }
        }
        com.naeemhashmi.pdfeditor.core.storage.ReadingPositions(compose.activity).save("ocr:${book.localId}",1)
        var visible by mutableStateOf(true)
        compose.setContent {
            PdfEditorTheme(dynamicColor = false) {
                if (visible) com.naeemhashmi.pdfeditor.ui.reader.ReaderScreen(app, book.localId) {}
            }
        }
        compose.onNodeWithText("Oak trees").assertExists()
        compose.onNodeWithText("A growing oak").assertExists()
        compose.onNodeWithContentDescription("Next page").performClick()
        compose.onNodeWithText("Acorns").assertExists()
        compose.runOnIdle { visible = false }
        compose.waitForIdle()
        File(dir,"library.json").writeText(book.json.toString())
        compose.runOnIdle { visible = true }
        compose.onNodeWithText("Acorns").assertExists()
        compose.onNodeWithContentDescription("Previous page").performClick()
        compose.onNodeWithText("A growing oak").assertExists()
        compose.onNodeWithText("Offline OCR").assertDoesNotExist()
        compose.onNodeWithContentDescription("Reader options").performClick()
        compose.onNodeWithText("Voice settings").assertExists()
        compose.onNodeWithText("Recognition method").assertDoesNotExist()
        compose.onNodeWithText("Page results and retry").assertDoesNotExist()
    }

    @Test
    fun headerOnlyRevealsFiltersWhileSearching() {
        compose.setContent {
            var query by remember { mutableStateOf("") }
            LibraryHeader("Library", query, { query = it }, "Search books", emptyList()) {
                Text("Filters")
            }
        }
        compose.onNodeWithText("Filters").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search books").performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused().performTextInput("Poetry")
        compose.onNodeWithText("Filters").assertExists()
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithContentDescription("Close search").performClick()
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        compose.onNodeWithText("Library").assertExists()
    }

    @Test
    fun bookActionsAndRatingAreDiscoverableWithoutExpandingTheRow() {
        val app = AppViewModel(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        val opened = java.util.concurrent.atomic.AtomicReference<String>()
        val choices = libraryTabs(true).values.toList()
        compose.setContent {
            PdfEditorTheme(dynamicColor = false) {
                Scaffold(topBar = { LibraryHeader("Library", "", {}, "Search books", menu) }) {
                    padding ->
                    Column(
                        Modifier.padding(padding).padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CompactTabs(choices, choices.first(), {}) { it }
                        listOf("The Garden", "اردو شاعری", "A History of Printing")
                            .forEachIndexed { i, title ->
                                val row =
                                    JSONObject(
                                        """{"id":"79262800-052f-4957-a2ad-ed5f151c255$i","metadata":{"title":"$title","author":"Example author","description":"A walk through the garden across four seasons."},"page_count":100,"votes":10,"quality":4.5,"authenticity":5,"state":"published"}"""
                                    )
                                BookCard(app, LibraryBook(row), "public", true, opened::set) {}
                            }
                    }
                }
            }
        }
        capture("library-list")
        compose.onNodeWithText("Rate book").assertDoesNotExist()
        val book = compose.onNodeWithText("The Garden")
        val labels =
            book.fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertTrue(
            labels.containsAll(listOf("Rate book", "Save offline", "Book details", "Report book"))
        )
        assertFalse(labels.contains("Suspend book"))
        book.performClick()
        compose.waitUntil(5000) { opened.get() != null }
        assertEquals("test-library-79262800-052f-4957-a2ad-ed5f151c2550", opened.get())
        val details =
            book.fetchSemanticsNode().config[SemanticsActions.CustomActions].single {
                it.label == "Book details"
            }
        compose.runOnIdle { details.action() }
        compose.onNodeWithText("About this book").assertExists()
        compose.onNodeWithText("Read online").assertHasClickAction()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithContentDescription("More actions for The Garden").performClick()
        compose.onNodeWithText("Rate book").assertHasClickAction()
        compose.onNodeWithContentDescription("Close menu").performClick()
        val rate =
            book.fetchSemanticsNode().config[SemanticsActions.CustomActions].single {
                it.label == "Rate book"
            }
        compose.runOnIdle { rate.action() }
        compose.onNodeWithText("Save rating").assertIsNotEnabled()
        compose.onNodeWithContentDescription("OCR quality, 4 out of 5").performClick()
        compose.onNodeWithContentDescription("Content authenticity, 5 out of 5").performClick()
        compose.onNodeWithText("Save rating").assertIsEnabled()
        compose.onNodeWithText("Cancel").performClick()
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun usersHaveKeyboardAndTalkBackActionsAtLargeFont() {
        val user =
            JSONObject("""{"label":"reader@example.com","flagged":false,"books":8,"reviews":4}""")
        var invoked = false
        lateinit var input: InputModeManager
        compose.setContent {
            PdfEditorTheme(dynamicColor = false, darkTheme = true) {
                input = LocalInputModeManager.current
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, 1.6f)
                ) {
                    Scaffold(
                        topBar = { LibraryHeader("Dashboard", "", {}, "Search users", menu) }
                    ) { padding ->
                        Column(
                            Modifier.padding(padding).padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CompactTabs(DashboardSection.entries, DashboardSection.Users, {}) {
                                it.name
                            }
                            ModerationRow(DashboardSection.Users, user, { invoked = true }, {})
                        }
                    }
                }
            }
        }
        capture("dashboard-large")
        val node = compose.onNodeWithText("reader@example.com")
        val actions = node.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle {
            actions.single { it.label == "Suspend user" }.action()
            assertTrue(invoked)
        }
        compose.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        node.performSemanticsAction(SemanticsActions.RequestFocus)
        node.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        compose.onNodeWithText("Close").assertHasClickAction().performClick()
        compose
            .onNodeWithContentDescription("More actions for reader@example.com")
            .assertTouchHeightIsEqualTo(48.dp)
            .performClick()
        compose.onNodeWithText("Suspend user").assertHasClickAction()
        compose.onNodeWithContentDescription("Close menu").performClick()
        compose.onNodeWithText("Suspend user").assertDoesNotExist()
    }
}
