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
        compose.waitUntil(5000) { compose.onAllNodesWithText("OCR model").fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) } }
        compose.onNodeWithText("OCR model").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Real returned model",substring=true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1,calls)
        compose.onNodeWithText("Real returned model",substring=true).assertExists()
        compose.onNodeWithText("Real returned model",substring=true).performClick()
        compose.onNodeWithText("Continue to model test").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Test OCR").performScrollTo().performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("OCR test passed",substring=true).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(2,calls)
        compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(5000) { AiPreferences(compose.activity).activeConfig()?.model == "models/returned-model" }
        compose.waitUntil(5000) { runCatching { compose.onNodeWithText("Applied").assertIsDisplayed();true }.getOrDefault(false) }
        compose.onNodeWithText("Applied").assertIsDisplayed().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Apply tested OCR model").assert(
            SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,"Active for new tasks"))
        compose.onNodeWithText("Batch and images").performScrollTo().performClick()
        compose.onNodeWithText("Recover failed batches").performScrollTo().performClick()
        compose.onNodeWithText("Back to model setup").performClick()
        compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Applied").assertDoesNotExist()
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
        compose.onNodeWithText("Provider").performClick()
        compose.onNodeWithText("OpenAI").performClick()
        compose.waitUntil(5000) { preferences.activeConfig() == null }
        compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().assertIsNotEnabled()
        vault.remove(AiProvider.GEMINI);preferences.disable()
    }

    @Test fun inFlightTestCannotChangeItsModelOrBatchIdentity() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = ProviderKeyVault(compose.activity) { key }
        vault.save(AiProvider.GEMINI,"test-key")
        val gate = kotlinx.coroutines.CompletableDeferred<String>()
        val started = java.util.concurrent.atomic.AtomicBoolean(false)
        val client = AiOcrClient { _,_,_,body ->
            if (body == null) """{"models":[{"name":"models/a","displayName":"Model A","supportedGenerationMethods":["generateContent"]}]}"""
            else { started.set(true);gate.await() }
        }
        compose.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { AiOcrSettings(client,vault) } }
        compose.waitUntil(5000) { compose.onAllNodesWithText("OCR model").fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) } }
        compose.onNodeWithText("OCR model").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Model A").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Model A").performClick()
        compose.onNodeWithText("Continue to model test").performScrollTo().performClick()
        compose.onNodeWithText("Test OCR").performScrollTo().performClick()
        compose.waitUntil(5000) { started.get() }
        compose.onNodeWithText("Batch and images").performScrollTo().performClick()
        compose.onNodeWithText("Pages per request").assertIsNotEnabled()
        compose.onNodeWithText("Back to model setup").performClick()
        compose.onNodeWithText("OCR model").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().assertIsNotEnabled()
        gate.complete("""{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{\"pages\":[{\"number\":1,\"text\":\"PAGEWELL 123\"}]}"}]}}]}""")
        compose.waitUntil(10000) { compose.onAllNodesWithText("OCR test passed",substring=true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().performClick()
        compose.waitUntil(5000) { AiPreferences(compose.activity).activeConfig() != null }
        assertEquals(1,AiPreferences(compose.activity).activeConfig()!!.pagesPerRequest)
        vault.remove(AiProvider.GEMINI);AiPreferences(compose.activity).disable()
    }

    @Test fun refreshDisablesASelectedModelThatIsNoLongerReturned() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = ProviderKeyVault(compose.activity) { key }
        vault.save(AiProvider.GEMINI,"test-key")
        val prefs = AiPreferences(compose.activity)
        prefs.save(AiOcrConfig(AiProvider.GEMINI,"models/old"),true)
        val client = AiOcrClient { _,_,_,_ -> """{"models":[{"name":"models/current","displayName":"Current candidate","supportedGenerationMethods":["generateContent"]}]}""" }
        try {
            compose.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { AiOcrSettings(client,vault) } }
            compose.waitUntil(5000) { compose.onAllNodesWithText("OCR model").fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) } }
            compose.onNodeWithText("OCR model").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Current candidate").fetchSemanticsNodes().isNotEmpty() }
            assertNull(prefs.activeConfig())
        } finally { vault.remove(AiProvider.GEMINI);prefs.disable() }
    }

    @Test fun documentModelSelectionKeepsTheGlobalDefault() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val vault = ProviderKeyVault(compose.activity) { key }
        val prefs = AiPreferences(compose.activity)
        val original = AiOcrConfig(AiProvider.GEMINI,"models/original")
        prefs.save(original,true);vault.save(AiProvider.GEMINI,"test-key")
        var selected: AiOcrConfig? = null
        val client = AiOcrClient { _,_,_,body ->
            if (body == null) """{"models":[{"name":"models/new","displayName":"Document model","supportedGenerationMethods":["generateContent"]}]}"""
            else """{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{\"pages\":[{\"number\":1,\"text\":\"PAGEWELL 123\"}]}"}]}}]}"""
        }
        try {
            compose.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { AiOcrSettings(client,vault,onUseConfig = { selected = it },initialConfig = original) } }
            compose.waitUntil(5000) { compose.onAllNodesWithText("OCR model").fetchSemanticsNodes().any { !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled) } }
            compose.onNodeWithText("OCR model").performClick()
            compose.waitUntil(5000) { compose.onAllNodesWithText("Document model").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Document model").performClick()
            assertEquals(original,prefs.activeConfig())
            compose.onNodeWithText("Continue to model test").performScrollTo().performClick()
            compose.onNodeWithText("Test OCR").performScrollTo().performClick()
            compose.waitUntil(10000) { compose.onAllNodesWithText("OCR test passed",substring=true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithContentDescription("Apply tested OCR model").performScrollTo().performClick()
            compose.waitUntil(5000) { selected != null }
            assertEquals("models/new",selected!!.model)
            assertEquals(original,prefs.activeConfig())
        } finally { vault.remove(AiProvider.GEMINI);prefs.disable() }
    }

}
