package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

final class JudgeFx {
  private static JudgeFx.DrumRoll roll;

  private JudgeFx() {}

  static void start(Session s) {
    stopRoll();
    roll = new JudgeFx.DrumRoll(s);
    Minecraft.getInstance().getSoundManager().play(roll);
  }

  static void verdict() {
    stopRoll();
    Minecraft.getInstance()
        .getSoundManager()
        .play(
            new SimpleSoundInstance(
                ((SoundEvent) SpellLearnSounds.JUDGE_BOOM.get()).getLocation(),
                SoundSource.RECORDS,
                1.0F,
                1.0F,
                RandomSource.create(),
                false,
                0,
                Attenuation.NONE,
                0.0,
                0.0,
                0.0,
                true));
    BattleFx.shake(700000000L);
  }

  static void stop() {
    stopRoll();
  }

  private static void stopRoll() {
    if (roll != null) {
      Minecraft.getInstance().getSoundManager().stop(roll);
    }

    roll = null;
  }

  private static final class DrumRoll extends AbstractTickableSoundInstance {
    private final Session session;
    private final long born = System.nanoTime();

    DrumRoll(Session session) {
      super(
          (SoundEvent) SpellLearnSounds.DRUMROLL.get(), SoundSource.RECORDS, RandomSource.create());
      this.session = session;
      this.looping = true;
      this.delay = 0;
      this.relative = true;
      this.attenuation = Attenuation.NONE;
      this.volume = 0.35F;
    }

    public void tick() {
      if (Session.current() == this.session && this.session.judging) {
        float t = (float) (System.nanoTime() - this.born) / 1.0E9F;
        this.volume = 0.35F + 0.65F * (1.0F - (float) Math.exp(-t / 6.0F));
        this.pitch = 1.0F + 0.12F * (1.0F - (float) Math.exp(-t / 10.0F));
      } else {
        this.volume -= 0.25F;
        if (this.volume <= 0.02F) {
          this.stop();
        }
      }
    }
  }
}
