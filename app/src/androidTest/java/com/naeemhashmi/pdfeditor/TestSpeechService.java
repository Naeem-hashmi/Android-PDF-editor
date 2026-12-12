package com.naeemhashmi.pdfeditor;

import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.Voice;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Test APK runs this service in its own process without the target APK's Kotlin runtime. */
public class TestSpeechService extends TextToSpeechService {
    private volatile boolean stopped;
    @Override public String[] onGetLanguage() { return new String[]{"eng", "USA", ""}; }
    @Override public int onIsLanguageAvailable(String language, String country, String variant) {
        return "en".equals(language) || "eng".equals(language) || "ur".equals(language) || "urd".equals(language)
                ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_NOT_SUPPORTED;
    }
    @Override public int onLoadLanguage(String language, String country, String variant) { return onIsLanguageAvailable(language, country, variant); }
    @Override public List<Voice> onGetVoices() {
        return Arrays.asList(
                new Voice("test-en", Locale.US, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, Collections.emptySet()),
                new Voice("test-ur", Locale.forLanguageTag("ur-PK"), Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, Collections.emptySet()));
    }
    @Override public int onLoadVoice(String voice) { return "test-en".equals(voice) || "test-ur".equals(voice) ? TextToSpeech.SUCCESS : TextToSpeech.ERROR; }
    @Override public int onIsValidVoiceName(String voice) { return onLoadVoice(voice); }
    @Override public String onGetDefaultVoiceNameFor(String language, String country, String variant) { return "ur".equals(language) || "urd".equals(language) ? "test-ur" : "test-en"; }
    @Override public void onStop() { stopped = true; }
    @Override public void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        stopped = false;
        if (request.getCharSequenceText().length() > 2000) { callback.error(TextToSpeech.ERROR_INVALID_REQUEST); return; }
        if (callback.start(16000, AudioFormat.ENCODING_PCM_16BIT, 1) != TextToSpeech.SUCCESS) return;
        // Length verifies selected voice/rate propagation; PCM is deterministic and test-only.
        byte[] audio = new byte["test-ur".equals(request.getVoiceName()) && request.getSpeechRate() == 125 ? 1600 : 800];
        int position = 0;
        while (position < audio.length && !stopped) {
            int size = Math.min(callback.getMaxBufferSize(), audio.length - position);
            if (callback.audioAvailable(audio, position, size) != TextToSpeech.SUCCESS) return;
            position += size;
        }
        if (!stopped) callback.done();
    }
}
