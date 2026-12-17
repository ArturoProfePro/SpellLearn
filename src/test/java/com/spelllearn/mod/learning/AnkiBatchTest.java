package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.core.LearningRules;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.core.WordPlanner;
import com.spelllearn.mod.learning.core.WordStat;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AnkiBatchTest {
  @Test
  void packsStartWithOneBatchAndUnlockEveryTwentyLearnedWords() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    for (String track : new String[] {"en", "de"}) {
      LearningPack pack = catalog.pack(track);
      assertNotNull(pack);
      assertEquals(160, pack.words().size());
      assertEquals(8, WordPlanner.batchCount(pack));
      TrackState state = new TrackState();
      assertEquals(20, WordPlanner.availableWords(pack, state).size());
      assertEquals(1, WordPlanner.currentBatch(pack, state));

      for (int i = 0; i < 19; i++) {
        WordStat stat = state.stat(pack.words().get(i).id());
        stat.correct = 1;
        stat.wrong = 3;
      }
      assertEquals(20, WordPlanner.availableWords(pack, state).size());
      state.stat(pack.words().get(19).id()).correct = 1;
      assertEquals(40, WordPlanner.availableWords(pack, state).size());
      assertEquals(2, WordPlanner.currentBatch(pack, state));
    }
  }

  @Test
  void wrongAnswerDoesNotUnlockNextBatchButCorrectDoes() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    TrackState state = new TrackState();
    for (int i = 0; i < 20; i++) {
      state.stat(pack.words().get(i).id());
    }
    for (int d = 0; d < 3; d++) {
      for (int i = 0; i < 20; i++) {
        LearningRules.recordEvidenceWrong(state.stat(pack.words().get(i).id()), 100L + d);
      }
    }
    assertEquals(20, WordPlanner.availableWords(pack, state).size());
    for (int i = 0; i < 20; i++) {
      LearningRules.recordEvidenceCorrect(state.stat(pack.words().get(i).id()), 200L);
    }
    assertEquals(40, WordPlanner.availableWords(pack, state).size());
  }

  @Test
  void rowBasedAnkiIntervalsRespectTheDayAndDueReviewsComeBeforeFreshCards() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    WordStat stat = new WordStat();
    LearningRules.recordEvidenceCorrect(stat, 500L);
    assertEquals(1, stat.streak);
    assertEquals(501L, stat.nextDay);
    assertFalse(WordPlanner.isDue(stat, 500L), "correct card is not due again on the same day");
    assertTrue(WordPlanner.isDue(stat, 501L), "day interval makes it due on the next day");
    LearningRules.recordEvidenceCorrect(stat, 501L);
    assertEquals(2, stat.streak);
    assertEquals(504L, stat.nextDay);
    LearningRules.recordEvidenceWrong(stat, 504L);
    assertEquals(0, stat.streak);
    assertEquals(505L, stat.nextDay);

    TrackState state = new TrackState();
    long day = 1000L;
    for (int i = 0; i < 20; i++) {
      WordStat s = state.stat(pack.words().get(i).id());
      s.correct = 1;
      s.streak = 1;
      s.nextDay = day + 5;
    }
    WordEntry due = pack.words().get(7);
    WordStat dueStat = state.stat(due.id());
    dueStat.nextDay = day;
    dueStat.wrong = 1;
    state.wordId = "";
    WordEntry picked =
        WordPlanner.choose(
            pack, state, UUID.fromString("11111111-2222-3333-4444-555555555555"), day);
    assertNotNull(picked);
    assertEquals(due.id(), picked.id(), "due review must outrank fresh next-batch cards");
  }

  @Test
  void legacyProgressBeyondFirstBatchStaysAvailable() {
    LearningPack pack = LearningCatalog.loadDefault().pack("de");
    TrackState state = new TrackState();
    state.stat(pack.words().get(55).id()).correct = 1;
    assertEquals(60, WordPlanner.availableWords(pack, state).size());
    assertEquals(3, WordPlanner.currentBatch(pack, state));
  }
}
