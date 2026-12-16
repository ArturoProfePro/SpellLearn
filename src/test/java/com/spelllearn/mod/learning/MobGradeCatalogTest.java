package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.DefaultMobGrades;
import com.spelllearn.mod.learning.api.MobGrade;
import com.spelllearn.mod.learning.api.MobGradeCatalog;
import com.spelllearn.mod.learning.api.MobRole;
import com.spelllearn.mod.learning.api.ThreatGrade;
import java.util.List;
import org.junit.jupiter.api.Test;

class MobGradeCatalogTest {
  @Test
  void knownCatalogContainsKeyProgressionBossesAndStrongMobs() {
    List<MobGrade> grades = MobGradeCatalog.knownGrades(new DefaultMobGrades());
    assertEquals(10, grades.size());
    assertTrue(grades.stream().anyMatch(g -> g.mobId().endsWith("blaze")));
    assertTrue(grades.stream().anyMatch(g -> g.mobId().endsWith("ender_dragon")));
    assertTrue(grades.stream().anyMatch(g -> g.mobId().endsWith("warden")));
    assertTrue(grades.stream().anyMatch(g -> g.mobId().endsWith("iron_golem")));

    MobGrade dragon =
        grades.stream().filter(g -> g.mobId().endsWith("ender_dragon")).findFirst().orElseThrow();
    assertEquals(MobRole.KEY_PROGRESSION, dragon.role());
    assertEquals(ThreatGrade.S, dragon.threat());
  }

  @Test
  void unknownModdedMobsReceiveTierBasedGradesInsteadOfDefaultPlaceholder() {
    DefaultMobGrades grades = new DefaultMobGrades();
    MobGrade boss = grades.grade("cataclysm:ignis", 5, true);
    assertEquals(MobRole.BOSS, boss.role());
    assertEquals(ThreatGrade.S, boss.threat());
    assertTrue(boss.boss());
    assertEquals("hostile mob", boss.reasons().get(0));
    assertEquals("exam tier 5", boss.reasons().get(1));

    MobGrade passive = grades.grade("minecraft:frog", 1, false);
    assertEquals(MobRole.AMBIENT, passive.role());
    assertEquals(ThreatGrade.D, passive.threat());
    assertTrue(!passive.boss());

    MobGrade known = grades.grade("minecraft:zombie", 2, true);
    assertEquals("common hostile", known.reasons().get(0));
    assertEquals(ThreatGrade.C, known.threat());
  }
}
