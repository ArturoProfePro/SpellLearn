package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.core.LearnerRace;
import com.spelllearn.mod.learning.core.LearningProfile;
import com.spelllearn.mod.learning.core.LearningProfileCodec;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Hard encoding invariants for the permanent race/domain separation. */
class LearnerRaceTest {
  @Test
  void raceIdsAndTracksAreExactAndDisjointWhereExpected() {
    assertEquals(
        List.of("en", "de", "both"),
        List.of(LearnerRace.values()).stream().map(LearnerRace::id).toList());
    assertEquals(List.of("en"), LearnerRace.EN.tracks());
    assertEquals(List.of("de"), LearnerRace.DE.tracks());
    assertEquals(List.of("en", "de"), LearnerRace.BOTH.tracks());
    assertTrue(LearnerRace.EN.allowsTrack("en"));
    assertFalse(LearnerRace.EN.allowsTrack("de"));
    assertTrue(LearnerRace.DE.allowsTrack("de"));
    assertFalse(LearnerRace.DE.allowsTrack("en"));
    assertTrue(LearnerRace.BOTH.allowsTrack("en"));
    assertTrue(LearnerRace.BOTH.allowsTrack("de"));
    assertFalse(LearnerRace.EN.allowsTrack(null));
    assertFalse(LearnerRace.DE.allowsTrack(""));
  }

  @Test
  void raceExamModeUsesOnlyItsOwnDomain() {
    assertEquals("en", LearnerRace.EN.examMode("en"));
    assertEquals("en", LearnerRace.EN.examMode("de"));
    assertEquals("de", LearnerRace.DE.examMode("de"));
    assertEquals("de", LearnerRace.DE.examMode("en"));
    assertEquals("en", LearnerRace.BOTH.examMode("en"));
    assertEquals("de", LearnerRace.BOTH.examMode("de"));
    assertEquals("en", LearnerRace.BOTH.examMode(""));
  }

  @Test
  void raceParsingIsStrictAndCaseInsensitive() {
    assertEquals(Optional.of(LearnerRace.EN), LearnerRace.parse("EN"));
    assertEquals(Optional.of(LearnerRace.DE), LearnerRace.parse(" de "));
    assertEquals(Optional.of(LearnerRace.BOTH), LearnerRace.parse("both"));
    assertEquals(Optional.empty(), LearnerRace.parse(""));
    assertEquals(Optional.empty(), LearnerRace.parse(null));
    assertEquals(Optional.empty(), LearnerRace.parse("fr"));
    assertEquals(Optional.empty(), LearnerRace.parse("en,de"));
  }

  @Test
  void codecEnforcesDisallowedDomainRemovalOnLoad() {
    String tampered =
        "{\"version\":2,\"race\":\"en\",\"debug\":false,"
            + "\"english\":{\"lastIeltsSessions\":2,\"track\":{\"charges\":4}},"
            + "\"german\":{\"courseDone\":[\"de-b1-01\"],\"track\":{\"charges\":5}},"
            + "\"rewardLedger\":[\"recall:en\",\"course:de:de-b1-01\"]}";
    LearningProfile p = LearningProfileCodec.decode(tampered);
    assertEquals(LearnerRace.EN, p.chosenRace());
    assertNull(p.german());
    assertEquals(null, p.track("de"));
    assertEquals(2, p.english().lastIeltsSessions());
    assertTrue(p.hasReward("recall:en"));
    assertFalse(p.hasReward("course:de:de-b1-01"));
  }

  @Test
  void invalidRaceFallsBackToOnboardingNotToBoth() {
    LearningProfile p =
        LearningProfileCodec.decode(
            "{\"version\":2,\"race\":\"admin\",\"english\":{\"track\":{\"charges\":3}}}");
    assertFalse(p.raceChosen());
    assertFalse(p.allowsTrack("en"));
    assertFalse(p.allowsTrack("de"));
    assertEquals("", p.activeTrack());
  }

  @Test
  void profileAndDomainFieldsAreEncapsulatedAndCollectionsAreReadOnly() throws Exception {
    java.util.Set<String> expected =
        java.util.Set.of("activeTrack", "race", "english", "german", "rewardLedger");
    for (String name : expected) {
      var field = LearningProfile.class.getDeclaredField(name);
      assertFalse(
          java.lang.reflect.Modifier.isPublic(field.getModifiers()), name + " must not be public");
      assertFalse(
          java.lang.reflect.Modifier.isProtected(field.getModifiers()),
          name + " must not be protected");
    }
    for (var field : LearningProfile.class.getDeclaredFields()) {
      assertFalse(
          field.getName().equals("programTracks"), "legacy global programTracks must not exist");
    }
    var enField = com.spelllearn.mod.learning.core.EnglishDomain.class.getDeclaredField("track");
    assertFalse(java.lang.reflect.Modifier.isPublic(enField.getModifiers()));
    var deField =
        com.spelllearn.mod.learning.core.GermanDomain.class.getDeclaredField("courseDone");
    assertFalse(java.lang.reflect.Modifier.isPublic(deField.getModifiers()));
    var deTaught = com.spelllearn.mod.learning.core.GermanDomain.class.getDeclaredField("taught");
    assertFalse(java.lang.reflect.Modifier.isPublic(deTaught.getModifiers()));

    LearningProfile p = new LearningProfile();
    assertTrue(p.chooseRace(LearnerRace.BOTH));
    org.junit.jupiter.api.Assertions.assertThrows(
        UnsupportedOperationException.class, () -> p.english().ieltsExampleCounts().put("x", 1));
    org.junit.jupiter.api.Assertions.assertThrows(
        UnsupportedOperationException.class, () -> p.german().courseDone().add("de-b1-01"));
    org.junit.jupiter.api.Assertions.assertThrows(
        UnsupportedOperationException.class, () -> p.german().taught().add("de-b1-01"));
    org.junit.jupiter.api.Assertions.assertThrows(
        UnsupportedOperationException.class, () -> p.german().learned().add("de-b1-01"));
    org.junit.jupiter.api.Assertions.assertThrows(
        UnsupportedOperationException.class, () -> p.rewards().add("recall:en"));
  }

  @Test
  void debugRaceHooksExplicitlyResetAndForceRaceForTesting() {
    LearningProfile p = new LearningProfile();
    assertTrue(p.chooseRace(LearnerRace.EN));
    p.track("en").charges = 5;
    assertTrue(p.grantReward("recall:en"));
    assertTrue(p.debugSetRace(LearnerRace.DE));
    assertEquals(LearnerRace.DE, p.chosenRace());
    assertEquals("de", p.activeTrack());
    assertNull(p.english());
    assertNotNull(p.german());
    assertEquals(3, p.track("de").charges);

    p.debugResetRace();
    assertFalse(p.raceChosen());
    assertFalse(p.allowsTrack("en"));
    assertFalse(p.allowsTrack("de"));
    assertEquals("", p.activeTrack());
    assertTrue(p.chooseRace(LearnerRace.BOTH));
    assertEquals(LearnerRace.BOTH, p.chosenRace());
    assertTrue(p.allowsTrack("en"));
    assertTrue(p.allowsTrack("de"));
  }
}
