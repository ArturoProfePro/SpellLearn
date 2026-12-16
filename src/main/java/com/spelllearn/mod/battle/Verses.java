package com.spelllearn.mod.battle;

import com.spelllearn.mod.SpellLearnMod;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;

public final class Verses {
  public static final int LINES = 4;
  private static final List<String> DOTS = List.of("...", "...", "...", "...");
  private static final Map<String, Map<String, Verses.Section>> BY_LANG = new HashMap<>();

  private Verses() {}

  private static synchronized Map<String, Verses.Section> sections(String lang) {
    return BY_LANG.computeIfAbsent(lang, l -> load("/assets/spelllearn/verses/" + l + ".txt"));
  }

  public static Verses.Section forMob(ResourceLocation type, int tier, String lang) {
    List<Verses.Section> chain = new ArrayList<>();

    for (String l : fallback(lang)) {
      chain.add(sections(l).get(type.toString()));
      chain.add(sections(l).get("default_" + tier));
    }

    List<List<String>> verses = List.of(DOTS);
    String key = "default_" + tier;

    for (int i = 0; i < chain.size(); i++) {
      Verses.Section s = chain.get(i);
      if (s != null && !s.verses.isEmpty()) {
        verses = s.verses;
        if (i % 2 == 0) {
          key = soundKey(type);
        }

        if (i < 2 && !lang.equals("ru")) {
          key = lang + "." + key;
        }
        break;
      }
    }

    return new Verses.Section(
        key,
        first(chain, Verses.Section::lang, List.of()),
        first(chain, Verses.Section::aliases, List.of()),
        first(chain, Verses.Section::intro, List.of("...")),
        first(chain, Verses.Section::win, List.of("...")),
        first(chain, Verses.Section::lose, List.of("...")),
        verses);
  }

  private static List<String> fallback(String lang) {
    if ("ru".equals(lang)) {
      return List.of("ru");
    }
    if ("de".equals(lang)) {
      return List.of("de", "en");
    }
    return List.of(lang, "ru");
  }

  private static List<String> first(
      List<Verses.Section> chain, Function<Verses.Section, List<String>> get, List<String> none) {
    for (Verses.Section s : chain) {
      if (s != null && !get.apply(s).isEmpty()) {
        return get.apply(s);
      }
    }

    return none;
  }

  private static String soundKey(ResourceLocation type) {
    String path = type.getPath().replace('/', '.');
    return type.getNamespace().equals("minecraft") ? path : type.getNamespace() + "." + path;
  }

  private static Map<String, Verses.Section> load(String file) {
    Map<String, Verses.Section> out = new HashMap<>();

    try (InputStream in = Verses.class.getResourceAsStream(file)) {
      label131:
      {
        if (in != null) {
          BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
          Verses.Section cur = null;
          List<String> verse = null;

          while (true) {
            String line;
            if ((line = r.readLine()) == null) {
              break label131;
            }

            String t = line.strip();
            if (!t.isEmpty() && !t.startsWith("#")) {
              if (t.startsWith("@")) {
                String id = t.substring(1).strip().toLowerCase(Locale.ROOT);
                if (!id.contains(":") && !id.startsWith("default_")) {
                  id = "minecraft:" + id;
                }

                cur =
                    new Verses.Section(
                        id,
                        new ArrayList<>(),
                        new ArrayList<>(),
                        new ArrayList<>(),
                        new ArrayList<>(),
                        new ArrayList<>(),
                        new ArrayList<>());
                out.put(id, cur);
                verse = null;
              } else if (cur != null) {
                if (t.equals("=")) {
                  verse = new ArrayList<>();
                  cur.verses.add(verse);
                } else {
                  String low = t.toLowerCase(Locale.ROOT);
                  if (low.startsWith("lang:")) {
                    cur.lang.add(t.substring(5).strip());
                  } else if (low.startsWith("alias:")) {
                    cur.aliases.add(t.substring(6).strip());
                  } else if (low.startsWith("intro:")) {
                    cur.intro.add(t.substring(6).strip());
                  } else if (low.startsWith("win:")) {
                    cur.win.add(t.substring(4).strip());
                  } else if (low.startsWith("lose:")) {
                    cur.lose.add(t.substring(5).strip());
                  } else if (verse != null) {
                    verse.add(t);
                  }
                }
              }
            }
          }
        }

        return out;
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Verses not read {}: {}", file, e.toString());
    }

    for (Verses.Section s : out.values()) {
      s.verses.removeIf(List::isEmpty);

      for (List<String> v : s.verses) {
        while (v.size() > 4) {
          v.remove(v.size() - 1);
        }

        while (v.size() < 4) {
          v.add("...");
        }
      }
    }

    return out;
  }

  public record Section(
      String key,
      List<String> lang,
      List<String> aliases,
      List<String> intro,
      List<String> win,
      List<String> lose,
      List<List<String>> verses) {}
}
