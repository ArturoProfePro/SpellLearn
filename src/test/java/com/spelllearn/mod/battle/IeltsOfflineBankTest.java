package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IeltsOfflineBankTest {

  @Test
  void fallbackReadingListeningAndWritingBanksLoadCleanly() {
    List<IeltsOfflineBank.ReadingExam> reading = IeltsOfflineBank.readingExams();
    assertEquals(1197, reading.size(), "399 image-free Reading tests must have 3 sections each");
    for (IeltsOfflineBank.ReadingExam r : reading) {
      assertFalse(r.title().isBlank());
      assertFalse(r.passageTitle().isBlank());
      assertFalse(r.paragraphs().isEmpty());
      assertTrue(r.questions().size() >= 3, "Reading section needs >=3 question groups: " + r.id());
      for (IeltsOfflineBank.ExamQuestion q : r.questions()) {
        assertFalse(q.prompt().isBlank(), r.id() + " Q" + q.number());
        assertFalse(q.answer().isBlank(), r.id() + " Q" + q.number());
        assertFalse(q.instructions().isBlank(), r.id() + " Q" + q.number());
        if (!"text".equals(q.kind())) {
          assertTrue(q.options().size() >= 2, r.id() + " Q" + q.number());
        }
      }
    }

    assertEquals(452, IeltsOfflineBank.rawListeningExams().size());
    List<IeltsOfflineBank.ListeningExam> listening = IeltsOfflineBank.listeningExams();
    assertEquals(
        452,
        listening.size(),
        "All 113 remaining Listening tests (452 sections) have playable R2 audio");
    for (IeltsOfflineBank.ListeningExam l : listening) {
      assertFalse(l.title().isBlank());
      assertTrue(l.audioPath().startsWith("http"), l.id());
      assertFalse(l.transcript().isEmpty(), l.id());
      assertTrue(
          l.questions().size() >= 3, "Listening section needs >=3 question groups: " + l.id());
      for (IeltsOfflineBank.ExamQuestion q : l.questions()) {
        assertFalse(q.prompt().isBlank(), l.id() + " Q" + q.number());
        assertFalse(q.answer().isBlank(), l.id() + " Q" + q.number());
        assertFalse(q.instructions().isBlank(), l.id() + " Q" + q.number());
        if (!"text".equals(q.kind())) {
          assertTrue(q.options().size() >= 2, l.id() + " Q" + q.number());
        }
      }
    }

    List<IeltsOfflineBank.WritingExam> writing = IeltsOfflineBank.writingExams();
    assertTrue(writing.size() >= 359, "Expected expanded writing bank, got " + writing.size());
    assertTrue(
        writing.get(0).prompt().contains("rehabilitation"),
        "Prompt #1 should be Ms. Maria's Prison vs Rehabilitation HW");
    Set<String> ids = new HashSet<>();
    Set<String> prompts = new HashSet<>();
    int task1Count = 0;
    int task2Count = 0;
    for (IeltsOfflineBank.WritingExam w : writing) {
      assertTrue(ids.add(w.id()), "Duplicate writing exam id: " + w.id());
      String normalized = w.prompt().replaceAll("[^a-z0-9]+", " ").trim().toLowerCase();
      assertTrue(prompts.add(w.task() + "|" + normalized), "Duplicate writing prompt: " + w.id());
      if ("task1".equals(w.task())) {
        task1Count++;
      } else if ("task2".equals(w.task())) {
        task2Count++;
      }
    }
    assertTrue(task1Count >= 32, "Expected >=32 Task 1 prompts, got " + task1Count);
    assertTrue(task2Count >= 327, "Expected >=327 Task 2 prompts, got " + task2Count);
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
  void allTask1PromptsHaveBundledChartsAndNormalMobsMapToTask1WhileElitesMapToTask2() {
    List<IeltsOfflineBank.WritingExam> task1 = IeltsOfflineBank.writingExamsByTask("task1");
    assertTrue(task1.size() >= 32, "Expected >=32 bundled Task 1 chart exams");
    Set<String> images = new HashSet<>();
    for (IeltsOfflineBank.WritingExam w : task1) {
      assertFalse(w.imageResource().isBlank(), "Missing bundled chart image for " + w.id());
      assertTrue(images.add(w.imageResource()), "Duplicate bundled chart resource: " + w.id());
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

  @Test
  void allEngnovateTestsReconstructToFortyMarksAndCheckboxGroupsScoreCorrectly() {
    Map<String, List<IeltsOfflineBank.ReadingExam>> readingTests = new HashMap<>();
    for (IeltsOfflineBank.ReadingExam ex : IeltsOfflineBank.readingExams()) {
      readingTests
          .computeIfAbsent(ex.id().replaceFirst("-p\\d+-s\\d+$", ""), k -> new ArrayList<>())
          .add(ex);
    }
    assertEquals(399, readingTests.size());
    readingTests.forEach(
        (slug, sections) -> {
          assertEquals(3, sections.size(), slug);
          assertEquals(40, totalMarks(sections), slug);
          assertEquals(
              Set.of(1, 2, 3),
              sections.stream()
                  .map(IeltsOfflineBank.ReadingExam::part)
                  .collect(java.util.stream.Collectors.toSet()),
              slug);
        });

    Map<String, List<IeltsOfflineBank.ListeningExam>> listeningTests = new HashMap<>();
    for (IeltsOfflineBank.ListeningExam ex : IeltsOfflineBank.rawListeningExams()) {
      listeningTests
          .computeIfAbsent(ex.id().replaceFirst("-p\\d+-s\\d+$", ""), k -> new ArrayList<>())
          .add(ex);
    }
    assertEquals(113, listeningTests.size());
    listeningTests.forEach(
        (slug, sections) -> {
          assertEquals(4, sections.size(), slug);
          assertEquals(40, totalMarksListening(sections), slug);
          assertEquals(
              Set.of(1, 2, 3, 4),
              sections.stream()
                  .map(IeltsOfflineBank.ListeningExam::part)
                  .collect(java.util.stream.Collectors.toSet()),
              slug);
        });
    long playableTests =
        IeltsOfflineBank.listeningExams().stream()
            .map(e -> e.id().replaceFirst("-p\\d+-s\\d+$", ""))
            .distinct()
            .count();
    assertEquals(113, playableTests);

    // Checkbox groups are stored as one multi-marks group with the site's answer split.
    IeltsOfflineBank.ExamQuestion multi =
        IeltsOfflineBank.readingExams().stream()
            .filter(
                e -> e.id().equals("achieve-ielts-practice-tests-academic-reading-test-2-p1-s1"))
            .flatMap(e -> e.questions().stream())
            .filter(q -> q.number() == 1)
            .findFirst()
            .orElseThrow();
    assertEquals("multi", multi.kind());
    assertEquals(List.of(1, 2, 3), multi.numbers());
    assertEquals(3, multi.marks());
    assertEquals("Q1–3", multi.label());
    assertEquals("C / F / G", multi.answer());
    assertEquals(7, multi.options().size());
    String picked =
        multi.options().get(2) + "\n" + multi.options().get(5) + "\n" + multi.options().get(6);
    assertEquals(3, IeltsGrader.scoreQuestion("multi", picked, multi.answer(), 3));
    String partial = multi.options().get(2) + "\n" + multi.options().get(5);
    assertEquals(2, IeltsGrader.scoreQuestion("multi", partial, multi.answer(), 3));
  }

  private static int totalMarks(List<IeltsOfflineBank.ReadingExam> sections) {
    return sections.stream()
        .flatMap(e -> e.questions().stream())
        .mapToInt(IeltsOfflineBank.ExamQuestion::marks)
        .sum();
  }

  private static int totalMarksListening(List<IeltsOfflineBank.ListeningExam> sections) {
    return sections.stream()
        .flatMap(e -> e.questions().stream())
        .mapToInt(IeltsOfflineBank.ExamQuestion::marks)
        .sum();
  }
}
