package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.core.LearningStats;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.core.WordStat;
import org.junit.jupiter.api.Test;

class LearningStatsTest {
  @Test
  void countsFreshDueAndMasteredWords() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    TrackState state = new TrackState();
    WordStat mastered = state.stat(pack.words().get(0).id());
    mastered.correct = 4;
    mastered.wrong = 2;
    mastered.streak = 3;
    mastered.nextDay = 100;
    WordStat due = state.stat(pack.words().get(1).id());
    due.correct = 1;
    due.wrong = 1;
    due.streak = 1;
    due.nextDay = 10;
    WordStat future = state.stat(pack.words().get(2).id());
    future.correct = 1;
    future.streak = 1;
    future.nextDay = 100;

    LearningStats stats = LearningStats.of(pack, state, 20);
    assertEquals(20, stats.total(), "only the first 20-word batch starts unlocked");
    assertEquals(17, stats.fresh());
    assertEquals(1, stats.due());
    assertEquals(1, stats.mastered(), "past errors do not block mastery after 3-streak");
    assertEquals(1, stats.inProgress());
    assertEquals(
        stats.total(),
        stats.fresh() + stats.due() + stats.mastered() + stats.inProgress(),
        "every word must be in exactly one bucket");
  }

  @Test
  void resetStreakRemovesMasteredStatus() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    TrackState state = new TrackState();
    WordStat stat = state.stat(pack.words().get(0).id());
    stat.correct = 5;
    stat.wrong = 1;
    stat.streak = 2;
    stat.nextDay = 30;
    LearningStats stats = LearningStats.of(pack, state, 20);
    assertEquals(0, stats.mastered());
    assertEquals(0, stats.due());
    assertEquals(1, stats.inProgress());
    assertEquals(
        stats.total(), stats.fresh() + stats.due() + stats.mastered() + stats.inProgress());
  }

  @Test
  void learningTwentyWordsUnlocksNextBatchOfTwenty() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    TrackState state = new TrackState();
    for (int i = 0; i < 19; i++) {
      state.stat(pack.words().get(i).id()).correct = 1;
    }
    assertEquals(20, LearningStats.of(pack, state, 20).total());
    state.stat(pack.words().get(19).id()).correct = 1;
    LearningStats unlocked = LearningStats.of(pack, state, 20);
    assertEquals(40, unlocked.total());
    assertEquals(20, unlocked.fresh());
  }

  @Test
  void compactMentionsInProgressOnlyWhenPresent() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    TrackState empty = new TrackState();
    LearningStats freshOnly = LearningStats.of(pack, empty, 20);
    assertEquals(0, freshOnly.inProgress());
    org.junit.jupiter.api.Assertions.assertFalse(freshOnly.compact().contains("in-progress"));

    WordStat stat = empty.stat(pack.words().get(0).id());
    stat.correct = 1;
    stat.streak = 1;
    stat.nextDay = 30;
    LearningStats scheduled = LearningStats.of(pack, empty, 20);
    assertEquals(1, scheduled.inProgress());
    org.junit.jupiter.api.Assertions.assertTrue(scheduled.compact().contains("in-progress 1"));
  }
}
