package com.spelllearn.mod.battle;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cleans scraped IELTS offline-bank text: removes broken HTML/XML fragments, entity noise and
 * duplicated instruction prefixes so questions render as plain text in the exam screens.
 */
public final class IeltsTextSanitizer {
  private static final Pattern HTML_TAG =
      Pattern.compile(
          "(?is)</?(?:input|strong|b|i|em|span|div|p|br|label|option|select|textarea|table|thead|tbody|tr|td|th|ul|ol|li|h[1-6]|a|img|script|style)\\b[^<>]{0,500}>");
  private static final Pattern GENERIC_TAG =
      Pattern.compile("(?s)<\\s*/?\\s*[a-zA-Z][^<>]{0,300}>");
  private static final Pattern RESIDUAL_INPUT =
      Pattern.compile(
          "(?i)\\b[a-z0-9_-]*answer_\\d+(?:_\\d+)?\"?\\s+name=\"[^\"]*\"\\s+spellcheck=\"[^\"]*\"\\s+type=\"[^\"]*\"\\s*/?>?");
  private static final Pattern RESIDUAL_ATTRS =
      Pattern.compile("(?i)\\b[a-z][a-z0-9_-]{0,20}=\"[^\"]{0,250}\"\\s*/?>?");
  private static final Pattern RESIDUAL_ANSWER_ID =
      Pattern.compile("(?i)\"?\\b[a-z0-9_-]*answer_\\d+(?:_\\d+)?\"?\\s*/?>?");
  private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(x?[0-9a-fA-F]+);");
  private static final Pattern INSTRUCTION_PREFIX =
      Pattern.compile(
          "(?i)^\\s*(?:Answer the following questions[^.]*\\.\\s*|Write\\s+(?:NO MORE THAN\\s+)?[^.]*?for each answer\\.\\s*|Complete\\s+(?:the\\s+)?(?:notes|table|form|sentences?|summary)[^.]*\\.\\s*)+");

  private IeltsTextSanitizer() {}

  public static String clean(String raw) {
    if (raw == null) {
      return "";
    }
    String s = raw.replace("\r\n", "\n").replace('\r', '\n');
    s = decodeEntities(s);
    s = HTML_TAG.matcher(s).replaceAll(" ");
    s = GENERIC_TAG.matcher(s).replaceAll(" ");
    s = RESIDUAL_INPUT.matcher(s).replaceAll(" ");
    s = RESIDUAL_ATTRS.matcher(s).replaceAll(" ");
    s = RESIDUAL_ANSWER_ID.matcher(s).replaceAll(" ");
    s = s.replace("\u00a0", " ").replace("\u200b", "").replace("\ufeff", "");
    s = s.replaceAll("[ \\t\\x0B\\f]+", " ");
    s = s.replaceAll(" ?\\n ?", "\n");
    s = s.replaceAll("\\n{3,}", "\n\n");
    return s.strip();
  }

  public static String cleanPrompt(String raw) {
    String s = clean(raw);
    s = INSTRUCTION_PREFIX.matcher(s).replaceFirst("");
    s = s.replaceAll("\\s+", " ").strip();
    return s;
  }

  private static String decodeEntities(String s) {
    Matcher m = NUMERIC_ENTITY.matcher(s);
    StringBuilder out = new StringBuilder();
    while (m.find()) {
      String token = m.group(1);
      String replacement = m.group(0);
      try {
        int code =
            token.startsWith("x") || token.startsWith("X")
                ? Integer.parseInt(token.substring(1), 16)
                : Integer.parseInt(token, 10);
        if (code > 0 && code <= 0x10FFFF) {
          replacement = new String(Character.toChars(code));
        }
      } catch (Exception ignored) {
      }
      m.appendReplacement(out, Matcher.quoteReplacement(replacement));
    }
    m.appendTail(out);
    String r = out.toString();
    return r.replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&rsquo;", "’")
        .replace("&lsquo;", "‘")
        .replace("&ldquo;", "“")
        .replace("&rdquo;", "”")
        .replace("&ndash;", "–")
        .replace("&mdash;", "—");
  }
}
