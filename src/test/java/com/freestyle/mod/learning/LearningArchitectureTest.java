package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.api.DefaultMobGrades;
import com.freestyle.mod.learning.api.Evaluation;
import com.freestyle.mod.learning.api.Exercise;
import com.freestyle.mod.learning.api.ExerciseFamily;
import com.freestyle.mod.learning.api.ExerciseType;
import com.freestyle.mod.learning.api.ExerciseTypeRegistry;
import com.freestyle.mod.learning.api.MobGrade;
import com.freestyle.mod.learning.api.MobRole;
import com.freestyle.mod.learning.api.SpellCatalog;
import com.freestyle.mod.learning.api.ThreatGrade;
import com.freestyle.mod.learning.core.InMemoryLearningStore;
import com.freestyle.mod.learning.core.LearningProfile;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LearningArchitectureTest {
  @Test
  void exerciseTypeRegistryEnforcesIdsAndDelegatesEvaluation() {
    ExerciseType<String, String> type =
        new ExerciseType<>() {
          @Override
          public String id() {
            return "test:exact";
          }

          @Override
          public ExerciseFamily family() {
            return ExerciseFamily.OBJECTIVE;
          }

          @Override
          public Class<String> payloadType() {
            return String.class;
          }

          @Override
          public Class<String> answerType() {
            return String.class;
          }

          @Override
          public Evaluation evaluate(Exercise<String, String> exercise, String answer) {
            return answer.equalsIgnoreCase(exercise.answerKey())
                ? Evaluation.passed("ok")
                : Evaluation.failed("wrong");
          }
        };

    ExerciseTypeRegistry registry = new ExerciseTypeRegistry();
    registry.register(type);
    assertEquals(1, registry.size());
    assertNotNull(registry.get("test:exact"));
    assertThrows(IllegalArgumentException.class, () -> registry.register(type));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            registry.register(
                new ExerciseType<String, String>() {
                  @Override
                  public String id() {
                    return " ";
                  }

                  @Override
                  public ExerciseFamily family() {
                    return ExerciseFamily.OBJECTIVE;
                  }

                  @Override
                  public Class<String> payloadType() {
                    return String.class;
                  }

                  @Override
                  public Class<String> answerType() {
                    return String.class;
                  }

                  @Override
                  public Evaluation evaluate(Exercise<String, String> exercise, String answer) {
                    return Evaluation.failed("");
                  }
                }));

    Exercise<String, String> exercise =
        new Exercise<>("e1", "test:exact", "prompt", "payload", "expected", 1);
    assertTrue(type.evaluate(exercise, "EXPECTED").correct());
    assertFalse(type.evaluate(exercise, "nope").correct());
  }

  @Test
  void spellCatalogIsStableAndUnique() {
    SpellCatalog catalog = new SpellCatalog();
    assertEquals("Word Dash", catalog.displayName("dash"));
    assertEquals(7_000, catalog.cooldownMs("dash"));
    assertTrue(catalog.contains("haste"));
    assertTrue(catalog.contains("prospect"));
    for (String spell : com.freestyle.mod.learning.core.SpellProgression.SPELL_IDS) {
      assertTrue(catalog.contains(spell), spell);
      assertFalse(catalog.displayName(spell).isBlank());
    }
    assertEquals(13, com.freestyle.mod.learning.core.SpellProgression.SPELL_IDS.size());
    assertFalse(catalog.contains("unknown"));
    assertEquals("Spell", catalog.displayName("unknown"));
  }

  @Test
  void mobGradesSeparateImportanceFromRawPower() {
    DefaultMobGrades grades = new DefaultMobGrades();

    MobGrade blaze = grades.grade("blaze");
    assertEquals(MobRole.KEY_PROGRESSION, blaze.role());
    assertEquals(ThreatGrade.B, blaze.threat());
    assertTrue(blaze.isKeyProgression());
    assertFalse(blaze.boss());

    MobGrade dragon = grades.grade("minecraft:ender_dragon");
    assertEquals(MobRole.KEY_PROGRESSION, dragon.role());
    assertEquals(ThreatGrade.S, dragon.threat());
    assertTrue(dragon.boss());

    for (String boss : new String[] {"warden", "wither", "elder_guardian"}) {
      MobGrade grade = grades.grade(boss);
      assertTrue(grade.boss(), boss);
      assertTrue(grade.threat() == ThreatGrade.S || grade.threat() == ThreatGrade.A, boss);
    }

    MobGrade golem = grades.grade("iron_golem");
    assertEquals(MobRole.STRONG, golem.role());
    assertEquals(ThreatGrade.A, golem.threat());

    MobGrade chicken = grades.grade("chicken");
    assertEquals(MobRole.AMBIENT, chicken.role());
    assertEquals(ThreatGrade.D, chicken.threat());
  }

  @Test
  void inMemoryStoreKeepsPlayersIsolated() {
    InMemoryLearningStore store = new InMemoryLearningStore();
    UUID a = UUID.fromString("00000000-0000-0000-0000-000000000001");
    UUID b = UUID.fromString("00000000-0000-0000-0000-000000000002");
    LearningProfile pa = store.load(a);
    LearningProfile pb = store.load(b);
    pa.track("en").charges = 5;
    pb.track("de").charges = 1;
    store.save(a, pa);
    store.save(b, pb);

    assertEquals(2, store.size());
    assertEquals(5, store.load(a).track("en").charges);
    assertEquals(1, store.load(b).track("de").charges);
    assertFalse(store.load(a).tracks.containsKey("de"));
  }
}
