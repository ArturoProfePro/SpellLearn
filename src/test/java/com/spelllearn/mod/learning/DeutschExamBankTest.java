package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeutschExamBankTest {
  @Test
  void nextTaskStrictlyFollowsLessonThenTestThenNextLessonOrder() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    List<CourseCatalog.Lesson> lessons = catalog.lessons();
    String first = lessons.get(0).id();
    String second = lessons.get(1).id();

    DeutschExamBank.NextTask start = DeutschExamBank.nextTask(catalog, Set.of(), Set.of(), 1L);
    assertEquals(first, start.lessonId());
    assertEquals(DeutschExamBank.STAGE_LESSON, start.stage());
    assertFalse(start.review());

    DeutschExamBank.NextTask pendingTest =
        DeutschExamBank.nextTask(catalog, Set.of(first), Set.of(), 99L);
    assertEquals(first, pendingTest.lessonId());
    assertEquals(DeutschExamBank.STAGE_TEST, pendingTest.stage());
    assertFalse(pendingTest.review());

    DeutschExamBank.NextTask nextLesson =
        DeutschExamBank.nextTask(catalog, Set.of(first), Set.of(first), 5L);
    assertEquals(second, nextLesson.lessonId());
    assertEquals(DeutschExamBank.STAGE_LESSON, nextLesson.stage());

    // Legacy courseDone entries already count as learned and passed.
    DeutschExamBank.NextTask legacy =
        DeutschExamBank.nextTask(catalog, Set.of(), Set.of(first), 5L);
    assertEquals(second, legacy.lessonId());
    assertEquals(DeutschExamBank.STAGE_LESSON, legacy.stage());

    // Manually teaching a later lesson from the course UI never skips earlier topics.
    String third = lessons.get(2).id();
    DeutschExamBank.NextTask blocked =
        DeutschExamBank.nextTask(catalog, Set.of(third), Set.of(), 5L);
    assertEquals(first, blocked.lessonId());
    assertEquals(DeutschExamBank.STAGE_LESSON, blocked.stage());
    DeutschExamBank.NextTask stillBlocked =
        DeutschExamBank.nextTask(catalog, Set.of(first, third), Set.of(first), 5L);
    assertEquals(second, stillBlocked.lessonId());
    assertEquals(DeutschExamBank.STAGE_LESSON, stillBlocked.stage());
  }

  @Test
  void testsOnlyEverUseLearnedLessonsAndReviewAfterAllPassed() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    Set<String> taught = new HashSet<>();
    Set<String> passed = new HashSet<>();
    for (int i = 0; i < catalog.lessons().size(); i++) {
      CourseCatalog.Lesson lesson = catalog.lessons().get(i);
      DeutschExamBank.NextTask lessonStep =
          DeutschExamBank.nextTask(catalog, taught, passed, 100L + i);
      assertEquals(lesson.id(), lessonStep.lessonId(), "lesson order step " + i);
      assertEquals(DeutschExamBank.STAGE_LESSON, lessonStep.stage());
      taught.add(lesson.id());

      DeutschExamBank.NextTask testStep =
          DeutschExamBank.nextTask(catalog, taught, passed, 200L + i);
      assertEquals(lesson.id(), testStep.lessonId(), "pending test step " + i);
      assertEquals(DeutschExamBank.STAGE_TEST, testStep.stage());
      assertTrue(
          taught.contains(testStep.lessonId()) || passed.contains(testStep.lessonId()),
          "test must target a learned lesson");
      passed.add(lesson.id());
    }
    Set<String> allIds = new HashSet<>();
    for (CourseCatalog.Lesson lesson : catalog.lessons()) {
      allIds.add(lesson.id());
    }
    for (long seed = 0; seed < 25; seed++) {
      DeutschExamBank.NextTask review = DeutschExamBank.nextTask(catalog, taught, passed, seed);
      assertEquals(DeutschExamBank.STAGE_TEST, review.stage());
      assertTrue(review.review());
      assertTrue(allIds.contains(review.lessonId()));
    }
    // A brand new player can never receive a test stage before the lesson is taught.
    DeutschExamBank.NextTask fresh = DeutschExamBank.nextTask(catalog, Set.of(), Set.of(), 7L);
    assertFalse(DeutschExamBank.STAGE_TEST.equals(fresh.stage()));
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
      assertEquals(4, new HashSet<>(q.options()).size());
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
  void percentAndSpeakingScoringGradeFreeResponseKeyIdeas() {
    assertEquals(80, DeutschExamBank.percent(4, 5));
    assertEquals(0, DeutschExamBank.percent(0, 0));
    assertEquals(80, DeutschExamBank.speakingScorePercent(List.of(0.8F, 0.9F, 0.7F), 3));
    List<String> keywords =
        List.of(
            "Zeitvertreib",
            "Freizeit",
            "Tagesablauf",
            "Verabredung",
            "Termin",
            "pünktlich",
            "Verspätung",
            "Ausstellung",
            "Museum",
            "Samstag",
            "Freundin",
            "Gemälde");
    assertEquals(0, DeutschExamBank.speakingScorePercent("", keywords, 20));
    assertTrue(DeutschExamBank.speakingScorePercent("Samstag", keywords, 20) <= 20);
    String answer =
        "Am Samstag hatte ich eine Verabredung mit meiner Freundin im Museum. "
            + "Wir wollten eine Ausstellung über Gemälde sehen, aber wegen einer Verspätung "
            + "kamen wir nicht pünktlich an. Mein Tagesablauf war deshalb ganz anders, und mein "
            + "Zeitvertreib am Wochenende ist normalerweise Freizeit mit Freunden. "
            + "Der Termin war trotzdem schön.";
    int score = DeutschExamBank.speakingScorePercent(answer, keywords, 20);
    assertTrue(score >= 60, "free German answer should cover key ideas, got " + score);
    // Inflected forms still match their keyword stems.
    assertTrue(
        DeutschExamBank.speakingScorePercent(
                "Ich habe eine Verabredung und leider Verspätung, deshalb bin ich nicht pünktlich.",
                List.of("verabreden", "verspäten", "pünktlich"),
                10)
            >= 50);
    assertEquals(
        DeutschExamBank.Skill.SPEAKING, DeutschExamBank.skillForMob("minecraft:sheep", ""));
    assertEquals(
        DeutschExamBank.Skill.READING, DeutschExamBank.skillForMob("minecraft:villager", ""));
  }

  @Test
  void loadsOrderedLessonIndexedBankWithManyTasks() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    Set<String> lessonIds = new HashSet<>();
    for (CourseCatalog.Lesson lesson : catalog.lessons()) {
      lessonIds.add(lesson.id());
    }
    assertEquals(120, DeutschExamBank.readingExamCount());
    assertEquals(1168, DeutschExamBank.readingQuestionCount());
    assertEquals(300, DeutschExamBank.writingPromptCount());
    assertEquals(189, DeutschExamBank.speakingPromptCount());
    assertEquals(20, DeutschExamBank.listeningExamCount());
    for (DeutschExamBank.ReadingExam exam : DeutschExamBank.readingExams()) {
      assertTrue(lessonIds.contains(exam.lessonId()), exam.id() + " lessonId " + exam.lessonId());
      assertFalse(exam.id().isBlank());
      assertFalse(exam.level().isBlank());
      assertFalse(exam.title().isBlank());
      assertFalse(exam.text().isBlank());
      assertFalse(exam.questions().isEmpty(), exam.id());
      for (DeutschExamBank.ReadingQuestion q : exam.questions()) {
        assertFalse(q.prompt().isBlank(), exam.id() + " #" + q.number());
        assertFalse(q.answer().isBlank(), exam.id() + " #" + q.number());
        assertFalse(q.explanation().isBlank(), exam.id() + " #" + q.number());
        assertTrue(q.options().size() >= 2, exam.id() + " #" + q.number());
        assertTrue(
            q.correctIndex() >= 0 && q.correctIndex() < q.options().size(),
            exam.id() + " #" + q.number());
        assertEquals(
            q.answer(),
            q.options().get(q.correctIndex()),
            exam.id() + " #" + q.number() + " correct option must equal answer");
      }
    }
    for (DeutschExamBank.WritingPrompt p : DeutschExamBank.writingPrompts()) {
      assertTrue(lessonIds.contains(p.lessonId()), p.id());
      assertFalse(p.prompt().isBlank(), p.id());
      assertTrue(p.requiredWords().size() >= 3, p.id());
      assertTrue(p.minWords() >= 20, p.id());
      if ("essay".equals(p.kind())) {
        assertTrue(p.minWords() >= 60, p.id());
      }
    }
    for (DeutschExamBank.SpeakingPrompt p : DeutschExamBank.speakingPrompts()) {
      assertTrue(lessonIds.contains(p.lessonId()), p.id());
      assertFalse(p.text().isBlank(), p.id());
      assertTrue(p.expectedKeywords().size() >= 3, p.id());
    }
    for (DeutschExamBank.ListeningExam e : DeutschExamBank.listeningExams()) {
      assertTrue(lessonIds.contains(e.lessonId()), e.id());
      assertTrue(e.audio().endsWith(".ogg"), e.id());
      assertTrue(e.questions().size() >= 5, e.id());
    }
  }

  @Test
  void everyLessonHasAllSkillPoolsWithClickableReadingAndBothWritingKinds() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    for (CourseCatalog.Lesson lesson : catalog.lessons()) {
      DeutschExamBank.ReadingExam reading = DeutschExamBank.readingExamForLesson(lesson, 42L);
      assertNotNull(reading, lesson.id() + " reading");
      assertEquals(lesson.id(), reading.lessonId());
      assertFalse(reading.questions().isEmpty(), lesson.id());
      boolean hasTrueFalse =
          DeutschExamBank.readingExams().stream()
              .anyMatch(
                  exam ->
                      lesson.id().equals(exam.lessonId())
                          && "truefalse".equals(exam.kind())
                          && exam.questions().stream().allMatch(q -> q.options().size() == 2));
      assertTrue(hasTrueFalse, lesson.id() + " should have a Richtig/Falsch reading exam");
      assertTrue(
          DeutschExamBank.readingExams().stream()
              .anyMatch(
                  exam ->
                      "gap".equals(exam.kind())
                          && exam.questions().stream().allMatch(q -> q.options().size() == 4)),
          "bank should also contain clickable 4-option gap/correction exams");

      DeutschExamBank.WritingTask writing = DeutschExamBank.writingTaskForLesson(lesson, 42L);
      assertFalse(writing.prompt().isBlank(), lesson.id());
      assertTrue(writing.requiredWords().size() >= 3, lesson.id());
      boolean sentences =
          DeutschExamBank.writingPrompts().stream()
              .anyMatch(p -> lesson.id().equals(p.lessonId()) && "sentences".equals(p.kind()));
      boolean essay =
          DeutschExamBank.writingPrompts().stream()
              .anyMatch(p -> lesson.id().equals(p.lessonId()) && "essay".equals(p.kind()));
      assertTrue(sentences, lesson.id() + " sentence writing task");
      assertTrue(essay, lesson.id() + " essay writing task");

      DeutschExamBank.SpeakingPrompt speaking =
          DeutschExamBank.speakingPromptForLesson(lesson, 42L);
      assertEquals(lesson.id(), speaking.lessonId());
      assertFalse(speaking.text().isBlank(), lesson.id());
      assertTrue(speaking.expectedKeywords().size() >= 3, lesson.id());

      CourseCatalog.ListeningExercise listening =
          DeutschExamBank.listeningExerciseForLesson(lesson);
      assertFalse(listening.audio().isBlank(), lesson.id());
      assertTrue(listening.audio().endsWith(".ogg"), lesson.id());
      assertTrue(listening.questions().size() >= 5, lesson.id());
      assertTrue(listening.questions().size() <= 8, lesson.id());
    }
  }

  @Test
  void gradesWritingPromptAndKeepsLessonFallbackUsable() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    CourseCatalog.Lesson lesson = catalog.lesson("de-b1-01");
    DeutschExamBank.WritingTask task = DeutschExamBank.writingTaskForLesson(lesson, 7L);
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

    for (CourseCatalog.Lesson item : catalog.lessons()) {
      List<DeutschExamBank.ChoiceQuestion> qs =
          DeutschExamBank.readingQuestions(item, item.number());
      assertEquals(5, qs.size(), item.id());
      assertFalse(DeutschExamBank.writingTask(item).prompt().isBlank(), item.id());
      assertFalse(DeutschExamBank.writingTask(item).requiredWords().isEmpty(), item.id());
      assertNotNull(item.listening());
      assertTrue(item.listening().questions().size() >= 5, item.id());
      assertTrue(item.speaking().phrases().size() >= 5, item.id());
      assertFalse(item.listening().audio().isBlank(), item.id());
    }
  }
}
