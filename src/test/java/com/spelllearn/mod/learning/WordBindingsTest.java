package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.core.WordBindings;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class WordBindingsTest {
  @Test
  void bindsEverySpellInEquippedBookToUniqueWord() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    assertNotNull(pack);
    List<String> book =
        List.of("magic_missile", "firebolt", "heal", "fireball", "shield", "lightning_bolt");
    Map<String, String> bindings =
        WordBindings.chooseBindings(pack, new TrackState(), book, Map.of(), 42L);

    assertEquals(book.size(), bindings.size());
    assertTrue(bindings.keySet().containsAll(book));
    Set<String> words = bindings.values().stream().collect(Collectors.toSet());
    assertEquals(book.size(), words.size(), "each spell must use a different activator word");
    for (String wordId : words) {
      assertNotNull(pack.word(wordId));
      int index = Integer.parseInt(wordId.substring("en-".length()));
      assertTrue(index <= 20, "locked batch word bound before unlock: " + wordId);
    }
  }

  @Test
  void mistakesArePreferredAndPreviousBindingsRotate() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    TrackState state = new TrackState();
    WordEntry healWord = WordBindings.activatorsForSpell(pack, "heal").get(0);
    state.stat(healWord.id()).wrong = 3;
    Map<String, String> first =
        WordBindings.chooseBindings(pack, state, List.of("heal", "fireball"), Map.of(), 7L);
    assertEquals(healWord.id(), first.get("heal"));

    Map<String, String> rotated =
        WordBindings.chooseBindings(pack, new TrackState(), List.of("heal", "fireball"), first, 8L);
    assertFalse(rotated.get("heal").equals(first.get("heal")));
    assertFalse(rotated.get("fireball").equals(first.get("fireball")));
  }

  @Test
  void emptySpellbookClearsBindings() {
    LearningPack pack = LearningCatalog.loadDefault().pack("de");
    Map<String, String> bindings =
        WordBindings.chooseBindings(pack, new TrackState(), List.of(), Map.of("heal", "de-01"), 1L);
    assertTrue(bindings.isEmpty());
  }

  @Test
  void activatorTagsMapToIronSpellFamilies() {
    LearningPack pack = LearningCatalog.loadDefault().pack("en");
    assertTrue(WordBindings.activatorsForSpell(pack, "heal").size() >= 4);
    assertTrue(WordBindings.activatorsForSpell(pack, "burning_dash").size() >= 4);
    assertTrue(WordBindings.preferredTags("fireball").contains("fireball"));
    assertTrue(WordBindings.preferredTags("burning_dash").contains("dash"));
  }

  @Test
  void boundWordLookupAndPrettyNames() {
    Map<String, String> bindings = Map.of("fireball", "en-21", "haste", "en-02");
    assertEquals("fireball", WordBindings.boundSpellForWord(bindings, "en-21"));
    assertEquals("", WordBindings.boundSpellForWord(bindings, "unknown"));
    assertEquals("Burning Dash", WordBindings.prettyName("burning_dash"));
    assertEquals("Fireball", WordBindings.prettyName("irons_spellbooks:fireball"));
    assertEquals("Spell", WordBindings.prettyName(""));
  }
}
