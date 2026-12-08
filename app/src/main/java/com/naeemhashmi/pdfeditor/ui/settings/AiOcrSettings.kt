package com.naeemhashmi.pdfeditor.ui.settings

import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.selection.toggleable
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
        com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Provider",provider,AiProvider.entries,{ choice ->
            if (provider != choice) {
                preferences.disable(); applied = null; enabled = false
                provider = choice; model = previous?.takeIf { it.provider == choice }?.model
            }
        },enabled = !busy) { it.label }
        if (savedKey) com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Manage API key","Encrypted on this device",expanded = configureKey) { configureKey = !configureKey }
        if (configureKey || !savedKey) {
        com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Get a ${provider.label} API key") { openLink(provider.keyUrl) }
        OutlinedTextField(keyInput, { keyInput = it }, label = { Text("API key") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password, autoCorrectEnabled = false), singleLine = true, enabled = !busy,
            supportingText = { Text(if (savedKey) "Encrypted key saved on this device" else "No saved key") }, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(modifier = Modifier.weight(1f),enabled = keyInput.isNotBlank() && !busy, onClick = {
                val selected = provider; val entered = keyInput
                action("Saving encrypted key…") {
                    withContext(Dispatchers.IO) { vault.save(selected, entered); if (preferences.savedConfig()?.provider == selected) preferences.disable() }
                    savedKey = true; keyInput = ""; enabled = false; model = null; models = emptyList(); verifiedModels = emptySet(); configureKey = false; applied = preferences.activeConfig()
                    status = "Key saved. Refresh models and choose one before enabling AI OCR."
                }
            }) { Icon(androidx.compose.material.icons.Icons.Outlined.Save,null); Spacer(Modifier.width(8.dp)); Text("Save key") }
            OutlinedButton(modifier = Modifier.weight(1f),enabled = savedKey && !busy, onClick = {
                action("Removing key…") {
                    withContext(Dispatchers.IO) { vault.remove(provider); if (preferences.savedConfig()?.provider == provider) preferences.disable() }
                    savedKey = false; enabled = false; models = emptyList(); model = null; usage = null; applied = preferences.activeConfig()
                    status = "Saved key removed from this device."
                }
            }) { Icon(androidx.compose.material.icons.Icons.Outlined.DeleteOutline,null); Spacer(Modifier.width(8.dp)); Text("Remove key") }
        }
        }
        HorizontalDivider()
        Text("OCR model",Modifier.semantics { heading() },style = MaterialTheme.typography.titleMedium)
        OutlinedButton(modifier = Modifier.fillMaxWidth(),enabled = savedKey && keyInput.isBlank() && !busy, onClick = {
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
        if (models.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().toggleable(showCandidates,role = androidx.compose.ui.semantics.Role.Switch) { showCandidates = it },verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Find a model to test",Modifier.weight(1f),style = MaterialTheme.typography.bodyMedium)
                Switch(showCandidates,null)
            }
            if (showCandidates) OutlinedTextField(query,{ query = it },label = { Text("Search models") },singleLine = true,modifier = Modifier.fillMaxWidth())
        }
        val choices = visibleModels.filter { (showCandidates || it.id in verifiedModels) && (it.id.contains(query,true) || it.label.contains(query,true)) }.map { it.id }
        com.naeemhashmi.pdfeditor.ui.components.SettingSelect<String?>("OCR model",model,listOf(null) + choices,{ if (model != it) { preferences.disable(); applied = null; model = it; testedAt = null; enabled = false } },enabled = choices.isNotEmpty() && !busy) { id -> id?.let { value -> visibleModels.find { it.id == value }?.label ?: value } ?: "Not selected" }
        Text(testedAt?.let { "OCR test passed · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}" } ?: "Not verified for image OCR",style = MaterialTheme.typography.bodySmall)
        Text("Tests one sample image. Provider charges may apply.",style = MaterialTheme.typography.bodySmall)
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
                status = "OCR test passed. Enable this model below to use it."
            }
        }) { Text("Test OCR") }
        com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Advanced settings","Batch size, image quality and usage",expanded = advanced) { advanced = !advanced }
        if (advanced) {
        com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Pages per request",batch,listOf(1,5,10,20),{ batch = it; if (applied?.model == model && applied?.provider == provider) { preferences.save(AiOcrConfig(provider,checkNotNull(model),batch,edge),true); applied = preferences.activeConfig() } }) { "$it pages" }
        Text("Batches stay grouped. Resume skips saved pages; interrupted requests may be charged again.", style = MaterialTheme.typography.bodySmall)
        com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Maximum image resolution",edge,listOf(1600,2400,3200),{ edge = it; if (applied?.model == model && applied?.provider == provider) { preferences.save(AiOcrConfig(provider,checkNotNull(model),batch,edge),true); applied = preferences.activeConfig() } }) { "$it px" }
        }
        HorizontalDivider()
        Text("AI OCR sends document page images to your provider. Charges may apply.",style = MaterialTheme.typography.bodySmall)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Use AI for PDF text extraction", Modifier.weight(1f))
            Switch(enabled && applied?.model == model && applied?.provider == provider, { next ->
                action("Applying OCR method…") {
                    withContext(Dispatchers.IO) {
                        if (next) preferences.save(AiOcrConfig(provider,checkNotNull(model),batch,edge),true) else preferences.disable()
                    }
                    enabled = next; previous = preferences.savedConfig(); applied = preferences.activeConfig()
                    status = if (next) "AI OCR enabled" else "Offline OCR enabled"
                }
            }, enabled = !busy && (enabled || savedKey && model != null && testedAt != null), modifier = Modifier.semantics { contentDescription = "Use AI OCR for new text extraction tasks" })
        }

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
}
