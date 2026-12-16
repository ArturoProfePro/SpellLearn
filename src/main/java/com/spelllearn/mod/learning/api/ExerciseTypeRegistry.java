package com.spelllearn.mod.learning.api;

import java.util.LinkedHashMap;
import java.util.Map;

/** Type registry with duplicate protection. Intentionally has no Minecraft dependency. */
public final class ExerciseTypeRegistry {
  private final Map<String, ExerciseType<?, ?>> types = new LinkedHashMap<>();

  public void register(ExerciseType<?, ?> type) {
    if (type == null || type.id() == null || type.id().isBlank()) {
      throw new IllegalArgumentException("exercise type id is required");
    }
    if (this.types.putIfAbsent(type.id(), type) != null) {
      throw new IllegalArgumentException("duplicate exercise type: " + type.id());
    }
  }

  public ExerciseType<?, ?> get(String id) {
    return this.types.get(id);
  }

  public int size() {
    return this.types.size();
  }

  public Map<String, ExerciseType<?, ?>> snapshot() {
    return Map.copyOf(this.types);
  }
}
