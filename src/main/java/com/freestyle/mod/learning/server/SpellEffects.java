package com.freestyle.mod.learning.server;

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

  static void cast(ServerPlayer player, String spell) {
    if (spell == null) {
      return;
    }
    switch (spell) {
      case "dash" -> dash(player);
      case "haste" -> haste(player);
      case "prospect" -> prospect(player);
      default -> {
        // Unknown spell ids simply do nothing; content remains forward-compatible.
      }
    }
  }

  private static void dash(ServerPlayer player) {
    Vec3 look = player.getLookAngle();
    player.setDeltaMovement(
        look.x * 1.15, Math.max(0.12, player.getDeltaMovement().y), look.z * 1.15);
    player.hurtMarked = true;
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
            16,
            0.35,
            0.35,
            0.35,
            0.1);
  }

  private static void haste(ServerPlayer player) {
    player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 20 * 20, 1));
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

  private static void prospect(ServerPlayer player) {
    ServerLevel level = player.serverLevel();
    BlockPos center = player.blockPosition();
    int radius = 12;
    int count = 0;
    BlockPos nearest = null;
    double nearestDist = Double.MAX_VALUE;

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
    }

    if (nearest == null) {
      player.displayClientMessage(
          Component.literal("[Prospector] No ores within " + radius + " blocks."), false);
      return;
    }

    BlockPos target = nearest;
    player.displayClientMessage(
        Component.literal(
            "[Prospector] Ores nearby: "
                + count
                + " · nearest "
                + target.getX()
                + " "
                + target.getY()
                + " "
                + target.getZ()
                + " ("
                + Math.round(Math.sqrt(nearestDist))
                + "m)"),
        false);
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
}
