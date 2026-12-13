package com.naeemhashmi.pdfeditor.core.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class SpeechOptions(val engine: String? = null,val voice: String? = null,val language: String? = null,val rate: Float = 1f,val autoPage: Boolean = false)
class SpeechPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("document-speech",Context.MODE_PRIVATE)
    fun read() = SpeechOptions(prefs.getString("engine",null),prefs.getString("voice",null),prefs.getString("language",null),prefs.getFloat("rate",1f).coerceIn(0.25f,3f),prefs.getBoolean("autoPage",false))
    fun save(value: SpeechOptions) { check(prefs.edit().putString("engine",value.engine).putString("voice",value.voice).putString("language",value.language).putFloat("rate",value.rate.coerceIn(0.25f,3f)).putBoolean("autoPage",value.autoPage).commit()) { "Couldn't save speech settings." } }
}
data class SpeechState(val ready: Boolean = false,val engines: List<SpeechEngineInfo> = emptyList(),val voices: List<SpeechVoiceInfo> = emptyList(),
    val options: SpeechOptions = SpeechOptions(),val playing: Boolean = false,val sentence: Int = 0,val sentences: Int = 0,val error: String? = null,val finished: Boolean = false,val testing: Boolean = false,val estimatedRemainingSeconds: Int = 0)

internal enum class PageAdvance { MOVED,FINISHED,NOT_READY }

