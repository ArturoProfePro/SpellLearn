package com.spelllearn.mod.battle;

import java.util.Locale;

/**
 * Anti-cheese penalty calculator when a player cancels or forfeits a live IELTS mob encounter.
 * Keeps practice exams and technical failures (AI timeout, mic error, server stop) penalty-free.
 */
public final class IeltsCancelPenalty {
  public record Penalty(
      float damage,
      int slownessTicks,
      int slownessAmp,
      int weaknessTicks,
      int weaknessAmp,
      int xpLoss) {}

  private IeltsCancelPenalty() {}

  public static Penalty forTier(int tier, boolean bossExam) {
    int effective = bossExam ? 5 : Math.max(1, Math.min(5, tier));
    return switch (effective) {
      case 1 -> new Penalty(4.0F, 100, 0, 120, 0, 5);
      case 2 -> new Penalty(6.0F, 120, 1, 160, 0, 10);
      case 3 -> new Penalty(8.0F, 160, 1, 200, 0, 15);
      case 4 -> new Penalty(11.0F, 200, 1, 240, 1, 25);
      default -> new Penalty(14.0F, 240, 2, 300, 1, 40);
    };
  }

  public static boolean shouldPunishAbortReason(String reason) {
    if (reason == null || reason.isBlank()) {
      return false;
    }
    String clean = reason.strip().toLowerCase(Locale.ROOT);
    return clean.equals("stop")
        || clean.equals("forfeit")
        || clean.equals("cancel")
        || clean.equals("cancelled");
  }

  public static String formatMessage(Penalty p) {
    if (p == null) {
      return "[IELTS PENALTY] Exam forfeited!";
    }
    String hearts = String.format(Locale.ROOT, "%.1f", p.damage() / 2.0F);
    String slowRoman = roman(p.slownessAmp() + 1);
    String weakRoman = roman(p.weaknessAmp() + 1);
    int slowSec = p.slownessTicks() / 20;
    int weakSec = p.weaknessTicks() / 20;
    return "[IELTS PENALTY] Exam forfeited! -"
        + hearts
        + " hearts, Slowness "
        + slowRoman
        + " ("
        + slowSec
        + "s), Weakness "
        + weakRoman
        + " ("
        + weakSec
        + "s), -"
        + p.xpLoss()
        + " XP.";
  }

  private static String roman(int level) {
    return switch (level) {
      case 1 -> "I";
      case 2 -> "II";
      case 3 -> "III";
      default -> Integer.toString(level);
    };
  }
}
