package com.freestyle.mod.client;

import com.freestyle.mod.Config;
import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.IeltsBank;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLivingEvent.Post;
import net.minecraftforge.client.event.RenderLivingEvent.Pre;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;

public final class BattleFx {
  private static int lastBeat = -2147483648;
  private static double fovMul = 1.0;
  private static long lastFovNanos;
  private static long shakeUntil;
  private static float savedX;
  private static float savedXo;
  private static boolean posed;
  private static long blizzardUntil;
  private static long heatUntil;
  private static long shatterAt;
  private static Vec3 mobSpot;
  private static boolean zero;
  private static long dustUntil;
  private static int snowN = 14;
  private static boolean snowOnPlayer;
  private static long shiverUntil;
  private static int hiddenMob = -1;
  private static long hiddenFrom;
  private static long hiddenUntil;
  private static Session pendingResult;
  private static long aimUntil;
  private static float aimYaw;
  private static float aimPitch;

  private BattleFx() {}

  private static Session active() {
    Session s = Session.current();
    return s != null
            && s.mode == Session.Mode.BATTLE
            && ClientConfig.fancyHud
            && (s.plan == null || !IeltsBank.isIelts(s.plan))
        ? s
        : null;
  }

  static void tick() {
    Minecraft mc = Minecraft.getInstance();
    weather(mc);
    Session s = active();
    if (pendingResult != null && (s != pendingResult || ShowHud.resultAge(s) >= 0.0F)) {
      if (s == pendingResult) {
        show(s);
      }

      pendingResult = null;
    }

    if (s != null
        && s.phase == Session.Phase.RESULT
        && s.freezeAt == 0L
        && ShowHud.absoluteZero(s)
        && ShowHud.resultAge(s) >= 1.6F) {
      crack(s);
    }

    if (s != null && s.phase == Session.Phase.PLAY && mc.level != null && mc.player != null) {
      double beat = s.beatPos();
      int b = (int) Math.floor(beat);
      if (b != lastBeat) {
        lastBeat = b;
        int bpl = s.beat.beatsPerLine();
        int inBar = Math.floorMod(b, bpl);
        if (inBar == 0 || inBar == bpl / 2) {
          Session.Turn turn = s.turnAt(beat);
          Entity who =
              (Entity)
                  (turn == Session.Turn.MOB
                      ? mc.level.getEntity(s.plan.mobEntity())
                      : (turn == Session.Turn.PLAYER ? mc.player : null));
          if (who != null) {
            int n = inBar == 0 ? 3 : 1;

            for (int i = 0; i < n; i++) {
              double dx = (mc.level.random.nextDouble() - 0.5) * who.getBbWidth() * 1.5;
              double dz = (mc.level.random.nextDouble() - 0.5) * who.getBbWidth() * 1.5;
              mc.level.addParticle(
                  ParticleTypes.NOTE,
                  who.getX() + dx,
                  who.getY() + who.getBbHeight() + 0.5,
                  who.getZ() + dz,
                  mc.level.random.nextInt(25) / 24.0,
                  0.0,
                  0.0);
            }
          }
        }
      }
    }
  }

  static void renderPre(Pre<?, ?> e) {
    LivingEntity ent = e.getEntity();
    if (ent.getId() == hiddenMob) {
      long now = System.nanoTime();
      if (now >= hiddenUntil) {
        hiddenMob = -1;
      } else if (now >= hiddenFrom) {
        e.setCanceled(true);
        return;
      }
    }

    Session s = active();
    if (s != null && s.phase == Session.Phase.PLAY && ent.getId() == s.plan.mobEntity()) {
      double beat = s.beatPos();
      if (!(beat < 0.0)) {
        double f = beat - Math.floor(beat);
        boolean speaking = s.turnAt(beat) == Session.Turn.MOB;
        float hit = (float) Math.pow(1.0 - f, 3.0);
        savedX = ent.getXRot();
        savedXo = ent.xRotO;
        float nod = (speaking ? 22.0F : 8.0F) * hit;
        ent.setXRot(savedX + nod);
        ent.xRotO = savedX + nod;
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        float sway = (float) Math.sin(beat * 3.141592653589793) * (speaking ? 5.0F : 2.0F);
        pose.translate(0.0, (speaking ? 0.08 : 0.03) * hit, 0.0);
        pose.mulPose(Axis.ZP.rotationDegrees(sway));
        posed = true;
      }
    }
  }

