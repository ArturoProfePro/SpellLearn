package com.spelllearn.mod.battle;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spelllearn.mod.SpellLearnMod;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraftforge.fml.loading.FMLPaths;

public final class IeltsDailyPlan {
  private static final String CONFIG_FILE = "daily_plan.json";
  private static final String DIR_NAME = "ielts-offline";
  private static final String FALLBACK_RESOURCE = "/assets/spelllearn/ielts/daily_plan.json";
  private static final LocalDate EXAM_DATE = LocalDate.of(2026, 12, 29);
  private static List<IeltsDailyPlan.DayPlan> cached;

  private IeltsDailyPlan() {}

  private static Path offlineDir() {
    try {
      Path cfg = FMLPaths.CONFIGDIR.get();
      if (cfg != null) {
        return cfg.resolve(DIR_NAME);
      }
    } catch (Throwable ignored) {
    }
    return null;
  }

  private static JsonArray loadArray() {
    Path dir = offlineDir();
    if (dir != null) {
      Path file = dir.resolve(CONFIG_FILE);
      if (Files.isRegularFile(file)) {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
          return JsonParser.parseReader(r).getAsJsonArray();
        } catch (Exception e) {
          SpellLearnMod.LOGGER.warn("Failed reading {}: {}", file, e.toString());
        }
      }
    }
    try (InputStream in = IeltsDailyPlan.class.getResourceAsStream(FALLBACK_RESOURCE)) {
      if (in != null) {
        return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
            .getAsJsonArray();
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.error("Failed reading {}: {}", FALLBACK_RESOURCE, e.toString());
    }
    return new JsonArray();
  }

  private static String str(JsonObject o, String key) {
    return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString().strip() : "";
  }

  private static int num(JsonObject o, String key, int def) {
    if (o.has(key) && o.get(key).isJsonPrimitive()) {
      try {
        return o.get(key).getAsInt();
      } catch (Exception ignored) {
      }
    }
    return def;
  }

  private static List<String> strList(JsonObject o, String key) {
    List<String> out = new ArrayList<>();
    if (o.has(key) && o.get(key).isJsonArray()) {
      for (JsonElement el : o.getAsJsonArray(key)) {
        if (el.isJsonPrimitive()) {
          String v = el.getAsString().strip();
          if (!v.isEmpty()) {
            out.add(v);
          }
        }
      }
    }
    return List.copyOf(out);
  }

  public static synchronized List<IeltsDailyPlan.DayPlan> all() {
    if (cached == null) {
      JsonArray arr = loadArray();
      List<IeltsDailyPlan.DayPlan> out = new ArrayList<>();
      for (JsonElement el : arr) {
        if (el.isJsonObject()) {
          JsonObject o = el.getAsJsonObject();
          out.add(
              new IeltsDailyPlan.DayPlan(
                  num(o, "day", out.size() + 1),
                  str(o, "isoDate"),
                  str(o, "title"),
                  str(o, "focus"),
                  str(o, "siteNote"),
                  num(o, "speakingGoal", 2),
                  num(o, "readingGoal", 1),
                  num(o, "listeningGoal", 1),
                  num(o, "writingGoal", 1),
                  num(o, "speakingTierMin", 1),
                  num(o, "speakingTierMax", 5),
                  strList(o, "speakingIds"),
                  str(o, "writingPromptId")));
        }
      }
      cached = List.copyOf(out);
    }
    return cached;
  }

  public static IeltsDailyPlan.DayPlan today() {
    return forDate(LocalDate.now());
  }

  public static IeltsDailyPlan.DayPlan forDate(LocalDate date) {
    List<IeltsDailyPlan.DayPlan> plans = all();
    if (plans.isEmpty()) {
      return new IeltsDailyPlan.DayPlan(
          5,
          date == null ? LocalDate.now().toString() : date.toString(),
          "IELTS Practice",
          "Speak clearly with 0 Big-6 bugs",
          "Check engnovate-obliteration.vercel.app/trainer",
          2,
          1,
          1,
          1,
          1,
          5,
          List.of(),
          "t2-maria-prison");
    }
    LocalDate target = date == null ? LocalDate.now() : date;
    String iso = target.toString();
    for (IeltsDailyPlan.DayPlan p : plans) {
      if (iso.equals(p.isoDate())) {
        return p;
      }
    }
    String firstIso = plans.get(0).isoDate();
    if (!firstIso.isEmpty() && iso.compareTo(firstIso) < 0) {
      return plans.get(0);
    }
    return plans.get(plans.size() - 1);
  }

  public static long daysUntilExam(LocalDate date) {
    LocalDate from = date == null ? LocalDate.now() : date;
    return ChronoUnit.DAYS.between(from, EXAM_DATE);
  }

  public static int goalFor(IeltsDailyPlan.DayPlan plan, IeltsSkill skill) {
    if (plan == null || skill == null) {
      return 0;
    }
    return switch (skill) {
      case SPEAKING -> Math.max(0, plan.speakingGoal());
      case READING -> Math.max(0, plan.readingGoal());
      case LISTENING -> Math.max(0, plan.listeningGoal());
      case WRITING -> Math.max(0, plan.writingGoal());
    };
  }

  public static boolean isComplete(IeltsDailyPlan.DayPlan plan, Map<IeltsSkill, Integer> done) {
    if (plan == null) {
      return false;
    }
    for (IeltsSkill s : IeltsSkill.values()) {
      int goal = goalFor(plan, s);
      int cur = done == null ? 0 : done.getOrDefault(s, 0);
      if (cur < goal) {
        return false;
      }
    }
    return true;
  }

  public static IeltsSkill nextNeededSkill(
      IeltsDailyPlan.DayPlan plan, Map<IeltsSkill, Integer> done, Random rng) {
    if (plan == null) {
      return null;
    }
    IeltsSkill[] order = {
      IeltsSkill.SPEAKING, IeltsSkill.READING, IeltsSkill.LISTENING, IeltsSkill.WRITING
    };
    List<IeltsSkill> needed = new ArrayList<>();
    for (IeltsSkill s : order) {
      int goal = goalFor(plan, s);
      int cur = done == null ? 0 : done.getOrDefault(s, 0);
      if (cur < goal) {
        needed.add(s);
      }
    }
    if (needed.isEmpty()) {
      return null;
    }
    return needed.get(0);
  }

  public static String formatProgress(IeltsDailyPlan.DayPlan plan, Map<IeltsSkill, Integer> done) {
    int s = done == null ? 0 : done.getOrDefault(IeltsSkill.SPEAKING, 0);
    int r = done == null ? 0 : done.getOrDefault(IeltsSkill.READING, 0);
    int l = done == null ? 0 : done.getOrDefault(IeltsSkill.LISTENING, 0);
    int w = done == null ? 0 : done.getOrDefault(IeltsSkill.WRITING, 0);
    return "S "
        + s
        + "/"
        + goalFor(plan, IeltsSkill.SPEAKING)
        + " | R "
        + r
        + "/"
        + goalFor(plan, IeltsSkill.READING)
        + " | L "
        + l
        + "/"
        + goalFor(plan, IeltsSkill.LISTENING)
        + " | W "
        + w
        + "/"
        + goalFor(plan, IeltsSkill.WRITING);
  }

  public record DayPlan(
      int day,
      String isoDate,
      String title,
      String focus,
      String siteNote,
      int speakingGoal,
      int readingGoal,
      int listeningGoal,
      int writingGoal,
      int speakingTierMin,
      int speakingTierMax,
      List<String> speakingIds,
      String writingPromptId) {}
}
