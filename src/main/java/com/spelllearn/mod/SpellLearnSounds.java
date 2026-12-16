package com.spelllearn.mod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class SpellLearnSounds {
  private static final DeferredRegister<SoundEvent> SOUNDS =
      DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, "spelllearn");
  public static final RegistryObject<SoundEvent> DRUMROLL = sound("judge.drumroll");
  public static final RegistryObject<SoundEvent> JUDGE_BOOM = sound("judge.boom");

  private SpellLearnSounds() {}

  private static RegistryObject<SoundEvent> sound(String name) {
    return SOUNDS.register(
        name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation("spelllearn", name)));
  }

  static void init(IEventBus modBus) {
    SOUNDS.register(modBus);
  }
}
