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
  public int ieltsSessionsEarned;
  public Map<String, Integer> ieltsExampleCounts = new HashMap<>();
  public Map<String, Integer> ieltsCategoryCounts = new HashMap<>();
  public java.util.Set<String> programTracks = new java.util.HashSet<>();
  public String starterSpell = "";
  public String equippedSpell = "";
  public Map<String, Integer> spellLevels = new HashMap<>();
  public String trialTrack = "";
  public String trialSpell = "";
  public int trialSuccesses;
  public int trialRequired;
  public java.util.Set<String> rewardLedger = new java.util.HashSet<>();
  public java.util.Set<String> courseDone = new java.util.HashSet<>();
  public Map<String, TrackState> tracks = new HashMap<>();

  public TrackState track(String id) {
    return this.tracks.computeIfAbsent(id, ignored -> new TrackState());
  }

  public void resetProgress() {
    this.tracks.clear();
    this.lastIeltsSessions = 0;
    this.ieltsSessionsEarned = 0;
    this.ieltsExampleCounts.clear();
    this.ieltsCategoryCounts.clear();
    this.starterSpell = "";
    this.equippedSpell = "";
    this.spellLevels.clear();
    this.courseDone.clear();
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
    if (this.equippedSpell == null) {
      this.equippedSpell = "";
    }
    if (this.equippedSpell.isBlank() && !this.starterSpell.isBlank()) {
      this.equippedSpell = this.starterSpell;
    }
    if (this.spellLevels == null) {
      this.spellLevels = new HashMap<>();
    }
    this.ieltsSessionsEarned = Math.max(0, this.ieltsSessionsEarned);
    if (this.trialTrack == null) {
      this.trialTrack = "";
    }
    if (this.trialSpell == null) {
      this.trialSpell = "";
    }
    if (this.rewardLedger == null) {
      this.rewardLedger = new java.util.HashSet<>();
    }
    if (this.courseDone == null) {
      this.courseDone = new java.util.HashSet<>();
    }
    for (Map.Entry<String, Integer> spellEntry : this.spellLevels.entrySet()) {
      String spellId = spellEntry.getKey();
      int level = spellEntry.getValue() == null ? 0 : spellEntry.getValue();
      for (int l = 2; l <= level; l++) {
        this.rewardLedger.add("skill:" + spellId + ":" + l);
      }
      if (!spellId.equals(this.starterSpell)) {
        this.rewardLedger.add("skill:" + spellId + ":1");
      }
    }
    for (Map.Entry<String, TrackState> entry : this.tracks.entrySet()) {
      String trackId = entry.getKey();
      TrackState state = entry.getValue();
      if (state.words == null) {
        state.words = new HashMap<>();
      }
      if (state.wordId == null) {
        state.wordId = "";
      }
      if (state.spellBindings == null) {
        state.spellBindings = new HashMap<>();
      }
      if (state.theoryDone == null) {
        state.theoryDone = new java.util.HashSet<>();
      }
      if (state.theoryRewarded == null) {
        state.theoryRewarded = new java.util.HashSet<>();
      }
      // Idempotent migration: already-completed theory was rewarded before this marker existed.
      state.theoryRewarded.addAll(state.theoryDone);
      for (String nodeId : state.theoryRewarded) {
        this.rewardLedger.add("theory:" + trackId + ":" + nodeId);
      }
      for (Map.Entry<String, WordStat> wordEntry : state.words.entrySet()) {
        WordStat stat = wordEntry.getValue();
        if (stat == null) {
          continue;
        }
        if (stat.streak >= 3) {
          stat.masteryRewarded = true;
        }
        if (stat.masteryRewarded) {
          this.rewardLedger.add("mastery:" + trackId + ":" + wordEntry.getKey());
        }
      }
    }
  }
}
