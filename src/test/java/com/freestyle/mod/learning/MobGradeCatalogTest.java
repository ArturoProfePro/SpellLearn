package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.api.DefaultMobGrades;
import com.freestyle.mod.learning.api.MobGrade;
import com.freestyle.mod.learning.api.MobGradeCatalog;
import com.freestyle.mod.learning.api.MobRole;
import com.freestyle.mod.learning.api.ThreatGrade;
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
}
