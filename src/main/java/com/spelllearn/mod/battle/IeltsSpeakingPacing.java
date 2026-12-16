package com.spelllearn.mod.battle;

import java.util.List;
import java.util.Locale;

/**
 * IELTS Speaking time-sense trainer & pacing model.
 *
 * <p>Real IELTS Speaking answers have a clear "sweet spot" per part: speaking too little hurts
 * Fluency & Coherence (under-developed ideas), while speaking too long causes the examiner to
 * interrupt. This class defines per-tier windows, 3-zone progress fractions for the HUD, and
 * post-answer timing feedback.
 */
public final class IeltsSpeakingPacing {
  public enum Zone {
    TOO_SHORT,
    SWEET_SPOT,
    TOO_LONG
  }

  public record Target(
      int tier, String partLabel, int prepSec, int minSec, int maxSec, int hardMaxSec) {
    /** Total visual scale of the 3-zone HUD bar: maxSec sits at 80%, leaving 20% red overrun. */
    public double barScaleSec() {
      return Math.max(1.0, this.maxSec / 0.80);
    }

    public String rangeText() {
      return formatSec(this.minSec) + "-" + formatSec(this.maxSec);
    }
  }

  public record TimingSummary(
      Zone zone,
      double avgSec,
      double totalSec,
      int turns,
      Target target,
      String badge,
      String advice) {
    public int colorRgb() {
      return switch (this.zone) {
        case TOO_SHORT -> 0xFFCC44;
        case SWEET_SPOT -> 0x55FF55;
        case TOO_LONG -> 0xFF5555;
      };
    }

    public String compactLabel() {
      String actual = formatSec((int) Math.round(this.avgSec));
      String range = this.target.rangeText();
      String perTurn = this.turns > 1 ? "/turn" : "";
      return "Pace: " + actual + perTurn + " (" + range + ") · " + this.badge;
    }
  }

  private IeltsSpeakingPacing() {}

  public static Target forTier(int tier) {
    int t = Math.max(1, Math.min(5, tier));
    return switch (t) {
      case 1 -> new Target(1, "Part 1", 8, 15, 30, 65);
      case 2 -> new Target(2, "Part 1+", 8, 20, 40, 80);
      case 3 -> new Target(3, "Part 2", 12, 75, 120, 165);
      case 4 -> new Target(4, "Part 3", 8, 35, 60, 105);
      default -> new Target(5, "Part 3 Boss", 8, 40, 65, 110);
    };
  }

  public static Zone zoneOf(Target target, double elapsedSec) {
    double s = Math.max(0.0, elapsedSec);
    if (s < target.minSec()) {
      return Zone.TOO_SHORT;
    }
    if (s <= target.maxSec()) {
      return Zone.SWEET_SPOT;
    }
    return Zone.TOO_LONG;
  }

  public static double minMarkerFraction(Target target) {
    return Math.max(0.0, Math.min(1.0, target.minSec() / target.barScaleSec()));
  }

  public static double maxMarkerFraction(Target target) {
    return Math.max(0.0, Math.min(1.0, target.maxSec() / target.barScaleSec()));
  }

  public static double barFraction(Target target, double elapsedSec) {
    double s = Math.max(0.0, elapsedSec);
    return Math.max(0.0, Math.min(1.0, s / target.barScaleSec()));
  }

  public static int zoneColor(Zone zone) {
    return switch (zone) {
      case TOO_SHORT -> 0xFFCC44;
      case SWEET_SPOT -> 0x55FF55;
      case TOO_LONG -> 0xFF5555;
    };
  }

  public static String liveHint(Target target, double elapsedSec, String finishKeyLabel) {
    String key =
        (finishKeyLabel == null || finishKeyLabel.isBlank()) ? "Enter" : finishKeyLabel.strip();
    Zone z = zoneOf(target, elapsedSec);
    return switch (z) {
      case TOO_SHORT -> {
        int leftToMin = Math.max(1, (int) Math.ceil(target.minSec() - elapsedSec));
        yield "TOO SHORT (+" + leftToMin + "s to sweet spot) · Add Why or an Example";
      }
      case SWEET_SPOT ->
          "SWEET SPOT (" + target.rangeText() + ") · Wrap up naturally & press [" + key + "]";
      case TOO_LONG -> "TOO LONG! Examiner would interrupt · Finish sentence & press [" + key + "]";
    };
  }

  public static TimingSummary summarize(int tier, List<Double> turnSeconds) {
    Target target = forTier(tier);
    if (turnSeconds == null || turnSeconds.isEmpty()) {
      return new TimingSummary(
          Zone.TOO_SHORT,
          0.0,
          0.0,
          0,
          target,
          "NO SPEECH",
          "Try to speak within " + target.rangeText() + " per answer.");
    }
    double total = 0.0;
    for (Double d : turnSeconds) {
      if (d != null && Double.isFinite(d) && d > 0.0) {
        total += d;
      }
    }
    int turns = turnSeconds.size();
    double avg = total / turns;
    Zone zone = zoneOf(target, avg);
    String badge;
    String advice;
    switch (zone) {
      case TOO_SHORT -> {
        int deficit = Math.max(1, (int) Math.round(target.minSec() - avg));
        badge = "TOO SHORT (-" + deficit + "s)";
        advice =
            "Answer was "
                + deficit
                + "s below "
                + target.partLabel()
                + " target ("
                + target.rangeText()
                + "). Extend with a reason + concrete example.";
      }
      case SWEET_SPOT -> {
        badge = "PERFECT PACE ✓";
        advice =
            "Great time sense! Right inside the "
                + target.partLabel()
                + " sweet spot ("
                + target.rangeText()
                + ").";
      }
      default -> {
        int over = Math.max(1, (int) Math.round(avg - target.maxSec()));
        badge = "TOO LONG (+" + over + "s)";
        advice =
            "Answer ran "
                + over
                + "s over the "
                + target.partLabel()
                + " target ("
                + target.rangeText()
                + "). Wrap up your final point earlier.";
      }
    }
    return new TimingSummary(zone, avg, total, turns, target, badge, advice);
  }

  public static String formatSec(int totalSeconds) {
    int s = Math.max(0, totalSeconds);
    return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
  }
}
