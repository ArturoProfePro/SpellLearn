package com.freestyle.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class IeltsBankTest {

  @Test
  void allFiveTiersLoadValidPromptsMatchingTierShape() {
    Set<String> allTargets = new HashSet<>();
    for (int t = 1; t <= 5; t++) {
      List<IeltsBank.Prompt> prompts = IeltsBank.forTier(t);
      assertTrue(prompts.size() >= 5, "Expected >=5 prompts for tier " + t);
      int expectedRounds = Tier.of(t).rounds;
      int expectedTargets = t == 1 ? 4 : 6;
      for (IeltsBank.Prompt p : prompts) {
        assertEquals(expectedRounds, p.rounds().size(), "Prompt " + p.id());
        assertFalse(p.examiner().isBlank(), "Missing examiner for " + p.id());
        assertFalse(p.passLine().isBlank(), "Missing passLine for " + p.id());
        assertFalse(p.failLine().isBlank(), "Missing failLine for " + p.id());
        for (IeltsBank.RoundPrompt rp : p.rounds()) {
          assertEquals(4, rp.lines().size(), "Expected 4 bubble lines in " + p.id());
          for (String line : rp.lines()) {
            assertFalse(line.isBlank());
            assertTrue(line.length() <= 48, "Line too long (" + line.length() + "): " + line);
          }
          assertEquals(expectedTargets, rp.targets().size(), "Target count in " + p.id());
          for (String w : rp.targets()) {
            assertTrue(w.matches("^[a-z]+$"), "Invalid target word: " + w);
            allTargets.add(w);
          }
        }
      }
    }

    for (String keyWord :
        List.of(
            "cope", "squalor", "sought", "deduct", "settle", "clutter", "strife", "slum", "doubt",
            "expire")) {
      assertTrue(allTargets.contains(keyWord), "Missing Artur battle word: " + keyWord);
    }
  }

  @Test
  void bandHelpersSnapAndFormatProperly() {
    assertEquals(55, IeltsBank.targetScore(1));
    assertEquals(60, IeltsBank.targetScore(2));
    assertEquals(65, IeltsBank.targetScore(3));
    assertEquals(70, IeltsBank.targetScore(4));
    assertEquals(75, IeltsBank.targetScore(5));

    assertEquals(55, IeltsBank.roundToHalfBandScore(57));
    assertEquals(60, IeltsBank.roundToHalfBandScore(58));
    assertEquals(90, IeltsBank.roundToHalfBandScore(99));
    assertEquals(0, IeltsBank.roundToHalfBandScore(-5));
    assertEquals("6.5", IeltsBank.formatBand(65));
  }

  @Test
  void pickAvoidsImmediateRepeats() {
    List<String> recent = new ArrayList<>();
    Random rng = new Random(42L);
    IeltsBank.Prompt first = IeltsBank.pick(1, rng, recent);
    IeltsBank.Prompt second = IeltsBank.pick(1, rng, recent);
    assertNotEquals(first.id(), second.id());
  }
}
