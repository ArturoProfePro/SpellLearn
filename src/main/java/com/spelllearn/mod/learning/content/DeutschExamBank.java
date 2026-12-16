package com.spelllearn.mod.learning.content;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Pure builders/graders for the German B1→B2 program mode. The tasks are derived from Vlad Popov's
 * course lessons (vocabulary, listening exercises, speaking tasks, goals), so Deutsch mode is
 * driven by the program content instead of a separate side course.
 */
public final class DeutschExamBank {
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

  public record ChoiceQuestion(String prompt, List<String> options, int correctIndex) {
    public ChoiceQuestion {
      options = options == null ? List.of() : List.copyOf(options);
    }
  }

  public record WritingTask(String topic, String prompt, List<String> requiredWords, int minWords) {
    public WritingTask {
      requiredWords = requiredWords == null ? List.of() : List.copyOf(requiredWords);
      minWords = Math.max(20, minWords);
    }
  }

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

  public static String pickLessonId(
      CourseCatalog catalog, Set<String> completed, int tier, long seed) {
    List<CourseCatalog.Lesson> all = catalog == null ? List.of() : catalog.lessons();
    if (all.isEmpty()) {
      return "";
    }
    int wanted = blockRank(tier);
    List<CourseCatalog.Lesson> pool = new ArrayList<>();
    for (CourseCatalog.Lesson lesson : all) {
      if (completed == null || !completed.contains(lesson.id())) {
        if (blockRank(lesson.block()) == wanted) {
          pool.add(lesson);
        }
      }
    }
    if (pool.isEmpty()) {
      for (CourseCatalog.Lesson lesson : all) {
        if (completed == null || !completed.contains(lesson.id())) {
          pool.add(lesson);
        }
      }
    }
    if (pool.isEmpty()) {
      for (CourseCatalog.Lesson lesson : all) {
        if (blockRank(lesson.block()) == wanted) {
          pool.add(lesson);
        }
      }
    }
    if (pool.isEmpty()) {
      pool.addAll(all);
    }
    int idx = Math.floorMod((int) (seed ^ (seed >>> 32)), pool.size());
    return pool.get(idx).id();
  }

  private static int blockRank(int tier) {
    if (tier <= 2) {
      return 0;
    }
    if (tier <= 4) {
      return 1;
    }
    return 2;
  }

  private static int blockRank(String block) {
    if ("B1".equalsIgnoreCase(block)) {
      return 0;
    }
    if ("B2".equalsIgnoreCase(block)) {
      return 1;
    }
    return 2;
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
      return new WritingTask("", "", List.of(), 80);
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
    return new WritingTask(topic, prompt.toString(), List.copyOf(required), minWords);
  }

  public static int writingScorePercent(CourseCatalog.Lesson lesson, String text) {
    WritingTask task = writingTask(lesson);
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
