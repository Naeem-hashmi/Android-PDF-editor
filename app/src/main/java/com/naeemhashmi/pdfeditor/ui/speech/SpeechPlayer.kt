package com.naeemhashmi.pdfeditor.ui.speech

import android.app.Application
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
internal fun speechRateLabel(rate: Float) = if (kotlin.math.abs(rate-1f) < 0.001f) "Normal" else "${String.format(Locale.ROOT,"%.2f",rate).trimEnd('0').trimEnd('.')} times"

internal data class SpeechPages(val index: Int,val total: Int,val label: String = "Page",val onPage: (Int) -> Unit)

@Composable
internal fun SpeechPlayer(controller: SpeechController,modifier: Modifier = Modifier,pages: SpeechPages? = null) {
    val state by controller.state.collectAsStateWithLifecycle()
    var seeking by remember { mutableStateOf<Float?>(null) }
    Surface(modifier.fillMaxWidth().semantics { paneTitle = "Document audio" },tonalElevation = 1.dp) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                Slider(value = seeking ?: state.sentence.toFloat(),onValueChange = { seeking = it },onValueChangeFinished = { seeking?.let { controller.seek(it.roundToInt()) };seeking = null },
                    valueRange = 0f..(state.sentences-1).coerceAtLeast(1).toFloat(),enabled = state.ready && state.sentences > 1,
                    modifier = Modifier.weight(1f).semantics { contentDescription = "Reading position";stateDescription = if (state.sentences > 0) "Sentence ${(seeking?.roundToInt() ?: state.sentence)+1} of ${state.sentences}" else "No readable sentences" })
                if (state.sentences > 0) Text(if (state.finished) "Finished" else if (state.estimatedRemainingSeconds < 60) "About ${state.estimatedRemainingSeconds.coerceAtLeast(1)} sec" else "About ${((state.estimatedRemainingSeconds+59)/60).coerceAtLeast(1)} min",style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = if (state.finished) "Reading complete" else "Estimated listening time remaining, about ${state.estimatedRemainingSeconds.coerceAtLeast(1)} seconds" })
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp),horizontalArrangement = Arrangement.Center,verticalAlignment = Alignment.CenterVertically) {
                pages?.let { p -> IconButton(onClick = { p.onPage(p.index-1) },enabled = p.index > 0,modifier = Modifier.semantics { stateDescription = if (p.total > 0) "${p.label} ${p.index+1} of ${p.total}" else "No pages" }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,"Previous ${p.label.lowercase()}") } }
                IconButton(onClick = { controller.seek(state.sentence-1) },enabled = state.ready && state.sentence > 0) { Icon(Icons.Outlined.SkipPrevious,"Previous sentence") }
                FilledIconButton(onClick = { if (state.playing) controller.pause() else controller.play() },enabled = state.ready && state.sentences > 0,modifier = Modifier.size(56.dp),shape = androidx.compose.foundation.shape.CircleShape) { Icon(if (state.playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,if (state.playing) "Pause reading" else "Play reading",Modifier.size(32.dp)) }
                IconButton(onClick = { controller.seek(state.sentence+1) },enabled = state.ready && state.sentence < state.sentences-1) { Icon(Icons.Outlined.SkipNext,"Next sentence") }
                pages?.let { p -> IconButton(onClick = { p.onPage(p.index+1) },enabled = p.index < p.total-1,modifier = Modifier.semantics { stateDescription = if (p.total > 0) "${p.label} ${p.index+1} of ${p.total}" else "No pages" }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,"Next ${p.label.lowercase()}") } }
            }
            state.error?.let { Text(it,Modifier.padding(vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },style = MaterialTheme.typography.bodySmall,color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
internal fun GoToReadingPage(pages: SpeechPages,onClose: () -> Unit) {
    var number by remember { mutableStateOf("") }
    val target = number.toIntOrNull()?.takeIf { it in 1..pages.total }
    AlertDialog(onDismissRequest = onClose,title = { Text("Go to ${pages.label.lowercase()}") },text = {
        OutlinedTextField(number,{ number = it },label = { Text("${pages.label} number, 1 to ${pages.total}") },singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),isError = number.isNotEmpty() && target == null)
    },confirmButton = { TextButton(onClick = { target?.let { pages.onPage(it-1);onClose() } },enabled = target != null) { Text("Go") } },dismissButton = { TextButton(onClick = onClose) { Text("Close") } })
}

@Composable
private fun SpeechRateControl(controller: SpeechController) {
    val state by controller.state.collectAsStateWithLifecycle()
    var rate by remember(state.options.rate) { mutableFloatStateOf(state.options.rate) }
    Text("Playback speed: ${speechRateLabel(rate)}")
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
        SettingSelect<String?>("Language",state.options.language,languages,{ lang -> state.voices.firstOrNull { it.languageTag == lang && !it.network }?.let { controller.selectVoice(it.id) } ?: state.voices.firstOrNull { it.languageTag == lang }?.let { controller.selectVoice(it.id) } },enabled = languages.isNotEmpty()) { it?.let { tag -> speechLanguageLabel(tag) } ?: "No available language" }
        if (voices.size > 1) SettingSelect<String?>("Voice",state.options.voice,voices.map { it.id },{ it?.let(controller::selectVoice) }) { id -> voices.find { it.id == id }?.let { speechVoiceLabel(it,state.voices) } ?: "Not selected" }
        SpeechRateControl(controller)
        com.naeemhashmi.pdfeditor.ui.tools.LabeledSwitch("Continue to next page",state.options.autoPage,controller::autoPage,"Read the next saved page automatically")
        Button(onClick = { if (state.testing) controller.pause() else controller.testVoice() },enabled = state.ready,modifier = Modifier.fillMaxWidth()) {
            Icon(if (state.testing) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp,null)
            Spacer(Modifier.width(8.dp));Text(if (state.testing) "Stop voice test" else "Test voice")
        }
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
    DisposableEffect(controller) { onDispose { if (controller.state.value.testing) controller.pause() } }
    Dialog(onDismissRequest = onClose,properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            ToolScaffold("Voice settings",onBack = onClose) { padding ->
                androidx.compose.foundation.rememberScrollState().let { scroll ->
                    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(16.dp)) { SpeechSettingsContent(controller) }
                }
            }
        }
    }
}
