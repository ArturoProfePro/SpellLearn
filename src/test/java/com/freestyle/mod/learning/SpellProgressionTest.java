package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.core.SpellProgression;
import java.util.List;
import org.junit.jupiter.api.Test;

class SpellProgressionTest {
  private static WordEntry word(String id, String spell) {
    return new WordEntry(id, id, "prompt", "example", spell);
  }

  @Test
  void requirementsGrowByRankAndUnlockedSpellCount() {
    assertEquals(2, SpellProgression.progressRequired(0, 1));
    assertEquals(4, SpellProgression.progressRequired(0, 2));
    assertEquals(6, SpellProgression.progressRequired(1, 1));
    assertEquals(6, SpellProgression.progressRequired(1, 3));
    assertEquals(10, SpellProgression.progressRequired(2, 1));
    assertEquals(10, SpellProgression.progressRequired(2, 3));
    assertEquals(2, SpellProgression.trialRequired(1));
    assertEquals(3, SpellProgression.trialRequired(2));
    assertEquals(4, SpellProgression.trialRequired(3));
    assertEquals(1, SpellProgression.nextTargetLevel(0));
    assertEquals(2, SpellProgression.nextTargetLevel(1));
    assertEquals(3, SpellProgression.nextTargetLevel(2));
    assertEquals(3, SpellProgression.nextTargetLevel(3));
  }

  @Test
  void testStartsOnlyWhenProgressEnoughAndNotMaxed() {
    assertFalse(SpellProgression.canStartTest(0, 1, 1));
    assertTrue(SpellProgression.canStartTest(0, 1, 2));
    assertFalse(SpellProgression.canStartTest(0, 2, 3));
    assertTrue(SpellProgression.canStartTest(0, 2, 4));
    assertFalse(SpellProgression.canStartTest(1, 1, 5));
    assertTrue(SpellProgression.canStartTest(1, 1, 6));
    assertFalse(SpellProgression.canStartTest(2, 3, 9));
    assertTrue(SpellProgression.canStartTest(2, 3, 10));
    assertFalse(SpellProgression.canStartTest(3, 3, 100));
  }

  @Test
  void autoCastPrefersUnlockedTagSpellThenEquippedSpellAndSkipsTypedDash() {
    assertEquals("haste", SpellProgression.autoCastSpell("haste", 1, "prospect", 1, false));
    assertEquals("prospect", SpellProgression.autoCastSpell("dash", 1, "prospect", 2, false));
    assertEquals("dash", SpellProgression.autoCastSpell("dash", 1, "prospect", 2, true));
    assertEquals("", SpellProgression.autoCastSpell("dash", 1, "dash", 2, false));
    assertEquals("", SpellProgression.autoCastSpell("haste", 0, "", 0, true));
    assertEquals("haste", SpellProgression.autoCastSpell("haste", 1, "prospect", 0, true));
  }

  @Test
  void levelsScaleEffectsAndReduceCooldown() {
    assertEquals(7_000, SpellProgression.cooldownMs(7_000, 0));
    assertEquals(7_000, SpellProgression.cooldownMs(7_000, 1));
    assertEquals(6_000, SpellProgression.cooldownMs(7_000, 2));
    assertEquals(5_000, SpellProgression.cooldownMs(7_000, 3));
    assertEquals(3_000, SpellProgression.cooldownMs(1_000, 9));

    assertEquals(1.15, SpellProgression.dashVelocity(1), 0.0001);
    assertEquals(1.40, SpellProgression.dashVelocity(2), 0.0001);
    assertEquals(1.65, SpellProgression.dashVelocity(3), 0.0001);

    assertEquals(15, SpellProgression.hasteSeconds(1));
    assertEquals(25, SpellProgression.hasteSeconds(2));
    assertEquals(35, SpellProgression.hasteSeconds(3));
    assertEquals(1, SpellProgression.hasteAmplifier(1));
    assertEquals(3, SpellProgression.hasteAmplifier(3));

    assertEquals(12, SpellProgression.prospectRadius(1));
    assertEquals(16, SpellProgression.prospectRadius(2));
    assertEquals(20, SpellProgression.prospectRadius(3));
    assertEquals("Locked", SpellProgression.rankName(0));
    assertEquals("Level 2", SpellProgression.rankName(2));
  }

  @Test
  void activatorWordsAreFilteredAndCycled() {
    List<WordEntry> words =
        List.of(
            word("p1", "prospect"),
            word("d1", "dash"),
            word("p2", "prospect"),
            word("h1", "haste"));
    List<WordEntry> prospects = SpellProgression.activators(words, "prospect");
    assertEquals(List.of("p1", "p2"), prospects.stream().map(WordEntry::id).toList());
    assertEquals("p1", SpellProgression.firstActivator(words, "prospect").id());
    assertEquals("p1", SpellProgression.firstActivator(words, "prospect", 0L).id());
    assertEquals("p2", SpellProgression.firstActivator(words, "prospect", 1L).id());
    assertEquals("p1", SpellProgression.firstActivator(words, "prospect", 2L).id());
    assertEquals("p2", SpellProgression.nextActivator(words, "prospect", "p1").id());
    assertEquals("p1", SpellProgression.nextActivator(words, "prospect", "p2").id());
    assertEquals("p1", SpellProgression.nextActivator(words, "prospect", "unknown").id());
    assertNull(SpellProgression.firstActivator(words, "missing"));
    assertNull(SpellProgression.nextActivator(List.of(), "prospect", "p1"));
  }

  @Test
  void trialWordSurvivesDayRolloverAndUsesOnlySeenActivators() {
    WordEntry p1 = word("p1", "prospect");
    WordEntry p2 = word("p2", "prospect");
    WordEntry h1 = word("h1", "haste");
    com.freestyle.mod.learning.core.TrackState state =
        new com.freestyle.mod.learning.core.TrackState();
    state.stat("p2").correct = 1;
    List<WordEntry> seen = SpellProgression.seenActivators(List.of(p1, p2, h1), "prospect", state);
    assertEquals(List.of("p2"), seen.stream().map(WordEntry::id).toList());
    state.day = 100L;
    state.wordId = "p2";
    SpellProgression.keepTrialWord(state, List.of(p1, p2, h1), "prospect", 101L);
    assertEquals(101L, state.day);
    assertEquals("p2", state.wordId, "active activator stays pinned after midnight");
    assertEquals("p2", SpellProgression.trialActivatorId(seen, "other"));
  }
}
