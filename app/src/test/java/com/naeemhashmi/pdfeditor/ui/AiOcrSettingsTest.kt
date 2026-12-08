package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.naeemhashmi.pdfeditor.core.ai.*
import com.naeemhashmi.pdfeditor.ui.settings.AiOcrSettings
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AiOcrSettingsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun noModelsAreShownUntilProviderActuallyReturnsThem() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = ProviderKeyVault(compose.activity) { key }
        vault.save(AiProvider.GEMINI,"test-only-key")
        var calls = 0
        val client = AiOcrClient { _,_,_,_ ->
            calls++
            """{"models":[{"name":"models/returned-model","displayName":"Real returned model","supportedGenerationMethods":["generateContent"]}]}"""
        }
        compose.setContent { AiOcrSettings(client,vault) }
        compose.onNodeWithText("Real returned model",substring=true).assertDoesNotExist()
        assertEquals(0,calls)
        compose.waitUntil(5000) { compose.onAllNodesWithText("Refresh models").fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) } }
        compose.onNodeWithText("Refresh models").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Real returned model",substring=true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1,calls)
        compose.onNodeWithText("Real returned model",substring=true).assertExists()
        vault.remove(AiProvider.GEMINI)
    }
}
