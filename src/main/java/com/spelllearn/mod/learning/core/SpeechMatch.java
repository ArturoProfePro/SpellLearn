package com.spelllearn.mod.learning.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lightweight comparison of Vosk recognized tokens with a target phrase for speaking practice. */
public final class SpeechMatch {
  private SpeechMatch() {}

  public static String normalize(String text) {
    if (text == null) {
      return "";
    }
    String n = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    n = n.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
    n = n.replaceAll("[^\\p{L}\\p{N}\\s]", " ");
    return n.replaceAll("\\s+", " ").strip();
  }

  public static List<String> tokens(String text) {
    String normalized = normalize(text);
    if (normalized.isEmpty()) {
      return List.of();
    }
    return List.of(normalized.split(" "));
  }

  /** Returns share of target tokens present in the recognized phrase, 0..1. */
  public static float matchRatio(String heard, String target) {
    List<String> targetTokens = tokens(target);
    if (targetTokens.isEmpty()) {
      return 0.0F;
    }
    List<String> heardTokens = tokens(heard);
    if (heardTokens.isEmpty()) {
      return 0.0F;
    }
    Map<String, Integer> counts = new HashMap<>();
    for (String token : heardTokens) {
      counts.merge(token, 1, Integer::sum);
    }
    int matched = 0;
    for (String token : targetTokens) {
      int count = counts.getOrDefault(token, 0);
      if (count > 0) {
        matched++;
        counts.put(token, count - 1);
      }
    }
    return matched / (float) targetTokens.size();
  }

  public static List<String> missingTokens(String heard, String target) {
    List<String> heardTokens = tokens(heard);
    Map<String, Integer> counts = new HashMap<>();
    for (String token : heardTokens) {
      counts.merge(token, 1, Integer::sum);
    }
    List<String> missing = new ArrayList<>();
    for (String token : tokens(target)) {
      int count = counts.getOrDefault(token, 0);
      if (count > 0) {
        counts.put(token, count - 1);
      } else {
        missing.add(token);
      }
    }
    return missing;
  }
}
