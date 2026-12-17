package com.spelllearn.mod.learning.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Pure content/selection/grading model for the ordered German B1→B2 program.
 *
 * <p>Every bank task carries the course lesson id it belongs to. Selection is deterministic and
 * strictly follows the curriculum order: the first untaught lesson is presented as a lesson; the
 * first taught-but-not-passed lesson is tested; only learned lessons can ever be tested. After all
 * lessons are passed, review tests rotate over learned lessons.
 */
public final class DeutschExamBank {
  private static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn-Learning");
  private static final String BANK_RESOURCE = "/assets/spelllearn/deutsch/deutsch_exam_bank.json";
  private static volatile Bank bankCache;
  public static final String STAGE_LESSON = "lesson";
  public static final String STAGE_TEST = "test";
  private static final Set<String> STOPWORDS =
      Set.copyOf(
          List.of(
              "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem", "einer",
              "und", "oder", "aber", "ist", "sind", "war", "waren", "hat", "haben", "hatte", "in",
              "im", "am", "an", "auf", "zu", "zum", "zur", "von", "vom", "mit", "für", "fuer",
              "bei", "nach", "aus", "als", "auch", "nicht", "kein", "keine", "sich", "es", "er",
              "sie", "wir", "ich", "du", "man", "dass", "weil", "wenn", "dann", "noch", "nur",
              "schon", "sehr"));

  private DeutschExamBank() {}

  public enum Skill {
    SPEAKING(0, "Sprechen"),
    READING(1, "Lesen"),
    LISTENING(2, "Hören"),
    WRITING(3, "Schreiben");

    public final int code;
    public final String label;

    Skill(int code, String label) {
      this.code = code;
      this.label = label;
    }

    public static Skill byCode(int code) {
      for (Skill s : values()) {
        if (s.code == code) {
          return s;
        }
      }
      return Skill.SPEAKING;
    }
  }

  public record NextTask(String lessonId, String stage, boolean review) {
    public NextTask {
      lessonId = lessonId == null ? "" : lessonId;
      stage = STAGE_LESSON.equalsIgnoreCase(stage) ? STAGE_LESSON : STAGE_TEST;
    }
  }

  public record ChoiceQuestion(String prompt, List<String> options, int correctIndex) {
    public ChoiceQuestion {
      options = options == null ? List.of() : List.copyOf(options);
    }
  }

  public record WritingTask(
      String kind, String topic, String prompt, List<String> requiredWords, int minWords) {
    public WritingTask {
      kind = kind == null || kind.isBlank() ? "essay" : kind;
      topic = topic == null ? "" : topic;
      prompt = prompt == null ? "" : prompt;
      requiredWords = requiredWords == null ? List.of() : List.copyOf(requiredWords);
      minWords = Math.max(20, minWords);
    }
  }

  public record ReadingQuestion(
      int number,
      String prompt,
      String answer,
      String wrong,
      List<String> options,
      int correctIndex,
      String explanation) {
    public ReadingQuestion {
      prompt = prompt == null ? "" : prompt;
      answer = answer == null ? "" : answer;
      wrong = wrong == null ? "" : wrong;
      options = options == null ? List.of() : List.copyOf(options);
      explanation = explanation == null ? "" : explanation;
    }
  }

  public record ReadingExam(
      String id,
      String lessonId,
      String level,
      String title,
      String format,
      String instructions,
      String text,
      String kind,
      List<ReadingQuestion> questions) {
    public ReadingExam {
      id = id == null ? "" : id;
      lessonId = lessonId == null ? "" : lessonId;
      level = level == null ? "" : level;
      title = title == null ? "" : title;
      format = format == null ? "" : format;
      instructions = instructions == null ? "" : instructions;
      text = text == null ? "" : text;
      kind = kind == null ? "" : kind;
      questions = questions == null ? List.of() : List.copyOf(questions);
    }
  }

