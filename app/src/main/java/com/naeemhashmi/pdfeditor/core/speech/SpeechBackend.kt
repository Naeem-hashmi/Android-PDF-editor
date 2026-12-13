package com.naeemhashmi.pdfeditor.core.speech

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.io.File
import java.util.Locale

data class SpeechEngineInfo(val id: String,val label: String)
data class SpeechVoiceInfo(val id: String,val languageTag: String,val label: String,val network: Boolean)
internal interface SpeechCallbacks {
    fun ready(engineId: String,engines: List<SpeechEngineInfo>,voices: List<SpeechVoiceInfo>,defaultVoice: String?)
    fun done(id: String)
    fun range(id: String,start: Int)
    fun error(id: String,message: String)
}
internal fun installedSpeechEngines(context: Context): List<SpeechEngineInfo> = runCatching {
    context.packageManager.queryIntentServices(android.content.Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE),android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).mapNotNull { info ->
        info.serviceInfo?.let { SpeechEngineInfo(it.packageName,info.loadLabel(context.packageManager).toString()) }
    }.distinctBy { it.id }.sortedBy { it.label }
}.getOrDefault(emptyList())
internal interface SpeechBackend : AutoCloseable {
    val engines: List<SpeechEngineInfo> get() = emptyList()
    val inputLimit: Int
    fun configure(voice: SpeechVoiceInfo?,rate: Float): Boolean
    fun speak(text: String,id: String): Boolean
    fun synthesize(text: String,id: String,file: File): Boolean
    fun stop()
}
internal fun speechError(code: Int): String = when(code) {
    TextToSpeech.ERROR_NETWORK,TextToSpeech.ERROR_NETWORK_TIMEOUT -> "The speech engine couldn't connect. Check its network access or choose an offline voice."
    TextToSpeech.ERROR_NOT_INSTALLED_YET -> "This voice needs speech data. Install it in Android speech settings, then retry."
    TextToSpeech.ERROR_INVALID_REQUEST -> "The speech engine rejected this text or voice. Choose another voice and retry."
    TextToSpeech.ERROR_OUTPUT -> "The speech engine couldn't write or play audio. Check audio output and available storage."
    else -> "The speech engine couldn't complete this sentence. Retry or choose another engine."
}
/** An explicit choice must never fall back to a different provider's engine. */
internal class SelectedSpeechContext(base: Context,private val selected: String?) : android.content.ContextWrapper(base) {
    override fun getApplicationContext(): Context = this
    private fun allowed(service: android.content.Intent) = selected == null || (service.`package` ?: service.component?.packageName) == selected
    override fun bindService(service: android.content.Intent,connection: android.content.ServiceConnection,flags: Int): Boolean =
        allowed(service) && super.bindService(service,connection,flags)
    override fun bindService(service: android.content.Intent,flags: Int,executor: java.util.concurrent.Executor,connection: android.content.ServiceConnection): Boolean =
        allowed(service) && super.bindService(service,flags,executor,connection)
}

internal class AndroidSpeechBackend(context: Context,engine: String?,private val callbacks: SpeechCallbacks) : SpeechBackend {
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private lateinit var tts: TextToSpeech
    init {
        require(engine == null || installedSpeechEngines(context).any { it.id == engine }) { "The selected speech engine is unavailable. Choose an installed engine in speech settings." }
        tts = TextToSpeech(SelectedSpeechContext(context.applicationContext,engine),{ status -> main.post {
            if (!closed) {
                val engines = tts.engines.orEmpty().map { SpeechEngineInfo(it.name,it.label) }
                if (status != TextToSpeech.SUCCESS) { callbacks.ready(engine ?: tts.defaultEngine.orEmpty(),engines,emptyList(),null);callbacks.error("init","No usable speech voice is ready. Select an installed engine and language in speech settings.") }
                else {
                    tts.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String) {}
                        override fun onStop(id: String,interrupted: Boolean) { main.post { if (!closed) callbacks.error(id,"Speech was interrupted. Retry to continue from saved audio.") } }
                        override fun onDone(id: String) { main.post { if (!closed) callbacks.done(id) } }
                        @Deprecated("Deprecated in Java") override fun onError(id: String) { onError(id,TextToSpeech.ERROR) }
                        override fun onError(id: String,code: Int) { main.post { if (!closed) callbacks.error(id,speechError(code)) } }
                        override fun onRangeStart(id: String,start: Int,end: Int,frame: Int) { main.post { if (!closed) callbacks.range(id,start) } }
                    })
                    val voices = tts.voices.orEmpty().map { SpeechVoiceInfo(it.name,it.locale.toLanguageTag(),it.name,it.isNetworkConnectionRequired) }.sortedWith(compareBy({it.languageTag},{it.network},{it.label}))
                    val usable = if (voices.isNotEmpty()) voices else tts.availableLanguages.orEmpty().map { SpeechVoiceInfo("locale:${it.toLanguageTag()}",it.toLanguageTag(),it.getDisplayName(it),false) }
                    callbacks.ready(engine ?: tts.defaultEngine.orEmpty(),engines,usable,tts.voice?.name)
                }
            }
        } },engine)
    }
    override val engines get() = tts.engines.orEmpty().map { SpeechEngineInfo(it.name,it.label) }
    override val inputLimit get() = (TextToSpeech.getMaxSpeechInputLength()-1).coerceAtLeast(8)
    override fun configure(voice: SpeechVoiceInfo?,rate: Float): Boolean {
        if (closed) return false
        if (voice != null) {
            val result = if (voice.id.startsWith("locale:")) tts.setLanguage(Locale.forLanguageTag(voice.languageTag))
                else tts.voices?.find { it.name == voice.id }?.let(tts::setVoice) ?: TextToSpeech.ERROR
            if (result < TextToSpeech.SUCCESS) return false
        }
        return tts.setSpeechRate(rate) == TextToSpeech.SUCCESS
    }
    override fun speak(text: String,id: String) = !closed && tts.speak(text,TextToSpeech.QUEUE_FLUSH,Bundle(),id) == TextToSpeech.SUCCESS
    override fun synthesize(text: String,id: String,file: File) = !closed && tts.synthesizeToFile(text,Bundle(),file,id) == TextToSpeech.SUCCESS
    override fun stop() { if (!closed) tts.stop() }
    override fun close() { if (!closed) { closed = true;tts.stop();tts.shutdown() } }
}
