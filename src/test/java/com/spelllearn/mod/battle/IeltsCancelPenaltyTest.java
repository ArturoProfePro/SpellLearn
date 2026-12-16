package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IeltsCancelPenaltyTest {

  @Test
  void penaltyScalesStrictlyAcrossTiersAndBossExams() {
    IeltsCancelPenalty.Penalty prev = IeltsCancelPenalty.forTier(1, false);
    for (int t = 2; t <= 5; t++) {
      IeltsCancelPenalty.Penalty cur = IeltsCancelPenalty.forTier(t, false);
      assertTrue(cur.damage() > prev.damage(), "Damage should grow at tier " + t);
      assertTrue(cur.slownessTicks() >= prev.slownessTicks());
      assertTrue(cur.weaknessTicks() >= prev.weaknessTicks());
      assertTrue(cur.xpLoss() > prev.xpLoss());
      prev = cur;
    }
    IeltsCancelPenalty.Penalty boss = IeltsCancelPenalty.forTier(2, true);
    assertTrue(boss.damage() >= 14.0F);
    assertTrue(boss.slownessAmp() >= 2);
  }

  @Test
  void onlyPlayerInitiatedCancelReasonsArePunished() {
    assertTrue(IeltsCancelPenalty.shouldPunishAbortReason("stop"));
    assertTrue(IeltsCancelPenalty.shouldPunishAbortReason("forfeit"));
    assertTrue(IeltsCancelPenalty.shouldPunishAbortReason("cancelled"));
    assertTrue(IeltsCancelPenalty.shouldPunishAbortReason("CANCEL"));

    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason("nocontest"));
    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason("timeout"));
    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason("mic"));
    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason("server_stop"));
    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason("mob_gone"));
    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason("logout"));
    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason(""));
    assertFalse(IeltsCancelPenalty.shouldPunishAbortReason(null));
  }

  @Test
  void formatMessageIncludesDamageDebuffsAndXp() {
    String msg = IeltsCancelPenalty.formatMessage(IeltsCancelPenalty.forTier(2, false));
    assertTrue(msg.contains("3.0 hearts"));
    assertTrue(msg.contains("Slowness II"));
    assertTrue(msg.contains("Weakness I"));
    assertTrue(msg.contains("-10 XP"));
  }
}
