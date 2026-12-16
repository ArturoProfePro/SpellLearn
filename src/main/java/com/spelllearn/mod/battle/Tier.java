package com.spelllearn.mod.battle;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

public enum Tier {
  ONE(1, 1, 4, 1.0, 0.25),
  TWO(2, 1, 6, 0.85, 0.4),
  THREE(3, 2, 6, 0.75, 0.5),
  FOUR(4, 2, 8, 0.6, 0.6),
  FIVE(5, 3, 8, 0.5, 0.7);

  public final int level;
  public final int rounds;
  public final int lines;
  public final double window;
  public final double threshold;
  private static final Map<String, Tier> MOBS = new HashMap<>();

  Tier(int level, int rounds, int lines, double window, double threshold) {
    this.level = level;
    this.rounds = rounds;
    this.lines = lines;
    this.window = window;
    this.threshold = threshold;
  }

  private static void put(Tier tier, String names) {
    for (String n : names.split(" ")) {
      MOBS.put("minecraft:" + n, tier);
    }
  }

  public static Tier of(int level) {
    return values()[Math.max(1, Math.min(5, level)) - 1];
  }

  public static Tier forMob(ResourceLocation type, boolean hostile) {
    Tier t = MOBS.get(type.toString());
    if (t != null) {
      return t;
    } else {
      return hostile ? TWO : ONE;
    }
  }

  static {
    put(ONE, "chicken rabbit sheep pig cow fox panda llama goat turtle");
    put(
        TWO,
        "zombie skeleton spider slime villager husk stray zombie_villager silverfish wandering_trader");
    put(
        THREE,
        "creeper witch drowned piglin hoglin ghast shulker magma_cube wither_skeleton guardian");
    put(FOUR, "enderman phantom pillager vindicator blaze piglin_brute evoker zoglin iron_golem");
    put(FIVE, "warden ravager elder_guardian wither ender_dragon");
  }
}
