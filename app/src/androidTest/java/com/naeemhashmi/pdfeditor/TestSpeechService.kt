package com.naeemhashmi.pdfeditor

import android.media.AudioFormat
import android.speech.tts.*
import java.util.Locale

/** Deterministic PCM for native API/voice/chunk/export checks; not a production speech engine. */
class TestSpeechService : TextToSpeechService() {
    @Volatile private var stopped = false
    override fun onGetLanguage() = arrayOf("eng","USA","")
    override fun onIsLanguageAvailable(language: String,country: String,variant: String) =
        if (language in setOf("en","eng","ur","urd")) TextToSpeech.LANG_COUNTRY_AVAILABLE else TextToSpeech.LANG_NOT_SUPPORTED
    override fun onLoadLanguage(language: String,country: String,variant: String) = onIsLanguageAvailable(language,country,variant)
    override fun onGetVoices(): MutableList<Voice> = mutableListOf(
        Voice("test-en",Locale.US,Voice.QUALITY_NORMAL,Voice.LATENCY_NORMAL,false,emptySet()),
        Voice("test-ur",Locale.forLanguageTag("ur-PK"),Voice.QUALITY_NORMAL,Voice.LATENCY_NORMAL,false,emptySet()))
    override fun onLoadVoice(voiceName: String) = if (voiceName in setOf("test-en","test-ur")) TextToSpeech.SUCCESS else TextToSpeech.ERROR
    override fun onIsValidVoiceName(voiceName: String) = onLoadVoice(voiceName)
    override fun onGetDefaultVoiceNameFor(language: String,country: String,variant: String) = if (language in setOf("ur","urd")) "test-ur" else "test-en"
    override fun onStop() { stopped = true }
    override fun onSynthesizeText(request: SynthesisRequest,callback: SynthesisCallback) {
        stopped = false
        val count = request.charSequenceText.length
        if (count > 2000) { callback.error(TextToSpeech.ERROR_INVALID_REQUEST);return }
        if (callback.start(16000,AudioFormat.ENCODING_PCM_16BIT,1) != TextToSpeech.SUCCESS) return
        val audio = ByteArray(if (request.voiceName == "test-ur" && request.speechRate == 125) 1600 else 800) // Verifies voice/rate propagation without microphone/network.
        var position = 0
        while (position < audio.size && !stopped) {
            val size = minOf(callback.maxBufferSize,audio.size-position)
            if (callback.audioAvailable(audio,position,size) != TextToSpeech.SUCCESS) return
            position += size
        }
        if (!stopped) callback.done()
    }
}
