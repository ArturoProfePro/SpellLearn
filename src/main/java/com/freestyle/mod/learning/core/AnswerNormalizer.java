package com.freestyle.mod.learning.core;

import java.text.Normalizer;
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
    return s;
  }

  public static boolean matches(String input, String expected) {
    String a = normalize(input);
    String b = normalize(expected);
    return !a.isEmpty() && a.equals(b);
  }
}
