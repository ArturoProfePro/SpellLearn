package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.net.LearningNet;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LearningContentInvariantsTest {
  @Test
  void packIdsWordsAndSpellsAreUniqueAndValid() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    Set<String> trackIds = new HashSet<>();
    Set<String> knownTags =
        Set.of(
            "dash",
            "haste",
            "prospect",
            "heal",
            "shield",
            "fireball",
            "frost",
            "leap",
            "lightning",
            "veil",
            "lumen",
            "strength",
            "tide");

    for (LearningPack pack : catalog.packs()) {
      assertTrue(trackIds.add(pack.id()), "duplicate track id " + pack.id());
      assertFalse(pack.title().isBlank());
      assertFalse(pack.language().isBlank());
      assertTrue(pack.words().size() >= 10, pack.id() + " is too small");

      Set<String> wordIds = new HashSet<>();
      Set<String> words = new HashSet<>();
      for (WordEntry word : pack.words()) {
        assertTrue(wordIds.add(word.id()), "duplicate word id " + word.id());
        assertTrue(words.add(word.word()), "duplicate answer " + word.word());
        assertFalse(word.prompt().isBlank(), "missing prompt " + word.id());
        assertFalse(word.example().isBlank(), "missing example " + word.id());
        assertTrue(knownTags.contains(word.spell()), "unknown word tag " + word.spell());
      }
    }
    assertTrue(trackIds.contains("en"));
    assertTrue(trackIds.contains("de"));
  }

  @Test
  void allWordsCanProduceAValidDailyChoice() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    for (LearningPack pack : catalog.packs()) {
      TrackState state = new TrackState();
      for (int i = 0; i < 30; i++) {
        var word =
            com.spelllearn.mod.learning.core.WordPlanner.choose(
                pack,
                state,
                java.util.UUID.nameUUIDFromBytes((pack.id() + i).getBytes()),
                10_000L + i);
        assertNotNull(word, pack.id());
        state.wordId = "";
      }
    }
  }

  @Test
  void clientTrackViewNeverContainsTheAnswer() {
    Set<String> fields = new HashSet<>();
    for (RecordComponent component : LearningNet.TrackView.class.getRecordComponents()) {
      fields.add(component.getName().toLowerCase());
    }
    assertTrue(fields.contains("prompt"));
    assertFalse(fields.contains("word"));
    assertFalse(fields.contains("answer"));
    assertFalse(fields.contains("answerkey"));
    assertTrue(fields.containsAll(Arrays.asList("track", "wordid", "spell", "charges")));
  }

  @Test
  void trackStartsWithThreeCharges() {
    assertEquals(3, new TrackState().charges);
  }

  @Test
  void errorCategoryTagsAreCanonicalAndKnown() {
    Set<String> known =
        Set.of(
            "PASSIVE_MISSING_BE",
            "SV_AGREEMENT",
            "ARTICLE_A_AN",
            "SPELLING",
            "TENSE_ASPECT",
            "GERUND_INFINITIVE",
            "WORD_CHOICE",
            "LINKING_COHESION",
            "TASK_ACHIEVEMENT",
            "PRONUNCIATION",
            "WORD_STRESS",
            "FLUENCY_PAUSE",
            "OTHER");
    LearningPack en = LearningCatalog.loadDefault().pack("en");
    assertNotNull(en);
    int tagged = 0;
    for (WordEntry word : en.words()) {
      for (String category : word.errorCategories()) {
        tagged++;
        assertTrue(known.contains(category), word.id() + " has unknown category " + category);
        assertEquals(category.toUpperCase(java.util.Locale.ROOT), category);
      }
    }
    assertTrue(tagged >= 10, "English pack should link grammar categories to words");
    assertEquals(160, en.words().size());
    assertEquals(160, LearningCatalog.loadDefault().pack("de").words().size());
    assertEquals(0, en.words().size() % com.spelllearn.mod.learning.core.WordPlanner.BATCH_SIZE);
    assertEquals(0, LearningCatalog.loadDefault().pack("de").words().size() % 20);
    WordEntry according = en.word("en-32");
    assertNotNull(according);
    assertTrue(according.accept().contains("according to"));
    WordEntry instance = en.word("en-34");
    assertNotNull(instance);
    assertTrue(instance.accept().contains("for instance"));
    var de = LearningCatalog.loadDefault().pack("de");
    assertNotNull(de);
    assertEquals("der Apfel", de.word("de-01").word());
    assertEquals("яблоко", de.word("de-01").prompt());
    assertTrue(de.word("de-28").accept().contains("ich habe gelernt"));
  }

  @Test
  void everyWordTagPoolHasBalancedAtLeastFourActivatorsInBothPacks() {
    LearningCatalog catalog = LearningCatalog.loadDefault();
    List<String> tags =
        List.of(
            "dash",
            "haste",
            "prospect",
            "heal",
            "shield",
            "fireball",
            "frost",
            "leap",
            "lightning",
            "veil",
            "lumen",
            "strength",
            "tide");
    for (String track : List.of("en", "de")) {
      LearningPack pack = catalog.pack(track);
      assertNotNull(pack);
      long min = Long.MAX_VALUE;
      long max = 0;
      for (String tag : tags) {
        long count = pack.words().stream().filter(word -> tag.equals(word.spell())).count();
        assertTrue(count >= 4L, track + " tag " + tag + " needs at least 4 activator words");
        min = Math.min(min, count);
        max = Math.max(max, count);
      }
      assertTrue(
          max - min <= 1L, track + " spell activator tags must stay balanced: " + min + "/" + max);
    }
  }
}
