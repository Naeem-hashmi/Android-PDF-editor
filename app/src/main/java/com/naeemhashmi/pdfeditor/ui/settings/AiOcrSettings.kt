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
    val previous = remember { preferences.savedConfig() }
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
            catch (failure: Exception) { status = if (failure is AiApiException) failure.message else "Couldn't finish this operation. Check your connection, provider access and saved key, then retry." }
            finally { busy = false }
        }
    }
    LaunchedEffect(provider) {
        savedKey = false; keyInput = ""; models = emptyList(); usage = null; updated = null; status = null; query = ""
        try { savedKey = withContext(Dispatchers.IO) { vault.read(provider) != null } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { status = "The stored key cannot be decrypted. Remove it and save a new key." }
    }
    val visibleModels = models
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cloud OCR sends selected page images to your chosen provider. Provider charges and privacy rules apply. Offline OCR remains available.")
        TextButton(onClick = { providerMenu = true }, enabled = !busy) { Text("Provider: ${provider.label}") }
        TextButton(onClick = { openLink(provider.keyUrl) }) { Text("Get a ${provider.label} API key") }
        OutlinedTextField(keyInput, { keyInput = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrectEnabled = false), singleLine = true, enabled = !busy,
            supportingText = { Text(if (savedKey) "Encrypted key saved on this device" else "No saved key") }, modifier = Modifier.fillMaxWidth())
        Row {
            TextButton(enabled = keyInput.isNotBlank() && !busy, onClick = {
                val selected = provider; val entered = keyInput
                action("Saving encrypted key…") {
                    withContext(Dispatchers.IO) { vault.save(selected, entered); if (preferences.savedConfig()?.provider == selected) preferences.disable() }
                    savedKey = true; keyInput = ""; enabled = false; model = null; models = emptyList()
                    status = "Key saved. Refresh models and choose one before enabling AI OCR."
                }
            }) { Text("Save key") }
            TextButton(enabled = savedKey && !busy, onClick = {
                action("Removing key…") {
                    withContext(Dispatchers.IO) { vault.remove(provider); if (preferences.savedConfig()?.provider == provider) preferences.disable() }
                    savedKey = false; enabled = false; models = emptyList(); model = null; usage = null
                    status = "Saved key removed from this device."
                }
            }) { Text("Remove key") }
        }
        TextButton(enabled = savedKey && keyInput.isBlank() && !busy, onClick = {
            action("Fetching current provider models…") {
                val list = withContext(Dispatchers.IO) { client.models(provider, vault.read(provider) ?: error("Save a key first")) }
                models = list
                if (model !in list.map { it.id }) model = null
                status = if (list.isEmpty()) "The provider returned no compatible models for this key." else "${list.size} models received from ${provider.label}. Choose an image-capable model."
                modelMenu = list.isNotEmpty()
            }
        }) { Text("Refresh models") }
        TextButton(enabled = visibleModels.isNotEmpty() && !busy, onClick = { modelMenu = true }) { Text("Model: ${model ?: "Not selected"}") }
        if (provider == AiProvider.OPENAI) Text("This provider's model list does not identify image support. An incompatible model produces a recoverable task error.", style = MaterialTheme.typography.bodySmall)
        Text("Pages per request", Modifier.semantics { heading() })
        Row { listOf(1, 5, 10, 20).forEach { size -> FilterChip(batch == size, { batch = size }, label = { Text(size.toString()) }, modifier = Modifier.padding(end = 4.dp)) } }
        Text("Larger batches may exceed a model's limits. Invalid batches are retried page by page. Interrupted in-flight requests may be charged again on retry.", style = MaterialTheme.typography.bodySmall)
        Text("Page image resolution", Modifier.semantics { heading() })
        Row { listOf(1600, 2400, 3200).forEach { size -> FilterChip(edge == size, { edge = size }, label = { Text("$size px") }, modifier = Modifier.padding(end = 4.dp)) } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Use AI for PDF text extraction", Modifier.weight(1f))
            Switch(enabled, { enabled = it }, enabled = !busy && (savedKey || enabled), modifier = Modifier.semantics { contentDescription = "Use AI OCR for new text extraction tasks" })
        }
        Text("Searchable PDF creation continues to use offline OCR because AI text responses do not provide reliable word positions.", style = MaterialTheme.typography.bodySmall)
        TextButton(enabled = !busy && (!enabled || savedKey && model != null), onClick = {
            action("Saving OCR method…") {
                withContext(Dispatchers.IO) {
                    if (!enabled && model == null) preferences.disable()
                    else preferences.save(AiOcrConfig(provider, checkNotNull(model), batch, edge), enabled)
                }
                status = if (enabled) "AI OCR is the default for new text extraction tasks. Existing tasks keep their saved method." else "Offline OCR is the default."
            }
        }) { Text("Save OCR settings") }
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
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        status?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
    if (providerMenu) ActionDialog("AI provider", { providerMenu = false }) {
        AiProvider.entries.forEach { choice -> TextButton(onClick = { provider = choice; model = previous?.takeIf { it.provider == choice }?.model; enabled = false; providerMenu = false }) { Text(choice.label) } }
    }
    if (modelMenu) ActionDialog("Provider models", { modelMenu = false }) {
        OutlinedTextField(query, { query = it }, label = { Text("Search models") }, singleLine = true)
        LazyColumn(Modifier.heightIn(max = 320.dp)) {
            items(visibleModels.filter { it.id.contains(query, true) || it.label.contains(query, true) }, key = { it.id }) { choice ->
                TextButton(onClick = { model = choice.id; modelMenu = false }) { Text("${choice.label}\n${choice.id}") }
            }
        }
    }
}
