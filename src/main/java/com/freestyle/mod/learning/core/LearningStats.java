package com.freestyle.mod.learning.core;

import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.WordEntry;

/** Small, testable summary of a learner's vocabulary state. */
public record LearningStats(int total, int fresh, int due, int mastered) {
  public static LearningStats of(LearningPack pack, TrackState state, long day) {
    int total = 0;
    int fresh = 0;
    int due = 0;
    int mastered = 0;
    if (pack == null || state == null) {
      return new LearningStats(0, 0, 0, 0);
    }
    for (WordEntry word : pack.words()) {
      total++;
      WordStat stat = state.words.get(word.id());
      if (stat == null) {
        fresh++;
      } else if (stat.correct >= 3 && stat.wrong == 0) {
        mastered++;
      } else if (stat.nextDay <= day) {
        due++;
      }
    }
    return new LearningStats(total, fresh, due, mastered);
  }

  public String compact() {
    return "total "
        + this.total
        + " · new "
        + this.fresh
        + " · due "
        + this.due
        + " · mastered "
        + this.mastered;
  }
}
