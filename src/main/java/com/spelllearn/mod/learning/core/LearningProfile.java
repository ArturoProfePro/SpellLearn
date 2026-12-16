package com.spelllearn.mod.learning.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Server-authoritative learning profile, serialized into the player's persistent NBT.
 *
 * <p>The profile is split into fully encapsulated {@link EnglishDomain} and {@link GermanDomain}
 * objects. A player's {@link LearnerRace} is chosen once on first world entry and permanently binds
 * the allowed domains; disallowed domain objects are cleared and then unreachable.
 */
public final class LearningProfile {
  public static final int VERSION = 2;

  public int version = VERSION;
  private String race = "";
  public boolean debug;
  private String activeTrack = "en";
  private EnglishDomain english = new EnglishDomain();
  private GermanDomain german = new GermanDomain();
  private Set<String> rewardLedger = new HashSet<>();

  public LearnerRace chosenRace() {
    return LearnerRace.parse(this.race).orElse(null);
  }

  public String raceId() {
    return this.race == null ? "" : this.race;
  }

  public boolean raceChosen() {
    return this.chosenRace() != null;
  }

  /** Hard-locks the race once and physically removes every disallowed learning domain. */
  public boolean chooseRace(LearnerRace chosen) {
    if (chosen == null || this.raceChosen()) {
      return false;
    }
    if (chosen.allowsTrack("en")) {
      if (this.english == null) {
        this.english = new EnglishDomain();
      }
      this.english.ensure();
    } else {
      this.english = null;
    }
    if (chosen.allowsTrack("de")) {
      if (this.german == null) {
        this.german = new GermanDomain();
      }
      this.german.ensure();
    } else {
      this.german = null;
    }
    this.race = chosen.id();
    this.activeTrack = chosen.defaultActiveTrack();
    if (this.rewardLedger == null) {
      this.rewardLedger = new HashSet<>();
    }
    this.rewardLedger.removeIf(
        key -> {
          String track = rewardTrack(key);
          return track != null && !chosen.allowsTrack(track);
        });
    this.ensure();
    return true;
  }

  public boolean allowsTrack(String track) {
    LearnerRace chosen = this.chosenRace();
    return chosen != null && chosen.allowsTrack(track);
  }

  /** Active track for the chosen race; empty until a race is chosen. */
  public String activeTrack() {
    LearnerRace chosen = this.chosenRace();
    if (chosen == null) {
      return "";
    }
    if (chosen == LearnerRace.EN) {
      return "en";
    }
    if (chosen == LearnerRace.DE) {
      return "de";
    }
    return chosen.allowsTrack(this.activeTrack) ? this.activeTrack : chosen.defaultActiveTrack();
  }

  public boolean setActiveTrack(String track) {
    LearnerRace chosen = this.chosenRace();
    if (chosen != LearnerRace.BOTH || !chosen.allowsTrack(track)) {
      return false;
    }
    this.activeTrack = track;
    return true;
  }

  public EnglishDomain english() {
    return this.allowsTrack("en") ? this.english : null;
  }

  public GermanDomain german() {
    return this.allowsTrack("de") ? this.german : null;
  }

  EnglishDomain rawEnglish() {
    return this.english;
  }

  void rawEnglish(EnglishDomain domain) {
    this.english = domain;
  }

  GermanDomain rawGerman() {
    return this.german;
  }

  void rawGerman(GermanDomain domain) {
    this.german = domain;
  }

  void rawRace(String raceId) {
    this.race = raceId == null ? "" : raceId;
  }

  void rawRewards(Set<String> rewards) {
    this.rewardLedger = rewards == null ? new HashSet<>() : new HashSet<>(rewards);
  }

  /** Returns the allowed domain track state; null when the race is not chosen or disallows it. */
  public TrackState track(String id) {
    if (!this.allowsTrack(id)) {
      return null;
    }
    return "en".equals(id) ? this.english.track() : this.german.track();
  }

  /**
   * Race-scoped reward ledger: rewards from one learning domain can never be claimed by another.
   */
  public boolean grantReward(String key) {
    if (key == null || key.isBlank() || !this.raceChosen()) {
      return false;
    }
    String track = rewardTrack(key);
    if (track == null || !this.allowsTrack(track)) {
      return false;
    }
    if (this.rewardLedger == null) {
      this.rewardLedger = new HashSet<>();
    }
    return this.rewardLedger.add(key);
  }

