package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class IeltsSkillTest {

  @Test
  void byCodeRoundTripsAndFallsBackToSpeaking() {
    for (IeltsSkill skill : IeltsSkill.values()) {
      assertEquals(skill, IeltsSkill.byCode(skill.code));
    }
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.byCode(-1));
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.byCode(99));
  }

  @Test
  void parseAcceptsAliasesAndRejectsUnknown() {
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.parse("speak"));
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.parse("S"));
    assertEquals(IeltsSkill.READING, IeltsSkill.parse("read"));
    assertEquals(IeltsSkill.READING, IeltsSkill.parse("R"));
    assertEquals(IeltsSkill.LISTENING, IeltsSkill.parse("listen"));
    assertEquals(IeltsSkill.LISTENING, IeltsSkill.parse("L"));
    assertEquals(IeltsSkill.WRITING, IeltsSkill.parse("write"));
    assertEquals(IeltsSkill.WRITING, IeltsSkill.parse("W"));
    assertEquals(IeltsSkill.READING, IeltsSkill.parse("  reading  "));

    assertNull(IeltsSkill.parse(null));
    assertNull(IeltsSkill.parse(""));
    assertNull(IeltsSkill.parse("grammar"));
  }

  @Test
  void forMobHandlesNamespacedAndBareIds() {
    assertEquals(IeltsSkill.READING, IeltsSkill.forMob("villager", "all"));
    assertEquals(IeltsSkill.LISTENING, IeltsSkill.forMob("skeleton", "all"));
    assertEquals(IeltsSkill.WRITING, IeltsSkill.forMob("creeper", "all"));
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.forMob("cow", "all"));
    assertEquals(IeltsSkill.WRITING, IeltsSkill.forMob("cow", "writing"));
    assertEquals(IeltsSkill.WRITING, IeltsSkill.forMob("creeper", "bad-lock"));
  }
}
