package com.freestyle.mod.voice;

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
}
