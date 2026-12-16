package com.spelllearn.mod.battle;

import java.util.Locale;

public final class Lang {
  public static final String RU = "ru";
  public static final String EN = "en";
  public static final String DE = "de";

  private Lang() {}

  public static String of(String locale) {
    if (locale == null) {
      return EN;
    }

    String l = locale.toLowerCase(Locale.ROOT);
    if (l.startsWith("ru")) {
      return RU;
    }
    if (l.startsWith("de")) {
      return DE;
    }
    return EN;
  }
}
