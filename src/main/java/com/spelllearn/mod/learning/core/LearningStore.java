package com.spelllearn.mod.learning.core;

import java.util.UUID;

/** Storage boundary. NBT/JSON/SQL can be swapped without touching the learning core. */
public interface LearningStore {
  LearningProfile load(UUID playerId);

  void save(UUID playerId, LearningProfile profile);
}
