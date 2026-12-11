package com.freestyle.mod.server;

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
}
