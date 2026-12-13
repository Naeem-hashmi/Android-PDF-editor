package com.naeemhashmi.pdfeditor.ui.speech

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.naeemhashmi.pdfeditor.core.speech.*
import com.naeemhashmi.pdfeditor.ui.components.SettingSelect
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun SpeechExportDialog(title: String,currentText: String,wholeDocument: suspend () -> String,wholeReady: Boolean,
    paged: Boolean,options: SpeechOptions,onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entire by remember { mutableStateOf(!paged) }
    var progress by remember { mutableStateOf(0 to 0) }
    var checkpoint by remember { mutableStateOf<SpeechExportCheckpoint?>(null) }
    var status by remember { mutableStateOf("Starting voice…") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var output by remember { mutableStateOf<File?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        val file = output
        if (uri != null && file != null) scope.launch {
            busy = true
            try {
                withContext(Dispatchers.IO) {
                    val currentJob = currentCoroutineContext()
                    context.contentResolver.openOutputStream(uri)?.use { destination -> file.inputStream().use { source ->
                        val buffer = ByteArray(65536)
                        while (true) { currentJob.ensureActive();val size = source.read(buffer);if (size < 0) break;destination.write(buffer,0,size) }
                    } } ?: throw java.io.IOException("The destination is unavailable")
                }
                android.widget.Toast.makeText(context,"Audio saved",android.widget.Toast.LENGTH_SHORT).show();onClose()
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable+Dispatchers.IO) { runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver,uri) } }
                throw cancelled
            } catch (_: Exception) {
                val removed = withContext(Dispatchers.IO) { runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver,uri) }.getOrDefault(false) }
                error = if (removed) "Couldn't save the audio. Choose another location and retry." else "Couldn't finish saving audio. Remove any incomplete destination file and choose another location."
            }
            finally { busy = false }
        }
    }
    fun chooseSave() {
        try { save.launch(com.naeemhashmi.pdfeditor.core.storage.FileStore.sanitize(title.substringBeforeLast('.').take(80))+".wav") }
        catch (_: Exception) { error = "Android couldn't open the save picker. Your exported audio is ready; retry Save audio." }
    }
    DisposableEffect(Unit) { onDispose { job?.cancel();output?.delete();checkpoint?.close() } }
    fun cancel() { job?.cancel();onClose() }
    AlertDialog(onDismissRequest = ::cancel,title = { Text("Export as audio") },text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (paged && !busy && output == null) SettingSelect("Export text",entire,if (wholeReady) listOf(false,true) else listOf(false),{ entire = it }) { if (it) "Whole document" else "Current page" }
            if (!wholeReady && paged) Text("Whole-document export is available after every page is recognized.",style = MaterialTheme.typography.bodySmall)
            Text("Audio file (WAV)",style = MaterialTheme.typography.bodySmall)
            Text("Voice language: ${speechLanguageLabel(options.language)}",style = MaterialTheme.typography.bodySmall)
            if (busy) {
                val (done,total) = progress
                if (total > 0) { LinearProgressIndicator(progress = { done.toFloat()/total },modifier = Modifier.fillMaxWidth());Text("${done*100/total}% complete",Modifier.semantics { contentDescription = "Audio export ${done*100/total} percent complete";liveRegion = LiveRegionMode.Polite }) }
                else LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(status,Modifier.semantics { liveRegion = LiveRegionMode.Polite },style = MaterialTheme.typography.bodySmall)
            }
            error?.let { Text(it,Modifier.semantics { liveRegion = LiveRegionMode.Polite },color = MaterialTheme.colorScheme.error) }
            if (output != null) Text("Audio is ready to save",Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    },confirmButton = { TextButton(enabled = !busy,onClick = {
        val ready = output
        if (ready != null) chooseSave()
        else {
            busy = true;error = null
            job = scope.launch {
                var temporary: File? = null
                try {
                    val target = File.createTempFile("pagewell-audio-",".wav",context.cacheDir)
                    temporary = target
                    val text = if (entire) withContext(Dispatchers.IO) { wholeDocument() } else currentText
                    val session = checkpoint?.takeIf { it.text == text && it.options == options } ?: SpeechExportCheckpoint(context,text,options).also { checkpoint?.close();checkpoint = it }
                    exportSpeech(context,text,options,target,onProgress = { done,total -> progress = done to total },checkpoint = session,onStatus = { status = it })
                    output = target;busy = false
                    chooseSave()
                } catch (_: TimeoutCancellationException) { temporary?.delete();error = "The voice did not respond. Retry export to continue from completed audio, or test another voice in Voice settings." }
                catch (cancelled: CancellationException) { temporary?.delete();throw cancelled }
                catch (failure: Exception) { temporary?.delete();error = if (failure is java.io.IOException) "Couldn’t create audio. Check available storage, then retry to continue from completed audio." else failure.message ?: "Audio export failed. Try another voice." }
                finally { busy = false }
            }
        }
    }) { Text(if (output != null) "Save audio" else if (checkpoint != null && error != null) "Retry export" else "Export WAV") } },dismissButton = { TextButton(onClick = ::cancel) { Text(if (busy) "Cancel export" else "Close") } })
}
