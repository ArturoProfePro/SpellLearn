package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.core.AnswerNormalizer;
import com.freestyle.mod.learning.core.LearningProfile;
import com.freestyle.mod.learning.core.LearningProfileCodec;
import com.freestyle.mod.learning.core.TrackState;
import com.freestyle.mod.learning.core.WordPlanner;
import com.freestyle.mod.learning.core.WordStat;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LearningCoreTest {
  @Test
  void catalogLoadsEnglishAndGermanPacks() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack en = catalog.pack("en");
    LearningPack de = catalog.pack("de");
    assertNotNull(en);
    assertNotNull(de);
    assertEquals("en", en.language());
    assertEquals("de", de.language());
    assertTrue(en.words().size() >= 10);
    assertTrue(de.words().size() >= 10);
    for (WordEntry word : de.words()) {
      assertFalse(word.word().isBlank());
      assertFalse(word.prompt().isBlank());
    }
  }

  @Test
  void catalogKeepsPackOrderStable() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    java.util.List<String> ids = new java.util.ArrayList<>();
    for (LearningPack pack : catalog.packs()) {
      ids.add(pack.id());
    }
    assertEquals(java.util.List.of("en", "de"), ids);
  }

  @Test
  void answerNormalizerIsCaseAndWhitespaceSafe() {
    assertTrue(AnswerNormalizer.matches("  ÜBEN ", "üben"));
    assertTrue(AnswerNormalizer.matches("environment", "ENVIRONMENT"));
    assertTrue(AnswerNormalizer.matches("der Apfel", "der   apfel"));
    assertFalse(AnswerNormalizer.matches("enviroment", "environment"));
  }

  @Test
  void spokenNormalizerIgnoresDroppedUmlautsAndSharpSOnlyForVoice() {
    assertTrue(AnswerNormalizer.matchesSpoken("uben", "üben"));
    assertTrue(AnswerNormalizer.matchesSpoken("  ÜBEN ", "üben"));
    assertTrue(AnswerNormalizer.matchesSpoken("strasse", "Straße"));
    assertTrue(AnswerNormalizer.matchesSpoken("environment", "environment"));
    assertFalse(AnswerNormalizer.matches("uben", "üben"), "typed spelling remains strict");
    assertFalse(AnswerNormalizer.matchesSpoken("enviroment", "environment"));
    assertFalse(AnswerNormalizer.matchesSpoken("", "üben"));
  }

  @Test
  void plannerKeepsTheSameWordForOneDayAndPrefersAnErrorWord() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack pack = catalog.pack("en");
    assertNotNull(pack);
    TrackState state = new TrackState();
    long day = 1234L;
    UUID player = UUID.fromString("11111111-2222-3333-4444-555555555555");

    // Mark every word as mastered, then make one word the only strong error.
    for (WordEntry word : pack.words()) {
      WordStat stat = new WordStat();
      stat.correct = 3;
      stat.wrong = 0;
      stat.streak = 3;
      stat.nextDay = day + 10;
      state.words.put(word.id(), stat);
    }
    WordEntry error = pack.words().get(0);
    WordStat errorStat = state.words.get(error.id());
    errorStat.correct = 0;
    errorStat.wrong = 4;
    errorStat.streak = 0;
    errorStat.nextDay = day + 1;

    WordEntry first = WordPlanner.choose(pack, state, player, day);
    assertEquals(error.id(), first.id());
    WordEntry again = WordPlanner.choose(pack, state, player, day);
    assertEquals(error.id(), again.id(), "a daily word must be stable within the same day");

    state.wordId = "";
    WordEntry next = WordPlanner.choose(pack, state, player, day);
    assertNotNull(next);
    assertFalse(next.id().isBlank());
  }

  @Test
  void pinnedGuidedWordOverridesPlannerPriorityForTheDay() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack de = catalog.pack("de");
    assertNotNull(de);
    TrackState state = new TrackState();
    long day = 4321L;
    UUID player = UUID.fromString("11111111-2222-3333-4444-555555555555");
    state.day = day;
    state.wordId = "de-16";

    WordEntry chosen = WordPlanner.choose(de, state, player, day);
    assertEquals("de-16", chosen.id());
    assertEquals("искать", chosen.prompt());
  }

  @Test
  void profileResetClearsTracksAndImportMarker() {
    LearningProfile profile = new LearningProfile();
    profile.lastIeltsSessions = 9;
    profile.ieltsExampleCounts.put("abc", 2);
    profile.ieltsCategoryCounts.put("SPELLING", 4);
    profile.programTracks.add("de");
    profile.starterSpell = "dash";
    profile.spellLevels.put("dash", 2);
    profile.trialTrack = "de";
    profile.trialSpell = "dash";
    profile.trialSuccesses = 1;
    profile.trialRequired = 3;
    profile.track("en").charges = 5;
    profile.resetProgress();
    assertTrue(profile.tracks.isEmpty());
    assertEquals(0, profile.lastIeltsSessions);
    assertTrue(profile.ieltsExampleCounts.isEmpty());
    assertTrue(profile.ieltsCategoryCounts.isEmpty());
    assertTrue(profile.programTracks.contains("de"), "program assignment survives progress reset");
    assertEquals("", profile.starterSpell);
    assertTrue(profile.spellLevels.isEmpty());
    assertEquals("", profile.trialSpell);
    assertEquals(0, profile.trialRequired);
    assertEquals(3, profile.track("en").charges);
  }

  @Test
  void profileCodecRoundTrips() {
    LearningProfile profile = new LearningProfile();
    profile.activeTrack = "de";
    profile.lastIeltsSessions = 7;
    profile.ieltsExampleCounts.put("fp-1", 3);
    profile.ieltsCategoryCounts.put("SPELLING", 5);
    profile.programTracks.add("en");
    profile.starterSpell = "haste";
    profile.spellLevels.put("haste", 2);
    profile.trialTrack = "de";
    profile.trialSpell = "prospect";
    profile.trialSuccesses = 2;
    profile.trialRequired = 3;
    TrackState state = profile.track("de");
    state.charges = 4;
    state.wordId = "de-01";
    state.day = 99L;
    state.theoryDone.add("de-artikel");
    WordStat stat = state.stat("de-01");
    stat.wrong = 2;
    stat.streak = 1;

    String json = LearningProfileCodec.encode(profile);
    LearningProfile decoded = LearningProfileCodec.decode(json);

    assertEquals("de", decoded.activeTrack);
    assertEquals(7, decoded.lastIeltsSessions);
    assertEquals(4, decoded.track("de").charges);
    assertEquals("de-01", decoded.track("de").wordId);
    assertEquals(2, decoded.track("de").stat("de-01").wrong);
    assertEquals(1, decoded.track("de").stat("de-01").streak);
    assertTrue(decoded.track("de").theoryDone.contains("de-artikel"));
    assertEquals(3, decoded.ieltsExampleCounts.get("fp-1"));
    assertEquals(5, decoded.ieltsCategoryCounts.get("SPELLING"));
    assertTrue(decoded.programTracks.contains("en"));
    assertEquals("haste", decoded.starterSpell);
    assertEquals(2, decoded.spellLevel("haste"));
    assertEquals("de", decoded.trialTrack);
    assertEquals("prospect", decoded.trialSpell);
    assertEquals(2, decoded.trialSuccesses);
    assertEquals(3, decoded.trialRequired);
  }

  @Test
  void profileCodecMigratesOldProfileWithoutTheorySet() {
    LearningProfile decoded =
        LearningProfileCodec.decode(
            "{\"activeTrack\":\"de\",\"tracks\":{\"de\":{\"charges\":4,\"words\":{}}}}");
    assertEquals("de", decoded.activeTrack);
    assertEquals(4, decoded.track("de").charges);
    assertNotNull(decoded.track("de").theoryDone);
    assertTrue(decoded.track("de").theoryDone.isEmpty());
    assertNotNull(decoded.ieltsExampleCounts);
    assertTrue(decoded.ieltsExampleCounts.isEmpty());
    assertNotNull(decoded.ieltsCategoryCounts);
    assertTrue(decoded.ieltsCategoryCounts.isEmpty());
    assertNotNull(decoded.programTracks);
    assertTrue(decoded.programTracks.isEmpty());
    assertEquals("", decoded.starterSpell);
    assertNotNull(decoded.spellLevels);
    assertTrue(decoded.spellLevels.isEmpty());
    assertEquals("", decoded.trialTrack);
    assertEquals("", decoded.trialSpell);
  }
}
