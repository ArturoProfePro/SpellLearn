package com.spelllearn.mod.learning.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Test/in-memory implementation of the storage boundary. */
public final class InMemoryLearningStore implements LearningStore {
  private final Map<UUID, LearningProfile> profiles = new HashMap<>();

  @Override
  public LearningProfile load(UUID playerId) {
    return this.profiles.computeIfAbsent(playerId, ignored -> new LearningProfile());
  }

  @Override
  public void save(UUID playerId, LearningProfile profile) {
    this.profiles.put(playerId, profile);
  }

  public int size() {
    return this.profiles.size();
  }
}
