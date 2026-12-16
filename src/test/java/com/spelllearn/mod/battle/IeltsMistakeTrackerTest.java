package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class IeltsMistakeTrackerTest {

  @AfterEach
  void resetDir() {
    IeltsMistakeTracker.setDirectoryForTests(null);
  }

  @Test
  void detectsOfflineWritingMistakesAndNormalizesCategories() {
    assertEquals("PASSIVE_MISSING_BE", IeltsMistake.normalizeCategory("passive missing be"));
    assertEquals("PRONUNCIATION", IeltsMistake.normalizeCategory("th pronunciation"));

    String sample =
        "Firstly, criminals sent to prison and people thinks it give an benefit for the society because i agree.";
    List<IeltsMistake> found = IeltsMistake.detectOfflineWritingMistakes(sample, true);
    assertFalse(found.isEmpty());
    assertTrue(found.stream().anyMatch(m -> "PASSIVE_MISSING_BE".equals(m.category())));
    assertTrue(found.stream().anyMatch(m -> "SV_AGREEMENT".equals(m.category())));
    assertTrue(found.stream().anyMatch(m -> "ARTICLE_A_AN".equals(m.category())));
    assertTrue(found.stream().anyMatch(m -> "LINKING_COHESION".equals(m.category())));
  }

  @Test
  void estimatesAndSpacesSpeakingTimestampsChronologically() {
    String transcript = "I am agree that keeping criminals in prison will done good for society.";
    float ts1 = IeltsMistake.estimateTimestamp(transcript, "I am agree", 20.0F);
    float ts2 = IeltsMistake.estimateTimestamp(transcript, "will done", 20.0F);
    assertTrue(ts1 > 0.5F && ts2 > ts1);

    List<IeltsMistake> sorted =
        IeltsMistake.sortAndSpaceTimestamps(
            List.of(
                new IeltsMistake("PASSIVE_MISSING_BE", "will done", "will do", "be?", 0.0F),
                new IeltsMistake("TENSE_ASPECT", "I am agree", "I agree", "no am", 2.0F),
                new IeltsMistake("WORD_CHOICE", "good for", "beneficial to", "vocab", 2.1F)),
            transcript,
            20.0F);
    assertEquals(3, sorted.size());
    assertTrue(sorted.get(1).timestampSec() - sorted.get(0).timestampSec() >= 1.19F);
    assertTrue(sorted.get(2).timestampSec() - sorted.get(1).timestampSec() >= 1.19F);
  }

  @Test
  void persistsSystematicErrorStatsAndCleanStreaksToJsonAndMarkdown(@TempDir Path tmp)
      throws Exception {
    IeltsMistakeTracker.setDirectoryForTests(tmp);
    IeltsMistake passive =
        new IeltsMistake("PASSIVE_MISSING_BE", "will done", "will be done", "Нужен be", 4.5F);
    IeltsMistake article =
        new IeltsMistake("ARTICLE_A_AN", "an benefit", "a benefit", "Перед согласным a", 0.0F);

    IeltsMistakeTracker.recordSession("writing", "task2", 55, List.of(passive, article));
    IeltsMistakeTracker.recordSession("speaking", "Part 2", 60, List.of(passive));

    IeltsMistakeTracker.Snapshot snap = IeltsMistakeTracker.reloadAndSnapshot();
    assertEquals(2, snap.totalSessions());
    assertEquals(3, snap.totalMistakes());
    assertFalse(snap.topCategories().isEmpty());
    assertEquals("PASSIVE_MISSING_BE", snap.topCategories().get(0).category());
    assertEquals(2, snap.topCategories().get(0).totalCount());
    assertEquals(1, snap.topCategories().get(0).writingCount());
    assertEquals(1, snap.topCategories().get(0).speakingCount());
    assertEquals(0, snap.topCategories().get(0).cleanStreak());

    // ARTICLE_A_AN was clean in session 2 so its streak incremented to 1
    IeltsMistakeTracker.CategoryStat artStat =
        snap.topCategories().stream()
            .filter(c -> "ARTICLE_A_AN".equals(c.category()))
            .findFirst()
            .orElseThrow();
    assertEquals(1, artStat.cleanStreak());
    assertFalse(snap.recommendedDrills().isEmpty());

    assertTrue(Files.isRegularFile(tmp.resolve("mistakes.json")));
    assertTrue(Files.isRegularFile(tmp.resolve("summary.md")));
    String md = Files.readString(tmp.resolve("summary.md"));
    assertTrue(md.contains("PASSIVE_MISSING_BE"));
  }
}
