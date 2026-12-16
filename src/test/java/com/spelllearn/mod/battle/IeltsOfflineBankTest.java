package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IeltsOfflineBankTest {

  @Test
  void fallbackReadingListeningAndWritingBanksLoadCleanly() {
    List<IeltsOfflineBank.ReadingExam> reading = IeltsOfflineBank.readingExams();
    assertTrue(reading.size() >= 6, "Expected >=6 fallback reading exams");
    for (IeltsOfflineBank.ReadingExam r : reading) {
      assertFalse(r.title().isBlank());
      assertFalse(r.paragraphs().isEmpty());
      assertTrue(r.questions().size() >= 5, "Reading exam needs >=5 questions: " + r.id());
      for (IeltsOfflineBank.ExamQuestion q : r.questions()) {
        assertFalse(q.prompt().isBlank());
        assertFalse(q.answer().isBlank());
      }
    }

    List<IeltsOfflineBank.ListeningExam> listening = IeltsOfflineBank.listeningExams();
    assertTrue(listening.size() >= 6, "Expected >=6 fallback listening exams");
    for (IeltsOfflineBank.ListeningExam l : listening) {
      assertFalse(l.title().isBlank());
      assertTrue(l.questions().size() >= 5, "Listening exam needs >=5 questions: " + l.id());
    }

    List<IeltsOfflineBank.WritingExam> writing = IeltsOfflineBank.writingExams();
    assertTrue(writing.size() >= 10, "Expected >=10 writing prompts");
    assertTrue(
        writing.get(0).prompt().contains("rehabilitation"),
        "Prompt #1 should be Ms. Maria's Prison vs Rehabilitation HW");
  }

  @Test
  void slicedReadingAndListeningStayFullSizedTasks() {
    IeltsOfflineBank.ReadingExam reading =
        IeltsOfflineBank.readingExams().stream()
            .filter(e -> e.questions().size() > 6)
            .findFirst()
            .orElseThrow();
    assertEquals(6, IeltsOfflineBank.sliceReading(reading, new Random(1)).questions().size());

    IeltsOfflineBank.ListeningExam listening =
        IeltsOfflineBank.listeningExams().stream()
            .filter(e -> e.questions().size() > 8)
            .findFirst()
            .orElseThrow();
    assertEquals(8, IeltsOfflineBank.sliceListening(listening).questions().size());
  }

  @Test
  void mobRoutingMapsToAllFourSkillsAndRespectsLocks() {
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.forMob("minecraft:cow", "all"));
    assertEquals(IeltsSkill.READING, IeltsSkill.forMob("minecraft:villager", "all"));
    assertEquals(IeltsSkill.LISTENING, IeltsSkill.forMob("minecraft:skeleton", "all"));
    assertEquals(IeltsSkill.WRITING, IeltsSkill.forMob("minecraft:creeper", "all"));

    assertEquals(IeltsSkill.WRITING, IeltsSkill.forMob("minecraft:cow", "writing"));
    assertEquals(IeltsSkill.READING, IeltsSkill.forMob("minecraft:cow", "reading"));
    assertEquals(IeltsSkill.LISTENING, IeltsSkill.forMob("minecraft:cow", "listening"));
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.forMob("minecraft:creeper", "speaking"));
  }

  @Test
  void allTask1PromptsHaveDataCardsAndNormalMobsMapToTask1WhileElitesMapToTask2() {
    List<IeltsOfflineBank.WritingExam> task1 = IeltsOfflineBank.writingExamsByTask("task1");
    assertEquals(18, task1.size());
    for (IeltsOfflineBank.WritingExam w : task1) {
      assertTrue(w.prompt().contains("DATA"), "Missing DATA block for " + w.id());
    }
    assertEquals("task1", IeltsOfflineBank.writingTaskForTier(1));
    assertEquals("task1", IeltsOfflineBank.writingTaskForTier(2));
    assertEquals("task1", IeltsOfflineBank.writingTaskForTier(3));
    assertEquals("task2", IeltsOfflineBank.writingTaskForTier(4));
    assertEquals("task2", IeltsOfflineBank.writingTaskForTier(5));

    List<String> recent = new ArrayList<>();
    Random rng = new Random(123L);
    Set<String> seenIds = new HashSet<>();
    for (int i = 0; i < 6; i++) {
      IeltsOfflineBank.WritingExam picked =
          IeltsOfflineBank.pickWritingForTask("task1", rng, recent);
      assertEquals("task1", picked.task());
      assertTrue(seenIds.add(picked.id()), "Immediate repeat in Task 1 picks");
    }
  }

  @Test
  void variedSkillRotationGivesDifferentSkillsForSameMobType() {
    List<IeltsSkill> recentBlaze = new ArrayList<>();
    Random rng = new Random(99L);
    Set<IeltsSkill> firstFour = new HashSet<>();
    IeltsSkill lastGlobal = null;
    for (int i = 0; i < 4; i++) {
      IeltsSkill s =
          IeltsSkill.pickVaried("all", List.of(IeltsSkill.values()), lastGlobal, recentBlaze, rng);
      assertNotNull(s);
      assertTrue(
          firstFour.add(s),
          "Expected distinct skills across 4 Blazes, repeated " + s + " on attempt " + (i + 1));
      lastGlobal = s;
    }

    // Explicit lock overrides rotation
    assertEquals(
        IeltsSkill.READING,
        IeltsSkill.pickVaried("reading", List.of(IeltsSkill.values()), null, recentBlaze, rng));

    // Plan mode subset only rotates within remaining needed skills
    List<IeltsSkill> subsetRecent = new ArrayList<>();
    Set<IeltsSkill> planSeen = new HashSet<>();
    for (int i = 0; i < 2; i++) {
      IeltsSkill s =
          IeltsSkill.pickVaried(
              "plan", List.of(IeltsSkill.READING, IeltsSkill.WRITING), null, subsetRecent, rng);
      assertTrue(s == IeltsSkill.READING || s == IeltsSkill.WRITING);
      assertTrue(planSeen.add(s));
    }
  }
}
