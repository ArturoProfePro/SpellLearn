package com.spelllearn.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorldSetupTest {

  @Test
  void judgeModeFallsBackToRhythm() {
    assertEquals("rhythm", WorldSetup.mode(null));
    assertEquals("rhythm", WorldSetup.mode(""));
    assertEquals("fast", WorldSetup.mode("ai"));
    assertEquals("fast", WorldSetup.mode("fast"));
    assertEquals("rhythm", WorldSetup.mode("FAST"));
    assertEquals("accurate", WorldSetup.mode("accurate"));
    assertEquals("rhythm", WorldSetup.mode("accurate "));
  }

  @Test
  void aiModeOnlyForFastAndAccurate() {
    assertFalse(WorldSetup.ai("rhythm"));
    assertFalse(WorldSetup.ai(null));
    assertTrue(WorldSetup.ai("ai"));
    assertTrue(WorldSetup.ai("fast"));
    assertTrue(WorldSetup.ai("accurate"));
  }

  @Test
  void cleanAliasStripsFormattingAndCapsLength() {
    assertEquals("Sir Obsidian", WorldSetup.cleanAlias("  Sir Obsidian  "));
    assertEquals("ArturoPro", WorldSetup.cleanAlias("§6ArturoPro§r"));
    assertEquals(24, WorldSetup.cleanAlias("abcdefghijklmnopqrstuvwxyz").length());
    assertEquals("", WorldSetup.cleanAlias("   "));
  }
}
