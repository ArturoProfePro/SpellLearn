package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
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

  @Test
  void grammarDrillPrioritizesPlayerHistoryAndWeakCategories() {
    IeltsMistakeTracker.Example pastEx =
        new IeltsMistakeTracker.Example(
            "2026-12-14",
            "Writing",
            "an university",
            "a university",
            "Перед звуком /j/ ставится 'a'.");
    IeltsMistakeTracker.CategoryStat cat1 =
        new IeltsMistakeTracker.CategoryStat(
            "PASSIVE_MISSING_BE", 6, 4, 2, 0, "2026-12-14", List.of());
    IeltsMistakeTracker.CategoryStat cat2 =
        new IeltsMistakeTracker.CategoryStat(
            "ARTICLE_A_AN", 4, 3, 1, 0, "2026-12-14", List.of(pastEx));
    IeltsMistakeTracker.Snapshot stats =
        new IeltsMistakeTracker.Snapshot(5, 10, List.of(cat1, cat2), List.of());

    List<IeltsGrammarDrill.Item> drill = IeltsGrammarDrill.buildDrill(stats, 3, new Random(42));
    assertEquals(3, drill.size());
    assertTrue(drill.get(0).fromPlayerHistory());
    assertTrue(drill.get(0).brokenSentence().contains("an university"));

    boolean hasWeakCat =
        drill.stream()
            .skip(1)
            .anyMatch(
                it ->
                    "PASSIVE_MISSING_BE".equals(it.category())
                        || "ARTICLE_A_AN".equals(it.category()));
    assertTrue(hasWeakCat);

    for (IeltsGrammarDrill.Item item : drill) {
      assertEquals(3, item.options().size());
      assertTrue(item.correctIndex() >= 0 && item.correctIndex() < 3);
      assertFalse(item.ruleRu().isBlank());
    }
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
