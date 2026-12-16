package com.spelllearn.mod.learning.core;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

/** Case/diacritic-safe comparison for typed and spoken recall. */
public final class AnswerNormalizer {
  private AnswerNormalizer() {}

  public static String normalize(String value) {
    if (value == null) {
      return "";
    }
    String s = Normalizer.normalize(value, Normalizer.Form.NFC);
    s = s.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    s = s.replaceAll("^[\"'«»]+|[\"'«».,!?;:]+$", "").strip();
    return s;
  }

  public static boolean matches(String input, String expected) {
    String a = normalize(input);
    String b = normalize(expected);
    return !a.isEmpty() && a.equals(b);
  }

  public static boolean matchesAny(String input, String expected, List<String> accept) {
    if (matches(input, expected)) {
      return true;
    }
    if (accept != null) {
      for (String alternative : accept) {
        if (matches(input, alternative)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Spoken recall must not fail because STT dropped an umlaut or wrote ß as ss: compare folded
   * forms while keeping strict spelling checks for typed input.
   */
  public static String normalizeSpoken(String value) {
    String s = normalize(value);
    s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    return s.replace("ß", "ss");
  }

  public static boolean matchesSpoken(String input, String expected) {
    String a = normalizeSpoken(input);
    String b = normalizeSpoken(expected);
    return !a.isEmpty() && a.equals(b);
  }

  public static boolean matchesAnySpoken(String input, String expected, List<String> accept) {
    if (matchesSpoken(input, expected)) {
      return true;
    }
    if (accept != null) {
      for (String alternative : accept) {
        if (matchesSpoken(input, alternative)) {
          return true;
        }
      }
    }
    return false;
  }
}
