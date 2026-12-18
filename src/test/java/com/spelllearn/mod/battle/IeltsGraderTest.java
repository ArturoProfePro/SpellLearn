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

  @Test
  void choicePrefixesRomanNumeralsAndMultiSelectScoringWork() {
    assertTrue(IeltsGrader.matchesChoice("AT: Artefact Types", "AT"));
    assertTrue(IeltsGrader.matchesChoice("ii. Observation area", "ii"));
    assertTrue(IeltsGrader.matchesChoice("SE: Social Experience", "SE / sae / soe"));
    assertTrue(IeltsGrader.matchesChoice("B: all meals included", "B"));
    assertFalse(IeltsGrader.matchesChoice("C: private showers", "B"));
    assertEquals("AT", IeltsGrader.optionPrefix("AT: Artefact Types"));
    assertEquals("ii", IeltsGrader.optionPrefix("ii. Observation area"));
    assertEquals("", IeltsGrader.optionPrefix("plain text"));

    String official = "B / D / G";
    assertEquals(0, IeltsGrader.scoreQuestion("multi", "", official, 3));
    assertEquals(1, IeltsGrader.scoreQuestion("multi", "B: first", official, 3));
    assertEquals(2, IeltsGrader.scoreQuestion("multi", "B: first\nD: fourth", official, 3));
    assertEquals(
        3, IeltsGrader.scoreQuestion("multi", "B: first\nD: fourth\nG: seventh", official, 3));
    assertEquals(
        3,
        IeltsGrader.scoreQuestion(
            "multi", "B: first\nD: fourth\nG: seventh\nA: extra", official, 3));
    assertEquals(0, IeltsGrader.scoreQuestion("radio", "", "B", 1));
    assertEquals(1, IeltsGrader.scoreQuestion("radio", "B: answer", "B", 1));
    assertEquals(0, IeltsGrader.scoreQuestion("radio", "C: wrong", "B", 1));
    assertEquals(1, IeltsGrader.scoreQuestion("text", "library", "the library / library", 1));
    assertEquals(0, IeltsGrader.scoreQuestion("text", "elsewhere", "library", 1));

    IeltsOfflineBank.ExamQuestion consecutive =
        new IeltsOfflineBank.ExamQuestion(
            1, "multi", "p", List.of("A: a", "B: b"), "A / B", "ev", "ex", "instr", List.of(1, 2));
    assertEquals(2, consecutive.marks());
    assertEquals("Q1–2", consecutive.label());
    IeltsOfflineBank.ExamQuestion nonConsecutive =
        new IeltsOfflineBank.ExamQuestion(
            1, "multi", "p", List.of("A: a", "B: b"), "A / B", "ev", "ex", "instr", List.of(1, 3));
    assertEquals(2, nonConsecutive.marks());
    assertEquals("Q1, 3", nonConsecutive.label());
  }
}
