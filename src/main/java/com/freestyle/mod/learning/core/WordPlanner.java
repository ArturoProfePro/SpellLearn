package com.freestyle.mod.learning.core;

import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.WordEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Picks the current word from a pack using recent success/failure evidence. */
public final class WordPlanner {
  private WordPlanner() {}

  public static WordEntry choose(LearningPack pack, TrackState state, UUID player, long day) {
    if (pack == null || pack.words().isEmpty()) {
      return null;
    }
    if (state.day == day && state.wordId != null && !state.wordId.isBlank()) {
      WordEntry current = pack.word(state.wordId);
      if (current != null) {
        return current;
      }
    }

    List<WordEntry> all = new ArrayList<>(pack.words());
    List<WordEntry> candidates = new ArrayList<>();
    for (WordEntry word : all) {
      WordStat stat = state.words.get(word.id());
      if (stat == null || stat.correct < 3 || stat.nextDay <= day) {
        candidates.add(word);
      }
    }
    if (candidates.isEmpty()) {
      candidates.addAll(all);
    }

    candidates.sort(
        Comparator.comparingLong((WordEntry word) -> score(state.words.get(word.id()), day))
            .reversed());
    int top = Math.min(5, candidates.size());
    int idx = Math.floorMod(player.hashCode() * 31 + Long.hashCode(day), top);
    WordEntry picked = candidates.get(idx);
    state.day = day;
    state.wordId = picked.id();
    return picked;
  }

  private static long score(WordStat stat, long day) {
    if (stat == null) {
      return 45L;
    }
    long score = 80L;
    score += (long) stat.wrong * 90L;
    score -= (long) stat.correct * 25L;
    score -= (long) stat.streak * 15L;
    if (stat.nextDay <= day) {
      score += 120L;
    }
    if (stat.correct >= 3 && stat.wrong == 0) {
      score -= 150L;
    }
    return score;
  }
}
