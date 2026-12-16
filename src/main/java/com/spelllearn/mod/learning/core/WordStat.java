package com.spelllearn.mod.learning.core;

/** Per-word evidence. Kept deliberately small; the full attempt log can come later. */
public final class WordStat {
  public int correct;
  public int wrong;
  public int streak;
  public long lastDay = Long.MIN_VALUE;
  public long lastCorrectDay = Long.MIN_VALUE;
  public long lastWrongDay = Long.MIN_VALUE;
  public long lastStreakDay = Long.MIN_VALUE;
  public long nextDay = Long.MIN_VALUE;
  public boolean masteryRewarded;
}
