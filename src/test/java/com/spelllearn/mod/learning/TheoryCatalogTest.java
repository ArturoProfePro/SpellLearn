package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.TheoryNode;
import com.spelllearn.mod.learning.content.TheoryCatalog;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TheoryCatalogTest {
  @Test
  void germanTheoryLoadsWithContent() {
    TheoryCatalog catalog = TheoryCatalog.loadDefault();
    List<TheoryNode> nodes = catalog.forTrack("de");
    assertTrue(nodes.size() >= 12);
    for (TheoryNode node : nodes) {
      assertFalse(node.id().isBlank());
      assertFalse(node.title().isBlank());
      assertFalse(node.summary().isBlank());
      assertFalse(node.paragraphs().isEmpty());
      assertFalse(node.examples().isEmpty());
      assertNotNull(node.prerequisites());
    }
  }

  @Test
  void germanTheoryHasBranchesAndValidAcyclicPrerequisites() {
    TheoryCatalog catalog = TheoryCatalog.loadDefault();
    List<TheoryNode> nodes = catalog.forTrack("de");
    Map<String, TheoryNode> byId = new HashMap<>();
    for (TheoryNode node : nodes) {
      assertNull(byId.put(node.id(), node), "duplicate theory id " + node.id());
    }

    for (TheoryNode node : nodes) {
      for (String prerequisite : node.prerequisites()) {
        assertTrue(
            byId.containsKey(prerequisite),
            node.id() + " has unknown prerequisite " + prerequisite);
        assertFalse(prerequisite.equals(node.id()), node.id() + " depends on itself");
      }
    }
    for (TheoryNode node : nodes) {
      assertAcyclic(node, byId, new HashSet<>(), new HashSet<>());
    }

    TheoryNode artikel = catalog.find("de", "de-artikel");
    assertNotNull(artikel);
    assertTrue(artikel.prerequisites().isEmpty());
    assertTrue(byId.get("de-faelle").prerequisites().contains("de-artikel"));
    assertTrue(byId.get("de-wortstellung").prerequisites().contains("de-artikel"));
    assertTrue(byId.get("de-praepositionen").prerequisites().contains("de-faelle"));
    assertTrue(byId.get("de-verben").prerequisites().contains("de-wortstellung"));
    assertTrue(byId.get("de-adjektiv").prerequisites().contains("de-faelle"));
    assertTrue(byId.get("de-adjektiv").prerequisites().contains("de-artikel"));
    assertTrue(byId.get("de-praefixe").prerequisites().contains("de-verben"));
    assertEquals("de-37", byId.get("de-adjektiv").practiceWordId());
    assertEquals("de-33", byId.get("de-praefixe").practiceWordId());
    assertTrue(byId.get("de-fragen").prerequisites().contains("de-wortstellung"));
    assertTrue(byId.get("de-komparativ").prerequisites().contains("de-adjektiv"));
    assertEquals("de-15", byId.get("de-fragen").practiceWordId());
    assertEquals("de-26", byId.get("de-komparativ").practiceWordId());
    assertNull(catalog.find("de", "missing-node"));

    var dePack = com.spelllearn.mod.learning.content.LearningCatalog.loadDefault().pack("de");
    assertNotNull(dePack);
    for (TheoryNode node : nodes) {
      assertFalse(node.practiceWordId().isBlank(), node.id() + " needs guided practice word");
      assertNotNull(dePack.word(node.practiceWordId()), node.id() + " practice word must exist");
    }
  }

  private static void assertAcyclic(
      TheoryNode node, Map<String, TheoryNode> byId, Set<String> visiting, Set<String> visited) {
    if (visited.contains(node.id())) {
      return;
    }
    assertTrue(visiting.add(node.id()), "cycle at " + node.id());
    for (String prerequisite : node.prerequisites()) {
      assertAcyclic(byId.get(prerequisite), byId, visiting, visited);
    }
    visiting.remove(node.id());
    visited.add(node.id());
    assertEquals(byId.get(node.id()).id(), node.id());
  }

  @Test
  void englishTrackHasNoForcedTheory() {
    TheoryCatalog catalog = TheoryCatalog.loadDefault();
    assertTrue(catalog.forTrack("en").isEmpty());
  }
}
