package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.TheoryNode;
import com.spelllearn.mod.learning.core.TheoryProgress;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TheoryProgressTest {
  private static TheoryNode node(String id, String... prerequisites) {
    return new TheoryNode(
        id,
        "de",
        "Title " + id,
        "Summary",
        List.of("Paragraph"),
        List.of("Example"),
        List.of(prerequisites));
  }

  @Test
  void nodeUnlocksOnlyWhenAllPrerequisitesAreDone() {
    TheoryNode artikel = node("a");
    TheoryNode faelle = node("b", "a");
    TheoryNode mixed = node("c", "a", "b");
    Set<String> done = new HashSet<>();

    assertTrue(TheoryProgress.isUnlocked(artikel, done));
    assertFalse(TheoryProgress.isUnlocked(faelle, done));
    assertEquals(List.of("a"), TheoryProgress.missingPrerequisites(faelle, done));

    done.add("a");
    assertTrue(TheoryProgress.isUnlocked(faelle, done));
    assertTrue(TheoryProgress.isDone(artikel, done));
    assertFalse(TheoryProgress.isUnlocked(mixed, done));
    assertEquals(List.of("b"), TheoryProgress.missingPrerequisites(mixed, done));

    done.add("b");
    assertTrue(TheoryProgress.isUnlocked(mixed, done));
  }

  @Test
  void completedCountIgnoresUnknownIdsAndNulls() {
    List<TheoryNode> nodes = List.of(node("a"), node("b", "a"));
    Set<String> done = new HashSet<>(Set.of("a", "stale"));
    assertEquals(1, TheoryProgress.completedCount(nodes, done));
    assertEquals(0, TheoryProgress.completedCount(nodes, null));
    assertEquals(0, TheoryProgress.completedCount(null, done));
  }

  @Test
  void reopeningRemovesTransitiveDependentsOnly() {
    TheoryNode root = node("root");
    TheoryNode child = node("child", "root");
    TheoryNode grandchild = node("grandchild", "child");
    TheoryNode sibling = node("sibling");
    List<TheoryNode> nodes = List.of(root, child, grandchild, sibling);
    Set<String> done = new HashSet<>(Set.of("root", "child", "grandchild", "sibling"));

    assertTrue(TheoryProgress.removeWithDependents(nodes, done, "root"));
    assertEquals(Set.of("sibling"), done);
    assertFalse(TheoryProgress.removeWithDependents(nodes, done, "root"));

    done.add("root");
    done.add("child");
    done.add("grandchild");
    assertTrue(TheoryProgress.removeWithDependents(nodes, done, "child"));
    assertEquals(Set.of("root", "sibling"), done);
  }

  @Test
  void recommendedIndexPicksNextUnlockedUnfinishedNodeThenFallbacks() {
    TheoryNode artikel = node("a");
    TheoryNode faelle = node("b", "a");
    TheoryNode praep = node("c", "b");
    List<TheoryNode> nodes = List.of(artikel, faelle, praep);

    assertEquals(0, TheoryProgress.recommendedIndex(nodes, Set.of()));
    assertEquals(1, TheoryProgress.recommendedIndex(nodes, Set.of("a")));
    assertEquals(2, TheoryProgress.recommendedIndex(nodes, Set.of("a", "b")));
    assertEquals(0, TheoryProgress.recommendedIndex(nodes, Set.of("a", "b", "c")));
    assertEquals(1, TheoryProgress.recommendedIndex(nodes, Set.of("a", "c")), "skips done nodes");
    assertEquals(-1, TheoryProgress.recommendedIndex(List.of(), Set.of()));
    assertEquals(-1, TheoryProgress.recommendedIndex(null, Set.of()));
  }

  @Test
  void nullSafety() {
    assertFalse(TheoryProgress.isUnlocked(null, Set.of()));
    assertFalse(TheoryProgress.isDone(node("a"), null));
    assertFalse(TheoryProgress.removeWithDependents(List.of(node("a")), null, "a"));
    assertFalse(TheoryProgress.removeWithDependents(List.of(node("a")), Set.of("a"), null));
  }
}
