package com.spelllearn.mod.battle;

/**
 * Server-side safety limits for IELTS screens. A client that disappears cannot block a player
 * forever.
 */
public final class IeltsExamTimeouts {
  public static final long READING_TICKS = 20L * 60L * 70L;
  public static final long LISTENING_TICKS = 20L * 60L * 45L;
  public static final long WRITING_TICKS = 20L * 60L * 70L;
  public static final long SPEAKING_TICKS = 20L * 60L * 30L;
  public static final long GAUNTLET_TICKS = 20L * 60L * 90L;

  private IeltsExamTimeouts() {}

  public static long forSkill(IeltsSkill skill) {
    if (skill == null) {
      return SPEAKING_TICKS;
    }
    return switch (skill) {
      case READING -> READING_TICKS;
      case LISTENING -> LISTENING_TICKS;
      case WRITING -> WRITING_TICKS;
      case SPEAKING -> SPEAKING_TICKS;
    };
  }

  public static boolean expired(long deadline, long now) {
    return now >= deadline;
  }
}
