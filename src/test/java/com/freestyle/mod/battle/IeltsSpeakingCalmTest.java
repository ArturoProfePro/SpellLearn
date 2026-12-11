package com.freestyle.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class IeltsSpeakingCalmTest {

  @Test
  void calmIeltsBeatsProvideEightToTenSecondBarsAndNoAggressiveCountIn() {
    assertEquals(8.0, BeatInfo.IELTS_P1.barLength(), 1e-6);
    assertEquals(10.0, BeatInfo.IELTS_P2.barLength(), 1e-6);
    assertNotNull(BeatInfo.find("ielts_p1"));
    assertNotNull(BeatInfo.find("ielts_p2"));

    BattlePlan plan =
        new BattlePlan(
            1,
            2,
            "minecraft:cow",
            Component.literal("Cow"),
            "Examiner Moo",
            "en",
            "Hello",
            1,
            1,
            3,
            0,
            "ielts_p1",
            1.0F,
            0.55F,
            IeltsBank.verseKey(1),
            List.of(1),
            List.of(List.of("L1", "L2", "L3", "L4")),
            List.of(List.of("routine", "cope", "balance", "focus")),
            0,
            "en",
            0,
            BattlePlan.JUDGE_FAST,
            BattlePlan.Alt.NONE,
            BattlePlan.Duo.NONE);
    assertEquals(1, plan.rivalLines());
    assertEquals(1, plan.countIn(4));
  }

  @Test
  void freeOrderRoundAcceptsWordsOutOfOrderAndDoesNotExpireEarly() {
    Round round = new Round(BeatInfo.IELTS_P1, 0.75);
    round.freeOrder = true;
    round.add("routine", 10.0);
    round.add("cope", 14.0);
    round.add("balance", 18.0);
    round.add("focus", 22.0);

    // Speak "focus" early at time 2.0s (far outside beat 22.0!)
    Round.Line hit = round.onWord("focus", 2.0);
    assertNotNull(hit);
    assertEquals("focus", hit.word);
    assertEquals(Round.Grade.PERFECT, hit.grade);

    // Should NOT expire ungraded words prematurely
    round.expire(50.0);
    assertEquals(Round.Grade.NONE, round.lines.get(0).grade);
    assertFalse(round.done());
    assertTrue(round.accuracy() > 0.0);
  }
}
