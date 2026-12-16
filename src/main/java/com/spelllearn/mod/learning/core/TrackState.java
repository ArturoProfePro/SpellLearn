package com.spelllearn.mod.learning.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Mutable state for one learning track (English or German). */
public final class TrackState {
  public long day = Long.MIN_VALUE;
  public String wordId = "";
  public int charges = 3;
  public long cooldownUntilMs;
  public long dailyCountDay = Long.MIN_VALUE;
  public int dailyCorrectCount;
  public int dayStreak;
  public long lastGoalMetDay = Long.MIN_VALUE;
  public Map<String, WordStat> words = new HashMap<>();
  public Map<String, String> spellBindings = new HashMap<>();
  public Set<String> theoryDone = new HashSet<>();
  public Set<String> theoryRewarded = new HashSet<>();

  public WordStat stat(String id) {
    return this.words.computeIfAbsent(id, ignored -> new WordStat());
  }
}
