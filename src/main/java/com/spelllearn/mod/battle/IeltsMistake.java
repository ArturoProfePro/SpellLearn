package com.spelllearn.mod.battle;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.FriendlyByteBuf;

public record IeltsMistake(
    String category, String quote, String fix, String reasonRu, float timestampSec) {

  private static final Pattern CONSONANT_AN =
      Pattern.compile("\\b(an)\\s+([bcdfghjklmnpqrstvwxyz][a-z]{2,})\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern VOWEL_A =
      Pattern.compile("\\b(a)\\s+([aeio][a-z]{2,})\\b", Pattern.CASE_INSENSITIVE);
  private static final Pattern SV_PLURAL_THINK =
      Pattern.compile(
          "\\b(people|students|criminals|governments)\\s+(thinks|believes|gives|provides|needs|helps|wants|shows)\\b",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern SV_SINGULAR_GIVE =
      Pattern.compile(
          "\\b(it|education|prison|government|technology)\\s+(give|provide|help|reduce|increase|make|allow|cause)\\b",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern PASSIVE_MISSING_BE =
      Pattern.compile(
          "\\b((?:will|would|can|could|should|must|might|may)\\s+(?:be\\s+not\\s+)?|(?:criminals|prisoners|people|students|data|trees)\\s+)(sent|punished|released|forced|treated|used|built|made|produced|done|solved|improved|banned|educate|educated)\\b",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern MODAL_TO =
      Pattern.compile(
          "\\b(should|must|can|could|will|would|might|may)\\s+to\\s+([a-z]+)\\b",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern CONTRACTION =
      Pattern.compile(
          "\\b(don't|can't|won't|isn't|aren't|doesn't|didn't|it's|they're|we're)\\b",
          Pattern.CASE_INSENSITIVE);
  private static final Pattern LOWERCASE_I = Pattern.compile("(?<=^|\\s)i(?=[\\s,.!?'])");
  private static final Pattern ALTHOUGH_COMMA =
      Pattern.compile("\\b(Although|However|Moreover|Nevertheless|Therefore)\\s+(?=[A-Z]?[a-z])");
  private static final Pattern TASK1_CLICHE =
      Pattern.compile("\\b(firstly|secondly|lastly|moreover)\\b", Pattern.CASE_INSENSITIVE);

  public static String normalizeCategory(String raw) {
    if (raw == null || raw.isBlank()) {
      return "OTHER";
    }
    String u = raw.strip().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
    if (u.contains("PASSIVE") || u.contains("MISSING_BE") || u.contains("AUXILIARY")) {
      return "PASSIVE_MISSING_BE";
    }
    if (u.contains("AGREE")
        || u.contains("SUBJECT_VERB")
        || u.contains("PLURAL")
        || u.equals("SV")) {
      return "SV_AGREEMENT";
    }
    if (u.contains("ARTICLE") || u.contains("A_AN")) {
      return "ARTICLE_A_AN";
    }
    if (u.contains("SPELL") || u.contains("TYPO") || u.contains("CASE") || u.contains("CAPITAL")) {
      return "SPELLING";
    }
    if (u.contains("TENSE") || u.contains("WOULD") || u.contains("PAST") || u.contains("ASPECT")) {
      return "TENSE_ASPECT";
    }
    if (u.contains("GERUND") || u.contains("INFINITIVE") || u.contains("MODAL")) {
      return "GERUND_INFINITIVE";
    }
    if (u.contains("STRESS") || u.contains("ACCENT")) {
      return "WORD_STRESS";
    }
    if (u.contains("PRON") || u.contains("TH") || u.contains("SOUND")) {
      return "PRONUNCIATION";
    }
    if (u.contains("FLUEN") || u.contains("PAUSE") || u.contains("HESIT") || u.contains("STALL")) {
      return "FLUENCY_PAUSE";
    }
    if (u.contains("LINK") || u.contains("COHES") || u.contains("PUNCT") || u.contains("COMMA")) {
      return "LINKING_COHESION";
    }
    if (u.contains("OVERVIEW")
        || u.contains("TASK")
        || u.contains("RESPONSE")
        || u.contains("ACHIEVE")) {
      return "TASK_ACHIEVEMENT";
    }
    if (u.contains("WORD")
        || u.contains("LEX")
        || u.contains("VOCAB")
        || u.contains("PREP")
        || u.contains("REGISTER")
        || u.contains("CHOICE")
        || u.contains("COLLOC")) {
      return "WORD_CHOICE";
    }
    return "OTHER";
  }

  public static String labelRu(String category) {
    return switch (normalizeCategory(category)) {
      case "PASSIVE_MISSING_BE" -> "Пассив / нет be";
      case "SV_AGREEMENT" -> "Согласование -s";
      case "ARTICLE_A_AN" -> "Артикли a/an/the";
      case "SPELLING" -> "Орфография";
      case "TENSE_ASPECT" -> "Времена / would";
      case "GERUND_INFINITIVE" -> "Герундий / модалы";
      case "WORD_CHOICE" -> "Лексика / предлоги";
      case "LINKING_COHESION" -> "Связность / пунктуация";
      case "PRONUNCIATION" -> "Произношение";
      case "WORD_STRESS" -> "Ударение";
      case "FLUENCY_PAUSE" -> "Беглость / паузы";
      case "TASK_ACHIEVEMENT" -> "Задача / Overview";
      default -> "Грамматика";
    };
  }

  public void write(FriendlyByteBuf buf) {
    buf.writeUtf(truncate(normalizeCategory(this.category), 32), 32);
    buf.writeUtf(truncate(this.quote == null ? "" : this.quote, 160), 160);
    buf.writeUtf(truncate(this.fix == null ? "" : this.fix, 180), 180);
    buf.writeUtf(truncate(this.reasonRu == null ? "" : this.reasonRu, 200), 200);
    buf.writeFloat(Float.isFinite(this.timestampSec) ? Math.max(0.0F, this.timestampSec) : 0.0F);
  }

  public static IeltsMistake read(FriendlyByteBuf buf) {
    return new IeltsMistake(
        normalizeCategory(buf.readUtf(32)),
        buf.readUtf(160),
        buf.readUtf(180),
        buf.readUtf(200),
        buf.readFloat());
  }

  private static String truncate(String s, int max) {
    return s.length() <= max ? s : s.substring(0, max);
  }

  public static float estimateTimestamp(String transcript, String quote, float durationSec) {
    float dur =
        Math.max(2.0F, Float.isFinite(durationSec) && durationSec > 0 ? durationSec : 20.0F);
    if (transcript == null || transcript.isBlank() || quote == null || quote.isBlank()) {
      return Math.min(dur - 0.5F, Math.max(1.2F, dur * 0.4F));
    }
    String trLow = transcript.toLowerCase(Locale.ROOT);
    String qLow = quote.strip().toLowerCase(Locale.ROOT);
    int idx = trLow.indexOf(qLow);
    if (idx < 0) {
      String[] words = qLow.split("\\s+");
      for (int i = 0; i < words.length - 1 && idx < 0; i++) {
        idx = trLow.indexOf(words[i] + " " + words[i + 1]);
      }
      if (idx < 0 && words.length > 0 && words[0].length() >= 3) {
        idx = trLow.indexOf(words[0]);
      }
    }
    if (idx < 0) {
      return Math.min(dur - 0.5F, Math.max(1.2F, dur * 0.45F));
    }
    int endChar = Math.min(trLow.length(), idx + Math.max(4, qLow.length()));
    float frac = (float) endChar / (float) Math.max(1, trLow.length());
    return Math.max(0.6F, Math.min(dur - 0.4F, frac * dur));
  }

  public static List<IeltsMistake> sortAndSpaceTimestamps(
      List<IeltsMistake> raw, String transcript, float durationSec) {
    if (raw == null || raw.isEmpty()) {
      return List.of();
    }
    List<IeltsMistake> list = new ArrayList<>();
    for (IeltsMistake m : raw) {
      if (m == null) {
        continue;
      }
      float ts = m.timestampSec();
      if (!Float.isFinite(ts) || ts <= 0.1F) {
        ts = estimateTimestamp(transcript, m.quote(), durationSec);
      } else if (durationSec > 1.0F && ts > durationSec - 0.2F) {
        ts = Math.max(0.5F, durationSec - 0.3F);
      }
      list.add(
          new IeltsMistake(
              normalizeCategory(m.category()),
              m.quote() == null ? "" : m.quote().strip(),
              m.fix() == null ? "" : m.fix().strip(),
              m.reasonRu() == null ? "" : m.reasonRu().strip(),
              ts));
    }
    list.sort(Comparator.comparingDouble(IeltsMistake::timestampSec));
    List<IeltsMistake> spaced = new ArrayList<>();
    float prevTs = -2.0F;
    for (IeltsMistake m : list) {
      float ts = m.timestampSec();
      if (ts - prevTs < 1.2F) {
        ts = prevTs + 1.2F;
      }
      prevTs = ts;
      spaced.add(new IeltsMistake(m.category(), m.quote(), m.fix(), m.reasonRu(), ts));
    }
    return List.copyOf(spaced);
  }

  public static List<IeltsMistake> detectOfflineWritingMistakes(String essay, boolean isTask1) {
    if (essay == null || essay.isBlank()) {
      return List.of();
    }
    List<IeltsMistake> out = new ArrayList<>();
    addMatches(
        out,
        PASSIVE_MISSING_BE,
        essay,
        "PASSIVE_MISSING_BE",
        m -> m.group(1) + "be " + m.group(2),
        "Пропущен глагол be в пассиве (нужно am/is/are/be + V3).");
    addMatches(
        out,
        SV_PLURAL_THINK,
        essay,
        "SV_AGREEMENT",
        m -> m.group(1) + " " + stripFinalS(m.group(2)),
        "После множественного числа (people/students) у глагола не ставится -s.");
    addMatches(
        out,
        SV_SINGULAR_GIVE,
        essay,
        "SV_AGREEMENT",
        m -> m.group(1) + " " + addFinalS(m.group(2)),
        "После it / единственного числа нужен глагол с окончанием -s.");
    addMatches(
        out,
        CONSONANT_AN,
        essay,
        "ARTICLE_A_AN",
        m -> "a " + m.group(2),
        "Перед согласным звуком пишется артикль a, а не an.");
    addMatches(
        out,
        VOWEL_A,
        essay,
        "ARTICLE_A_AN",
        m ->
            m.group(2).toLowerCase(Locale.ROOT).startsWith("uni") ? m.group(0) : "an " + m.group(2),
        "Перед гласным звуком нужен артикль an.");
    addMatches(
        out,
        MODAL_TO,
        essay,
        "GERUND_INFINITIVE",
        m -> m.group(1) + " " + m.group(2),
        "После модального глагола (should/can/must) частица to не ставится.");
    addMatches(
        out,
        LOWERCASE_I,
        essay,
        "SPELLING",
        m -> "I",
        "Местоимение I в английском всегда пишется с заглавной буквы.");

    checkTypo(out, essay, "sociaty", "society", "Частая опечатка: правильно society.");
    checkTypo(out, essay, "busieness", "business", "Опечатка: правильно business.");
    checkTypo(out, essay, "rehabilitaion", "rehabilitation", "Пропущена буква t: rehabilitation.");
    checkTypo(out, essay, "accoding", "according", "Пропущена r: according to.");
    checkTypo(
        out, essay, "in addiction", "in addition", "Не addiction (зависимость), а in addition.");
    checkTypo(out, essay, "fot instance", "for instance", "Опечатка: правильно for instance.");
    checkTypo(out, essay, "amon ", "among ", "Опечатка: правильно among.");
    checkTypo(out, essay, "tret", "threat", "Опечатка: правильно threat.");
    checkTypo(
        out,
        essay,
        "the society",
        "society",
        "Перед словом society в общем смысле артикль the не нужен.");

    addMatches(
        out,
        CONTRACTION,
        essay,
        "WORD_CHOICE",
        m -> expandContraction(m.group(1)),
        "В академическом IELTS Writing избегай сокращений (пиши полностью: do not / cannot).");

    if (isTask1) {
      addMatches(
          out,
          TASK1_CLICHE,
          essay,
          "LINKING_COHESION",
          m -> "By contrast / Turning to",
          "В Task 1 избегай связок эссе firstly/secondly/moreover — используй сравнения.");
    } else {
      Matcher ac = ALTHOUGH_COMMA.matcher(essay);
      if (ac.find() && "Therefore".equalsIgnoreCase(ac.group(1))) {
        out.add(
            new IeltsMistake(
                "LINKING_COHESION",
                ac.group(0).strip(),
                ac.group(1) + ",",
                "После вводного слова Therefore/However в начале фразы нужна запятая.",
                0.0F));
      }
    }

    if (out.size() > 8) {
      return List.copyOf(out.subList(0, 8));
    }
    return List.copyOf(out);
  }

  private static void checkTypo(
      List<IeltsMistake> out, String essay, String bad, String good, String reason) {
    int idx = essay.toLowerCase(Locale.ROOT).indexOf(bad.toLowerCase(Locale.ROOT));
    if (idx >= 0) {
      String q = essay.substring(idx, Math.min(essay.length(), idx + bad.length())).strip();
      out.add(new IeltsMistake("SPELLING", q, good.strip(), reason, 0.0F));
    }
  }

  private static void addMatches(
      List<IeltsMistake> out,
      Pattern pat,
      String essay,
      String cat,
      java.util.function.Function<Matcher, String> fixer,
      String reason) {
    Matcher m = pat.matcher(essay);
    if (m.find()) {
      String quote = m.group(0).strip();
      String fix = fixer.apply(m).strip();
      if (!quote.equalsIgnoreCase(fix) && !quote.isEmpty()) {
        out.add(new IeltsMistake(cat, quote, fix, reason, 0.0F));
      }
    }
  }

  private static String stripFinalS(String v) {
    return v.length() > 2 && v.endsWith("s") ? v.substring(0, v.length() - 1) : v;
  }

  private static String addFinalS(String v) {
    return v.endsWith("s") ? v : v + "s";
  }

  private static String expandContraction(String c) {
    return switch (c.toLowerCase(Locale.ROOT)) {
      case "don't" -> "do not";
      case "can't" -> "cannot";
      case "won't" -> "will not";
      case "isn't" -> "is not";
      case "aren't" -> "are not";
      case "doesn't" -> "does not";
      case "didn't" -> "did not";
      case "it's" -> "it is";
      case "they're" -> "they are";
      case "we're" -> "we are";
      default -> c;
    };
  }
}
