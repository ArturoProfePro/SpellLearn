package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.core.AnswerNormalizer;
import com.spelllearn.mod.learning.core.LearningProfile;
import com.spelllearn.mod.learning.core.LearningProfileCodec;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.core.WordPlanner;
import com.spelllearn.mod.learning.core.WordStat;
import java.util.Map;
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
  void profileResetClearsOnlyAllowedDomainButKeepsRaceAndRewards() {
    LearningProfile profile = new LearningProfile();
    assertTrue(profile.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.BOTH));
    profile.english().updateIelts(9, 3, Map.of("abc", 2), Map.of("SPELLING", 4));
    profile.grantReward("theory:de:de-artikel");
    assertTrue(profile.german().completeLesson("de-b1-01"));
    assertTrue(profile.german().markTaught("de-b1-02"));
    profile.track("en").charges = 5;
    profile.track("de").charges = 4;
    profile.resetProgress();
    assertEquals(com.spelllearn.mod.learning.core.LearnerRace.BOTH, profile.chosenRace());
    assertTrue(profile.hasReward("theory:de:de-artikel"), "reward ledger survives reset");
    assertEquals(0, profile.english().lastIeltsSessions());
    assertTrue(profile.english().ieltsExampleCounts().isEmpty());
    assertTrue(profile.english().ieltsCategoryCounts().isEmpty());
    assertEquals(0, profile.english().ieltsSessionsEarned());
    assertTrue(profile.german().courseDone().isEmpty());
    assertTrue(profile.german().taught().isEmpty());
    assertTrue(profile.german().learned().isEmpty());
    assertEquals(3, profile.track("en").charges);
    assertEquals(3, profile.track("de").charges);
    assertTrue(profile.english().track().theoryDone.isEmpty());
    assertTrue(profile.german().track().theoryDone.isEmpty());
  }

  @Test
  void raceIsPermanentAndDropsTheOtherDomain() {
    LearningProfile profile = new LearningProfile();
    assertFalse(profile.raceChosen());
    assertFalse(profile.allowsTrack("en"));
    assertFalse(profile.allowsTrack("de"));
    assertEquals("", profile.activeTrack());
    assertEquals(null, profile.track("en"));
    assertTrue(profile.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.EN));
    assertTrue(profile.raceChosen());
    assertEquals("en", profile.raceId());
    assertEquals("en", profile.activeTrack());
    assertTrue(profile.allowsTrack("en"));
    assertFalse(profile.allowsTrack("de"));
    assertNotNull(profile.english());
    assertEquals(null, profile.german());
    assertEquals(null, profile.track("de"));
    assertFalse(profile.setActiveTrack("de"));
    // Cannot re-choose, even the same race or another one.
    assertFalse(profile.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.EN));
    assertFalse(profile.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.DE));
    assertFalse(profile.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.BOTH));
    assertEquals("en", profile.raceId());
  }

  @Test
  void polyglotRaceCanSwitchOnlyBetweenAllowedTracks() {
    LearningProfile profile = new LearningProfile();
    assertTrue(profile.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.BOTH));
    assertTrue(profile.allowsTrack("en"));
    assertTrue(profile.allowsTrack("de"));
    assertEquals("en", profile.activeTrack());
    assertTrue(profile.setActiveTrack("de"));
    assertEquals("de", profile.activeTrack());
    assertTrue(profile.setActiveTrack("en"));
    assertFalse(profile.setActiveTrack("fr"));
    assertFalse(profile.setActiveTrack(""));
    assertEquals("en", profile.activeTrack());
  }

  @Test
  void rewardLedgerAndDomainsAreIsolatedBetweenRaces() {
    LearningProfile en = new LearningProfile();
    assertTrue(en.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.EN));
    assertTrue(en.grantReward("recall:en"));
    assertFalse(en.grantReward("recall:en"), "duplicate reward is idempotent");
    assertFalse(en.grantReward("recall:de"), "DE reward must not leak into EN race");
    assertFalse(en.grantReward("course:de:de-b1-01"));
    assertFalse(en.grantReward("unknown-format"));

    LearningProfile de = new LearningProfile();
    assertTrue(de.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.DE));
    assertTrue(de.grantReward("course:de:de-b1-01"));
    assertTrue(de.grantReward("exam:de:de-b1-01"));
    assertFalse(de.grantReward("recall:en"));
    assertFalse(de.grantReward("mastery:en:en-01"));
    assertTrue(de.hasReward("course:de:de-b1-01"));
    assertFalse(de.hasReward("recall:en"));
  }

  @Test
  void choosingRaceKeepsMatchingLegacyDataAndDiscardsTheRest() {
    String legacy =
        "{\"debug\":true,"
            + "\"lastIeltsSessions\":7,\"ieltsSessionsEarned\":4,"
            + "\"ieltsExampleCounts\":{\"fp\":3},"
            + "\"courseDone\":[\"de-b1-01\"],"
            + "\"rewardLedger\":[\"recall:en\",\"course:de:de-b1-01\"],"
            + "\"tracks\":{"
            + "\"en\":{\"charges\":5,\"wordId\":\"en-01\"},"
            + "\"de\":{\"charges\":4,\"wordId\":\"de-01\"}}}";
    LearningProfile en = LearningProfileCodec.decode(legacy);
    assertFalse(en.raceChosen(), "legacy profiles must choose a race on first entry");
    assertTrue(en.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.EN));
    assertEquals("en", en.activeTrack());
    assertEquals(5, en.track("en").charges);
    assertEquals(7, en.english().lastIeltsSessions());
    assertEquals(4, en.english().ieltsSessionsEarned());
    assertEquals(null, en.german());
    assertEquals(null, en.track("de"));
    assertTrue(en.hasReward("recall:en"));
    assertFalse(en.hasReward("course:de:de-b1-01"));

    LearningProfile de = LearningProfileCodec.decode(legacy);
    assertTrue(de.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.DE));
    assertEquals("de", de.activeTrack());
    assertEquals(4, de.track("de").charges);
    assertTrue(de.german().courseDone().contains("de-b1-01"));
    assertEquals(null, de.english());
    assertEquals(null, de.track("en"));
    assertTrue(de.hasReward("course:de:de-b1-01"));
    assertFalse(de.hasReward("recall:en"));
  }

  @Test
  void profileCodecRoundTripsRaceAndBothDomains() {
    LearningProfile profile = new LearningProfile();
    assertTrue(profile.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.BOTH));
    assertTrue(profile.setActiveTrack("de"));
    profile.english().updateIelts(7, 4, Map.of("fp-1", 3), Map.of("SPELLING", 5));
    assertTrue(profile.grantReward("spellcast:de:fireball"));
    assertTrue(profile.german().completeLesson("de-b1-01"));
    assertTrue(profile.german().markTaught("de-b1-02"));
    TrackState state = profile.track("de");
    state.charges = 4;
    state.wordId = "de-01";
    state.day = 99L;
    state.theoryDone.add("de-artikel");
    state.theoryRewarded.add("de-artikel");
    state.spellBindings.put("burning_dash", "de-09");
    state.spellBindings.put("haste", "de-01");
    state.spellBindings.put("fireball", "de-02");
    WordStat stat = state.stat("de-01");
    stat.wrong = 2;
    stat.streak = 1;
    stat.masteryRewarded = true;

    String json = LearningProfileCodec.encode(profile);
    LearningProfile decoded = LearningProfileCodec.decode(json);

    assertEquals(com.spelllearn.mod.learning.core.LearnerRace.BOTH, decoded.chosenRace());
    assertEquals("de", decoded.activeTrack());
    assertEquals(7, decoded.english().lastIeltsSessions());
    assertEquals(4, decoded.english().ieltsSessionsEarned());
    assertEquals(3, decoded.english().ieltsExampleCounts().get("fp-1"));
    assertEquals(5, decoded.english().ieltsCategoryCounts().get("SPELLING"));
    assertTrue(decoded.german().courseDone().contains("de-b1-01"));
    assertTrue(decoded.german().taught().contains("de-b1-02"));
    assertTrue(decoded.german().learned().contains("de-b1-01"));
    assertTrue(decoded.german().learned().contains("de-b1-02"));
    TrackState de = decoded.track("de");
    assertEquals(4, de.charges);
    assertEquals("de-01", de.wordId);
    assertEquals(2, de.stat("de-01").wrong);
    assertEquals(1, de.stat("de-01").streak);
    assertTrue(de.theoryDone.contains("de-artikel"));
    assertTrue(de.theoryRewarded.contains("de-artikel"));
    assertTrue(de.stat("de-01").masteryRewarded);
    assertTrue(decoded.hasReward("spellcast:de:fireball"));
    assertEquals("de-09", de.spellBindings.get("burning_dash"));
    assertEquals("de-01", de.spellBindings.get("haste"));
    assertEquals("de-02", de.spellBindings.get("fireball"));
  }

  @Test
  void profileCodecMigratesOldProfileWithoutTheorySetAndRequiresRaceChoice() {
    LearningProfile decoded =
        LearningProfileCodec.decode(
            "{\"activeTrack\":\"de\",\"tracks\":{\"de\":{\"charges\":4,\"words\":{}}}}");
    assertFalse(decoded.raceChosen());
    assertEquals("", decoded.activeTrack());
    assertEquals(null, decoded.track("de"));
    assertTrue(decoded.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.DE));
    assertEquals("de", decoded.activeTrack());
    assertEquals(4, decoded.track("de").charges);
    assertNotNull(decoded.track("de").theoryDone);
    assertTrue(decoded.track("de").theoryDone.isEmpty());
    assertNotNull(decoded.track("de").theoryRewarded);
    assertTrue(decoded.track("de").theoryRewarded.isEmpty());
    assertNotNull(decoded.track("de").spellBindings);
    assertTrue(decoded.track("de").spellBindings.isEmpty());
    assertEquals(null, decoded.english());
    assertEquals(null, decoded.track("en"));
  }

  @Test
  void profileCodecMigratesRewardMarkersForAlreadyMasteredProgress() {
    LearningProfile decoded =
        LearningProfileCodec.decode(
            "{\"activeTrack\":\"de\",\"tracks\":{\"de\":{\"charges\":4,"
                + "\"theoryDone\":[\"de-artikel\"],"
                + "\"words\":{\"de-01\":{\"streak\":3},\"de-02\":{\"streak\":1}}}}}");
    assertTrue(decoded.chooseRace(com.spelllearn.mod.learning.core.LearnerRace.DE));
    TrackState state = decoded.track("de");
    assertTrue(state.theoryRewarded.contains("de-artikel"));
    assertTrue(state.stat("de-01").masteryRewarded);
    org.junit.jupiter.api.Assertions.assertFalse(state.stat("de-02").masteryRewarded);
    assertTrue(decoded.hasReward("theory:de:de-artikel"));
    assertTrue(decoded.hasReward("mastery:de:de-01"));
  }
}
