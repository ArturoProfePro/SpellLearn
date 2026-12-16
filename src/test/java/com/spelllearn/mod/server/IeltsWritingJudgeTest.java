package com.spelllearn.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IeltsWritingJudgeTest {

  @Test
  void promptIncludesBigSixAuditAndTargetBand() {
    String prompt =
        AiJudge.promptWriting(
            "task2 Discussion",
            "Prisons vs rehabilitation.",
            "Some people think criminals should be sent to prison.",
            3,
            65,
            true);
    assertTrue(prompt.contains("Band: 6.5"));
    assertTrue(prompt.contains("Sprint"));
    assertTrue(prompt.contains("passive"));
    assertTrue(prompt.contains("Candidate Essay"));
  }

  @Test
  void parseWritingSnapsHalfBandsAndComparesAgainstTarget() {
    String json =
        """
        {
          "band_score": 63,
          "criteria_line": "TR 6.5 | CC 6.5 | LR 6.5 | GRA 6.0 — Clear essay.",
          "fix_line": "Fix: 'criminals sent' -> 'criminals are sent to prison'",
          "ru_tip": "Хорошая структура, но проверь пассив во втором абзаце."
        }
        """;
    AiJudge.WritingVerdict pass = AiJudge.parseWriting(json, 65);
    assertEquals(65, pass.bandScore());
    assertEquals(65, pass.targetScore());
    assertTrue(pass.passed());
    assertTrue(pass.criteriaLine().contains("TR 6.5"));

    AiJudge.WritingVerdict fail = AiJudge.parseWriting(json, 70);
    assertEquals(65, fail.bandScore());
    assertFalse(fail.passed());
  }

  @Test
  void task1PromptUsesTask1LengthAndDataRubric() {
    String sprintPrompt =
        AiJudge.promptWriting(
            "task1 Bar Chart",
            "UK phone calls.\n\nDATA (Billion minutes): Local 72->90->72.",
            "The bar chart illustrates telephone call volumes in three categories.",
            3,
            65,
            true);
    assertTrue(sprintPrompt.contains("Task 1"));
    assertTrue(sprintPrompt.contains(">=75 words"));
    assertTrue(sprintPrompt.contains("Overview"));

    String fullPrompt =
        AiJudge.promptWriting(
            "task1 Map",
            "Library floor plan.\n\nDATA: Entrance S.",
            "Overall, the library became modernized.",
            2,
            60,
            false);
    assertTrue(fullPrompt.contains(">=150 words"));
    assertTrue(fullPrompt.contains("Under 140 words"));
  }

  @Test
  void parseWritingExtractsMistakesOrFallsBackToOfflineDetector() {
    String jsonNoMistakes =
        """
        {
          "band_score": 50,
          "criteria_line": "TR 6.0 | CC 6.0 | LR 5.0 | GRA 4.5 — Mechanical bugs.",
          "fix_line": "Criminals are sent to prison.",
          "ru_tip": "Проверь пассив и артикли.",
          "mistakes": []
        }
        """;
    AiJudge.WritingVerdict v =
        AiJudge.parseWriting(
            jsonNoMistakes, 65, "Some people thinks criminals sent to prison.", false);
    assertFalse(v.mistakes().isEmpty());
    assertTrue(v.mistakes().stream().anyMatch(m -> "SV_AGREEMENT".equals(m.category())));
  }
}
