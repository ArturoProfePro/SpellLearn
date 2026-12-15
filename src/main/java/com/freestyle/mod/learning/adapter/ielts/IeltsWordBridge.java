package com.freestyle.mod.learning.adapter.ielts;

import com.freestyle.mod.battle.IeltsMistake;
import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.WordEntry;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Adapter between the existing IELTS mistake tracker and the modular vocabulary engine.
 *
 * <p>It lives outside the pure core: the learning engine remains Minecraft/IELTS-agnostic.
 */
public final class IeltsWordBridge {
  private IeltsWordBridge() {}

  private static final int MAX_CATEGORY_WORDS = 2;

  public static List<String> fromMistakes(List<IeltsMistake> mistakes, LearningPack pack) {
    return fromMistakes(mistakes, pack, java.util.Map.of());
  }

  /**
   * Maps mistakes to words without flooding a category: exact text matches are always kept, but
   * grammar-category matches are capped at two words per category, choosing the lowest-streak words
   * first so stronger vocab is not reset en masse by one mistake.
   */
  public static List<String> fromMistakes(
      List<IeltsMistake> mistakes,
      LearningPack pack,
      java.util.Map<String, Integer> streakByWordId) {
    if (mistakes == null || pack == null) {
      return List.of();
    }
    StringBuilder text = new StringBuilder();
    Set<String> categories = new LinkedHashSet<>();
    for (IeltsMistake mistake : mistakes) {
      if (mistake == null) {
        continue;
      }
      categories.add(IeltsMistake.normalizeCategory(mistake.category()));
      text.append(' ').append(mistake.quote());
      text.append(' ').append(mistake.fix());
      text.append(' ').append(mistake.reasonRu());
    }
    Set<String> textMatches = new LinkedHashSet<>(fromText(text.toString(), pack));
    Set<String> out = new LinkedHashSet<>(textMatches);
    for (String category : categories) {
      List<WordEntry> matches = new ArrayList<>();
      for (WordEntry word : pack.words()) {
        if (!textMatches.contains(word.id()) && word.matchesErrorCategory(category)) {
          matches.add(word);
        }
      }
      matches.sort(
          java.util.Comparator.comparingInt(
              word -> streakByWordId == null ? 0 : streakByWordId.getOrDefault(word.id(), 0)));
      for (int i = 0; i < Math.min(MAX_CATEGORY_WORDS, matches.size()); i++) {
        out.add(matches.get(i).id());
      }
    }
    return List.copyOf(out);
  }

  private static boolean matchesAnyCategory(WordEntry word, Set<String> categories) {
    for (String category : categories) {
      if (word.matchesErrorCategory(category)) {
        return true;
      }
    }
    return false;
  }

  public static List<String> fromText(String text, LearningPack pack) {
    if (text == null || text.isBlank() || pack == null) {
      return List.of();
    }
    List<String> tokens = new ArrayList<>();
    for (String raw : text.split("[^\\p{L}'-]+")) {
      String token = normalize(raw);
      if (!token.isBlank()) {
        tokens.add(token);
      }
    }

    Set<String> out = new LinkedHashSet<>();
    for (WordEntry word : pack.words()) {
      String expected = normalize(word.word());
      for (String token : tokens) {
        if (token.equals(expected)
            || (expected.length() >= 6 && distance(token, expected) <= 2)
            || (expected.length() >= 4
                && expected.length() <= 5
                && distance(token, expected) <= 1)) {
          out.add(word.id());
          break;
        }
      }
    }
    return List.copyOf(out);
  }

  static int distance(String a, String b) {
    if (a == null) {
      a = "";
    }
    if (b == null) {
      b = "";
    }
    int[] previous = new int[b.length() + 1];
    int[] current = new int[b.length() + 1];
    for (int j = 0; j <= b.length(); j++) {
      previous[j] = j;
    }
    for (int i = 1; i <= a.length(); i++) {
      current[0] = i;
      char ca = a.charAt(i - 1);
      for (int j = 1; j <= b.length(); j++) {
        int cost = ca == b.charAt(j - 1) ? 0 : 1;
        current[j] =
            Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
      }
      int[] swap = previous;
      previous = current;
      current = swap;
    }
    return previous[b.length()];
  }

  private static String normalize(String value) {
    return value == null
        ? ""
        : java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFC)
            .strip()
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}'-]", "");
  }
}