  public boolean hasReward(String key) {
    return this.rewardLedger != null && this.rewardLedger.contains(key);
  }

  public Set<String> rewards() {
    return this.rewardLedger == null ? Set.of() : Collections.unmodifiableSet(this.rewardLedger);
  }

  /** Explicit test/debug hook: clears the locked race so onboarding can be tested again. */
  public void debugResetRace() {
    this.race = "";
    this.activeTrack = "en";
    this.english = new EnglishDomain();
    this.german = new GermanDomain();
    this.ensure();
  }

  /** Explicit test/debug hook: forces a fresh race binding without the onboarding screen. */
  public boolean debugSetRace(LearnerRace chosen) {
    if (chosen == null) {
      return false;
    }
    this.debugResetRace();
    return this.chooseRace(chosen);
  }

  public void resetProgress() {
    LearnerRace chosen = this.chosenRace();
    if (chosen != null) {
      if (chosen.allowsTrack("en") && this.english != null) {
        this.english.resetProgress();
      }
      if (chosen.allowsTrack("de") && this.german != null) {
        this.german.resetProgress();
      }
    } else {
      if (this.english != null) {
        this.english.resetProgress();
      }
      if (this.german != null) {
        this.german.resetProgress();
      }
    }
    // Race, active track, debug flag and the reward ledger survive a progress reset.
  }

  public void ensure() {
    this.version = VERSION;
    if (this.race == null) {
      this.race = "";
    }
    LearnerRace chosen = this.chosenRace();
    if (!this.race.isBlank() && chosen == null) {
      this.race = "";
    }
    if (this.rewardLedger == null) {
      this.rewardLedger = new HashSet<>();
    }
    if (chosen != null) {
      if (chosen.allowsTrack("en")) {
        if (this.english == null) {
          this.english = new EnglishDomain();
        }
        this.english.ensure();
      } else {
        this.english = null;
      }
      if (chosen.allowsTrack("de")) {
        if (this.german == null) {
          this.german = new GermanDomain();
        }
        this.german.ensure();
      } else {
        this.german = null;
      }
      if (chosen != LearnerRace.BOTH || !chosen.allowsTrack(this.activeTrack)) {
        this.activeTrack = chosen.defaultActiveTrack();
      }
      this.rewardLedger.removeIf(
          key -> {
            String track = rewardTrack(key);
            return track != null && !chosen.allowsTrack(track);
          });
    } else {
      if (this.english != null) {
        this.english.ensure();
      }
      if (this.german != null) {
        this.german.ensure();
      }
      this.activeTrack = "en";
    }
    this.ensureDomainState("en", this.english);
    this.ensureDomainState("de", this.german);
  }

  private void ensureDomainState(String trackId, Object domain) {
    if (domain == null) {
      return;
    }
    TrackState state;
    if (domain instanceof EnglishDomain en) {
      state = en.track();
    } else if (domain instanceof GermanDomain de) {
      state = de.track();
    } else {
      return;
    }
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
      state.theoryDone = new HashSet<>();
    }
    if (state.theoryRewarded == null) {
      state.theoryRewarded = new HashSet<>();
    }
    state.theoryRewarded.addAll(state.theoryDone);
    for (String nodeId : state.theoryRewarded) {
      this.rewardLedger.add("theory:" + trackId + ":" + nodeId);
    }
    for (Map.Entry<String, WordStat> entry : state.words.entrySet()) {
      WordStat stat = entry.getValue();
      if (stat == null) {
        continue;
      }
      if (stat.streak >= 3) {
        stat.masteryRewarded = true;
      }
      if (stat.masteryRewarded) {
        this.rewardLedger.add("mastery:" + trackId + ":" + entry.getKey());
      }
    }
  }

  private static String rewardTrack(String key) {
    if (key == null) {
      return null;
    }
    String[] parts = key.split(":", 3);
    if (parts.length < 2) {
      return null;
    }
    String kind = parts[0];
    if ("recall".equals(kind)
        || "mastery".equals(kind)
        || "goal".equals(kind)
        || "theory".equals(kind)
        || "spellcast".equals(kind)
        || "course".equals(kind)
        || "exam".equals(kind)) {
      return parts[1];
    }
    return null;
  }
}
