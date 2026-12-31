package com.era.assistant;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import java.util.*;

final class EraTts {
  private static TextToSpeech tts;
  private static boolean ready;
  private static final List<String> waiting = new ArrayList<>();

  static synchronized void speak(Context context, String text) {
    if (ready) { say(text); return; }
    waiting.add(text);
    if (tts != null) return;
    tts = new TextToSpeech(context.getApplicationContext(), status -> {
      synchronized (EraTts.class) {
        if (status != TextToSpeech.SUCCESS) { tts = null; return; }
        ready = true;
        tts.setLanguage(Locale.getDefault());
        for (String s : waiting) say(s);
        waiting.clear();
      }
    });
  }

  static synchronized void stop() {
    waiting.clear();
    if (tts != null) tts.stop();
  }

  private static void say(String text) {
    tts.speak(text, TextToSpeech.QUEUE_ADD, null, UUID.randomUUID().toString());
  }
}
