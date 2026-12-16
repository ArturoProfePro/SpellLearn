package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.core.LearningRules;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.core.WordStat;
import org.junit.jupiter.api.Test;

class LearningRulesTest {
  @Test
  void successAddsChargesButNeverExceedsCap() {
    TrackState state = new TrackState();
    state.charges = 4;
    WordStat stat = new WordStat();
    LearningRules.applyCorrect(state, stat, 100L);

    assertEquals(5, state.charges);
    assertEquals(1, stat.correct);
    assertEquals(1, stat.streak);
    assertEquals(101L, stat.nextDay);
    assertEquals(100L, stat.lastCorrectDay);
  }

  @Test
  void streakGrowsAtMostOncePerCalendarDay() {
    TrackState state = new TrackState();
    WordStat stat = new WordStat();
    LearningRules.applyCorrect(state, stat, 100L);
    assertEquals(1, stat.streak);
    LearningRules.applyCorrect(state, stat, 100L);
    assertEquals(1, stat.streak, "same-day repeats must not inflate mastery");
    LearningRules.applyCorrect(state, stat, 101L);
    assertEquals(2, stat.streak);
    assertEquals(104L, stat.nextDay);
    LearningRules.applyCorrect(state, stat, 104L);
    assertEquals(3, stat.streak);
    assertEquals(110L, stat.nextDay);
    assertEquals(1L, LearningRules.intervalDays(1));
    assertEquals(3L, LearningRules.intervalDays(2));
    assertEquals(6L, LearningRules.intervalDays(3));
    assertEquals(14L, LearningRules.intervalDays(9));
  }

  @Test
  void earlyBonusRepeatDoesNotAdvanceStreakOrNextReview() {
    TrackState state = new TrackState();
    WordStat stat = new WordStat();
    stat.correct = 1;
    stat.streak = 1;
    stat.nextDay = 110L;
    stat.lastStreakDay = 100L;
    LearningRules.applyCorrect(state, stat, 105L);
    assertEquals(2, stat.correct);
    assertEquals(1, stat.streak, "early fallback practice must not manufacture mastery");
    assertEquals(110L, stat.nextDay);
    assertEquals(105L, stat.lastCorrectDay);
  }

  @Test
  void wrongAnswerNeverMakesChargesNegativeAndResetsStreak() {
    TrackState state = new TrackState();
    state.charges = 0;
    WordStat stat = new WordStat();
    stat.streak = 4;
    LearningRules.applyWrong(state, stat, 200L);

    assertEquals(0, state.charges);
    assertEquals(1, stat.wrong);
    assertEquals(0, stat.streak);
    assertEquals(201L, stat.nextDay);
    assertEquals(200L, stat.lastWrongDay);
  }

  @Test
  void cooldownAndEmptyChargesBlockCasting() {
    TrackState state = new TrackState();
    state.charges = 1;
    state.cooldownUntilMs = 5_000L;

    assertFalse(LearningRules.canCast(state, 4_999L));
    assertTrue(LearningRules.canCast(state, 5_000L), "cooldown expires at its deadline");
    assertTrue(LearningRules.canCast(state, 5_001L));

    assertTrue(LearningRules.spendCharge(state));
    assertEquals(0, state.charges);
    assertFalse(LearningRules.spendCharge(state));
  }

  @Test
  void markingCooldownIsSafeWithNegativeValues() {
    TrackState state = new TrackState();
    LearningRules.markCooldown(state, 1_000L, -50);
    assertEquals(1_000L, state.cooldownUntilMs);
  }

  @Test
  void beginCastSpendsChargeAndMarksCooldownAtomically() {
    TrackState state = new TrackState();
    state.charges = 1;
    assertTrue(LearningRules.beginCast(state, 1_000L, 7_000));
    assertEquals(0, state.charges);
    assertEquals(8_000L, state.cooldownUntilMs);
    assertFalse(LearningRules.beginCast(state, 8_000L, 7_000));
    assertEquals(0, state.charges);
  }

  @Test
  void rejectedBeginCastKeepsChargesAndCooldown() {
    TrackState state = new TrackState();
    state.charges = 3;
    state.cooldownUntilMs = 5_000L;
    assertFalse(LearningRules.beginCast(state, 4_000L, 7_000));
    assertEquals(3, state.charges);
    assertEquals(5_000L, state.cooldownUntilMs);
  }

  @Test
  void cooldownRemainingIsClampedAtZero() {
    TrackState state = new TrackState();
    state.cooldownUntilMs = 5_000L;
    assertEquals(5_000L, LearningRules.cooldownRemainingMs(state, 0L));
    assertEquals(0L, LearningRules.cooldownRemainingMs(state, 5_000L));
    assertEquals(0L, LearningRules.cooldownRemainingMs(state, 9_000L));
    assertEquals(0L, LearningRules.cooldownRemainingMs(null, 0L));
  }

  @Test
  void dailyGoalFiresOnceAndBuildsDayStreak() {
    TrackState state = new TrackState();
    assertEquals(0, LearningRules.dailyCorrect(state, 10L));
    for (int i = 0; i < 7; i++) {
      assertFalse(LearningRules.recordDailyCorrect(state, "en", 10L));
    }
    assertTrue(LearningRules.recordDailyCorrect(state, "en", 10L));
    assertEquals(1, state.dayStreak);
    assertFalse(LearningRules.recordDailyCorrect(state, "en", 10L));
    assertEquals(9, LearningRules.dailyCorrect(state, 10L));
    assertEquals(0, LearningRules.dailyCorrect(state, 11L));

    for (int i = 0; i < 7; i++) {
      assertFalse(LearningRules.recordDailyCorrect(state, "en", 11L));
    }
    assertTrue(LearningRules.recordDailyCorrect(state, "en", 11L));
    assertEquals(2, state.dayStreak);
    for (int i = 0; i < 5; i++) {
      LearningRules.recordDailyCorrect(state, "de", 15L);
    }
    assertEquals(1, state.dayStreak, "missing a day resets the streak");
    assertEquals(5, LearningRules.dailyGoal("de"));
  }

  @Test
  void dailyRefreshOnlyWhenStateBelongsToAnOlderDay() {
    TrackState fresh = new TrackState();
    assertFalse(LearningRules.needsDailyRefresh(fresh, 100L));
    fresh.day = 100L;
    assertFalse(LearningRules.needsDailyRefresh(fresh, 100L));
    assertTrue(LearningRules.needsDailyRefresh(fresh, 101L));
    assertFalse(LearningRules.needsDailyRefresh(null, 101L));
  }
}
