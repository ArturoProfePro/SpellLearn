package com.spelllearn.mod.battle;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spelllearn.mod.SpellLearnMod;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import net.minecraftforge.fml.loading.FMLPaths;

public final class IeltsOfflineBank {
  private static final String DIR_NAME = "ielts-offline";
  private static final String SEEN_FILE = "seen_exams.json";
  private static final int MAX_RECENT_KEEP = 120;
  private static final int MAX_PERSISTED_SEEN = 240;
  private static final int READING_WINDOW_SIZE = 6;
  private static final int LISTENING_WINDOW_SIZE = 8;
  private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
  private static List<IeltsOfflineBank.ReadingExam> readingCache;
  private static List<IeltsOfflineBank.ListeningExam> listeningCache;
  private static List<IeltsOfflineBank.ListeningExam> rawListeningCache;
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
    JsonArray external = null;
    Path dir = offlineDir();
    if (dir != null) {
      Path file = dir.resolve(configFile);
      if (Files.isRegularFile(file)) {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
          external = JsonParser.parseReader(r).getAsJsonArray();
        } catch (Exception e) {
          SpellLearnMod.LOGGER.warn("Failed reading {}: {}", file, e.toString());
        }
      }
    }
    JsonArray embedded = null;
    try (InputStream in = IeltsOfflineBank.class.getResourceAsStream(fallbackResource)) {
      if (in != null) {
        embedded =
            JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                .getAsJsonArray();
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.error("Failed reading fallback {}: {}", fallbackResource, e.toString());
    }
    if (external != null && embedded != null) {
      return external.size() >= embedded.size() ? external : embedded;
    }
    if (external != null) {
      return external;
    }
    return embedded != null ? embedded : new JsonArray();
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

  private static List<Integer> intList(JsonObject o, String key) {
    List<Integer> out = new ArrayList<>();
    if (o.has(key) && o.get(key).isJsonArray()) {
      for (JsonElement el : o.getAsJsonArray(key)) {
        if (el.isJsonPrimitive()) {
          try {
            out.add(el.getAsInt());
          } catch (Exception ignored) {
          }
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
          List<String> options = new ArrayList<>();
          for (String option : strList(q, "options")) {
            options.add(IeltsTextSanitizer.clean(option));
          }
          String prompt = IeltsTextSanitizer.cleanPrompt(str(q, "prompt"));
          if (prompt.isBlank()) {
            prompt = IeltsTextSanitizer.clean(str(q, "prompt"));
          }
          int number = num(q, "number", out.size() + 1);
          List<Integer> numbers = intList(q, "numbers");
          out.add(
              new IeltsOfflineBank.ExamQuestion(
                  number,
                  str(q, "kind"),
                  prompt,
                  List.copyOf(options),
                  IeltsTextSanitizer.clean(str(q, "answer")),
                  IeltsTextSanitizer.clean(str(q, "evidence")),
                  IeltsTextSanitizer.clean(str(q, "explanation")),
                  IeltsTextSanitizer.clean(str(q, "instructions")),
                  numbers.isEmpty() ? List.of(number) : numbers));
        }
      }
    }
    return List.copyOf(out);
  }

  public static synchronized List<IeltsOfflineBank.ReadingExam> readingExams() {
    if (readingCache == null) {
      JsonArray arr =
          loadArray("ielts_reading.json", "/assets/spelllearn/ielts/reading_fallback.json");
      List<IeltsOfflineBank.ReadingExam> out = new ArrayList<>();
      for (JsonElement el : arr) {
        if (el.isJsonObject()) {
          JsonObject o = el.getAsJsonObject();
          List<String> paragraphs = new ArrayList<>();
          for (String paragraph : strList(o, "paragraphs")) {
            paragraphs.add(IeltsTextSanitizer.clean(paragraph));
          }
          List<IeltsOfflineBank.ExamQuestion> qs = questions(o);
          if (qs.isEmpty()) {
            continue;
          }
          out.add(
              new IeltsOfflineBank.ReadingExam(
                  str(o, "id"),
                  IeltsTextSanitizer.clean(str(o, "title")),
                  num(o, "part", 1),
                  IeltsTextSanitizer.clean(str(o, "passageTitle")),
                  List.copyOf(paragraphs),
                  IeltsTextSanitizer.clean(str(o, "instructions")),
                  qs));
        }
      }
      readingCache = List.copyOf(out);
    }
    return readingCache;
  }

  public static synchronized List<IeltsOfflineBank.ListeningExam> listeningExams() {
    if (listeningCache == null) {
      JsonArray arr =
          loadArray("ielts_listening.json", "/assets/spelllearn/ielts/listening_fallback.json");
      List<IeltsOfflineBank.ListeningExam> all = new ArrayList<>();
      List<IeltsOfflineBank.ListeningExam> playable = new ArrayList<>();
      for (JsonElement el : arr) {
        if (el.isJsonObject()) {
          JsonObject o = el.getAsJsonObject();
          String audioPath = str(o, "audioPath");
          List<IeltsOfflineBank.ExamQuestion> qs = questions(o);
          if (qs.isEmpty()) {
            continue;
          }
          List<String> transcript = new ArrayList<>();
          for (String paragraph : strList(o, "transcript")) {
            transcript.add(IeltsTextSanitizer.clean(paragraph));
          }
          IeltsOfflineBank.ListeningExam exam =
              new IeltsOfflineBank.ListeningExam(
                  str(o, "id"),
                  IeltsTextSanitizer.clean(str(o, "title")),
                  num(o, "part", 1),
                  audioPath,
                  num(o, "startTimeSec", 0),
                  List.copyOf(transcript),
                  IeltsTextSanitizer.clean(str(o, "instructions")),
                  qs);
          all.add(exam);
          if (!audioPath.isBlank()) {
            playable.add(exam);
          }
        }
      }
      rawListeningCache = List.copyOf(all);
      listeningCache = List.copyOf(playable);
    }
    return listeningCache;
  }

  /** Raw listening bank, including source tests whose audio is missing on the offline site. */
  public static synchronized List<IeltsOfflineBank.ListeningExam> rawListeningExams() {
    if (rawListeningCache == null) {
      listeningExams();
    }
    return rawListeningCache;
  }

  public static synchronized List<IeltsOfflineBank.WritingExam> writingExams() {
    if (writingCache == null) {
      JsonArray arr =
          loadArray("ielts_writing.json", "/assets/spelllearn/ielts/writing_fallback.json");
      List<IeltsOfflineBank.WritingExam> out = new ArrayList<>();
      for (JsonElement el : arr) {
        if (el.isJsonObject()) {
          JsonObject o = el.getAsJsonObject();
          out.add(
              new IeltsOfflineBank.WritingExam(
                  str(o, "id"),
                  str(o, "task"),
                  IeltsTextSanitizer.clean(str(o, "questionType")),
                  IeltsTextSanitizer.clean(str(o, "topic")),
                  IeltsTextSanitizer.clean(str(o, "prompt")),
                  IeltsTextSanitizer.clean(str(o, "targetWords")),
                  num(o, "minutes", 40),
                  IeltsTextSanitizer.clean(str(o, "tip")),
                  str(o, "imageResource")));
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
    Random r = rng != null ? rng : new Random();
    Set<String> seen = combinedSeen("reading", recent);
    List<IeltsOfflineBank.ReadingExam> fresh = new ArrayList<>();
    for (IeltsOfflineBank.ReadingExam ex : pool) {
      if (!seen.contains(ex.id())) {
        fresh.add(ex);
      }
    }
    if (fresh.isEmpty()) {
      // Whole pool seen or recent; reset persistent ring but still avoid immediate session repeats
      clearSeen("reading");
      for (IeltsOfflineBank.ReadingExam ex : pool) {
        if (recent == null || !recent.contains(ex.id())) {
          fresh.add(ex);
        }
      }
    }
    List<IeltsOfflineBank.ReadingExam> cands = fresh.isEmpty() ? pool : fresh;
    IeltsOfflineBank.ReadingExam chosen = cands.get(r.nextInt(cands.size()));
    remember(recent, chosen.id());
    markSeen("reading", chosen.id());
    return sliceReading(chosen, r);
  }

  public static IeltsOfflineBank.ReadingExam sliceReading(
      IeltsOfflineBank.ReadingExam exam, Random rng) {
    if (exam == null
        || exam.questions() == null
        || exam.questions().size() <= READING_WINDOW_SIZE) {
      return exam;
    }
    int total = exam.questions().size();
    int maxOffset = total - READING_WINDOW_SIZE;
    int start = (rng != null ? rng : new Random()).nextInt(maxOffset + 1);
    List<IeltsOfflineBank.ExamQuestion> sub =
        List.copyOf(exam.questions().subList(start, start + READING_WINDOW_SIZE));
    return new IeltsOfflineBank.ReadingExam(
        exam.id(),
        exam.title(),
        exam.part(),
        exam.passageTitle(),
        exam.paragraphs(),
        exam.instructions(),
        sub);
  }

  public static IeltsOfflineBank.ListeningExam pickListening(Random rng, List<String> recent) {
    List<IeltsOfflineBank.ListeningExam> pool = listeningExams();
    if (pool.isEmpty()) {
      throw new IllegalStateException("No offline Listening exams loaded");
    }
    Random r = rng != null ? rng : new Random();
    Set<String> seen = combinedSeen("listening", recent);
    List<IeltsOfflineBank.ListeningExam> fresh = new ArrayList<>();
    for (IeltsOfflineBank.ListeningExam l : pool) {
      if (!seen.contains(l.id())) {
        fresh.add(l);
      }
    }
    if (fresh.isEmpty()) {
      clearSeen("listening");
      for (IeltsOfflineBank.ListeningExam l : pool) {
        if (recent == null || !recent.contains(l.id())) {
          fresh.add(l);
        }
      }
    }
    List<IeltsOfflineBank.ListeningExam> cands = fresh.isEmpty() ? pool : fresh;
    IeltsOfflineBank.ListeningExam chosen = cands.get(r.nextInt(cands.size()));
    remember(recent, chosen.id());
    markSeen("listening", chosen.id());
    return sliceListening(chosen);
  }

  /** Keeps up to 8 questions starting from index 0 so they stay synced with the start of MP3. */
  public static IeltsOfflineBank.ListeningExam sliceListening(IeltsOfflineBank.ListeningExam exam) {
    if (exam == null
        || exam.questions() == null
        || exam.questions().size() <= LISTENING_WINDOW_SIZE) {
      return exam;
    }
    return new IeltsOfflineBank.ListeningExam(
        exam.id(),
        exam.title(),
        exam.part(),
        exam.audioPath(),
        exam.startTimeSec(),
        exam.transcript(),
        exam.instructions(),
        List.copyOf(exam.questions().subList(0, LISTENING_WINDOW_SIZE)));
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
    String seenKey = "writing_" + (task == null ? "all" : task.strip().toLowerCase(Locale.ROOT));
    Set<String> seen = combinedSeen(seenKey, recent);
    List<IeltsOfflineBank.WritingExam> fresh = new ArrayList<>();
    for (IeltsOfflineBank.WritingExam w : pool) {
      if (!seen.contains(w.id())) {
        fresh.add(w);
      }
    }
    if (fresh.isEmpty()) {
      clearSeen(seenKey);
      for (IeltsOfflineBank.WritingExam w : pool) {
        if (recent == null || !recent.contains(w.id())) {
          fresh.add(w);
        }
      }
    }
    List<IeltsOfflineBank.WritingExam> cands = fresh.isEmpty() ? pool : fresh;
    IeltsOfflineBank.WritingExam chosen = cands.get(rng == null ? 0 : rng.nextInt(cands.size()));
    remember(recent, chosen.id());
    markSeen(seenKey, chosen.id());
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
      while (recent.size() > MAX_RECENT_KEEP) {
        recent.remove(0);
      }
    }
  }

  private static Path seenFile() {
    try {
      Path cfg = FMLPaths.CONFIGDIR.get();
      if (cfg != null) {
        return cfg.resolve("ielts-analytics").resolve(SEEN_FILE);
      }
    } catch (Throwable ignored) {
    }
    return null;
  }

  private static synchronized JsonObject readSeenRoot() {
    Path file = seenFile();
    if (file != null && Files.isRegularFile(file)) {
      try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
        JsonElement el = JsonParser.parseReader(r);
        if (el != null && el.isJsonObject()) {
          return el.getAsJsonObject();
        }
      } catch (Exception ignored) {
      }
    }
    return new JsonObject();
  }

  private static synchronized void writeSeenRoot(JsonObject root) {
    Path file = seenFile();
    if (file == null) {
      return;
    }
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(SEEN_FILE + ".tmp");
      try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
        GSON.toJson(root, w);
      }
      Files.move(tmp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    } catch (Exception ignored) {
    }
  }

  private static synchronized Set<String> combinedSeen(String skill, List<String> recent) {
    Set<String> out = new HashSet<>();
    if (recent != null) {
      out.addAll(recent);
    }
    JsonObject root = readSeenRoot();
    if (root.has(skill) && root.get(skill).isJsonArray()) {
      for (JsonElement el : root.getAsJsonArray(skill)) {
        if (el.isJsonPrimitive()) {
          out.add(el.getAsString());
        }
      }
    }
    return out;
  }

  private static synchronized void markSeen(String skill, String id) {
    if (id == null || id.isBlank()) {
      return;
    }
    JsonObject root = readSeenRoot();
    List<String> list = new ArrayList<>();
    if (root.has(skill) && root.get(skill).isJsonArray()) {
      for (JsonElement el : root.getAsJsonArray(skill)) {
        if (el.isJsonPrimitive()) {
          list.add(el.getAsString());
        }
      }
    }
    list.remove(id);
    list.add(id);
    while (list.size() > MAX_PERSISTED_SEEN) {
      list.remove(0);
    }
    JsonArray arr = new JsonArray();
    for (String s : list) {
      arr.add(s);
    }
    root.add(skill, arr);
    writeSeenRoot(root);
  }

  private static synchronized void clearSeen(String skill) {
    JsonObject root = readSeenRoot();
    if (root.has(skill)) {
      root.remove(skill);
      writeSeenRoot(root);
    }
  }

  public record ExamQuestion(
      int number,
      String kind,
      String prompt,
      List<String> options,
      String answer,
      String evidence,
      String explanation,
      String instructions,
      List<Integer> numbers) {
    public ExamQuestion {
      options = options == null ? List.of() : List.copyOf(options);
      instructions = instructions == null ? "" : instructions;
      numbers = numbers == null || numbers.isEmpty() ? List.of(number) : List.copyOf(numbers);
    }

    public ExamQuestion(
        int number,
        String kind,
        String prompt,
        List<String> options,
        String answer,
        String evidence,
        String explanation) {
      this(number, kind, prompt, options, answer, evidence, explanation, "", List.of(number));
    }

    public int marks() {
      return this.numbers.size();
    }

    public String label() {
      if (this.numbers.size() <= 1) {
        return "Q" + this.number;
      }
      boolean consecutive = true;
      for (int i = 1; i < this.numbers.size(); i++) {
        if (this.numbers.get(i) != this.numbers.get(i - 1) + 1) {
          consecutive = false;
          break;
        }
      }
      if (consecutive) {
        return "Q" + this.numbers.get(0) + "–" + this.numbers.get(this.numbers.size() - 1);
      }
      StringBuilder sb = new StringBuilder("Q");
      for (int i = 0; i < this.numbers.size(); i++) {
        if (i > 0) {
          sb.append(", ");
        }
        sb.append(this.numbers.get(i));
      }
      return sb.toString();
    }
  }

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
      List<String> transcript,
      String instructions,
      List<IeltsOfflineBank.ExamQuestion> questions) {
    public ListeningExam {
      transcript = transcript == null ? List.of() : List.copyOf(transcript);
    }
  }

  public record WritingExam(
      String id,
      String task,
      String questionType,
      String topic,
      String prompt,
      String targetWords,
      int minutes,
      String tip,
      String imageResource) {}
}
