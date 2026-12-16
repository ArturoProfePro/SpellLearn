package com.spelllearn.mod.battle;

import com.spelllearn.mod.SpellLearnMod;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public final class RhymeBank {
  private static final List<List<String>> BUILTIN =
      List.of(
          List.of("играть", "сказать", "кричать", "молчать", "летать", "встать"),
          List.of("домой", "герой", "порой", "ночной", "такой", "живой"),
          List.of("горит", "молчит", "стучит", "летит", "болит", "звучит"),
          List.of("урок", "кусок", "восток", "порог", "звонок", "песок"),
          List.of("давай", "сарай", "край", "играй", "рай", "лай"),
          List.of("машина", "вершина", "причина", "картина", "лавина", "мужчина"),
          List.of("огонь", "ладонь", "конь", "вонь", "тронь"),
          List.of("алмаз", "приказ", "сейчас", "раз", "глаз", "показ"));
  private static final Map<String, List<RhymeBank.Group>> BY_LANG = new HashMap<>();
  public static final int BLOCK = 4;
  private static final double RARE_CHANCE = 0.15;

  private RhymeBank() {}

  private static synchronized List<RhymeBank.Group> groups(String lang) {
    List<RhymeBank.Group> own =
        BY_LANG.computeIfAbsent(lang, l -> load("/assets/spelllearn/rhymes/" + l + ".txt"));
    return own.isEmpty() && !lang.equals("ru") ? groups(lang.equals("de") ? "en" : "ru") : own;
  }

  private static List<RhymeBank.Group> load(String file) {
    List<RhymeBank.Group> out = new ArrayList<>();

    try (InputStream in = RhymeBank.class.getResourceAsStream(file)) {
      if (in != null) {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));

        String line;
        while ((line = r.readLine()) != null) {
          RhymeBank.Group g = parse(line);
          if (g != null) {
            out.add(g);
          }
        }
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Rhymes not read {}: {}", file, e.toString());
    }

    if (out.isEmpty() && file.endsWith("/ru.txt")) {
      for (List<String> words : BUILTIN) {
        out.add(new RhymeBank.Group(1, false, words, words, List.of()));
      }
    }

    return out;
  }

  private static RhymeBank.Group parse(String line) {
    String t = line.strip();
    if (!t.isEmpty() && !t.startsWith("#")) {
      int bar = t.indexOf(124);
      if (bar < 0) {
        return null;
      }

      String head = t.substring(0, bar).strip();
      boolean oddGroup = head.endsWith("~");

      int level;
      try {
        level = Integer.parseInt(oddGroup ? head.substring(0, head.length() - 1).strip() : head);
      } catch (NumberFormatException e) {
        return null;
      }

      List<String> all = new ArrayList<>();
      List<String> clean = new ArrayList<>();
      List<String> rare = new ArrayList<>();

      for (String raw : t.substring(bar + 1).strip().split("\\s+")) {
        String w = raw;
        boolean mat = false;
        boolean odd = false;

        while (w.endsWith("*") || w.endsWith("~")) {
          if (w.endsWith("*")) {
            mat = true;
          } else {
            odd = true;
          }

          w = w.substring(0, w.length() - 1);
        }

        if (!w.isEmpty() && !all.contains(w)) {
          all.add(w);
          if (!mat) {
            clean.add(w);
          }

          if (odd) {
            rare.add(w);
          }
        }
      }

      return all.size() < 2
          ? null
          : new RhymeBank.Group(Math.max(1, Math.min(3, level)), oddGroup, all, clean, rare);
    } else {
      return null;
    }
  }

  public static List<List<String>> forRounds(
      String lang,
      int tier,
      int stage,
      int rounds,
      int lines,
      boolean mat,
      boolean easy,
      Random random,
      List<String> recent) {
    double[] w = weights(tier, stage);
    List<List<RhymeBank.Group>> pools =
        List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());

    for (RhymeBank.Group g : groups(lang)) {
      if (easy) {
        g = g.simple();
      }

      if (g != null && g.words(mat).size() >= 2) {
        pools.get(g.level - 1).add(g);
      }
    }

    for (List<RhymeBank.Group> pool : pools) {
      Collections.shuffle(pool, random);
      pool.sort(
          Comparator.<RhymeBank.Group>comparingInt(gx -> gx.odd ? 0 : 1)
              .thenComparing(
                  Comparator.<RhymeBank.Group>comparingInt(gx -> recent.indexOf(gx.key()))
                      .reversed()));
    }

    List<Integer> order = new ArrayList<>(List.of(0, 1, 2));
    order.sort(Comparator.<Integer>comparingDouble(ix -> w[ix]).reversed());
    List<RhymeBank.Group> used = new ArrayList<>();
    List<List<String>> out = new ArrayList<>();

    for (int r = 0; r < rounds; r++) {
      List<String> round = new ArrayList<>();

      while (round.size() < lines) {
        int need = Math.min(4, lines - round.size());
        RhymeBank.Group g = take(pools.get(roll(w, random)), need, mat, recent);

        for (int i : order) {
          if (g == null && w[i] > 0.0) {
            g = take(pools.get(i), need, mat, recent);
          }
        }

        for (int i : order) {
          if (g == null && w[i] > 0.0) {
            g = take(pools.get(i), need, mat, null);
          }
        }

        for (int i : order) {
          if (g == null) {
            g = take(pools.get(i), need, mat, null);
          }
        }

        if (g == null) {
          g = biggest(pools, used, mat);
        }

        used.add(g);
        recent.remove(g.key());
        recent.add(g.key());
        List<String> words = g.ordered(mat, random);

        for (int i = 0; i < need; i++) {
          round.add(words.get(i % words.size()));
        }
      }

      out.add(round);
    }

    return out;
  }

  static double[] weights(int tier, int stage) {
    int st = Math.max(0, Math.min(2, stage));

    return switch (tier) {
      case 1 -> new double[] {1.0 - 0.1 * st, 0.1 * st, 0.0};
      case 2 -> new double[] {0.5 - 0.1 * st, 0.5 + 0.1 * st, 0.0};
      case 3 -> new double[] {0.25, 0.75 - 0.05 * st, 0.05 * st};
      case 4 -> new double[] {0.0, 0.85 - 0.05 * st, 0.15 + 0.05 * st};
      default -> new double[] {0.0, 0.75 - 0.05 * st, 0.25 + 0.05 * st};
    };
  }

  private static int roll(double[] w, Random random) {
    double x = random.nextDouble() * (w[0] + w[1] + w[2]);

    for (int i = 0; i < 2; i++) {
      if (x < w[i]) {
        return i;
      }

      x -= w[i];
    }

    return 2;
  }

  private static RhymeBank.Group take(
      List<RhymeBank.Group> pool, int need, boolean mat, List<String> fresh) {
    for (int i = pool.size() - 1; i >= 0; i--) {
      RhymeBank.Group g = pool.get(i);
      if ((fresh == null || !fresh.contains(g.key())) && g.words(mat).size() >= need) {
        return pool.remove(i);
      }
    }

    return null;
  }

  private static RhymeBank.Group biggest(
      List<List<RhymeBank.Group>> pools, List<RhymeBank.Group> used, boolean mat) {
    RhymeBank.Group best = null;

    for (List<RhymeBank.Group> pool : List.of(pools.get(0), pools.get(1), pools.get(2), used)) {
      for (RhymeBank.Group g : pool) {
        if (best == null || g.words(mat).size() > best.words(mat).size()) {
          best = g;
        }
      }
    }

    if (best == null) {
      return new RhymeBank.Group(1, false, BUILTIN.get(0), BUILTIN.get(0), List.of());
    }

    for (List<RhymeBank.Group> pool : pools) {
      pool.remove(best);
    }

    return best;
  }

  public static String norm(String word) {
    return word.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("[^\\p{L}\\p{N}]+", "");
  }

  private record Group(
      int level, boolean odd, List<String> all, List<String> clean, List<String> rare) {
    List<String> words(boolean mat) {
      return mat ? this.all : this.clean;
    }

    List<String> ordered(boolean mat, Random random) {
      List<String> common = new ArrayList<>();
      List<String> odd = new ArrayList<>();

      for (String w : this.words(mat)) {
        (this.rare.contains(w) ? odd : common).add(w);
      }

      Collections.shuffle(common, random);
      Collections.shuffle(odd, random);
      if (!odd.isEmpty() && !common.isEmpty() && random.nextDouble() < 0.15) {
        common.add(random.nextInt(Math.min(4, common.size())), odd.remove(0));
      }

      common.addAll(odd);
      return common;
    }

    RhymeBank.Group simple() {
      if (this.level != 1 || this.odd) {
        return null;
      }

      if (this.rare.isEmpty()) {
        return this;
      }

      List<String> a = new ArrayList<>(this.all);
      List<String> c = new ArrayList<>(this.clean);
      a.removeAll(this.rare);
      c.removeAll(this.rare);
      return a.size() < 4 ? null : new RhymeBank.Group(1, false, a, c, List.of());
    }

    String key() {
      return this.all.get(0) + "/" + this.all.get(1);
    }
  }
}
