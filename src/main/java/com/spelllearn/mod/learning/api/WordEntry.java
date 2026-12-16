package com.spelllearn.mod.learning.api;

import java.util.List;

/**
 * A single vocabulary item in a learning pack. The word itself is never shown before a successful
 * recall; only the prompt is sent to the client.
 *
 * <p>{@code errorCategories} optionally links the word to normalized IELTS mistake categories (for
 * example {@code PASSIVE_MISSING_BE} or {@code LINKING_COHESION}). The learning layer stays
 * IELTS-agnostic: it only stores uppercase tags, while the adapter decides how to use them.
 */
public record WordEntry(
    String id,
    String word,
    String prompt,
    String example,
    String spell,
    List<String> errorCategories,
    List<String> accept) {
  public WordEntry {
    errorCategories = errorCategories == null ? List.of() : List.copyOf(errorCategories);
    accept = accept == null ? List.of() : List.copyOf(accept);
  }

  public WordEntry(
      String id,
      String word,
      String prompt,
      String example,
      String spell,
      List<String> errorCategories) {
    this(id, word, prompt, example, spell, errorCategories, List.of());
  }

  public WordEntry(String id, String word, String prompt, String example, String spell) {
    this(id, word, prompt, example, spell, List.of(), List.of());
  }

  public boolean matchesErrorCategory(String normalizedCategory) {
    if (normalizedCategory == null || normalizedCategory.isBlank()) {
      return false;
    }
    for (String category : this.errorCategories) {
      if (category.equalsIgnoreCase(normalizedCategory)) {
        return true;
      }
    }
    return false;
  }
}
