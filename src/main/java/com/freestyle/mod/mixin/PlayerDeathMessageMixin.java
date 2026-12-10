package com.freestyle.mod.mixin;

import com.freestyle.mod.server.BattleDamage;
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
  @Unique private DamageSource freestyle$deathSource;

  @Inject(method = "die", at = @At("HEAD"))
  private void freestyle$rememberSource(DamageSource source, CallbackInfo ci) {
    this.freestyle$deathSource = source;
  }

  private boolean freestyle$battleDeath() {
    return this.freestyle$deathSource != null && BattleDamage.isOurs(this.freestyle$deathSource);
  }

  @Redirect(
      method = "die",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/server/players/PlayerList;broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V"))
  private void freestyle$toAll(PlayerList list, Component text, boolean overlay) {
    if (!this.freestyle$battleDeath()) {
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
  private void freestyle$toTeam(PlayerList list, Player player, Component text) {
    if (!this.freestyle$battleDeath()) {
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
  private void freestyle$toOthers(PlayerList list, Player player, Component text) {
    if (!this.freestyle$battleDeath()) {
      list.broadcastSystemToAllExceptTeam(player, text);
    }
  }
}
