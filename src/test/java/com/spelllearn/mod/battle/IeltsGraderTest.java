package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IeltsGraderTest {

  @Test
  void matchesAnswerHandlesSlashAlternativesPunctuationAndLetterPrefixes() {
    assertTrue(IeltsGrader.matchesAnswer("10", "10 / ten"));
    assertTrue(IeltsGrader.matchesAnswer("Ten.", "10 / ten"));
    assertTrue(IeltsGrader.matchesAnswer("FALSE", "FALSE"));
    assertTrue(IeltsGrader.matchesAnswer("B: A comparison of approaches", "B"));
    assertTrue(IeltsGrader.matchesAnswer("stream", "(a) stream"));
    assertTrue(IeltsGrader.matchesAnswer("a stream", "(a) stream"));
    assertFalse(IeltsGrader.matchesAnswer("NOT GIVEN", "TRUE"));
    assertFalse(IeltsGrader.matchesAnswer("", "ten"));
  }

  @Test
  void scoreMappingBig6DetectorAndOverallBandWorkAccurately() {
    assertEquals(90, IeltsGrader.scoreToBandScore(6, 6));
    assertEquals(75, IeltsGrader.scoreToBandScore(5, 6));
    assertEquals(70, IeltsGrader.scoreToBandScore(30, 40));
    assertEquals(60, IeltsGrader.scoreToBandScore(4, 6));
    assertEquals(55, IeltsGrader.scoreToBandScore(3, 6));
    assertEquals(20, IeltsGrader.scoreToBandScore(0, 6));

    String buggy =
        "Its clear that an university gives a opportunity. Students should to study, and i would say it will done.";
    List<String> warns = IeltsGrader.detectBig6Warnings(buggy);
    assertTrue(warns.size() >= 4, "Expected Big-6 flags: " + warns);

    Map<IeltsSkill, Integer> bands = new EnumMap<>(IeltsSkill.class);
    bands.put(IeltsSkill.SPEAKING, 60);
    bands.put(IeltsSkill.READING, 70);
    bands.put(IeltsSkill.LISTENING, 65);
    bands.put(IeltsSkill.WRITING, 60);
    assertEquals(65, IeltsGrader.overallBandScore(bands));
  }
}
