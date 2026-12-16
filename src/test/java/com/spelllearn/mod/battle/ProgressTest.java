package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

class ProgressTest {

  @Test
  void maxWinsDependsOnTier() {
    assertEquals(5, Progress.maxWins(1, 5));
    assertEquals(3, Progress.maxWins(2, 5));
    assertEquals(3, Progress.maxWins(4, 5));
    assertEquals(1, Progress.maxWins(5, 5));
    assertEquals(2, Progress.maxWins(3, 2));
  }

  @Test
  void stageSplitsProgressionIntoThreeParts() {
    assertEquals(0, Progress.stage(0, 5));
    assertEquals(0, Progress.stage(-1, 5));
    assertEquals(1, Progress.stage(1, 5));
    assertEquals(1, Progress.stage(2, 5));
    assertEquals(2, Progress.stage(3, 5));
    assertEquals(2, Progress.stage(5, 5));
  }

  @Test
  void loadsZombieProgressFromAssets() {
    Progress.Block block = Progress.of("minecraft:zombie", "ru");

    assertNotNull(block);
    assertFalse(block.fear().isEmpty());
    assertNotNull(block.meeting(2));
    assertFalse(block.meeting(2).intro().isEmpty());
    assertFalse(block.meeting(2).verses().isEmpty());
  }

  @Test
  void loadsGermanDefaultProgressFromAssets() {
    Progress.Block block = Progress.of("default_1", "de");

    assertNotNull(block);
    assertFalse(block.fear().isEmpty());
    assertNotNull(block.meeting(2));
    assertFalse(block.meeting(2).intro().isEmpty());
  }

  @Test
  void loadsEnglishProgressFromAssets() {
    Progress.Block block = Progress.of("minecraft:zombie", "en");

    assertNotNull(block);
    assertFalse(block.fear().isEmpty());
  }
}
