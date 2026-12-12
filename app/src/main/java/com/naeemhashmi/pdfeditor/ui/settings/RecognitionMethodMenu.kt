package com.naeemhashmi.pdfeditor.ui.settings

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.Modifier
import com.naeemhashmi.pdfeditor.core.ai.*
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import com.naeemhashmi.pdfeditor.ui.common.MenuAction
import com.naeemhashmi.pdfeditor.ui.components.LocalOpenSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun recognitionLabel(config: AiOcrConfig?) = config?.let { "${it.provider.label} · ${it.model.removePrefix("models/")}" } ?: "Offline OCR"

@Composable
internal fun RecognitionMethodMenu(current: AiOcrConfig?,onSelect: (AiOcrConfig?) -> Unit,onClose: () -> Unit) {
    val context = LocalContext.current
    val openSettings = LocalOpenSettings.current
    var setup by remember { mutableStateOf(false) }
    var childBack by remember { mutableStateOf<(() -> Boolean)?>(null) }
    var title by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableStateOf<(() -> Unit)?>(null) }
    val scroll = androidx.compose.foundation.rememberScrollState()
    var choices by remember { mutableStateOf<List<AiOcrConfig>?>(null) }
    LaunchedEffect(Unit) { choices = withContext(Dispatchers.IO) { RecognitionModels.available(context) } }
    if (setup) {
        fun back() { if (childBack?.invoke() != true) setup = false }
        androidx.compose.ui.window.Dialog(onDismissRequest = ::back,properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            androidx.activity.compose.BackHandler { back() }
            Surface(Modifier.fillMaxSize()) {
                com.naeemhashmi.pdfeditor.ui.components.ToolScaffold(title ?: "Recognition model",onBack = ::back,actions = {
                    refresh?.let { action -> IconButton(onClick = action) { Icon(androidx.compose.material.icons.Icons.Outlined.Refresh,"Refresh models") } }
                }) { padding ->
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(horizontal = 16.dp)) {
                        AiOcrSettings(onChildBackChanged = { childBack = it },onChildPageChanged = { page,action -> title = page;refresh = action },initialConfig = current,
                            onUseConfig = { config -> onSelect(config);onClose() })
                    }
                }
            }
        }
        return
    }
    ActionDialog("Recognition method",onClose) {
        Text("Current: ${recognitionLabel(current)}",style = MaterialTheme.typography.bodyMedium)
        Text("Default: ${recognitionLabel(AiPreferences(context).activeConfig())}",style = MaterialTheme.typography.bodySmall)
        Text("Used for unfinished pages; saved text and edits are kept.",style = MaterialTheme.typography.bodySmall)
        fun selected(value: AiOcrConfig?) = current?.let { value != null && it.provider == value.provider && it.model == value.model && it.pagesPerRequest == value.pagesPerRequest } ?: (value == null)
        DropdownMenuItem(text = { Text("Offline OCR") },leadingIcon = { Icon(if (current == null) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,null) },
            modifier = Modifier.semantics { role = Role.RadioButton;this.selected = current == null },onClick = { onSelect(null);onClose() })
        choices?.forEach { config ->
            DropdownMenuItem(text = { Text(recognitionLabel(config) + " · ${config.pagesPerRequest} pages") },leadingIcon = { Icon(if (selected(config)) Icons.Outlined.RadioButtonChecked else Icons.Outlined.RadioButtonUnchecked,null) },
                modifier = Modifier.semantics { role = Role.RadioButton;this.selected = selected(config) },onClick = { onSelect(config);onClose() })
        } ?: LinearProgressIndicator()
        MenuAction("Choose AI model…",{ setup = true })
        MenuAction("Default recognition settings",{ onClose();openSettings("Text recognition (OCR)") })
    }
}
