package com.naeemhashmi.pdfeditor.core.speech

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.File
import java.util.Locale
import java.util.UUID

/** Completed validated chunks survive Retry while this export screen remains open. */
internal class SpeechExportCheckpoint(private val context: Context,val text: String,val options: SpeechOptions) : AutoCloseable {
    private var directory: File? = null
    internal var pieces = emptyList<String>()
    internal val files = mutableListOf<File>()
    internal var format: ByteArray? = null
    internal fun folder(): File = directory ?: File.createTempFile("speech-export-","",context.cacheDir).apply {
        check(delete() && mkdirs()) { "Could not create temporary audio storage." };directory = this
    }
    override fun close() { directory?.deleteRecursively();directory = null;files.clear();pieces = emptyList();format = null }
}

/** AOSP synthesis uses a caller-specific QUEUE_ADD queue; never stop another app or engine service. */
internal suspend fun exportSpeech(context: Context,text: String,options: SpeechOptions,target: File,onProgress: (Int,Int) -> Unit,
    checkpoint: SpeechExportCheckpoint? = null,onStatus: (String) -> Unit = {},timeoutMillis: Long = 45_000,
    factory: (String?,SpeechCallbacks) -> SpeechBackend = { engine,callbacks -> AndroidSpeechBackend(context,engine,callbacks) }) {
    require(text.isNotBlank()) { "There is no text to export." }
    val session = checkpoint ?: SpeechExportCheckpoint(context,text,options)
    require(session.text == text && session.options == options) { "The text or voice changed. Start a new audio export." }
    var backend: SpeechBackend? = null
    var completions: Channel<Pair<String,String?>>? = null
    var generation = 0
    suspend fun connect() {
        withContext(Dispatchers.Main.immediate) { backend?.close() };completions?.close()
        val ready = CompletableDeferred<List<SpeechVoiceInfo>>()
        val channel = Channel<Pair<String,String?>>(16);completions = channel
        val current = ++generation
        withContext(Dispatchers.Main.immediate) {
            backend = factory(options.engine,object : SpeechCallbacks {
                override fun ready(engineId: String,engines: List<SpeechEngineInfo>,voices: List<SpeechVoiceInfo>,defaultVoice: String?) { ready.complete(voices) }
                override fun done(id: String) { if (generation == current) channel.trySend(id to null) }
                override fun range(id: String,start: Int) {}
                override fun error(id: String,message: String) { if (id == "init") ready.completeExceptionally(IllegalStateException(message)) else if (generation == current) channel.trySend(id to message) }
            })
        }
        val voices = withTimeout(timeoutMillis) { ready.await() }
        val voice = if (options.voice != null) voices.find { it.id == options.voice }
            else voices.find { it.languageTag == options.language && !it.network } ?: voices.firstOrNull()
        check(voice != null) { "The selected voice is unavailable. Open Voice settings, install its data or choose another voice, then start a new export." }
        check(withContext(Dispatchers.Main.immediate) { backend!!.configure(voice,options.rate) }) { "The selected voice is not ready. Install its speech data in Android settings." }
        if (session.pieces.isEmpty()) {
            val limit = minOf(backend!!.inputLimit,400).coerceAtLeast(8)
            session.pieces = speechSentences(text,Locale.forLanguageTag(voice.languageTag)).flatMap { speechChunks(it.text,limit) }
        }
    }
    try {
        session.folder()
        if (session.files.size < session.pieces.size || session.pieces.isEmpty()) connect()
        require(session.pieces.isNotEmpty()) { "There is no text to export." }
        onProgress(session.files.size,session.pieces.size)
        while (session.files.size < session.pieces.size) {
            currentCoroutineContext().ensureActive()
            val index = session.files.size
            var saved = false
            var last: Exception? = null
            for (attempt in 0..2) {
                currentCoroutineContext().ensureActive()
                val id = "export-${UUID.randomUUID()}"
                val file = File(session.folder(),"$id.wav")
                try {
                    if (attempt > 0) {
                        onStatus("Voice interrupted. Retrying ${attempt} of 2; completed audio is kept.")
                        delay(500L*attempt);connect()
                    } else onStatus("Creating audio…")
                    check(withContext(Dispatchers.Main.immediate) { backend!!.synthesize(session.pieces[index],id,file) }) { "The voice engine rejected audio creation. It may not support file export." }
                    withTimeout(timeoutMillis) {
                        while (true) { val (done,error) = completions!!.receive();if (done == id) { check(error == null) { error.orEmpty() };break } }
                    }
                    val format = withContext(Dispatchers.IO) { WavAudio.audioFormat(file) }
                    check(session.format?.contentEquals(format) != false) { "The engine changed audio format. Choose one stable voice and start a new export." }
                    session.format = format;session.files += file;saved = true
                    onProgress(session.files.size,session.pieces.size);break
                } catch (cancelled: CancellationException) {
                    if (cancelled !is TimeoutCancellationException) throw cancelled
                    last = IllegalStateException("The voice engine did not respond. It may be busy with screen-reader speech or an online voice request.")
                } catch (failure: Exception) { last = failure }
                withContext(NonCancellable+Dispatchers.Main.immediate) { backend?.close() };backend = null
                file.delete()
            }
            if (!saved) throw IllegalStateException("${last?.message ?: "The voice could not create audio."} Completed audio is kept here. Choose Retry export to continue; if it repeats, test this voice in Voice settings or use another installed voice.",last)
        }
        onStatus("Finishing audio file…")
        withContext(Dispatchers.IO) { val job = currentCoroutineContext();WavAudio.merge(session.files,target) { job.ensureActive() } }
        onProgress(session.pieces.size,session.pieces.size)
    } finally {
        withContext(NonCancellable+Dispatchers.Main.immediate) { generation++;backend?.close() }
        completions?.close()
        if (checkpoint == null) withContext(NonCancellable+Dispatchers.IO) { session.close() }
    }
}
