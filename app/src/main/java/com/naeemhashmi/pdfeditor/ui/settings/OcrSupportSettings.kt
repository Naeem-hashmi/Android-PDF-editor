package com.naeemhashmi.pdfeditor.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.ai.*
import com.naeemhashmi.pdfeditor.ui.components.SettingActionRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun AiOcrOverview(onSetup: () -> Unit,onDiagnostics: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AiPreferences(context) }
    var active by remember { mutableStateOf(prefs.activeConfig()) }
    var usable by remember { mutableStateOf(false) }
    val saved = remember { prefs.savedConfig() }
    LaunchedEffect(saved) {
        usable = withContext(Dispatchers.IO) { saved?.let { config ->
            runCatching { ProviderKeyVault(context).read(config.provider)?.let { OcrModelVerification(context).testedAt(config.provider,config.model,it,config.pagesPerRequest) != null } == true }.getOrDefault(false)
        } ?: false }
    }
    com.naeemhashmi.pdfeditor.ui.tools.LabeledSwitch("Use AI for PDF text extraction",active != null,{ value ->
        if (value && usable && saved != null) prefs.save(saved,true) else prefs.disable()
        active = prefs.activeConfig()
    },if (usable) "Use the tested model for new recognition tasks" else "Set up and test a model first",enabled = usable || active != null)
    SettingActionRow("Model setup and testing",saved?.let { "${it.provider.label} · ${it.model}" } ?: "Provider, API key, model and batch test",onClick = onSetup)
    SettingActionRow("OCR diagnostics","Local troubleshooting logs",onClick = onDiagnostics)
}

@Composable
internal fun OcrDiagnosticsSettings() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(OcrDiagnostics.enabled()) }
    var responses by remember { mutableStateOf(OcrDiagnostics.rawResponses()) }
    var text by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<String?>(null) }
    fun refresh() { scope.launch { text = withContext(Dispatchers.IO) { OcrDiagnostics.text() } } }
    LaunchedEffect(Unit) { text = withContext(Dispatchers.IO) { OcrDiagnostics.text() } }
    com.naeemhashmi.pdfeditor.ui.tools.LabeledSwitch("Enable diagnostic logs",enabled,{ enabled = it;if (!it) responses = false;OcrDiagnostics.setEnabled(it) },"Stored only on this device; no API keys or page images")
    if (enabled) com.naeemhashmi.pdfeditor.ui.tools.LabeledSwitch("Include provider response text",responses,{ responses = it;OcrDiagnostics.setRawResponses(it) },"May contain private document text. Review before copying.")
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = ::refresh) { Text("Refresh logs") }
        TextButton(enabled = text.isNotBlank(),onClick = {
            clipboard.setText(AnnotatedString(text)); notice = "Diagnostic logs copied"
            android.widget.Toast.makeText(context,"Diagnostic logs copied",android.widget.Toast.LENGTH_SHORT).show()
        }) { Text("Copy logs") }
        TextButton(enabled = text.isNotBlank(),onClick = { scope.launch { withContext(Dispatchers.IO) { OcrDiagnostics.clear() };text = "";notice = "Diagnostic logs cleared" } }) { Text("Clear logs") }
    }
    notice?.let { Text(it,Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    Text(if (text.isBlank()) "No diagnostic entries yet" else text.takeLast(12_000),style = MaterialTheme.typography.bodySmall)
}
