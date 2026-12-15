package com.freestyle.mod.learning.core;

import com.freestyle.mod.learning.api.WordEntry;

/**
 * Lightweight difficulty estimate for an activator word.
 *
 * <p>Easy words are short single tokens, medium words are longer or two-word phrases (for example
 * German nouns with articles), and hard words are long tokens or three-plus word phrases.
 */
public final class WordDifficulty {
  public static final int EASY = 1;
  public static final int MEDIUM = 2;
  public static final int HARD = 3;

  private WordDifficulty() {}

  public static int clamp(int difficulty) {
    return Math.max(EASY, Math.min(HARD, difficulty));
  }

  public static int of(WordEntry word) {
    if (word == null || word.word() == null || word.word().isBlank()) {
      return EASY;
    }
    String text = word.word().strip();
    int letters = 0;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (Character.isLetterOrDigit(c)) {
        letters++;
      }
    }
    int tokens = text.split("\\s+").length;
    if (tokens >= 3 || letters >= 11) {
      return HARD;
    }
    if (tokens >= 2 || letters >= 8) {
      return MEDIUM;
    }
    return EASY;
  }

  /** Each skill prefers a difficulty slot so the active spell set stays varied. */
  public static int targetForSpell(String spellId) {
    if (spellId == null) {
      return MEDIUM;
    }
    return switch (spellId) {
      case "dash", "heal", "leap", "veil" -> EASY;
      case "haste", "shield", "frost", "lumen", "tide" -> MEDIUM;
      case "prospect", "fireball", "lightning", "strength" -> HARD;
      default -> MEDIUM;
    };
  }

  public static String label(int difficulty) {
    return switch (clamp(difficulty)) {
      case EASY -> "Easy";
      case MEDIUM -> "Medium";
      default -> "Hard";
    };
  }
}
