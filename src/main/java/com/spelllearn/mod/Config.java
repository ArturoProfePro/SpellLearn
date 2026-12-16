package com.spelllearn.mod;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.ForgeConfigSpec.BooleanValue;
import net.minecraftforge.common.ForgeConfigSpec.Builder;
import net.minecraftforge.common.ForgeConfigSpec.ConfigValue;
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
  public static final ConfigValue<String> IELTS_EXAM_DATE;
  public static final ConfigValue<List<? extends String>> REWARD_FIRST_CORRECT_COMMANDS;
  public static final ConfigValue<List<? extends String>> REWARD_MASTERY_COMMANDS;
  public static final ConfigValue<List<? extends String>> REWARD_THEORY_COMMANDS;
  public static final ConfigValue<List<? extends String>> REWARD_SPELL_CAST_COMMANDS;
  public static final ConfigValue<List<? extends String>> REWARD_EXAM_COMMANDS;
  public static final ConfigValue<List<? extends String>> REWARD_DAILY_GOAL_COMMANDS;

  private Config() {}

  static {
    Builder b = new Builder();
    PEACEFUL_COMBAT =
        b.comment(
                "Legacy option: when true, mobs deal no damage to players. Keep false so mobs hurt normally; melee attacks still start exams.")
            .define("peacefulCombat", false);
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
                "Legacy option, kept for config compatibility: English program always uses IELTS exams.")
            .define("ieltsMode", true);
    IELTS_EXAM_DATE =
        b.comment("Optional IELTS exam date (YYYY-MM-DD) shown as a D-N countdown in HUD/Codex.")
            .define("ieltsExamDate", "");
    b.push("learningRewards");
    REWARD_FIRST_CORRECT_COMMANDS =
        b.comment(
                "Server commands run once per track on the player's first correct recall.",
                "Placeholders: {player} {uuid} {track} {word} {word_text} {spell} {level} {node} {sessions} {mistakes}")
            .defineList("onFirstCorrect", List.of(), Config::isString);
    REWARD_MASTERY_COMMANDS =
        b.comment(
                "Server commands run when a word reaches mastery (streak 3). One command per list entry or newline.",
                "Placeholders: {player} {uuid} {track} {word} {word_text} {spell} {level} {node} {sessions} {mistakes}",
                "Example for the unified tree: puffish_skills points add {player} spelllearn 1")
            .defineList("onMastery", List.of(), Config::isString);
    REWARD_THEORY_COMMANDS =
        b.comment(
                "Server commands run when a theory node is completed.",
                "Placeholders: {player} {uuid} {track} {node}")
            .defineList("onTheory", List.of(), Config::isString);
    REWARD_SPELL_CAST_COMMANDS =
        b.comment(
                "Server commands run once when an Iron's spell is first cast by voice from an equipped spellbook.",
                "Placeholders: {player} {uuid} {track} {spell} {level} {word} {word_text}")
            .defineList("onSpellCast", List.of(), Config::isString);
    REWARD_EXAM_COMMANDS =
        b.comment(
                "Server commands run when new IELTS sessions are imported (exam or practice).",
                "Placeholders: {player} {uuid} {track} {sessions} {exam_points} {mistakes}")
            .defineList("onExam", List.of(), Config::isString);
    REWARD_DAILY_GOAL_COMMANDS =
        b.comment(
                "Server commands run once per day when the daily recall goal is reached.",
                "Placeholders: {player} {uuid} {track} {streak} {daily_goal}")
            .defineList("onDailyGoal", List.of(), Config::isString);
    b.pop();
    SPEC = b.build();
  }

  private static boolean isString(Object value) {
    return value instanceof String;
  }
}
