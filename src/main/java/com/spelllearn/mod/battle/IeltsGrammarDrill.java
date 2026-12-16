package com.spelllearn.mod.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 20-second IELTS Grammar Fix Micro-Drills targeted at the player's own systematic error categories
 * from {@link IeltsMistakeTracker}.
 */
public final class IeltsGrammarDrill {
  public record Item(
      String id,
      String category,
      String brokenSentence,
      List<String> options,
      int correctIndex,
      String ruleRu,
      boolean fromPlayerHistory) {}

  private record Template(
      String id,
      String category,
      String broken,
      String correct,
      String distractor1,
      String distractor2,
      String ruleRu) {}

  private static final List<Template> BANK =
      List.of(
          // Articles (a / an / the / zero)
          new Template(
              "art-1",
              "ARTICLE_A_AN",
              "Getting a manager position requires [an degree] in business.",
              "a degree",
              "an degree",
              "the degree of",
              "Перед согласным звуком (/d/) ставится 'a', а не 'an'."),
          new Template(
              "art-2",
              "ARTICLE_A_AN",
              "Many graduates enter [an university] to boost their career.",
              "a university",
              "an university",
              "university of",
              "University начинается со звука /j/ ('ю'), поэтому всегда 'a university'."),
          new Template(
              "art-3",
              "ARTICLE_A_AN",
              "This policy gives [a opportunity] for young people to succeed.",
              "an opportunity",
              "a opportunity",
              "opportunity",
              "Перед гласным звуком (/ɒ/) нужен артикль 'an': an opportunity."),
          new Template(
              "art-4",
              "ARTICLE_A_AN",
              "In conclusion, [a better employment] is not the only benefit.",
              "better employment",
              "a better employment",
              "an better employment",
              "Employment — неисчисляемое существительное, артикль 'a/an' не ставится."),
          // Passive Voice
          new Template(
              "pas-1",
              "PASSIVE_MISSING_BE",
              "Most minor crimes [commits] due to economic hardship.",
              "are committed",
              "commits",
              "were commit",
              "Пассив в Present Simple: are + V3 (are committed)."),
          new Template(
              "pas-2",
              "PASSIVE_MISSING_BE",
              "Some people [convinced] that strict prison terms deter crime.",
              "are convinced",
              "convinced",
              "have convince",
              "Прилагательное/пассив 'убеждены': are convinced, а не просто convinced."),
          new Template(
              "pas-3",
              "PASSIVE_MISSING_BE",
              "The new transport hub [will built] before 2030.",
              "will be built",
              "will built",
              "will building",
              "Future Passive: will + be + V3 (will be built)."),
          new Template(
              "pas-4",
              "PASSIVE_MISSING_BE",
              "If offenders [provided] vocational training, reoffending falls.",
              "are provided with",
              "provided",
              "are provide",
              "Пассив: are provided with (им предоставляют обучение)."),
          // Modal + to trap
          new Template(
              "mod-1",
              "GERUND_INFINITIVE",
              "Governments [should to invest] more heavily in public transit.",
              "should invest",
              "should to invest",
              "should investing",
              "После модальных глаголов (should/could/must/can) частица 'to' НЕ ставится!"),
          new Template(
              "mod-2",
              "GERUND_INFINITIVE",
              "Without skills, ex-prisoners [could not to find] a stable job.",
              "could not find",
              "could not to find",
              "could not found",
              "После could/can/would всегда голый инфинитив V1 без 'to'."),
          new Template(
              "mod-3",
              "GERUND_INFINITIVE",
              "Rehabilitation [might to reduce] the number of repeat offenders.",
              "might reduce",
              "might to reduce",
              "might reduces",
              "После might — чистый глагол V1 без 'to' и без '-s'."),
          // Subject-Verb Agreement (SVA)
          new Template(
              "sva-1",
              "SV_AGREEMENT",
              "Some people [thinks] that university is only for getting a job.",
              "think",
              "thinks",
              "is thinking",
              "People — множественное число, поэтому 'Some people think' без '-s'."),
          new Template(
              "sva-2",
              "SV_AGREEMENT",
              "Providing rehabilitation [give] wider benefits to society.",
              "gives",
              "give",
              "are giving",
              "Герундий в роли подлежащего (Providing...) всегда в единственном числе -> gives."),
          new Template(
              "sva-3",
              "SV_AGREEMENT",
              "University education [provide] both skills and lifelong contacts.",
              "provides",
              "provide",
              "are provide",
              "Education — единственное число -> глагол с '-s': provides."),
          // Prepositions
          new Template(
              "prep-1",
              "WORD_CHOICE",
              "Universities should not aim only [on producing] specialists.",
              "at producing",
              "on producing",
              "in producing",
              "Устойчивое управление: aim at doing / aim to do (не aim on)."),
          new Template(
              "prep-2",
              "WORD_CHOICE",
              "Prisons are necessary [for keep] dangerous criminals away.",
              "for keeping",
              "for keep",
              "to keeping",
              "После предлога 'for' всегда герундий V-ing (for keeping) или инфинитив 'to keep'."),
          new Template(
              "prep-3",
              "WORD_CHOICE",
              "Disadvantaged youths often [tend on commit] minor offences.",
              "tend to commit",
              "tend on commit",
              "tend for committing",
              "Глагол tend всегда требует 'to + V1': tend to commit."),
          // Spelling & Punctuation traps
          new Template(
              "spl-1",
              "SPELLING",
              "[In addiction], universities help students build social networks.",
              "In addition",
              "In addiction",
              "In adition",
              "Addiction = зависимость! Для связки 'кроме того' пишется 'In addition'."),
          new Template(
              "spl-2",
              "SPELLING",
              "[Its clear] that remote work saves commuting time.",
              "It is clear",
              "Its clear",
              "It's clearly",
              "В академическом IELTS пиши 'It is clear' (Its без апострофа = 'его/её')."),
          new Template(
              "spl-3",
              "SPELLING",
              "Education brings wider benefits to [sociaty] as a whole.",
              "society",
              "sociaty",
              "sosiety",
              "Правильное написание: society (через 'e')."));

