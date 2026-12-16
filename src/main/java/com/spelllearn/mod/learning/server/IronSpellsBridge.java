package com.spelllearn.mod.learning.server;

import com.spelllearn.mod.SpellLearnMod;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

/**
 * Reflection bridge to Iron's Spells 'n Spellbooks. No compile-time dependency is needed: if the
 * mod is missing, all operations fail safely and the learning loop stays usable.
 */
final class IronSpellsBridge {
  private static final String CONTAINER_KEY = "irons_spellbooks:spell_container";
  private static final String LEGACY_CONTAINER_KEY = "ISB_Spells";
  private static final String NAMESPACE = "irons_spellbooks";

  private IronSpellsBridge() {}

  record BookSpell(String id, int level) {}

  record BookSnapshot(ItemStack stack, String castingSlot, List<BookSpell> spells) {
    int levelOf(String spellId) {
      for (BookSpell spell : this.spells) {
        if (spell.id().equals(spellId)) {
          return spell.level();
        }
      }
      return 0;
    }

    List<String> spellIds() {
      List<String> out = new ArrayList<>();
      for (BookSpell spell : this.spells) {
        out.add(spell.id());
      }
      return List.copyOf(out);
    }
  }

  enum CastOutcome {
    SUCCESS,
    NOT_CASTING,
    UNKNOWN_SPELL,
    UNAVAILABLE,
    FAILED
  }

  static boolean available() {
    try {
      Class.forName("io.redspace.ironsspellbooks.api.registry.SpellRegistry");
      return true;
    } catch (Throwable ignored) {
      return false;
    }
  }

