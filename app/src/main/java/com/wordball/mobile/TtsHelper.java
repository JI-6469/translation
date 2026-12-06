package com.wordball.mobile;

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/** 系统 TTS 朗读，默认美式发音 */
public final class TtsHelper {

    private TextToSpeech tts;
    private boolean ready;

    public TtsHelper(Context context) {
        tts = new TextToSpeech(context.getApplicationContext(), status -> {
            if (status == TextToSpeech.SUCCESS && tts != null) {
                int r = tts.setLanguage(Locale.US);
                ready = r != TextToSpeech.LANG_MISSING_DATA
                        && r != TextToSpeech.LANG_NOT_SUPPORTED;
            }
        });
    }

    public void speak(String word) {
        if (tts == null || !ready) return;
        try {
            tts.stop();
            tts.speak(word, TextToSpeech.QUEUE_FLUSH, null, "wordball");
        } catch (Exception ignored) { }
    }

    public void shutdown() {
        if (tts != null) {
            try { tts.stop(); } catch (Exception ignored) { }
            tts.shutdown();
            tts = null;
        }
    }
}
