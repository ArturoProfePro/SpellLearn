package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.content.CourseCatalog;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CourseCatalogTest {
  @Test
  void loadsEntireDeutschProgramWithTwentyLessonsAndExtras() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    assertEquals("de-b1-b2", catalog.course().id());
    assertEquals(24, catalog.course().weeks());
    assertEquals(24, catalog.plan().size());
    assertEquals(20, catalog.lessons().size());
    assertEquals(5, catalog.extras().size());

    int b1 = 0;
    int b2 = 0;
    int c1 = 0;
    Set<String> ids = new HashSet<>();
    for (CourseCatalog.Lesson lesson : catalog.lessons()) {
      assertTrue(ids.add(lesson.id()), "duplicate lesson " + lesson.id());
      assertTrue(lesson.number() >= 1 && lesson.number() <= 20);
      assertFalse(lesson.title().isBlank());
      assertFalse(lesson.ruTitle().isBlank());
      assertFalse(lesson.book().isBlank());
      assertTrue(lesson.week() >= 1 && lesson.week() <= 24, lesson.id() + " week");
      assertFalse(lesson.sections().isEmpty(), lesson.id() + " sections");
      assertFalse(lesson.goals().isEmpty(), lesson.id() + " goals");
      assertTrue(lesson.vocab().size() >= 15, lesson.id() + " vocab");
      for (CourseCatalog.VocabItem item : lesson.vocab()) {
        assertFalse(item.de().isBlank());
        assertFalse(item.ru().isBlank());
        assertFalse(item.example().isBlank());
      }
      switch (lesson.block()) {
        case "B1" -> b1++;
        case "B2" -> b2++;
        case "C1" -> c1++;
        default -> throw new AssertionError("unknown block " + lesson.block());
      }
    }
    assertEquals(8, b1);
    assertEquals(10, b2);
    assertEquals(2, c1);
    assertEquals(3, catalog.lesson("de-b1-01").week());
    assertEquals(4, catalog.lesson("de-b1-02").week());
    assertEquals(12, catalog.lesson("de-b2-09").week());
    assertEquals(24, catalog.lesson("de-c1-20").week());
    assertNotNull(catalog.extra("plan"));
    assertNotNull(catalog.extra("a2"));
    assertNotNull(catalog.extra("exam_b1"));
    assertNotNull(catalog.extra("exam_b2"));
    assertNotNull(catalog.extra("appendices"));
    assertFalse(catalog.extra("appendices").sections().isEmpty());
  }

  @Test
  void everyLessonHasListeningAudioQuestionsAndSpeakingTasks() throws Exception {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    for (CourseCatalog.Lesson lesson : catalog.lessons()) {
      CourseCatalog.ListeningExercise listening = lesson.listening();
      assertNotNull(listening, lesson.id() + " listening");
      assertFalse(listening.title().isBlank());
      assertFalse(listening.instructions().isBlank());
      assertFalse(listening.transcript().isEmpty(), lesson.id() + " transcript");
      int transcriptChars =
          listening.transcript().stream().mapToInt(line -> line.text().length()).sum();
      assertTrue(transcriptChars > 120, lesson.id() + " transcript text");
      assertTrue(listening.questions().size() >= 5, lesson.id() + " questions");
      for (CourseCatalog.Question q : listening.questions()) {
        assertFalse(q.prompt().isBlank());
        assertFalse(q.answer().isBlank(), lesson.id() + " missing answer");
      }
      String audio = "/assets/spelllearn/learning/" + listening.audio();
      assertTrue(listening.audio().endsWith(".ogg"));
      try (InputStream in = CourseCatalogTest.class.getResourceAsStream(audio)) {
        assertNotNull(in, "missing audio " + audio);
        assertTrue(in.readAllBytes().length > 10_000, "audio too small " + audio);
      }
      assertTrue(lesson.speaking().tasks().size() >= 2, lesson.id() + " speaking tasks");
      assertTrue(lesson.speaking().phrases().size() >= 5, lesson.id() + " phrases");
      for (CourseCatalog.SpeakingTask task : lesson.speaking().tasks()) {
        assertFalse(task.text().isBlank());
      }
    }
  }
}
