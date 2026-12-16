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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Progress {
  public static final int FIRST = 2;
  public static final int LAST = 5;
  private static final Pattern KEY = Pattern.compile("^(intro|win|lose)([2-5]) *:(.*)$");
  private static final Map<String, Map<String, Progress.Block>> BY_LANG = new HashMap<>();

  private Progress() {}

  public static int maxWins(int tier, int config) {
    if (tier >= 5) {
      return 1;
    } else {
      return tier <= 1 ? config : Math.min(3, config);
    }
  }

  public static int stage(int winsBefore, int maxWins) {
    return winsBefore <= 0 ? 0 : (2 * winsBefore >= maxWins ? 2 : 1);
  }

  public static synchronized Progress.Block of(String id, String lang) {
    return BY_LANG
        .computeIfAbsent(lang, l -> load("/assets/spelllearn/verses/" + l + "_progress.txt"))
        .get(id);
  }

  private static Progress.Meeting meeting(Progress.Block b, int n) {
    return b.meetings.computeIfAbsent(
        n,
        k ->
            new Progress.Meeting(
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>()));
  }

  private static Map<String, Progress.Block> load(String file) {
    Map<String, Progress.Block> out = new HashMap<>();

    try (InputStream in = Progress.class.getResourceAsStream(file)) {
      label156:
      {
        if (in != null) {
          BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
          Progress.Block cur = null;
          List<String> verse = null;

          while (true) {
            String line;
            if ((line = r.readLine()) == null) {
              break label156;
            }

            String t = line.strip();
            if (!t.isEmpty() && !t.startsWith("#")) {
              if (t.startsWith("@")) {
                String id = t.substring(1).strip().toLowerCase(Locale.ROOT);
                if (!id.contains(":") && !id.startsWith("default_")) {
                  id = "minecraft:" + id;
                }

                cur = new Progress.Block(new ArrayList<>(), new HashMap<>());
                out.put(id, cur);
                verse = null;
              } else if (cur != null) {
                if (t.length() == 2
                    && t.charAt(0) == '='
                    && t.charAt(1) >= '2'
                    && t.charAt(1) <= '5') {
                  verse = new ArrayList<>();
                  meeting(cur, t.charAt(1) - '0').verses.add(verse);
                } else {
                  String low = t.toLowerCase(Locale.ROOT);
                  Matcher m = KEY.matcher(low);
                  if (low.startsWith("fear:")) {
                    cur.fear.add(t.substring(5).strip());
                  } else if (m.matches()) {
                    Progress.Meeting mt = meeting(cur, m.group(2).charAt(0) - '0');
                    String text = t.substring(t.indexOf(58) + 1).strip();

                    (switch (m.group(1)) {
                          case "intro" -> mt.intro;
                          case "win" -> mt.win;
                          default -> mt.lose;
                        })
                        .add(text);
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
      SpellLearnMod.LOGGER.warn("Progress verses not read {}: {}", file, e.toString());
    }

    for (Progress.Block b : out.values()) {
      for (Progress.Meeting mt : b.meetings.values()) {
        mt.verses.removeIf(List::isEmpty);

        for (List<String> v : mt.verses) {
          while (v.size() > 4) {
            v.remove(v.size() - 1);
          }

          while (v.size() < 4) {
            v.add("...");
          }
        }
      }
    }

    return out;
  }

  public record Block(List<String> fear, Map<Integer, Progress.Meeting> meetings) {
    public Progress.Meeting meeting(int n) {
      return this.meetings.get(n);
    }
  }

  public record Meeting(
      List<String> intro, List<String> win, List<String> lose, List<List<String>> verses) {}
}
