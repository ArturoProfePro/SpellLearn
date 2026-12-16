package com.spelllearn.mod.learning.core;

/**
 * Pure rules shared by the server flow and tests. Keeps balance constraints out of event handlers.
 */
public final class LearningRules {
  public static final int MAX_CHARGES = 5;
  public static final int START_CHARGES = 3;

  private LearningRules() {}

  public static void applyCorrect(TrackState state, WordStat stat, long day) {
    recordEvidenceCorrect(stat, day);
    state.charges = Math.min(MAX_CHARGES, state.charges + 2);
  }

  /**
   * Updates word evidence only (no charges): streak and next review advance only when the word was
   * actually due, so early bonus repeats cannot manufacture mastery ahead of schedule.
   */
  public static void recordEvidenceCorrect(WordStat stat, long day) {
    stat.correct++;
    boolean due = stat.nextDay == Long.MIN_VALUE || stat.nextDay <= day;
    if (due && stat.lastStreakDay != day) {
      stat.streak++;
      stat.lastStreakDay = day;
      stat.nextDay = day + intervalDays(stat.streak);
    }
    stat.lastDay = day;
    stat.lastCorrectDay = day;
  }

  /** SM-2 lite interval tuned for a 14-day exam sprint and long-term maintenance. */
  public static long intervalDays(int streak) {
    if (streak <= 0) {
      return 1L;
    }
    return switch (streak) {
      case 1 -> 1L;
      case 2 -> 3L;
      case 3 -> 6L;
      case 4 -> 9L;
      case 5 -> 12L;
      default -> 14L;
    };
  }

  public static void applyWrong(TrackState state, WordStat stat, long day) {
    recordEvidenceWrong(stat, day);
    state.charges = Math.max(0, state.charges - 1);
  }

  public static void recordEvidenceWrong(WordStat stat, long day) {
    stat.wrong++;
    stat.streak = 0;
    stat.lastStreakDay = Long.MIN_VALUE;
    stat.lastDay = day;
    stat.lastWrongDay = day;
    stat.nextDay = day + 1L;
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

  public static int dailyGoal(String trackId) {
    return "en".equals(trackId) ? 8 : 5;
  }

  public static int dailyCorrect(TrackState state, long day) {
    return state != null && state.dailyCountDay == day ? state.dailyCorrectCount : 0;
  }

  /**
   * Records one successful recall for today's goal. Returns true exactly once on the attempt that
   * completes the daily goal, updating the day streak.
   */
  public static boolean recordDailyCorrect(TrackState state, String trackId, long day) {
    if (state == null) {
      return false;
    }
    if (state.dailyCountDay != day) {
      state.dailyCountDay = day;
      state.dailyCorrectCount = 0;
    }
    state.dailyCorrectCount++;
    int goal = dailyGoal(trackId);
    if (state.dailyCorrectCount >= goal && state.lastGoalMetDay != day) {
      boolean continued = state.lastGoalMetDay == day - 1 && state.dayStreak > 0;
      state.dayStreak = continued ? state.dayStreak + 1 : 1;
      state.lastGoalMetDay = day;
      return true;
    }
    return false;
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
