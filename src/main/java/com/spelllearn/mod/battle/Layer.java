package com.spelllearn.mod.battle;

import java.util.List;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

public final class Layer {
  private static final String KEY = "spelllearn.layer";
  private static final Component PROBE =
      Component.translatableWithFallback("spelllearn.layer", "ru");
  private static Language seen;
  private static String code = "ru";

  private Layer() {}

  public static String now() {
    Language l = Language.getInstance();
    if (l != seen) {
      seen = l;
      String value = l.getOrDefault("spelllearn.layer", "ru");
      code = "ru".equals(value) ? "ru" : ("de".equals(value) ? "de" : "en");
    }

    return code;
  }

  public static String other(String lang) {
    return "ru".equals(lang) ? "en" : ("de".equals(lang) ? "en" : "ru");
  }

  public static String pick(String lang, String main, String alt) {
    return alt != null && !alt.isEmpty() && !now().equals(lang) ? alt : main;
  }

  public static boolean alt(String altLang) {
    return altLang != null && !altLang.isEmpty() && now().equals(altLang);
  }

  public static Component dual(String lang, String main, String alt) {
    if (alt != null && !alt.isEmpty() && !alt.equals(main)) {
      return "ru".equals(lang)
          ? dual(Component.literal(main), Component.literal(alt))
          : dual(Component.literal(alt), Component.literal(main));
    } else {
      return Component.literal(main);
    }
  }

  public static Component dual(Component ru, Component en) {
    return (Component)
        (ru.equals(en)
            ? ru
            : Component.translatableWithFallback("spelllearn.dual", "%1$s", new Object[] {ru, en}));
  }

  public static String at(List<List<String>> alt, int r, int i, String main) {
    return r >= 0 && r < alt.size() && i >= 0 && i < alt.get(r).size() ? alt.get(r).get(i) : main;
  }

  public record Two(String main, String alt) {}
}
