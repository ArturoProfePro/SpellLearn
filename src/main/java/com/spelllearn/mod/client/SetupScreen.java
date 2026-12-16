package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.server.WorldSetup;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Button.OnPress;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class SetupScreen extends Screen {
  private static final int W = 320;
  private static final int GOLD = 16766554;
  private static final int PLAYER = 7268095;
  private static final int LABEL = 13159642;
  private static final int GREY = 9476266;
  private final Random random = new Random();
  private final String suggested;
  private EditBox box;
  private String judge = ClientConfig.judgeReady("fast") ? "fast" : "rhythm";
  private int top;
  private boolean sent;
  private boolean noKey;
  private final boolean host = ClientBattle.host();

  SetupScreen(String suggested) {
    super(Component.translatableWithFallback("spelllearn.setup.title", "SPELLLEARN"));
    this.suggested = suggested;
  }

  private boolean hasKey() {
    return ClientConfig.judgeReady(this.judge);
  }

  protected void init() {
    this.top = Math.max(6, (this.height - 236) / 2);
    int left = this.width / 2 - 160;
    String typed =
        this.box != null
            ? this.box.getValue()
            : (this.suggested.isEmpty()
                ? RapNames.random(this.random, ClientBattle.lang())
                : this.suggested);
    this.box =
        new EditBox(
            this.font,
            left,
            this.top + 80,
            224,
            20,
            Component.translatableWithFallback("spelllearn.setup.alias", "Имя кандидата"));
    this.box.setMaxLength(24);
    this.box.setValue(typed);
    this.box.setTextColor(7268095);
    this.addRenderableWidget(this.box);
    this.setInitialFocus(this.box);
    this.addRenderableWidget(
        new SetupScreen.Plate(
            left + 320 - 90,
            this.top + 80,
            90,
            20,
            Component.translatableWithFallback("spelllearn.setup.random", "Случайный"),
            b -> this.box.setValue(RapNames.random(this.random, ClientBattle.lang())),
            () -> false));
    int pw = 104;
    SetupScreen.Plate settings =
        new SetupScreen.Plate(
            left + 320 - 64,
            this.top + 212,
            64,
            16,
            Component.translatableWithFallback("spelllearn.api.title", "Настройки ИИ"),
            b -> {
              this.noKey = false;
              this.minecraft.setScreen(new ApiScreen(this));
            },
            () -> false);
    settings.active = this.host;
    this.addRenderableWidget(settings);
    if (this.host) {
      this.addRenderableWidget(
          new SetupScreen.Plate(
              left,
              this.top + 128,
              pw,
              30,
              Component.translatableWithFallback("spelllearn.setup.fast", "Быстрый экзаменатор"),
              b -> this.pick("fast"),
              () -> this.judge.equals("fast")));
      this.addRenderableWidget(
          new SetupScreen.Plate(
              left + pw + 4,
              this.top + 128,
              pw,
              30,
              Component.translatableWithFallback("spelllearn.setup.accurate", "Точный экзаменатор"),
              b -> this.pick("accurate"),
              () -> this.judge.equals("accurate")));
      this.addRenderableWidget(
          new SetupScreen.Plate(
              left + 2 * (pw + 4),
              this.top + 128,
              320 - 2 * (pw + 4),
              30,
              Component.translatableWithFallback("spelllearn.setup.rhythm", "Оффлайн (без ИИ)"),
              b -> this.pick("rhythm"),
              () -> this.judge.equals("rhythm")));
    }

    this.addRenderableWidget(
        new SetupScreen.Plate(
            left,
            this.top + 212,
            64,
            16,
            Component.translatableWithFallback("spelllearn.mic.title", "Микрофон"),
            b -> this.minecraft.setScreen(new MicScreen(this)),
            () -> false));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 - 70,
            this.top + 208,
            140,
            24,
            Component.translatableWithFallback("spelllearn.setup.done", "Готово"),
            b -> this.done(),
            () -> true));
  }

  private void pick(String mode) {
    this.judge = mode;
    this.noKey = false;
  }

  private void done() {
    if (!this.sent) {
      if (this.host && WorldSetup.ai(this.judge) && !this.hasKey()) {
        this.noKey = true;
        SpellLearnMod.LOGGER.info("Setup screen no key judge={}", this.judge);
      } else {
        this.sent = true;
        String alias =
            this.box.getValue().isBlank()
                ? RapNames.random(this.random, ClientBattle.lang())
                : this.box.getValue();
        ClientBattle.choose(alias, this.host ? this.judge : ClientBattle.worldJudge());
        this.onClose();
      }
    }
  }

  public boolean shouldCloseOnEsc() {
    return false;
  }

  public boolean isPauseScreen() {
    return false;
  }

  public boolean keyPressed(int key, int scan, int mods) {
    if ((key == 257 || key == 335) && this.box.isFocused()) {
      this.done();
      return true;
    } else {
      return super.keyPressed(key, scan, mods);
    }
  }

  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, -536212976);
    int cx = this.width / 2;
    int left = cx - 160;
    this.text(g, this.title, cx, this.top, 3.0F, 16766554);
    this.text(
        g,
        Component.translatableWithFallback("spelllearn.setup.subtitle", "Первичная настройка"),
        cx,
        this.top + 30,
        1.5F,
        16777215);
    g.fill(left - 12, this.top + 50, left + 320 + 12, this.top + 200, -233828328);
    g.renderOutline(left - 12, this.top + 50, 344, 150, -12828584);
    g.drawString(
        this.font,
        Component.translatableWithFallback("spelllearn.setup.alias", "Псевдоним"),
        left,
        this.top + 64,
        13159642,
        false);
    g.drawString(
        this.font,
        Component.translatableWithFallback("spelllearn.setup.judge", "ИИ-экзаменатор IELTS"),
        left,
        this.top + 112,
        13159642,
        false);
    if (!this.host) {
      this.renderWorldJudge(g, cx, left);
      super.render(g, mouseX, mouseY, partialTick);
    } else {
      Component hint =
          this.judge.equals("fast")
              ? Component.translatableWithFallback(
                  "spelllearn.setup.hint_fast", "Вердикт за ~5 секунд.")
              : (this.judge.equals("accurate")
                  ? Component.translatableWithFallback(
                      "spelllearn.setup.hint_accurate", "Вердикт за 10–25 секунд.")
                  : Component.translatableWithFallback(
                      "spelllearn.setup.hint_rhythm", "Итог — только попадание слов в доли."));
      int y = this.top + 164;

      for (FormattedCharSequence line : this.wrap(hint)) {
        g.drawCenteredString(this.font, line, cx, y, 13159642);
        y += 10;
      }

      if (this.noKey) {
        Component warn =
            !ClientConfig.groqKey.isBlank()
                ? Component.translatableWithFallback(
                    "spelllearn.setup.no_gemini",
                    "Точный судья работает только с ключом Gemini (ai_key). С ключом Groq — быстрый судья.")
                : Component.translatableWithFallback(
                    "spelllearn.setup.no_key",
                    "Для ИИ-экзаменатора нужен ключ Gemini, Groq или OpenCode: открой «AI Settings» в меню или нажми H в кодексе.");
        y = this.top + 177;

        for (FormattedCharSequence line : this.wrap(warn)) {
          g.drawCenteredString(this.font, line, cx, y, 9476266);
          y += 10;
        }
      }

      super.render(g, mouseX, mouseY, partialTick);
    }
  }

  private void renderWorldJudge(GuiGraphics g, int cx, int left) {
    String mode = ClientBattle.worldJudge();
    Component name =
        mode.equals("fast")
            ? Component.translatableWithFallback("spelllearn.setup.fast", "Быстрый судья")
            : (mode.equals("accurate")
                ? Component.translatableWithFallback("spelllearn.setup.accurate", "Точный судья")
                : Component.translatableWithFallback("spelllearn.setup.rhythm", "Только ритм"));
    Component line =
        Component.translatableWithFallback(
            "spelllearn.setup.world_judge", "Судья в этом мире: %s", new Object[] {name});
    g.fill(left, this.top + 128, left + 320, this.top + 158, -14934486);
    g.renderOutline(left, this.top + 128, 320, 30, -12828584);
    g.drawCenteredString(this.font, line, cx, this.top + 139, 16766554);
    Component hint =
        WorldSetup.ai(mode) && !ClientBattle.aiReady()
            ? Component.translatableWithFallback(
                "spelllearn.setup.world_no_key", "У сервера мира нет ключа — судит ритм.")
            : Component.translatableWithFallback(
                "spelllearn.setup.world_hint", "Судью выбирает хозяин мира, судит сервер.");
    int y = this.top + 164;

    for (FormattedCharSequence l : this.wrap(hint)) {
      g.drawCenteredString(this.font, l, cx, y, 13159642);
      y += 10;
    }
  }

  private List<FormattedCharSequence> wrap(Component c) {
    List<FormattedCharSequence> lines = this.font.split(c, 320);
    return lines.size() > 2 ? lines.subList(0, 2) : lines;
  }

  private void text(GuiGraphics g, Component c, int cx, int y, float scale, int color) {
    int w = this.font.width(c);
    float s = Math.min(scale, (this.width - 16.0F) / Math.max(1, w));
    g.pose().pushPose();
    g.pose().translate(cx, y, 0.0F);
    g.pose().scale(s, s, 1.0F);
    g.drawString(this.font, c, -w / 2, 0, color, true);
    g.pose().popPose();
  }

  static final class Plate extends Button {
    private final BooleanSupplier selected;

    Plate(int x, int y, int w, int h, Component text, OnPress press, BooleanSupplier selected) {
      super(x, y, w, h, text, press, DEFAULT_NARRATION);
      this.selected = selected;
    }

    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
      boolean on = this.selected.getAsBoolean();
      int x = this.getX();
      int y = this.getY();
      int w = this.getWidth();
      int h = this.getHeight();
      int fill =
          !this.active
              ? -15329505
              : (on ? -13946810 : (this.isHoveredOrFocused() ? -14407624 : -14934486));
      int edge =
          !this.active
              ? -14013384
              : (on ? -10662 : (this.isHoveredOrFocused() ? -9801584 : -12828584));
      g.fill(x, y, x + w, y + h, fill);
      g.renderOutline(x, y, w, h, edge);
      if (on && this.active) {
        g.renderOutline(x + 1, y + 1, w - 2, h - 2, edge);
      }

      Font font = Minecraft.getInstance().font;
      int color = !this.active ? 5922416 : (on ? 16766554 : 16777215);
      g.drawCenteredString(font, this.getMessage(), x + w / 2, y + (h - 8) / 2, color);
    }
  }
}
