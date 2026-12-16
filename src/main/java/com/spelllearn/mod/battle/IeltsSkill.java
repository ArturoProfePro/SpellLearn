package com.spelllearn.mod.battle;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

public enum IeltsSkill {
  SPEAKING(0, "Speaking"),
  READING(1, "Reading"),
  LISTENING(2, "Listening"),
  WRITING(3, "Writing");

  private static final Set<String> READING_MOBS =
      Set.of(
          "minecraft:villager",
          "minecraft:wandering_trader",
          "minecraft:witch",
          "minecraft:slime",
          "minecraft:zombie_villager");

  private static final Set<String> LISTENING_MOBS =
      Set.of(
          "minecraft:skeleton",
          "minecraft:stray",
          "minecraft:phantom",
          "minecraft:blaze",
          "minecraft:ghast",
          "minecraft:allay",
          "minecraft:bat");

  private static final Set<String> WRITING_MOBS =
      Set.of(
          "minecraft:creeper",
          "minecraft:pillager",
          "minecraft:vindicator",
          "minecraft:evoker",
          "minecraft:piglin",
          "minecraft:piglin_brute",
          "minecraft:iron_golem");

  public final int code;
  public final String label;

  IeltsSkill(int code, String label) {
    this.code = code;
    this.label = label;
  }

  public static IeltsSkill byCode(int code) {
    for (IeltsSkill s : values()) {
      if (s.code == code) {
        return s;
      }
    }
    return SPEAKING;
  }

  public static IeltsSkill parse(String raw) {
    if (raw == null) {
      return null;
    }
    String clean = raw.strip().toLowerCase(Locale.ROOT);
    return switch (clean) {
      case "speaking", "speak", "s" -> SPEAKING;
      case "reading", "read", "r" -> READING;
      case "listening", "listen", "l" -> LISTENING;
      case "writing", "write", "w" -> WRITING;
      default -> null;
    };
  }

  public static IeltsSkill forMob(String mobType, String modeLock) {
    IeltsSkill locked = parse(modeLock);
    if (locked != null) {
      return locked;
    }
    String key = mobType == null ? "" : mobType.strip().toLowerCase(Locale.ROOT);
    if (!key.isEmpty() && !key.contains(":")) {
      key = "minecraft:" + key;
    }
    if (READING_MOBS.contains(key)) {
      return READING;
    }
    if (LISTENING_MOBS.contains(key)) {
      return LISTENING;
    }
    if (WRITING_MOBS.contains(key)) {
      return WRITING;
    }
    return SPEAKING;
  }

  public static IeltsSkill pickVaried(
      String modeLock,
      List<IeltsSkill> allowedPool,
      IeltsSkill lastGlobalSkill,
      List<IeltsSkill> recentForMobType,
      Random rng) {
    IeltsSkill locked = parse(modeLock);
    if (locked != null) {
      return locked;
    }

    List<IeltsSkill> pool = new ArrayList<>();
    if (allowedPool != null) {
      for (IeltsSkill s : allowedPool) {
        if (s != null && !pool.contains(s)) {
          pool.add(s);
        }
      }
    }
    if (pool.isEmpty()) {
      for (IeltsSkill s : values()) {
        pool.add(s);
      }
    }

    List<IeltsSkill> fresh = new ArrayList<>();
    for (IeltsSkill s : pool) {
      if (recentForMobType == null || !recentForMobType.contains(s)) {
        fresh.add(s);
      }
    }
    if (fresh.isEmpty()) {
      if (recentForMobType != null) {
        recentForMobType.clear();
      }
      fresh.addAll(pool);
    }

    List<IeltsSkill> nonRepeat = new ArrayList<>();
    if (fresh.size() > 1 && lastGlobalSkill != null) {
      for (IeltsSkill s : fresh) {
        if (s != lastGlobalSkill) {
          nonRepeat.add(s);
        }
      }
    }
    List<IeltsSkill> candidates = nonRepeat.isEmpty() ? fresh : nonRepeat;
    int idx = rng == null ? 0 : rng.nextInt(candidates.size());
    IeltsSkill chosen = candidates.get(idx);

    if (recentForMobType != null) {
      recentForMobType.remove(chosen);
      recentForMobType.add(chosen);
      if (recentForMobType.size() >= pool.size()) {
        recentForMobType.clear();
        recentForMobType.add(chosen);
      }
    }
    return chosen;
  }
}
