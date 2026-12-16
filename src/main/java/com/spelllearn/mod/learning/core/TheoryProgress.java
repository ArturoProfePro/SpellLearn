package com.spelllearn.mod.learning.core;

import com.spelllearn.mod.learning.api.TheoryNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure rules for the optional quest-book progression of theory nodes.
 *
 * <p>Theory completion is guidance only: it never gates vocabulary practice or spells.
 */
public final class TheoryProgress {
  private TheoryProgress() {}

  public static boolean isDone(TheoryNode node, Set<String> done) {
    return node != null && done != null && done.contains(node.id());
  }

  public static List<String> missingPrerequisites(TheoryNode node, Set<String> done) {
    if (node == null) {
      return List.of();
    }
    List<String> missing = new ArrayList<>();
    for (String prerequisite : node.prerequisites()) {
      if (done == null || !done.contains(prerequisite)) {
        missing.add(prerequisite);
      }
    }
    return List.copyOf(missing);
  }

  public static boolean isUnlocked(TheoryNode node, Set<String> done) {
    return node != null && missingPrerequisites(node, done).isEmpty();
  }

  public static int completedCount(List<TheoryNode> nodes, Set<String> done) {
    if (nodes == null || done == null) {
      return 0;
    }
    int count = 0;
    for (TheoryNode node : nodes) {
      if (done.contains(node.id())) {
        count++;
      }
    }
    return count;
  }

  /**
   * Quest-book suggestion for the next theme: first unfinished unlocked node, then first unfinished
   * node if everything available is done, otherwise the first node.
   */
  public static int recommendedIndex(List<TheoryNode> nodes, Set<String> done) {
    if (nodes == null || nodes.isEmpty()) {
      return -1;
    }
    for (int i = 0; i < nodes.size(); i++) {
      TheoryNode node = nodes.get(i);
      if (!isDone(node, done) && isUnlocked(node, done)) {
        return i;
      }
    }
    for (int i = 0; i < nodes.size(); i++) {
      if (!isDone(nodes.get(i), done)) {
        return i;
      }
    }
    return 0;
  }

  /**
   * Removes a node and every transitive dependent, so quest-book progress never keeps a completed
   * branch whose prerequisite was reopened.
   */
  public static boolean removeWithDependents(
      List<TheoryNode> nodes, Set<String> done, String nodeId) {
    if (nodes == null || done == null || nodeId == null || !done.contains(nodeId)) {
      return false;
    }
    Set<String> remove = new LinkedHashSet<>();
    remove.add(nodeId);
    boolean changed = true;
    while (changed) {
      changed = false;
      for (TheoryNode node : nodes) {
        if (remove.contains(node.id())) {
          continue;
        }
        for (String prerequisite : node.prerequisites()) {
          if (remove.contains(prerequisite)) {
            remove.add(node.id());
            changed = true;
            break;
          }
        }
      }
    }
    return done.removeAll(remove);
  }
}
