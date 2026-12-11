package com.freestyle.mod.battle;

import com.freestyle.mod.FreestyleMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import net.minecraftforge.fml.loading.FMLPaths;

public final class IeltsOfflineBank {
  private static final String DIR_NAME = "ielts-offline";
  private static List<IeltsOfflineBank.ReadingExam> readingCache;
  private static List<IeltsOfflineBank.ListeningExam> listeningCache;
  private static List<IeltsOfflineBank.WritingExam> writingCache;

  private IeltsOfflineBank() {}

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

  private static JsonArray loadArray(String configFile, String fallbackResource) {
    Path dir = offlineDir();
    if (dir != null) {
      Path file = dir.resolve(configFile);
      if (Files.isRegularFile(file)) {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
          return JsonParser.parseReader(r).getAsJsonArray();
        } catch (Exception e) {
          FreestyleMod.LOGGER.warn("Failed reading {}: {}", file, e.toString());
        }
      }
    }
    try (InputStream in = IeltsOfflineBank.class.getResourceAsStream(fallbackResource)) {
      if (in != null) {
        return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
            .getAsJsonArray();
      }
    } catch (Exception e) {
      FreestyleMod.LOGGER.error("Failed reading fallback {}: {}", fallbackResource, e.toString());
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
          out.add(el.getAsString());
        }
      }
    }
    return List.copyOf(out);
  }

  private static List<IeltsOfflineBank.ExamQuestion> questions(JsonObject o) {
    List<IeltsOfflineBank.ExamQuestion> out = new ArrayList<>();
    if (o.has("questions") && o.get("questions").isJsonArray()) {
      for (JsonElement el : o.getAsJsonArray("questions")) {
        if (el.isJsonObject()) {
          JsonObject q = el.getAsJsonObject();
          out.add(
              new IeltsOfflineBank.ExamQuestion(
                  num(q, "number", out.size() + 1),
                  str(q, "kind"),
                  str(q, "prompt"),
                  strList(q, "options"),
                  str(q, "answer"),
                  str(q, "evidence"),
                  str(q, "explanation")));
        }
      }
    }
    return List.copyOf(out);
  }

  public static synchronized List<IeltsOfflineBank.ReadingExam> readingExams() {
    if (readingCache == null) {
      JsonArray arr =
          loadArray("ielts_reading.json", "/assets/freestyle/ielts/reading_fallback.json");
      List<IeltsOfflineBank.ReadingExam> out = new ArrayList<>();
      for (JsonElement el : arr) {
        if (el.isJsonObject()) {
          JsonObject o = el.getAsJsonObject();
          out.add(
              new IeltsOfflineBank.ReadingExam(
                  str(o, "id"),
                  str(o, "title"),
                  num(o, "part", 1),
                  str(o, "passageTitle"),
                  strList(o, "paragraphs"),
                  str(o, "instructions"),
                  questions(o)));
        }
      }
      readingCache = List.copyOf(out);
    }
    return readingCache;
  }

  public static synchronized List<IeltsOfflineBank.ListeningExam> listeningExams() {
    if (listeningCache == null) {
      JsonArray arr =
          loadArray("ielts_listening.json", "/assets/freestyle/ielts/listening_fallback.json");
      List<IeltsOfflineBank.ListeningExam> out = new ArrayList<>();
      for (JsonElement el : arr) {
        if (el.isJsonObject()) {
          JsonObject o = el.getAsJsonObject();
          out.add(
              new IeltsOfflineBank.ListeningExam(
                  str(o, "id"),
                  str(o, "title"),
                  num(o, "part", 1),
                  str(o, "audioPath"),
                  num(o, "startTimeSec", 0),
                  str(o, "instructions"),
                  questions(o)));
        }
      }
      listeningCache = List.copyOf(out);
    }
    return listeningCache;
  }

  public static synchronized List<IeltsOfflineBank.WritingExam> writingExams() {
    if (writingCache == null) {
      JsonArray arr =
          loadArray("ielts_writing.json", "/assets/freestyle/ielts/writing_fallback.json");
      List<IeltsOfflineBank.WritingExam> out = new ArrayList<>();
      for (JsonElement el : arr) {
        if (el.isJsonObject()) {
          JsonObject o = el.getAsJsonObject();
          out.add(
              new IeltsOfflineBank.WritingExam(
                  str(o, "id"),
                  str(o, "task"),
                  str(o, "questionType"),
                  str(o, "topic"),
                  str(o, "prompt"),
                  str(o, "targetWords"),
                  num(o, "minutes", 40),
                  str(o, "tip")));
        }
      }
      writingCache = List.copyOf(out);
    }
    return writingCache;
  }

  public static IeltsOfflineBank.ReadingExam pickReading(Random rng, List<String> recent) {
    List<IeltsOfflineBank.ReadingExam> pool = readingExams();
    if (pool.isEmpty()) {
      throw new IllegalStateException("No offline Reading exams loaded");
    }
    List<IeltsOfflineBank.ReadingExam> fresh = new ArrayList<>();
    for (IeltsOfflineBank.ReadingExam r : pool) {
      if (recent == null || !recent.contains(r.id())) {
        fresh.add(r);
      }
    }
    List<IeltsOfflineBank.ReadingExam> cands = fresh.isEmpty() ? pool : fresh;
    IeltsOfflineBank.ReadingExam chosen = cands.get(rng.nextInt(cands.size()));
    remember(recent, chosen.id());
    return chosen;
  }

  public static IeltsOfflineBank.ListeningExam pickListening(Random rng, List<String> recent) {
    List<IeltsOfflineBank.ListeningExam> pool = listeningExams();
    if (pool.isEmpty()) {
      throw new IllegalStateException("No offline Listening exams loaded");
    }
    List<IeltsOfflineBank.ListeningExam> fresh = new ArrayList<>();
    for (IeltsOfflineBank.ListeningExam l : pool) {
      if (recent == null || !recent.contains(l.id())) {
        fresh.add(l);
      }
    }
    List<IeltsOfflineBank.ListeningExam> cands = fresh.isEmpty() ? pool : fresh;
    IeltsOfflineBank.ListeningExam chosen = cands.get(rng.nextInt(cands.size()));
    remember(recent, chosen.id());
    return chosen;
  }

  public static String writingTaskForTier(int tier) {
    return tier >= 4 ? "task2" : "task1";
  }

  public static List<IeltsOfflineBank.WritingExam> writingExamsByTask(String task) {
    List<IeltsOfflineBank.WritingExam> pool = writingExams();
    if (task == null || task.isBlank()) {
      return pool;
    }
    String clean = task.strip().toLowerCase(Locale.ROOT);
    List<IeltsOfflineBank.WritingExam> filtered = new ArrayList<>();
    for (IeltsOfflineBank.WritingExam w : pool) {
      if (clean.equals(w.task().strip().toLowerCase(Locale.ROOT))) {
        filtered.add(w);
      }
    }
    return filtered.isEmpty() ? pool : List.copyOf(filtered);
  }

  public static IeltsOfflineBank.WritingExam pickWritingForTask(
      String task, Random rng, List<String> recent) {
    List<IeltsOfflineBank.WritingExam> pool = writingExamsByTask(task);
    if (pool.isEmpty()) {
      throw new IllegalStateException("No offline Writing prompts loaded");
    }
    List<IeltsOfflineBank.WritingExam> fresh = new ArrayList<>();
    for (IeltsOfflineBank.WritingExam w : pool) {
      if (recent == null || !recent.contains(w.id())) {
        fresh.add(w);
      }
    }
    List<IeltsOfflineBank.WritingExam> cands = fresh.isEmpty() ? pool : fresh;
    IeltsOfflineBank.WritingExam chosen = cands.get(rng == null ? 0 : rng.nextInt(cands.size()));
    remember(recent, chosen.id());
    return chosen;
  }

  public static IeltsOfflineBank.WritingExam pickWritingByTaskOffset(String task, int offset) {
    List<IeltsOfflineBank.WritingExam> pool = writingExamsByTask(task);
    if (pool.isEmpty()) {
      throw new IllegalStateException("No offline Writing prompts loaded");
    }
    return pool.get(Math.floorMod(offset, pool.size()));
  }

  public static int indexOfWritingId(String id) {
    if (id == null || id.isBlank()) {
      return -1;
    }
    String clean = id.strip();
    List<IeltsOfflineBank.WritingExam> pool = writingExams();
    for (int i = 0; i < pool.size(); i++) {
      if (clean.equalsIgnoreCase(pool.get(i).id())) {
        return i;
      }
    }
    return -1;
  }

  public static IeltsOfflineBank.WritingExam pickWritingByIdOrIndex(
      String preferredId, int fallbackIndex) {
    int idx = indexOfWritingId(preferredId);
    return pickWriting(idx >= 0 ? idx : fallbackIndex);
  }

  public static IeltsOfflineBank.WritingExam pickWriting(int index) {
    List<IeltsOfflineBank.WritingExam> pool = writingExams();
    if (pool.isEmpty()) {
      throw new IllegalStateException("No offline Writing prompts loaded");
    }
    int idx = Math.floorMod(index, pool.size());
    return pool.get(idx);
  }

  private static void remember(List<String> recent, String id) {
    if (recent != null) {
      recent.remove(id);
      recent.add(id);
      while (recent.size() > 16) {
        recent.remove(0);
      }
    }
  }

  public record ExamQuestion(
      int number,
      String kind,
      String prompt,
      List<String> options,
      String answer,
      String evidence,
      String explanation) {}

  public record ReadingExam(
      String id,
      String title,
      int part,
      String passageTitle,
      List<String> paragraphs,
      String instructions,
      List<IeltsOfflineBank.ExamQuestion> questions) {}

  public record ListeningExam(
      String id,
      String title,
      int part,
      String audioPath,
      int startTimeSec,
      String instructions,
      List<IeltsOfflineBank.ExamQuestion> questions) {}

  public record WritingExam(
      String id,
      String task,
      String questionType,
      String topic,
      String prompt,
      String targetWords,
      int minutes,
      String tip) {}
}
