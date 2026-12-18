package com.spelllearn.mod.battle;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class IeltsGrader {
  private static final Pattern WORD_PAT = Pattern.compile("[A-Za-z0-9'’-]+");
  private static final Pattern LOWER_I = Pattern.compile("(?<!\\S)i(?!\\S)");
  private static final Pattern ITS_TRAP =
      Pattern.compile("\\bIts\\s+(clear|important|true|possible|obvious|evident)\\b");
  private static final Pattern ARTICLE_TRAP =
      Pattern.compile("\\b(a\\s+[aeiou]\\w+|an\\s+university)\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern MODAL_TO_TRAP =
      Pattern.compile(
          "\\b(could|couldn't|should|would|can|cannot|will)\\s+to\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern PASSIVE_TRAP =
      Pattern.compile(
          "\\b(will|would|could|should)\\s+(done|became|increases|increased)\\b",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern WOULD_COUNT =
      Pattern.compile("\\bI\\s+would\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern OPTION_PREFIX =
      Pattern.compile("^\\s*([A-Za-z0-9]{1,4})\\s*[:.)]\\s+.*$", Pattern.DOTALL);

  private IeltsGrader() {}

  public static boolean matchesAnswer(String userInput, String officialAnswer) {
    if (userInput == null || officialAnswer == null) {
      return false;
    }
    String u = normalize(userInput);
    if (u.isEmpty()) {
      return false;
    }

    // Extract optional letter prefix if user clicked "A: Some text"
    String[] parts = officialAnswer.split("\\s*/\\s*|\\s+OR\\s+");
    for (String rawAlt : parts) {
      String alt = normalize(rawAlt);
      if (equalsAllowingLeadingThe(alt, u)) {
        return true;
      }
      // Handle optional parenthetical tokens: "(the) park" -> matches "the park" or "park"
      if (rawAlt.contains("(")) {
        String withoutParens = normalize(rawAlt.replaceAll("\\([^)]*\\)", " "));
        String withParensContent = normalize(rawAlt.replace("(", "").replace(")", ""));
        if ((!withoutParens.isEmpty() && equalsAllowingLeadingThe(withoutParens, u))
            || (!withParensContent.isEmpty() && equalsAllowingLeadingThe(withParensContent, u))) {
          return true;
        }
      }
    }
    return false;
  }

  /** Extracts an option key from labels such as "A: text", "i. heading" or "CL. lab". */
  static String optionPrefix(String value) {
    if (value == null) {
      return "";
    }
    Matcher m = OPTION_PREFIX.matcher(value.strip());
    return m.matches() ? m.group(1) : "";
  }

  /** Compares a clicked/selected option label or typed key against the official answer. */
  public static boolean matchesChoice(String userInput, String officialAnswer) {
    if (matchesAnswer(userInput, officialAnswer)) {
      return true;
    }
    String key = optionPrefix(userInput);
    return !key.isEmpty() && matchesAnswer(key, officialAnswer);
  }

  /**
   * Scores one bank question. Multi-select (checkbox) groups give one mark per correct option
   * matched, matching the Engnovate grader; every other type gives 0 or 1.
   */
  public static int scoreQuestion(String kind, String userInput, String officialAnswer, int marks) {
    if (userInput == null || officialAnswer == null || userInput.isBlank()) {
      return 0;
    }
    if ("multi".equals(kind)) {
      java.util.Set<String> expected = new java.util.LinkedHashSet<>();
      for (String raw : officialAnswer.split("\\s*/\\s*|\\s+OR\\s+")) {
        String n = normalize(raw);
        if (!n.isEmpty()) {
          expected.add(n);
        }
      }
      java.util.Set<String> actual = new java.util.LinkedHashSet<>();
      for (String line : userInput.split("\n")) {
        if (line.isBlank()) {
          continue;
        }
        String key = optionPrefix(line);
        actual.add(normalize(key.isEmpty() ? line : key));
      }
      int hit = 0;
      for (String e : expected) {
        if (actual.contains(e)) {
          hit++;
        }
      }
      return Math.min(Math.max(1, marks), hit);
    }
    if ("text".equals(kind)) {
      return matchesAnswer(userInput, officialAnswer) ? 1 : 0;
    }
    return matchesChoice(userInput, officialAnswer) ? 1 : 0;
  }

  private static boolean equalsAllowingLeadingThe(String a, String b) {
    if (a.isEmpty() || b.isEmpty()) {
      return false;
    }
    return a.equals(b) || ("the " + a).equals(b) || ("the " + b).equals(a);
  }

  static String normalize(String s) {
    String stripped = s.strip();
    // If option formatted like "A: Some text", keep "A" when matched against letter keys,
    // while keeping full text normalized too.
    if (stripped.matches("^[A-Za-z]\\s*:\\s+.+")) {
      stripped = stripped.substring(0, 1);
    }
    return stripped
        .toLowerCase(Locale.ROOT)
        .replaceAll("[’'`]", "'")
        .replaceAll("^[\"'.,;:!?]+|[\"'.,;:!?]+$", "")
        .replaceAll("\\s+", " ")
        .strip();
  }

  public static int scoreToBandScore(int correct, int total) {
    if (total <= 0) {
      return 0;
    }
    double scaled40 = (Math.max(0, Math.min(total, correct)) / (double) total) * 40.0;
    if (scaled40 >= 39.0) {
      return 90;
    }
    if (scaled40 >= 37.0) {
      return 85;
    }
    if (scaled40 >= 35.0) {
      return 80;
    }
    if (scaled40 >= 33.0) {
      return 75;
    }
    if (scaled40 >= 30.0) {
      return 70;
    }
    if (scaled40 >= 27.0) {
      return 65;
    }
    if (scaled40 >= 23.0) {
      return 60;
    }
    if (scaled40 >= 19.0) {
      return 55;
    }
    if (scaled40 >= 15.0) {
      return 50;
    }
    if (scaled40 >= 10.0) {
      return 45;
    }
    if (scaled40 >= 6.0) {
      return 40;
    }
    return correct > 0 ? 35 : 20;
  }

  public static int countWords(String text) {
    if (text == null || text.isBlank()) {
      return 0;
    }
    Matcher m = WORD_PAT.matcher(text);
    int n = 0;
    while (m.find()) {
      n++;
    }
    return n;
  }

  public static List<String> detectBig6Warnings(String essay) {
    List<String> out = new ArrayList<>();
    if (essay == null || essay.isBlank()) {
      return out;
    }
    if (ITS_TRAP.matcher(essay).find()) {
      out.add("Use 'It is clear/important...' instead of 'Its'");
    }
    if (ARTICLE_TRAP.matcher(essay).find()) {
      out.add("Article check: 'an + vowel' / 'a university'");
    }
    if (MODAL_TO_TRAP.matcher(essay).find()) {
      out.add("No 'to' after modals (should remain, couldn't hire)");
    }
    if (PASSIVE_TRAP.matcher(essay).find()) {
      out.add("Passive needs 'be': 'will be done' / 'could be increased'");
    }
    if (LOWER_I.matcher(essay).find()) {
      out.add("Capitalize pronoun 'I'");
    }
    String low = essay.toLowerCase(Locale.ROOT);
    if (low.contains("sociaty")
        || low.contains("busieness")
        || low.contains("in addiction")
        || low.contains("accoding")) {
      out.add("Spelling check: society / business / In addition / according");
    }
    Matcher wm = WOULD_COUNT.matcher(essay);
    int woulds = 0;
    while (wm.find()) {
      woulds++;
    }
    if (woulds >= 3) {
      out.add("'I would' x" + woulds + " — use Present Simple or 'will' for facts");
    }
    return out;
  }

  public static int overallBandScore(Map<IeltsSkill, Integer> scores) {
    if (scores == null || scores.isEmpty()) {
      return 0;
    }
    int sum = 0;
    int count = 0;
    for (Integer val : scores.values()) {
      if (val != null && val > 0) {
        sum += val;
        count++;
      }
    }
    if (count == 0) {
      return 0;
    }
    double avg = sum / (double) count;
    return IeltsBank.roundToHalfBandScore((int) Math.round(avg));
  }
}
