package com.spelllearn.mod.learning.api;

import java.util.List;

/** Stable role/power table for the MVP. Later a Minecraft adapter can add live attribute data. */
public final class DefaultMobGrades implements MobGradeService {
  private static final String MC = "minecraft:";

  @Override
  public MobGrade grade(String mobId) {
    String id = normalize(mobId);
    return switch (id) {
      case MC + "ender_dragon" ->
          new MobGrade(
              id,
              MobRole.KEY_PROGRESSION,
              ThreatGrade.S,
              100,
              true,
              List.of("endgame progression", "boss", "flight/area control"));
      case MC + "warden" ->
          new MobGrade(
              id,
              MobRole.BOSS,
              ThreatGrade.S,
              96,
              true,
              List.of("boss", "sonic damage", "darkness"));
      case MC + "wither" ->
          new MobGrade(
              id, MobRole.BOSS, ThreatGrade.S, 92, true, List.of("boss", "ranged", "destructive"));
      case MC + "elder_guardian" ->
          new MobGrade(
              id,
              MobRole.BOSS,
              ThreatGrade.A,
              80,
              true,
              List.of("boss", "underwater", "mining fatigue"));
      case MC + "iron_golem" ->
          new MobGrade(
              id,
              MobRole.STRONG,
              ThreatGrade.A,
              72,
              false,
              List.of("high health", "high melee damage", "knockback"));
      case MC + "ravager" ->
          new MobGrade(
              id, MobRole.ELITE, ThreatGrade.A, 68, false, List.of("high health", "charge attack"));
      case MC + "blaze" ->
          new MobGrade(
              id,
              MobRole.KEY_PROGRESSION,
              ThreatGrade.B,
              54,
              false,
              List.of("nether progression", "ranged fire"));
      case MC + "enderman" ->
          new MobGrade(
              id,
              MobRole.KEY_PROGRESSION,
              ThreatGrade.B,
              50,
              false,
              List.of("end progression", "teleport", "high damage"));
      case MC + "zombie" ->
          new MobGrade(id, MobRole.NORMAL, ThreatGrade.C, 20, false, List.of("common hostile"));
      case MC + "chicken" ->
          new MobGrade(id, MobRole.AMBIENT, ThreatGrade.D, 4, false, List.of("ambient"));
      default ->
          new MobGrade(id, MobRole.NORMAL, ThreatGrade.C, 25, false, List.of("unknown/default"));
    };
  }

  /**
   * Grade every registered mob, not only the curated examples. Unknown mobs inherit a readable
   * role/threat/power from their server-authoritative exam tier instead of "unknown/default".
   */
  public MobGrade grade(String mobId, int tier, boolean hostile) {
    MobGrade base = this.grade(mobId);
    if (!base.reasons().contains("unknown/default")) {
      return base;
    }
    int t = Math.max(1, Math.min(5, tier));
    ThreatGrade threat =
        switch (t) {
          case 5 -> ThreatGrade.S;
          case 4 -> ThreatGrade.A;
          case 3 -> ThreatGrade.B;
          case 2 -> ThreatGrade.C;
          default -> ThreatGrade.D;
        };
    MobRole role =
        switch (t) {
          case 5 -> hostile ? MobRole.BOSS : MobRole.KEY_PROGRESSION;
          case 4 -> MobRole.ELITE;
          case 3 -> MobRole.KEY_PROGRESSION;
          case 2 -> MobRole.NORMAL;
          default -> MobRole.AMBIENT;
        };
    int power =
        switch (t) {
          case 5 -> 90;
          case 4 -> 65;
          case 3 -> 45;
          case 2 -> 20;
          default -> 5;
        };
    return new MobGrade(
        base.mobId(),
        role,
        threat,
        power,
        t >= 5 && hostile,
        List.of(hostile ? "hostile mob" : "passive mob", "exam tier " + t));
  }

  public static String normalize(String mobId) {
    if (mobId == null || mobId.isBlank()) {
      return "minecraft:unknown";
    }
    String id = mobId.strip().toLowerCase(java.util.Locale.ROOT);
    return id.contains(":") ? id : MC + id;
  }
}
