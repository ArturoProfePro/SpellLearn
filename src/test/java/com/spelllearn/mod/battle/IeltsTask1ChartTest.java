package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class IeltsTask1ChartTest {

  @Test
  void allTask1PromptsHaveDecodableBundledChartPngResources() throws IOException {
    List<IeltsOfflineBank.WritingExam> task1 = IeltsOfflineBank.writingExamsByTask("task1");
    assertTrue(task1.size() >= 32, "Expected Task 1 bank with bundled images, got " + task1.size());
    Set<String> resources = new HashSet<>();
    for (IeltsOfflineBank.WritingExam exam : task1) {
      assertFalse(exam.imageResource().isBlank(), "Missing image resource for " + exam.id());
      assertTrue(
          exam.imageResource().startsWith("ielts/charts/") && exam.imageResource().endsWith(".png"),
          "Task 1 chart must be a bundled PNG resource: " + exam.imageResource());
      assertTrue(
          resources.add(exam.imageResource()), "Duplicate chart image: " + exam.imageResource());
      String path = "/assets/spelllearn/" + exam.imageResource();
      try (InputStream in = IeltsTask1ChartTest.class.getResourceAsStream(path)) {
        assertNotNull(in, "Missing bundled chart image: " + path);
        byte[] all = in.readAllBytes();
        assertTrue(all.length >= 1024, "Bundled chart image suspiciously tiny: " + path);
        assertTrue(
            all.length >= 8
                && (all[0] & 0xFF) == 0x89
                && all[1] == 'P'
                && all[2] == 'N'
                && all[3] == 'G',
            "Bundled chart is not a PNG: " + path);
        BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(all));
        assertNotNull(image, "Bundled chart PNG does not decode: " + path);
        assertTrue(image.getWidth() >= 200, "Chart too narrow (" + image.getWidth() + "): " + path);
        assertTrue(
            image.getHeight() >= 100, "Chart too short (" + image.getHeight() + "): " + path);
      }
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
  }
}