  public record WritingPrompt(
      String id,
      String lessonId,
      String level,
      String kind,
      String topic,
      String prompt,
      List<String> requiredWords,
      int minWords) {
    public WritingPrompt {
      id = id == null ? "" : id;
      lessonId = lessonId == null ? "" : lessonId;
      level = level == null ? "" : level;
      kind = kind == null || kind.isBlank() ? "essay" : kind;
      topic = topic == null ? "" : topic;
      prompt = prompt == null ? "" : prompt;
      requiredWords = requiredWords == null ? List.of() : List.copyOf(requiredWords);
      minWords = Math.max(20, minWords);
    }
  }

  public record SpeakingPrompt(
      String id,
      String lessonId,
      String level,
      String kind,
      String title,
      String text,
      List<String> expectedKeywords,
      List<String> tips,
      int minWords) {
    public SpeakingPrompt {
      id = id == null ? "" : id;
      lessonId = lessonId == null ? "" : lessonId;
      level = level == null ? "" : level;
      kind = kind == null || kind.isBlank() ? "monologue" : kind;
      title = title == null ? "" : title;
      text = text == null ? "" : text;
      expectedKeywords = expectedKeywords == null ? List.of() : List.copyOf(expectedKeywords);
      tips = tips == null ? List.of() : List.copyOf(tips);
      minWords = Math.max(8, minWords);
    }
  }

  public record ListeningExam(
      String id,
      String lessonId,
      String level,
      String title,
      String instructions,
      String audio,
      List<CourseCatalog.Question> questions) {
    public ListeningExam {
      id = id == null ? "" : id;
      lessonId = lessonId == null ? "" : lessonId;
      level = level == null ? "" : level;
      title = title == null ? "" : title;
      instructions = instructions == null ? "" : instructions;
      audio = audio == null ? "" : audio;
      questions = questions == null ? List.of() : List.copyOf(questions);
    }
  }

  private record Bank(
      List<ReadingExam> reading,
      List<WritingPrompt> writing,
      List<SpeakingPrompt> speaking,
      List<ListeningExam> listening) {}

  public static Skill skillForMob(String mobType, String modeLock) {
    // Reuse the IELTS mob routing categories but keep German labels/content.
    String key = mobType == null ? "" : mobType.strip().toLowerCase(Locale.ROOT);
    if (!key.isEmpty() && !key.contains(":")) {
      key = "minecraft:" + key;
    }
    if (Set.of(
            "minecraft:villager",
            "minecraft:wandering_trader",
            "minecraft:witch",
            "minecraft:slime",
            "minecraft:zombie_villager")
        .contains(key)) {
      return Skill.READING;
    }
    if (Set.of(
            "minecraft:skeleton",
            "minecraft:stray",
            "minecraft:phantom",
            "minecraft:blaze",
            "minecraft:ghast",
            "minecraft:allay",
            "minecraft:bat")
        .contains(key)) {
      return Skill.LISTENING;
    }
    if (Set.of(
            "minecraft:creeper",
            "minecraft:pillager",
            "minecraft:vindicator",
            "minecraft:evoker",
            "minecraft:piglin",
            "minecraft:piglin_brute",
            "minecraft:iron_golem")
        .contains(key)) {
      return Skill.WRITING;
    }
    return Skill.SPEAKING;
  }

  public static int tierTargetPercent(int tier) {
    return switch (Math.max(1, Math.min(5, tier))) {
      case 1 -> 55;
      case 2 -> 60;
      case 3 -> 65;
      case 4 -> 70;
      default -> 75;
    };
  }

