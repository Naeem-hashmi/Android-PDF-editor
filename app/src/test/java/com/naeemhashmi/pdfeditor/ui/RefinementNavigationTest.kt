package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import com.naeemhashmi.pdfeditor.ui.settings.SettingsScreen
import com.naeemhashmi.pdfeditor.ui.theme.PdfEditorTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RefinementNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun ocrBackReturnsOneLevelForToolbarAndSystemBack() {
        val model = AppViewModel(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        compose.setContent { PdfEditorTheme { SettingsScreen(model,{}, {}) } }
        compose.onNodeWithText("Text recognition (OCR)").performClick()
        compose.onNodeWithText("AI provider and model").performClick()
        compose.onNodeWithText("Model setup and testing").performClick()
        compose.onNodeWithText("Provider").assertExists()
        compose.onNodeWithContentDescription("Back to AI OCR").performClick()
        compose.onNodeWithText("Model setup and testing").assertExists()
        compose.onNodeWithContentDescription("Back to Text recognition (OCR)").performClick()
        compose.onNodeWithText("Offline OCR (Tesseract)").performClick()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("AI provider and model").assertExists()
        compose.onNodeWithContentDescription("Back to settings").performClick()
        compose.onNodeWithText("General").assertExists()
    }
    @Test fun darkCardsAreDarkAndForegroundRemainsHighContrast() {
        var foreground = Color.Transparent;var surface = Color.Transparent;var card = Color.Transparent;var secondary = Color.Transparent
        compose.setContent { PdfEditorTheme(darkTheme = true,dynamicColor = false) {
            val colors = MaterialTheme.colorScheme
            SideEffect { foreground = colors.onSurface;surface = colors.background;card = colors.surfaceVariant;secondary = colors.onSurfaceVariant }
        } }
        compose.waitForIdle()
        fun contrast(a: Color,b: Color) = (maxOf(a.luminance(),b.luminance())+.05f)/(minOf(a.luminance(),b.luminance())+.05f)
        assertTrue(card.luminance() < .02f)
        assertTrue(contrast(foreground,card) > 7f)
        assertTrue(contrast(secondary,card) > 4.5f)
        assertTrue(contrast(foreground,surface) > 15f)
    }
}
