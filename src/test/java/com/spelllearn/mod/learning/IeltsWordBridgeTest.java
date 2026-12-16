package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.learning.adapter.ielts.IeltsWordBridge;
import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import com.spelllearn.mod.learning.content.LearningCatalog;
import java.util.List;
import org.junit.jupiter.api.Test;

class IeltsWordBridgeTest {
  @Test
  void misspelledEnvironmentMapsToEnvironmentWord() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack en = catalog.pack("en");
    List<String> ids = IeltsWordBridge.fromText("i wrote enviroment and sociaty in my essay", en);
    assertTrue(ids.contains("en-01"), "environment should match");
    assertTrue(ids.contains("en-21"), "society should match despite the typo");
  }

  @Test
  void exactWordsAndPunctuationAreHandled() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack en = catalog.pack("en");
    List<String> ids = IeltsWordBridge.fromText("Environment, business! friend?", en);
    assertTrue(ids.contains("en-01"));
    assertTrue(ids.contains("en-04"));
    assertTrue(ids.contains("en-15"));
  }

  @Test
  void shortWordsDoNotUseLargeEditDistance() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack de = catalog.pack("de");
    List<String> ids = IeltsWordBridge.fromText("schnell lernen", de);
    assertEquals(2, ids.size());
    assertTrue(ids.contains("de-12"));
    assertTrue(ids.contains("de-13"));
  }

  @Test
  void legacyOfflineDetectorTyposMapToNewRefineWords() {
    LearningPack en = LearningCatalog.loadDefault().pack("en");
    List<String> ids =
        IeltsWordBridge.fromText("rehabilitaion accoding amon tret in addiction fot instance", en);
    assertTrue(ids.contains("en-31"), "rehabilitation");
    assertTrue(ids.contains("en-32"), "according");
    assertTrue(ids.contains("en-33"), "addition");
    assertTrue(ids.contains("en-34"), "instance");
    assertTrue(ids.contains("en-35"), "among");
    assertTrue(ids.contains("en-36"), "threat");
  }

  @Test
  void spellingCategoryDoesNotBlanketImportWords() {
    LearningPack en = LearningCatalog.loadDefault().pack("en");
    assertTrue(fromCategory(en, "SPELLING").isEmpty());
    List<String> typo = IeltsWordBridge.fromText("I wrote sociaty and rehabilitaion.", en);
    assertTrue(typo.contains("en-21"));
    assertTrue(typo.contains("en-31"));
  }

  @Test
  void grammarCategoriesBringTargetedWordsWithoutTextMatches() {
    LearningPack en = LearningCatalog.loadDefault().pack("en");

    List<String> passive = fromCategory(en, "PASSIVE_MISSING_BE");
    assertTrue(passive.contains("en-26"), "passive mistakes should target punish");
    assertTrue(passive.contains("en-37"), "passive mistakes should target educate");

    List<String> agreement = fromCategory(en, "SV_AGREEMENT");
    assertTrue(agreement.contains("en-27"), "agreement should target student");
    assertTrue(agreement.contains("en-28"), "agreement should target reduce");

    List<String> linking = fromCategory(en, "LINKING_COHESION");
    assertTrue(linking.size() <= 2, "category matches are capped at 2 words per session");
    assertTrue(linking.contains("en-14"));
    assertTrue(linking.contains("en-22"));

    List<String> gerund = fromCategory(en, "GERUND_INFINITIVE");
    assertTrue(gerund.size() <= 2);
    assertTrue(gerund.contains("en-17"));
    assertTrue(gerund.contains("en-25"));

    List<String> task = fromCategory(en, "TASK_ACHIEVEMENT");
    assertEquals(List.of("en-30"), task);

    List<String> wordChoice = fromCategory(en, "WORD_CHOICE");
    assertTrue(wordChoice.contains("en-04"));
    assertTrue(wordChoice.contains("en-25"));
  }

  @Test
  void categoryMappingDeduplicatesTextMatchesAndNormalizesAliases() {
    LearningPack en = LearningCatalog.loadDefault().pack("en");
    // Raw alias "SV" normalizes to SV_AGREEMENT; quote also mentions "student".
    IeltsMistake mistake =
        new IeltsMistake("SV", "many student thinks", "many students think", "согласование", 0F);
    List<String> ids = IeltsWordBridge.fromMistakes(List.of(mistake), en);
    long studentMatches = ids.stream().filter("en-27"::equals).count();
    assertEquals(1, studentMatches);
    assertTrue(ids.contains("en-28"));
  }

  @Test
  void categoryMatchesPreferWordsWithLowerStreak() {
    LearningPack en = LearningCatalog.loadDefault().pack("en");
    IeltsMistake mistake = new IeltsMistake("LINKING_COHESION", "wrong", "right", "reason", 0F);
    java.util.Map<String, Integer> streaks =
        java.util.Map.of(
            "en-14", 3,
            "en-22", 2,
            "en-23", 0,
            "en-24", 1,
            "en-32", 5,
            "en-33", 4,
            "en-34", 3);
    List<String> ids = IeltsWordBridge.fromMistakes(List.of(mistake), en, streaks);
    assertTrue(ids.contains("en-23"));
    assertTrue(ids.contains("en-24"));
    assertFalse(ids.contains("en-14"));
    assertFalse(ids.contains("en-22"));
  }

  @Test
  void unknownCategoriesDoNotProduceWords() {
    LearningPack en = LearningCatalog.loadDefault().pack("en");
    List<String> ids = fromCategory(en, "UNKNOWN_CATEGORY");
    assertTrue(ids.isEmpty());
  }

  @Test
  void wordEntryMatchesCategoriesCaseInsensitively() {
    WordEntry word =
        new WordEntry("x", "word", "prompt", "example", "dash", List.of("SV_AGREEMENT"));
    assertTrue(word.matchesErrorCategory("sv_agreement"));
    assertFalse(word.matchesErrorCategory("SPELLING"));
    assertFalse(word.matchesErrorCategory(""));
    assertFalse(word.matchesErrorCategory(null));
  }

  private static List<String> fromCategory(LearningPack pack, String category) {
    IeltsMistake mistake = new IeltsMistake(category, "wrong", "right", "reason", 0F);
    return IeltsWordBridge.fromMistakes(List.of(mistake), pack);
  }
}
