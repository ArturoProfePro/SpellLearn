package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.core.SpellProgression;
import com.freestyle.mod.learning.core.TrackState;
import com.freestyle.mod.learning.core.WordDifficulty;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SpellProgressionTest {
  private static WordEntry word(String id, String spell) {
    return new WordEntry(id, id, "prompt", "example", spell);
  }

  private static WordEntry word(String id, String text, String spell) {
    return new WordEntry(id, text, "prompt", "example", spell);
  }

  @Test
  void requirementsGrowByRankAndUnlockedSpellCount() {
    assertEquals(2, SpellProgression.progressRequired(0, 1));
    assertEquals(2, SpellProgression.progressRequired(0, 2));
    assertEquals(2, SpellProgression.progressRequired(0, 3));
    assertEquals(3, SpellProgression.progressRequired(0, 4));
    assertEquals(5, SpellProgression.progressRequired(0, 11));
    assertEquals(4, SpellProgression.progressRequired(1, 1));
    assertEquals(4, SpellProgression.progressRequired(1, 6));
    assertEquals(6, SpellProgression.progressRequired(2, 1));
    assertEquals(6, SpellProgression.progressRequired(2, 12));
    assertEquals(2, SpellProgression.trialRequired(1));
    assertEquals(3, SpellProgression.trialRequired(2));
    assertEquals(4, SpellProgression.trialRequired(3));
    assertEquals(1, SpellProgression.nextTargetLevel(0));
    assertEquals(2, SpellProgression.nextTargetLevel(1));
    assertEquals(3, SpellProgression.nextTargetLevel(2));
    assertEquals(3, SpellProgression.nextTargetLevel(3));
    assertEquals(13, SpellProgression.SPELL_IDS.size());
  }

  @Test
  void testStartsOnlyWhenProgressEnoughAndNotMaxed() {
    assertFalse(SpellProgression.canStartTest(0, 1, 1));
    assertTrue(SpellProgression.canStartTest(0, 1, 2));
    assertTrue(SpellProgression.canStartTest(0, 2, 2));
    assertFalse(SpellProgression.canStartTest(0, 4, 2));
    assertTrue(SpellProgression.canStartTest(0, 4, 3));
    assertFalse(SpellProgression.canStartTest(1, 1, 3));
    assertTrue(SpellProgression.canStartTest(1, 1, 4));
    assertFalse(SpellProgression.canStartTest(2, 3, 5));
    assertTrue(SpellProgression.canStartTest(2, 3, 6));
    assertFalse(SpellProgression.canStartTest(3, 3, 100));
  }

  @Test
  void wordDifficultyUsesLengthAndPhraseLength() {
    assertEquals(WordDifficulty.EASY, WordDifficulty.of(word("e", "run", "dash")));
    assertEquals(WordDifficulty.MEDIUM, WordDifficulty.of(word("m", "separate", "dash")));
    assertEquals(WordDifficulty.HARD, WordDifficulty.of(word("h", "environment", "prospect")));
    assertEquals(WordDifficulty.MEDIUM, WordDifficulty.of(word("de", "die Zeit", "haste")));
    assertEquals(WordDifficulty.HARD, WordDifficulty.of(word("de3", "in die Schule", "dash")));
    assertEquals(WordDifficulty.EASY, WordDifficulty.targetForSpell("dash"));
    assertEquals(WordDifficulty.MEDIUM, WordDifficulty.targetForSpell("haste"));
    assertEquals(WordDifficulty.HARD, WordDifficulty.targetForSpell("prospect"));
  }

  @Test
  void voiceBindingsUseOneWordPerSpellAndPreferMistakesWithDifficultySlots() {
    LearningPack pack =
        new LearningPack(
            "en",
            "English",
            "en",
            List.of(
                word("d1", "run", "dash"),
                word("d2", "sprint", "dash"),
                word("d3", "accelerate", "dash"),
                word("h1", "fast", "haste"),
                word("h2", "quickly", "haste"),
                word("h3", "momentum", "haste"),
                word("p1", "find", "prospect"),
                word("p2", "discover", "prospect"),
                word("p3", "exploration", "prospect")));
    TrackState state = new TrackState();
    state.words.put("d1", new com.freestyle.mod.learning.core.WordStat());
    state.words.get("d1").wrong = 1;
    state.words.put("h2", new com.freestyle.mod.learning.core.WordStat());
    state.words.get("h2").wrong = 1;
    state.words.put("h3", new com.freestyle.mod.learning.core.WordStat());
    state.words.get("h3").wrong = 2;
    state.words.put("p2", new com.freestyle.mod.learning.core.WordStat());
    state.words.get("p2").wrong = 1;
    state.words.put("p3", new com.freestyle.mod.learning.core.WordStat());
    state.words.get("p3").wrong = 1;

    Map<String, String> first = SpellProgression.chooseBindings(pack, state, Map.of(), 42L);
    assertEquals(3, first.size());
    assertEquals("d1", first.get("dash"));
    assertEquals("h3", first.get("haste"), "medium slot + more mistakes wins over easy mistake");
    assertEquals("p3", first.get("prospect"), "hard slot wins over medium mistake");
    assertEquals(3, Set.copyOf(first.values()).size());

    Map<String, String> second = SpellProgression.chooseBindings(pack, state, first, 43L);
    assertNotEquals(first.get("dash"), second.get("dash"), "bindings rotate after a test");
    assertNotEquals(first.get("haste"), second.get("haste"));
    assertNotEquals(first.get("prospect"), second.get("prospect"));
    assertEquals("dash", SpellProgression.boundSpellForWord(second, second.get("dash")));
    assertEquals("haste", SpellProgression.boundSpellForWord(second, second.get("haste")));
    assertEquals("prospect", SpellProgression.boundSpellForWord(second, second.get("prospect")));
    assertEquals("", SpellProgression.boundSpellForWord(second, "unknown"));
  }

  @Test
  void bindingsFallBackToWeakestWordsWhenThereAreNoMistakesYet() {
    LearningPack pack =
        new LearningPack(
            "en",
            "English",
            "en",
            List.of(
                word("d1", "run", "dash"),
                word("d2", "sprint", "dash"),
                word("h1", "quickly", "haste"),
                word("h3", "momentum", "haste"),
                word("p1", "find", "prospect"),
                word("p3", "exploration", "prospect")));
    TrackState state = new TrackState();
    Map<String, String> bindings = SpellProgression.chooseBindings(pack, state, Map.of(), 7L);
    assertEquals(WordDifficulty.EASY, WordDifficulty.of(pack.word(bindings.get("dash"))));
    assertEquals(WordDifficulty.MEDIUM, WordDifficulty.of(pack.word(bindings.get("haste"))));
    assertEquals(WordDifficulty.HARD, WordDifficulty.of(pack.word(bindings.get("prospect"))));
    assertEquals(3, Set.copyOf(bindings.values()).size());
  }

  @Test
  void levelsAndWordDifficultyScaleEffectsAndReduceCooldown() {
    assertEquals(7_000, SpellProgression.cooldownMs(7_000, 0));
    assertEquals(7_000, SpellProgression.cooldownMs(7_000, 1));
    assertEquals(6_000, SpellProgression.cooldownMs(7_000, 2));
    assertEquals(5_000, SpellProgression.cooldownMs(7_000, 3));
    assertEquals(3_000, SpellProgression.cooldownMs(1_000, 9));

    assertEquals(1.15, SpellProgression.dashVelocity(1), 0.0001);
    assertEquals(1.40, SpellProgression.dashVelocity(2), 0.0001);
    assertEquals(1.65, SpellProgression.dashVelocity(3), 0.0001);
    assertEquals(1.21, SpellProgression.dashVelocity(1, WordDifficulty.MEDIUM), 0.0001);
    assertEquals(1.27, SpellProgression.dashVelocity(1, WordDifficulty.HARD), 0.0001);

    assertEquals(15, SpellProgression.hasteSeconds(1));
    assertEquals(25, SpellProgression.hasteSeconds(2));
    assertEquals(35, SpellProgression.hasteSeconds(3));
    assertEquals(18, SpellProgression.hasteSeconds(1, WordDifficulty.MEDIUM));
    assertEquals(21, SpellProgression.hasteSeconds(1, WordDifficulty.HARD));
    assertEquals(1, SpellProgression.hasteAmplifier(1));
    assertEquals(3, SpellProgression.hasteAmplifier(3));

    assertEquals(12, SpellProgression.prospectRadius(1));
    assertEquals(16, SpellProgression.prospectRadius(2));
    assertEquals(20, SpellProgression.prospectRadius(3));
    assertEquals(14, SpellProgression.prospectRadius(1, WordDifficulty.MEDIUM));
    assertEquals(16, SpellProgression.prospectRadius(1, WordDifficulty.HARD));
    assertEquals("Locked", SpellProgression.rankName(0));
    assertEquals("Level 2", SpellProgression.rankName(2));
  }

  @Test
  void newSkillsScaleWithRankAndWordDifficulty() {
    assertEquals(5, SpellProgression.healAmount(1, WordDifficulty.EASY));
    assertEquals(11, SpellProgression.healAmount(3, WordDifficulty.HARD));
    assertEquals(4, SpellProgression.shieldAmount(1, WordDifficulty.EASY));
    assertEquals(16, SpellProgression.shieldAmount(3, WordDifficulty.HARD));
    assertEquals(1, SpellProgression.fireballCount(1));
    assertEquals(3, SpellProgression.fireballCount(3));
    assertEquals(4 + 1 + 0, SpellProgression.frostRadius(1, WordDifficulty.EASY));
    assertEquals(60 + 30, SpellProgression.frostTicks(1, WordDifficulty.EASY));
    assertEquals(0.72 + 0.14, SpellProgression.leapVelocity(1, WordDifficulty.EASY), 0.0001);
    assertEquals(16, SpellProgression.lightningRange(1));
    assertEquals(6.0F, SpellProgression.lightningDamage(1, WordDifficulty.EASY), 0.0001F);
    assertEquals(10 + 5, SpellProgression.veilSeconds(1, WordDifficulty.EASY));
    assertEquals(60 + 30, SpellProgression.lumenSeconds(1, WordDifficulty.EASY));
    assertEquals(1, SpellProgression.strengthAmplifier(1));
    assertEquals(3, SpellProgression.strengthAmplifier(3));
    assertEquals(20 + 10, SpellProgression.tideSeconds(1, WordDifficulty.EASY));
    assertEquals(10 + 5, SpellProgression.tideGraceSeconds(1, WordDifficulty.EASY));
    for (String spell : SpellProgression.SPELL_IDS) {
      assertTrue(WordDifficulty.targetForSpell(spell) >= WordDifficulty.EASY);
      assertTrue(WordDifficulty.targetForSpell(spell) <= WordDifficulty.HARD);
    }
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
    TrackState state = new TrackState();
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