  /**
   * Ordered curriculum step. Pending tests for already taught lessons always come before a new
   * lesson; a brand-new learner always starts with the first catalog lesson. When every lesson is
   * passed, review tests rotate deterministically over learned lessons only.
   */
  public static NextTask nextTask(
      CourseCatalog catalog, Set<String> taught, Set<String> passed, long seed) {
    List<CourseCatalog.Lesson> lessons = catalog == null ? List.of() : catalog.lessons();
    if (lessons.isEmpty()) {
      return new NextTask("", STAGE_TEST, false);
    }
    Set<String> taughtSet = taught == null ? Set.of() : taught;
    Set<String> passedSet = passed == null ? Set.of() : passed;
    // Single ordered pass: a pending test for the current lesson comes before the next lesson,
    // and an earlier unlearned lesson always blocks tests of later (even manually taught) lessons.
    for (CourseCatalog.Lesson lesson : lessons) {
      boolean learned = taughtSet.contains(lesson.id()) || passedSet.contains(lesson.id());
      if (learned && !passedSet.contains(lesson.id())) {
        return new NextTask(lesson.id(), STAGE_TEST, false);
      }
      if (!learned) {
        return new NextTask(lesson.id(), STAGE_LESSON, false);
      }
    }
    List<CourseCatalog.Lesson> learned = new ArrayList<>();
    for (CourseCatalog.Lesson lesson : lessons) {
      if (taughtSet.contains(lesson.id()) || passedSet.contains(lesson.id())) {
        learned.add(lesson);
      }
    }
    if (learned.isEmpty()) {
      return new NextTask(lessons.get(0).id(), STAGE_LESSON, false);
    }
    CourseCatalog.Lesson review = learned.get(indexForSeed(seed, learned.size()));
    return new NextTask(review.id(), STAGE_TEST, true);
  }

  // ---------------------------------------------------------------------------
  // Bank loading (reading, writing, speaking, listening)
  // ---------------------------------------------------------------------------

  private static Bank bank() {
    Bank cached = bankCache;
    if (cached != null) {
      return cached;
    }
    synchronized (DeutschExamBank.class) {
      if (bankCache == null) {
        bankCache = loadBank();
      }
      return bankCache;
    }
  }

  private static Bank loadBank() {
    try (InputStream in = DeutschExamBank.class.getResourceAsStream(BANK_RESOURCE)) {
      if (in == null) {
        LOGGER.warn("Missing German exam bank resource: {}", BANK_RESOURCE);
        return emptyBank();
      }
      JsonObject root =
          JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject();

      List<ReadingExam> reading = new ArrayList<>();
      for (JsonObject o : objects(root, "reading")) {
        List<ReadingQuestion> questions = new ArrayList<>();
        for (JsonObject q : objects(o, "questions")) {
          List<String> options = strList(q, "options");
          String answer = str(q, "answer");
          String wrong = str(q, "wrong");
          int correctIndex = intValue(q, "correctIndex", 0);
          if (options.isEmpty() && !answer.isBlank()) {
            options = List.of(answer, wrong.isBlank() ? "—" : wrong);
            correctIndex = 0;
          }
          if (correctIndex < 0 || correctIndex >= options.size()) {
            correctIndex = Math.max(0, indexOfIgnoreCase(options, answer));
          }
          questions.add(
              new ReadingQuestion(
                  intValue(q, "number", questions.size() + 1),
                  str(q, "prompt"),
                  answer,
                  wrong,
                  options,
                  correctIndex,
                  str(q, "explanation")));
        }
        reading.add(
            new ReadingExam(
                str(o, "id"),
                str(o, "lessonId"),
                str(o, "level"),
                str(o, "title"),
                str(o, "format"),
                str(o, "instructions"),
                str(o, "text"),
                str(o, "kind"),
                questions));
      }

      List<WritingPrompt> writing = new ArrayList<>();
      for (JsonObject o : objects(root, "writing")) {
        int minWords = intValue(o, "minWords", 80);
        String kind = str(o, "kind");
        if (kind.isBlank()) {
          kind = minWords <= 30 ? "sentences" : "essay";
        }
        writing.add(
            new WritingPrompt(
                str(o, "id"),
                str(o, "lessonId"),
                str(o, "level"),
                kind,
                str(o, "topic"),
                str(o, "prompt"),
                strList(o, "requiredWords"),
                minWords));
      }

      List<SpeakingPrompt> speaking = new ArrayList<>();
      for (JsonObject o : objects(root, "speaking")) {
        List<String> keywords = strList(o, "expectedKeywords");
        if (keywords.isEmpty()) {
          keywords = strList(o, "phrases");
        }
        speaking.add(
            new SpeakingPrompt(
                str(o, "id"),
                str(o, "lessonId"),
                str(o, "level"),
                str(o, "kind"),
                str(o, "title"),
                str(o, "text"),
                keywords,
                strList(o, "tips"),
                intValue(o, "minWords", 20)));
      }

      List<ListeningExam> listening = new ArrayList<>();
      for (JsonObject o : objects(root, "listening")) {
        List<CourseCatalog.Question> questions = new ArrayList<>();
        for (JsonObject q : objects(o, "questions")) {
          questions.add(new CourseCatalog.Question(str(q, "prompt"), str(q, "answer")));
        }
        listening.add(
            new ListeningExam(
                str(o, "id"),
                str(o, "lessonId"),
                str(o, "level"),
                str(o, "title"),
                str(o, "instructions"),
                str(o, "audio"),
                questions));
      }
      return new Bank(
          List.copyOf(reading),
          List.copyOf(writing),
          List.copyOf(speaking),
          List.copyOf(listening));
    } catch (Exception e) {
      LOGGER.warn("Failed to load German exam bank {}: {}", BANK_RESOURCE, e.toString());
      return emptyBank();
    }
  }

