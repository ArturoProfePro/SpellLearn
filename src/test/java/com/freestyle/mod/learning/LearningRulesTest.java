package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.core.LearningRules;
import com.freestyle.mod.learning.core.TrackState;
import com.freestyle.mod.learning.core.WordStat;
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
    assertEquals(103L, stat.nextDay);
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
  void dailyRefreshOnlyWhenStateBelongsToAnOlderDay() {
    TrackState fresh = new TrackState();
    assertFalse(LearningRules.needsDailyRefresh(fresh, 100L));
    fresh.day = 100L;
    assertFalse(LearningRules.needsDailyRefresh(fresh, 100L));
    assertTrue(LearningRules.needsDailyRefresh(fresh, 101L));
    assertFalse(LearningRules.needsDailyRefresh(null, 101L));
  }
}
