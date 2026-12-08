package com.naeemhashmi.pdfeditor.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.ai.*
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AiOcrSettings(client: AiOcrClient = AiOcrClient(), suppliedVault: ProviderKeyVault? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { AiPreferences(context) }
    val vault = suppliedVault ?: remember { ProviderKeyVault(context) }
    val verification = remember { OcrModelVerification(context) }
    var verifiedModels by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCandidates by remember { mutableStateOf(false) }
    var testedAt by remember { mutableStateOf<Long?>(null) }
    var configureKey by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var previous by remember { mutableStateOf(preferences.savedConfig()) }
    var applied by remember { mutableStateOf(preferences.activeConfig()) }
    var provider by remember { mutableStateOf(previous?.provider ?: AiProvider.GEMINI) }
    var model by remember { mutableStateOf(previous?.model) }
    var keyInput by remember { mutableStateOf("") }
    var savedKey by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(preferences.enabled()) }
    var batch by remember { mutableIntStateOf(previous?.pagesPerRequest ?: 1) }
    var edge by remember { mutableIntStateOf(previous?.imageEdge ?: 2400) }
    var models by remember { mutableStateOf<List<AiModel>>(emptyList()) }
    var usage by remember { mutableStateOf<AiKeyUsage?>(null) }
    var updated by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var providerMenu by remember { mutableStateOf(false) }
    var modelMenu by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val links = LocalUriHandler.current
    fun openLink(address: String) {
        try { links.openUri(address) } catch (_: Exception) { status = "Couldn't open a browser. Address: $address" }
    }
    fun action(message: String, operation: suspend () -> Unit) {
        if (busy) return
        busy = true; status = message
        scope.launch {
            try { operation() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { status = failure.message ?: "Couldn't finish this operation. Check your connection and provider access, then retry." }
            finally { busy = false }
        }
    }
    LaunchedEffect(provider) {
        savedKey = false; keyInput = ""; models = emptyList(); usage = null; updated = null; status = null; query = ""
        try { savedKey = withContext(Dispatchers.IO) { vault.read(provider) != null } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { status = "The stored key cannot be decrypted. Remove it and save a new key." }
    }
    LaunchedEffect(provider,model,savedKey) {
        testedAt = null
        val chosen = model
        if (savedKey && chosen != null) try {
            testedAt = withContext(Dispatchers.IO) { vault.read(provider)?.let { verification.testedAt(provider,chosen,it) } }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { status = "Couldn't read the saved key. Manage the API key and save it again." }
    }
    val visibleModels = models
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(applied?.let { "Default: ${it.provider.label} · ${it.model}" } ?: "Default: Offline OCR",style = MaterialTheme.typography.bodyMedium)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        status?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        Text("Provider",Modifier.semantics { heading() },style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { providerMenu = true }, enabled = !busy) { Text("Provider: ${provider.label}") }
        if (savedKey) TextButton(onClick = { configureKey = !configureKey }) { Text(if (configureKey) "Close key settings" else if (savedKey) "Manage API key" else "Set up API key") }
        if (configureKey || !savedKey) {
        TextButton(onClick = { openLink(provider.keyUrl) }) { Text("Get a ${provider.label} API key") }
        OutlinedTextField(keyInput, { keyInput = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrectEnabled = false), singleLine = true, enabled = !busy,
            supportingText = { Text(if (savedKey) "Encrypted key saved on this device" else "No saved key") }, modifier = Modifier.fillMaxWidth())
        Row {
            TextButton(enabled = keyInput.isNotBlank() && !busy, onClick = {
                val selected = provider; val entered = keyInput
                action("Saving encrypted key…") {
                    withContext(Dispatchers.IO) { vault.save(selected, entered); if (preferences.savedConfig()?.provider == selected) preferences.disable() }
                    savedKey = true; keyInput = ""; enabled = false; model = null; models = emptyList(); verifiedModels = emptySet(); configureKey = false; applied = preferences.activeConfig()
                    status = "Key saved. Refresh models and choose one before enabling AI OCR."
                }
            }) { Text("Save key") }
            TextButton(enabled = savedKey && !busy, onClick = {
                action("Removing key…") {
                    withContext(Dispatchers.IO) { vault.remove(provider); if (preferences.savedConfig()?.provider == provider) preferences.disable() }
                    savedKey = false; enabled = false; models = emptyList(); model = null; usage = null; applied = preferences.activeConfig()
                    status = "Saved key removed from this device."
                }
            }) { Text("Remove key") }
        }
        }
        HorizontalDivider()
        Text("OCR model",Modifier.semantics { heading() },style = MaterialTheme.typography.titleMedium)
        TextButton(enabled = savedKey && keyInput.isBlank() && !busy, onClick = {
            action("Fetching current provider models…") {
                val list = withContext(Dispatchers.IO) { client.models(provider, vault.read(provider) ?: error("Save a key first")) }
                models = list
                verifiedModels = withContext(Dispatchers.IO) {
                    val key = vault.read(provider) ?: error("Save a key first")
                    list.filter { verification.testedAt(provider,it.id,key) != null }.map { it.id }.toSet()
                }
                showCandidates = false
                if (model !in list.map { it.id }) model = null
                status = if (list.isEmpty()) "The provider returned no compatible models for this key." else "${list.size} candidates received. A successful image OCR test is required before saving a new model."
                modelMenu = list.isNotEmpty()
            }
        }) { Text("Refresh models") }
        TextButton(enabled = visibleModels.isNotEmpty() && !busy, onClick = { modelMenu = true }) { Text("Model: ${model ?: "Not selected"}") }
        Text("Test a model before making it your default.", style = MaterialTheme.typography.bodySmall)
        Text(testedAt?.let { "OCR test passed · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}" } ?: "Not verified for image OCR",style = MaterialTheme.typography.bodySmall)
        Text("Sends one generated sample image, not your document. Provider charges may apply. A passed test does not guarantee future quota or model availability.",style = MaterialTheme.typography.bodySmall)
        TextButton(enabled = model != null && savedKey && !busy && keyInput.isBlank(),onClick = {
            val chosen = model ?: return@TextButton
            action("Testing image OCR…") {
                testedAt = null
                verifiedModels = verifiedModels - chosen
                withContext(Dispatchers.IO) {
                    val key = vault.read(provider) ?: error("Save an API key first.")
                    verification.invalidate(provider,chosen,key)
                    client.testOcr(AiOcrConfig(provider,chosen),key)
                    verification.record(provider,chosen,key)
                    verifiedModels = verifiedModels + chosen
                    testedAt = verification.testedAt(provider,chosen,key)
                }
                status = "OCR test passed. This model recognized the sample image. Save settings to use it."
            }
        }) { Text("Test OCR") }
        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Hide advanced settings" else "Advanced settings") }
        if (advanced) {
        com.naeemhashmi.pdfeditor.ui.components.ChoiceChips("Pages per request",listOf(1,5,10,20),batch,{ batch = it }) { "$it pages" }
        Text("Larger batches may exceed a model's limits. Invalid batches are retried page by page. Interrupted in-flight requests may be charged again on retry.", style = MaterialTheme.typography.bodySmall)
        com.naeemhashmi.pdfeditor.ui.components.ChoiceChips("Page image resolution",listOf(1600,2400,3200),edge,{ edge = it }) { "$it px" }
        }
        HorizontalDivider()
        Text("AI OCR sends document page images to your provider. Charges may apply.",style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Use AI for PDF text extraction", Modifier.weight(1f))
            Switch(enabled, { enabled = it }, enabled = !busy && (savedKey || enabled), modifier = Modifier.semantics { contentDescription = "Use AI OCR for new text extraction tasks" })
        }
        Text("Searchable PDF creation continues to use offline OCR because AI text responses do not provide reliable word positions.", style = MaterialTheme.typography.bodySmall)
        TextButton(enabled = !busy && (!enabled || savedKey && model != null && testedAt != null), onClick = {
            action("Saving OCR method…") {
                withContext(Dispatchers.IO) {
                    if (!enabled && model == null) preferences.disable()
                    else preferences.save(AiOcrConfig(provider, checkNotNull(model), batch, edge), enabled)
                }
                previous = preferences.savedConfig(); applied = preferences.activeConfig()
                status = if (enabled) "AI OCR is the default for new text extraction tasks. Existing tasks keep their saved method." else "Offline OCR is the default."
            }
        }) { Text("Save OCR settings") }
        if (advanced) {
        Text("Provider usage", Modifier.semantics { heading() })
        if (provider == AiProvider.OPENROUTER) {
            usage?.let { value ->
                Text(value.remainingUsd?.let { "Remaining API-key budget: $it USD" } ?: "The provider did not report a remaining key budget.")
                value.usageUsd?.let { Text("Provider-reported key usage: $it USD") }
                updated?.let { Text("Updated $it", style = MaterialTheme.typography.bodySmall) }
            }
            TextButton(enabled = savedKey && keyInput.isBlank() && !busy, onClick = {
                action("Refreshing provider usage…") {
                    usage = withContext(Dispatchers.IO) { client.keyUsage(provider, vault.read(provider) ?: error("Save a key first")) }
                    updated = java.text.DateFormat.getTimeInstance().format(java.util.Date())
                    status = "Usage refreshed from the provider. Key budget is not a guarantee of account credit or model rate limits."
                }
            }) { Text("Refresh usage") }
        } else Text("Remaining quota is not exposed through this provider's ordinary API key. Use its dashboard; no balance is estimated.")
        TextButton(onClick = { openLink(provider.usageUrl) }) { Text("View ${provider.label} usage dashboard") }
        }
    }
    if (providerMenu) ActionDialog("AI provider", { providerMenu = false }) {
        AiProvider.entries.forEach { choice -> TextButton(onClick = { provider = choice; model = previous?.takeIf { it.provider == choice }?.model; enabled = false; providerMenu = false }) { Text(choice.label) } }
    }
    if (modelMenu) ActionDialog(if (showCandidates) "Find a model to test" else "Verified OCR models", { modelMenu = false }) {
        TextButton(onClick = { showCandidates = !showCandidates }) { Text(if (showCandidates) "Show verified models" else "Find a model to test") }
        if (showCandidates) Text("API candidates are unverified. Select one and use Test OCR; no requests run automatically.",style = MaterialTheme.typography.bodySmall)
        else if (verifiedModels.isEmpty()) Text("No tested models for this key. Find a candidate and test it first.")
        OutlinedTextField(query, { query = it }, label = { Text("Search models") }, singleLine = true)
        LazyColumn(Modifier.heightIn(max = 320.dp)) {
            items(visibleModels.filter { (showCandidates || it.id in verifiedModels) && (it.id.contains(query, true) || it.label.contains(query, true)) }, key = { it.id }) { choice ->
                TextButton(onClick = { model = choice.id; modelMenu = false; testedAt = null }) { Text("${choice.label}\n${choice.id}") }
            }
        }
    }
}
