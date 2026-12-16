package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsMistakeTracker;
import com.spelllearn.mod.learning.adapter.ielts.IeltsMistakeImport;
import com.spelllearn.mod.learning.adapter.ielts.IeltsWordBridge;
import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.content.LearningCatalog;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Integration across the legacy IELTS tracker files, the import delta and the word bridge. */
class IeltsRefineEndToEndTest {
  @AfterEach
  void resetDir() {
    IeltsMistakeTracker.setDirectoryForTests(null);
  }

  @Test
  void detectedWritingMistakesFlowThroughTrackerAndMapToLearningWords(@TempDir Path tmp) {
    IeltsMistakeTracker.setDirectoryForTests(tmp);
    LearningPack en = LearningCatalog.loadDefault().pack("en");

    String essay =
        "People sent to prison. Students thinks that education give jobs. "
            + "It is an benefit and a environment issue; should to invest and i agree.";
    List<IeltsMistake> detected = IeltsMistake.detectOfflineWritingMistakes(essay, false);
    assertFalse(detected.isEmpty());
    assertTrue(detected.stream().anyMatch(m -> "PASSIVE_MISSING_BE".equals(m.category())));
    assertTrue(detected.stream().anyMatch(m -> "SV_AGREEMENT".equals(m.category())));
    assertTrue(detected.stream().anyMatch(m -> "ARTICLE_A_AN".equals(m.category())));
    assertTrue(detected.stream().anyMatch(m -> "GERUND_INFINITIVE".equals(m.category())));

    IeltsMistakeTracker.recordSession("player-en", "Dev", "writing", "Task 2", 6, detected);
    IeltsMistakeTracker.Snapshot snapshot = IeltsMistakeTracker.reloadAndSnapshot("player-en");
    assertEquals(1, snapshot.totalSessions());

    List<IeltsMistakeImport.Entry> entries = IeltsMistakeImport.entries(snapshot);
    List<IeltsMistakeImport.Entry> unseen = IeltsMistakeImport.unseen(entries, Map.of());
    assertEquals(entries.size(), unseen.size());
    List<String> ids = IeltsWordBridge.fromMistakes(IeltsMistakeImport.mistakes(unseen), en);
    assertTrue(ids.contains("en-26"), "PASSIVE_MISSING_BE should target punish");
    assertTrue(ids.contains("en-27"), "SV_AGREEMENT should target student");
    assertTrue(ids.contains("en-25"), "GERUND_INFINITIVE should target invest");
    assertTrue(ids.contains("en-01") || ids.contains("en-16") || ids.contains("en-21"));
  }

  @Test
  void secondRealTrackerSessionImportsOnlyTheNewMistakeDelta(@TempDir Path tmp) {
    IeltsMistakeTracker.setDirectoryForTests(tmp);
    LearningPack en = LearningCatalog.loadDefault().pack("en");

    IeltsMistake first =
        new IeltsMistake("PASSIVE_MISSING_BE", "people sent", "people be sent", "be", 0F);
    IeltsMistakeTracker.recordSession(
        "player-delta", "Dev", "writing", "Task 1", 6, List.of(first));
    IeltsMistakeTracker.Snapshot firstSnapshot =
        IeltsMistakeTracker.reloadAndSnapshot("player-delta");
    List<IeltsMistakeImport.Entry> firstEntries = IeltsMistakeImport.entries(firstSnapshot);
    Map<String, Integer> importedCounts = IeltsMistakeImport.counts(firstEntries);
    assertFalse(IeltsMistakeImport.entries(firstSnapshot).isEmpty());

    // The legacy tracker keeps the old example in recentExamples while adding the new one.
    IeltsMistake second =
        new IeltsMistake("TASK_ACHIEVEMENT", "no overview", "add an overview", "overview", 0F);
    IeltsMistakeTracker.recordSession(
        "player-delta", "Dev", "speaking", "Part 2", 6, List.of(second));
    IeltsMistakeTracker.Snapshot secondSnapshot =
        IeltsMistakeTracker.reloadAndSnapshot("player-delta");
    assertEquals(2, secondSnapshot.totalSessions());
    assertTrue(
        secondSnapshot.topCategories().stream()
            .anyMatch(c -> "PASSIVE_MISSING_BE".equals(c.category())));

    List<IeltsMistakeImport.Entry> current = IeltsMistakeImport.entries(secondSnapshot);
    List<IeltsMistakeImport.Entry> delta = IeltsMistakeImport.unseen(current, importedCounts);
    assertEquals(1, delta.size());
    assertEquals("TASK_ACHIEVEMENT", delta.get(0).mistake().category());

    List<String> ids = IeltsWordBridge.fromMistakes(IeltsMistakeImport.mistakes(delta), en);
    assertEquals(List.of("en-30"), ids);
    assertFalse(ids.contains("en-26"), "old passive example must not be re-imported");
  }
}
