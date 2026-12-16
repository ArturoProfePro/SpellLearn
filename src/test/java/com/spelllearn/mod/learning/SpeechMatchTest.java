package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.core.SpeechMatch;
import java.util.List;
import org.junit.jupiter.api.Test;

class SpeechMatchTest {
  @Test
  void normalizesUmlautsSharpSAndPunctuation() {
    assertEquals("ueben fuer strasse", SpeechMatch.normalize("Üben, für Straße!"));
    assertEquals(List.of("der", "apfel", "ist", "rot"), SpeechMatch.tokens("Der Apfel ist rot."));
    assertEquals(List.of(), SpeechMatch.tokens("... !"));
  }

  @Test
  void computesShareOfTargetTokensRecognized() {
    assertEquals(
        1.0F,
        SpeechMatch.matchRatio("Gestern bin ich aufgestanden", "Gestern bin ich aufgestanden."),
        0.0001F);
    assertEquals(
        0.5F, SpeechMatch.matchRatio("gestern ich", "Gestern bin ich aufgestanden"), 0.0001F);
    assertEquals(0.0F, SpeechMatch.matchRatio("", "Gestern bin ich aufgestanden"), 0.0001F);
    assertEquals(0.0F, SpeechMatch.matchRatio("etwas", ""), 0.0001F);
    assertEquals(0.0F, SpeechMatch.matchRatio("ganz anderes", "Gestern bin ich"), 0.0001F);
  }

  @Test
  void reportsMissingTargetTokensAndHandlesDuplicates() {
    assertEquals(
        List.of("bin", "aufgestanden"),
        SpeechMatch.missingTokens("Gestern ich", "Gestern bin ich aufgestanden"));
    assertEquals(0.5F, SpeechMatch.matchRatio("sehr sehr", "sehr gut"), 0.0001F);
    assertTrue(SpeechMatch.matchRatio("Übung", "Uebung") >= 1.0F);
  }
}
