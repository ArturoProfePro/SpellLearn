package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class LangTest {

  @Test
  void detectsRussianLocales() {
    assertEquals(Lang.RU, Lang.of("ru"));
    assertEquals(Lang.RU, Lang.of("ru_ru"));
    assertEquals(Lang.RU, Lang.of("RU"));
  }

  @Test
  void detectsGermanLocales() {
    assertEquals(Lang.DE, Lang.of("de"));
    assertEquals(Lang.DE, Lang.of("de_de"));
    assertEquals(Lang.DE, Lang.of("DE"));
  }

  @Test
  void fallsBackToEnglish() {
    assertEquals(Lang.EN, Lang.of(null));
    assertEquals(Lang.EN, Lang.of("en_us"));
    assertEquals(Lang.EN, Lang.of("fr_fr"));
  }
}
