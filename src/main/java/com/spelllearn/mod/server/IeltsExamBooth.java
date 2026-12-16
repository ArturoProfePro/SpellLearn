package com.spelllearn.mod.server;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.migration.LegacyMigration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Spawns a detailed 3D IELTS Examination Desk scene (desk surface, legs, desk mat, exam paper, desk
 * lamp, examiner mini-lectern, candidate wooden chair + seating marker, and floating status
 * hologram) with a brief seating cutscene. Uses pure Display/Marker entities so no world blocks are
 * ever modified, and registers all entities BEFORE addFreshEntity so they never get orphaned.
 */
public final class IeltsExamBooth {
  public static final String TAG = "spelllearn_exam_booth";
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
    List<Entity> visuals = new ArrayList<>();

    try {
      // Cutscene framing: smoothly face the exam desk & examiner
      if (!player.hasDisconnected()) {
        player.connection.teleport(origin.x, origin.y, origin.z, yaw, 7.0F);
      }

      // 1. Invisible Marker ArmorStand seated precisely on the candidate's wooden chair
      if (!player.isPassenger() && !player.getAbilities().flying && player.onGround()) {
        chair = EntityType.ARMOR_STAND.create(level);
        if (chair != null) {
          chair.setPos(origin.x, origin.y - 0.12, origin.z);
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

      // 2. Candidate's Wooden Chair (seat + backrest + side legs) behind/under the player
      addPart(
          visuals,
          level,
          origin.x,
          origin.y,
          origin.z,
          yaw,
          Blocks.SPRUCE_PLANKS.defaultBlockState(),
          -0.31F,
          0.36F,
          -0.30F,
          0.62F,
          0.08F,
          0.56F);
      addPart(
          visuals,
          level,
          origin.x,
          origin.y,
          origin.z,
          yaw,
          Blocks.SPRUCE_PLANKS.defaultBlockState(),
          -0.31F,
          0.44F,
          -0.32F,
          0.62F,
          0.68F,
          0.08F);
      addPart(
          visuals,
          level,
          origin.x,
          origin.y,
          origin.z,
          yaw,
          Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),
          -0.29F,
          0.0F,
          -0.28F,
          0.08F,
          0.38F,
          0.52F);
      addPart(
          visuals,
          level,
          origin.x,
          origin.y,
          origin.z,
          yaw,
          Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),
          0.21F,
          0.0F,
          -0.28F,
          0.08F,
          0.38F,
          0.52F);

      // 3. 3D Examination Desk (~1.05 blocks in front of candidate)
      double deskX = origin.x + nx * 1.05;
      double deskZ = origin.z + nz * 1.05;

      // Tabletop (wide dark oak desk)
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.DARK_OAK_PLANKS.defaultBlockState(),
          -0.92F,
          0.72F,
          -0.44F,
          1.84F,
          0.10F,
          0.88F);
      // Left & right solid desk legs
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),
          -0.84F,
          0.0F,
          -0.36F,
          0.12F,
          0.72F,
          0.72F);
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(),
          0.72F,
          0.0F,
          -0.36F,
          0.12F,
          0.72F,
          0.72F);
      // Front modesty panel (faces examiner)
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.SPRUCE_PLANKS.defaultBlockState(),
          -0.76F,
          0.18F,
          0.26F,
          1.52F,
          0.54F,
          0.07F);
      // Green exam desk mat
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.GREEN_CARPET.defaultBlockState(),
          -0.55F,
          0.82F,
          -0.28F,
          1.10F,
          0.03F,
          0.56F);
      // White exam sheet right in front of candidate
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.WHITE_CARPET.defaultBlockState(),
          -0.22F,
          0.85F,
          -0.20F,
          0.44F,
          0.02F,
          0.32F);
      // Warm desk lantern on left corner
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.LANTERN.defaultBlockState(),
          -0.80F,
          0.82F,
          0.04F,
          0.42F,
          0.42F,
          0.42F);
      // Examiner mini-lectern / book stand on right corner
      addPart(
          visuals,
          level,
          deskX,
          origin.y,
          deskZ,
          yaw,
          Blocks.LECTERN.defaultBlockState(),
          0.38F,
          0.82F,
          -0.02F,
          0.44F,
          0.44F,
          0.44F);

      // 4. Floating Exam Hologram above the desk visible to all players
      Display.TextDisplay sign = EntityType.TEXT_DISPLAY.create(level);
      if (sign != null) {
        sign.setPos(deskX, origin.y + 2.15, deskZ);
        sign.setInvulnerable(true);
        sign.setNoGravity(true);
        Component text =
            Component.literal("IELTS EXAM DESK · " + skillLabel.toUpperCase())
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
        visuals.add(sign);
      }

      // Register BEFORE addFreshEntity so EntityJoinLevelEvent never treats them as orphans!
      ACTIVE.put(player.getUUID(), new Booth(origin, chair, List.copyOf(visuals)));

      if (chair != null) {
        level.addFreshEntity(chair);
        player.startRiding(chair, true);
      }
      for (Entity part : visuals) {
        level.addFreshEntity(part);
      }

      // Cutscene feedback: book page sound + subtle golden particles + status message
      level.playSound(
          null,
          deskX,
          origin.y + 1.0,
          deskZ,
          SoundEvents.BOOK_PAGE_TURN,
          SoundSource.PLAYERS,
          0.85F,
          1.0F);
      level.sendParticles(
          ParticleTypes.ENCHANT, deskX, origin.y + 1.15, deskZ, 18, 0.55, 0.25, 0.55, 0.05);
      player.displayClientMessage(
          Component.literal("[IELTS] Seated at Exam Desk · Preparing Examiner...")
              .withStyle(ChatFormatting.GOLD),
          true);
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Failed spawning IELTS exam booth: {}", e.toString());
      ACTIVE.remove(player.getUUID());
      discardSafe(chair);
      for (Entity part : visuals) {
        discardSafe(part);
      }
    }
  }

  private static void addPart(
      List<Entity> out,
      ServerLevel level,
      double x,
      double y,
      double z,
      float yaw,
      BlockState state,
      float tx,
      float ty,
      float tz,
      float sx,
      float sy,
      float sz) {
    Display.BlockDisplay d = EntityType.BLOCK_DISPLAY.create(level);
    if (d == null) {
      return;
    }
    d.setPos(x, y, z);
    d.setYRot(yaw);
    d.setInvulnerable(true);
    d.setNoGravity(true);
    CompoundTag nbt = new CompoundTag();
    d.saveWithoutId(nbt);
    nbt.put("block_state", NbtUtils.writeBlockState(state));
    CompoundTag tr = new CompoundTag();
    tr.put("translation", floatList(tx, ty, tz));
    tr.put("scale", floatList(sx, sy, sz));
    tr.put("left_rotation", floatList(0.0F, 0.0F, 0.0F, 1.0F));
    tr.put("right_rotation", floatList(0.0F, 0.0F, 0.0F, 1.0F));
    nbt.put("transformation", tr);
    nbt.put("Rotation", floatList(yaw, 0.0F));
    d.load(nbt);
    d.getPersistentData().putBoolean(TAG, true);
    out.add(d);
  }

  private static ListTag floatList(float... vals) {
    ListTag list = new ListTag();
    for (float v : vals) {
      list.add(FloatTag.valueOf(v));
    }
    return list;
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
    for (Entity e : booth.visuals) {
      discardSafe(e);
    }
  }

  public static void clearById(UUID playerId) {
    if (playerId == null) {
      return;
    }
    Booth booth = ACTIVE.remove(playerId);
    if (booth != null) {
      discardSafe(booth.chair);
      for (Entity e : booth.visuals) {
        discardSafe(e);
      }
    }
  }

  public static void clearAll() {
    for (UUID id : new ArrayList<>(ACTIVE.keySet())) {
      clearById(id);
    }
  }

  public static boolean isOrphanBoothEntity(Entity entity) {
    if (entity == null) {
      return false;
    }
    LegacyMigration.migrateExamBooth(entity);
    if (!entity.getPersistentData().getBoolean(TAG)) {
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

  private record Booth(Vec3 origin, ArmorStand chair, List<Entity> visuals) {
    boolean contains(Entity e) {
      if (e == this.chair) {
        return true;
      }
      for (Entity v : this.visuals) {
        if (v == e) {
          return true;
        }
      }
      return false;
    }
  }
}
