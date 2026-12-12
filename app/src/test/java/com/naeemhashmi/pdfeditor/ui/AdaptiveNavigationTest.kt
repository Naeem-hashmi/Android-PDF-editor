package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.naeemhashmi.pdfeditor.PdfEditorApp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AdaptiveNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test @Config(qualifiers = "w840dp-h900dp-xhdpi")
    fun tabletUsesRailAndSettingsRemainsReachable() {
        val model = AppViewModel(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        compose.setContent { AppNavigation(model) }
        compose.onNodeWithTag("primary_navigation_rail").assertExists()
        compose.onNodeWithTag("primary_navigation_bar").assertDoesNotExist()
        compose.onNodeWithText("Notes").assertExists()
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Documents").assertExists()
        compose.onNodeWithText("Text recognition (OCR)").assertExists()
    }
    @Test @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun phoneKeepsStandardNavigationBar() {
        val model = AppViewModel(ApplicationProvider.getApplicationContext<PdfEditorApp>())
        compose.setContent { AppNavigation(model) }
        compose.onNodeWithTag("primary_navigation_bar").assertExists()
        compose.onNodeWithTag("primary_navigation_rail").assertDoesNotExist()
    }
}
