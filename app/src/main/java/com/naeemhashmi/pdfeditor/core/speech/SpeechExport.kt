package com.naeemhashmi.pdfeditor.core.speech

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.File
import java.util.Locale

/** A separate engine connection keeps synthesis callbacks isolated from the reading player. */
internal suspend fun exportSpeech(context: Context,text: String,options: SpeechOptions,target: File,onProgress: (Int,Int) -> Unit,
    factory: (String?,SpeechCallbacks) -> SpeechBackend = { engine,callbacks -> AndroidSpeechBackend(context,engine,callbacks) }) {
    require(text.isNotBlank()) { "There is no text to export." }
    val ready = CompletableDeferred<List<SpeechVoiceInfo>>()
    val completions = Channel<Pair<String,String?>>(Channel.UNLIMITED)
    val temp = File.createTempFile("speech-export-","",context.cacheDir).apply { delete();check(mkdirs()) }
    var backend: SpeechBackend? = null
    try {
        withContext(Dispatchers.Main.immediate) {
            backend = factory(options.engine,object : SpeechCallbacks {
                override fun ready(engineId: String,engines: List<SpeechEngineInfo>,voices: List<SpeechVoiceInfo>,defaultVoice: String?) { ready.complete(voices) }
                override fun done(id: String) { completions.trySend(id to null) }
                override fun range(id: String,start: Int) {}
                override fun error(id: String,message: String) { if (id == "init") ready.completeExceptionally(IllegalStateException(message)) else completions.trySend(id to message) }
            })
        }
        val voices = withTimeout(30_000) { ready.await() }
        val voice = voices.find { it.id == options.voice } ?: voices.find { it.languageTag == options.language && !it.network } ?: voices.firstOrNull()
        check(voice != null) { "No speech voice is available. Select an engine and language first." }
        check(withContext(Dispatchers.Main.immediate) { backend!!.configure(voice,options.rate) }) { "The selected speech voice is not ready." }
        val limit = minOf(backend!!.inputLimit,2000)
        val pieces = speechSentences(text,Locale.forLanguageTag(voice.languageTag)).flatMap { speechChunks(it.text,limit) }
        require(pieces.isNotEmpty())
        val files = mutableListOf<File>()
        for ((index,piece) in pieces.withIndex()) {
            currentCoroutineContext().ensureActive()
            val file = File(temp,"$index.wav");val id = "export-$index"
            onProgress(index,pieces.size)
            check(withContext(Dispatchers.Main.immediate) { backend!!.synthesize(piece,id,file) }) { "The speech engine rejected audio export." }
            withTimeout(120_000) {
                while (true) { val (done,error) = completions.receive();if (done == id) { check(error == null) { error.orEmpty() };break } }
            }
            check(file.isFile) { "The speech engine did not save audio. Try another engine." }
            files += file
        }
        withContext(Dispatchers.IO) { val job = currentCoroutineContext();WavAudio.merge(files,target) { job.ensureActive() } }
        onProgress(pieces.size,pieces.size)
    } finally {
        withContext(NonCancellable+Dispatchers.Main.immediate) { backend?.close() }
        completions.close();withContext(NonCancellable+Dispatchers.IO) { temp.deleteRecursively() }
    }
}
