package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IeltsFluencyAndDrillTest {
  @Test
  void fluencyAnalyzerCalculatesWpmFillersAndMidSpeechLongPauses() {
    // 1.0s leading silence + 1.0s speech + 2.2s pause + 1.0s speech + 2.5s trailing silence
    byte[] pcm =
        buildPcmPattern(
            new double[] {1.0, 1.0, 2.2, 1.0, 2.5},
            new boolean[] {false, true, false, true, false});
    String transcript =
        "Well um I think public transport is basically very important because uh it reduces traffic and you know helps the environment every single day";
    // 25 words in 12s -> 125 WPM (NATURAL), 4 fillers (um, basically, uh, you know), 1 long pause
    // (2.2s)
    IeltsFluencyAnalyzer.Metrics m = IeltsFluencyAnalyzer.analyze(pcm, transcript, 12.0);

    assertEquals(24, m.wordCount());
    assertEquals(120, m.wpm());
    assertEquals(IeltsFluencyAnalyzer.PaceBand.NATURAL, m.paceBand());
    assertEquals(4, m.fillers());
    assertEquals(1, m.longPauses());
    assertTrue(m.longestPauseSec() >= 2.0 && m.longestPauseSec() <= 2.4);
    assertTrue(m.compactLabel().contains("120 WPM"));
    assertTrue(m.compactLabel().contains("1 long pause"));
  }

  @Test
  void fluencyAnalyzerHandlesEmptyAudioAndExtremeRates() {
    IeltsFluencyAnalyzer.Metrics empty = IeltsFluencyAnalyzer.analyze(new byte[0], "", 0.0);
    assertEquals(0, empty.wordCount());
    assertEquals(0, empty.longPauses());

    IeltsFluencyAnalyzer.Metrics slow =
        IeltsFluencyAnalyzer.analyze(null, "I like reading books", 20.0);
    assertEquals(IeltsFluencyAnalyzer.PaceBand.SLOW, slow.paceBand());

    String fastText = "word ".repeat(60);
    IeltsFluencyAnalyzer.Metrics fast = IeltsFluencyAnalyzer.analyze(null, fastText, 15.0);
    assertEquals(IeltsFluencyAnalyzer.PaceBand.FAST, fast.paceBand());
  }

  private static byte[] buildPcmPattern(double[] durationsSec, boolean[] voiced) {
    int totalSamples = 0;
    for (double d : durationsSec) {
      totalSamples += (int) Math.round(d * IeltsFluencyAnalyzer.SAMPLE_RATE);
    }
    byte[] pcm = new byte[totalSamples * 2];
    int offset = 0;
    for (int s = 0; s < durationsSec.length; s++) {
      int len = (int) Math.round(durationsSec[s] * IeltsFluencyAnalyzer.SAMPLE_RATE);
      for (int i = 0; i < len; i++) {
        short sample =
            voiced[s]
                ? (short) Math.round(8000.0 * Math.sin(2.0 * Math.PI * 300.0 * i / 16000.0))
                : 0;
        int bi = (offset + i) * 2;
        pcm[bi] = (byte) (sample & 0xFF);
        pcm[bi + 1] = (byte) ((sample >> 8) & 0xFF);
      }
      offset += len;
    }
    return pcm;
  }
}
