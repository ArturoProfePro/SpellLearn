package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

final class IeltsBossExamTest {

  @Test
  void enderDragonTriggersFullFourSkillExamInOfficialOrder() {
    assertTrue(IeltsBossExam.isFullExamBoss("minecraft:ender_dragon"));
    assertTrue(IeltsBossExam.isBossExam("ender_dragon", 5));
    List<IeltsSkill> stages = IeltsBossExam.stagesFor("minecraft:ender_dragon", 5, new Random(1L));
    assertEquals(
        List.of(IeltsSkill.LISTENING, IeltsSkill.READING, IeltsSkill.WRITING, IeltsSkill.SPEAKING),
        stages);
    assertEquals(70, IeltsBossExam.targetOverallScore("minecraft:ender_dragon", 5));
    assertEquals(250, IeltsBossExam.xpReward(true));
  }

  @Test
  void regularBossesTriggerTwoStageMiniExamAndNonBossesDoNot() {
    for (String boss :
        List.of(
            "minecraft:wither",
            "minecraft:warden",
            "minecraft:elder_guardian",
            "minecraft:ravager")) {
      assertFalse(IeltsBossExam.isFullExamBoss(boss));
      assertTrue(IeltsBossExam.isBossExam(boss, 5));
      List<IeltsSkill> stages = IeltsBossExam.stagesFor(boss, 5, new Random(7L));
      assertEquals(2, stages.size());
      assertTrue(stages.get(0) == IeltsSkill.READING || stages.get(0) == IeltsSkill.LISTENING);
      assertTrue(stages.get(1) == IeltsSkill.WRITING || stages.get(1) == IeltsSkill.SPEAKING);
      assertEquals(65, IeltsBossExam.targetOverallScore(boss, 5));
    }
    assertEquals(100, IeltsBossExam.xpReward(false));

    assertFalse(IeltsBossExam.isBossExam("minecraft:creeper", 3));
    assertFalse(IeltsBossExam.isBossExam("minecraft:blaze", 4));
    assertTrue(IeltsBossExam.stagesFor("minecraft:blaze", 4, new Random(1L)).isEmpty());
  }

  @Test
  void computesOverallBandAndFormatsBreakdownAcrossStages() {
    Map<IeltsSkill, Integer> mini = new EnumMap<>(IeltsSkill.class);
    mini.put(IeltsSkill.READING, 70);
    mini.put(IeltsSkill.WRITING, 60);
    assertEquals(65, IeltsBossExam.overallBand(mini));
    assertEquals(
        "Reading 7.0 | Writing 6.0",
        IeltsBossExam.formatBreakdown(List.of(IeltsSkill.READING, IeltsSkill.WRITING), mini));

    Map<IeltsSkill, Integer> full = new EnumMap<>(IeltsSkill.class);
    full.put(IeltsSkill.LISTENING, 75);
    full.put(IeltsSkill.READING, 75);
    full.put(IeltsSkill.WRITING, 65);
    full.put(IeltsSkill.SPEAKING, 65);
    assertEquals(70, IeltsBossExam.overallBand(full));
  }
}
