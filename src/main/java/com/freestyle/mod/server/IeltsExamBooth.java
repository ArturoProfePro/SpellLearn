package com.freestyle.mod.server;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.IeltsBank;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Spawns a temporary visual IELTS Exam Desk booth in the world for other players in multiplayer
 * (and third-person view): the examinee sits on an invisible marker chair facing the mob examiner
 * across a wooden lectern desk with a floating exam status hologram. Uses pure display/marker
 * entities so no world blocks are ever modified, and auto-cleans up on exam end or restart.
 */
public final class IeltsExamBooth {
  public static final String TAG = "freestyle_exam_booth";
  private static final Map<UUID, Booth> ACTIVE = new ConcurrentHashMap<>();

  private IeltsExamBooth() {}

  public static void spawn(ServerPlayer player, Mob mob, String skillLabel, int targetBandScore) {
    if (player == null
        || mob == null
        || player instanceof FakePlayer
        || !(player.level() instanceof ServerLevel level)) {
      return;
    }
    clear(player);

    Vec3 origin = player.position();
    double dx = mob.getX() - origin.x;
    double dz = mob.getZ() - origin.z;
    double len = Math.hypot(dx, dz);
    double nx;
    double nz;
    if (len < 0.05) {
      double rad = Math.toRadians(player.getYRot());
      nx = -Math.sin(rad);
      nz = Math.cos(rad);
    } else {
      nx = dx / len;
      nz = dz / len;
    }
    float yaw = (float) (Math.toDegrees(Math.atan2(nz, nx)) - 90.0);

    ArmorStand chair = null;
    Display.BlockDisplay desk = null;
    Display.TextDisplay sign = null;

    try {
      // 1. Invisible marker chair so other players see the examinee seated at the desk
      if (!player.isPassenger() && !player.getAbilities().flying && player.onGround()) {
        chair = EntityType.ARMOR_STAND.create(level);
        if (chair != null) {
          chair.setPos(origin.x, origin.y - 0.15, origin.z);
          chair.setYRot(yaw);
          chair.setInvisible(true);
          chair.setInvulnerable(true);
          chair.setNoGravity(true);
          chair.setSilent(true);
          CompoundTag chairNbt = new CompoundTag();
          chair.saveWithoutId(chairNbt);
          chairNbt.putBoolean("Marker", true);
          chair.load(chairNbt);
          chair.getPersistentData().putBoolean(TAG, true);
        }
      }

      // 2. Wooden Lectern desk Display entity placed ~1.1 blocks in front of the player
      double deskX = origin.x + nx * 1.1;
      double deskZ = origin.z + nz * 1.1;
      desk = EntityType.BLOCK_DISPLAY.create(level);
      if (desk != null) {
        desk.setPos(deskX - 0.5, origin.y, deskZ - 0.5);
        desk.setInvulnerable(true);
        desk.setNoGravity(true);
        CompoundTag deskNbt = new CompoundTag();
        desk.saveWithoutId(deskNbt);
        deskNbt.put("block_state", NbtUtils.writeBlockState(Blocks.LECTERN.defaultBlockState()));
        desk.load(deskNbt);
        desk.getPersistentData().putBoolean(TAG, true);
      }

      // 3. Floating Exam Hologram above the desk visible to all players
      sign = EntityType.TEXT_DISPLAY.create(level);
      if (sign != null) {
        sign.setPos(deskX, origin.y + 2.25, deskZ);
        sign.setInvulnerable(true);
        sign.setNoGravity(true);
        Component text =
            Component.literal("IELTS EXAM · " + skillLabel.toUpperCase())
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("\n"))
                .append(
                    Component.literal(
                            player.getName().getString()
                                + " vs "
                                + mob.getName().getString()
                                + " · Target "
                                + IeltsBank.formatBand(targetBandScore))
                        .withStyle(ChatFormatting.AQUA));
        CompoundTag signNbt = new CompoundTag();
        sign.saveWithoutId(signNbt);
        signNbt.putString("text", Component.Serializer.toJson(text));
        signNbt.putString("billboard", "center");
        signNbt.putInt("background", 0xB40D1422);
        signNbt.putByte("shadow", (byte) 1);
        sign.load(signNbt);
        sign.getPersistentData().putBoolean(TAG, true);
      }

      // Register BEFORE addFreshEntity so EntityJoinLevelEvent does not treat them as orphans!
      ACTIVE.put(player.getUUID(), new Booth(origin, chair, desk, sign));

      if (chair != null) {
        level.addFreshEntity(chair);
        player.startRiding(chair, true);
      }
      if (desk != null) {
        level.addFreshEntity(desk);
      }
      if (sign != null) {
        level.addFreshEntity(sign);
      }
    } catch (Exception e) {
      FreestyleMod.LOGGER.warn("Failed spawning IELTS exam booth: {}", e.toString());
      ACTIVE.remove(player.getUUID());
      discardSafe(chair);
      discardSafe(desk);
      discardSafe(sign);
    }
  }

  public static void clear(ServerPlayer player) {
    if (player == null) {
      return;
    }
    Booth booth = ACTIVE.remove(player.getUUID());
    if (booth == null) {
      return;
    }
    if (booth.chair != null && player.getVehicle() == booth.chair) {
      player.stopRiding();
      if (!player.hasDisconnected()) {
        player.connection.teleport(
            booth.origin.x, booth.origin.y, booth.origin.z, player.getYRot(), player.getXRot());
      }
    }
    discardSafe(booth.chair);
    discardSafe(booth.desk);
    discardSafe(booth.sign);
  }

  public static void clearById(UUID playerId) {
    if (playerId == null) {
      return;
    }
    Booth booth = ACTIVE.remove(playerId);
    if (booth != null) {
      discardSafe(booth.chair);
      discardSafe(booth.desk);
      discardSafe(booth.sign);
    }
  }

  public static void clearAll() {
    for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
      clearById(id);
    }
  }

  public static boolean isOrphanBoothEntity(Entity entity) {
    if (entity == null || !entity.getPersistentData().getBoolean(TAG)) {
      return false;
    }
    for (Booth b : ACTIVE.values()) {
      if (b.contains(entity)) {
        return false;
      }
    }
    return true;
  }

  private static void discardSafe(Entity e) {
    if (e != null && !e.isRemoved()) {
      e.discard();
    }
  }

  private record Booth(
      Vec3 origin, ArmorStand chair, Display.BlockDisplay desk, Display.TextDisplay sign) {
    boolean contains(Entity e) {
      return e == this.chair || e == this.desk || e == this.sign;
    }
  }
}
