package com.naeemhashmi.pdfeditor.ui.speech

import android.app.Application
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.naeemhashmi.pdfeditor.core.speech.*
import com.naeemhashmi.pdfeditor.ui.common.ActionDialog
import com.naeemhashmi.pdfeditor.ui.components.SettingSelect
import com.naeemhashmi.pdfeditor.ui.components.ToolScaffold
import java.util.Locale
import kotlin.math.roundToInt

internal class SpeechViewModel(application: Application) : AndroidViewModel(application) {
    val controller = SpeechController(application)
    override fun onCleared() { controller.close() }
}
@Composable
internal fun rememberSpeechController(key: String): SpeechController {
    val app = LocalContext.current.applicationContext as Application
    val model: SpeechViewModel = viewModel(key = "speech:$key") { SpeechViewModel(app) }
    DisposableEffect(model) { model.controller.activate();model.controller.refreshPreferences();onDispose { model.controller.deactivate() } }
    return model.controller
}
internal fun speechRateLabel(rate: Float) = "${String.format(Locale.ROOT,"%.2f",rate).trimEnd('0').trimEnd('.')}×"

@Composable
internal fun SpeechPlayer(controller: SpeechController,modifier: Modifier = Modifier) {
    val state by controller.state.collectAsStateWithLifecycle()
    var settings by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf<Float?>(null) }
    Surface(modifier.fillMaxWidth().semantics { paneTitle = "Document audio" },tonalElevation = 1.dp) {
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { controller.seek(state.sentence-1) },enabled = state.ready && state.sentence > 0) { Icon(Icons.Outlined.SkipPrevious,"Previous sentence") }
                IconButton(onClick = { if (state.playing) controller.pause() else controller.play() },enabled = state.ready && state.sentences > 0) { Icon(if (state.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,if (state.playing) "Pause reading" else "Play reading") }
                IconButton(onClick = { controller.seek(state.sentence+1) },enabled = state.ready && state.sentence < state.sentences-1) { Icon(Icons.Outlined.SkipNext,"Next sentence") }
                Slider(value = seeking ?: state.sentence.toFloat(),onValueChange = { seeking = it },onValueChangeFinished = { seeking?.let { controller.seek(it.roundToInt()) };seeking = null },
                    valueRange = 0f..(state.sentences-1).coerceAtLeast(1).toFloat(),enabled = state.ready && state.sentences > 1,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Reading position";stateDescription = if (state.sentences > 0) "Sentence ${(seeking?.roundToInt() ?: state.sentence)+1} of ${state.sentences}" else "No readable sentences" })
                com.naeemhashmi.pdfeditor.ui.common.MenuIconButton(onClick = { speed = true },enabled = state.ready,modifier = Modifier.sizeIn(minWidth = 48.dp,minHeight = 48.dp).semantics { contentDescription = "Speech speed";stateDescription = speechRateLabel(state.options.rate) }) { Text(speechRateLabel(state.options.rate),style = MaterialTheme.typography.labelMedium,maxLines = 1) }
                IconButton(onClick = { settings = true }) { Icon(Icons.Outlined.RecordVoiceOver,"Speech settings") }
            }
            state.error?.let { Text(it,Modifier.padding(horizontal = 12.dp,vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.error) }
        }
    }
    if (speed) ActionDialog("Speech speed",{ speed = false }) { SpeechRateControl(controller) }
    if (settings) SpeechSettingsDialog(controller) { settings = false }
}

@Composable
private fun SpeechRateControl(controller: SpeechController) {
    val state by controller.state.collectAsStateWithLifecycle()
    var rate by remember(state.options.rate) { mutableFloatStateOf(state.options.rate) }
    Text("Speed ${speechRateLabel(rate)}")
    Slider(rate,{ rate = it },onValueChangeFinished = { controller.rate(rate) },valueRange = 0.25f..3f,enabled = state.ready,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Speech rate";stateDescription = speechRateLabel(rate) })
}

@Composable
internal fun SpeechSettingsContent(controller: SpeechController) {
    val state by controller.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notice by remember { mutableStateOf<String?>(null) }
    val languages = state.voices.map { it.languageTag }.distinct()
    val voices = state.voices.filter { it.languageTag == state.options.language }
    Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.engines.isEmpty()) Text(state.error ?: "Loading installed speech engines…",Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        SettingSelect<String?>("Speech engine",state.options.engine,state.engines.map { it.id },{ id -> id?.let(controller::selectEngine) },enabled = state.engines.isNotEmpty()) { id -> state.engines.find { it.id == id }?.label ?: "Not selected" }
        SettingSelect<String?>("Language",state.options.language,languages,{ lang -> state.voices.firstOrNull { it.languageTag == lang && !it.network }?.let { controller.selectVoice(it.id) } ?: state.voices.firstOrNull { it.languageTag == lang }?.let { controller.selectVoice(it.id) } },enabled = languages.isNotEmpty()) { it?.let { tag -> Locale.forLanguageTag(tag).displayName } ?: "No available language" }
        if (voices.size > 1) SettingSelect<String?>("Voice",state.options.voice,voices.map { it.id },{ it?.let(controller::selectVoice) }) { id -> voices.find { it.id == id }?.let { "${it.label} · ${if (it.network) "Online" else "On-device"}" } ?: "Not selected" }
        SpeechRateControl(controller)
        com.naeemhashmi.pdfeditor.ui.tools.LabeledSwitch("Continue to next page",state.options.autoPage,controller::autoPage,"Read the next saved page automatically")
        state.error?.let { Text(it,Modifier.semantics { liveRegion = LiveRegionMode.Polite },color = MaterialTheme.colorScheme.error) }
        com.naeemhashmi.pdfeditor.ui.components.SettingActionRow("Android speech settings","Install or manage engine voice data") {
            try { context.startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
            catch (_: Exception) { notice = "Open Android Settings → Accessibility → Text-to-speech to install voice data." }
        }
        notice?.let { Text(it,Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    }
}

@Composable
internal fun SpeechSettingsDialog(controller: SpeechController,onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose,properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            ToolScaffold("Speech settings",onBack = onClose) { padding ->
                androidx.compose.foundation.rememberScrollState().let { scroll ->
                    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(16.dp)) { SpeechSettingsContent(controller) }
                }
            }
        }
    }
}
