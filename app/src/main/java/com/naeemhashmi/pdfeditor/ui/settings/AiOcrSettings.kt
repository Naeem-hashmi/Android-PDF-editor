package com.naeemhashmi.pdfeditor.ui.settings

import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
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
internal fun AiOcrSettings(client: AiOcrClient = AiOcrClient(), suppliedVault: ProviderKeyVault? = null, onChildBackChanged: ((() -> Boolean)?) -> Unit = {},onChildPageChanged: ((String?,(() -> Unit)?) -> Unit)? = null,onUseConfig: ((AiOcrConfig) -> Unit)? = null,initialConfig: AiOcrConfig? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { AiPreferences(context) }
    val vault = suppliedVault ?: remember { ProviderKeyVault(context) }
    val verification = remember { OcrModelVerification(context) }
    var verifiedModels by remember { mutableStateOf<Set<String>>(emptySet()) }
    var testedAt by remember { mutableStateOf<Long?>(null) }
    var configureKey by remember { mutableStateOf(false) }
    var subpage by remember { mutableStateOf<String?>(null) }
    var previous by remember { mutableStateOf(initialConfig ?: preferences.savedConfig()) }
    var applied by remember { mutableStateOf(if (onUseConfig == null) preferences.activeConfig() else initialConfig) }
    var provider by remember { mutableStateOf(previous?.provider ?: AiProvider.GEMINI) }
    var model by remember { mutableStateOf(previous?.model) }
    var keyInput by remember { mutableStateOf("") }
    var savedKey by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(preferences.enabled()) }
    var batch by remember { mutableIntStateOf(previous?.pagesPerRequest ?: 1) }
    var recoverBatches by remember { mutableStateOf(previous?.recoverFailedBatches ?: true) }
    var edge by remember { mutableIntStateOf(previous?.imageEdge ?: 2400) }
    var models by remember { mutableStateOf<List<AiModel>>(emptyList()) }
    var usage by remember { mutableStateOf<AiKeyUsage?>(null) }
    var updated by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var discovery by remember { mutableStateOf(false) }
    DisposableEffect(discovery,subpage) {
        onChildBackChanged(if (discovery || subpage != null) ({ discovery = false;subpage = null;true }) else null)
        onDispose { onChildBackChanged(null) }
    }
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
    LaunchedEffect(provider,model,savedKey,batch) {
        testedAt = null
        val chosen = model
        if (savedKey && chosen != null) try {
            testedAt = withContext(Dispatchers.IO) { vault.read(provider)?.let { verification.testedAt(provider,chosen,it,batch) } }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { status = "Couldn't read the saved key. Manage the API key and save it again." }
    }
    fun configuration(): AiOcrConfig = AiOcrConfig(provider,checkNotNull(model),batch,edge,models.find { it.id == model }?.outputTokenLimit ?: previous?.takeIf { it.model == model && it.provider == provider }?.maxOutputTokens,recoverBatches)
    fun chooseModel(value: String?) {
        if (model != value) { if (onUseConfig == null) preferences.disable(); applied = null; model = value; testedAt = null; enabled = false }
    }
    val visibleModels = models
    fun refreshModels() {
        if (!savedKey || busy) return
        discovery = true
        action("Fetching current provider models…") {
            val list = withContext(Dispatchers.IO) { client.models(provider, vault.read(provider) ?: error("Save a key first")) }
            models = list
            verifiedModels = withContext(Dispatchers.IO) {
                val key = vault.read(provider) ?: error("Save a key first")
                list.filter { verification.testedAt(provider,it.id,key,batch) != null }.map { it.id }.toSet()
            }
            if (model !in list.map { it.id }) chooseModel(null)
            status = if (list.isEmpty()) "The provider returned no compatible models for this key." else "${list.size} candidates received. A successful image OCR test is required before saving a new model."
        }
    }
    DisposableEffect(discovery,subpage,busy,savedKey,provider) {
        onChildPageChanged?.invoke(if (discovery) "Available models" else subpage,if (discovery && savedKey && !busy) ::refreshModels else null)
        onDispose { onChildPageChanged?.invoke(null,null) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (onChildPageChanged == null && (discovery || subpage != null)) Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { discovery = false;subpage = null }) { Text("Back to model setup") }
            if (discovery) IconButton(onClick = ::refreshModels,enabled = savedKey && !busy) { Icon(androidx.compose.material.icons.Icons.Outlined.Refresh,"Refresh models") }
        }
        if (subpage == "Batch and images") {
        com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Pages per request",batch,listOf(1,5,10,20),{ batch = it; testedAt = null },enabled = !busy) { "$it pages" }
        com.naeemhashmi.pdfeditor.ui.tools.LabeledSwitch("Recover failed batches",recoverBatches,{ recoverBatches = it },"Retry that group one page at a time, then return to batches. Extra requests may be charged.",enabled = !busy)
        Text("Resume skips saved pages. Authentication, quota and connection errors pause without individual retries.", style = MaterialTheme.typography.bodySmall)
        com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Maximum image resolution",edge,listOf(1600,2400,3200),{ edge = it; testedAt = null },enabled = !busy) { "$it px" }

            return@Column
        }
        if (subpage == "Provider usage") {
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

            return@Column
        }
        if (discovery) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            status?.let { Text(it,Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            Text("Available OCR candidates",style = MaterialTheme.typography.titleMedium,modifier = Modifier.semantics { heading() })
            Text("Provider-reported models. Test image recognition before applying.",style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(query,{ query = it },label = { Text("Search models") },singleLine = true,enabled = !busy,modifier = Modifier.fillMaxWidth())
            val candidates = models.filter { it.id.contains(query,true) || it.label.contains(query,true) }
            if (candidates.isEmpty()) Text("No matching models")
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = minOf(420,candidates.size.coerceAtLeast(1)*88).dp)) { items(candidates,key = { it.id }) { item ->
                ListItem(headlineContent = { Text(item.label) },supportingContent = { Text(item.id,style = MaterialTheme.typography.bodySmall) },
                    leadingContent = { Icon(if (model == item.id) androidx.compose.material.icons.Icons.Outlined.RadioButtonChecked else androidx.compose.material.icons.Icons.Outlined.RadioButtonUnchecked,null) },
                    modifier = Modifier.fillMaxWidth().semantics { role = Role.RadioButton; selected = model == item.id }.then(Modifier.toggleable(model == item.id,enabled = !busy,role = Role.RadioButton) { chooseModel(item.id) }))
            }
            }
            Button(onClick = { discovery = false },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("Continue to model test") }
        } else {
        Text((if (onUseConfig == null) applied else preferences.activeConfig())?.let { "Default: ${it.provider.label} · ${it.model}" } ?: "Default: Offline OCR",style = MaterialTheme.typography.bodyMedium)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        status?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        com.naeemhashmi.pdfeditor.ui.components.SettingSelect("Provider",provider,AiProvider.entries,{ choice ->
            if (provider != choice) {
                if (onUseConfig == null) preferences.disable(); applied = null; enabled = false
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
                    status = "Key saved. Choose an OCR model, then test it before applying."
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
        com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("OCR model",model?.let { id -> models.find { it.id == id }?.label ?: id } ?: "Choose a model",enabled = savedKey && !busy) { discovery = true;refreshModels() }
        com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Batch and images","$batch pages · $edge px") { subpage = "Batch and images" }
        com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Provider usage",provider.label) { subpage = "Provider usage" }

        Text(testedAt?.let { "OCR test passed · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it))}" } ?: "Not verified for image OCR",style = MaterialTheme.typography.bodySmall)
        Text("Tests $batch sample page${if (batch == 1) "" else "s"}. Provider charges may apply.",style = MaterialTheme.typography.bodySmall)
        TextButton(enabled = model != null && savedKey && !busy && keyInput.isBlank(),onClick = {
            val chosen = model ?: return@TextButton
            val testedConfig = configuration()
            val testedProvider = provider
            action("Testing ${testedConfig.pagesPerRequest}-page image OCR…") {
                testedAt = null
                verifiedModels = verifiedModels - chosen
                withContext(Dispatchers.IO) {
                    val key = vault.read(testedProvider) ?: error("Save an API key first.")
                    verification.invalidate(testedProvider,chosen,key,testedConfig.pagesPerRequest)
                    client.testOcr(testedConfig,key,testedConfig.pagesPerRequest)
                    verification.record(testedProvider,chosen,key,testedConfig.pagesPerRequest)
                    verifiedModels = verifiedModels + chosen
                    testedAt = if (provider == testedProvider && model == chosen && batch == testedConfig.pagesPerRequest && edge == testedConfig.imageEdge) verification.testedAt(testedProvider,chosen,key,testedConfig.pagesPerRequest) else null
                }
                status = "OCR test passed for ${testedConfig.pagesPerRequest} pages. Apply this model to use it."
            }
        }) { Text("Test OCR") }
        HorizontalDivider()
        Text("AI OCR sends document page images to your provider. Charges may apply.",style = MaterialTheme.typography.bodySmall)
        val alreadyApplied = savedKey && keyInput.isBlank() && model != null && applied == configuration()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (onUseConfig == null) "Apply for new tasks" else "Use for this document", Modifier.weight(1f))
            Button(onClick = {
                val next = true
                val selectedConfig = configuration()
                action("Applying OCR method…") {
                    withContext(Dispatchers.IO) {
                        if (next) { RecognitionModels.record(context,selectedConfig,vault.read(selectedConfig.provider) ?: error("Save an API key first."));if (onUseConfig == null) preferences.save(selectedConfig,true) } else if (onUseConfig == null) preferences.disable()
                    }
                    enabled = next;previous = selectedConfig;applied = if (onUseConfig == null) preferences.activeConfig() else selectedConfig
                    status = if (onUseConfig != null) "Selected for this document" else if (next) "AI OCR enabled" else "Offline OCR enabled"
                    onUseConfig?.invoke(selectedConfig)
                }
            }, enabled = !busy && savedKey && model != null && testedAt != null && !alreadyApplied,
                colors = if (alreadyApplied) ButtonDefaults.buttonColors(disabledContainerColor = MaterialTheme.colorScheme.secondaryContainer,disabledContentColor = MaterialTheme.colorScheme.onSecondaryContainer) else ButtonDefaults.buttonColors(),
                modifier = Modifier.semantics {
                contentDescription = "Apply tested OCR model"
                stateDescription = if (alreadyApplied) if (onUseConfig == null) "Active for new tasks" else "Selected for this document" else "Not applied"
                liveRegion = LiveRegionMode.Polite
            }) { Text(if (alreadyApplied) "Applied" else "Apply model") }
        }


    }
    }
}
