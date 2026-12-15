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
    assertTrue(AnswerNormalizer.matches("weil es regnet.", "weil es regnet"));
    assertTrue(AnswerNormalizer.matches("\"environment\"!", "environment"));
    assertTrue(
        AnswerNormalizer.matchesAny(
            "according to", "according", java.util.List.of("according to")));
    assertTrue(
        AnswerNormalizer.matchesAnySpoken(
            "According to!", "according", java.util.List.of("according to")));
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
  void plannerRespectsReviewIntervalsAndPrefersDueReviewsOverFreshWords() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack pack = catalog.pack("en");
    assertNotNull(pack);
    long day = 500L;
    UUID player = UUID.fromString("11111111-2222-3333-4444-555555555555");
    WordEntry fresh = pack.words().get(1);
    WordEntry futureInProgress = pack.words().get(0);
    WordEntry masteredDue = pack.words().get(2);

    TrackState state = new TrackState();
    for (WordEntry word : pack.words()) {
      WordStat stat = new WordStat();
      stat.correct = 3;
      stat.streak = 3;
      stat.nextDay = day + 10;
      state.words.put(word.id(), stat);
    }
    WordStat futureStat = state.stat(futureInProgress.id());
    futureStat.correct = 1;
    futureStat.streak = 1;
    futureStat.nextDay = day + 2;
    state.words.remove(fresh.id());

    for (int i = 0; i < 8; i++) {
      state.wordId = "";
      UUID p = UUID.nameUUIDFromBytes(("player-" + i).getBytes());
      WordEntry picked = WordPlanner.choose(pack, state, p, day);
      assertEquals(fresh.id(), picked.id(), "future-reviewed words must not be repeated today");
    }

    // If everything is scheduled for the future, fall back to the nearest scheduled word.
    WordStat freshStat = state.stat(fresh.id());
    freshStat.correct = 1;
    freshStat.streak = 1;
    freshStat.nextDay = day + 20;
    state.wordId = "";
    WordEntry fallback = WordPlanner.choose(pack, state, player, day);
    assertEquals(futureInProgress.id(), fallback.id());

    // A mastered word that became due is a maintenance review and goes before untouched words.
    TrackState reviewState = new TrackState();
    for (WordEntry word : pack.words()) {
      WordStat stat = new WordStat();
      stat.correct = 3;
      stat.streak = 3;
      stat.nextDay = day + 10;
      reviewState.words.put(word.id(), stat);
    }
    WordStat dueStat = reviewState.stat(masteredDue.id());
    dueStat.correct = 4;
    dueStat.streak = 3;
    dueStat.wrong = 1;
    dueStat.nextDay = day - 1;
    reviewState.words.remove(fresh.id());
    for (int i = 0; i < 5; i++) {
      reviewState.wordId = "";
      UUID p = UUID.nameUUIDFromBytes(("review-" + i).getBytes());
      WordEntry picked = WordPlanner.choose(pack, reviewState, p, day);
      assertEquals(masteredDue.id(), picked.id(), "due maintenance review outranks fresh words");
    }
  }

  @Test
  void plannerCanExcludeTheFailedWordForTheNextPrompt() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack pack = catalog.pack("en");
    assertNotNull(pack);
    TrackState state = new TrackState();
    long day = 700L;
    UUID player = UUID.fromString("11111111-2222-3333-4444-555555555555");
    WordEntry first = WordPlanner.choose(pack, state, player, day);
    assertNotNull(first);
    state.wordId = "";
    WordEntry next = WordPlanner.chooseExcluding(pack, state, player, day, first.id());
    assertNotNull(next);
    assertFalse(next.id().equals(first.id()), "short retry queue must not repeat immediately");
  }

  @Test
  void bonusPracticeRotatesToLeastPracticedAndNeverLoopsOneWord() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack pack = catalog.pack("en");
    assertNotNull(pack);
    long day = 800L;
    UUID player = UUID.fromString("11111111-2222-3333-4444-555555555555");
    TrackState state = new TrackState();
    for (WordEntry word : pack.words()) {
      WordStat stat = new WordStat();
      stat.correct = 5;
      stat.streak = 3;
      stat.nextDay = day + 1;
      state.words.put(word.id(), stat);
    }
    WordEntry least = pack.words().get(3);
    state.stat(least.id()).correct = 1;
    WordEntry picked = WordPlanner.choose(pack, state, player, day);
    assertEquals(least.id(), picked.id(), "bonus practice starts with the least-practiced word");

    state.wordId = "";
    WordEntry next = WordPlanner.chooseExcluding(pack, state, player, day, picked.id());
    assertNotNull(next);
    assertFalse(next.id().equals(picked.id()), "bonus practice must not loop the same word");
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
    profile.equippedSpell = "dash";
    profile.ieltsSessionsEarned = 3;
    profile.spellLevels.put("dash", 2);
    profile.trialTrack = "de";
    profile.trialSpell = "dash";
    profile.trialSuccesses = 1;
    profile.trialRequired = 3;
    profile.rewardLedger.add("theory:de:de-artikel");
    profile.courseDone.add("de-b1-01");
    profile.track("en").charges = 5;
    profile.resetProgress();
    assertTrue(
        profile.rewardLedger.contains("theory:de:de-artikel"),
        "reward ledger must survive progress reset");
    assertTrue(profile.tracks.isEmpty());
    assertEquals(0, profile.lastIeltsSessions);
    assertTrue(profile.ieltsExampleCounts.isEmpty());
    assertTrue(profile.ieltsCategoryCounts.isEmpty());
    assertTrue(profile.programTracks.contains("de"), "program assignment survives progress reset");
    assertEquals("", profile.starterSpell);
    assertEquals("", profile.equippedSpell);
    assertEquals(0, profile.ieltsSessionsEarned);
    assertTrue(profile.spellLevels.isEmpty());
    assertEquals("", profile.trialSpell);
    assertEquals(0, profile.trialRequired);
    assertTrue(profile.courseDone.isEmpty(), "course progress resets with the profile");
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
    profile.equippedSpell = "prospect";
    profile.ieltsSessionsEarned = 4;
    profile.spellLevels.put("haste", 2);
    profile.trialTrack = "de";
    profile.trialSpell = "prospect";
    profile.trialSuccesses = 2;
    profile.trialRequired = 3;
    profile.rewardLedger.add("skill:dash:2");
    TrackState state = profile.track("de");
    state.charges = 4;
    state.wordId = "de-01";
    state.day = 99L;
    state.theoryDone.add("de-artikel");
    state.theoryRewarded.add("de-artikel");
    state.spellBindings.put("dash", "de-09");
    state.spellBindings.put("haste", "de-01");
    state.spellBindings.put("prospect", "de-02");
    WordStat stat = state.stat("de-01");
    stat.wrong = 2;
    stat.streak = 1;
    stat.masteryRewarded = true;

    String json = LearningProfileCodec.encode(profile);
    LearningProfile decoded = LearningProfileCodec.decode(json);

    assertEquals("de", decoded.activeTrack);
    assertEquals(7, decoded.lastIeltsSessions);
    assertEquals(4, decoded.track("de").charges);
    assertEquals("de-01", decoded.track("de").wordId);
    assertEquals(2, decoded.track("de").stat("de-01").wrong);
    assertEquals(1, decoded.track("de").stat("de-01").streak);
    assertTrue(decoded.track("de").theoryDone.contains("de-artikel"));
    assertTrue(decoded.track("de").theoryRewarded.contains("de-artikel"));
    assertTrue(decoded.track("de").stat("de-01").masteryRewarded);
    assertEquals(3, decoded.ieltsExampleCounts.get("fp-1"));
    assertEquals(5, decoded.ieltsCategoryCounts.get("SPELLING"));
    assertTrue(decoded.programTracks.contains("en"));
    assertEquals("haste", decoded.starterSpell);
    assertEquals("prospect", decoded.equippedSpell);
    assertEquals(4, decoded.ieltsSessionsEarned);
    assertEquals(2, decoded.spellLevel("haste"));
    assertEquals("de", decoded.trialTrack);
    assertEquals("prospect", decoded.trialSpell);
    assertEquals(2, decoded.trialSuccesses);
    assertEquals(3, decoded.trialRequired);
    assertTrue(decoded.rewardLedger.contains("skill:dash:2"));
    assertEquals("de-09", decoded.track("de").spellBindings.get("dash"));
    assertEquals("de-01", decoded.track("de").spellBindings.get("haste"));
    assertEquals("de-02", decoded.track("de").spellBindings.get("prospect"));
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
    assertNotNull(decoded.track("de").theoryRewarded);
    assertTrue(decoded.track("de").theoryRewarded.isEmpty());
    assertNotNull(decoded.track("de").spellBindings);
    assertTrue(decoded.track("de").spellBindings.isEmpty());
    assertNotNull(decoded.ieltsExampleCounts);
    assertTrue(decoded.ieltsExampleCounts.isEmpty());
    assertNotNull(decoded.ieltsCategoryCounts);
    assertTrue(decoded.ieltsCategoryCounts.isEmpty());
    assertNotNull(decoded.programTracks);
    assertTrue(decoded.programTracks.isEmpty());
    assertEquals("", decoded.starterSpell);
    assertEquals("", decoded.equippedSpell);
    assertEquals(0, decoded.ieltsSessionsEarned);
    assertNotNull(decoded.spellLevels);
    assertTrue(decoded.spellLevels.isEmpty());
    assertEquals("", decoded.trialTrack);
    assertEquals("", decoded.trialSpell);
  }

  @Test
  void profileCodecMigratesRewardMarkersForAlreadyMasteredProgress() {
    LearningProfile decoded =
        LearningProfileCodec.decode(
            "{\"activeTrack\":\"de\",\"starterSpell\":\"dash\","
                + "\"spellLevels\":{\"dash\":2,\"haste\":1},"
                + "\"tracks\":{\"de\":{\"charges\":4,"
                + "\"theoryDone\":[\"de-artikel\"],"
                + "\"words\":{\"de-01\":{\"streak\":3},\"de-02\":{\"streak\":1}}}}}");
    TrackState state = decoded.track("de");
    assertTrue(state.theoryRewarded.contains("de-artikel"));
    assertTrue(state.stat("de-01").masteryRewarded);
    org.junit.jupiter.api.Assertions.assertFalse(state.stat("de-02").masteryRewarded);
    assertTrue(decoded.rewardLedger.contains("theory:de:de-artikel"));
    assertTrue(decoded.rewardLedger.contains("mastery:de:de-01"));
    assertTrue(decoded.rewardLedger.contains("skill:dash:2"));
    assertTrue(decoded.rewardLedger.contains("skill:haste:1"));
  }
}
