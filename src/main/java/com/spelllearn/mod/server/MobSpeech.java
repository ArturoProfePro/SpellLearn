package com.spelllearn.mod.server;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.net.Net;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.registries.ForgeRegistries;

public final class MobSpeech {
  private MobSpeech() {}

  public static void say(Mob mob, Component who, String text) {
    if (text != null && !text.isBlank()) {
      say(mob, who, Component.literal(text));
    }
  }

  public static void say(Mob mob, Component who, Component text) {
    Net.toTracking(
        mob,
        new Net.MobSay(
            mob.getId(), mob.getX(), mob.getY() + mob.getBbHeight(), mob.getZ(), alias(who), text));
    SpellLearnMod.LOGGER.info(
        "Mob says mob={} line=\"{}\"",
        ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()),
        text.getString());
  }

  static Component alias(Component who) {
    return (Component)
        (who.getContents() instanceof LiteralContents l
                && l.text().endsWith(" (")
                && !who.getSiblings().isEmpty()
            ? Component.literal(l.text().substring(0, l.text().length() - 2))
            : who);
  }
}
