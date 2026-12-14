package com.freestyle.mod.learning.core;

/**
 * Pure rules shared by the server flow and tests. Keeps balance constraints out of event handlers.
 */
public final class LearningRules {
  public static final int MAX_CHARGES = 5;
  public static final int START_CHARGES = 3;

  private LearningRules() {}

  public static void applyCorrect(TrackState state, WordStat stat, long day) {
    stat.correct++;
    stat.streak++;
    stat.lastDay = day;
    stat.nextDay = day + Math.min(14L, 1L + stat.streak * 2L);
    state.charges = Math.min(MAX_CHARGES, state.charges + 2);
  }

  public static void applyWrong(TrackState state, WordStat stat, long day) {
    stat.wrong++;
    stat.streak = 0;
    stat.lastDay = day;
    stat.nextDay = day + 1L;
    state.charges = Math.max(0, state.charges - 1);
  }

  public static boolean canCast(TrackState state, long nowMs) {
    return state.charges > 0 && state.cooldownUntilMs <= nowMs;
  }

  public static boolean spendCharge(TrackState state) {
    if (state.charges <= 0) {
      return false;
    }
    state.charges--;
    return true;
  }

  public static void markCooldown(TrackState state, long nowMs, int cooldownMs) {
    state.cooldownUntilMs = nowMs + Math.max(0, cooldownMs);
  }

  public static long cooldownRemainingMs(TrackState state, long nowMs) {
    if (state == null) {
      return 0L;
    }
    return Math.max(0L, state.cooldownUntilMs - nowMs);
  }

  public static boolean needsDailyRefresh(TrackState state, long today) {
    return state != null && state.day != Long.MIN_VALUE && state.day != today;
  }

  /**
   * Atomically starts a paid quick cast. Returns false without spending a charge or touching the
   * existing cooldown when the player cannot cast yet.
   */
  public static boolean beginCast(TrackState state, long nowMs, int cooldownMs) {
    if (!canCast(state, nowMs) || !spendCharge(state)) {
      return false;
    }
    markCooldown(state, nowMs, cooldownMs);
    return true;
  }
}
