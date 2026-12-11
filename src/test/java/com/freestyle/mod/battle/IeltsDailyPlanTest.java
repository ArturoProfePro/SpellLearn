package com.freestyle.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

final class IeltsDailyPlanTest {

  @Test
  void loadsAllEighteenDaysFromDec12ToDec29WithValidPrompts() {
    List<IeltsDailyPlan.DayPlan> all = IeltsDailyPlan.all();
    assertEquals(18, all.size());
    assertEquals("2026-12-12", all.get(0).isoDate());
    assertEquals("2026-12-29", all.get(all.size() - 1).isoDate());
    for (IeltsDailyPlan.DayPlan day : all) {
      assertFalse(day.title().isBlank(), "Blank title for " + day.isoDate());
      assertFalse(day.writingPromptId().isBlank(), "Blank promptId for " + day.isoDate());
      assertTrue(
          IeltsOfflineBank.indexOfWritingId(day.writingPromptId()) >= 0,
          "Missing writingPromptId: " + day.writingPromptId());
    }
  }

  @Test
  void forDateResolvesExactClampedAndCountdownDays() {
    IeltsDailyPlan.DayPlan sat = IeltsDailyPlan.forDate(LocalDate.of(2026, 12, 12));
    assertEquals(5, sat.day());
    assertEquals("t2-maria-prison", sat.writingPromptId());

    IeltsDailyPlan.DayPlan before = IeltsDailyPlan.forDate(LocalDate.of(2026, 12, 10));
    assertEquals("2026-12-12", before.isoDate());

    IeltsDailyPlan.DayPlan after = IeltsDailyPlan.forDate(LocalDate.of(2027, 1, 2));
    assertEquals("2026-12-29", after.isoDate());

    assertEquals(17L, IeltsDailyPlan.daysUntilExam(LocalDate.of(2026, 12, 12)));
    assertEquals(0L, IeltsDailyPlan.daysUntilExam(LocalDate.of(2026, 12, 29)));
  }

  @Test
  void nextNeededSkillRespectsQuotasAndReturnsNullWhenComplete() {
    IeltsDailyPlan.DayPlan plan = IeltsDailyPlan.forDate(LocalDate.of(2026, 12, 12));
    Map<IeltsSkill, Integer> done = new EnumMap<>(IeltsSkill.class);
    Random rng = new Random(42L);

    assertEquals(IeltsSkill.SPEAKING, IeltsDailyPlan.nextNeededSkill(plan, done, rng));
    done.put(IeltsSkill.SPEAKING, plan.speakingGoal());
    assertEquals(IeltsSkill.READING, IeltsDailyPlan.nextNeededSkill(plan, done, rng));
    done.put(IeltsSkill.READING, plan.readingGoal());
    assertEquals(IeltsSkill.LISTENING, IeltsDailyPlan.nextNeededSkill(plan, done, rng));
    done.put(IeltsSkill.LISTENING, plan.listeningGoal());
    assertEquals(IeltsSkill.WRITING, IeltsDailyPlan.nextNeededSkill(plan, done, rng));
    done.put(IeltsSkill.WRITING, plan.writingGoal());

    assertTrue(IeltsDailyPlan.isComplete(plan, done));
    assertNull(IeltsDailyPlan.nextNeededSkill(plan, done, rng));
  }

  @Test
  void pickForPlanPrioritizesPlannedSpeakingPromptsAndHonorsRecentHistory() {
    Random rng = new Random(7L);
    List<String> recent = new ArrayList<>();
    IeltsBank.Prompt picked = IeltsBank.pickForPlan(2, List.of("p1_focus"), rng, recent);
    assertNotNull(picked);
    assertEquals("p1_focus", picked.id());
    assertTrue(recent.contains("p1_focus"));

    IeltsBank.Prompt fallback = IeltsBank.pickForPlan(2, List.of("p1_focus"), rng, recent);
    assertFalse("p1_focus".equals(fallback.id()));
  }
}
