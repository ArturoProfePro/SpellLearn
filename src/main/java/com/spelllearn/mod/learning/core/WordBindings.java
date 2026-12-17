package com.spelllearn.mod.learning.core;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Binds the spells currently present in a player's Iron's spellbook to dynamic activator words.
 *
 * <p>There is no separate custom spell catalog anymore: Iron's Spells owns every spell, mana,
 * cooldown and item interaction. This class only chooses which vocabulary word the player must
 * recall and speak to trigger each spell in the equipped book.
 */
public final class WordBindings {
  private static final Map<String, List<String>> PREFERRED_TAGS =
      Map.ofEntries(
          Map.entry("burning_dash", List.of("dash")),
          Map.entry("firebolt", List.of("fireball", "dash")),
          Map.entry("fireball", List.of("fireball")),
          Map.entry("haste", List.of("haste")),
          Map.entry("planar_sight", List.of("prospect", "lumen")),
          Map.entry("heal", List.of("heal")),
          Map.entry("greater_heal", List.of("heal")),
          Map.entry("shield", List.of("shield")),
          Map.entry("fortify", List.of("shield")),
          Map.entry("oakskin", List.of("shield", "strength")),
          Map.entry("frostwave", List.of("frost")),
          Map.entry("cone_of_cold", List.of("frost")),
          Map.entry("ray_of_frost", List.of("frost")),
          Map.entry("icicle", List.of("frost")),
          Map.entry("ascension", List.of("leap")),
          Map.entry("lightning_bolt", List.of("lightning")),
          Map.entry("chain_lightning", List.of("lightning")),
          Map.entry("electrocute", List.of("lightning")),
          Map.entry("lightning_lance", List.of("lightning")),
          Map.entry("invisibility", List.of("veil")),
          Map.entry("evasion", List.of("veil")),
          Map.entry("angel_wing", List.of("lumen", "leap")),
          Map.entry("guiding_bolt", List.of("lumen")),
          Map.entry("charge", List.of("strength", "lightning")),
          Map.entry("flaming_strike", List.of("strength", "fireball")),
          Map.entry("divine_smite", List.of("strength", "lumen")),
          Map.entry("gust", List.of("tide")),
          Map.entry("cleanse", List.of("tide", "lumen")),
          Map.entry("frost_step", List.of("tide", "frost")));

  private WordBindings() {}

  public static List<String> preferredTags(String spellId) {
    if (spellId == null || spellId.isBlank()) {
      return List.of();
    }
    List<String> tags = new ArrayList<>();
    tags.add(spellId);
    tags.addAll(PREFERRED_TAGS.getOrDefault(spellId, List.of()));
    return List.copyOf(tags);
  }

  /** Rebuilds the spell-id -> word-id bindings for the spells currently in the equipped book. */
  public static Map<String, String> chooseBindings(
      LearningPack pack,
      TrackState state,
      List<String> spellIds,
      Map<String, String> previous,
      long seed) {
    Map<String, String> out = new LinkedHashMap<>();
    if (pack == null || spellIds == null || spellIds.isEmpty() || pack.words().isEmpty()) {
      return out;
    }
    List<WordEntry> available = WordPlanner.availableWords(pack, state);
    if (available.isEmpty()) {
      return out;
    }
    Set<String> used = new HashSet<>();
    Set<String> seenSpells = new HashSet<>();
    for (String spellId : spellIds) {
      if (spellId == null || spellId.isBlank() || !seenSpells.add(spellId)) {
        continue;
      }
      List<WordEntry> fresh = new ArrayList<>();
      for (WordEntry word : available) {
        if (!used.contains(word.id())) {
          fresh.add(word);
        }
      }
      if (fresh.isEmpty()) {
        break;
      }
      List<String> tags = preferredTags(spellId);
      List<WordEntry> candidates = new ArrayList<>();
      for (WordEntry word : available) {
        if (!used.contains(word.id()) && word.spell() != null && tags.contains(word.spell())) {
          candidates.add(word);
        }
      }
      if (candidates.isEmpty()) {
        candidates.addAll(fresh);
      }
      String prevId = previous == null ? "" : previous.getOrDefault(spellId, "");
      if (candidates.size() > 1 && !prevId.isBlank()) {
        List<WordEntry> withoutPrev = new ArrayList<>();
        for (WordEntry word : candidates) {
          if (!word.id().equals(prevId)) {
            withoutPrev.add(word);
          }
        }
        if (!withoutPrev.isEmpty()) {
          candidates = withoutPrev;
        }
      }
      List<WordEntry> mistakes = new ArrayList<>();
      if (state != null && state.words != null) {
        for (WordEntry word : candidates) {
          WordStat stat = state.words.get(word.id());
          if (stat != null && stat.wrong > 0) {
            mistakes.add(word);
          }
        }
      }
      if (!mistakes.isEmpty()) {
        candidates = mistakes;
      }
      int target = WordDifficulty.targetForSpell(spellId);
      candidates.sort(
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
              .thenComparingLong(word -> tie(seed, spellId, word.id())));
      WordEntry pick = candidates.get(0);
      out.put(spellId, pick.id());
      used.add(pick.id());
    }
    return out;
  }

  public static List<WordEntry> activatorsForSpell(LearningPack pack, String spellId) {
    List<WordEntry> out = new ArrayList<>();
    if (pack == null || spellId == null || spellId.isBlank()) {
      return out;
    }
    List<String> tags = preferredTags(spellId);
    for (WordEntry word : pack.words()) {
      if (word.spell() != null && tags.contains(word.spell())) {
        out.add(word);
      }
    }
    return out;
  }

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

  public static WordEntry boundWord(LearningPack pack, TrackState state, String spellId) {
    if (pack == null || state == null || spellId == null || state.spellBindings == null) {
      return null;
    }
    String wordId = state.spellBindings.get(spellId);
    return wordId == null || wordId.isBlank() ? null : pack.word(wordId);
  }

  public static int boundDifficulty(LearningPack pack, TrackState state, String spellId) {
    WordEntry word = boundWord(pack, state, spellId);
    return word == null ? WordDifficulty.targetForSpell(spellId) : WordDifficulty.of(word);
  }

  public static String prettyName(String spellId) {
    if (spellId == null || spellId.isBlank()) {
      return "Spell";
    }
    String shortId = spellId;
    int colon = shortId.indexOf(':');
    if (colon >= 0 && colon + 1 < shortId.length()) {
      shortId = shortId.substring(colon + 1);
    }
    String[] parts = shortId.split("_");
    StringBuilder out = new StringBuilder();
    for (String part : parts) {
      if (part.isEmpty()) {
        continue;
      }
      if (out.length() > 0) {
        out.append(' ');
      }
      out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
    }
    return out.toString();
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
}