internal class SpeechController(context: Context,private val factory: (String?,SpeechCallbacks) -> SpeechBackend = { engine,callbacks -> AndroidSpeechBackend(context,engine,callbacks) }) : AutoCloseable {
    private val application = context.applicationContext
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
    private val focus = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setOnAudioFocusChangeListener { change -> if (change == android.media.AudioManager.AUDIOFOCUS_LOSS || change == android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT || change == android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) pause() }.build()
    private val preferences = SpeechPreferences(context)
    private var lastStored = preferences.read()
    private val main = Handler(Looper.getMainLooper())
    private val mutable = MutableStateFlow(SpeechState(options = preferences.read()))
    val state = mutable.asStateFlow()
    private var backend: SpeechBackend? = null
    private var generation = 0
    private var utterance = 0
    private var activeId: String? = null
    private var voiceTestTimeout: Runnable? = null
    private var original = ""
    private var documentKey: String? = null
    private var sentences = emptyList<SpeechSentence>()
    private var chunks = emptyList<String>()
    private var piece = 0
    private var offset = 0
    private var spokenOffset = 0
    private var nextPage: (() -> PageAdvance)? = null
    private var awaitingNext = false
    private var closed = false
    init { initialize() }
    private fun update(transform: (SpeechState) -> SpeechState) { mutable.value = transform(mutable.value) }
    private fun initialize() {
        main.removeCallbacksAndMessages(null)
        val version = ++generation
        backend?.close();activeId = null
        update { it.copy(ready = false,playing = false,error = null,engines = installedSpeechEngines(application)) }
        val timeout = Runnable { if (!closed && generation == version && !mutable.value.ready) fail("The speech engine did not start. Choose another engine or retry in speech settings.") }
        main.postDelayed(timeout,30_000)
        backend = try { factory(mutable.value.options.engine,object : SpeechCallbacks {
            override fun ready(engineId: String,engines: List<SpeechEngineInfo>,voices: List<SpeechVoiceInfo>,defaultVoice: String?) { main.post {
                if (!closed && generation == version) {
                    main.removeCallbacks(timeout)
                    val options = mutable.value.options
                    val voice = voices.find { it.id == options.voice } ?: voices.find { it.languageTag == options.language && !it.network } ?: voices.find { it.id == defaultVoice } ?: voices.firstOrNull()
                    val selected = options.copy(engine = engineId.takeIf { it.isNotBlank() },voice = voice?.id,language = voice?.languageTag)
                    update { it.copy(engines = engines,voices = voices,options = selected,ready = voices.isNotEmpty(),error = null) }
                    if (voices.isEmpty()) fail("This engine has no available voice. Install speech data or choose another engine.")
                    else if (backend?.configure(voice,selected.rate) != true) { update { it.copy(ready = false) };fail("This voice is not ready. Install its speech data or choose another voice.") }
                    rebuild()
                }
            } }
            override fun done(id: String) { if (!closed && version == generation && id == activeId) { if (mutable.value.testing) pause() else completed() } }
            override fun range(id: String,start: Int) { if (!mutable.value.testing && version == generation && id == activeId) offset = (spokenOffset+start).coerceIn(0,chunks.getOrNull(piece)?.length ?: 0) }
            override fun error(id: String,message: String) { if (!closed && version == generation && (id == activeId || id == "init")) fail(message) }
        }) } catch (_: Exception) { main.removeCallbacks(timeout);fail("The speech engine could not start. Select another installed engine in speech settings.");null }
    }
    fun refreshPreferences() { val next = preferences.read();if (next != lastStored) { lastStored = next;update { it.copy(options = next) };initialize() } }
    fun load(key: String,text: String,onNextPage: (() -> PageAdvance)? = null) {
        nextPage = onNextPage
        if (key == documentKey && text == original) return
        val resume = awaitingNext
        awaitingNext = false;pause();documentKey = key;original = text
        update { it.copy(sentence = 0,finished = false,error = if (it.ready) null else it.error) };piece = 0;offset = 0;rebuild()
        if (resume) play()
    }
    private fun rebuild() {
        sentences = speechSentences(original,Locale.forLanguageTag(mutable.value.options.language ?: Locale.getDefault().toLanguageTag()))
        val index = mutable.value.sentence.coerceIn(0,(sentences.size-1).coerceAtLeast(0))
        update { it.copy(sentence = index,sentences = sentences.size,estimatedRemainingSeconds = kotlin.math.ceil(sentences.drop(index).sumOf { sentence -> sentence.text.length } / (14.0 * it.options.rate)).toInt()) }
        chunks = sentences.getOrNull(index)?.let { speechChunks(it.text,minOf(backend?.inputLimit ?: 2000,2000)) }.orEmpty()
        piece = piece.coerceIn(0,(chunks.size-1).coerceAtLeast(0));offset = offset.coerceIn(0,chunks.getOrNull(piece)?.length ?: 0)
    }
    fun testVoice() {
        pause()
        if (!mutable.value.ready) { fail("Choose a ready voice before testing.");return }
        val id = "$generation:test:${++utterance}"
        activeId = id
        voiceTestTimeout = Runnable { if (activeId == id && mutable.value.testing) fail("The voice did not finish the sample. Check its speech data or test another voice.") }.also { main.postDelayed(it,30_000) }
        update { it.copy(testing = true,playing = true,error = null) }
        if (backend?.speak(speechTestText(mutable.value.options.language),id) != true) fail("The engine could not play the voice sample. Check its speech data and retry.")
    }
    fun play() {
        if (mutable.value.testing) pause()
        if (!mutable.value.ready) { fail("Select an available speech engine and language in speech settings.");return }
        if (sentences.isEmpty()) { fail("There is no readable text on this page.");return }
        if (mutable.value.finished) { seek(0);update { it.copy(finished = false) } }
        if (runCatching { audio.requestAudioFocus(focus) }.getOrDefault(android.media.AudioManager.AUDIOFOCUS_REQUEST_FAILED) != android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { fail("Audio is busy. Try again when the current call or audio session finishes.");return }
        update { it.copy(playing = true,error = null) };speak()
    }
    private fun speak() {
        val text = chunks.getOrNull(piece)?.drop(offset)
        if (text.isNullOrEmpty()) { completed();return }
        val id = "$generation:${++utterance}"
        activeId = id;spokenOffset = offset
        if (backend?.speak(text,id) != true) fail("The speech engine rejected this sentence. Retry or select another voice.")
    }
    private fun completed() {
        activeId = null
        if (!mutable.value.playing) return
        offset = 0
        if (piece < chunks.lastIndex) { piece++;speak();return }
        if (mutable.value.sentence < sentences.lastIndex) {
            update { it.copy(sentence = it.sentence+1) };piece = 0;rebuild();speak()
        } else {
            audio.abandonAudioFocusRequest(focus)
            update { it.copy(playing = false,finished = true) }
            if (mutable.value.options.autoPage && nextPage != null) {
                awaitingNext = true
                when (nextPage?.invoke()) { PageAdvance.MOVED -> Unit;PageAdvance.NOT_READY -> { awaitingNext = false;fail("The next page is not ready. Resume playback when its text is available.") };else -> { awaitingNext = false } }
            }
        }
    }
    fun pause() { voiceTestTimeout?.let(main::removeCallbacks);voiceTestTimeout = null;activeId = null;audio.abandonAudioFocusRequest(focus);backend?.stop();update { it.copy(playing = false,testing = false) } }
    fun seek(index: Int) {
        val resume = mutable.value.playing;pause();piece = 0;offset = 0
        update { it.copy(sentence = index.coerceIn(0,(sentences.size-1).coerceAtLeast(0)),finished = false,error = null) };rebuild()
        if (resume) play()
    }
    fun selectEngine(id: String) { pause();saveOptions(mutable.value.options.copy(engine = id,voice = null,language = null));initialize() }
    fun selectVoice(id: String) {
        val voice = mutable.value.voices.find { it.id == id } ?: return
        val resume = mutable.value.playing;pause()
        if (backend?.configure(voice,mutable.value.options.rate) == true) { saveOptions(mutable.value.options.copy(voice = id,language = voice.languageTag));update { it.copy(ready = true) };piece = 0;offset = 0;rebuild();if (resume) play() }
        else fail("This voice isn't ready. Install its data in Android settings, then retry.")
    }
    fun rate(value: Float) { val resume = mutable.value.playing;pause();val next = value.coerceIn(0.25f,3f);if (backend?.configure(mutable.value.voices.find { it.id == mutable.value.options.voice },next) == true) { saveOptions(mutable.value.options.copy(rate = next));if (resume) play() } else fail("Couldn't apply speech speed. Choose a ready voice first.") }
    fun autoPage(value: Boolean) { saveOptions(mutable.value.options.copy(autoPage = value)) }
    private fun saveOptions(value: SpeechOptions) { try { preferences.save(value);lastStored = value;update { it.copy(options = value,error = null) } } catch (_: Exception) { fail("Couldn't save speech settings. Check storage and retry.") } }
    private fun fail(message: String) { voiceTestTimeout?.let(main::removeCallbacks);voiceTestTimeout = null;activeId = null;audio.abandonAudioFocusRequest(focus);backend?.stop();update { it.copy(playing = false,testing = false,error = message) } }
    fun activate() { if (!closed && backend == null) initialize() }
    fun deactivate() { pause();main.removeCallbacksAndMessages(null);generation++;backend?.close();backend = null;update { it.copy(ready = false) } }
    override fun close() { pause();main.removeCallbacksAndMessages(null);closed = true;generation++;backend?.close();backend = null }
}
