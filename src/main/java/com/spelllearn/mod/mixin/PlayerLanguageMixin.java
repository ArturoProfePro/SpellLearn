package com.spelllearn.mod.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class PlayerLanguageMixin {
  @Shadow(remap = false)
  private String language;

  @Inject(method = "restoreFrom", at = @At("TAIL"))
  private void spelllearn$keepLanguage(ServerPlayer old, boolean alive, CallbackInfo ci) {
    this.language = old.getLanguage();
  }
}
