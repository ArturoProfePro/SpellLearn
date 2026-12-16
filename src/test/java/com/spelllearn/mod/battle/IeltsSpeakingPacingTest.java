package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class IeltsSpeakingPacingTest {
  @Test
  void tierTargetsMatchRealIeltsSpeakingWindows() {
    IeltsSpeakingPacing.Target p1 = IeltsSpeakingPacing.forTier(1);
    IeltsSpeakingPacing.Target p2 = IeltsSpeakingPacing.forTier(3);
    IeltsSpeakingPacing.Target p3 = IeltsSpeakingPacing.forTier(4);

    assertEquals(15, p1.minSec());
    assertEquals(30, p1.maxSec());
    assertTrue(p1.hardMaxSec() > p1.maxSec());

    assertEquals(75, p2.minSec());
    assertEquals(120, p2.maxSec());
    assertTrue(p2.hardMaxSec() > p2.maxSec());

    assertEquals(35, p3.minSec());
    assertEquals(60, p3.maxSec());
    assertTrue(p3.hardMaxSec() > p3.maxSec());

    // Clamping out-of-range tiers never throws
    assertEquals(p1, IeltsSpeakingPacing.forTier(-3));
    assertEquals(5, IeltsSpeakingPacing.forTier(99).tier());
  }

  @Test
  void zonesAndBarMarkersSeparateTooShortSweetSpotAndTooLong() {
    IeltsSpeakingPacing.Target p1 = IeltsSpeakingPacing.forTier(1);

    assertEquals(IeltsSpeakingPacing.Zone.TOO_SHORT, IeltsSpeakingPacing.zoneOf(p1, 0.0));
    assertEquals(IeltsSpeakingPacing.Zone.TOO_SHORT, IeltsSpeakingPacing.zoneOf(p1, 14.9));
    assertEquals(IeltsSpeakingPacing.Zone.SWEET_SPOT, IeltsSpeakingPacing.zoneOf(p1, 15.0));
    assertEquals(IeltsSpeakingPacing.Zone.SWEET_SPOT, IeltsSpeakingPacing.zoneOf(p1, 30.0));
    assertEquals(IeltsSpeakingPacing.Zone.TOO_LONG, IeltsSpeakingPacing.zoneOf(p1, 30.1));

    double minF = IeltsSpeakingPacing.minMarkerFraction(p1);
    double maxF = IeltsSpeakingPacing.maxMarkerFraction(p1);
    assertTrue(minF > 0.0 && minF < maxF && maxF < 1.0);
    assertEquals(0.80, maxF, 0.01);
    assertEquals(1.0, IeltsSpeakingPacing.barFraction(p1, 999.0), 1e-6);
    assertEquals(0.0, IeltsSpeakingPacing.barFraction(p1, -5.0), 1e-6);
  }

  @Test
  void liveHintShowsFinishKeyAndZoneSpecificCoaching() {
    IeltsSpeakingPacing.Target p2 = IeltsSpeakingPacing.forTier(3);

    String shortHint = IeltsSpeakingPacing.liveHint(p2, 20.0, "Enter");
    assertTrue(shortHint.contains("TOO SHORT"));

    String sweetHint = IeltsSpeakingPacing.liveHint(p2, 90.0, "Enter");
    assertTrue(sweetHint.contains("SWEET SPOT"));
    assertTrue(sweetHint.contains("[Enter]"));

    String overHint = IeltsSpeakingPacing.liveHint(p2, 130.0, "Space");
    assertTrue(overHint.contains("TOO LONG"));
    assertTrue(overHint.contains("[Space]"));
  }

  @Test
  void summarizeAggregatesMultiTurnDurationsAndProducesAccurateFeedback() {
    IeltsSpeakingPacing.TimingSummary empty = IeltsSpeakingPacing.summarize(1, List.of());
    assertEquals(0, empty.turns());
    assertEquals(IeltsSpeakingPacing.Zone.TOO_SHORT, empty.zone());

    IeltsSpeakingPacing.TimingSummary tooShort =
        IeltsSpeakingPacing.summarize(1, List.of(8.0, 10.0));
    assertEquals(IeltsSpeakingPacing.Zone.TOO_SHORT, tooShort.zone());
    assertEquals(9.0, tooShort.avgSec(), 1e-6);
    assertTrue(tooShort.badge().contains("TOO SHORT"));

    IeltsSpeakingPacing.TimingSummary sweet = IeltsSpeakingPacing.summarize(3, List.of(95.0));
    assertEquals(IeltsSpeakingPacing.Zone.SWEET_SPOT, sweet.zone());
    assertTrue(sweet.badge().contains("PERFECT PACE"));
    assertTrue(sweet.compactLabel().contains("1:35"));

    IeltsSpeakingPacing.TimingSummary tooLong =
        IeltsSpeakingPacing.summarize(4, List.of(75.0, 85.0));
    assertEquals(IeltsSpeakingPacing.Zone.TOO_LONG, tooLong.zone());
    assertEquals(80.0, tooLong.avgSec(), 1e-6);
    assertTrue(tooLong.badge().contains("TOO LONG"));
    assertTrue(tooLong.compactLabel().contains("/turn"));
  }
}
