package com.freestyle.mod.learning.core;

import java.util.HashMap;
import java.util.Map;

/** Mutable state for one learning track (English or German). */
public final class TrackState {
  public long day = Long.MIN_VALUE;
  public String wordId = "";
  public int charges = 3;
  public long cooldownUntilMs;
  public Map<String, WordStat> words = new HashMap<>();

  public WordStat stat(String id) {
    return this.words.computeIfAbsent(id, ignored -> new WordStat());
  }
}
