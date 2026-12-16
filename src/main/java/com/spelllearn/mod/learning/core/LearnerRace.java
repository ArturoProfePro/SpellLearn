package com.spelllearn.mod.learning.core;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Permanent learning identity chosen once when the player first enters a world. A race is the only
 * authority over which learning domains exist for that player; the choice can never be changed and
 * disallowed domains are physically dropped from the profile (hard encapsulation).
 */
public enum LearnerRace {
  EN("en", List.of("en"), "en"),
  DE("de", List.of("de"), "de"),
  BOTH("both", List.of("en", "de"), "en");

  private final String id;
  private final List<String> tracks;
  private final String defaultActiveTrack;

  LearnerRace(String id, List<String> tracks, String defaultActiveTrack) {
    this.id = id;
    this.tracks = List.copyOf(tracks);
    this.defaultActiveTrack = defaultActiveTrack;
  }

  public String id() {
    return this.id;
  }

  public List<String> tracks() {
    return this.tracks;
  }

  public String defaultActiveTrack() {
    return this.defaultActiveTrack;
  }

  public String nameKey() {
    return "spelllearn.race." + this.id + ".name";
  }

  public String descriptionKey() {
    return "spelllearn.race." + this.id + ".desc";
  }

  public boolean allowsTrack(String track) {
    return track != null && this.tracks.contains(track);
  }

  /** Game mode for combat/exams: EN = IELTS, DE = Deutsch B1→B2, BOTH follows active track. */
  public String examMode(String activeTrack) {
    if (this == EN) {
      return "en";
    }
    if (this == DE) {
      return "de";
    }
    return "de".equals(activeTrack) ? "de" : "en";
  }

  public static Optional<LearnerRace> parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return Optional.empty();
    }
    String normalized = raw.strip().toLowerCase(Locale.ROOT);
    for (LearnerRace race : values()) {
      if (race.id.equals(normalized)) {
        return Optional.of(race);
      }
    }
    return Optional.empty();
  }
}
