package com.spelllearn.mod.client;

import com.spelllearn.mod.client.listening.ListeningMode;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Settings screen for muting Discord and the microphone while a Listening exam is running. */
public final class DiscordListeningScreen extends Screen {
  private static final int GOLD = 16766554;
  private static final int TEXT = 13159642;
  private static final int GREY = 9476266;
  private static final int GOOD = 7267978;
  private static final int BAD = 16738906;
  private static final int BG = -536212976;
  private static final int PANEL = -233828328;
  private static final int BORDER = -12828584;
  private static final int PAD = 12;
  private final Screen parent;
  private int w;
  private int left;
  private int top;
  private int panelY;
  private int panelH;
  private int backY;
  private float titleScale;
  private boolean available;
  private int toggleH;
  private List<FormattedCharSequence> statusLines;
  private List<FormattedCharSequence> backendLines;
  private List<FormattedCharSequence> hintLines;

  public DiscordListeningScreen(Screen parent) {
    super(Component.translatableWithFallback("spelllearn.discord.title", "SpellLearn · Listening"));
    this.parent = parent;
  }

  protected void init() {
    this.w = Math.max(200, Math.min(440, this.width - 24));
    this.left = this.width / 2 - this.w / 2;
    int inner = this.w - 2 * PAD;
    this.available = ListeningMode.available();
    this.titleScale =
        Math.min(
            1.5F,
            Math.max(0.8F, (this.width - 16) / (float) Math.max(1, this.font.width(this.title))));
    int titleH = (int) Math.ceil(9.0F * this.titleScale);

    this.statusLines = this.font.split(statusText(), inner);
    this.backendLines = this.font.split(backendText(), inner);
    this.hintLines = this.font.split(hintText(), inner);
    List<FormattedCharSequence> toggleLines = this.font.split(toggleText(), inner - 16);

    this.toggleH = Math.max(24, toggleLines.size() * 10 + 14);
    int statusH = this.statusLines.size() * 10;
    int backendH = this.backendLines.size() * 10;
    int hintH = this.hintLines.size() * 10;
    this.panelH = PAD + statusH + 4 + backendH + 12 + this.toggleH + 12 + hintH + 14;
    int totalH = titleH + 12 + this.panelH + 14 + 20;
    this.top = Math.max(6, (this.height - totalH) / 2);
    this.panelY = this.top + titleH + 12;
    this.backY = this.panelY + this.panelH + 14;

    this.addRenderableWidget(
        new Toggle(
            this.left + PAD,
            this.panelY + PAD + statusH + 4 + backendH + 12,
            inner,
            this.toggleH,
            toggleText()));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 - 60,
            this.backY,
            120,
            20,
            Component.translatableWithFallback("spelllearn.discord.back", "Назад"),
            b -> this.onClose(),
            () -> true));
  }

  private void toggle() {
    ListeningMode.toggle();
    this.rebuildWidgets();
  }

  private Component statusText() {
    return this.available
        ? Component.translatableWithFallback("spelllearn.discord.available", "Доступно")
        : Component.translatableWithFallback(
            "spelllearn.discord.unavailable", "На этой ОС реализация не подключена");
  }

  private static Component backendText() {
    String backend = ListeningMode.backendName();
    String name = backend == null || backend.isBlank() ? "—" : backend;
    return Component.translatableWithFallback("spelllearn.discord.backend", "Бэкенд: %s", name);
  }

  private static Component hintText() {
    return Component.translatableWithFallback(
        "spelllearn.discord.hint",
        "Во время Listening (IELTS Listening / English и Hören / Deutsch) звук Discord и микрофон"
            + " выключаются, а после окончания возвращается прежнее состояние (если микрофон был"
            + " выключен — он останется выключенным). На Linux нужна отдельная реализация.");
  }

  private static Component toggleText() {
    return Component.translatableWithFallback(
        "spelllearn.discord.toggle",
        "%s Выключать Discord во время Listening",
        Component.literal(ListeningMode.enabled() ? "[✓]" : "[ ]"));
  }

  public void onClose() {
    this.minecraft.setScreen(this.parent);
  }

  public boolean isPauseScreen() {
    return false;
  }

  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, BG);
    int cx = this.width / 2;
    g.pose().pushPose();
    g.pose().translate(cx, this.top, 0.0F);
    g.pose().scale(this.titleScale, this.titleScale, 1.0F);
    g.drawString(this.font, this.title, -this.font.width(this.title) / 2, 0, GOLD, true);
    g.pose().popPose();

    g.fill(this.left - 10, this.panelY, this.left + this.w + 10, this.panelY + this.panelH, PANEL);
    g.renderOutline(this.left - 10, this.panelY, this.w + 20, this.panelH, BORDER);

    int y = this.panelY + PAD;
    for (FormattedCharSequence line : this.statusLines) {
      g.drawString(
          this.font, line, cx - this.font.width(line) / 2, y, this.available ? GOOD : BAD, false);
      y += 10;
    }
    y += 4;
    for (FormattedCharSequence line : this.backendLines) {
      g.drawString(this.font, line, cx - this.font.width(line) / 2, y, GREY, false);
      y += 10;
    }
    y += 12 + this.toggleH + 12;
    for (FormattedCharSequence line : this.hintLines) {
      g.drawString(this.font, line, this.left + PAD, y, TEXT, false);
      y += 10;
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private final class Toggle extends Button {
    Toggle(int x, int y, int w, int h, Component text) {
      super(x, y, w, h, text, b -> DiscordListeningScreen.this.toggle(), DEFAULT_NARRATION);
    }

    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
      boolean on = ClientConfig.discordListeningMode;
      int x = this.getX();
      int y = this.getY();
      int width = this.width;
      int height = this.height;
      int fill = on ? -13946810 : (this.isHoveredOrFocused() ? -14407624 : -14934486);
      int edge = on ? -10662 : (this.isHoveredOrFocused() ? -9801584 : -12828584);
      g.fill(x, y, x + width, y + height, fill);
      g.renderOutline(x, y, width, height, edge);
      if (on) {
        g.renderOutline(x + 1, y + 1, width - 2, height - 2, edge);
      }

      Font font = DiscordListeningScreen.this.font;
      int color = on ? GOLD : 16777215;
      List<FormattedCharSequence> lines = font.split(this.getMessage(), width - 16);
      int ty = y + (height - lines.size() * 10) / 2 + 1;
      for (FormattedCharSequence line : lines) {
        g.drawString(font, line, x + (width - font.width(line)) / 2, ty, color, false);
        ty += 10;
      }
    }
  }
}
