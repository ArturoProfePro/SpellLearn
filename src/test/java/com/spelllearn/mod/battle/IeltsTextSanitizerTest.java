package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class IeltsTextSanitizerTest {
  @Test
  void stripsBrokenInputFragmentsAndHtmlEntities() {
    String raw =
        "3178393_5\" name=\"ielts_listening_answer_3178393_5\" spellcheck=\"false\" type=\"text\"/> ) a [____] certificate &amp; more";
    String clean = IeltsTextSanitizer.cleanPrompt(raw);
    assertFalse(clean.contains("ielts_listening_answer"));
    assertFalse(clean.contains("spellcheck"));
    assertFalse(clean.contains("type=\"text\""));
    assertTrue(clean.contains("[____]"));
    assertTrue(clean.contains("certificate & more"));
  }

  @Test
  void stripsDuplicatedInstructionPrefixAndTags() {
    assertEquals(
        "How many people are coming?",
        IeltsTextSanitizer.cleanPrompt(
                "Answer the following questions using NO MORE THAN THREE WORDS for each answer. [____]How many people are coming?")
            .replace("[____]", "")
            .replace("  ", " "));
    assertEquals(
        "Read the notice & answer the question.",
        IeltsTextSanitizer.clean(
            "<p><strong>Read</strong> the notice &amp; answer the question.</p>"));
  }

  @Test
  void offlineListeningBankHasNoBrokenFragmentsOrMissingAudio() {
    for (IeltsOfflineBank.ListeningExam exam : IeltsOfflineBank.listeningExams()) {
      assertFalse(exam.audioPath() == null || exam.audioPath().isBlank(), exam.id());
      for (IeltsOfflineBank.ExamQuestion q : exam.questions()) {
        String all = q.prompt() + " " + q.answer() + " " + q.evidence();
        assertFalse(all.contains("ielts_listening_answer"), exam.id() + ": " + q.prompt());
        assertFalse(all.contains("spellcheck="), exam.id() + ": " + q.prompt());
        assertFalse(all.contains("type=\"text\""), exam.id() + ": " + q.prompt());
        assertFalse(q.prompt().isBlank(), exam.id() + " blank prompt");
      }
    }
    assertEquals(789, IeltsOfflineBank.listeningExams().size());
    List<IeltsOfflineBank.ReadingExam> reading = IeltsOfflineBank.readingExams();
    assertEquals(1440, reading.size());
    for (IeltsOfflineBank.ReadingExam exam : reading) {
      for (IeltsOfflineBank.ExamQuestion q : exam.questions()) {
        String all = q.prompt() + " " + q.answer() + " " + q.evidence() + " " + q.explanation();
        assertFalse(all.contains("ielts_listening_answer"), exam.id() + ": " + q.prompt());
        assertFalse(all.contains("ielts_reading_answer"), exam.id() + ": " + q.prompt());
        assertFalse(all.contains("spellcheck="), exam.id() + ": " + q.prompt());
        assertFalse(all.contains("type=\"text\""), exam.id() + ": " + q.prompt());
        assertFalse(q.prompt().isBlank(), exam.id() + " blank prompt");
      }
    }
  }
}
