package com.freestyle.mod.learning.api;

import java.util.List;

/** The theory side of an ACQUIRE track. Theory is content, not a spell effect. */
public record TheoryNode(
    String id,
    String track,
    String title,
    String summary,
    List<String> paragraphs,
    List<String> examples) {
  public TheoryNode {
    paragraphs = List.copyOf(paragraphs);
    examples = List.copyOf(examples);
  }
}
