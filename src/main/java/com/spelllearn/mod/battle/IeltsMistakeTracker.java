package com.spelllearn.mod.battle;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spelllearn.mod.SpellLearnMod;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.FMLPaths;

public final class IeltsMistakeTracker {
  private static final String DIR_NAME = "ielts-analytics";
  private static final String JSON_FILE = "mistakes.json";
  private static final String SUMMARY_FILE = "summary.md";
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
  private static Path customDir;

  private IeltsMistakeTracker() {}

  public static synchronized void setDirectoryForTests(Path dir) {
    customDir = dir;
  }

  private static Path analyticsDir() {
    if (customDir != null) {
      return customDir;
    }
    try {
      Path cfg = FMLPaths.CONFIGDIR.get();
      if (cfg != null) {
        return cfg.resolve(DIR_NAME);
      }
    } catch (Throwable ignored) {
    }
    return Path.of("config", DIR_NAME);
  }

  public static synchronized IeltsMistakeTracker.Snapshot recordSession(
      String skill, String topic, int bandScore, List<IeltsMistake> mistakes) {
    return recordSession(null, "", skill, topic, bandScore, mistakes);
  }

  public static synchronized IeltsMistakeTracker.Snapshot recordSession(
      String playerKey,
      String playerName,
      String skill,
      String topic,
      int bandScore,
      List<IeltsMistake> mistakes) {
    State state = loadState(playerKey);
    String nowStamp =
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    String todayIso = LocalDate.now().toString();
    String normSkill =
        skill != null && skill.strip().toLowerCase(Locale.ROOT).startsWith("speak")
            ? "speaking"
            : "writing";

    Set<String> hitCategories = new HashSet<>();
    int added = 0;
    if (mistakes != null) {
      for (IeltsMistake m : mistakes) {
        if (m == null) {
          continue;
        }
        String cat = IeltsMistake.normalizeCategory(m.category());
        hitCategories.add(cat);
        MutableCat stat = state.categories.computeIfAbsent(cat, MutableCat::new);
        stat.totalCount++;
        if ("speaking".equals(normSkill)) {
          stat.speakingCount++;
        } else {
          stat.writingCount++;
        }
        stat.cleanStreak = 0;
        stat.lastSeenIso = todayIso;
        if (!m.quote().isBlank() || !m.fix().isBlank()) {
          stat.examples.add(
              0,
              new Example(
                  todayIso,
                  normSkill,
                  m.quote() == null ? "" : m.quote().strip(),
                  m.fix() == null ? "" : m.fix().strip(),
                  m.reasonRu() == null ? "" : m.reasonRu().strip()));
          while (stat.examples.size() > 12) {
            stat.examples.remove(stat.examples.size() - 1);
          }
        }
        added++;
      }
    }

    for (Map.Entry<String, MutableCat> entry : state.categories.entrySet()) {
      if (!hitCategories.contains(entry.getKey())) {
        entry.getValue().cleanStreak++;
      }
    }

    state.totalSessions++;
    state.totalMistakes += added;
    state.sessions.add(
        0,
        new SessionRecord(
            nowStamp,
            todayIso,
            normSkill,
            topic == null ? "" : topic,
            bandScore,
            added,
            List.copyOf(hitCategories)));
    while (state.sessions.size() > 200) {
      state.sessions.remove(state.sessions.size() - 1);
    }

    saveState(playerKey, playerName, state);
    return toSnapshot(state);
  }

  public static synchronized IeltsMistakeTracker.Snapshot reloadAndSnapshot() {
    return reloadAndSnapshot(null);
  }

  public static synchronized IeltsMistakeTracker.Snapshot reloadAndSnapshot(String playerKey) {
    return toSnapshot(loadState(playerKey));
  }

  public static synchronized void recordExamHistory(
      String playerKey,
      String playerName,
      String skill,
      String topic,
      int bandScore,
      int targetScore,
      boolean passed,
      String mobName) {
    recordExamHistory(
        playerKey, playerName, skill, topic, bandScore, targetScore, passed, mobName, "en");
  }