  static void renderPost(Post<?, ?> e) {
    if (posed) {
      posed = false;
      e.getPoseStack().popPose();
      e.getEntity().setXRot(savedX);
      e.getEntity().xRotO = savedXo;
    }
  }

  static void aim(Session s) {
    Minecraft mc = Minecraft.getInstance();
    Entity mob =
        mc.level != null && mc.player != null ? mc.level.getEntity(s.plan.mobEntity()) : null;
    if (mob != null && ClientConfig.fancyHud) {
      double dx = mob.getX() - mc.player.getX();
      double dz = mob.getZ() - mc.player.getZ();
      double dy = mob.getY() + mob.getBbHeight() * 0.5 - mc.player.getEyeY();
      aimYaw = (float) (Math.atan2(dz, dx) * 180.0 / 3.141592653589793) - 90.0F;
      aimPitch =
          (float)
              Math.max(
                  -60.0,
                  Math.min(
                      80.0,
                      -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / 3.141592653589793));
      aimUntil = System.nanoTime() + 700000000L;
    }
  }

  static void frame() {
    if (System.nanoTime() < aimUntil) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
        float k = 0.18F;
        float yaw = mc.player.getYRot() + Mth.wrapDegrees(aimYaw - mc.player.getYRot()) * k;
        float pitch = mc.player.getXRot() + (aimPitch - mc.player.getXRot()) * k;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
      }
    }
  }

  static void fov(ComputeFov e) {
    if (e.usedConfiguredFov()) {
      Session s = active();
      double target = 1.0;
      if (s != null && s.phase == Session.Phase.PLAY) {
        Session.Turn t = s.turnAt(s.beatPos());
        target = t == Session.Turn.MOB ? 0.88 : (t == Session.Turn.PLAYER ? 0.95 : 1.0);
      }

      boolean judging = s != null && s.phase == Session.Phase.JUDGING && s.judging;
      if (judging) {
        target = 0.8;
      }

      long now = System.nanoTime();
      double dt = lastFovNanos == 0L ? 0.0 : Math.min(0.1, (now - lastFovNanos) / 1.0E9);
      lastFovNanos = now;
      fovMul = fovMul + (target - fovMul) * Math.min(1.0, dt * (judging ? 0.35 : 2.5));
      if (Math.abs(fovMul - 1.0) > 1.0E-4) {
        e.setFOV(e.getFOV() * fovMul);
      }
    }
  }

  static void shake(long nanos) {
    shakeUntil = Math.max(shakeUntil, System.nanoTime() + nanos);
  }

  static void camera(ComputeCameraAngles e) {
    long now = System.nanoTime();
    double t = now / 1.0E9;
    Session s = active();
    if (s != null && s.phase == Session.Phase.JUDGING && s.judging && s.judgeSince != 0L) {
      float k = 0.15F + 0.45F * Math.min(1.0F, (float) (now - s.judgeSince) / 1.0E10F);
      e.setYaw(e.getYaw() + k * (float) Math.sin(t * 31.0));
      e.setPitch(e.getPitch() + k * 0.6F * (float) Math.cos(t * 27.0));
      e.setRoll(e.getRoll() + k * 0.8F * (float) Math.sin(t * 19.0));
    }

    if (now < shiverUntil) {
      float k = 0.5F * Math.min(1.0F, (float) (shiverUntil - now) / 1.0E9F);
      e.setYaw(e.getYaw() + k * (float) Math.sin(t * 67.0));
      e.setPitch(e.getPitch() + k * 0.7F * (float) Math.sin(t * 59.0));
    }

    if (now < shakeUntil) {
      float left = (float) (shakeUntil - now) / 9.0E8F;
      float amp = 3.5F * left * left;
      e.setYaw(e.getYaw() + amp * (float) Math.sin(t * 53.0));
      e.setPitch(e.getPitch() + amp * 0.7F * (float) Math.cos(t * 41.0));
      e.setRoll(e.getRoll() + amp * (float) Math.sin(t * 37.0));
    }
  }

  private static void weather(Minecraft mc) {
    if (mc.level != null && mc.player != null) {
      long now = System.nanoTime();
      RandomSource rnd = mc.level.random;
      if (now < blizzardUntil) {
        int n = zero ? 45 : snowN;
        double r = zero ? 16.0 : 8.0;
        double wind = zero ? 0.35 : 0.0;

        for (int i = 0; i < n; i++) {
          Vec3 c = i % 2 != 0 && mobSpot != null && !snowOnPlayer ? mobSpot : mc.player.position();
          mc.level.addParticle(
              ParticleTypes.SNOWFLAKE,
              c.x + (rnd.nextDouble() - 0.5) * r,
              c.y + rnd.nextDouble() * 4.0,
              c.z + (rnd.nextDouble() - 0.5) * r,
              wind + (rnd.nextDouble() - 0.5) * 0.3,
              -0.05,
              wind * 0.5 + (rnd.nextDouble() - 0.5) * 0.3);
        }
      }

      if (shatterAt != 0L && now >= shatterAt && mobSpot != null) {
        shatterAt = 0L;
        BlockParticleOption ice =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState());
        int n = zero ? 180 : 70;
        double v = zero ? 1.0 : 0.6;

        for (int i = 0; i < n; i++) {
          mc.level.addParticle(
              ice,
              mobSpot.x + (rnd.nextDouble() - 0.5),
              mobSpot.y + rnd.nextDouble() * 1.2,
              mobSpot.z + (rnd.nextDouble() - 0.5),
              (rnd.nextDouble() - 0.5) * v,
              rnd.nextDouble() * 0.4 * v,
              (rnd.nextDouble() - 0.5) * v);
        }

        if (zero) {
          for (int i = 0; i < 90; i++) {
            double a = rnd.nextDouble() * 3.141592653589793 * 2.0;
            double sp = 0.1 + rnd.nextDouble() * 0.35;
            mc.level.addParticle(
                ParticleTypes.SNOWFLAKE,
                mobSpot.x,
                mobSpot.y + 0.3 + rnd.nextDouble() * 1.2,
                mobSpot.z,
                Math.cos(a) * sp,
                rnd.nextDouble() * 0.15,
                Math.sin(a) * sp);
          }

          play(SoundEvents.GLASS_BREAK, 0.55F);
          play(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7F);
        }

        play(SoundEvents.GLASS_BREAK, 0.8F);
        play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F);
      }

      if (now < dustUntil && mobSpot != null) {
        for (int i = 0; i < 6; i++) {
          mc.level.addParticle(
              ParticleTypes.WHITE_ASH,
              mobSpot.x + (rnd.nextDouble() - 0.5) * 3.0,
              mobSpot.y + rnd.nextDouble() * 2.5,
              mobSpot.z + (rnd.nextDouble() - 0.5) * 3.0,
              0.0,
              0.0,
              0.0);
          mc.level.addParticle(
              ParticleTypes.SNOWFLAKE,
              mobSpot.x + (rnd.nextDouble() - 0.5) * 2.0,
              mobSpot.y + rnd.nextDouble() * 2.0,
              mobSpot.z + (rnd.nextDouble() - 0.5) * 2.0,
              (rnd.nextDouble() - 0.5) * 0.05,
              0.02,
              (rnd.nextDouble() - 0.5) * 0.05);
        }
      }

      if (now < heatUntil) {
        for (int i = 0; i < 3; i++) {
          double a = rnd.nextDouble() * 3.141592653589793 * 2.0;
          double r = 1.6 + rnd.nextDouble() * 0.6;
          double x = mc.player.getX() + Math.cos(a) * r;
          double z = mc.player.getZ() + Math.sin(a) * r;
          mc.level.addParticle(
              i == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.SMOKE,
              x,
              mc.player.getY() + 0.1,
              z,
              0.0,
              0.02,
              0.0);
        }
      }
    }
  }

  static void result(Session s) {
    if (s == null || (s.plan != null && IeltsBank.isIelts(s.plan))) {
      return;
    }
    if (ClientConfig.fancyHud) {
      if (ShowHud.resultAge(s) < 0.0F) {
        pendingResult = s;
      } else {
        show(s);
      }
    }
  }

  private static void show(Session s) {
    Minecraft mc = Minecraft.getInstance();
    Entity target = mc.level == null ? null : mc.level.getEntity(s.plan.mobEntity());
    mobSpot = target == null ? null : target.position();
    zero = false;
    hiddenMob = -1;
    dustUntil = 0L;
    snowOnPlayer = false;
    float chill = s.chill();
    snowN = Math.round(4.0F + 10.0F * Math.max(0.0F, chill));
    if (s.ai && s.judgeFailed) {
      play((SoundEvent) SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F);
    } else if (s.cold()) {
      long now = System.nanoTime();
      zero = s.absoluteZero();
      blizzardUntil = now + (zero ? 9000000000L : 5000000000L);
      if (!s.plan.isPvp()) {
        shatterAt = now + 350000000L;
        hiddenMob = s.plan.mobEntity();
        hiddenFrom = shatterAt;
        hiddenUntil = now + 10000000000L;
        dustUntil = zero ? now + 6000000000L : 0L;
      }

      if (zero) {
        FreestyleMod.LOGGER.info(
            "Absolute zero fx accuracy={}", String.format(Locale.ROOT, "%.2f", s.finalAccuracy));
      }

      if (target != null && mc.level != null) {
        for (int i = 0; i < 30; i++) {
          mc.level.addParticle(
              ParticleTypes.ITEM_SNOWBALL,
              target.getX() + (mc.level.random.nextDouble() - 0.5),
              target.getY() + mc.level.random.nextDouble() * target.getBbHeight(),
              target.getZ() + (mc.level.random.nextDouble() - 0.5),
              0.0,
              0.0,
              0.0);
        }
      }

      play(SoundEvents.PLAYER_HURT_FREEZE, 1.0F);
      play(SoundEvents.POWDER_SNOW_BREAK, 0.8F);
    } else {
      if (s.won) {
        if (chill >= 0.0F) {
          blizzardUntil = System.nanoTime() + (long) ((2.5 + 2.0F * Math.min(1.0F, chill)) * 1.0E9);
          FreestyleMod.LOGGER.info("Chill fx chill={}", String.format(Locale.ROOT, "%.2f", chill));
        }

        Entity mob = mc.level == null ? null : mc.level.getEntity(s.plan.mobEntity());
        if (mob != null) {
          double dx = mob.getX() - mc.player.getX();
          double dz = mob.getZ() - mc.player.getZ();
          double len = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));

          for (int i = 0; i < 2; i++) {
            double side = (i * 2 - 1) * 1.5;
            mc.level.createFireworks(
                mob.getX() + dx / len * 3.0 - dz / len * side,
                mob.getY() + mob.getBbHeight() + 1.2 + i * 0.8,
                mob.getZ() + dz / len * 3.0 + dx / len * side,
                0.0,
                0.0,
                0.0,
                firework(i));
          }
        }

        play(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0F);
        play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F);
        play(SoundEvents.TOTEM_USE, 1.3F);
      } else if (s.frozen()) {
        long now = System.nanoTime();
        shakeUntil = now + 600000000L;
        shiverUntil = now + 2500000000L;
        blizzardUntil = now + (long) ((3.0F + 2.0F * Math.min(1.0F, chill)) * 1.0E9);
        snowOnPlayer = true;
        FreestyleMod.LOGGER.info(
            "Frozen loser fx chill={} rival={}",
            String.format(Locale.ROOT, "%.2f", chill),
            String.format(Locale.ROOT, "%.2f", s.mobAccuracy));
        play(SoundEvents.PLAYER_HURT_FREEZE, 0.9F);
        play(SoundEvents.POWDER_SNOW_BREAK, 0.7F);
        play(SoundEvents.VILLAGER_NO, 0.8F);
      } else {
        shakeUntil = System.nanoTime() + 900000000L;
        heatUntil = System.nanoTime() + 2500000000L;
        play(SoundEvents.VILLAGER_NO, 0.8F);
        play(SoundEvents.ANVIL_LAND, 0.7F);
        play(SoundEvents.FIRE_EXTINGUISH, 1.0F);
      }
    }
  }

  private static void crack(Session s) {
    s.freezeAt = System.nanoTime();
    shake(1100000000L);
    play(SoundEvents.GLASS_BREAK, 0.5F);
    play(SoundEvents.PLAYER_HURT_FREEZE, 0.6F);
    play(SoundEvents.AMETHYST_BLOCK_BREAK, 0.5F);
    play(SoundEvents.POWDER_SNOW_BREAK, 0.5F);
    FreestyleMod.LOGGER.info("Absolute zero crack: beat frozen");
  }

  static boolean mat() {
    return (Boolean) Config.MAT.get();
  }

  private static CompoundTag firework(int i) {
    int[][] colors = new int[][] {{16766554, 16733525}, {5635967, 7526632}, {16733695, 16777215}};
    CompoundTag ex = new CompoundTag();
    ex.putByte("Type", (byte) 0);
    ex.putIntArray("Colors", colors[i % 3]);
    ex.putIntArray("FadeColors", new int[] {16777215});
    ex.putBoolean("Flicker", true);
    ex.putBoolean("Trail", true);
    ListTag list = new ListTag();
    list.add(ex);
    CompoundTag tag = new CompoundTag();
    tag.put("Explosions", list);
    return tag;
  }

  private static void play(SoundEvent sound, float pitch) {
    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 1.0F));
  }
}
