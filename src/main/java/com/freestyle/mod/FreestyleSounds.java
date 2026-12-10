package com.freestyle.mod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class FreestyleSounds {
  private static final DeferredRegister<SoundEvent> SOUNDS =
      DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, "freestyle");
  public static final RegistryObject<SoundEvent> DRUMROLL = sound("judge.drumroll");
  public static final RegistryObject<SoundEvent> JUDGE_BOOM = sound("judge.boom");

  private FreestyleSounds() {}

  private static RegistryObject<SoundEvent> sound(String name) {
    return SOUNDS.register(
        name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation("freestyle", name)));
  }

  static void init(IEventBus modBus) {
    SOUNDS.register(modBus);
  }
}
