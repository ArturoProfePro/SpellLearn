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
  void loadsStudienkollegExamBankWithManyTasks() {
    assertEquals(100, DeutschExamBank.readingExamCount());
    assertEquals(1071, DeutschExamBank.readingQuestionCount());
    assertEquals(140, DeutschExamBank.writingPromptCount());
    assertTrue(
        DeutschExamBank.writingPrompts().stream().anyMatch(p -> p.id().startsWith("de-w-plan-")));
    assertTrue(DeutschExamBank.speakingPromptCount() >= 100);
    assertEquals(20, DeutschExamBank.listeningExamCount());
    for (DeutschExamBank.ReadingExam exam : DeutschExamBank.readingExams()) {
      assertFalse(exam.id().isBlank());
      assertFalse(exam.level().isBlank());
      assertFalse(exam.title().isBlank());
      assertFalse(exam.text().isBlank());
      assertFalse(exam.questions().isEmpty(), exam.id());
      for (DeutschExamBank.ReadingQuestion q : exam.questions()) {
        assertFalse(q.answer().isBlank(), exam.id() + " #" + q.number());
        assertFalse(q.explanation().isBlank(), exam.id() + " #" + q.number());
      }
    }
    for (DeutschExamBank.WritingPrompt p : DeutschExamBank.writingPrompts()) {
      assertFalse(p.prompt().isBlank(), p.id());
      assertTrue(p.requiredWords().size() >= 3, p.id());
      assertTrue(p.minWords() >= 60, p.id());
    }
    for (DeutschExamBank.SpeakingPrompt p : DeutschExamBank.speakingPrompts()) {
      assertFalse(p.text().isBlank(), p.id());
      assertTrue(p.phrases().size() >= 3, p.id());
    }
    for (DeutschExamBank.ListeningExam e : DeutschExamBank.listeningExams()) {
      assertTrue(e.audio().endsWith(".ogg"), e.id());
      assertTrue(e.questions().size() >= 5, e.id());
    }
  }

  @Test
  void picksBankTasksByTierAndKeepsLessonFallback() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    CourseCatalog.Lesson lesson = catalog.lesson("de-b1-01");
    DeutschExamBank.ReadingExam tier1 = DeutschExamBank.pickReading(1, 1L);
    assertNotNull(tier1);
    assertTrue(Set.of("A2", "B1").contains(tier1.level()), tier1.level());
    DeutschExamBank.ReadingExam tier5 = DeutschExamBank.pickReading(5, 1L);
    assertNotNull(tier5);
    assertEquals("C1", tier5.level());
    DeutschExamBank.WritingTask writing = DeutschExamBank.pickWritingTask(2, 1L, lesson);
    assertFalse(writing.prompt().isBlank());
    assertTrue(writing.requiredWords().size() >= 3);
    CourseCatalog.SpeakingExercise speaking = DeutschExamBank.pickSpeakingExercise(3, 1L, lesson);
    assertFalse(speaking.phrases().isEmpty());
    assertFalse(speaking.tasks().isEmpty());
    CourseCatalog.ListeningExercise listening = DeutschExamBank.listeningExercise(2, 1L, lesson);
    assertFalse(listening.audio().isBlank());
    assertFalse(listening.questions().isEmpty());
    assertTrue(listening.questions().size() <= 8);
  }

  @Test
  void gradesWritingPromptFromBank() {
    CourseCatalog.Lesson lesson = CourseCatalog.loadDefault().lesson("de-b1-01");
    DeutschExamBank.WritingTask task = DeutschExamBank.pickWritingTask(2, 7L, lesson);
    StringBuilder essay = new StringBuilder();
    for (String word : task.requiredWords()) {
      essay.append(word).append(' ');
    }
    for (int i = 0; i < 100; i++) {
      essay.append("Wort").append(i % 7 == 0 ? ". " : " ");
    }
    int score = DeutschExamBank.writingScorePercent(task, essay.toString());
    assertTrue(score >= 55, "bank writing task should score, got " + score);
    assertEquals(0, DeutschExamBank.writingScorePercent(task, ""));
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
