package com.spelllearn.mod.server;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

final class ColdSnow {
  private static final int RADIUS = 6;
  private static final int ZERO_RADIUS = 18;
  private static final double MAX_POWER = 1.6;

  private ColdSnow() {}

  static ColdSnow.Result cover(
      ServerLevel level, BlockPos center, Random random, float power, boolean zero) {
    double k = Mth.clamp(power, 0.0, 1.6);
    double r = zero ? 18.0 : Math.min(8.0, 2.5 + 3.5 * k);
    int radius = (int) Math.ceil(r);
    double dense = Mth.clamp(0.3 + 0.67 * k, 0.3, 1.0);
    int placed = 0;
    int spikes = 0;

    for (int dx = -radius; dx <= radius; dx++) {
      for (int dz = -radius; dz <= radius; dz++) {
        double d = Math.sqrt(dx * dx + dz * dz);
        if (!(d > (zero ? radius : r) + 0.5)) {
          double chance =
              zero
                  ? (d < radius * 0.6 ? 1.0 : 1.0 - 0.55 * (d - radius * 0.6) / (radius * 0.4))
                  : dense * (1.0 - 0.57 * Math.min(1.0, d / r));
          if (!(random.nextDouble() > chance)) {
            BlockPos base = center.offset(dx, 0, dz);
            if (zero && d > 3.5 && random.nextDouble() < 0.035 && spike(level, base, random)) {
              spikes++;
            } else if (column(
                level,
                base,
                random,
                zero ? zeroDepth(d / radius, random) : depth(k, random),
                zero)) {
              placed++;
            }
          }
        }
      }
    }

    return new ColdSnow.Result(placed, spikes);
  }

  private static boolean spike(ServerLevel level, BlockPos base, Random random) {
    for (int dy = 3; dy >= -4; dy--) {
      BlockPos pos = base.above(dy);
      if (level.getBlockState(pos).isAir()) {
        BlockPos under = pos.below();
        BlockState below = level.getBlockState(under);
        if (!below.isAir()) {
          if (!below.isFaceSturdy(level, under, Direction.UP)) {
            return false;
          }

          if (!level
              .getEntitiesOfClass(
                  Player.class, new AABB(pos).expandTowards(0.0, 5.0, 0.0).inflate(2.5, 1.0, 2.5))
              .isEmpty()) {
            return false;
          }

          int h = 2 + random.nextInt(4);

          for (int i = 0; i < h; i++) {
            BlockPos at = pos.above(i);
            if (!level.getBlockState(at).isAir()) {
              return i > 0;
            }

            level.setBlock(
                at, (i == h - 1 ? Blocks.ICE : Blocks.PACKED_ICE).defaultBlockState(), 3);
          }

          return true;
        }
      }
    }

    return false;
  }

  private static int zeroDepth(double k, Random random) {
    int base = (int) Math.round(Mth.lerp(k, 4.5, 1.0));
    int jitter = random.nextInt(10) < 3 ? (random.nextBoolean() ? 1 : -1) : 0;
    return Mth.clamp(base + jitter, 1, 5);
  }

  private static int depth(double k, Random random) {
    double two = 0.4 * Mth.clamp((k - 0.4) / 0.6, 0.0, 1.0);
    double three = 0.2 * Mth.clamp((k - 0.6) / 0.4, 0.0, 1.0) + 0.5 * Mth.clamp(k - 1.0, 0.0, 0.6);
    double four = 0.5 * Mth.clamp(k - 1.2, 0.0, 0.4);
    return 1
        + (random.nextDouble() < two ? 1 : 0)
        + (random.nextDouble() < three ? 1 : 0)
        + (random.nextDouble() < four ? 1 : 0);
  }

  private static boolean column(
      ServerLevel level, BlockPos base, Random random, int depth, boolean zero) {
    for (int dy = 3; dy >= -4; dy--) {
      BlockPos pos = base.above(dy);
      if (level.getBlockState(pos).isAir()) {
        BlockPos under = pos.below();
        BlockState below = level.getBlockState(under);
        if (below.is(Blocks.WATER) && below.getFluidState().isSource()) {
          if (!level
              .getEntitiesOfClass(Player.class, new AABB(under).inflate(1.0, 2.0, 1.0))
              .isEmpty()) {
            return false;
          }

          level.setBlock(under, Blocks.ICE.defaultBlockState(), 3);
          return true;
        }

        if (below.isFaceSturdy(level, under, Direction.UP)) {
          boolean underPlayer = !level.getEntitiesOfClass(Player.class, new AABB(pos)).isEmpty();
          boolean grass = below.getBlock() instanceof SpreadingSnowyDirtBlock;
          int layers = !underPlayer && (!grass || zero) ? depth : 1;
          BlockState snow =
              (BlockState) Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers);
          if (!snow.canSurvive(level, pos)) {
            return false;
          }

          level.setBlock(pos, snow, 3);
          return true;
        }
      }
    }

    return false;
  }

  record Result(int snow, int spikes) {}
}
