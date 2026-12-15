package com.freestyle.mod.learning.server;

import com.freestyle.mod.learning.core.SpellProgression;
import com.freestyle.mod.learning.core.WordDifficulty;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Server-side actions for learning skills. Word difficulty and skill level scale every effect. */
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
      case "heal" -> heal(player, rank, tier);
      case "shield" -> shield(player, rank, tier);
      case "fireball" -> fireball(player, rank, tier);
      case "frost" -> frost(player, rank, tier);
      case "leap" -> leap(player, rank, tier);
      case "lightning" -> lightning(player, rank, tier);
      case "veil" -> veil(player, rank, tier);
      case "lumen" -> lumen(player, rank, tier);
      case "strength" -> strength(player, rank, tier);
      case "tide" -> tide(player, rank, tier);
      default -> {
        // Unknown skill ids simply do nothing; content remains forward-compatible.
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

  private static void heal(ServerPlayer player, int level, int difficulty) {
    int amount = SpellProgression.healAmount(level, difficulty);
    player.heal(amount);
    ServerLevel level0 = player.serverLevel();
    level0.playSound(
        null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.55F, 1.5F);
    level0.sendParticles(
        ParticleTypes.HEART,
        player.getX(),
        player.getY() + 1.2,
        player.getZ(),
        6 + 3 * level,
        0.4,
        0.35,
        0.4,
        0.02);
  }

  private static void shield(ServerPlayer player, int level, int difficulty) {
    float amount = SpellProgression.shieldAmount(level, difficulty);
    player.setAbsorptionAmount(Math.min(24.0F, player.getAbsorptionAmount() + amount));
    int seconds = SpellProgression.shieldSeconds(level, difficulty);
    player.addEffect(
        new MobEffectInstance(
            MobEffects.DAMAGE_RESISTANCE, 20 * seconds, level >= 3 ? 1 : 0, false, true, true));
    ServerLevel world = player.serverLevel();
    world.playSound(
        null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.45F, 1.65F);
    world.sendParticles(
        ParticleTypes.ENCHANT,
        player.getX(),
        player.getY() + 1.0,
        player.getZ(),
        16 + 8 * level,
        0.6,
        0.7,
        0.6,
        0.25);
  }

  private static void fireball(ServerPlayer player, int level, int difficulty) {
    ServerLevel world = player.serverLevel();
    Vec3 look = player.getLookAngle();
    int count = SpellProgression.fireballCount(level);
    double power = SpellProgression.fireballVelocity(level, difficulty);
    for (int i = 0; i < count; i++) {
      double spread = count == 1 ? 0.0 : (i - (count - 1) / 2.0) * 0.11;
      Vec3 dir = look.add(-look.z * spread, spread * 0.15, look.x * spread).normalize();
      SmallFireball ball =
          new SmallFireball(
              world, player.getX(), player.getEyeY() - 0.1, player.getZ(), dir.x, dir.y, dir.z);
      ball.setOwner(player);
      ball.xPower *= power;
      ball.yPower *= power;
      ball.zPower *= power;
      world.addFreshEntity(ball);
    }
    world.playSound(
        null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.7F, 1.15F);
    world.sendParticles(
        ParticleTypes.FLAME,
        player.getX() + look.x,
        player.getEyeY() + look.y * 0.2,
        player.getZ() + look.z,
        10,
        0.15,
        0.15,
        0.15,
        0.03);
  }

  private static void frost(ServerPlayer player, int level, int difficulty) {
    ServerLevel world = player.serverLevel();
    int radius = SpellProgression.frostRadius(level, difficulty);
    int ticks = SpellProgression.frostTicks(level, difficulty);
    int amplifier = level >= 3 ? 1 : 0;
    List<Mob> mobs =
        world.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(radius), Mob::isAlive);
    for (Mob mob : mobs) {
      mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, amplifier));
      mob.setTicksFrozen(Math.min(300, mob.getTicksFrozen() + ticks));
      world.sendParticles(
          ParticleTypes.SNOWFLAKE,
          mob.getX(),
          mob.getY() + mob.getBbHeight() * 0.5,
          mob.getZ(),
          8,
          0.3,
          0.4,
          0.3,
          0.02);
    }
    world.playSound(
        null,
        player.blockPosition(),
        SoundEvents.POWDER_SNOW_BREAK,
        SoundSource.PLAYERS,
        0.8F,
        1.25F);
    world.sendParticles(
        ParticleTypes.SNOWFLAKE,
        player.getX(),
        player.getY() + 0.8,
        player.getZ(),
        20 + 8 * level,
        radius * 0.45,
        0.7,
        radius * 0.45,
        0.04);
  }

  private static void leap(ServerPlayer player, int level, int difficulty) {
    Vec3 look = player.getLookAngle();
    double speed = SpellProgression.leapVelocity(level, difficulty);
    player.setDeltaMovement(look.x * 0.32, speed, look.z * 0.32);
    player.hurtMarked = true;
    player.addEffect(
        new MobEffectInstance(MobEffects.SLOW_FALLING, 60 + 20 * level, 0, false, false, true));
    ServerLevel world = player.serverLevel();
    world.playSound(
        null,
        player.blockPosition(),
        SoundEvents.ENDER_DRAGON_FLAP,
        SoundSource.PLAYERS,
        0.45F,
        1.5F);
    world.sendParticles(
        ParticleTypes.CLOUD,
        player.getX(),
        player.getY(),
        player.getZ(),
        14,
        0.35,
        0.1,
        0.35,
        0.04);
  }

  private static void lightning(ServerPlayer player, int level, int difficulty) {
    ServerLevel world = player.serverLevel();
    int range = SpellProgression.lightningRange(level);
    Vec3 strike = player.getEyePosition().add(player.getLookAngle().scale(range));
    HitResult hit = player.pick(range, 0.0F, false);
    if (hit.getType() != HitResult.Type.MISS) {
      strike = hit.getLocation();
    }
    LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(world);
    if (bolt != null) {
      bolt.moveTo(strike.x, strike.y, strike.z);
      bolt.setVisualOnly(true);
      bolt.setCause(player);
      world.addFreshEntity(bolt);
    }
    double radius = SpellProgression.lightningRadius(level);
    float damage = SpellProgression.lightningDamage(level, difficulty);
    AABB box =
        new AABB(
            strike.x - radius,
            strike.y - 2.0,
            strike.z - radius,
            strike.x + radius,
            strike.y + 4.0,
            strike.z + radius);
    for (Mob mob : world.getEntitiesOfClass(Mob.class, box, Mob::isAlive)) {
      mob.hurt(player.damageSources().magic(), damage);
      world.sendParticles(
          ParticleTypes.ELECTRIC_SPARK,
          mob.getX(),
          mob.getY() + mob.getBbHeight() * 0.5,
          mob.getZ(),
          10,
          0.25,
          0.3,
          0.25,
          0.05);
    }
    world.sendParticles(
        ParticleTypes.ELECTRIC_SPARK, strike.x, strike.y + 0.2, strike.z, 24, 0.4, 0.5, 0.4, 0.08);
    world.playSound(
        null,
        BlockPos.containing(strike),
        SoundEvents.LIGHTNING_BOLT_THUNDER,
        SoundSource.PLAYERS,
        0.8F,
        1.1F);
  }

  private static void veil(ServerPlayer player, int level, int difficulty) {
    int seconds = SpellProgression.veilSeconds(level, difficulty);
    player.addEffect(
        new MobEffectInstance(MobEffects.INVISIBILITY, 20 * seconds, 0, false, false, true));
    ServerLevel world = player.serverLevel();
    world.playSound(
        null, player.blockPosition(), SoundEvents.PHANTOM_SWOOP, SoundSource.PLAYERS, 0.55F, 1.35F);
    world.sendParticles(
        ParticleTypes.SMOKE,
        player.getX(),
        player.getY() + 0.7,
        player.getZ(),
        18 + 6 * level,
        0.4,
        0.5,
        0.4,
        0.03);
  }

  private static void lumen(ServerPlayer player, int level, int difficulty) {
    int seconds = SpellProgression.lumenSeconds(level, difficulty);
    player.removeEffect(MobEffects.DARKNESS);
    player.addEffect(
        new MobEffectInstance(MobEffects.NIGHT_VISION, 20 * seconds, 0, false, false, true));
    ServerLevel world = player.serverLevel();
    world.playSound(
        null,
        player.blockPosition(),
        SoundEvents.AMETHYST_BLOCK_CHIME,
        SoundSource.PLAYERS,
        0.6F,
        1.4F);
    world.sendParticles(
        ParticleTypes.END_ROD,
        player.getX(),
        player.getY() + 1.4,
        player.getZ(),
        10 + 4 * level,
        0.5,
        0.5,
        0.5,
        0.02);
  }

  private static void strength(ServerPlayer player, int level, int difficulty) {
    int seconds = SpellProgression.strengthSeconds(level, difficulty);
    player.addEffect(
        new MobEffectInstance(
            MobEffects.DAMAGE_BOOST,
            20 * seconds,
            SpellProgression.strengthAmplifier(level) - 1,
            false,
            true,
            true));
    ServerLevel world = player.serverLevel();
    world.playSound(
        null,
        player.blockPosition(),
        SoundEvents.PLAYER_ATTACK_STRONG,
        SoundSource.PLAYERS,
        0.7F,
        1.2F);
    world.sendParticles(
        ParticleTypes.CRIT,
        player.getX(),
        player.getY() + 1.0,
        player.getZ(),
        14 + 6 * level,
        0.5,
        0.5,
        0.5,
        0.08);
  }

  private static void tide(ServerPlayer player, int level, int difficulty) {
    int seconds = SpellProgression.tideSeconds(level, difficulty);
    player.addEffect(
        new MobEffectInstance(MobEffects.WATER_BREATHING, 20 * seconds, 0, false, true, true));
    player.addEffect(
        new MobEffectInstance(
            MobEffects.DOLPHINS_GRACE,
            20 * SpellProgression.tideGraceSeconds(level, difficulty),
            0,
            false,
            true,
            true));
    ServerLevel world = player.serverLevel();
    world.playSound(
        null, player.blockPosition(), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 0.7F, 1.2F);
    world.sendParticles(
        ParticleTypes.BUBBLE,
        player.getX(),
        player.getY() + 0.8,
        player.getZ(),
        16 + 6 * level,
        0.5,
        0.5,
        0.5,
        0.04);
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
