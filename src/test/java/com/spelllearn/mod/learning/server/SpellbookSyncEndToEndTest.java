package com.spelllearn.mod.learning.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.core.WordBindings;
import com.spelllearn.mod.learning.net.LearningNet;
import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

/**
 * End-to-end spellbook path: equipped Iron's Spells container NBT -> parsed book signature ->
 * server spell levels/bindings -> Sync packet -> client Grimoire data.
 */
class SpellbookSyncEndToEndTest {
  private static CompoundTag container(
      String firstId, int firstLevel, String secondId, int secondLevel) {
    CompoundTag container = new CompoundTag();
    container.putInt("maxSpells", 5);
    container.putBoolean("mustEquip", true);
    container.putBoolean("spellWheel", true);
    container.putBoolean("improved", false);
    ListTag data = new ListTag();
    // Deliberately out of index order like a real edited book.
    CompoundTag second = new CompoundTag();
    second.putString("id", secondId);
    second.putInt("level", secondLevel);
    second.putInt("index", 1);
    second.putBoolean("locked", false);
    data.add(second);
    CompoundTag first = new CompoundTag();
    first.putString("id", firstId);
    first.putInt("level", firstLevel);
    first.putInt("index", 0);
    first.putBoolean("locked", false);
    data.add(first);
    container.put("data", data);
    return container;
  }

  @Test
  void equippedBookFlowsThroughSyncPayloadToClientSpellLevelsAndBindings() {
    CompoundTag tag = new CompoundTag();
    tag.put(
        "irons_spellbooks:spell_container",
        container("irons_spellbooks:magic_missile", 1, "irons_spellbooks:firebolt", 2));

    List<IronSpellsBridge.BookSpell> spells = IronSpellsBridge.parseSpellsFromTag(tag);
    assertEquals(
        List.of("magic_missile", "firebolt"),
        spells.stream().map(IronSpellsBridge.BookSpell::id).toList());
    assertEquals(1, spells.get(0).level());
    assertEquals(2, spells.get(1).level());

    IronSpellsBridge.BookSnapshot book =
        new IronSpellsBridge.BookSnapshot(null, "spellbook", spells);
    String signature = IronSpellsBridge.signature(book);
    assertNotEquals("", signature, "equipping a book must differ from the empty signature");
    assertEquals("spellbook|magic_missile:1|firebolt:2", signature);

    LearningPack en = LearningCatalog.loadDefault().pack("en");
    assertNotNull(en);
    TrackState state = new TrackState();
    Map<String, String> bindings =
        WordBindings.chooseBindings(en, state, book.spellIds(), Map.of(), 42L);
    state.spellBindings = new LinkedHashMap<>(bindings);
    Map<String, Integer> levels = new LinkedHashMap<>();
    for (IronSpellsBridge.BookSpell spell : spells) {
      levels.put(spell.id(), spell.level());
    }

    LearningNet.TrackView view =
        new LearningNet.TrackView(
            "en", "English", "en", "en-01", "окружающая среда", "prospect", 4);
    LearningNet.Sync sync =
        new LearningNet.Sync(List.of(view), "en", "en", false, levels, bindings, 0);
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    sync.write(buf);
    LearningNet.Sync decoded = LearningNet.Sync.read(buf);

    assertEquals(2, decoded.spellLevels().size());
    assertEquals(1, decoded.spellLevels().get("magic_missile"));
    assertEquals(2, decoded.spellLevels().get("firebolt"));
    assertEquals(2, decoded.spellBindings().size());
    assertTrue(decoded.spellBindings().keySet().containsAll(List.of("magic_missile", "firebolt")));
    for (String wordId : decoded.spellBindings().values()) {
      assertNotNull(en.word(wordId), "bound word must exist in the active track");
    }
  }

  @Test
  void legacyContainerWorksAndEmptyBookClearsSignature() {
    CompoundTag legacy = new CompoundTag();
    legacy.put(
        "ISB_Spells", container("irons_spellbooks:magic_missile", 3, "irons_spellbooks:heal", 1));
    List<IronSpellsBridge.BookSpell> spells = IronSpellsBridge.parseSpellsFromTag(legacy);
    assertEquals(
        List.of("magic_missile", "heal"),
        spells.stream().map(IronSpellsBridge.BookSpell::id).toList());
    assertEquals(3, spells.get(0).level());

    assertEquals("", IronSpellsBridge.signature(null));
    IronSpellsBridge.BookSnapshot emptyBook =
        new IronSpellsBridge.BookSnapshot(null, "spellbook", List.of());
    assertEquals("", IronSpellsBridge.signature(emptyBook));
    assertTrue(IronSpellsBridge.parseSpellsFromTag(new CompoundTag()).isEmpty());
  }
}
