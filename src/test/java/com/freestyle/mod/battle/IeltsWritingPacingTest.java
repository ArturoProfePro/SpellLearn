package com.freestyle.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IeltsWritingPacingTest {

  @Test
  void writingWordGoalsScaleFastForNormalMobsAndFullForBosses() {
    IeltsWritingPacing.Rule t1Tier1 = IeltsWritingPacing.forExam(1, true, true);
    IeltsWritingPacing.Rule t1Tier2 = IeltsWritingPacing.forExam(2, true, true);
    IeltsWritingPacing.Rule t1Tier3 = IeltsWritingPacing.forExam(3, true, true);
    IeltsWritingPacing.Rule t2Elite = IeltsWritingPacing.forExam(4, false, true);
    IeltsWritingPacing.Rule t2Boss = IeltsWritingPacing.forExam(5, false, false);

    assertEquals(30, t1Tier1.minWords());
    assertEquals(50, t1Tier2.minWords());
    assertEquals(75, t1Tier3.minWords());
    assertEquals(90, t2Elite.minWords());
    assertEquals(250, t2Boss.minWords());
    assertTrue(t1Tier1.instruction().toLowerCase().contains("overview"));
    assertTrue(t2Elite.instruction().toLowerCase().contains("for instance"));
  }

  @Test
  void multiplayerPerPlayerMistakesAndHistoryAreIsolated(@TempDir Path tempDir) {
    IeltsMistakeTracker.setDirectoryForTests(tempDir);
    try {
      IeltsMistakeTracker.recordSession(
          "uuid-artur",
          "ArturoPro",
          "writing",
          "task1 Bar Chart",
          65,
          List.of(
              new IeltsMistake(
                  "PASSIVE_MISSING_BE", "milk produced", "milk is produced", "Нужен is", 0.0F)));
      IeltsMistakeTracker.recordSession(
          "uuid-friend",
          "Alex",
          "speaking",
          "Part 1",
          60,
          List.of(
              new IeltsMistake("SPELLING", "sociaty", "society", "Орфография", 5.0F),
              new IeltsMistake("ARTICLE_A_AN", "a apple", "an apple", "Артикль an", 9.0F)));

      IeltsMistakeTracker.Snapshot artur = IeltsMistakeTracker.reloadAndSnapshot("uuid-artur");
      IeltsMistakeTracker.Snapshot friend = IeltsMistakeTracker.reloadAndSnapshot("uuid-friend");
      assertEquals(1, artur.totalSessions());
      assertEquals(1, artur.totalMistakes());
      assertEquals("PASSIVE_MISSING_BE", artur.topCategories().get(0).category());

      assertEquals(1, friend.totalSessions());
      assertEquals(2, friend.totalMistakes());

      IeltsMistakeTracker.recordExamHistory(
          "uuid-artur", "ArturoPro", "Reading", "Passage 1", 70, 60, true, "Zombie");
      IeltsMistakeTracker.recordExamHistory(
          "uuid-friend", "Alex", "Writing", "Task 1", 55, 60, false, "Skeleton");

      List<IeltsMistakeTracker.ExamHistoryEntry> arturHist =
          IeltsMistakeTracker.recentHistory("uuid-artur", 5);
      List<IeltsMistakeTracker.ExamHistoryEntry> friendHist =
          IeltsMistakeTracker.recentHistory("uuid-friend", 5);
      assertEquals(1, arturHist.size());
      assertEquals("Zombie", arturHist.get(0).mobName());
      assertTrue(arturHist.get(0).passed());

      assertEquals(1, friendHist.size());
      assertEquals("Skeleton", friendHist.get(0).mobName());
    } finally {
      IeltsMistakeTracker.setDirectoryForTests(null);
    }
  }
}
