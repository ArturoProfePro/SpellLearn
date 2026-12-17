package com.spelllearn.mod.learning.core;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Picks the current word from a pack using day-based spaced-repetition evidence (Anki lite).
 *
 * <p>Vocabulary is released in batches of {@link #BATCH_SIZE} words. The first batch is always
 * available; when every word in a batch has been recalled correctly at least once, the next batch
 * enters the active dictionary while earlier words stay in review. Day intervals live in {@link
 * LearningRules} ({@code nextDay}) and due reviews always outrank fresh cards.
 */
public final class WordPlanner {
  public static final int BATCH_SIZE = 20;

  private WordPlanner() {}

  /**
   * Words currently unlocked for recall/review (the first batch, plus completed-batch prefixes).
   */
  public static List<WordEntry> availableWords(LearningPack pack, TrackState state) {
    if (pack == null || pack.words().isEmpty()) {
      return List.of();
    }
    List<WordEntry> words = pack.words();
    int total = words.size();
    int batches = batchCount(pack);
    int unlocked = 1;
    while (unlocked < batches && batchLearned(words, state, unlocked - 1)) {
      unlocked++;
    }
    if (state != null && state.words != null) {
      // Legacy saves may already contain correct answers beyond batch 1; never hide them.
      for (int i = 0; i < total; i++) {
        WordStat stat = state.words.get(words.get(i).id());
        if (stat != null && stat.correct > 0) {
          int required = i / BATCH_SIZE + 1;
          if (required > unlocked) {
            unlocked = Math.min(batches, required);
          }
        }
      }
    }
    int active = Math.min(total, unlocked * BATCH_SIZE);
    return List.copyOf(words.subList(0, active));
  }

  public static int batchCount(LearningPack pack) {
    if (pack == null || pack.words().isEmpty()) {
      return 0;
    }
    return (pack.words().size() + BATCH_SIZE - 1) / BATCH_SIZE;
  }

  /** 1-based batch currently being learned/unlocked; 0 for an empty pack. */
  public static int currentBatch(LearningPack pack, TrackState state) {
    int active = availableWords(pack, state).size();
    if (active <= 0) {
      return 0;
    }
    return Math.min(batchCount(pack), (active - 1) / BATCH_SIZE + 1);
  }

  public static boolean batchLearned(LearningPack pack, TrackState state, int batchIndex) {
    return pack != null && batchLearned(pack.words(), state, batchIndex);
  }

  private static boolean batchLearned(List<WordEntry> words, TrackState state, int batchIndex) {
    int from = batchIndex * BATCH_SIZE;
    int to = Math.min(words.size(), from + BATCH_SIZE);
    if (from >= to) {
      return true;
    }
    for (int i = from; i < to; i++) {
      WordStat stat =
          state == null || state.words == null ? null : state.words.get(words.get(i).id());
      if (stat == null || stat.correct <= 0) {
        return false;
      }
    }
    return true;
  }

  public static WordEntry choose(LearningPack pack, TrackState state, UUID player, long day) {
    return chooseInternal(pack, state, player, day, "");
  }

  /**
   * Like {@link #choose}, but avoids immediate repetition of {@code excludedId} after a mistake.
   */
  public static WordEntry chooseExcluding(
      LearningPack pack, TrackState state, UUID player, long day, String excludedId) {
    return chooseInternal(pack, state, player, day, excludedId == null ? "" : excludedId);
  }

  private static WordEntry chooseInternal(
      LearningPack pack, TrackState state, UUID player, long day, String excludedId) {
    if (pack == null || pack.words().isEmpty()) {
      return null;
    }
    if (state.day == day && state.wordId != null && !state.wordId.isBlank()) {
      WordEntry current = pack.word(state.wordId);
      if (current != null && !current.id().equals(excludedId)) {
        return current;
      }
    }

    List<WordEntry> all = new ArrayList<>();
    for (WordEntry word : availableWords(pack, state)) {
      if (!word.id().equals(excludedId)) {
        all.add(word);
      }
    }
    if (all.isEmpty()) {
      return null;
    }
    List<WordEntry> candidates = new ArrayList<>();
    for (WordEntry word : all) {
      WordStat stat = state.words.get(word.id());
      if (isDue(stat, day)) {
        candidates.add(word);
      }
    }
    if (candidates.isEmpty()) {
      candidates.addAll(earliestScheduled(all, state, day));
    }
    if (candidates.isEmpty()) {
      candidates.addAll(all);
    }

    candidates.sort(
        Comparator.comparingLong((WordEntry word) -> score(state.words.get(word.id()), day))
            .reversed());
    long bestScore = score(state.words.get(candidates.get(0).id()), day);
    List<WordEntry> topTier = new ArrayList<>();
    for (WordEntry candidate : candidates) {
      if (score(state.words.get(candidate.id()), day) == bestScore) {
        topTier.add(candidate);
      } else {
        break;
      }
    }
    int idx =
        Math.floorMod(
            player.hashCode() * 31 + Long.hashCode(day) + excludedId.hashCode(), topTier.size());
    WordEntry picked = topTier.get(idx);
    state.day = day;
    state.wordId = picked.id();
    return picked;
  }

  /** Fresh words and words whose review interval has elapsed are eligible for today. */
  public static boolean isDue(WordStat stat, long day) {
    return stat == null || stat.nextDay <= day;
  }

  /**
   * If every word is scheduled for the future, allow extra practice with the nearest scheduled
   * words instead of returning null or silently rotating through mastered words.
   */
  private static List<WordEntry> earliestScheduled(
      List<WordEntry> all, TrackState state, long day) {
    long earliest = Long.MAX_VALUE;
    int lowestCorrect = Integer.MAX_VALUE;
    for (WordEntry word : all) {
      WordStat stat = state.words.get(word.id());
      if (stat != null) {
        earliest = Math.min(earliest, stat.nextDay);
      }
    }
    List<WordEntry> out = new ArrayList<>();
    if (earliest == Long.MAX_VALUE) {
      return out;
    }
    for (WordEntry word : all) {
      WordStat stat = state.words.get(word.id());
      if (stat != null && stat.nextDay == earliest) {
        lowestCorrect = Math.min(lowestCorrect, stat.correct);
      }
    }
    for (WordEntry word : all) {
      WordStat stat = state.words.get(word.id());
      if (stat != null && stat.nextDay == earliest && stat.correct == lowestCorrect) {
        out.add(word);
      }
    }
    return out;
  }

  static long score(WordStat stat, long day) {
    if (stat == null) {
      return 50L;
    }
    if (stat.nextDay > day) {
      // Fallback practice: closest scheduled words beat far-future ones.
      return -10_000L - Math.max(0L, stat.nextDay - day);
    }
    boolean mastered = stat.streak >= 3;
    if (mastered) {
      // Maintenance reviews matter, but lapsed/weak words should come first.
      return 85L + (long) stat.wrong * 25L;
    }
    long score = 120L;
    score += (long) stat.wrong * 60L;
    score += (long) Math.max(0, 3 - stat.streak) * 20L;
    return score;
  }
}
