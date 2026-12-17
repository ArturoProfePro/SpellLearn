package com.spelllearn.mod.learning.core;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;

/** Small, testable summary of a learner's vocabulary state. */
public record LearningStats(int total, int fresh, int due, int mastered, int inProgress) {
  public static LearningStats of(LearningPack pack, TrackState state, long day) {
    int total = 0;
    int fresh = 0;
    int due = 0;
    int mastered = 0;
    int inProgress = 0;
    if (pack == null || state == null) {
      return new LearningStats(0, 0, 0, 0, 0);
    }
    for (WordEntry word : WordPlanner.availableWords(pack, state)) {
      total++;
      WordStat stat = state.words.get(word.id());
      if (stat == null) {
        fresh++;
      } else if (stat.streak >= 3) {
        mastered++;
      } else if (stat.nextDay <= day) {
        due++;
      } else {
        inProgress++;
      }
    }
    return new LearningStats(total, fresh, due, mastered, inProgress);
  }

  public String compact() {
    return "total "
        + this.total
        + " · new "
        + this.fresh
        + " · due "
        + this.due
        + " · mastered "
        + this.mastered
        + (this.inProgress > 0 ? " · in-progress " + this.inProgress : "");
  }
}