  private static int indexOfIgnoreCase(List<String> values, String needle) {
    for (int i = 0; i < values.size(); i++) {
      if (values.get(i).equalsIgnoreCase(needle)) {
        return i;
      }
    }
    return 0;
  }

  private static Bank emptyBank() {
    return new Bank(List.of(), List.of(), List.of(), List.of());
  }

  private static List<JsonObject> objects(JsonObject root, String key) {
    List<JsonObject> out = new ArrayList<>();
    if (root == null || !root.has(key) || !root.get(key).isJsonArray()) {
      return out;
    }
    for (JsonElement el : root.getAsJsonArray(key)) {
      if (el.isJsonObject()) {
        out.add(el.getAsJsonObject());
      }
    }
    return out;
  }

  private static String str(JsonObject o, String key) {
    return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
  }

  private static int intValue(JsonObject o, String key, int def) {
    if (o != null && o.has(key) && o.get(key).isJsonPrimitive()) {
      try {
        return o.get(key).getAsInt();
      } catch (Exception ignored) {
      }
    }
    return def;
  }

  private static List<String> strList(JsonObject o, String key) {
    List<String> out = new ArrayList<>();
    if (o != null && o.has(key) && o.get(key).isJsonArray()) {
      JsonArray arr = o.getAsJsonArray(key);
      for (JsonElement el : arr) {
        if (el.isJsonPrimitive()) {
          out.add(el.getAsString());
        }
      }
    }
    return List.copyOf(out);
  }

  private static int indexForSeed(long seed, int size) {
    if (size <= 1) {
      return 0;
    }
    return Math.floorMod((int) (seed ^ (seed >>> 32)), size);
  }

  private static <T> T pickForLesson(
      List<T> all, String lessonId, Function<T, String> lessonOf, long seed) {
    if (lessonId == null || lessonId.isBlank()) {
      return null;
    }
    List<T> pool = new ArrayList<>();
    for (T item : all) {
      if (lessonId.equals(lessonOf.apply(item))) {
        pool.add(item);
      }
    }
    if (pool.isEmpty()) {
      return null;
    }
    return pool.get(indexForSeed(seed, pool.size()));
  }

  // ---------------------------------------------------------------------------
  // Lesson-scoped pickers (deterministic, never cross topic boundaries)
  // ---------------------------------------------------------------------------

  /** Reading exam belonging to the given lesson, or null when the bank has none. */
  public static ReadingExam readingExamForLesson(CourseCatalog.Lesson lesson, long seed) {
    if (lesson == null) {
      return null;
    }
    return pickForLesson(bank().reading(), lesson.id(), ReadingExam::lessonId, seed);
  }

