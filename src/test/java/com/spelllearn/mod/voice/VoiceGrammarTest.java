package com.spelllearn.mod.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class VoiceGrammarTest {
  @Test
  void normalizesGermanNounsAndDedupes() {
    List<String> grammar =
        Voice.normalizeGrammar(List.of("Apfel", " Haus ", "Apfel", "ÜBEN", "", "  "));
    assertEquals(List.of("apfel", "haus", "üben"), grammar);
  }

  @Test
  void handlesNullAndEmptyWordCollections() {
    assertTrue(Voice.normalizeGrammar(null).isEmpty());
    assertTrue(Voice.normalizeGrammar(List.of()).isEmpty());
    assertTrue(Voice.normalizeGrammar(java.util.Arrays.asList(null, " ")).isEmpty());
  }

  @Test
  void joinsMultiWordPhraseTokensForVoiceRecall() {
    List<Voice.Word> words =
        List.of(
            new Voice.Word("mit", 0.0, 0.2, 1.0F, false),
            new Voice.Word("dem", 0.2, 0.4, 1.0F, false),
            new Voice.Word("bus", 0.4, 0.7, 1.0F, false));
    assertEquals("mit dem bus", Voice.joinWords(words));
    assertEquals("", Voice.joinWords(List.of()));
    assertEquals(
        "warte auf den bus",
        Voice.joinWords(
            List.of(
                new Voice.Word("warte", 0.0, 0.3, 0.8F, true),
                new Voice.Word("auf", 0.3, 0.5, 0.8F, true),
                new Voice.Word("den", 0.5, 0.7, 0.8F, true),
                new Voice.Word("bus", 0.7, 0.9, 0.8F, true))));
  }

  @Test
  void computesAverageConfidenceForVoiceGate() {
    assertEquals(0.0F, Voice.averageConfidence(List.of()), 0.0001F);
    assertEquals(
        0.75F,
        Voice.averageConfidence(
            List.of(
                new Voice.Word("mit", 0.0, 0.2, 0.9F, false),
                new Voice.Word("dem", 0.2, 0.4, 0.5F, false),
                new Voice.Word("bus", 0.4, 0.6, 0.85F, false))),
        0.0001F);
  }
}
