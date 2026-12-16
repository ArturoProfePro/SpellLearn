package com.spelllearn.mod.learning.api;

import java.util.List;

/** The theory side of an ACQUIRE track. Theory is content, not a spell effect. */
public record TheoryNode(
    String id,
    String track,
    String title,
    String summary,
    List<String> paragraphs,
    List<String> examples,
    List<String> prerequisites,
    String practiceWordId) {
  public TheoryNode {
    paragraphs = List.copyOf(paragraphs);
    examples = List.copyOf(examples);
    prerequisites = prerequisites == null ? List.of() : List.copyOf(prerequisites);
    practiceWordId = practiceWordId == null ? "" : practiceWordId;
  }

  public TheoryNode(
      String id,
      String track,
      String title,
      String summary,
      List<String> paragraphs,
      List<String> examples,
      List<String> prerequisites) {
    this(id, track, title, summary, paragraphs, examples, prerequisites, "");
  }

  public TheoryNode(
      String id,
      String track,
      String title,
      String summary,
      List<String> paragraphs,
      List<String> examples) {
    this(id, track, title, summary, paragraphs, examples, List.of(), "");
  }
}
