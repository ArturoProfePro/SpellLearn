package com.freestyle.mod.learning.core;

import java.util.HashMap;
import java.util.Map;

/** Server-authoritative learning profile, serialized into the player's persistent NBT. */
public final class LearningProfile {
  public static final int VERSION = 1;

  public int version = VERSION;
  public String activeTrack = "en";
  public boolean debug;
  public int lastIeltsSessions;
  public Map<String, Integer> ieltsExampleCounts = new HashMap<>();
  public Map<String, Integer> ieltsCategoryCounts = new HashMap<>();
  public java.util.Set<String> programTracks = new java.util.HashSet<>();
  public String starterSpell = "";
  public Map<String, Integer> spellLevels = new HashMap<>();
  public String trialTrack = "";
  public String trialSpell = "";
  public int trialSuccesses;
  public int trialRequired;
  public Map<String, TrackState> tracks = new HashMap<>();

  public TrackState track(String id) {
    return this.tracks.computeIfAbsent(id, ignored -> new TrackState());
  }

  public void resetProgress() {
    this.tracks.clear();
    this.lastIeltsSessions = 0;
    this.ieltsExampleCounts.clear();
    this.ieltsCategoryCounts.clear();
    this.starterSpell = "";
    this.spellLevels.clear();
    this.clearTrial();
  }

  public int spellLevel(String spellId) {
    return spellId == null ? 0 : this.spellLevels.getOrDefault(spellId, 0);
  }

  public void clearTrial() {
    this.trialTrack = "";
    this.trialSpell = "";
    this.trialSuccesses = 0;
    this.trialRequired = 0;
  }

  public void ensure() {
    if (this.activeTrack == null || this.activeTrack.isBlank()) {
      this.activeTrack = "en";
    }
    if (this.tracks == null) {
      this.tracks = new HashMap<>();
    }
    if (this.ieltsExampleCounts == null) {
      this.ieltsExampleCounts = new HashMap<>();
    }
    if (this.ieltsCategoryCounts == null) {
      this.ieltsCategoryCounts = new HashMap<>();
    }
    if (this.programTracks == null) {
      this.programTracks = new java.util.HashSet<>();
    }
    if (this.starterSpell == null) {
      this.starterSpell = "";
    }
    if (this.spellLevels == null) {
      this.spellLevels = new HashMap<>();
    }
    if (this.trialTrack == null) {
      this.trialTrack = "";
    }
    if (this.trialSpell == null) {
      this.trialSpell = "";
    }
    for (TrackState state : this.tracks.values()) {
      if (state.words == null) {
        state.words = new HashMap<>();
      }
      if (state.wordId == null) {
        state.wordId = "";
      }
      if (state.theoryDone == null) {
        state.theoryDone = new java.util.HashSet<>();
      }
    }
  }
}
