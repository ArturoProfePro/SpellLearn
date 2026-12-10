package com.freestyle.mod;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.Builder;
import net.minecraftforge.common.ForgeConfigSpec.DoubleValue;
import net.minecraftforge.common.ForgeConfigSpec.IntValue;

public final class Config {
  public static final ForgeConfigSpec SPEC;
  public static final BooleanValue PEACEFUL_COMBAT;
  public static final BooleanValue AUTO_CHALLENGE;
  public static final BooleanValue MAT;
  public static final BooleanValue COLD_SNOW;
  public static final IntValue PROGRESSION_WINS;
  public static final BooleanValue LOYALTY_ENABLED;
  public static final DoubleValue LOYALTY_LINE_CHANCE;
  public static final BooleanValue IELTS_MODE;

  private Config() {}

  static {
    Builder b = new Builder();
    PEACEFUL_COMBAT =
        b.comment(
                "Mobs deal no damage to players: they battle instead. Lava, falls and the rest stay vanilla.")
            .define("peacefulCombat", true);
    AUTO_CHALLENGE =
        b.comment(
                "A mob that targets a player closer than 6 blocks challenges them to a battle on its own.")
            .define("autoChallenge", true);
    MAT = b.comment("Allow swear words among the rhyme targets.").define("mat", true);
    COLD_SNOW =
        b.comment(
                "After a COLD win (90%+) snow covers the battle spot. Only air gets snow, water becomes ice.")
            .define("coldSnow", true);
    PROGRESSION_WINS =
        b.comment(
                "After this many wins over one mob type, mobs of that type are scared: they die of fear instead of battling.")
            .defineInRange("progressionWins", 5, 1, 100);
    LOYALTY_ENABLED =
        b.comment(
                "Loyalty: losses lower it, wins raise it. Low loyalty means more damage on a loss and ruder mobs.")
            .define("loyaltyEnabled", true);
    LOYALTY_LINE_CHANCE =
        b.comment(
                "Chance that a mob uses a loyalty line (respect / low / bottom) instead of its own intro or win line.")
            .defineInRange("loyaltyLineChance", 0.6, 0.0, 1.0);
    IELTS_MODE =
        b.comment(
                "Turn mobs into IELTS Speaking examiners (Band 5.5-7.5). Toggle in-game with /fri ielts on|off.")
            .define("ieltsMode", true);
    SPEC = b.build();
  }
}
