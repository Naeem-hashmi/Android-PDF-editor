package com.naeemhashmi.pdfeditor.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.Modifier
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
        val client = AiOcrClient { _,_,_,body ->
            calls++
            if (body != null) """{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{\"pages\":[{\"number\":1,\"text\":\"PAGEWELL 123\"}]}"}]}}]}"""
            else
            """{"models":[{"name":"models/returned-model","displayName":"Real returned model","supportedGenerationMethods":["generateContent"]}]}"""
        }
        compose.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { AiOcrSettings(client,vault) } }
        compose.onNodeWithText("Real returned model",substring=true).assertDoesNotExist()
        assertEquals(0,calls)
        compose.waitUntil(5000) { compose.onAllNodesWithText("Refresh models").fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) } }
        compose.onNodeWithText("Refresh models").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Find a model to test").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Find a model to test").performClick()
        compose.onNodeWithText("Not selected").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Real returned model",substring=true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1,calls)
        compose.onNodeWithText("Real returned model",substring=true).assertExists()
        compose.onNodeWithText("Real returned model",substring=true).performClick()
        compose.onNodeWithContentDescription("Use AI OCR for new text extraction tasks").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Test OCR").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("OCR test passed.",substring=true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(2,calls)
        compose.onNodeWithContentDescription("Use AI OCR for new text extraction tasks").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(5000) { AiPreferences(compose.activity).activeConfig()?.model == "models/returned-model" }
        vault.remove(AiProvider.GEMINI)
        AiPreferences(compose.activity).disable()
    }
    @Test fun changingProviderCannotLeaveAnInvisibleOldAiDefaultActive() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = ProviderKeyVault(compose.activity) { key }
        vault.save(AiProvider.GEMINI,"test-key")
        val preferences = AiPreferences(compose.activity)
        preferences.save(AiOcrConfig(AiProvider.GEMINI,"models/original"),true)
        compose.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { AiOcrSettings(AiOcrClient { _,_,_,_ -> "{}" },vault) } }
        compose.onNodeWithText("Gemini").performClick()
        compose.onNodeWithText("OpenAI").performClick()
        compose.waitUntil(5000) { preferences.activeConfig() == null }
        compose.onNodeWithContentDescription("Use AI OCR for new text extraction tasks").performScrollTo().assertIsOff()
        vault.remove(AiProvider.GEMINI);preferences.disable()
    }

}
