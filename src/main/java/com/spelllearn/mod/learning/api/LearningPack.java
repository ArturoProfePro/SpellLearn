package com.spelllearn.mod.learning.api;

import java.util.List;

/** A language pack: a stable track id plus its vocabulary. */
public record LearningPack(String id, String title, String language, List<WordEntry> words) {
  public LearningPack {
    words = List.copyOf(words);
  }

  public WordEntry word(String wordId) {
    for (WordEntry word : this.words) {
      if (word.id().equals(wordId)) {
        return word;
      }
    }
    return null;
  }
}
