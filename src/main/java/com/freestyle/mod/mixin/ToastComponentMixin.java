package com.freestyle.mod.mixin;

import com.freestyle.mod.client.Session;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastComponent.class)
public class ToastComponentMixin {
  @Inject(method = "render", at = @At("HEAD"), cancellable = true)
  private void freestyle$hideDuringBattle(GuiGraphics g, CallbackInfo ci) {
    if (Session.inBattle()) {
      ci.cancel();
    }
  }
}
