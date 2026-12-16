package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.core.IeltsImportPolicy;
import org.junit.jupiter.api.Test;

class IeltsImportPolicyTest {
  @Test
  void onlyNewSessionsAreImported() {
    assertTrue(IeltsImportPolicy.shouldImport(3, 0));
    assertTrue(IeltsImportPolicy.shouldImport(3, 2));
    assertFalse(IeltsImportPolicy.shouldImport(3, 3));
    assertFalse(IeltsImportPolicy.shouldImport(3, 4));
    assertFalse(IeltsImportPolicy.shouldImport(-1, 0));
  }
}
