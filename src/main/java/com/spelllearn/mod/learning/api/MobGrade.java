package com.spelllearn.mod.learning.api;

import java.util.List;

/** Read-only mob grading result. No entity wrapper or new mob behaviour is implied. */
public record MobGrade(
    String mobId,
    MobRole role,
    ThreatGrade threat,
    int powerScore,
    boolean boss,
    List<String> reasons) {
  public MobGrade {
    reasons = List.copyOf(reasons);
  }

  public boolean isKeyProgression() {
    return this.role == MobRole.KEY_PROGRESSION;
  }
}
