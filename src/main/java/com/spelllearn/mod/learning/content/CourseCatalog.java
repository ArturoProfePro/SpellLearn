package com.spelllearn.mod.learning.content;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads Vlad Popov's Deutsch B1 -> B2 course program.
 *
 * <p>Pure content model: no Minecraft classes. The course includes the 24-week plan, 20 lessons
 * with vocabulary, listening exercises (bundled German audio), speaking tasks and reference
 * appendices/exams.
 */
public final class CourseCatalog {
  private static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn-Learning");
  private static final String RESOURCE = "/assets/spelllearn/learning/course_de_b1_b2.json";
  private static volatile CourseCatalog defaultCatalog;

  private final Course course;
  private final Map<String, Lesson> lessonsById;
  private final Map<String, Extra> extrasById;

  private CourseCatalog(Course course) {
    this.course = course;
    Map<String, Lesson> lessons = new LinkedHashMap<>();
    for (Lesson lesson : course.lessons()) {
      lessons.put(lesson.id(), lesson);
    }
    this.lessonsById = Collections.unmodifiableMap(lessons);
    Map<String, Extra> extras = new LinkedHashMap<>();
    for (Extra extra : course.extras()) {
      extras.put(extra.id(), extra);
    }
    this.extrasById = Collections.unmodifiableMap(extras);
  }

  public static CourseCatalog loadDefault() {
    CourseCatalog catalog = defaultCatalog;
    if (catalog != null) {
      return catalog;
    }
    synchronized (CourseCatalog.class) {
      if (defaultCatalog != null) {
        return defaultCatalog;
      }
      defaultCatalog = new CourseCatalog(load());
      return defaultCatalog;
    }
  }

