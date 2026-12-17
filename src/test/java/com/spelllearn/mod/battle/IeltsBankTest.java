package com.spelllearn.mod.battle;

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
    Set<String> allIds = new HashSet<>();
    for (int t = 1; t <= 5; t++) {
      List<IeltsBank.Prompt> prompts = IeltsBank.forTier(t);
      assertTrue(prompts.size() >= 10, "Expected >=10 prompts for tier " + t);
      int expectedRounds = Tier.of(t).rounds;
      int expectedTargets = t == 1 ? 4 : 6;
      for (IeltsBank.Prompt p : prompts) {
        assertTrue(allIds.add(p.id()), "Duplicate IELTS prompt id: " + p.id());
        assertEquals(t, p.tier(), "Wrong tier for " + p.id());
        assertFalse(p.topic().isBlank(), "Missing topic for " + p.id());
        assertFalse(p.intro().isBlank(), "Missing intro for " + p.id());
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
  void expandedSpeakingBankIncludesAllIeltsLiz2026Tiers() {
    int prompts = 0;
    int rounds = 0;
    int lizPrompts = 0;
    for (int t = 1; t <= 5; t++) {
      List<IeltsBank.Prompt> tier = IeltsBank.forTier(t);
      prompts += tier.size();
      for (IeltsBank.Prompt p : tier) {
        rounds += p.rounds().size();
        if (p.id().startsWith("liz_")) {
          lizPrompts++;
        }
      }
    }
    assertTrue(prompts >= 586, "Expected expanded speaking bank, got " + prompts);
    assertTrue(rounds >= 984, "Expected expanded speaking rounds, got " + rounds);
    assertTrue(lizPrompts >= 386, "Expected all IELTS Liz 2026 prompts, got " + lizPrompts);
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

  @Test
  void pickRotatesThroughAtLeastEightDifferentPrompts() {
    List<String> recent = new ArrayList<>();
    Random rng = new Random(7L);
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < 8; i++) {
      IeltsBank.Prompt p = IeltsBank.pick(1, rng, recent);
      assertTrue(seen.add(p.id()), "Repeated too early: " + p.id());
    }
    assertEquals(8, seen.size());
  }

  @Test
  void planPreferredIdsFallBackWhenAllAreRecent() {
    List<IeltsBank.Prompt> pool = IeltsBank.forTier(1);
    List<String> preferred = new ArrayList<>();
    for (int i = 0; i < 4 && i < pool.size(); i++) {
      preferred.add(pool.get(i).id());
    }
    List<String> recent = new ArrayList<>(preferred);
    IeltsBank.Prompt picked = IeltsBank.pickForPlan(1, preferred, new Random(3L), recent);
    assertFalse(preferred.contains(picked.id()), "Preferred prompt should be skipped when recent");
  }

  @Test
  void planIsSoftPreferenceAndStillUsesOtherPrompts() {
    List<IeltsBank.Prompt> pool = IeltsBank.forTier(2);
    List<String> preferred = new ArrayList<>();
    preferred.add(pool.get(0).id());
    preferred.add(pool.get(1).id());

    Set<String> seen = new HashSet<>();
    Random rng = new Random(42L);
    for (int i = 0; i < 40; i++) {
      seen.add(IeltsBank.pickForPlan(2, preferred, rng, new ArrayList<>()).id());
    }

    assertTrue(seen.stream().anyMatch(preferred::contains), "Plan prompts were never used");
    assertTrue(
        seen.stream().anyMatch(id -> !preferred.contains(id)), "Non-plan prompts were never used");
  }

  @Test
  void everyDailyPlanSpeakingPromptExists() {
    for (IeltsDailyPlan.DayPlan day : IeltsDailyPlan.all()) {
      assertFalse(day.speakingIds().isEmpty(), "No speaking prompts on " + day.isoDate());
      for (String id : day.speakingIds()) {
        assertTrue(IeltsBank.hasPromptId(id), "Missing speaking prompt: " + id);
      }
    }
  }

  @Test
  void hasPromptIdRejectsUnknownAndBlankIds() {
    assertTrue(IeltsBank.hasPromptId("p1_health"));
    assertTrue(IeltsBank.hasPromptId("p3_ai_ethics"));
    assertFalse(IeltsBank.hasPromptId("p1_does_not_exist"));
    assertFalse(IeltsBank.hasPromptId(""));
    assertFalse(IeltsBank.hasPromptId(null));
  }
}
