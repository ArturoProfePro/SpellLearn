package com.spelllearn.mod.battle;

/** Pure decisions for recovering from a screen exam that was closed without a result. */
public final class IeltsStuckState {
  private IeltsStuckState() {}

  /**
   * A screen exam blocks attacks while its GUI is open. If the player can attack and there is no
   * world battle/partner battle, the exam screen is gone and the lease is stale.
   */
  public static boolean staleExam(
      boolean hasScreenExam, boolean inWorldBattle, boolean inPartnerBattle) {
    return hasScreenExam && !inWorldBattle && !inPartnerBattle;
  }

  /** A closing exam screen must send an abort unless a final result was already sent. */
  public static boolean needsAbort(boolean resultSent) {
    return !resultSent;
  }
}
