package com.spelllearn.mod.learning.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Encapsulated English/IELTS learning state; unreachable for non-English races. */
public final class EnglishDomain {
  private TrackState track = new TrackState();
  private int lastIeltsSessions;
  private int ieltsSessionsEarned;
  private Map<String, Integer> ieltsExampleCounts = new HashMap<>();
  private Map<String, Integer> ieltsCategoryCounts = new HashMap<>();

  public EnglishDomain() {}

  public TrackState track() {
    return this.track;
  }

  public int lastIeltsSessions() {
    return this.lastIeltsSessions;
  }

  public int ieltsSessionsEarned() {
    return this.ieltsSessionsEarned;
  }

  public Map<String, Integer> ieltsExampleCounts() {
    return Collections.unmodifiableMap(this.ieltsExampleCounts);
  }

  public Map<String, Integer> ieltsCategoryCounts() {
    return Collections.unmodifiableMap(this.ieltsCategoryCounts);
  }

  /** Atomically updates the IELTS import snapshot for this domain only. */
  public void updateIelts(
      int lastSessions,
      int newSessions,
      Map<String, Integer> exampleCounts,
      Map<String, Integer> categoryCounts) {
    this.lastIeltsSessions = Math.max(0, lastSessions);
    this.ieltsSessionsEarned = Math.max(0, this.ieltsSessionsEarned + Math.max(0, newSessions));
    this.ieltsExampleCounts =
        exampleCounts == null ? new HashMap<>() : new HashMap<>(exampleCounts);
    this.ieltsCategoryCounts =
        categoryCounts == null ? new HashMap<>() : new HashMap<>(categoryCounts);
  }

  void ensure() {
    if (this.track == null) {
      this.track = new TrackState();
    }
    if (this.ieltsExampleCounts == null) {
      this.ieltsExampleCounts = new HashMap<>();
    }
    if (this.ieltsCategoryCounts == null) {
      this.ieltsCategoryCounts = new HashMap<>();
    }
    this.lastIeltsSessions = Math.max(0, this.lastIeltsSessions);
    this.ieltsSessionsEarned = Math.max(0, this.ieltsSessionsEarned);
  }

  void legacy(
      TrackState track,
      int lastSessions,
      int earnedSessions,
      Map<String, Integer> exampleCounts,
      Map<String, Integer> categoryCounts) {
    this.track = track == null ? new TrackState() : track;
    this.lastIeltsSessions = Math.max(0, lastSessions);
    this.ieltsSessionsEarned = Math.max(0, earnedSessions);
    this.ieltsExampleCounts =
        exampleCounts == null ? new HashMap<>() : new HashMap<>(exampleCounts);
    this.ieltsCategoryCounts =
        categoryCounts == null ? new HashMap<>() : new HashMap<>(categoryCounts);
  }

  void resetProgress() {
    this.track = new TrackState();
    this.lastIeltsSessions = 0;
    this.ieltsSessionsEarned = 0;
    this.ieltsExampleCounts.clear();
    this.ieltsCategoryCounts.clear();
  }
}