  /** Writing task (sentence or essay) belonging to the given lesson, with lesson fallback. */
  public static WritingTask writingTaskForLesson(CourseCatalog.Lesson lesson, long seed) {
    if (lesson == null) {
      return new WritingTask("essay", "", "", List.of(), 80);
    }
    WritingPrompt p = pickForLesson(bank().writing(), lesson.id(), WritingPrompt::lessonId, seed);
    if (p == null) {
      return writingTask(lesson);
    }
    return new WritingTask(p.kind(), p.topic(), p.prompt(), p.requiredWords(), p.minWords());
  }

  /** Free-speaking topic task belonging to the lesson, with lesson-derived fallback. */
  public static SpeakingPrompt speakingPromptForLesson(CourseCatalog.Lesson lesson, long seed) {
    if (lesson == null) {
      return new SpeakingPrompt(
          "de-s-fallback", "", "", "monologue", "Sprechen", "", List.of(), List.of(), 20);
    }
    SpeakingPrompt p =
        pickForLesson(bank().speaking(), lesson.id(), SpeakingPrompt::lessonId, seed);
    if (p != null && !p.expectedKeywords().isEmpty()) {
      return p;
    }
    List<String> tips = new ArrayList<>(lesson.speaking().tips());
    if (tips.isEmpty()) {
      tips.add("Sprechen Sie frei in vollständigen Sätzen und begründen Sie Ihre Meinung.");
    }
    String title = "Sprechen";
    String text =
        "Sprechen Sie 1–2 Minuten über das Thema „"
            + lesson.title()
            + "“. Erklären Sie die wichtigsten Punkte, nennen Sie ein Beispiel und sagen Sie Ihre Meinung.";
    if (!lesson.speaking().tasks().isEmpty()) {
      CourseCatalog.SpeakingTask task = lesson.speaking().tasks().get(0);
      title = task.title().isBlank() ? title : task.title();
      text = task.text().isBlank() ? text : task.text();
    }
    return new SpeakingPrompt(
        "de-s-fallback-" + lesson.id(),
        lesson.id(),
        lesson.block(),
        "monologue",
        title,
        text,
        fallbackKeywords(lesson),
        tips,
        20);
  }

  /** Listening exercise belonging to the lesson, falling back to the bundled lesson exercise. */
  public static CourseCatalog.ListeningExercise listeningExerciseForLesson(
      CourseCatalog.Lesson lesson) {
    if (lesson == null) {
      return new CourseCatalog.ListeningExercise("", "", "", List.of(), List.of());
    }
    ListeningExam chosen = null;
    for (ListeningExam exam : bank().listening()) {
      if (lesson.id().equals(exam.lessonId())) {
        chosen = exam;
        break;
      }
    }
    if (chosen == null) {
      CourseCatalog.ListeningExercise fallback = lesson.listening();
      return fallback == null
          ? new CourseCatalog.ListeningExercise("", "", "", List.of(), List.of())
          : fallback;
    }
    return new CourseCatalog.ListeningExercise(
        chosen.title(), chosen.instructions(), chosen.audio(), List.of(), chosen.questions());
  }

  public static int readingExamCount() {
    return bank().reading().size();
  }

  public static int readingQuestionCount() {
    int total = 0;
    for (ReadingExam exam : bank().reading()) {
      total += exam.questions().size();
    }
    return total;
  }

  public static int writingPromptCount() {
    return bank().writing().size();
  }

  public static int speakingPromptCount() {
    return bank().speaking().size();
  }

  public static int listeningExamCount() {
    return bank().listening().size();
  }

  public static List<ReadingExam> readingExams() {
    return bank().reading();
  }

  public static List<WritingPrompt> writingPrompts() {
    return bank().writing();
  }

  public static List<SpeakingPrompt> speakingPrompts() {
    return bank().speaking();
  }