  static Optional<BookSnapshot> equippedBook(ServerPlayer player) {
    if (player == null || !available()) {
      return Optional.empty();
    }
    ItemStack book = findInCurios(player);
    String slot = "spellbook";
    if (book == null) {
      ItemStack main = player.getMainHandItem();
      if (isSpellbook(main)) {
        book = main;
        slot = "mainhand";
      }
    }
    if (book == null) {
      ItemStack off = player.getOffhandItem();
      if (isSpellbook(off)) {
        book = off;
        slot = "offhand";
      }
    }
    if (book == null) {
      for (ItemStack stack : player.getInventory().items) {
        if (isSpellbook(stack)) {
          book = stack;
          slot = "inventory";
          break;
        }
      }
    }
    if (book == null) {
      return Optional.empty();
    }
    List<BookSpell> spells = parseSpells(book);
    if (spells.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(new BookSnapshot(book, slot, spells));
  }

  static CastOutcome cast(ServerPlayer player, BookSnapshot book, String spellId, int spellLevel) {
    if (player == null || book == null || spellId == null || spellId.isBlank()) {
      return CastOutcome.FAILED;
    }
    try {
      Class<?> registry = Class.forName("io.redspace.ironsspellbooks.api.registry.SpellRegistry");
      Method getSpell = registry.getMethod("getSpell", ResourceLocation.class);
      ResourceLocation key = new ResourceLocation(NAMESPACE, shortId(spellId));
      Object spell = getSpell.invoke(null, key);
      if (spell == null) {
        return CastOutcome.UNKNOWN_SPELL;
      }
      Method getId = spell.getClass().getMethod("getSpellId");
      Object id = getId.invoke(spell);
      if (!(id instanceof String spellKey)
          || spellKey.isBlank()
          || "none".equalsIgnoreCase(spellKey)) {
        return CastOutcome.UNKNOWN_SPELL;
      }
      Class<?> magicDataClass = Class.forName("io.redspace.ironsspellbooks.api.magic.MagicData");
      Object magicData =
          magicDataClass.getMethod("getPlayerMagicData", LivingEntity.class).invoke(null, player);
      if (magicData != null
          && Boolean.TRUE.equals(magicDataClass.getMethod("isCasting").invoke(magicData))) {
        return CastOutcome.NOT_CASTING;
      }
      Class<?> spellBaseClass =
          Class.forName("io.redspace.ironsspellbooks.api.spells.AbstractSpell");
      Class<?> castSourceClass = Class.forName("io.redspace.ironsspellbooks.api.spells.CastSource");
      Object source = enumConstant(castSourceClass, "SPELLBOOK");
      if (source == null) {
        return CastOutcome.UNAVAILABLE;
      }
      Method attempt =
          spellBaseClass.getMethod(
              "attemptInitiateCast",
              ItemStack.class,
              int.class,
              Level.class,
              Player.class,
              castSourceClass,
              boolean.class,
              String.class);
      Object ok =
          attempt.invoke(
              spell,
              book.stack(),
              Math.max(1, spellLevel),
              player.level(),
              player,
              source,
              false,
              book.castingSlot());
      return Boolean.TRUE.equals(ok) ? CastOutcome.SUCCESS : CastOutcome.FAILED;
    } catch (ClassNotFoundException e) {
      return CastOutcome.UNAVAILABLE;
    } catch (Throwable e) {
      Throwable cause = e.getCause() == null ? e : e.getCause();
      SpellLearnMod.LOGGER.warn(
          "Iron's spell cast failed spell={} error={}", spellId, cause.toString());
      return CastOutcome.FAILED;
    }
  }

  @SuppressWarnings({"unchecked", "rawtypes"})
  private static Object enumConstant(Class<?> enumClass, String name) {
    try {
      return Enum.valueOf((Class<? extends Enum>) enumClass, name);
    } catch (Throwable ignored) {
      return null;
    }
  }

  private static ItemStack findInCurios(ServerPlayer player) {
    try {
      Class<?> curiosApi = Class.forName("top.theillusivec4.curios.api.CuriosApi");
      Object lazy =
          curiosApi.getMethod("getCuriosInventory", LivingEntity.class).invoke(null, player);
      if (!(lazy instanceof LazyOptional<?> lazyOptional)) {
        return null;
      }
      Object handler = lazyOptional.resolve().orElse(null);
      if (handler == null) {
        return null;
      }
      Class<?> handlerInterface =
          Class.forName("top.theillusivec4.curios.api.type.capability.ICuriosItemHandler");
      Object inv = handlerInterface.getMethod("getEquippedCurios").invoke(handler);
      if (inv instanceof IItemHandler itemHandler) {
        for (int i = 0; i < itemHandler.getSlots(); i++) {
          ItemStack stack = itemHandler.getStackInSlot(i);
          if (isSpellbook(stack)) {
            return stack;
          }
        }
      }
    } catch (Throwable ignored) {
      // Curios is optional; hand/inventory scan is the fallback.
    }
    return null;
  }

  private static boolean isSpellbook(ItemStack stack) {
    if (stack == null || stack.isEmpty()) {
      return false;
    }
    if (spellContainerTag(stack.getTag()) == null) {
      return false;
    }
    try {
      Class<?> spellBookClass = Class.forName("io.redspace.ironsspellbooks.item.SpellBook");
      return spellBookClass.isInstance(stack.getItem());
    } catch (Throwable ignored) {
      return true;
    }
  }

  private static CompoundTag spellContainerTag(CompoundTag tag) {
    if (tag == null) {
      return null;
    }
    if (tag.contains(CONTAINER_KEY, Tag.TAG_COMPOUND)) {
      return tag.getCompound(CONTAINER_KEY);
    }
    if (tag.contains(LEGACY_CONTAINER_KEY, Tag.TAG_COMPOUND)) {
      return tag.getCompound(LEGACY_CONTAINER_KEY);
    }
    return null;
  }

  static List<BookSpell> parseSpellsFromTag(CompoundTag tag) {
    List<BookSpell> out = new ArrayList<>();
    CompoundTag container = spellContainerTag(tag);
    if (container == null || !container.contains("data", Tag.TAG_LIST)) {
      return out;
    }
    ListTag data = container.getList("data", Tag.TAG_COMPOUND);
    List<IndexedSpell> indexed = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (int i = 0; i < data.size(); i++) {
      CompoundTag entry = data.getCompound(i);
      String id = shortId(entry.getString("id"));
      if (id.isBlank() || !seen.add(id)) {
        continue;
      }
      int level = Math.max(1, entry.getInt("level"));
      int index = entry.contains("index") ? entry.getInt("index") : i;
      indexed.add(new IndexedSpell(index, new BookSpell(id, level)));
    }
    indexed.sort(Comparator.comparingInt(IndexedSpell::index));
    for (IndexedSpell s : indexed) {
      out.add(s.spell());
    }
    return List.copyOf(out);
  }

  private static List<BookSpell> parseSpells(ItemStack stack) {
    return parseSpellsFromTag(stack == null ? null : stack.getTag());
  }

  static String signature(BookSnapshot book) {
    if (book == null || book.spells().isEmpty()) {
      return "";
    }
    StringBuilder out = new StringBuilder(book.castingSlot());
    for (BookSpell spell : book.spells()) {
      out.append('|').append(spell.id()).append(':').append(spell.level());
    }
    return out.toString();
  }

  static String equippedSignature(ServerPlayer player) {
    return equippedBook(player).map(IronSpellsBridge::signature).orElse("");
  }

  private static String shortId(String raw) {
    if (raw == null) {
      return "";
    }
    String s = raw.strip();
    int colon = s.indexOf(':');
    if (colon >= 0 && colon + 1 < s.length()) {
      s = s.substring(colon + 1);
    }
    return s;
  }

  private record IndexedSpell(int index, BookSpell spell) {}
}
