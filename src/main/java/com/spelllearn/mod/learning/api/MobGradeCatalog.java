package com.spelllearn.mod.learning.api;

import java.util.List;

/** Curated debug/codex list; it does not add or wrap entities. */
public final class MobGradeCatalog {
  private static final List<String> KNOWN =
      List.of(
          "ender_dragon",
          "warden",
          "wither",
          "elder_guardian",
          "iron_golem",
          "ravager",
          "blaze",
          "enderman",
          "zombie",
          "chicken");

  private MobGradeCatalog() {}

  public static List<MobGrade> knownGrades(MobGradeService service) {
    return KNOWN.stream().map(service::grade).toList();
  }

  public static List<String> knownIds() {
    return KNOWN;
  }
}
