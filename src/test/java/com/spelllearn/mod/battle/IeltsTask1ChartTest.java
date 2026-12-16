package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class IeltsTask1ChartTest {

  @Test
  void allTask1PromptsResolveToValidChartSpecs() {
    List<IeltsOfflineBank.WritingExam> task1 = IeltsOfflineBank.writingExamsByTask("task1");
    assertEquals(18, task1.size());
    for (IeltsOfflineBank.WritingExam exam : task1) {
      IeltsTask1Chart.Spec spec = IeltsTask1Chart.forPrompt(exam.id());
      assertNotNull(spec, "Expected visual chart spec for " + exam.id());
      assertFalse(spec.title().isBlank(), "Missing title for " + exam.id());
      assertValidSpec(exam.id(), spec);
    }
  }

  @Test
  void stripDataBlockRemovesTextTableButPreservesQuestion() {
    List<IeltsOfflineBank.WritingExam> task1 = IeltsOfflineBank.writingExamsByTask("task1");
    for (IeltsOfflineBank.WritingExam exam : task1) {
      String stripped = IeltsTask1Chart.stripDataBlock(exam.prompt());
      assertFalse(stripped.isBlank());
      assertFalse(stripped.contains("DATA ("), "DATA block remained in " + exam.id());
      assertTrue(stripped.length() >= 35, "Prompt stripped too aggressively for " + exam.id());
    }

    String t2 = "Some people think art is essential. Discuss both views.";
    assertEquals(t2, IeltsTask1Chart.stripDataBlock(t2));
    assertNull(IeltsTask1Chart.forPrompt("t2-01"));
  }

  @Test
  void pieChartsSumToApproximately100Percent() {
    checkPieSum(IeltsTask1Chart.forPrompt("t1-18").pies().get(0), "t1-18");
    for (IeltsTask1Chart.PieData pd : IeltsTask1Chart.forPrompt("t1-17").pies()) {
      checkPieSum(pd, "t1-17:" + pd.title());
    }
    IeltsTask1Chart.Spec pieSub = IeltsTask1Chart.forPrompt("t1-12").subCharts().get(1);
    checkPieSum(pieSub.pies().get(0), "t1-12");
  }

  private static void checkPieSum(IeltsTask1Chart.PieData pie, String label) {
    double sum = 0.0;
    for (IeltsTask1Chart.PieSlice sl : pie.slices()) {
      assertTrue(sl.value() > 0.0, "Non-positive slice in " + label);
      sum += sl.value();
    }
    assertTrue(Math.abs(sum - 100.0) <= 0.5, "Pie sum != 100 for " + label + ": " + sum);
  }

  private static void assertValidSpec(String id, IeltsTask1Chart.Spec spec) {
    switch (spec.kind()) {
      case BAR, LINE, HBAR -> {
        assertFalse(spec.categories().isEmpty(), "Empty categories for " + id);
        assertFalse(spec.series().isEmpty(), "Empty series for " + id);
        for (IeltsTask1Chart.Series s : spec.series()) {
          assertEquals(
              spec.categories().size(),
              s.values().length,
              "Mismatched values length for " + id + " / " + s.name());
        }
      }
      case PIE -> {
        assertEquals(1, spec.pies().size(), "Expected 1 pie for " + id);
        assertFalse(spec.pies().get(0).slices().isEmpty());
      }
      case MULTI_PIE -> assertTrue(spec.pies().size() >= 2, "Expected >=2 pies for " + id);
      case TABLE -> {
        assertTrue(spec.tableHeaders().size() >= 3, "Missing table headers for " + id);
        assertFalse(spec.tableRows().isEmpty(), "Missing table rows for " + id);
      }
      case PROCESS -> {
        assertFalse(spec.processNodes().isEmpty(), "Missing process nodes for " + id);
        assertFalse(spec.processEdges().isEmpty(), "Missing process edges for " + id);
      }
      case MAP_COMPARE -> assertEquals(2, spec.mapPanels().size(), "Expected 2 maps for " + id);
      case COMPOSITE -> {
        assertTrue(spec.subCharts().size() >= 2, "Expected >=2 subcharts for " + id);
        for (IeltsTask1Chart.Spec sub : spec.subCharts()) {
          assertValidSpec(id + ":" + sub.title(), sub);
        }
      }
    }
  }
}
