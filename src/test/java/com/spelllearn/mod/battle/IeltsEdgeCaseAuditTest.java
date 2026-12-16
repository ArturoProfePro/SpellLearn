package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IeltsEdgeCaseAuditTest {

  @Test
  void bandRoundingAndFormattingHandleExtremeBoundaries() {
    assertEquals(0, IeltsBank.roundToHalfBandScore(-50));
    assertEquals(0, IeltsBank.roundToHalfBandScore(0));
    assertEquals(50, IeltsBank.roundToHalfBandScore(52));
    assertEquals(55, IeltsBank.roundToHalfBandScore(53));
    assertEquals(65, IeltsBank.roundToHalfBandScore(67));
    assertEquals(70, IeltsBank.roundToHalfBandScore(68));
    assertEquals(90, IeltsBank.roundToHalfBandScore(90));
    assertEquals(90, IeltsBank.roundToHalfBandScore(150));

    assertEquals("0.0", IeltsBank.formatBand(-10));
    assertEquals("6.5", IeltsBank.formatBand(65));
    assertEquals("9.0", IeltsBank.formatBand(120));
  }

  @Test
  void graderHandlesEmptyNullPunctuationAndOverallBandEdgeCases() {
    assertFalse(IeltsGrader.matchesAnswer(null, "water"));
    assertFalse(IeltsGrader.matchesAnswer("   ", "water"));
    assertFalse(IeltsGrader.matchesAnswer("water", null));
    assertFalse(IeltsGrader.matchesAnswer("water", ""));
    assertTrue(IeltsGrader.matchesAnswer("B.", "B"));
    assertTrue(IeltsGrader.matchesAnswer("TRUE", "true / t"));
    assertTrue(IeltsGrader.matchesAnswer("the library", "library"));

    assertEquals(0, IeltsGrader.countWords(null));
    assertEquals(0, IeltsGrader.countWords("   \n\t  "));
    assertEquals(4, IeltsGrader.countWords("One  two\nthree\tfour"));

    assertEquals(0, IeltsGrader.overallBandScore(null));
    assertEquals(0, IeltsGrader.overallBandScore(Map.of()));
    Map<IeltsSkill, Integer> single = new EnumMap<>(IeltsSkill.class);
    single.put(IeltsSkill.WRITING, 65);
    assertEquals(65, IeltsGrader.overallBandScore(single));
  }

  @Test
  void offlineMistakeDetectorCatchesBigSixAndAvoidsFalsePositivesOnCleanEssay() {
    assertTrue(IeltsMistake.detectOfflineWritingMistakes("", true).isEmpty());
    assertTrue(IeltsMistake.detectOfflineWritingMistakes(null, false).isEmpty());

    String cleanEssay =
        "The chart illustrates regular physical activity among Australian men and women in 2010. "
            + "Overall, women were consistently more active than men in almost every age bracket, "
            + "whereas young men aged 15 to 24 recorded a higher participation rate than their female peers.";
    assertTrue(
        IeltsMistake.detectOfflineWritingMistakes(cleanEssay, true).isEmpty(),
        "Clean Task 1 essay should not trigger false positives");

    String buggyEssay =
        "Firstly, i think sociaty should to protect busieness. "
            + "In addiction, Its clear that milk will done in factories.";
    List<IeltsMistake> found = IeltsMistake.detectOfflineWritingMistakes(buggyEssay, true);
    assertTrue(found.size() >= 4, "Expected >=4 Big-6 errors, got " + found.size());
  }

  @Test
  void dailyPlanHandlesPreStartExamDayAndPostExamDatesSafely() {
    IeltsDailyPlan.DayPlan before = IeltsDailyPlan.forDate(LocalDate.of(2026, 11, 1));
    IeltsDailyPlan.DayPlan examDay = IeltsDailyPlan.forDate(LocalDate.of(2026, 12, 29));
    IeltsDailyPlan.DayPlan after = IeltsDailyPlan.forDate(LocalDate.of(2027, 2, 1));

    assertEquals(5, before.day());
    assertEquals("2026-12-29", examDay.isoDate());
    assertEquals("2026-12-29", after.isoDate());
    assertEquals(0L, IeltsDailyPlan.daysUntilExam(LocalDate.of(2026, 12, 29)));
    assertTrue(IeltsDailyPlan.daysUntilExam(LocalDate.of(2026, 12, 30)) < 0L);
  }

  @Test
  void task1ChartAndWritingPacingHandleNullUnknownAndExtremeTiers() {
    assertNull(IeltsTask1Chart.forPrompt(null));
    assertNull(IeltsTask1Chart.forPrompt(""));
    assertNull(IeltsTask1Chart.forPrompt("unknown-id"));
    assertEquals("", IeltsTask1Chart.stripDataBlock(null));
    assertEquals(
        "Describe the chart.",
        IeltsTask1Chart.stripDataBlock("Describe the chart.\r\n\r\nDATA (test):\nA | 1"));

    IeltsWritingPacing.Rule low = IeltsWritingPacing.forExam(-5, true, true);
    IeltsWritingPacing.Rule high = IeltsWritingPacing.forExam(99, false, true);
    assertEquals(30, low.minWords());
    assertEquals(250, high.minWords());

    IeltsCancelPenalty.Penalty clampedLow = IeltsCancelPenalty.forTier(-3, false);
    IeltsCancelPenalty.Penalty clampedBoss = IeltsCancelPenalty.forTier(1, true);
    assertEquals(4.0F, clampedLow.damage());
    assertEquals(14.0F, clampedBoss.damage());
  }

  @Test
  void bossExamSafelyHandlesNullsAndEmptyStageMaps() {
    assertFalse(IeltsBossExam.isFullExamBoss(null));
    assertFalse(IeltsBossExam.isBossExam(null, 1));
    assertFalse(IeltsBossExam.isBossExam("minecraft:zombie", 2));
    assertEquals(0, IeltsBossExam.overallBand(null));
    assertEquals(0, IeltsBossExam.overallBand(Map.of()));
    assertEquals("", IeltsBossExam.formatBreakdown(List.of(), Map.of()));
  }
}
