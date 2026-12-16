package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IeltsExamTimeoutsTest {

  @Test
  void everySkillHasAPositiveTimeout() {
    for (IeltsSkill skill : IeltsSkill.values()) {
      assertTrue(IeltsExamTimeouts.forSkill(skill) > 0L, "No timeout for " + skill);
    }
    assertEquals(IeltsExamTimeouts.SPEAKING_TICKS, IeltsExamTimeouts.forSkill(null));
  }

  @Test
  void screenTimeoutsMatchExpectedMinutes() {
    assertEquals(20L * 60L * 70L, IeltsExamTimeouts.READING_TICKS);
    assertEquals(20L * 60L * 45L, IeltsExamTimeouts.LISTENING_TICKS);
    assertEquals(20L * 60L * 70L, IeltsExamTimeouts.WRITING_TICKS);
    assertEquals(20L * 60L * 30L, IeltsExamTimeouts.SPEAKING_TICKS);
    assertEquals(20L * 60L * 90L, IeltsExamTimeouts.GAUNTLET_TICKS);

    assertEquals(IeltsExamTimeouts.READING_TICKS, IeltsExamTimeouts.forSkill(IeltsSkill.READING));
    assertEquals(
        IeltsExamTimeouts.LISTENING_TICKS, IeltsExamTimeouts.forSkill(IeltsSkill.LISTENING));
    assertEquals(IeltsExamTimeouts.WRITING_TICKS, IeltsExamTimeouts.forSkill(IeltsSkill.WRITING));
    assertEquals(IeltsExamTimeouts.SPEAKING_TICKS, IeltsExamTimeouts.forSkill(IeltsSkill.SPEAKING));
  }

  @Test
  void writingAndReadingGetMoreRoomThanListening() {
    assertTrue(IeltsExamTimeouts.READING_TICKS > IeltsExamTimeouts.LISTENING_TICKS);
    assertTrue(IeltsExamTimeouts.WRITING_TICKS > IeltsExamTimeouts.LISTENING_TICKS);
    assertTrue(IeltsExamTimeouts.GAUNTLET_TICKS > IeltsExamTimeouts.WRITING_TICKS);
  }

  @Test
  void expiryHappensAtDeadlineInclusive() {
    assertFalse(IeltsExamTimeouts.expired(100L, 99L));
    assertTrue(IeltsExamTimeouts.expired(100L, 100L));
    assertTrue(IeltsExamTimeouts.expired(100L, 101L));
  }
}
