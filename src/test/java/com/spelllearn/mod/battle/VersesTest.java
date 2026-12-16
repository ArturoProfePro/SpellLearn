package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class VersesTest {

  @Test
  void zombieVersesUseFourLinesPerVerse() {
    Verses.Section section = Verses.forMob(new ResourceLocation("minecraft:zombie"), 1, "ru");

    assertNotNull(section);
    assertFalse(section.verses().isEmpty());
    for (List<String> verse : section.verses()) {
      assertEquals(4, verse.size());
      assertFalse(verse.get(0).isBlank());
    }
  }

  @Test
  void unknownMobFallsBackToDefaultVerse() {
    Verses.Section section = Verses.forMob(new ResourceLocation("example:unknown"), 1, "ru");

    assertNotNull(section);
    assertFalse(section.verses().isEmpty());
    assertEquals(4, section.verses().get(0).size());
  }

  @Test
  void germanMobFallsBackToGermanDefaultVerse() {
    Verses.Section section = Verses.forMob(new ResourceLocation("example:unknown"), 1, "de");

    assertNotNull(section);
    assertFalse(section.verses().isEmpty());
    assertEquals(4, section.verses().get(0).size());
  }

  @Test
  void englishVerseGetsLanguagePrefix() {
    Verses.Section section = Verses.forMob(new ResourceLocation("minecraft:zombie"), 1, "en");

    assertNotNull(section);
    assertEquals("en.zombie", section.key());
  }
}
