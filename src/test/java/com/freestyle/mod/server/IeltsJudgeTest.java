package com.freestyle.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.battle.BattlePlan;
import com.freestyle.mod.battle.BeatInfo;
import com.freestyle.mod.battle.IeltsBank;
import com.freestyle.mod.battle.Round;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class IeltsJudgeTest {

  private static BattlePlan ieltsPlan(int tier) {
    List<String> lines =
        List.of(
            "Part 1+: Study & Work.",
            "Why have people sought",
            "university degrees, and",
            "does it guarantee jobs?");
    List<String> words = List.of("degree", "sought", "career", "skill", "however", "benefit");
    return new BattlePlan(
        1,
        10,
        "minecraft:skeleton",
        Component.literal("Skeleton"),
        "Examiner Bones [P1+ · 6.0]",
        "en",
        "Part 1+ begins.",
        tier,
        1,
        3,
        0,
        "test",
        0.85F,
        0.60F,
        IeltsBank.verseKey(tier),
        List.of(1),
        List.of(lines),
        List.of(words),
        0,
        "en",
        0,
        BattlePlan.JUDGE_FAST,
        BattlePlan.Alt.NONE,
        BattlePlan.Duo.NONE);
  }

  @Test
  void promptIncludesExaminerRubricQuestionAndTargetWords() {
    BattlePlan plan = ieltsPlan(2);
    BeatInfo beat = new BeatInfo("test", "Test", "test.ogg", 120.0, 0.0, 4, 1, 1, Double.NaN);
    Round round = new Round(beat, 0.85);
    for (int i = 0; i < plan.words().get(0).size(); i++) {
      round.add(plan.words().get(0).get(i), 8.0 + i * 4.0);
    }

    float[] starts = new float[] {0.0F, 4.0F, 8.0F, 12.0F, 16.0F, 20.0F};
    String prompt = AiJudge.promptIelts(plan, round, starts, 24.0F, "Artur");
    assertTrue(prompt.contains("IELTS"));
    assertTrue(prompt.contains("Band 6.0"));
    assertTrue(prompt.contains("NOT a rap battle"));
    assertTrue(prompt.contains("Why have people sought university degrees"));
    assertTrue(prompt.contains("degree"));
    assertTrue(prompt.contains("sought"));
  }

  @Test
  void parseSnapsHalfBandForcesTargetAndDeterminesPassFail() {
    BattlePlan plan = ieltsPlan(2);
    String passJson =
        """
        {
          "transcript": "I sought a university degree to build my career.",
          "lines": [
            {"said": "I sought a university degree", "hit": true, "fit": 85},
            {"said": "to build my career", "hit": true, "fit": 80}
          ],
          "coherence": 75,
          "mob_score": 40,
          "score": 63,
          "winner": "mob",
          "comment": "FC 6.5 | LR 6.5 | GRA 6.0 | P 6.5 — Clear answer.",
          "best_line": "Fix: use present simple for habits.",
          "comment_alt": "Хороший ответ, но следи за артиклями."
        }
        """;

    AiJudge.Verdict pass = AiJudge.parse(passJson, 6, plan);
    assertEquals(65, pass.score());
    assertEquals(60, pass.mobScore());
    assertTrue(pass.playerWon());
    assertTrue(pass.comment().contains("FC 6.5 | LR 6.5"));
    assertEquals("Fix: use present simple for habits.", pass.bestLine());

    String failJson =
        passJson
            .replace("\"score\": 63", "\"score\": 56")
            .replace("\"winner\": \"mob\"", "\"winner\": \"player\"");
    AiJudge.Verdict fail = AiJudge.parse(failJson, 6, plan);
    assertEquals(55, fail.score());
    assertEquals(60, fail.mobScore());
    assertFalse(fail.playerWon());
  }

  @Test
  void parsesTimestampedSpeakingMistakesAndEstimatesMissingOnes() {
    BattlePlan plan = ieltsPlan(2);
    String jsonWithMistakes =
        """
        {
          "transcript": "I am fully convinced that criminals will punished in prison for a long time.",
          "lines": [],
          "coherence": 70,
          "mob_score": 60,
          "score": 55,
          "winner": "mob",
          "comment": "FC 6.0 | LR 6.0 | GRA 5.0 | P 5.5 — Watch passive voice.",
          "best_line": "Fix: criminals will be punished",
          "comment_alt": "Следи за пассивом и согласованием.",
          "mistakes": [
            {
              "timestamp_sec": 0,
              "category": "PASSIVE_MISSING_BE",
              "quote": "will punished",
              "fix": "will be punished",
              "reason_ru": "В пассиве нужен глагол be."
            }
          ]
        }
        """;
    AiJudge.Verdict parsed = AiJudge.parse(jsonWithMistakes, 6, plan, 18.0F);
    assertEquals(1, parsed.mistakes().size());
    assertEquals("PASSIVE_MISSING_BE", parsed.mistakes().get(0).category());
    assertEquals("will be punished", parsed.mistakes().get(0).fix());
    assertTrue(parsed.mistakes().get(0).timestampSec() > 1.0F);
  }
}
