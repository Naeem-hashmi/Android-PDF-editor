package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import com.naeemhashmi.pdfeditor.ui.settings.SettingsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun settingsShowOnlyRelevantControlsAndOfferInstalledReleaseNotes() {
        compose.setContent { SettingsScreen(viewModel(), {}, {}) }
        compose.onNodeWithText("Accurate mode").assertDoesNotExist()
        compose.onNodeWithText("Text recognition (OCR)").performClick()
        compose.onNodeWithText("Accurate mode").assertDoesNotExist()
        compose.onNodeWithText("Offline OCR (Tesseract)").performClick()
        compose.onNodeWithText("Accurate mode").assertExists()
        compose.onNodeWithText("Auto capture").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back to Text recognition (OCR)").performClick()
        compose.onNodeWithContentDescription("Back to settings").performClick()
        compose.onNodeWithText("Updates and about").performScrollTo().performClick()
        compose.onNodeWithText("Check for updates").performClick()
        compose.waitUntil(10000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Update checks are available in the signed GitHub release.")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("What's new").performClick()
        compose.onNodeWithContentDescription("Close menu").performClick()
    }
}
