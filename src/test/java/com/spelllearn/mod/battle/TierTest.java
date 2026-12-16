package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TierTest {

  @Test
  void levelIsClampedToFiveTiers() {
    assertEquals(Tier.ONE, Tier.of(0));
    assertEquals(Tier.ONE, Tier.of(1));
    assertEquals(Tier.THREE, Tier.of(3));
    assertEquals(Tier.FIVE, Tier.of(5));
    assertEquals(Tier.FIVE, Tier.of(99));
  }

  @Test
  void knownMobsGetExplicitTiers() {
    assertEquals(Tier.ONE, Tier.forMob(new ResourceLocation("minecraft:sheep"), false));
    assertEquals(Tier.TWO, Tier.forMob(new ResourceLocation("minecraft:zombie"), true));
    assertEquals(Tier.FIVE, Tier.forMob(new ResourceLocation("minecraft:warden"), true));
  }

  @Test
  void unknownMobsFallBackByHostility() {
    assertEquals(Tier.ONE, Tier.forMob(new ResourceLocation("example:calm_mob"), false));
    assertEquals(Tier.TWO, Tier.forMob(new ResourceLocation("example:angry_mob"), true));
  }
}
