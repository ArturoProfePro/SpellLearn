package com.freestyle.mod.learning.core;

import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.WordEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure skill-tree rules for the active learning skills.
 *
 * <p>A new player picks one starter skill for free. Further unlocks/ranks require progression
 * points (mastered words for English; theory + mastery for German) plus a passed activator-word
 * test. Levels improve the skill effect and shorten cooldown.
 */
public final class SpellProgression {
  public static final int MAX_LEVEL = 3;
  public static final int STARTER_LEVEL = 1;
  public static final List<String> SPELL_IDS =
      List.of(
          "dash",
          "haste",
          "prospect",
          "heal",
          "shield",
          "fireball",
          "frost",
          "leap",
          "lightning",
          "veil",
          "lumen",
          "strength",
          "tide");

  private static final int[] PROGRESS_REQUIRED = {0, 0, 4, 6};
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
   * Progress needed to start the next test. Unlocking more skills grows gently: the first three
   * locked skills cost 2, then one extra point every three unlocked skills (cap 5 for the full
   * roster). Rank-ups cost 4 and 6.
   */
  public static int progressRequired(int currentLevel, int unlockedSpells) {
    if (currentLevel >= MAX_LEVEL) {
      return Integer.MAX_VALUE;
    }
    int target = nextTargetLevel(currentLevel);
    if (target == 1) {
      return 2 + Math.min(3, Math.max(0, unlockedSpells - 1) / 3);
    }
    return PROGRESS_REQUIRED[target];
  }

  public static boolean canStartTest(int currentLevel, int unlockedSpells, int progressPoints) {
    if (currentLevel >= MAX_LEVEL) {
      return false;
    }
    return progressPoints >= progressRequired(currentLevel, unlockedSpells);
  }

  /** Returns the spell bound to a word, or an empty string if this word casts nothing. */
  public static String boundSpellForWord(Map<String, String> bindings, String wordId) {
    if (bindings == null || wordId == null || wordId.isBlank()) {
      return "";
    }
    for (Map.Entry<String, String> entry : bindings.entrySet()) {
      if (wordId.equals(entry.getValue())) {
        return entry.getKey();
      }
    }
    return "";
  }

  /** Resolves the word currently bound to a spell in the given track. */
  public static WordEntry boundWord(LearningPack pack, TrackState state, String spellId) {
    if (pack == null || state == null || spellId == null) {
      return null;
    }
    Map<String, String> bindings = state.spellBindings;
    if (bindings == null) {
      return null;
    }
    String wordId = bindings.get(spellId);
    return wordId == null || wordId.isBlank() ? null : pack.word(wordId);
  }

  public static int boundDifficulty(LearningPack pack, TrackState state, String spellId) {
    WordEntry word = boundWord(pack, state, spellId);
    return word == null ? WordDifficulty.targetForSpell(spellId) : WordDifficulty.of(word);
  }

  /**
   * Rebuilds the whole active spell set from one word per spell.
   *
   * <p>Mistake words ({@code wrong > 0}) are always preferred. Each spell targets its own
   * difficulty slot (Dash = Easy, Haste = Medium, Prospect = Hard), prefers a word different from
   * the previous binding whenever the pool allows it, and falls back to the weakest unseen/due word
   * when there are no mistakes yet.
   */
  public static Map<String, String> chooseBindings(
      LearningPack pack, TrackState state, Map<String, String> previous, long seed) {
    Map<String, String> out = new LinkedHashMap<>();
    if (pack == null) {
      return out;
    }
    Set<String> used = new HashSet<>();
    for (String spellId : SPELL_IDS) {
      List<WordEntry> pool = activators(pack.words(), spellId);
      if (pool.isEmpty()) {
        continue;
      }
      List<WordEntry> fresh = new ArrayList<>();
      for (WordEntry word : pool) {
        if (!used.contains(word.id())) {
          fresh.add(word);
        }
      }
      if (fresh.isEmpty()) {
        fresh.addAll(pool);
      }
      String prevId = previous == null ? "" : previous.getOrDefault(spellId, "");
      if (fresh.size() > 1) {
        List<WordEntry> withoutPrev = new ArrayList<>();
        for (WordEntry word : fresh) {
          if (!word.id().equals(prevId)) {
            withoutPrev.add(word);
          }
        }
        if (!withoutPrev.isEmpty()) {
          fresh = withoutPrev;
        }
      }
      List<WordEntry> mistakes = new ArrayList<>();
      if (state != null && state.words != null) {
        for (WordEntry word : fresh) {
          WordStat stat = state.words.get(word.id());
          if (stat != null && stat.wrong > 0) {
            mistakes.add(word);
          }
        }
      }
      List<WordEntry> candidates = mistakes.isEmpty() ? fresh : mistakes;
      int target = WordDifficulty.targetForSpell(spellId);
      Comparator<WordEntry> order =
          Comparator.comparingInt((WordEntry word) -> Math.abs(WordDifficulty.of(word) - target))
              .thenComparing(
                  Comparator.comparingInt(
                          (WordEntry word) -> stat(state, word).map(s -> s.wrong).orElse(0))
                      .reversed())
              .thenComparing(
                  Comparator.comparingLong(
                          (WordEntry word) ->
                              stat(state, word).map(s -> s.lastWrongDay).orElse(Long.MIN_VALUE))
                      .reversed())
              .thenComparingInt(word -> stat(state, word).map(s -> s.streak).orElse(0))
              .thenComparingInt(word -> stat(state, word).map(s -> s.correct).orElse(0))
              .thenComparingLong(word -> tie(seed, spellId, word.id()));
      candidates.sort(order);
      WordEntry pick = candidates.get(0);
      out.put(spellId, pick.id());
      used.add(pick.id());
    }
    return out;
  }

