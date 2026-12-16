package com.spelllearn.mod.learning.core;

/** Pure rule for importing new IELTS analytics without double-counting mistakes. */
public final class IeltsImportPolicy {
  private IeltsImportPolicy() {}

  public static boolean shouldImport(int currentSessions, int lastImportedSessions) {
    return currentSessions > Math.max(0, lastImportedSessions);
  }
}
