package com.spelllearn.mod.battle;

/** Helpers for the real bundled Task 1 chart images and their prompt text. */
public final class IeltsTask1Chart {

  private IeltsTask1Chart() {}

  /** Strips the compact `DATA (...)` text block so the GUI displays only the question + image. */
  public static String stripDataBlock(String fullPrompt) {
    if (fullPrompt == null) {
      return "";
    }
    int idx = fullPrompt.indexOf("\n\nDATA");
    if (idx < 0) {
      idx = fullPrompt.indexOf("\nDATA");
    }
    if (idx < 0) {
      return fullPrompt.strip();
    }
    return fullPrompt.substring(0, idx).strip();
  }
}