  private static java.util.Optional<WordStat> stat(TrackState state, WordEntry word) {
    if (state == null || state.words == null || word == null) {
      return java.util.Optional.empty();
    }
    return java.util.Optional.ofNullable(state.words.get(word.id()));
  }

  private static long tie(long seed, String spellId, String wordId) {
    long h = seed ^ ((long) spellId.hashCode() << 32) ^ (long) wordId.hashCode();
    h ^= h >>> 33;
    h *= 0xff51afd7ed558ccdL;
    h ^= h >>> 33;
    return h;
  }

  public static int cooldownMs(int baseCooldownMs, int level) {
    int effective = clampLevel(level);
    return Math.max(3_000, baseCooldownMs - (effective - 1) * 1_000);
  }

  public static double dashVelocity(int level) {
    return dashVelocity(level, WordDifficulty.EASY);
  }

  public static double dashVelocity(int level, int difficulty) {
    int extra = WordDifficulty.clamp(difficulty) - 1;
    return 1.15 + 0.25 * (clampLevel(level) - 1) + 0.06 * extra;
  }

  public static int hasteSeconds(int level) {
    return hasteSeconds(level, WordDifficulty.EASY);
  }

  public static int hasteSeconds(int level, int difficulty) {
    int extra = WordDifficulty.clamp(difficulty) - 1;
    return 15 + 10 * (clampLevel(level) - 1) + 3 * extra;
  }

  public static int hasteAmplifier(int level) {
    // Haste I at rank 1, Haste II at rank 2, Haste III at rank 3.
    return clampLevel(level);
  }

  public static int prospectRadius(int level) {
    return prospectRadius(level, WordDifficulty.EASY);
  }

  public static int prospectRadius(int level, int difficulty) {
    int extra = WordDifficulty.clamp(difficulty) - 1;
    return 12 + 4 * (clampLevel(level) - 1) + 2 * extra;
  }

  // ---- Skill effect scaling (level 1..3 + bound-word difficulty) ----

  private static int difficultyExtra(int difficulty) {
    return WordDifficulty.clamp(difficulty) - 1;
  }

  public static int healAmount(int level, int difficulty) {
    return 3 + 2 * clampLevel(level) + difficultyExtra(difficulty);
  }

  public static int shieldAmount(int level, int difficulty) {
    return 4 * clampLevel(level) + 2 * difficultyExtra(difficulty);
  }

  public static int shieldSeconds(int level, int difficulty) {
    return 8 + 4 * clampLevel(level) + 2 * difficultyExtra(difficulty);
  }

  public static int fireballCount(int level) {
    return clampLevel(level);
  }

  public static double fireballVelocity(int level, int difficulty) {
    return 1.15 + 0.18 * clampLevel(level) + 0.05 * difficultyExtra(difficulty);
  }

  public static int frostRadius(int level, int difficulty) {
    return 4 + clampLevel(level) + difficultyExtra(difficulty);
  }

  public static int frostTicks(int level, int difficulty) {
    return 60 + 30 * clampLevel(level) + 15 * difficultyExtra(difficulty);
  }

  public static double leapVelocity(int level, int difficulty) {
    return 0.72 + 0.14 * clampLevel(level) + 0.05 * difficultyExtra(difficulty);
  }

  public static int lightningRange(int level) {
    return 14 + 2 * clampLevel(level);
  }

  public static float lightningDamage(int level, int difficulty) {
    return 4.0F + 2.0F * clampLevel(level) + difficultyExtra(difficulty);
  }

  public static double lightningRadius(int level) {
    return 2.5 + 0.5 * clampLevel(level);
  }

  public static int veilSeconds(int level, int difficulty) {
    return 10 + 5 * clampLevel(level) + 3 * difficultyExtra(difficulty);
  }

  public static int lumenSeconds(int level, int difficulty) {
    return 60 + 30 * clampLevel(level) + 15 * difficultyExtra(difficulty);
  }

  public static int strengthSeconds(int level, int difficulty) {
    return 10 + 5 * clampLevel(level) + 2 * difficultyExtra(difficulty);
  }

  public static int strengthAmplifier(int level) {
    return clampLevel(level);
  }

  public static int tideSeconds(int level, int difficulty) {
    return 20 + 10 * clampLevel(level) + 4 * difficultyExtra(difficulty);
  }

  public static int tideGraceSeconds(int level, int difficulty) {
    return 10 + 5 * clampLevel(level) + 2 * difficultyExtra(difficulty);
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
