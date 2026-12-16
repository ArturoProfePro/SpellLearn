package com.spelllearn.mod.learning.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Expands optional server command hooks fired on learning milestones.
 *
 * <p>Commands are pure strings so this stays independent of Minecraft and the modpack's optional
 * integrations. A template may contain multiple commands separated by newlines; blank lines and
 * {@code #} comments are ignored. Known placeholders use {@code {name}} syntax; unknown ones are
 * left untouched so typos are easy to spot in logs.
 */
public final class LearningRewards {
  public static final String PLACEHOLDER_PLAYER = "player";
  public static final String PLACEHOLDER_UUID = "uuid";
  public static final String PLACEHOLDER_TRACK = "track";
  public static final String PLACEHOLDER_WORD = "word";
  public static final String PLACEHOLDER_WORD_TEXT = "word_text";
  public static final String PLACEHOLDER_SPELL = "spell";
  public static final String PLACEHOLDER_LEVEL = "level";
  public static final String PLACEHOLDER_NODE = "node";
  public static final String PLACEHOLDER_SESSIONS = "sessions";
  public static final String PLACEHOLDER_EXAM_POINTS = "exam_points";
  public static final String PLACEHOLDER_MISTAKES = "mistakes";
  public static final String PLACEHOLDER_STREAK = "streak";
  public static final String PLACEHOLDER_DAILY_GOAL = "daily_goal";

  private static final Pattern TOKEN = Pattern.compile("\\{([a-z_]+)}");

  private LearningRewards() {}

  public static List<String> expand(List<? extends String> templates, Map<String, String> values) {
    if (templates == null || templates.isEmpty()) {
      return List.of();
    }
    List<String> commands = new ArrayList<>();
    Map<String, String> safeValues = values == null ? Map.of() : values;
    for (String template : templates) {
      if (template == null || template.isBlank()) {
        continue;
      }
      for (String rawLine : template.split("\\R")) {
        String line = rawLine.strip();
        if (line.isEmpty() || line.startsWith("#")) {
          continue;
        }
        commands.add(substitute(line, safeValues));
      }
    }
    return List.copyOf(commands);
  }

  public static String substitute(String template, Map<String, String> values) {
    if (template == null || template.isEmpty() || values == null || values.isEmpty()) {
      return template == null ? "" : template;
    }
    Matcher matcher = TOKEN.matcher(template);
    StringBuilder out = new StringBuilder();
    while (matcher.find()) {
      String key = matcher.group(1);
      String replacement = values.get(key);
      if (replacement == null) {
        matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group(0)));
      } else {
        matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
      }
    }
    matcher.appendTail(out);
    return out.toString();
  }
}