  public static List<ListeningExam> listeningExams() {
    return bank().listening();
  }

  public static List<ChoiceQuestion> readingQuestions(CourseCatalog.Lesson lesson, long seed) {
    if (lesson == null || lesson.vocab().size() < 4) {
      return List.of();
    }
    Random rng = new Random(seed);
    List<CourseCatalog.VocabItem> vocab = new ArrayList<>(lesson.vocab());
    Collections.shuffle(vocab, rng);
    int count = Math.min(5, vocab.size());
    List<ChoiceQuestion> out = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      CourseCatalog.VocabItem target = vocab.get(i);
      boolean deToRu = (i % 2 == 0);
      String prompt =
          deToRu
              ? "Was bedeutet „" + target.de() + "“?"
              : "Welches deutsche Wort bedeutet „" + target.ru() + "“?";
      String correct = deToRu ? target.ru() : target.de();
      List<String> options = new ArrayList<>();
      options.add(correct);
      for (int j = 1; j < vocab.size() && options.size() < 4; j++) {
        CourseCatalog.VocabItem other = vocab.get((i + j) % vocab.size());
        String candidate = deToRu ? other.ru() : other.de();
        if (!candidate.equalsIgnoreCase(correct) && !containsIgnoreCase(options, candidate)) {
          options.add(candidate);
        }
      }
      Collections.shuffle(options, new Random(seed * 31L + i));
      out.add(new ChoiceQuestion(prompt, List.copyOf(options), options.indexOf(correct)));
    }
    return List.copyOf(out);
  }

  private static boolean containsIgnoreCase(List<String> values, String needle) {
    for (String value : values) {
      if (value.equalsIgnoreCase(needle)) {
        return true;
      }
    }
    return false;
  }

  public static WritingTask writingTask(CourseCatalog.Lesson lesson) {
    if (lesson == null) {
      return new WritingTask("essay", "", "", List.of(), 80);
    }
    int minWords =
        switch (lesson.block() == null ? "" : lesson.block().toUpperCase(Locale.ROOT)) {
          case "B1" -> 80;
          case "C1" -> 160;
          default -> 120;
        };
    List<String> goals = new ArrayList<>();
    for (String goal : lesson.goals()) {
      if (!goal.isBlank()) {
        goals.add(goal.strip());
      }
      if (goals.size() >= 3) {
        break;
      }
    }
    List<String> required = new ArrayList<>();
    for (CourseCatalog.VocabItem item : lesson.vocab()) {
      if (!item.de().isBlank() && !containsIgnoreCase(required, item.de())) {
        required.add(item.de());
      }
      if (required.size() >= 8) {
        break;
      }
    }
    String topic = lesson.title();
    StringBuilder prompt = new StringBuilder();
    prompt
        .append("Schreiben Sie einen zusammenhängenden Text (mindestens ")
        .append(minWords)
        .append(" Wörter) zum Thema „")
        .append(topic)
        .append("“.");
    if (!goals.isEmpty()) {
      prompt
          .append(" Behandeln Sie mindestens zwei Punkte: ")
          .append(String.join("; ", goals))
          .append(".");
    }
    if (!required.isEmpty()) {
      prompt
          .append(" Verwenden Sie mindestens 3 Wörter aus der Lektion, z.B. ")
          .append(String.join(", ", required.subList(0, Math.min(6, required.size()))))
          .append(".");
    }
    return new WritingTask("essay", topic, prompt.toString(), List.copyOf(required), minWords);
  }

  private static List<String> fallbackKeywords(CourseCatalog.Lesson lesson) {
    LinkedHashSet<String> out = new LinkedHashSet<>();
    for (CourseCatalog.VocabItem item : lesson.vocab()) {
      for (String token : rawWords(item.de())) {
        if (token.length() >= 4 && !STOPWORDS.contains(token.toLowerCase(Locale.ROOT))) {
          out.add(token);
        }
        if (out.size() >= 12) {
          return List.copyOf(out);
        }
      }
    }
    if (out.size() < 3) {
      String joined =
          lesson.title() + " " + lesson.overview() + " " + String.join(" ", lesson.goals());
      for (String token : rawWords(joined)) {
        if (token.length() >= 4 && !STOPWORDS.contains(token.toLowerCase(Locale.ROOT))) {
          out.add(token);
        }
        if (out.size() >= 12) {
          break;
        }
      }
    }
    return List.copyOf(out);
  }

  private static List<String> rawWords(String text) {
    List<String> out = new ArrayList<>();
    if (text == null || text.isBlank()) {
      return out;
    }
    for (String token : text.split("[^\\p{L}ÄÖÜäöüß-]+")) {
      String cleaned = token.replaceAll("^-+|-+$", "");
      if (!cleaned.isBlank()) {
        out.add(cleaned);
      }
    }
    return out;
  }

  public static int writingScorePercent(CourseCatalog.Lesson lesson, String text) {
    return writingScorePercent(writingTask(lesson), text);
  }

  public static int writingScorePercent(WritingTask task, String text) {
    if (task == null) {
      return 0;
    }
    String essay = text == null ? "" : text.strip();
    int words = countWords(essay);
    if (words == 0) {
      return 0;
    }
    int wordScore;
    if (words >= task.minWords()) {
      wordScore = 50;
    } else if (words >= Math.round(task.minWords() * 0.75F)) {
      wordScore = 40;
    } else if (words >= Math.round(task.minWords() * 0.5F)) {
      wordScore = 25;
    } else {
      wordScore = 10;
    }
    Set<String> essayTokens = new HashSet<>(tokens(essay));
    int used = 0;
    for (String word : task.requiredWords()) {
      List<String> wordTokens = contentTokens(word);
      if (wordTokens.isEmpty()) {
        continue;
      }
      int hits = 0;
      for (String token : wordTokens) {
        if (essayTokens.contains(token)) {
          hits++;
        }
      }
      if (hits / (double) wordTokens.size() >= 0.6F) {
        used++;
      }
    }
    int vocabScore = Math.min(35, used * 7);
    int sentences = essay.split("[.!?]+").length;
    int structureScore = sentences >= 4 ? 15 : (sentences >= 2 ? 10 : 4);
    int total = Math.max(0, Math.min(100, wordScore + vocabScore + structureScore));
    return ((total + 2) / 5) * 5;
  }

  public static int percent(int correct, int total) {
    if (total <= 0) {
      return 0;
    }
    int clamped = Math.max(0, Math.min(total, correct));
    return (int) Math.round(clamped * 100.0 / total);
  }

  /**
   * Grades a free German spoken answer from recognized tokens against the task's expected key ideas
   * and target length; never compares against a phrase to repeat verbatim.
   */
  public static int speakingScorePercent(
      String heard, List<String> expectedKeywords, int minWords) {
    if (heard == null || heard.isBlank()) {
      return 0;
    }
    List<String> heardTokens = tokens(heard);
    if (heardTokens.isEmpty()) {
      return 0;
    }
    Set<String> heardSet = new HashSet<>(heardTokens);
    List<String> keywords = expectedKeywords == null ? List.of() : expectedKeywords;
    int totalKeywords = 0;
    int hits = 0;
    for (String keyword : keywords) {
      List<String> keyTokens = contentTokens(keyword);
      if (keyTokens.isEmpty()) {
        keyTokens = tokens(keyword);
      }
      if (keyTokens.isEmpty()) {
        continue;
      }
      totalKeywords++;
      boolean matched = false;
      for (String keyToken : keyTokens) {
        if (matchesKeywordStem(heardSet, keyToken)) {
          matched = true;
          break;
        }
      }
      if (matched) {
        hits++;
      }
    }
    float coverage = totalKeywords == 0 ? 0F : hits / (float) totalKeywords;
    int words = countWords(heard);
    float fluency = Math.min(1F, words / (float) Math.max(8, minWords));
    int score = Math.round(65F * coverage + 35F * fluency);
    if (words < 4) {
      score = Math.min(score, 20);
    }
    return Math.max(0, Math.min(100, score));
  }

  private static boolean matchesKeywordStem(Set<String> heardTokens, String keyword) {
    if (keyword == null || keyword.isBlank()) {
      return false;
    }
    for (String token : heardTokens) {
      if (token.equals(keyword)) {
        return true;
      }
      if (keyword.length() >= 5 && token.startsWith(keyword.substring(0, 5))) {
        return true;
      }
      if (token.length() >= 5 && keyword.startsWith(token.substring(0, 5))) {
        return true;
      }
    }
    return false;
  }

  public static int speakingScorePercent(List<Float> ratios, int required) {
    if (ratios == null || ratios.isEmpty() || required <= 0) {
      return 0;
    }
    float sum = 0F;
    int count = Math.min(ratios.size(), required);
    for (int i = 0; i < count; i++) {
      Float r = ratios.get(i);
      sum += r == null ? 0F : Math.max(0F, Math.min(1F, r));
    }
    return Math.max(0, Math.min(100, Math.round(100F * sum / required)));
  }

  public static boolean matchesListeningAnswer(String input, String officialAnswer) {
    if (input == null || input.isBlank() || officialAnswer == null || officialAnswer.isBlank()) {
      return false;
    }
    String user = normalize(input);
    if (user.isEmpty()) {
      return false;
    }
    List<String> userTokens = tokens(input);
    for (String alt : officialAnswer.split("\\s*/\\s*|\\s+(?i)OR\\s+|;")) {
      for (String variant : variants(alt)) {
        String answer = normalize(variant);
        if (answer.isEmpty()) {
          continue;
        }
        if (user.equals(answer)) {
          return true;
        }
        List<String> content = contentTokens(variant);
        if (!content.isEmpty()) {
          int hits = 0;
          for (String token : content) {
            if (userTokens.contains(token)) {
              hits++;
            }
          }
          if (hits / (double) content.size() >= 0.6F) {
            return true;
          }
        }
        if (answer.length() >= 4 && user.contains(answer)) {
          return true;
        }
        if (user.length() >= 5 && userTokens.size() >= 2 && answer.contains(user)) {
          return true;
        }
      }
    }
    return false;
  }

  private static List<String> variants(String raw) {
    List<String> out = new ArrayList<>();
    String s = raw == null ? "" : raw.strip();
    if (s.isEmpty()) {
      return out;
    }
    out.add(s);
    if (s.contains("(")) {
      out.add(s.replaceAll("\\([^)]*\\)", " ").strip());
      out.add(s.replace("(", " ").replace(")", " ").strip());
    }
    return out;
  }

  public static int countWords(String text) {
    if (text == null || text.isBlank()) {
      return 0;
    }
    int count = 0;
    for (String part : text.strip().split("\\s+")) {
      String cleaned = part.replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$", "");
      if (!cleaned.isEmpty()) {
        count++;
      }
    }
    return count;
  }

  private static List<String> contentTokens(String text) {
    List<String> out = new ArrayList<>();
    for (String token : tokens(text)) {
      if (!STOPWORDS.contains(token)) {
        out.add(token);
      }
    }
    return out;
  }

  private static List<String> tokens(String text) {
    String n = normalize(text);
    if (n.isEmpty()) {
      return List.of();
    }
    return List.of(n.split(" "));
  }

  public static String normalize(String text) {
    if (text == null) {
      return "";
    }
    String n = Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    n = n.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
    n = Normalizer.normalize(n, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    n = n.replaceAll("[^\\p{L}\\p{N}\\s]", " ");
    return n.replaceAll("\\s+", " ").strip();
  }

  public static List<String> phraseTokens(String text) {
    return tokens(text);
  }

  public static Set<String> uniqueWords(String text) {
    return new LinkedHashSet<>(tokens(text));
  }
}
