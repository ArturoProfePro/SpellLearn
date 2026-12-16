package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsMistakeTracker;
import com.spelllearn.mod.learning.adapter.ielts.IeltsMistakeImport;
import com.spelllearn.mod.learning.adapter.ielts.IeltsWordBridge;
import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.content.LearningCatalog;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IeltsMistakeImportTest {
  private static IeltsMistakeTracker.Snapshot snapshot(
      IeltsMistakeTracker.CategoryStat... categories) {
    return new IeltsMistakeTracker.Snapshot(
        categories.length, categories.length, List.of(categories), List.of());
  }

  private static IeltsMistakeTracker.CategoryStat category(
      String category, IeltsMistakeTracker.Example... examples) {
    return categoryCount(category, examples.length, examples);
  }

  private static IeltsMistakeTracker.CategoryStat categoryCount(
      String category, int totalCount, IeltsMistakeTracker.Example... examples) {
    return new IeltsMistakeTracker.CategoryStat(
        category, totalCount, totalCount, 0, 0, "2026-12-15", List.of(examples));
  }

  private static IeltsMistakeTracker.Example example(
      String date, String quote, String fix, String reason) {
    return new IeltsMistakeTracker.Example(date, "writing", quote, fix, reason);
  }

  @Test
  void entriesNormalizeCategoryAndFingerprintStableFields() {
    IeltsMistakeTracker.Snapshot snap =
        snapshot(
            category("sv", example("2026-12-15", "people thinks", "people think", "согласование")));
    List<IeltsMistakeImport.Entry> entries = IeltsMistakeImport.entries(snap);
    assertEquals(1, entries.size());
    assertEquals("SV_AGREEMENT", entries.get(0).mistake().category());
    assertEquals("people thinks", entries.get(0).mistake().quote());
    assertFalse(entries.get(0).fingerprint().isBlank());

    List<IeltsMistakeImport.Entry> again = IeltsMistakeImport.entries(snap);
    assertEquals(entries.get(0).fingerprint(), again.get(0).fingerprint());

    List<IeltsMistakeImport.Entry> different =
        IeltsMistakeImport.entries(
            snapshot(
                category(
                    "SV_AGREEMENT",
                    example("2026-12-16", "people thinks", "people think", "согласование"))));
    assertNotEquals(entries.get(0).fingerprint(), different.get(0).fingerprint());
  }

  @Test
  void onlyUnseenExamplesAreImported() {
    IeltsMistakeTracker.Example oldEx =
        example("2026-12-14", "people thinks", "people think", "согласование");
    IeltsMistakeTracker.Example newEx =
        example("2026-12-15", "should to invest", "should invest", "модальный глагол");
    List<IeltsMistakeImport.Entry> previous =
        IeltsMistakeImport.entries(snapshot(category("SV_AGREEMENT", oldEx)));
    Map<String, Integer> previousCounts = IeltsMistakeImport.counts(previous);

    // The tracker prepends newer examples; old ones remain in recentExamples.
    List<IeltsMistakeImport.Entry> current =
        IeltsMistakeImport.entries(
            snapshot(category("SV_AGREEMENT", oldEx), category("GERUND_INFINITIVE", newEx)));
    List<IeltsMistakeImport.Entry> unseen = IeltsMistakeImport.unseen(current, previousCounts);
    assertEquals(1, unseen.size());
    assertEquals("GERUND_INFINITIVE", unseen.get(0).mistake().category());
    assertEquals(1, IeltsMistakeImport.unseen(current, previousCounts).size());

    Map<String, Integer> nextCounts = IeltsMistakeImport.counts(current);
    assertTrue(IeltsMistakeImport.unseen(current, nextCounts).isEmpty());
  }

  @Test
  void repeatedIdenticalExampleIsImportedAsDelta() {
    IeltsMistakeTracker.Example ex =
        example("2026-12-15", "people thinks", "people think", "согласование");
    List<IeltsMistakeImport.Entry> one =
        IeltsMistakeImport.entries(snapshot(category("SV_AGREEMENT", ex)));
    Map<String, Integer> counts = IeltsMistakeImport.counts(one);
    List<IeltsMistakeImport.Entry> two =
        IeltsMistakeImport.entries(snapshot(category("SV_AGREEMENT", ex, ex)));
    List<IeltsMistakeImport.Entry> delta = IeltsMistakeImport.unseen(two, counts);
    assertEquals(1, delta.size());
    assertEquals(2, IeltsMistakeImport.counts(two).get(one.get(0).fingerprint()));
  }

  @Test
  void newSessionWithNoNewMistakesImportsNothing() {
    IeltsMistakeTracker.Example ex =
        example("2026-12-15", "people thinks", "people think", "согласование");
    List<IeltsMistakeImport.Entry> current =
        IeltsMistakeImport.entries(snapshot(category("SV_AGREEMENT", ex)));
    Map<String, Integer> counts = IeltsMistakeImport.counts(current);
    assertTrue(IeltsMistakeImport.unseen(current, counts).isEmpty());
  }

  @Test
  void resetScenarioMarksExistingExamplesSeenThenImportsOnlyNewOnes() {
    IeltsMistakeTracker.Example oldEx =
        example("2026-12-14", "students thinks", "students think", "согласование");
    List<IeltsMistakeImport.Entry> oldEntries =
        IeltsMistakeImport.entries(snapshot(category("SV_AGREEMENT", oldEx)));
    Map<String, Integer> afterResetCounts = IeltsMistakeImport.counts(oldEntries);

    // Right after reset the same snapshot yields no delta.
    assertTrue(IeltsMistakeImport.unseen(oldEntries, afterResetCounts).isEmpty());

    IeltsMistakeTracker.Example newEx =
        example("2026-12-15", "people thinks", "people think", "согласование");
    List<IeltsMistakeImport.Entry> nextSession =
        IeltsMistakeImport.entries(snapshot(category("SV_AGREEMENT", newEx, oldEx)));
    List<IeltsMistakeImport.Entry> delta = IeltsMistakeImport.unseen(nextSession, afterResetCounts);
    assertEquals(1, delta.size());
    assertEquals("people thinks", delta.get(0).mistake().quote());
  }

  @Test
  void adapterFeedsOnlyDeltaMistakesIntoWordBridge() {
    LearningPack en = LearningCatalog.loadDefault().pack("en");
    IeltsMistakeTracker.Example oldEx =
        example("2026-12-14", "people thinks", "people think", "согласование");
    IeltsMistakeTracker.Example newEx =
        example("2026-12-15", "people sent", "people be sent", "пассив");
    List<IeltsMistakeImport.Entry> oldEntries =
        IeltsMistakeImport.entries(snapshot(category("SV_AGREEMENT", oldEx)));
    Map<String, Integer> oldCounts = IeltsMistakeImport.counts(oldEntries);

    List<IeltsMistakeImport.Entry> current =
        IeltsMistakeImport.entries(
            snapshot(category("PASSIVE_MISSING_BE", newEx), category("SV_AGREEMENT", oldEx)));
    List<IeltsMistake> deltaMistakes =
        IeltsMistakeImport.mistakes(IeltsMistakeImport.unseen(current, oldCounts));
    List<String> ids = IeltsWordBridge.fromMistakes(deltaMistakes, en);
    assertTrue(ids.contains("en-26"), "passive delta should bring punish");
    assertFalse(ids.contains("en-27"), "old agreement example should not re-import student");
  }

  @Test
  void saturatedRecentListStillCatchesANewRepeatViaCategoryTotal() {
    IeltsMistakeTracker.Example ex =
        example("2026-12-15", "people thinks", "people think", "согласование");
    List<IeltsMistakeTracker.Example> twelve = java.util.Collections.nCopies(12, ex);
    IeltsMistakeTracker.Snapshot oldSnapshot =
        snapshot(
            categoryCount("SV_AGREEMENT", 12, twelve.toArray(new IeltsMistakeTracker.Example[0])));
    List<IeltsMistakeImport.Entry> oldEntries = IeltsMistakeImport.entries(oldSnapshot);
    Map<String, Integer> oldExampleCounts = IeltsMistakeImport.counts(oldEntries);
    Map<String, Integer> oldCategoryCounts = IeltsMistakeImport.categoryCounts(oldSnapshot);
    assertEquals(12, oldExampleCounts.get(oldEntries.get(0).fingerprint()));
    assertEquals(12, oldCategoryCounts.get("SV_AGREEMENT"));

    IeltsMistakeTracker.Snapshot newSnapshot =
        snapshot(
            categoryCount("SV_AGREEMENT", 13, twelve.toArray(new IeltsMistakeTracker.Example[0])));
    assertTrue(
        IeltsMistakeImport.unseen(IeltsMistakeImport.entries(newSnapshot), oldExampleCounts)
            .isEmpty(),
        "fingerprints alone cannot see the repeat after the 12-example cap");

    List<IeltsMistakeImport.Entry> delta =
        IeltsMistakeImport.unseenForSnapshot(newSnapshot, oldExampleCounts, oldCategoryCounts);
    assertEquals(1, delta.size());
    var en = LearningCatalog.loadDefault().pack("en");
    List<String> ids = IeltsWordBridge.fromMistakes(IeltsMistakeImport.mistakes(delta), en);
    assertTrue(ids.contains("en-27"));
    assertTrue(ids.contains("en-28"));
  }

  @Test
  void firstImportWithNoCategoryHistoryDoesNotDuplicateExamples() {
    IeltsMistakeTracker.Example ex =
        example("2026-12-15", "people thinks", "people think", "согласование");
    IeltsMistakeTracker.Snapshot snap = snapshot(categoryCount("SV_AGREEMENT", 20, ex));
    List<IeltsMistakeImport.Entry> delta =
        IeltsMistakeImport.unseenForSnapshot(snap, Map.of(), Map.of());
    assertEquals(1, delta.size());
    assertEquals(20, IeltsMistakeImport.categoryCounts(snap).get("SV_AGREEMENT"));
  }

  @Test
  void unchangedCategoryTotalDoesNotSynthesizeExtraExamples() {
    IeltsMistakeTracker.Example ex =
        example("2026-12-15", "people thinks", "people think", "согласование");
    IeltsMistakeTracker.Snapshot snap = snapshot(categoryCount("SV_AGREEMENT", 5, ex));
    List<IeltsMistakeImport.Entry> entries = IeltsMistakeImport.entries(snap);
    assertTrue(
        IeltsMistakeImport.unseenForSnapshot(
                snap, IeltsMistakeImport.counts(entries), IeltsMistakeImport.categoryCounts(snap))
            .isEmpty());
  }

  @Test
  void nullAndEmptySnapshotsAreSafe() {
    assertTrue(IeltsMistakeImport.entries(null).isEmpty());
    assertTrue(IeltsMistakeImport.entries(snapshot()).isEmpty());
    assertTrue(IeltsMistakeImport.counts(null).isEmpty());
    assertTrue(IeltsMistakeImport.categoryCounts(null).isEmpty());
    assertTrue(IeltsMistakeImport.unseen(null, Map.of("a", 1)).isEmpty());
    assertTrue(IeltsMistakeImport.unseenForSnapshot(null, Map.of(), Map.of()).isEmpty());
    assertTrue(IeltsMistakeImport.mistakes(null).isEmpty());
  }
}
