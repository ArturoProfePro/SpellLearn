package com.spelllearn.mod.mixin;

import com.spelllearn.mod.server.BattleDamage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class PlayerDeathMessageMixin {
  @Unique private DamageSource spelllearn$deathSource;

  @Inject(method = "die", at = @At("HEAD"))
  private void spelllearn$rememberSource(DamageSource source, CallbackInfo ci) {
    this.spelllearn$deathSource = source;
  }

  private boolean spelllearn$battleDeath() {
    return this.spelllearn$deathSource != null && BattleDamage.isOurs(this.spelllearn$deathSource);
  }

  @Redirect(
      method = "die",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
  private void spelllearn$toAll(PlayerList list, Component text, boolean overlay) {
    if (!this.spelllearn$battleDeath()) {
      list.broadcastSystemMessage(text, overlay);
    }
  }

  @Redirect(
      method = "die",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/server/players/PlayerList;broadcastSystemToTeam(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;)V"))
  private void spelllearn$toTeam(PlayerList list, Player player, Component text) {
    if (!this.spelllearn$battleDeath()) {
      list.broadcastSystemToTeam(player, text);
    }
  }

  @Redirect(
      method = "die",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/server/players/PlayerList;broadcastSystemToAllExceptTeam(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;)V"))
  private void spelllearn$toOthers(PlayerList list, Player player, Component text) {
    if (!this.spelllearn$battleDeath()) {
      list.broadcastSystemToAllExceptTeam(player, text);
    }
  }
}
