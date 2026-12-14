package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.api.TheoryNode;
import com.freestyle.mod.learning.content.TheoryCatalog;
import java.util.List;
import org.junit.jupiter.api.Test;

class TheoryCatalogTest {
  @Test
  void germanTheoryLoadsWithContent() {
    TheoryCatalog catalog = TheoryCatalog.loadDefault();
    List<TheoryNode> nodes = catalog.forTrack("de");
    assertTrue(nodes.size() >= 4);
    for (TheoryNode node : nodes) {
      assertFalse(node.id().isBlank());
      assertFalse(node.title().isBlank());
      assertFalse(node.summary().isBlank());
      assertFalse(node.paragraphs().isEmpty());
      assertFalse(node.examples().isEmpty());
    }
  }

  @Test
  void englishTrackHasNoForcedTheory() {
    TheoryCatalog catalog = TheoryCatalog.loadDefault();
    assertTrue(catalog.forTrack("en").isEmpty());
  }
}
