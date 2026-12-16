package com.spelllearn.mod.mixin;

import com.spelllearn.mod.client.ClientBattle;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class BattleMouseMixin {
  @Shadow private double accumulatedDX;
  @Shadow private double accumulatedDY;

  @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
  private void spelllearn$lockCamera(CallbackInfo ci) {
    if (ClientBattle.locked()) {
      this.accumulatedDX = 0.0;
      this.accumulatedDY = 0.0;
      ci.cancel();
    }
  }
}
