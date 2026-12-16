package com.spelllearn.mod.learning.api;

/** Adapter boundary: Minecraft entity ids are converted to strings outside the core. */
public interface MobGradeService {
  MobGrade grade(String mobId);
}