  public static synchronized void recordExamHistory(
      String playerKey,
      String playerName,
      String skill,
      String topic,
      int bandScore,
      int targetScore,
      boolean passed,
      String mobName,
      String program) {
    try {
      Path file = historyFile(playerKey);
      Files.createDirectories(file.getParent());
      JsonObject row = new JsonObject();
      row.addProperty(
          "timestamp",
          LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
      row.addProperty("player", playerName == null ? "" : playerName);
      row.addProperty("program", program == null || program.isBlank() ? "en" : program);
      row.addProperty("skill", skill == null ? "" : skill);
      row.addProperty("topic", topic == null ? "" : topic);
      row.addProperty("band", bandScore);
      row.addProperty("target", targetScore);
      row.addProperty("passed", passed);
      row.addProperty("mob", mobName == null ? "" : mobName);
      Files.writeString(
          file,
          row + "\n",
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Failed recording exam history: {}", e.toString());
    }
  }

  public static synchronized List<ExamHistoryEntry> recentHistory(String playerKey, int limit) {
    Path file = historyFile(playerKey);
    if (!Files.isRegularFile(file)) {
      return List.of();
    }
    List<ExamHistoryEntry> out = new ArrayList<>();
    try {
      List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
      int cap = Math.max(1, limit);
      for (int i = lines.size() - 1; i >= 0 && out.size() < cap; i--) {
        String raw = lines.get(i).strip();
        if (raw.isEmpty()) {
          continue;
        }
        try {
          JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
          String program = str(o, "program");
          out.add(
              new ExamHistoryEntry(
                  str(o, "timestamp"),
                  str(o, "player"),
                  str(o, "skill"),
                  str(o, "topic"),
                  num(o, "band", 0),
                  num(o, "target", 60),
                  o.has("passed") && o.get("passed").getAsBoolean(),
                  str(o, "mob"),
                  program.isBlank() ? "en" : program));
        } catch (Exception ignored) {
        }
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Failed reading IELTS exam history: {}", e.toString());
    }
    return List.copyOf(out);
  }

  static String safeKey(String playerKey) {
    if (playerKey == null || playerKey.isBlank()) {
      return "";
    }
    String cleaned = playerKey.strip().replaceAll("[^a-zA-Z0-9_-]", "_");
    while (cleaned.startsWith("_") && cleaned.length() > 1) {
      cleaned = cleaned.substring(1);
    }
    return cleaned.isEmpty() ? "unknown" : cleaned;
  }

  private static Path jsonFile(String playerKey) {
    String key = safeKey(playerKey);
    if (key.isEmpty()) {
      return analyticsDir().resolve(JSON_FILE);
    }
    return analyticsDir().resolve("players").resolve(key + ".json");
  }

  private static Path summaryFile(String playerKey) {
    String key = safeKey(playerKey);
    if (key.isEmpty()) {
      return analyticsDir().resolve(SUMMARY_FILE);
    }
    return analyticsDir().resolve("players").resolve(key + "_summary.md");
  }

  private static Path historyFile(String playerKey) {
    String key = safeKey(playerKey);
    if (key.isEmpty()) {
      return analyticsDir().resolve("history.jsonl");
    }
    return analyticsDir().resolve("players").resolve(key + "_history.jsonl");
  }

  private static Snapshot toSnapshot(State state) {
    List<CategoryStat> cats = new ArrayList<>();
    for (MutableCat c : state.categories.values()) {
      cats.add(
          new CategoryStat(
              c.category,
              c.totalCount,
              c.writingCount,
              c.speakingCount,
              c.cleanStreak,
              c.lastSeenIso,
              List.copyOf(c.examples)));
    }
    cats.sort(
        Comparator.comparingInt(CategoryStat::totalCount)
            .reversed()
            .thenComparing(CategoryStat::category));

    List<String> drills = new ArrayList<>();
    for (CategoryStat c : cats) {
      if (drills.size() >= 3) {
        break;
      }
      if (c.totalCount() > 0 && c.cleanStreak() < 3) {
        drills.add(recommendedDrillFor(c.category()));
      }
    }
    if (drills.isEmpty()) {
      drills.add("Чистые сессии! Продолжай чередовать Task 1 и Speaking Part 2–3.");
    }
    return new Snapshot(
        state.totalSessions, state.totalMistakes, List.copyOf(cats), List.copyOf(drills));
  }

  public static String recommendedDrillFor(String category) {
    return switch (IeltsMistake.normalizeCategory(category)) {
      case "PASSIVE_MISSING_BE" ->
          "Пассив (is/are/be + V3): отработай Process Diagram на обычных мобах + проверку каждого глагола.";
      case "SV_AGREEMENT" ->
          "Согласование -s: прогони Dictogloss 3-в-1 на сайте и проверяй связки people vs it.";
      case "ARTICLE_A_AN" ->
          "Артикли a/an/the: читай вслух каждый абзац в конце Writing и проверяй единственное число.";
      case "SPELLING" ->
          "Орфография (Big-6): запомни society, business, rehabilitation, according, I с заглавной.";
      case "TENSE_ASPECT" ->
          "Времена & would: факты в Part 1/Task 1 пиши в Present Simple / Past Simple вместо лишнего would.";
      case "GERUND_INFINITIVE" ->
          "Герундий & модалы: keep criminals вместо to keep в роли подлежащего; ноль to после should/must.";
      case "PRONUNCIATION" ->
          "Произношение (/θ/ в healthy/threat/other): переслушивай TTS-примеры и повторяй фразу вслух.";
      case "WORD_STRESS" ->
          "Ударение (AC-tive, ca-REER, e-CO-no-my): повторяй ударный слог громче и чётче.";
      case "FLUENCY_PAUSE" ->
          "Беглость речи: используй связки Well / To be honest / As a result вместо долгих пауз.";
      case "TASK_ACHIEVEMENT" ->
          "Task Achievement: в Task 1 всегда выделяй отдельный Overview с общим трендом без цифр.";
      case "LINKING_COHESION" ->
          "Связность: в Task 1 заменяй firstly/moreover на while / whereas / surpassing.";
      case "WORD_CHOICE" ->
          "Лексика и коллокации: 10 мин Reverse Cloze + Forced Output перед сном на сайте.";
      default -> "Общий разбор: проверяй 5-минутный чеклист Big-6 перед отправкой.";
    };
  }

  private static State loadState(String playerKey) {
    State st = new State();
    Path file = jsonFile(playerKey);
    if (!Files.isRegularFile(file)) {
      return st;
    }
    try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      JsonObject root = JsonParser.parseReader(r).getAsJsonObject();
      st.totalSessions = num(root, "totalSessions", 0);
      st.totalMistakes = num(root, "totalMistakes", 0);
      if (root.has("categories") && root.get("categories").isJsonObject()) {
        JsonObject cats = root.getAsJsonObject("categories");
        for (Map.Entry<String, JsonElement> e : cats.entrySet()) {
          if (!e.getValue().isJsonObject()) {
            continue;
          }
          JsonObject c = e.getValue().getAsJsonObject();
          String catKey = IeltsMistake.normalizeCategory(e.getKey());
          MutableCat mc = new MutableCat(catKey);
          mc.totalCount = num(c, "totalCount", 0);
          mc.writingCount = num(c, "writingCount", 0);
          mc.speakingCount = num(c, "speakingCount", 0);
          mc.cleanStreak = num(c, "cleanStreak", 0);
          mc.lastSeenIso = str(c, "lastSeenIso");
          if (c.has("recentExamples") && c.get("recentExamples").isJsonArray()) {
            for (JsonElement exEl : c.getAsJsonArray("recentExamples")) {
              if (exEl.isJsonObject()) {
                JsonObject ex = exEl.getAsJsonObject();
                mc.examples.add(
                    new Example(
                        str(ex, "isoDate"),
                        str(ex, "skill"),
                        str(ex, "quote"),
                        str(ex, "fix"),
                        str(ex, "reasonRu")));
              }
            }
          }
          st.categories.put(catKey, mc);
        }
      }
      if (root.has("sessions") && root.get("sessions").isJsonArray()) {
        for (JsonElement sEl : root.getAsJsonArray("sessions")) {
          if (sEl.isJsonObject()) {
            JsonObject s = sEl.getAsJsonObject();
            List<String> sc = new ArrayList<>();
            if (s.has("categories") && s.get("categories").isJsonArray()) {
              for (JsonElement ce : s.getAsJsonArray("categories")) {
                if (ce.isJsonPrimitive()) {
                  sc.add(ce.getAsString());
                }
              }
            }
            st.sessions.add(
                new SessionRecord(
                    str(s, "timestamp"),
                    str(s, "isoDate"),
                    str(s, "skill"),
                    str(s, "topic"),
                    num(s, "bandScore", 0),
                    num(s, "mistakeCount", 0),
                    List.copyOf(sc)));
          }
        }
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn(
          "Failed loading IELTS mistake analytics {}: {}", file, e.toString());
    }
    return st;
  }

  private static void saveState(String playerKey, String playerName, State st) {
    try {
      Path jFile = jsonFile(playerKey);
      Files.createDirectories(jFile.getParent());

      JsonObject root = new JsonObject();
      root.addProperty("totalSessions", st.totalSessions);
      root.addProperty("totalMistakes", st.totalMistakes);
      JsonObject catsObj = new JsonObject();
      for (Map.Entry<String, MutableCat> e : st.categories.entrySet()) {
        MutableCat mc = e.getValue();
        JsonObject c = new JsonObject();
        c.addProperty("totalCount", mc.totalCount);
        c.addProperty("writingCount", mc.writingCount);
        c.addProperty("speakingCount", mc.speakingCount);
        c.addProperty("cleanStreak", mc.cleanStreak);
        c.addProperty("lastSeenIso", mc.lastSeenIso);
        JsonArray exArr = new JsonArray();
        for (Example ex : mc.examples) {
          JsonObject xo = new JsonObject();
          xo.addProperty("isoDate", ex.isoDate());
          xo.addProperty("skill", ex.skill());
          xo.addProperty("quote", ex.quote());
          xo.addProperty("fix", ex.fix());
          xo.addProperty("reasonRu", ex.reasonRu());
          exArr.add(xo);
        }
        c.add("recentExamples", exArr);
        catsObj.add(e.getKey(), c);
      }
      root.add("categories", catsObj);

      JsonArray sessArr = new JsonArray();
      for (SessionRecord s : st.sessions) {
        JsonObject so = new JsonObject();
        so.addProperty("timestamp", s.timestamp());
        so.addProperty("isoDate", s.isoDate());
        so.addProperty("skill", s.skill());
        so.addProperty("topic", s.topic());
        so.addProperty("bandScore", s.bandScore());
        so.addProperty("mistakeCount", s.mistakeCount());
        JsonArray ca = new JsonArray();
        for (String cat : s.categories()) {
          ca.add(cat);
        }
        so.add("categories", ca);
        sessArr.add(so);
      }
      root.add("sessions", sessArr);
      Files.writeString(jFile, GSON.toJson(root) + "\n", StandardCharsets.UTF_8);

      Snapshot snap = toSnapshot(st);
      StringBuilder md = new StringBuilder();
      md.append("# IELTS Systematic Mistake Analytics");
      if (playerName != null && !playerName.isBlank()) {
        md.append(" — ").append(playerName);
      }
      md.append("\n\n");
      md.append("- **Total Sessions:** ").append(snap.totalSessions()).append("\n");
      md.append("- **Total Mistakes Logged:** ").append(snap.totalMistakes()).append("\n\n");
      md.append("## Top Systematic Errors (for Targeted Drills)\n\n");
      for (CategoryStat cs : snap.topCategories()) {
        md.append("- **")
            .append(IeltsMistake.labelRu(cs.category()))
            .append("** (`")
            .append(cs.category())
            .append("`): **")
            .append(cs.totalCount())
            .append("** (Writing: ")
            .append(cs.writingCount())
            .append(", Speaking: ")
            .append(cs.speakingCount())
            .append(" | Clean streak: ")
            .append(cs.cleanStreak())
            .append(")\n");
        for (int i = 0; i < Math.min(2, cs.recentExamples().size()); i++) {
          Example ex = cs.recentExamples().get(i);
          md.append("  - `")
              .append(ex.quote())
              .append("` -> `")
              .append(ex.fix())
              .append("` (")
              .append(ex.reasonRu())
              .append(")\n");
        }
      }
      md.append("\n## Recommended Drills\n\n");
      for (String d : snap.recommendedDrills()) {
        md.append("- ").append(d).append("\n");
      }
      Files.writeString(summaryFile(playerKey), md.toString(), StandardCharsets.UTF_8);
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Failed saving IELTS mistake analytics: {}", e.toString());
    }
  }

  private static String str(JsonObject o, String key) {
    return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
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

  public record Example(String isoDate, String skill, String quote, String fix, String reasonRu) {}

  public record CategoryStat(
      String category,
      int totalCount,
      int writingCount,
      int speakingCount,
      int cleanStreak,
      String lastSeenIso,
      List<Example> recentExamples) {}

  public record SessionRecord(
      String timestamp,
      String isoDate,
      String skill,
      String topic,
      int bandScore,
      int mistakeCount,
      List<String> categories) {}

  public record ExamHistoryEntry(
      String timestamp,
      String player,
      String skill,
      String topic,
      int bandScore,
      int targetScore,
      boolean passed,
      String mobName,
      String program) {
    public ExamHistoryEntry(
        String timestamp,
        String player,
        String skill,
        String topic,
        int bandScore,
        int targetScore,
        boolean passed,
        String mobName) {
      this(timestamp, player, skill, topic, bandScore, targetScore, passed, mobName, "en");
    }
  }

  public record Snapshot(
      int totalSessions,
      int totalMistakes,
      List<CategoryStat> topCategories,
      List<String> recommendedDrills) {}

  private static final class MutableCat {
    final String category;
    int totalCount;
    int writingCount;
    int speakingCount;
    int cleanStreak;
    String lastSeenIso = "";
    final List<Example> examples = new ArrayList<>();

    MutableCat(String category) {
      this.category = category;
    }
  }

  private static final class State {
    int totalSessions;
    int totalMistakes;
    final Map<String, MutableCat> categories = new HashMap<>();
    final List<SessionRecord> sessions = new ArrayList<>();
  }
}
