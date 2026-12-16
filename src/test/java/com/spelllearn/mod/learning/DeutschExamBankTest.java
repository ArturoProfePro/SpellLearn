package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeutschExamBankTest {
  @Test
  void picksGermanExamLessonsByTierAndPrefersUnfinished() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    String b1 = DeutschExamBank.pickLessonId(catalog, Set.of(), 1, 1L);
    assertNotNull(catalog.lesson(b1));
    assertEquals("B1", catalog.lesson(b1).block());
    String b2 = DeutschExamBank.pickLessonId(catalog, Set.of(), 3, 2L);
    assertEquals("B2", catalog.lesson(b2).block());
    Set<String> allB1Done = new java.util.HashSet<>();
    for (CourseCatalog.Lesson l : catalog.lessons()) {
      if ("B1".equals(l.block())) {
        allB1Done.add(l.id());
      }
    }
    String next = DeutschExamBank.pickLessonId(catalog, allB1Done, 1, 3L);
    assertFalse(allB1Done.contains(next));
  }

  @Test
  void buildsGermanReadingMcqFromLessonVocabulary() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    CourseCatalog.Lesson lesson = catalog.lesson("de-b1-01");
    List<DeutschExamBank.ChoiceQuestion> questions = DeutschExamBank.readingQuestions(lesson, 42L);
    assertEquals(5, questions.size());
    for (DeutschExamBank.ChoiceQuestion q : questions) {
      assertTrue(
          q.prompt().startsWith("Was bedeutet") || q.prompt().startsWith("Welches deutsche"));
      assertEquals(4, q.options().size());
      assertTrue(q.correctIndex() >= 0 && q.correctIndex() < q.options().size());
      assertEquals(4, new java.util.HashSet<>(q.options()).size());
    }
  }

  @Test
  void listeningAnswersAcceptSlashAlternativesParentheticalsAndKeyContent() {
    assertTrue(
        DeutschExamBank.matchesListeningAnswer(
            "zehn Minuten Verspätung",
            "Die U-Bahn hatte zehn Minuten Verspätung (technisches Problem)."));
    assertTrue(
        DeutschExamBank.matchesListeningAnswer(
            "Am Donnerstag um 14 Uhr", "Am Donnerstag um 14 Uhr."));
    assertTrue(DeutschExamBank.matchesListeningAnswer("cafe", "café / cafe"));
    assertTrue(DeutschExamBank.matchesListeningAnswer("10", "10 / ten"));
    assertFalse(DeutschExamBank.matchesListeningAnswer("Montag", "Am Donnerstag um 14 Uhr."));
    assertFalse(DeutschExamBank.matchesListeningAnswer("", "irgendwas"));
  }

  @Test
  void writingTaskAndScoreUseLessonVocabAndWordGoal() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    CourseCatalog.Lesson lesson = catalog.lesson("de-b1-01");
    DeutschExamBank.WritingTask task = DeutschExamBank.writingTask(lesson);
    assertTrue(task.minWords() >= 80);
    assertTrue(task.prompt().contains(lesson.title()));
    assertFalse(task.requiredWords().isEmpty());
    StringBuilder essay = new StringBuilder();
    for (int i = 0; i < 90; i++) {
      essay.append("Wort").append(i % 7 == 0 ? ". " : " ");
    }
    essay.append(" Zeitvertreib Freizeit Tagesablauf.");
    int score = DeutschExamBank.writingScorePercent(lesson, essay.toString());
    assertTrue(score >= 55, "reasonable German essay should pass, got " + score);
    assertEquals(0, DeutschExamBank.writingScorePercent(lesson, ""));
  }

  @Test
  void percentAndSpeakingScoring() {
    assertEquals(80, DeutschExamBank.percent(4, 5));
    assertEquals(0, DeutschExamBank.percent(0, 0));
    List<Float> ratios = new ArrayList<>(List.of(0.8F, 0.9F, 0.7F));
    assertEquals(80, DeutschExamBank.speakingScorePercent(ratios, 3));
    assertEquals(
        DeutschExamBank.Skill.SPEAKING, DeutschExamBank.skillForMob("minecraft:sheep", ""));
    assertEquals(
        DeutschExamBank.Skill.READING, DeutschExamBank.skillForMob("minecraft:villager", ""));
  }

  @Test
  void everyLessonProducesUsableGermanExamTasks() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    for (CourseCatalog.Lesson lesson : catalog.lessons()) {
      List<DeutschExamBank.ChoiceQuestion> qs =
          DeutschExamBank.readingQuestions(lesson, lesson.number());
      assertEquals(5, qs.size(), lesson.id());
      DeutschExamBank.WritingTask task = DeutschExamBank.writingTask(lesson);
      assertFalse(task.prompt().isBlank(), lesson.id());
      assertFalse(task.requiredWords().isEmpty(), lesson.id());
      assertNotNull(lesson.listening());
      assertTrue(lesson.listening().questions().size() >= 5, lesson.id());
      assertTrue(lesson.speaking().phrases().size() >= 5, lesson.id());
      assertFalse(lesson.listening().audio().isBlank(), lesson.id());
    }
  }
}
