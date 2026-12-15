package com.freestyle.mod.learning.server;

import com.freestyle.mod.learning.core.SpellProgression;
import com.freestyle.mod.learning.core.WordDifficulty;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/** Small, deliberately limited action spells. They are utility, not combat replacements. */
final class SpellEffects {
  private SpellEffects() {}

  static void cast(ServerPlayer player, String spell, int level) {
    cast(player, spell, level, WordDifficulty.EASY);
  }

  static void cast(ServerPlayer player, String spell, int level, int difficulty) {
    if (spell == null) {
      return;
    }
    int rank = SpellProgression.clampLevel(level);
    int tier = WordDifficulty.clamp(difficulty);
    switch (spell) {
      case "dash" -> dash(player, rank, tier);
      case "haste" -> haste(player, rank, tier);
      case "prospect" -> prospect(player, rank, tier);
      default -> {
        // Unknown spell ids simply do nothing; content remains forward-compatible.
      }
    }
  }

  private static void dash(ServerPlayer player, int level, int difficulty) {
    Vec3 look = player.getLookAngle();
    double speed = SpellProgression.dashVelocity(level, difficulty);
    player.setDeltaMovement(
        look.x * speed, Math.max(0.12, player.getDeltaMovement().y), look.z * speed);
    player.hurtMarked = true;
    // A short slow-fall window makes reflexive dashes near ledges much less punishing.
    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, true));
    player
        .serverLevel()
        .playSound(
            null,
            player.blockPosition(),
            SoundEvents.ENDERMAN_TELEPORT,
            SoundSource.PLAYERS,
            0.45F,
            1.45F);
    ((ServerLevel) player.level())
        .sendParticles(
            ParticleTypes.PORTAL,
            player.getX(),
            player.getY() + 0.8,
            player.getZ(),
            12 + 6 * level,
            0.35,
            0.35,
            0.35,
            0.1);
  }

  private static void haste(ServerPlayer player, int level, int difficulty) {
    player.addEffect(
        new MobEffectInstance(
            MobEffects.DIG_SPEED,
            20 * SpellProgression.hasteSeconds(level, difficulty),
            SpellProgression.hasteAmplifier(level) - 1));
    player
        .serverLevel()
        .playSound(
            null,
            player.blockPosition(),
            SoundEvents.ENCHANTMENT_TABLE_USE,
            SoundSource.PLAYERS,
            0.55F,
            1.35F);
  }

  private static void prospect(ServerPlayer player, int rank, int difficulty) {
    ServerLevel level = player.serverLevel();
    BlockPos center = player.blockPosition();
    int radius = SpellProgression.prospectRadius(rank, difficulty);
    int count = 0;
    BlockPos nearest = null;
    BlockPos nearestRare = null;
    double nearestDist = Double.MAX_VALUE;
    double nearestRareDist = Double.MAX_VALUE;

    for (BlockPos pos :
        BlockPos.betweenClosed(
            center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
      String path =
          level.getBlockState(pos).getBlock().builtInRegistryHolder().key().location().getPath();
      if (!path.contains("_ore") && !path.equals("ancient_debris")) {
        continue;
      }
      count++;
      double dist = pos.distSqr(center);
      if (dist < nearestDist) {
        nearestDist = dist;
        nearest = pos.immutable();
      }
      if (isRareOre(path) && dist < nearestRareDist) {
        nearestRareDist = dist;
        nearestRare = pos.immutable();
      }
    }

    BlockPos target = rank >= 3 && nearestRare != null ? nearestRare : nearest;
    if (target == null) {
      player.displayClientMessage(
          Component.literal("[Prospector] No ores within " + radius + " blocks."), false);
      return;
    }

    double dx = target.getX() + 0.5 - player.getX();
    double dy = target.getY() + 0.5 - (player.getY() + 1.0);
    double dz = target.getZ() + 0.5 - player.getZ();
    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
    String oreName = level.getBlockState(target).getBlock().getName().getString();
    String vertical = dy > 1.0 ? " ↑" : (dy < -1.0 ? " ↓" : "");
    player.displayClientMessage(
        Component.literal(
            "[Prospector] "
                + count
                + " ores · "
                + oreName
                + " "
                + Math.round(dist)
                + "m "
                + compass(dx, dz)
                + vertical
                + " ("
                + target.getX()
                + " "
                + target.getY()
                + " "
                + target.getZ()
                + ")"),
        false);

    // A short particle trail helps the player look in the right direction before digging.
    Vec3 start = player.getEyePosition();
    Vec3 end = new Vec3(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
    int steps = 12;
    for (int i = 1; i <= steps; i++) {
      double t = i / (double) (steps + 1);
      Vec3 point = start.lerp(end, t);
      level.sendParticles(
          ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 1, 0.02, 0.02, 0.02, 0.0);
    }
    level.sendParticles(
        ParticleTypes.ELECTRIC_SPARK,
        target.getX() + 0.5,
        target.getY() + 0.5,
        target.getZ() + 0.5,
        8,
        0.2,
        0.2,
        0.2,
        0.02);
  }

  private static boolean isRareOre(String path) {
    return path.contains("diamond")
        || path.contains("emerald")
        || path.contains("ancient_debris")
        || path.contains("gold");
  }

  private static String compass(double dx, double dz) {
    if (Math.abs(dx) < 0.01 && Math.abs(dz) < 0.01) {
      return "here";
    }
    double angle = Math.toDegrees(Math.atan2(dx, -dz));
    if (angle < 0) {
      angle += 360.0;
    }
    String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    int index = (int) Math.round(angle / 45.0) % names.length;
    return names[index];
  }
}
