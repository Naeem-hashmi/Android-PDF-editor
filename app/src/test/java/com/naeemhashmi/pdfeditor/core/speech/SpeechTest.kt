package com.naeemhashmi.pdfeditor.core.speech

import android.content.Context
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SpeechTest {
    @get:Rule val folder = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    @Before fun setup() {
        context.getSharedPreferences("document-speech",Context.MODE_PRIVATE).edit().clear().commit()
        shadowOf(context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }
    @After fun clean() { Dispatchers.resetMain() }
    @Test fun unicodeSentencesAndChunksRetainCharactersWithinEngineLimit() {
        val text = ("English 📖 اردو اَلفاظ ").repeat(1000)
        val chunks = speechChunks(text,63)
        assertEquals(text,chunks.joinToString(""))
        assertTrue(chunks.all { it.length <= 63 && !Character.isLowSurrogate(it.first()) && !Character.isHighSurrogate(it.last()) })
        assertEquals(2,speechSentences("پہلا جملہ۔ اگلا جملہ؟",Locale.forLanguageTag("ur-PK")).size)
        assertTrue(speechSentences(" \n ",Locale.US).isEmpty())
    }
    @Test fun playbackPauseResumeAndSentenceSeekIgnoreLateCallbacks() {
        lateinit var engine: FakeSpeech
        val controller = SpeechController(context) { _,callback -> FakeSpeech(callback).also { engine = it } }
        shadowOf(Looper.getMainLooper()).idle()
        controller.load("one","First sentence. Second sentence.")
        controller.play();val first = engine.spoken.last()
        engine.callbacks.range(first.second,6)
        controller.pause();engine.callbacks.done(first.second)
        assertEquals(0,controller.state.value.sentence)
        controller.play();assertEquals("sentence.",engine.spoken.last().first)
        engine.callbacks.done(engine.spoken.last().second)
        assertEquals(1,controller.state.value.sentence)
        controller.seek(0);assertEquals("First sentence.",engine.spoken.last().first)
        controller.close();assertTrue(engine.closed)
    }
    @Test fun longSentenceAdvancesOnlyAfterAllEngineChunksAndStopsOnError() {
        lateinit var engine: FakeSpeech
        val controller = SpeechController(context) { _,callback -> FakeSpeech(callback).also { engine = it } }
        shadowOf(Looper.getMainLooper()).idle()
        controller.load("long","x".repeat(500));controller.play()
        while (controller.state.value.playing) engine.callbacks.done(engine.spoken.last().second)
        assertEquals("x".repeat(500),engine.spoken.joinToString("") { it.first })
        assertTrue(engine.spoken.all { it.first.length <= 64 })
        assertTrue(controller.state.value.finished)
        controller.seek(0);controller.play();engine.callbacks.error(engine.spoken.last().second,"Voice unavailable")
        assertFalse(controller.state.value.playing);assertEquals("Voice unavailable",controller.state.value.error)
        controller.close()
    }
    @Test fun automaticPageAdvanceHasExplicitEndAndNotReadyStates() {
        lateinit var engine: FakeSpeech
        val controller = SpeechController(context) { _,callback -> FakeSpeech(callback).also { engine = it } }
        shadowOf(Looper.getMainLooper()).idle();controller.autoPage(true)
        controller.load("p1","One.") { controller.load("p2","Two.");PageAdvance.MOVED }
        controller.play();engine.callbacks.done(engine.spoken.last().second)
        assertEquals("Two.",engine.spoken.last().first)
        engine.callbacks.done(engine.spoken.last().second)
        assertTrue(controller.state.value.finished)
        controller.load("pending","Ready text.") { PageAdvance.NOT_READY }
        controller.play();engine.callbacks.done(engine.spoken.last().second)
        assertTrue(controller.state.value.error!!.contains("not ready"))
        controller.close()
    }
    @Test fun voiceAndRateSettingsPersistAndAnEngineChangeClosesItsConnection() {
        val engines = mutableListOf<FakeSpeech>()
        val controller = SpeechController(context) { _,callback -> FakeSpeech(callback).also(engines::add) }
        shadowOf(Looper.getMainLooper()).idle();controller.selectVoice("ur");controller.rate(1.5f)
        assertEquals("ur-PK",controller.state.value.options.language)
        assertEquals(1.5f,SpeechPreferences(context).read().rate)
        controller.selectEngine("another");assertTrue(engines.first().closed)
        shadowOf(Looper.getMainLooper()).idle();controller.close();assertTrue(engines.last().closed)
    }
    @Test fun initializationExceptionsTimeoutAndMissingVoicesAreActionable() {
        val broken = SpeechController(context) { _,_ -> error("Vendor failure") }
        broken.load("document","Readable text")
        assertFalse(broken.state.value.ready)
        assertTrue(broken.state.value.error!!.contains("could not start"));broken.close()
        val silent = SpeechController(context) { _,callback -> object : SpeechBackend {
            override val inputLimit = 64
            override fun configure(voice: SpeechVoiceInfo?,rate: Float) = true
            override fun speak(text: String,id: String) = true
            override fun synthesize(text: String,id: String,file: File) = true
            override fun stop() {}
            override fun close() {}
        } }
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(31))
        assertFalse(silent.state.value.ready)
        assertTrue(silent.state.value.error!!.contains("did not start"));silent.close()
        val empty = SpeechController(context) { _,callback -> FakeSpeech(callback).also { callback.ready("empty",emptyList(),emptyList(),null) } }
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(empty.state.value.ready)
        assertTrue(empty.state.value.error!!.contains("no available voice"));empty.close()
    }
    @Test fun explicitEngineBindingCannotFallBackToAnotherProvider() {
        val requests = mutableListOf<String?>()
        val base = object : android.content.ContextWrapper(context) {
            override fun bindService(service: android.content.Intent,connection: android.content.ServiceConnection,flags: Int): Boolean { requests += service.`package`;return true }
        }
        val selected = SelectedSpeechContext(base,"chosen.engine")
        val connection = object : android.content.ServiceConnection {
            override fun onServiceConnected(name: android.content.ComponentName,binder: android.os.IBinder) {}
            override fun onServiceDisconnected(name: android.content.ComponentName) {}
        }
        assertTrue(selected.bindService(android.content.Intent().setPackage("chosen.engine"),connection,Context.BIND_AUTO_CREATE))
        assertFalse(selected.bindService(android.content.Intent().setPackage("fallback.engine"),connection,Context.BIND_AUTO_CREATE))
        assertEquals(listOf("chosen.engine"),requests)
        try { AndroidSpeechBackend(context,"missing.engine",object : SpeechCallbacks {
            override fun ready(engineId: String,engines: List<SpeechEngineInfo>,voices: List<SpeechVoiceInfo>,defaultVoice: String?) {}
            override fun done(id: String) {}
            override fun range(id: String,start: Int) {}
            override fun error(id: String,message: String) {}
        });fail("Missing engine must not silently select another provider") } catch (expected: IllegalArgumentException) { assertTrue(expected.message!!.contains("unavailable")) }
    }
    @Test fun sampleUsesSelectedVoiceAndSpeedWithoutMovingTheDocumentPosition() {
        lateinit var engine: FakeSpeech
        val controller = SpeechController(context) { _,callback -> FakeSpeech(callback).also { engine = it } }
        shadowOf(Looper.getMainLooper()).idle()
        controller.load("sample","First sentence. Second sentence.");controller.play()
        engine.callbacks.range(engine.spoken.last().second,6);controller.pause()
        controller.testVoice();val sample = engine.spoken.last().second
        assertTrue(controller.state.value.testing)
        engine.callbacks.range(sample,40);engine.callbacks.done(sample)
        assertFalse(controller.state.value.testing);assertEquals(0,controller.state.value.sentence)
        controller.play();assertEquals("sentence.",engine.spoken.last().first);controller.close()
        assertEquals("Urdu (India)",speechLanguageLabel("ur-IN"))
        val opaque = SpeechVoiceInfo("ur-in-x-fm","ur-IN","ur-in-x-fm",false)
        assertEquals("Voice 1 — On-device",speechVoiceLabel(opaque,listOf(opaque)))
        val microsoft = SpeechVoiceInfo("ur-PK-AsadNeural","ur-PK","ur-PK-AsadNeural",true)
        assertEquals("Asad — Online",speechVoiceLabel(microsoft,listOf(microsoft)))
        val silentSample = SpeechController(context) { _,callback -> FakeSpeech(callback) }
        shadowOf(Looper.getMainLooper()).idle();silentSample.testVoice()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(31))
        assertFalse(silentSample.state.value.testing)
        assertTrue(silentSample.state.value.error!!.contains("did not finish"));silentSample.close()
    }

    @Test fun interruptedExportRetriesOnlyItsFailedChunkAndPreservesTheChosenVoice() = runTest {
        val seen = mutableListOf<String>();var interrupted = false;var connections = 0
        val text = "A".repeat(64)+"B".repeat(64)+"C".repeat(20)
        val out = File(folder.root,"recovered.wav")
        exportSpeech(context,text,SpeechOptions(voice = "ur",language = "ur-PK",rate = 1.5f),out,onProgress = { _,_ -> }) { _,callback ->
            connections++
            val delegate = FakeSpeech(callback)
            object : SpeechBackend by delegate {
                override fun configure(voice: SpeechVoiceInfo?,rate: Float): Boolean { assertEquals("ur",voice?.id);assertEquals(1.5f,rate);return true }
                override fun synthesize(text: String,id: String,file: File): Boolean {
                    seen += text
                    if (!interrupted && text.startsWith("B")) { interrupted = true;callback.error(id,"Speech was interrupted");return true }
                    return delegate.synthesize(text,id,file)
                }
            }
        }
        assertEquals(2,connections);assertEquals(1,seen.count { it.startsWith("A") });assertEquals(2,seen.count { it.startsWith("B") })
        assertEquals(56L,out.length())
    }

    @Test fun silentVoiceHasBoundedRetriesAndManualRetryResumesCompletedAudio() = runTest {
        val text = "A".repeat(64)+"B".repeat(64)+"C".repeat(20)
        val session = SpeechExportCheckpoint(context,text,SpeechOptions())
        val seen = mutableListOf<String>();var connections = 0
        val out = File(folder.root,"resume.wav")
        try {
            try {
                exportSpeech(context,text,SpeechOptions(),out,onProgress = { _,_ -> },checkpoint = session,timeoutMillis = 100) { _,callback ->
                    connections++;val delegate = FakeSpeech(callback)
                    object : SpeechBackend by delegate {
                        override fun synthesize(text: String,id: String,file: File): Boolean { seen += text;return if (text.startsWith("A")) delegate.synthesize(text,id,file) else true }
                    }
                }
                fail("Silent synthesis must terminate with recovery guidance")
            } catch (expected: IllegalStateException) { assertTrue(expected.message!!.contains("Retry export")) }
            assertEquals(3,connections);assertEquals(1,session.files.size);assertTrue(session.files.first().isFile)
            exportSpeech(context,text,SpeechOptions(),out,onProgress = { _,_ -> },checkpoint = session) { _,callback ->
                val delegate = FakeSpeech(callback)
                object : SpeechBackend by delegate { override fun synthesize(text: String,id: String,file: File): Boolean { seen += text;return delegate.synthesize(text,id,file) } }
            }
            assertEquals(1,seen.count { it.startsWith("A") });assertEquals(56L,out.length())
        } finally { session.close() }
    }

    @Test fun wavMergeWritesOneHeaderAndRejectsMismatchedOrTruncatedAudio() {
        val first = folder.newFile("one.wav");val second = folder.newFile("two.wav")
        writeWave(first,byteArrayOf(1,0,2,0));writeWave(second,byteArrayOf(3,0,4,0))
        val out = File(folder.root,"joined.wav");WavAudio.merge(listOf(first,second),out)
        val bytes = out.readBytes();assertEquals(52,bytes.size);assertEquals("RIFF",String(bytes,0,4));assertArrayEquals(byteArrayOf(1,0,2,0,3,0,4,0),bytes.copyOfRange(44,52))
        writeWave(second,byteArrayOf(1,0),22050)
        try { WavAudio.merge(listOf(first,second),File(folder.root,"invalid.wav"));fail() } catch (_: IllegalArgumentException) {}
        assertFalse(File(folder.root,"invalid.wav").exists())
        second.writeBytes(second.readBytes().copyOf(20))
        try { WavAudio.merge(listOf(second),out);fail() } catch (_: IllegalArgumentException) {}
        assertArrayEquals(bytes,out.readBytes())
    }
    @Test fun exportUsesEveryBoundedChunkAndCleansUpItsEngine() = runTest {
        lateinit var engine: FakeSpeech
        val out = File(folder.root,"speech.wav")
        exportSpeech(context,"a".repeat(500),SpeechOptions(),out,onProgress = { _,_ -> }) { _,callback -> FakeSpeech(callback).also { engine = it } }
        assertTrue(engine.closed);assertTrue(engine.synthesized.all { it.length <= 64 });assertEquals(500,engine.synthesized.sumOf { it.length })
        assertEquals(44+engine.synthesized.size*4,out.length().toInt())
    }
    @Test fun cancellationClosesSynthesisAndRemovesIntermediateAudio() = runTest {
        lateinit var engine: FakeSpeech
        val job = launch { exportSpeech(context,"Cancel this export",SpeechOptions(),File(folder.root,"cancel.wav"),onProgress = { _,_ -> }) { _,callback -> FakeSpeech(callback,completeFiles = false).also { engine = it } } }
        runCurrent();job.cancelAndJoin();assertTrue(engine.closed)
        assertFalse(context.cacheDir.listFiles().orEmpty().any { it.name.startsWith("speech-export-") })
    }
}

