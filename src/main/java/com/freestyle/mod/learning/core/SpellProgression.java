package com.freestyle.mod.learning.core;

import com.freestyle.mod.learning.api.WordEntry;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure skill-tree rules for the three action spells.
 *
 * <p>A new player picks one starter spell for free. Further unlocks/ranks require progression
 * points (mastered words for English; theory + mastery for German) plus a passed activator-word
 * test. Levels improve the spell effect and shorten cooldown.
 */
public final class SpellProgression {
  public static final int MAX_LEVEL = 3;
  public static final int STARTER_LEVEL = 1;

  private static final int[] PROGRESS_REQUIRED = {0, 2, 6, 10};
  private static final int[] TRIAL_REQUIRED = {0, 2, 3, 4};

  private SpellProgression() {}

  public static int clampLevel(int level) {
    return Math.max(1, Math.min(MAX_LEVEL, level));
  }

  public static int trialRequired(int targetLevel) {
    int target = Math.max(1, Math.min(MAX_LEVEL, targetLevel));
    return TRIAL_REQUIRED[target];
  }

  public static int nextTargetLevel(int currentLevel) {
    return Math.min(MAX_LEVEL, Math.max(0, currentLevel) + 1);
  }

  /**
   * Progress needed to start the next test. Unlocking a locked spell costs 2; the second locked
   * spell costs 4 (one extra step per already unlocked spell). Rank-ups cost 6 and 10.
   */
  public static int progressRequired(int currentLevel, int unlockedSpells) {
    if (currentLevel >= MAX_LEVEL) {
      return Integer.MAX_VALUE;
    }
    int target = nextTargetLevel(currentLevel);
    if (target == 1) {
      return 2 + 2 * Math.max(0, unlockedSpells - 1);
    }
    return PROGRESS_REQUIRED[target];
  }

  public static boolean canStartTest(int currentLevel, int unlockedSpells, int progressPoints) {
    if (currentLevel >= MAX_LEVEL) {
      return false;
    }
    return progressPoints >= progressRequired(currentLevel, unlockedSpells);
  }

  /**
   * Chooses which spell a correct recall may auto-cast. Voice recall safely auto-casts Word Dash
   * because the player sees the world; typed recall skips Dash so the player can close the recall
   * screen and aim manually.
   */
  public static String autoCastSpell(
      String tagSpell, int tagLevel, String equippedSpell, int equippedLevel, boolean allowDash) {
    if (tagSpell != null && tagLevel > 0 && (allowDash || !"dash".equals(tagSpell))) {
      return tagSpell;
    }
    if (equippedSpell != null
        && equippedLevel > 0
        && (allowDash || !"dash".equals(equippedSpell))) {
      return equippedSpell;
    }
    return "";
  }

  public static int cooldownMs(int baseCooldownMs, int level) {
    int effective = clampLevel(level);
    return Math.max(3_000, baseCooldownMs - (effective - 1) * 1_000);
  }

  public static double dashVelocity(int level) {
    return 1.15 + 0.25 * (clampLevel(level) - 1);
  }

  public static int hasteSeconds(int level) {
    return 15 + 10 * (clampLevel(level) - 1);
  }

  public static int hasteAmplifier(int level) {
    // Haste I at rank 1, Haste II at rank 2, Haste III at rank 3.
    return clampLevel(level);
  }

  public static int prospectRadius(int level) {
    return 12 + 4 * (clampLevel(level) - 1);
  }

  public static String rankName(int level) {
    return level <= 0 ? "Locked" : "Level " + clampLevel(level);
  }

  public static List<WordEntry> activators(List<WordEntry> words, String spellId) {
    List<WordEntry> out = new ArrayList<>();
    if (words == null || spellId == null) {
      return out;
    }
    for (WordEntry word : words) {
      if (spellId.equals(word.spell())) {
        out.add(word);
      }
    }
    return List.copyOf(out);
  }

  /** Activators the player has already recalled correctly at least once. */
  public static List<WordEntry> seenActivators(
      List<WordEntry> words, String spellId, TrackState state) {
    List<WordEntry> out = new ArrayList<>();
    for (WordEntry word : activators(words, spellId)) {
      WordStat stat = state == null ? null : state.words.get(word.id());
      if (stat != null && stat.correct >= 1) {
        out.add(word);
      }
    }
    return List.copyOf(out);
  }

  /** Keeps an in-progress trial word across midnight; falls back to the first available word. */
  public static String trialActivatorId(List<WordEntry> pool, String currentId) {
    if (pool == null || pool.isEmpty()) {
      return "";
    }
    if (currentId != null) {
      for (WordEntry word : pool) {
        if (word.id().equals(currentId)) {
          return currentId;
        }
      }
    }
    return pool.get(0).id();
  }

  /** Pins the active trial word to today so word-planner day rollover cannot break a test. */
  public static void keepTrialWord(
      TrackState state, List<WordEntry> allWords, String spellId, long day) {
    if (state == null || spellId == null || spellId.isBlank()) {
      return;
    }
    List<WordEntry> pool = seenActivators(allWords, spellId, state);
    if (pool.isEmpty()) {
      pool = activators(allWords, spellId);
    }
    String id = trialActivatorId(pool, state.wordId);
    if (!id.isBlank()) {
      state.day = day;
      state.wordId = id;
    }
  }

  public static WordEntry firstActivator(List<WordEntry> words, String spellId) {
    List<WordEntry> list = activators(words, spellId);
    return list.isEmpty() ? null : list.get(0);
  }

  /** Rotates the first trial word so repeated tests cover more of the activator pool. */
  public static WordEntry firstActivator(List<WordEntry> words, String spellId, long seed) {
    List<WordEntry> list = activators(words, spellId);
    if (list.isEmpty()) {
      return null;
    }
    int start = (int) Math.floorMod(seed, list.size());
    return list.get(start);
  }

  /** Next activator word after the current one (cyclic), used between skill-test prompts. */
  public static WordEntry nextActivator(List<WordEntry> words, String spellId, String currentId) {
    List<WordEntry> list = activators(words, spellId);
    if (list.isEmpty()) {
      return null;
    }
    int currentIndex = -1;
    for (int i = 0; i < list.size(); i++) {
      if (list.get(i).id().equals(currentId)) {
        currentIndex = i;
        break;
      }
    }
    return list.get((currentIndex + 1) % list.size());
  }
}
