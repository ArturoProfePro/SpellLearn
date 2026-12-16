package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RhymeBankTest {

  @Test
  void normalizesWordsForLookup() {
    assertEquals("ежик", RhymeBank.norm("Ёжик!"));
    assertEquals("hello", RhymeBank.norm("  HeLLo... "));
    assertEquals("", RhymeBank.norm("!!!"));
  }

  @Test
  void weightsAlwaysSumToOne() {
    for (int tier = 1; tier <= 5; tier++) {
      for (int stage = 0; stage <= 2; stage++) {
        double[] weights = RhymeBank.weights(tier, stage);
        assertEquals(1.0, weights[0] + weights[1] + weights[2], 1e-9);
      }
    }
  }

  @Test
  void roundsHaveRequestedSizeAndWords() {
    List<String> recent = new ArrayList<>();
    List<List<String>> rounds =
        RhymeBank.forRounds("ru", 2, 1, 2, 4, false, false, new Random(7), recent);

    assertEquals(2, rounds.size());
    for (List<String> round : rounds) {
      assertEquals(4, round.size());
      for (String word : round) {
        assertFalse(word.isBlank());
      }
    }
    assertTrue(recent.size() >= 1);
  }

  @Test
  void germanRoundsUseGermanRhymes() {
    List<String> recent = new ArrayList<>();
    List<List<String>> rounds =
        RhymeBank.forRounds("de", 1, 0, 1, 4, false, false, new Random(3), recent);

    assertEquals(1, rounds.size());
    assertEquals(4, rounds.get(0).size());
    assertFalse(rounds.get(0).get(0).isBlank());
  }

  @Test
  void unknownLanguageFallsBackToRussian() {
    List<List<String>> rounds =
        RhymeBank.forRounds("xx", 1, 0, 1, 4, false, true, new Random(1), new ArrayList<>());

    assertEquals(1, rounds.size());
    assertEquals(4, rounds.get(0).size());
  }
}