  private IeltsGrammarDrill() {}

  /**
   * Builds a 3-question micro-drill prioritized by the player's top systematic error categories and
   * recent personal mistakes.
   */
  public static List<Item> buildDrill(IeltsMistakeTracker.Snapshot stats, int count, Random rng) {
    int n = Math.max(1, Math.min(5, count));
    Random r = rng != null ? rng : new Random();
    List<Item> out = new ArrayList<>();

    // 1. Try to pull up to 1 real past mistake from the player's own history
    if (stats != null && stats.topCategories() != null) {
      record PersonalPair(String category, IeltsMistakeTracker.Example ex) {}
      List<PersonalPair> personal = new ArrayList<>();
      for (IeltsMistakeTracker.CategoryStat cs : stats.topCategories()) {
        if (cs != null && cs.recentExamples() != null) {
          for (IeltsMistakeTracker.Example ex : cs.recentExamples()) {
            if (ex != null
                && ex.quote() != null
                && ex.fix() != null
                && ex.quote().strip().length() >= 4
                && ex.fix().strip().length() >= 4
                && ex.quote().strip().length() <= 68
                && ex.fix().strip().length() <= 68
                && !ex.quote().strip().equalsIgnoreCase(ex.fix().strip())) {
              personal.add(new PersonalPair(cs.category(), ex));
            }
          }
        }
      }
      if (!personal.isEmpty()) {
        Collections.shuffle(personal, r);
        PersonalPair chosen = personal.get(0);
        String q = chosen.ex().quote().strip();
        String fix = chosen.ex().fix().strip();
        String distractor = makeDistractor(q, fix);
        List<String> opts = new ArrayList<>(List.of(fix, q, distractor));
        Collections.shuffle(opts, r);
        int idx = opts.indexOf(fix);
        String rule =
            (chosen.ex().reasonRu() != null && !chosen.ex().reasonRu().isBlank())
                ? chosen.ex().reasonRu()
                : ("Твоя прошлая ошибка (" + IeltsMistake.labelRu(chosen.category()) + ").");
        out.add(
            new Item(
                "personal-" + chosen.category(),
                chosen.category(),
                "Fix your own past mistake: \"" + q + "\"",
                List.copyOf(opts),
                idx,
                rule,
                true));
      }
    }

    // 2. Rank categories by player's systematic error counts (weakest first)
    List<String> priorityCats = new ArrayList<>();
    if (stats != null && stats.topCategories() != null) {
      for (IeltsMistakeTracker.CategoryStat cs : stats.topCategories()) {
        if (cs != null && cs.category() != null) {
          priorityCats.add(cs.category());
        }
      }
    }

    Map<String, List<Template>> byCat = new LinkedHashMap<>();
    for (Template t : BANK) {
      byCat.computeIfAbsent(t.category(), k -> new ArrayList<>()).add(t);
    }

    List<Template> picked = new ArrayList<>();
    for (String cat : priorityCats) {
      if (picked.size() + out.size() >= n) {
        break;
      }
      List<Template> bucket = byCat.get(cat);
      if (bucket != null && !bucket.isEmpty()) {
        List<Template> shuffled = new ArrayList<>(bucket);
        Collections.shuffle(shuffled, r);
        for (Template t : shuffled) {
          if (!picked.contains(t)) {
            picked.add(t);
            break;
          }
        }
      }
    }

    // 3. Fill any remaining slots with shuffled templates from BANK
    List<Template> rest = new ArrayList<>(BANK);
    Collections.shuffle(rest, r);
    for (Template t : rest) {
      if (picked.size() + out.size() >= n) {
        break;
      }
      if (!picked.contains(t)) {
        picked.add(t);
      }
    }

    for (Template t : picked) {
      List<String> opts = new ArrayList<>(List.of(t.correct(), t.distractor1(), t.distractor2()));
      Collections.shuffle(opts, r);
      int idx = opts.indexOf(t.correct());
      out.add(
          new Item(t.id(), t.category(), t.broken(), List.copyOf(opts), idx, t.ruleRu(), false));
    }

    return List.copyOf(out);
  }

  private static String makeDistractor(String quote, String fix) {
    if (quote.toLowerCase().contains(" the ")) {
      return quote.replaceFirst("(?i)\\bthe\\b", "a");
    }
    if (fix.toLowerCase().startsWith("are ")) {
      return "is " + fix.substring(4);
    }
    if (fix.toLowerCase().startsWith("a ")) {
      return "an " + fix.substring(2);
    }
    if (fix.toLowerCase().startsWith("an ")) {
      return "a " + fix.substring(3);
    }
    return quote + " (no change)";
  }
}
