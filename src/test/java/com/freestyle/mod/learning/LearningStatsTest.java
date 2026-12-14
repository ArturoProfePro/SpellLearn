package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.core.LearningStats;
import com.freestyle.mod.learning.core.TrackState;
import com.freestyle.mod.learning.core.WordStat;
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
    assertEquals(pack.words().size(), stats.total());
    assertEquals(pack.words().size() - 3, stats.fresh());
    assertEquals(1, stats.due());
    assertEquals(1, stats.mastered(), "past errors do not block mastery after 3-streak");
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
  }
}
