package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class BeatInfoTest {

  @Test
  void timingHelpersUseBpmAndFirstBeat() {
    BeatInfo beat = new BeatInfo("test", "Test", "test.ogg", 120.0, 0.25, 4, 4, 1, Double.NaN);

    assertEquals(0.5, beat.beatLength(), 1e-9);
    assertEquals(2.0, beat.barLength(), 1e-9);
    assertEquals(1.75, beat.beatTime(3), 1e-9);
    assertEquals(3.0, beat.beatAt(1.75), 1e-9);
    assertEquals(4.25, beat.lineStart(0), 1e-9);
    assertEquals(4.0, beat.trackShift(0), 1e-9);
  }

  @Test
  void explicitStartOverridesComputedLineStart() {
    BeatInfo beat = new BeatInfo("test", "Test", "test.ogg", 120.0, 0.25, 4, 4, 1, 7.5);

    assertEquals(7.5, beat.lineStart(0), 1e-9);
    assertEquals(7.25, beat.trackShift(0), 1e-9);
  }

  @Test
  void loadsBeatsFromAssets() {
    assertTrue(BeatInfo.all().size() > 2);
    assertTrue(BeatInfo.hasTier(1));
    assertNotNull(BeatInfo.find("01"));
    assertNull(BeatInfo.find("missing"));
  }

  @Test
  void tierSelectionFallsBackWhenNoBeatExists() {
    BeatInfo beat = BeatInfo.forTier(1, null, new Random(1));
    assertEquals(1, beat.tier());

    assertEquals("m140", BeatInfo.forTier(99, null, new Random(1)).id());
  }
}
