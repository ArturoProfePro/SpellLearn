package com.freestyle.mod.learning.core;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Per-player program assignment. An empty set means both/all tracks are available (the default,
 * backwards-compatible behavior); otherwise only the listed tracks are synced and usable.
 */
public final class LearningProgram {
  public static final String BOTH = "both";

  private LearningProgram() {}

  public static boolean allows(Set<String> assignedTracks, String track) {
    if (assignedTracks == null || assignedTracks.isEmpty()) {
      return true;
    }
    return track != null && assignedTracks.contains(track);
  }

  public static Optional<Set<String>> parse(String raw, Collection<String> knownTracks) {
    if (raw == null || raw.isBlank()) {
      return Optional.of(Set.of());
    }
    String normalized = raw.strip().toLowerCase(Locale.ROOT);
    if (BOTH.equals(normalized) || "all".equals(normalized)) {
      return Optional.of(Set.of());
    }
    if (knownTracks != null && knownTracks.contains(normalized)) {
      return Optional.of(Set.of(normalized));
    }
    return Optional.empty();
  }

  public static String describe(Set<String> assignedTracks) {
    if (assignedTracks == null || assignedTracks.isEmpty()) {
      return BOTH;
    }
    List<String> sorted = assignedTracks.stream().sorted().toList();
    return String.join(",", sorted);
  }

  public static String resolveActive(
      Set<String> assignedTracks, String currentActive, Collection<String> orderedTracks) {
    if (allows(assignedTracks, currentActive)) {
      return currentActive;
    }
    if (orderedTracks != null) {
      for (String track : orderedTracks) {
        if (allows(assignedTracks, track)) {
          return track;
        }
      }
    }
    return currentActive;
  }
}
