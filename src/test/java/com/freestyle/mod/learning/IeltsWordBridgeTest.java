package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.freestyle.mod.learning.adapter.ielts.IeltsWordBridge;
import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.content.LearningCatalog;
import java.util.List;
import org.junit.jupiter.api.Test;

class IeltsWordBridgeTest {
  @Test
  void misspelledEnvironmentMapsToEnvironmentWord() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack en = catalog.pack("en");
    List<String> ids = IeltsWordBridge.fromText("i wrote enviroment and sociaty in my essay", en);
    assertTrue(ids.contains("en-01"), "environment should match");
  }

  @Test
  void exactWordsAndPunctuationAreHandled() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack en = catalog.pack("en");
    List<String> ids = IeltsWordBridge.fromText("Environment, business! friend?", en);
    assertTrue(ids.contains("en-01"));
    assertTrue(ids.contains("en-04"));
    assertTrue(ids.contains("en-15"));
  }

  @Test
  void shortWordsDoNotUseLargeEditDistance() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    LearningPack de = catalog.pack("de");
    List<String> ids = IeltsWordBridge.fromText("Apfel Haus", de);
    assertEquals(2, ids.size());
    assertTrue(ids.contains("de-01"));
    assertTrue(ids.contains("de-02"));
  }
}
