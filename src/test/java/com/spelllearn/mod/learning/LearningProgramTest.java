package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.core.LearningProgram;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LearningProgramTest {
  @Test
  void emptyAssignmentAllowsAllTracksForBackwardsCompatibility() {
    assertTrue(LearningProgram.allows(null, "en"));
    assertTrue(LearningProgram.allows(Set.of(), "en"));
    assertTrue(LearningProgram.allows(Set.of(), "de"));
    assertFalse(LearningProgram.allows(Set.of("en"), "de"));
    assertTrue(LearningProgram.allows(Set.of("en"), "en"));
    assertFalse(LearningProgram.allows(Set.of("en"), null));
  }

  @Test
  void parsesBothAndKnownTracksAndRejectsUnknown() {
    List<String> known = List.of("en", "de");
    assertEquals(Optional.of(Set.of()), LearningProgram.parse("both", known));
    assertEquals(Optional.of(Set.of()), LearningProgram.parse(" ALL ", known));
    assertEquals(Optional.of(Set.of()), LearningProgram.parse("  ", known));
    assertEquals(Optional.of(Set.of("en")), LearningProgram.parse(" EN ", known));
    assertEquals(Optional.of(Set.of("de")), LearningProgram.parse("de", known));
    assertTrue(LearningProgram.parse("fr", known).isEmpty());
    assertTrue(LearningProgram.parse(null, known).isPresent());
  }

  @Test
  void describeIsStable() {
    assertEquals("both", LearningProgram.describe(Set.of()));
    assertEquals("both", LearningProgram.describe(null));
    assertEquals("de,en", LearningProgram.describe(Set.of("en", "de")));
    assertEquals("en", LearningProgram.describe(Set.of("en")));
  }

  @Test
  void programChoiceIsAlsoTheExamMode() {
    assertEquals("en", LearningProgram.examMode(Set.of(), "en"));
    assertEquals("de", LearningProgram.examMode(Set.of(), "de"));
    assertEquals("en", LearningProgram.examMode(Set.of("en"), "de"));
    assertEquals("de", LearningProgram.examMode(Set.of("de"), "en"));
    assertEquals("de", LearningProgram.examMode(Set.of("en", "de"), "de"));
    assertEquals("EN · IELTS", LearningProgram.modeLabel("en"));
    assertEquals("DE · B1→B2", LearningProgram.modeLabel("de"));
  }

  @Test
  void resolveActiveKeepsAllowedTrackOrFallsBackToFirstAssignedTrack() {
    List<String> ordered = List.of("en", "de");
    assertEquals("de", LearningProgram.resolveActive(Set.of(), "de", ordered));
    assertEquals("en", LearningProgram.resolveActive(Set.of("en"), "de", ordered));
    assertEquals("de", LearningProgram.resolveActive(Set.of("de"), "en", ordered));
    assertEquals("en", LearningProgram.resolveActive(Set.of("en"), "en", ordered));
    assertEquals(
        "fr", LearningProgram.resolveActive(Set.of("fr"), "fr", ordered), "no known fallback");
  }
}
