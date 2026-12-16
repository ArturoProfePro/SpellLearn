package com.freestyle.mod.learning.server;

import com.freestyle.mod.Config;
import com.freestyle.mod.battle.Progress;
import com.freestyle.mod.battle.Tier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Read-only adapter for legacy mob-exam progress. Reads the same persisted {@code
 * PlayerPersisted.freestyle_wins} map and computes required wins with the same {@link
 * Progress#maxWins}/{@link Tier} rules as the battle loop without depending on BattleManager
 * directly (enforced by module boundary tests).
 */
final class BestiaryProgress {
  private static final String WINS = "freestyle_wins";

  private BestiaryProgress() {}

  static int wins(ServerPlayer player, ResourceLocation type) {
    CompoundTag persisted = player.getPersistentData().getCompound("PlayerPersisted");
    CompoundTag wins = persisted.getCompound(WINS);
    return Math.max(0, wins.getInt(type.toString()));
  }

  static int tier(ResourceLocation type, boolean hostile) {
    return Tier.forMob(type, hostile).level;
  }

  static int required(ResourceLocation type, boolean hostile) {
    return Progress.maxWins(tier(type, hostile), Config.PROGRESSION_WINS.get());
  }

  static void setWins(ServerPlayer player, ResourceLocation type, int wins) {
    CompoundTag persisted = player.getPersistentData().getCompound("PlayerPersisted");
    CompoundTag tag = persisted.getCompound(WINS);
    if (wins <= 0) {
      tag.remove(type.toString());
    } else {
      tag.putInt(type.toString(), wins);
    }
    persisted.put(WINS, tag);
    player.getPersistentData().put("PlayerPersisted", persisted);
  }

  static void resetWins(ServerPlayer player) {
    CompoundTag persisted = player.getPersistentData().getCompound("PlayerPersisted");
    persisted.remove(WINS);
    player.getPersistentData().put("PlayerPersisted", persisted);
  }
}