  private static Course load() {
    try (InputStream in = CourseCatalog.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        LOGGER.warn("Course program resource is missing: {}", RESOURCE);
        return emptyCourse();
      }
      JsonObject root =
          JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject();
      List<PlanRow> plan = new ArrayList<>();
      if (root.has("plan") && root.get("plan").isJsonArray()) {
        for (JsonElement el : root.getAsJsonArray("plan")) {
          if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            plan.add(
                new PlanRow(
                    intValue(o, "week", 0),
                    str(o, "block"),
                    str(o, "content"),
                    str(o, "book"),
                    str(o, "result")));
          }
        }
      }
      List<Lesson> lessons = new ArrayList<>();
      if (root.has("lessons") && root.get("lessons").isJsonArray()) {
        for (JsonElement el : root.getAsJsonArray("lessons")) {
          if (el.isJsonObject()) {
            lessons.add(parseLesson(el.getAsJsonObject()));
          }
        }
      }
      List<Extra> extras = new ArrayList<>();
      if (root.has("extras") && root.get("extras").isJsonArray()) {
        for (JsonElement el : root.getAsJsonArray("extras")) {
          if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            extras.add(
                new Extra(
                    str(o, "id"),
                    str(o, "title"),
                    str(o, "subtitle"),
                    parseSections(o.get("sections"))));
          }
        }
      }
      return new Course(
          str(root, "id"),
          str(root, "title"),
          str(root, "subtitle"),
          intValue(root, "weeks", 24),
          List.copyOf(plan),
          List.copyOf(lessons),
          List.copyOf(extras));
    } catch (Exception e) {
      LOGGER.warn("Failed loading course program {}: {}", RESOURCE, e.toString());
      return emptyCourse();
    }
  }

  private static Course emptyCourse() {
    return new Course("de-b1-b2", "Deutsch B1 → B2", "", 24, List.of(), List.of(), List.of());
  }

  private static Lesson parseLesson(JsonObject o) {
    List<String> goals = strings(o, "goals");
    List<Section> sections = parseSections(o.get("sections"));
    List<VocabItem> vocab = new ArrayList<>();
    if (o.has("vocab") && o.get("vocab").isJsonArray()) {
      for (JsonElement el : o.getAsJsonArray("vocab")) {
        if (el.isJsonObject()) {
          JsonObject v = el.getAsJsonObject();
          vocab.add(new VocabItem(str(v, "de"), str(v, "ru"), str(v, "example")));
        }
      }
    }
    ListeningExercise listening = null;
    if (o.has("listening") && o.get("listening").isJsonObject()) {
      JsonObject l = o.getAsJsonObject("listening");
      List<TranscriptLine> transcript = new ArrayList<>();
      if (l.has("transcript") && l.get("transcript").isJsonArray()) {
        for (JsonElement el : l.getAsJsonArray("transcript")) {
          if (el.isJsonObject()) {
            JsonObject t = el.getAsJsonObject();
            transcript.add(new TranscriptLine(str(t, "speaker"), str(t, "text")));
          }
        }
      }
      List<Question> questions = new ArrayList<>();
      if (l.has("questions") && l.get("questions").isJsonArray()) {
        for (JsonElement el : l.getAsJsonArray("questions")) {
          if (el.isJsonObject()) {
            JsonObject q = el.getAsJsonObject();
            questions.add(new Question(str(q, "prompt"), str(q, "answer")));
          }
        }
      }
      listening =
          new ListeningExercise(
              str(l, "title"),
              str(l, "instructions"),
              str(l, "audio"),
              List.copyOf(transcript),
              List.copyOf(questions));
    }
    SpeakingExercise speaking = new SpeakingExercise(List.of(), List.of(), List.of());
    if (o.has("speaking") && o.get("speaking").isJsonObject()) {
      JsonObject sp = o.getAsJsonObject("speaking");
      List<SpeakingTask> tasks = new ArrayList<>();
      if (sp.has("tasks") && sp.get("tasks").isJsonArray()) {
        for (JsonElement el : sp.getAsJsonArray("tasks")) {
          if (el.isJsonObject()) {
            JsonObject t = el.getAsJsonObject();
            tasks.add(new SpeakingTask(str(t, "title"), str(t, "text")));
          }
        }
      }
      speaking =
          new SpeakingExercise(List.copyOf(tasks), strings(sp, "phrases"), strings(sp, "tips"));
    }
    return new Lesson(
        str(o, "id"),
        str(o, "block"),
        intValue(o, "number", 0),
        intValue(o, "week", 0),
        str(o, "title"),
        str(o, "ruTitle"),
        str(o, "book"),
        str(o, "overview"),
        goals,
        sections,
        List.copyOf(vocab),
        listening,
        speaking);
  }

  private static List<Section> parseSections(JsonElement element) {
    List<Section> out = new ArrayList<>();
    if (element == null || !element.isJsonArray()) {
      return List.of();
    }
    for (JsonElement el : element.getAsJsonArray()) {
      if (!el.isJsonObject()) {
        continue;
      }
      JsonObject o = el.getAsJsonObject();
      out.add(new Section(str(o, "title"), strings(o, "lines")));
    }
    return List.copyOf(out);
  }

  private static String str(JsonObject o, String key) {
    return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
  }

  private static int intValue(JsonObject o, String key, int def) {
    if (o.has(key) && o.get(key).isJsonPrimitive()) {
      try {
        return o.get(key).getAsInt();
      } catch (Exception ignored) {
      }
    }
    return def;
  }

  private static List<String> strings(JsonObject o, String key) {
    List<String> out = new ArrayList<>();
    if (o.has(key) && o.get(key).isJsonArray()) {
      JsonArray arr = o.getAsJsonArray(key);
      for (JsonElement el : arr) {
        if (el.isJsonPrimitive()) {
          out.add(el.getAsString());
        }
      }
    }
    return List.copyOf(out);
  }

  public Course course() {
    return this.course;
  }

  public List<Lesson> lessons() {
    return this.course.lessons();
  }

  public List<Extra> extras() {
    return this.course.extras();
  }

  public List<PlanRow> plan() {
    return this.course.plan();
  }

  public Lesson lesson(String id) {
    return id == null ? null : this.lessonsById.get(id);
  }

  public Extra extra(String id) {
    return id == null ? null : this.extrasById.get(id);
  }

  public boolean containsLesson(String id) {
    return id != null && this.lessonsById.containsKey(id);
  }

  public record Section(String title, List<String> lines) {
    public Section {
      title = title == null ? "" : title;
      lines = lines == null ? List.of() : List.copyOf(lines);
    }
  }

  public record VocabItem(String de, String ru, String example) {
    public VocabItem {
      de = de == null ? "" : de;
      ru = ru == null ? "" : ru;
      example = example == null ? "" : example;
    }
  }

  public record Question(String prompt, String answer) {
    public Question {
      prompt = prompt == null ? "" : prompt;
      answer = answer == null ? "" : answer;
    }
  }

  public record TranscriptLine(String speaker, String text) {
    public TranscriptLine {
      speaker = speaker == null ? "" : speaker;
      text = text == null ? "" : text;
    }
  }

  public record ListeningExercise(
      String title,
      String instructions,
      String audio,
      List<TranscriptLine> transcript,
      List<Question> questions) {
    public ListeningExercise {
      title = title == null ? "" : title;
      instructions = instructions == null ? "" : instructions;
      audio = audio == null ? "" : audio;
      transcript = transcript == null ? List.of() : List.copyOf(transcript);
      questions = questions == null ? List.of() : List.copyOf(questions);
    }
  }

  public record SpeakingTask(String title, String text) {
    public SpeakingTask {
      title = title == null ? "" : title;
      text = text == null ? "" : text;
    }
  }

  public record SpeakingExercise(
      List<SpeakingTask> tasks, List<String> phrases, List<String> tips) {
    public SpeakingExercise {
      tasks = tasks == null ? List.of() : List.copyOf(tasks);
      phrases = phrases == null ? List.of() : List.copyOf(phrases);
      tips = tips == null ? List.of() : List.copyOf(tips);
    }
  }

  public record Lesson(
      String id,
      String block,
      int number,
      int week,
      String title,
      String ruTitle,
      String book,
      String overview,
      List<String> goals,
      List<Section> sections,
      List<VocabItem> vocab,
      ListeningExercise listening,
      SpeakingExercise speaking) {
    public Lesson {
      id = id == null ? "" : id;
      block = block == null ? "" : block;
      title = title == null ? "" : title;
      ruTitle = ruTitle == null ? "" : ruTitle;
      book = book == null ? "" : book;
      overview = overview == null ? "" : overview;
      goals = goals == null ? List.of() : List.copyOf(goals);
      sections = sections == null ? List.of() : List.copyOf(sections);
      vocab = vocab == null ? List.of() : List.copyOf(vocab);
      speaking =
          speaking == null ? new SpeakingExercise(List.of(), List.of(), List.of()) : speaking;
    }
  }

  public record Extra(String id, String title, String subtitle, List<Section> sections) {
    public Extra {
      id = id == null ? "" : id;
      title = title == null ? "" : title;
      subtitle = subtitle == null ? "" : subtitle;
      sections = sections == null ? List.of() : List.copyOf(sections);
    }
  }

  public record PlanRow(int week, String block, String content, String book, String result) {
    public PlanRow {
      block = block == null ? "" : block;
      content = content == null ? "" : content;
      book = book == null ? "" : book;
      result = result == null ? "" : result;
    }
  }

  public record Course(
      String id,
      String title,
      String subtitle,
      int weeks,
      List<PlanRow> plan,
      List<Lesson> lessons,
      List<Extra> extras) {
    public Course {
      id = id == null ? "" : id;
      title = title == null ? "" : title;
      subtitle = subtitle == null ? "" : subtitle;
      plan = plan == null ? List.of() : List.copyOf(plan);
      lessons = lessons == null ? List.of() : List.copyOf(lessons);
      extras = extras == null ? List.of() : List.copyOf(extras);
    }
  }
}
