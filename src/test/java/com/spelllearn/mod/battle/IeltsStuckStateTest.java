package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IeltsStuckStateTest {

  @Test
  void staleExamRequiresAnExamAndNoWorldBattle() {
    assertTrue(IeltsStuckState.staleExam(true, false, false));
    assertFalse(IeltsStuckState.staleExam(false, false, false));
    assertFalse(IeltsStuckState.staleExam(true, true, false));
    assertFalse(IeltsStuckState.staleExam(true, false, true));
    assertFalse(IeltsStuckState.staleExam(true, true, true));
    assertFalse(IeltsStuckState.staleExam(false, true, true));
  }

  @Test
  void needsAbortOnlyUntilFinalResultIsSent() {
    assertTrue(IeltsStuckState.needsAbort(false));
    assertFalse(IeltsStuckState.needsAbort(true));
  }
}
