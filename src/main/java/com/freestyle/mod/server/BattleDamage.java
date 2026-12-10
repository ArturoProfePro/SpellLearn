package com.freestyle.mod.server;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

public final class BattleDamage extends DamageSource {
  public static final ResourceKey<DamageType> SHAME =
      ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("freestyle", "shame"));
  public static final ResourceKey<DamageType> ROAST =
      ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("freestyle", "roast"));
  public static final ResourceKey<DamageType> FEAR =
      ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation("freestyle", "fear"));
  private final Component winnerName;
  private final Component victimName;

  private BattleDamage(
      ResourceKey<DamageType> type, Entity by, Component winnerName, Component victimName) {
    super(
        by.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type),
        by);
    this.winnerName = winnerName;
    this.victimName = victimName;
  }

  public static BattleDamage shame(Entity winner, Component winnerName) {
    return new BattleDamage(SHAME, winner, winnerName, null);
  }

  public static BattleDamage fear(Entity winner, Component winnerName) {
    return new BattleDamage(FEAR, winner, winnerName, null);
  }

  public static BattleDamage roast(Entity winner, Component winnerName, Component victimName) {
    return new BattleDamage(ROAST, winner, winnerName, victimName);
  }

  public static boolean isOurs(DamageSource source) {
    return source.is(SHAME) || source.is(ROAST) || source.is(FEAR);
  }

  public Component getLocalizedDeathMessage(LivingEntity victim) {
    Entity by = this.getEntity();
    Component winner =
        (Component)
            (this.winnerName != null
                ? this.winnerName
                : (by == null ? Component.literal("?") : by.getDisplayName()));
    Component loser = this.victimName != null ? this.victimName : victim.getDisplayName();
    if (this.is(FEAR)) {
      return Component.translatableWithFallback(
          "death.attack.freestyle.fear",
          "%1$s умирает от страха перед %2$s",
          new Object[] {loser, winner});
    } else {
      return this.is(SHAME)
          ? Component.translatableWithFallback(
              "death.attack.freestyle.shame",
              "%1$s умирает от позора. Баттл выиграл %2$s",
              new Object[] {loser, winner})
          : Component.translatableWithFallback(
              "death.attack.freestyle.roast",
              "%1$s проигрывает рэп-баттл. Победитель: %2$s",
              new Object[] {loser, winner});
    }
  }
}
