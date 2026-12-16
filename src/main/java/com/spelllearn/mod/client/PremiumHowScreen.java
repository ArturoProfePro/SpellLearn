package com.spelllearn.mod.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class PremiumHowScreen extends Screen {
  static final String CONTACT = "@off_vkm_owner";
  private static final int W = 320;
  private static final int GOLD = 16766554;
  private static final int LABEL = 13159642;
  private static final int GOOD = 7267978;
  private final Screen parent;
  private int top;
  private long copiedAt;
  private static final String HOW =
      "Нужен премиум-ключ для записи ролика или стрима? Напиши в Telegram на аккаунт @off_vkm_owner. Если посчитаем нужным — выдадим ключ.";

  PremiumHowScreen(Screen parent) {
    super(Component.translatableWithFallback("spelllearn.premium.how", "Как получить ключ"));
    this.parent = parent;
  }

  protected void init() {
    this.top = Math.max(4, (this.height - 160) / 2);
    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 - 124,
            this.top + 136,
            120,
            20,
            Component.translatableWithFallback("spelllearn.premium.copy", "Скопировать ник"),
            b -> {
              this.minecraft.keyboardHandler.setClipboard("@off_vkm_owner");
              this.copiedAt = System.currentTimeMillis();
            },
            () -> false));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 + 4,
            this.top + 136,
            120,
            20,
            Component.translatableWithFallback("spelllearn.help.back", "Назад"),
            b -> this.onClose(),
            () -> true));
  }

  public void onClose() {
    this.minecraft.setScreen(this.parent);
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, -536212976);
    int cx = this.width / 2;
    int left = cx - 160;
    g.pose().pushPose();
    g.pose().translate(cx, this.top, 0.0F);
    g.pose().scale(1.5F, 1.5F, 1.0F);
    g.drawString(this.font, this.title, -this.font.width(this.title) / 2, 0, 16766554, true);
    g.pose().popPose();
    g.fill(left - 12, this.top + 18, left + 320 + 12, this.top + 130, -233828328);
    g.renderOutline(left - 12, this.top + 18, 344, 112, -12828584);
    int y = this.top + 30;

    for (FormattedCharSequence line :
        this.font.split(
            Component.translatableWithFallback(
                "spelllearn.premium.how_text",
                "Нужен премиум-ключ для записи ролика или стрима? Напиши в Telegram на аккаунт @off_vkm_owner. Если посчитаем нужным — выдадим ключ."),
            320)) {
      g.drawCenteredString(this.font, line, cx, y, 13159642);
      y += 10;
    }

    g.pose().pushPose();
    g.pose().translate(cx, this.top + 84, 0.0F);
    g.pose().scale(2.0F, 2.0F, 1.0F);
    g.drawString(
        this.font, "@off_vkm_owner", -this.font.width("@off_vkm_owner") / 2, 0, 16766554, true);
    g.pose().popPose();
    if (System.currentTimeMillis() - this.copiedAt < 2500L) {
      g.drawCenteredString(
          this.font,
          Component.translatableWithFallback("spelllearn.premium.copied", "Ник скопирован."),
          cx,
          this.top + 112,
          7267978);
    }

    super.render(g, mouseX, mouseY, partialTick);
  }
}