private class FakeSpeech(val callbacks: SpeechCallbacks,val completeFiles: Boolean = true) : SpeechBackend {
    val spoken = mutableListOf<Pair<String,String>>();val synthesized = mutableListOf<String>();var closed = false
    init { callbacks.ready("test",listOf(SpeechEngineInfo("test","Test engine")),listOf(SpeechVoiceInfo("en","en-US","English",false),SpeechVoiceInfo("ur","ur-PK","Urdu",false)),"en") }
    override val inputLimit = 64
    override fun configure(voice: SpeechVoiceInfo?,rate: Float) = true
    override fun speak(text: String,id: String): Boolean { spoken += text to id;return true }
    override fun synthesize(text: String,id: String,file: File): Boolean { synthesized += text;if (completeFiles) { writeWave(file,byteArrayOf(1,0,2,0));callbacks.done(id) };return true }
    override fun stop() {}
    override fun close() { closed = true }
}
private fun writeWave(file: File,pcm: ByteArray,sampleRate: Int = 16000) {
    RandomAccessFile(file,"rw").use { out ->
        fun int(value: Int) { out.writeInt(Integer.reverseBytes(value)) };fun short(value: Int) { out.writeShort(java.lang.Short.reverseBytes(value.toShort()).toInt()) }
        out.writeBytes("RIFF");int(36+pcm.size);out.writeBytes("WAVEfmt ");int(16);short(1);short(1);int(sampleRate);int(sampleRate*2);short(2);short(16);out.writeBytes("data");int(pcm.size);out.write(pcm)
    }
}
