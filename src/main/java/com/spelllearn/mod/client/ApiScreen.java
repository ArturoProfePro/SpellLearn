package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.JudgeFail;
import com.spelllearn.mod.server.AiJudge;
import com.spelllearn.mod.server.JudgeConfig;
import com.spelllearn.mod.server.WorldSetup;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

public final class ApiScreen extends Screen {
  private static final int ROW = 32;
  private static final int GEMINI = 0;
  private static final int GROQ = 1;
  private static final int URL = 2;
  private static final int MODEL = 3;
  private static final int KEY = 4;
  private static final int PROXY = 5;
  private static final int GOLD = 16766554;
  private static final int LABEL = 13159642;
  private static final int GREY = 9476266;
  private static final int GOOD = 7267978;
  private static final int BAD = 16738906;
  private final Screen parent;
  private final String[] v =
      new String[] {
        ClientConfig.aiKey,
        ClientConfig.groqKey,
        ClientConfig.customUrl,
        ClientConfig.customModel,
        ClientConfig.customKey,
        ClientConfig.proxy,
        ClientConfig.opencodeKey,
        ClientConfig.opencodeModel
      };
  private final boolean[] shown = new boolean[8];
  private final Component[] status = new Component[2];
  private final int[] statusColor = new int[2];
  private int top;
  private int w;
  private int run;
  private boolean checking;
  private float titleScale = 1.5F;

  public ApiScreen(Screen parent) {
    super(Component.translatableWithFallback("spelllearn.api.title", "SpellLearn · AI Settings"));
    this.parent = parent;
  }

  protected void init() {
    this.top = Math.max(4, (this.height - 240) / 2);
    this.w = Math.max(240, Math.min(560, this.width - 60));

    for (int i = 0; i < this.v.length; i++) {
      int n = i;
      boolean secret = secret(i);
      EditBox box =
          new EditBox(
              this.font, this.x(i), this.y(i), this.width(i) - (secret ? 24 : 0), 16, label(i));
      box.setMaxLength(200);
      if (secret) {
        box.setFormatter(
            (s, pos) ->
                FormattedCharSequence.forward(
                    this.shown[n] ? s : "*".repeat(s.length()), Style.EMPTY));
        this.addRenderableWidget(new ApiScreen.Eye(this.x(i) + this.width(i) - 20, this.y(i), n));
      }

      box.setValue(this.v[i]);
      box.moveCursorToStart();
      box.setResponder(s -> this.v[n] = s.strip());
      this.addRenderableWidget(box);
    }

    int left = this.width / 2 - this.w / 2;
    int titleHalf = (int) Math.ceil(this.font.width(this.title) * 1.5F / 2.0F);
    int titleLeft = this.width / 2 - titleHalf;
    int titleRight = this.width / 2 + titleHalf + 8;

    // Nudge the left pair away from a long localized title so nothing overlaps it.
    int helpX = left - 12;
    int micX = left + 52;
    int shift = Math.min(Math.max(0, micX + 60 + 4 - titleLeft), Math.max(0, helpX - 4));
    helpX -= shift;
    micX -= shift;
    this.addRenderableWidget(
        new SetupScreen.Plate(
            helpX,
            this.top - 3,
            60,
            16,
            Component.translatableWithFallback("spelllearn.help.title", "Помощь"),
            b -> this.minecraft.setScreen(new HelpScreen(this)),
            () -> false));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            micX,
            this.top - 3,
            60,
            16,
            Component.translatableWithFallback("spelllearn.mic.title", "Микрофон"),
            b -> this.minecraft.setScreen(new MicScreen(this)),
            () -> false));

    // Discord sits before Premium when both clear the title; on narrow screens it moves into
    // the bottom button row instead of covering the title.
    int panelRight = left + this.w + 12;
    int gap = 4;
    int avail = panelRight - titleRight;
    int topW = Math.min(60, (avail - gap) / 2);
    boolean discordTop = topW >= 50;
    int checkX = this.width / 2 - 124;
    int doneX = this.width / 2 + 4;
    int bottomW = 120;
    int rightStart = panelRight - 60;
    if (discordTop) {
      int premiumX = panelRight - topW;
      int discordX = premiumX - gap - topW;
      rightStart = discordX;
      this.addRenderableWidget(discordPlate(discordX, this.top - 3, topW, 16));
      this.addRenderableWidget(premiumPlate(premiumX, this.top - 3, topW, 16));
    } else {
      this.addRenderableWidget(premiumPlate(panelRight - 60, this.top - 3, 60, 16));
      bottomW = Math.max(72, Math.min(120, (this.width - 48) / 3));
      int start = this.width / 2 - (bottomW * 3 + gap * 2) / 2;
      checkX = start;
      this.addRenderableWidget(discordPlate(start + bottomW + gap, this.top + 216, bottomW, 20));
      doneX = start + 2 * (bottomW + gap);
    }

    // The title stays centered; on tight widths it scales down a little instead of overlapping.
    int cx = this.width / 2;
    int maxHalf = Math.min(cx - (micX + 60) - 3, rightStart - cx - 3);
    this.titleScale =
        Math.max(
            0.5F,
            Math.min(1.5F, Math.max(0, maxHalf) * 2.0F / Math.max(1, this.font.width(this.title))));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            checkX,
            this.top + 216,
            bottomW,
            20,
            Component.translatableWithFallback("spelllearn.api.check", "Проверить"),
            b -> this.check(),
            () -> false));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            doneX,
            this.top + 216,
            bottomW,
            20,
            Component.translatableWithFallback("spelllearn.setup.done", "Готово"),
            b -> {
              if (this.valid()) {
                this.save(() -> {});
                this.onClose();
              }
            },
            () -> true));
  }

  private SetupScreen.Plate discordPlate(int x, int y, int w, int h) {
    return new SetupScreen.Plate(
        x,
        y,
        w,
        h,
        Component.translatableWithFallback("spelllearn.discord.button", "Discord"),
        b -> this.minecraft.setScreen(new DiscordListeningScreen(this)),
        () -> false);
  }

  private SetupScreen.Plate premiumPlate(int x, int y, int w, int h) {
    return new SetupScreen.Plate(
        x,
        y,
        w,
        h,
        Component.translatableWithFallback("spelllearn.premium.title", "Премиум"),
        b -> this.minecraft.setScreen(new PremiumScreen(this)),
        () -> !ClientConfig.premiumKey.isEmpty());
  }

  private static boolean secret(int i) {
    return i != 2 && i != 3 && i != 7;
  }

  private int row(int i) {
    return i < 2 ? i : (i < 4 ? 2 : (i < 6 ? 3 : 4));
  }

  private boolean right(int i) {
    return i == 3 || i == 4 || i == 7;
  }

  private int wide() {
    return (this.w - 8) * 3 / 5;
  }

  private int x(int i) {
    return this.width / 2 - this.w / 2 + (this.right(i) ? this.wide() + 8 : 0);
  }

  private int y(int i) {
    return this.top + 36 + this.row(i) * 32;
  }

  private int width(int i) {
    return i < 2 ? this.w : (this.right(i) ? this.w - 8 - this.wide() : this.wide());
  }

  private static Component label(int i) {
    return switch (i) {
      case 0 ->
          Component.translatableWithFallback(
              "spelllearn.api.gemini", "Ключ Gemini — aistudio.google.com/apikey");
      case 1 ->
          Component.translatableWithFallback(
              "spelllearn.api.groq", "Ключ Groq — console.groq.com/keys");
      case 2 ->
          Component.translatableWithFallback("spelllearn.api.url", "Свой API: адрес (base URL)");
      case 3 -> Component.translatableWithFallback("spelllearn.api.model", "Свой API: модель");
      case 4 -> Component.translatableWithFallback("spelllearn.api.key", "Свой API: ключ");
      case 5 ->
          Component.translatableWithFallback(
              "spelllearn.api.proxy", "Прокси — хост:порт или логин:пароль@хост:порт");
      case 6 ->
          Component.translatableWithFallback(
              "spelllearn.api.opencode_key", "OpenCode Go: ключ (oc_sk_...)");
      default ->
          Component.translatableWithFallback(
              "spelllearn.api.opencode_model", "OpenCode Go: модель распознавания");
    };
  }

  private boolean valid() {
    Component bad =
        this.v[2].isEmpty() != this.v[3].isEmpty()
            ? Component.translatableWithFallback(
                "spelllearn.api.half", "Своему API нужны и адрес, и модель.")
            : (!this.v[5].isEmpty() && JudgeConfig.proxy(this.v[5]) == null
                ? Component.translatableWithFallback(
                    "spelllearn.api.bad_proxy",
                    "Прокси: нужен HTTP-адрес — 127.0.0.1:10809 или логин:пароль@хост:порт.")
                : null);
    if (bad == null) {
      return true;
    }

    this.status[1] = null;
    this.say(0, bad, 16738906);
    return false;
  }

  private void save(Runnable after) {
    ClientConfig.aiKey = this.v[0];
    ClientConfig.groqKey = this.v[1];
    ClientConfig.customUrl = JudgeConfig.url(this.v[2]);
    ClientConfig.customModel = this.v[3];
    ClientConfig.customKey = this.v[4];
    ClientConfig.proxy = this.v[5];
    ClientConfig.opencodeKey = this.v[6];
    ClientConfig.opencodeModel = this.v[7].isBlank() ? "mimo-v2.6-flash" : this.v[7];
    ClientConfig.save();
    SpellLearnMod.LOGGER.info(
        "Api screen saved gemini={} groq={} opencode={} custom={} proxy={}",
        new Object[] {
          this.v[0].isEmpty() ? "none" : "set",
          this.v[1].isEmpty() ? "none" : "set",
          this.v[6].isEmpty() ? "none" : "set",
          ClientConfig.hasCustom() ? "set" : "none",
          this.v[5].isEmpty() ? "none" : "set"
        });
    reload(this.minecraft, after);
  }

  static void reload(Minecraft minecraft, Runnable after) {
    IntegratedServer server = minecraft.getSingleplayerServer();
    if (server == null) {
      // Still on the title screen or creating a world: reload the client-side judge config too.
      JudgeConfig.load();
      after.run();
    } else {
      server.execute(
          () -> {
            WorldSetup.reload(server);
            minecraft.execute(after);
          });
    }
  }

  private void check() {
    if (!this.checking) {
      this.checking = true;
      int mine = ++this.run;
      this.status[0] = this.status[1] = null;
      if (!this.valid()) {
        this.checking = false;
      } else {
        boolean premium = !ClientConfig.premiumKey.isEmpty();
        if (!premium
            && this.v[0].isEmpty()
            && this.v[1].isEmpty()
            && this.v[2].isEmpty()
            && this.v[6].isEmpty()) {
          this.say(
              0,
              Component.translatableWithFallback(
                  "spelllearn.api.no_keys", "Ключи ИИ не заданы — укажи Gemini / Groq / OpenCode."),
              16738906);
          this.checking = false;
        } else {
          this.say(
              0,
              Component.translatableWithFallback(
                  "spelllearn.api.asking", "%s: проверяю…", new Object[] {name("fast")}),
              9476266);
          this.save(
              () ->
                  this.ask(
                      "fast",
                      0,
                      mine,
                      () -> {
                        if (!ClientConfig.judgeReady("accurate")) {
                          this.say(
                              1,
                              Component.translatableWithFallback(
                                  "spelllearn.api.need_gemini",
                                  "%s: нужен ключ Gemini или OpenCode Go.",
                                  new Object[] {name("accurate")}),
                              9476266);
                          this.checking = false;
                        } else {
                          this.say(
                              1,
                              Component.translatableWithFallback(
                                  "spelllearn.api.asking",
                                  "%s: проверяю…",
                                  new Object[] {name("accurate")}),
                              9476266);
                          this.ask("accurate", 1, mine, () -> this.checking = false);
                        }
                      }));
        }
      }
    }
  }

  private void ask(String mode, int row, int mine, Runnable next) {
    try {
      AiJudge.test(mode)
          .whenComplete(
              (answer, err) ->
                  this.minecraft.execute(
                      () -> {
                        if (this.run == mine) {
                          if (err == null) {
                            SpellLearnMod.LOGGER.info(
                                "Api check mode={} ok model={} {}s",
                                new Object[] {mode, answer[0], answer[2]});
                            this.say(
                                row,
                                Component.translatableWithFallback(
                                    "spelllearn.api.ok",
                                    "%s: работает, ответ за %s с.",
                                    new Object[] {name(mode), answer[2]}),
                                7267978);
                          } else {
                            this.fail(mode, row, err.getCause() != null ? err.getCause() : err);
                          }

                          next.run();
                        }
                      }));
    } catch (Exception e) {
      this.fail(mode, row, e);
      next.run();
    }
  }

  private void fail(String mode, int row, Throwable cause) {
    String msg = String.valueOf(cause.getMessage());
    SpellLearnMod.LOGGER.warn("Api check mode={} failed: {}", mode, msg);
    Component why = JudgeFail.reason(msg);
    this.say(
        row,
        Component.translatableWithFallback(
            "spelllearn.api.fail", "%s: %s.", new Object[] {name(mode), why}),
        16738906);
  }

  private static Component name(String mode) {
    return "accurate".equals(mode)
        ? Component.translatableWithFallback("spelllearn.setup.accurate", "Точный экзаменатор")
        : Component.translatableWithFallback("spelllearn.setup.fast", "Быстрый экзаменатор");
  }

  private void say(int row, Component text, int color) {
    this.status[row] = text;
    this.statusColor[row] = color;
  }

  public void removed() {
    this.run++;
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
    int left = cx - this.w / 2;
    g.pose().pushPose();
    g.pose().translate(cx, this.top, 0.0F);
    g.pose().scale(this.titleScale, this.titleScale, 1.0F);
    g.drawString(this.font, this.title, -this.font.width(this.title) / 2, 0, 16766554, true);
    g.pose().popPose();
    g.fill(left - 12, this.top + 18, left + this.w + 12, this.top + 190, -233828328);
    g.renderOutline(left - 12, this.top + 18, this.w + 24, 172, -12828584);

    for (int i = 0; i < this.v.length; i++) {
      g.drawString(this.font, label(i), this.x(i), this.y(i) - 11, 13159642, false);
    }

    for (int i = 0; i < this.status.length; i++) {
      if (this.status[i] != null) {
        List<FormattedCharSequence> lines = this.font.split(this.status[i], this.w + 16);
        if (!lines.isEmpty()) {
          g.drawCenteredString(
              this.font, lines.get(0), cx, this.top + 196 + i * 10, this.statusColor[i]);
        }
      }
    }

    super.render(g, mouseX, mouseY, partialTick);
  }

  private final class Eye extends Button {
    private final int n;

    Eye(int x, int y, int n) {
      super(
          x,
          y,
          20,
          16,
          Component.translatableWithFallback("spelllearn.api.show", "Показать ключ"),
          b -> ApiScreen.this.shown[n] = !ApiScreen.this.shown[n],
          DEFAULT_NARRATION);
      this.n = n;
    }

    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
      int x = this.getX();
      int y = this.getY();
      boolean on = ApiScreen.this.shown[this.n];
      g.fill(
          x, y, x + this.width, y + this.height, this.isHoveredOrFocused() ? -14407624 : -14934486);
      g.renderOutline(
          x,
          y,
          this.width,
          this.height,
          on ? -10662 : (this.isHoveredOrFocused() ? -9801584 : -12828584));
      int c = 0xFF000000 | (on ? 16766554 : 9476266);
      int ex = x + 5;
      int ey = y + 5;
      g.fill(ex + 2, ey, ex + 8, ey + 1, c);
      g.fill(ex + 1, ey + 1, ex + 2, ey + 2, c);
      g.fill(ex + 8, ey + 1, ex + 9, ey + 2, c);
      g.fill(ex, ey + 2, ex + 1, ey + 4, c);
      g.fill(ex + 9, ey + 2, ex + 10, ey + 4, c);
      g.fill(ex + 1, ey + 4, ex + 2, ey + 5, c);
      g.fill(ex + 8, ey + 4, ex + 9, ey + 5, c);
      g.fill(ex + 2, ey + 5, ex + 8, ey + 6, c);
      g.fill(ex + 4, ey + 2, ex + 6, ey + 4, c);
      if (!on) {
        for (int i = 0; i < 8; i++) {
          g.fill(ex + 1 + i, ey + 6 - i, ex + 2 + i, ey + 7 - i, c);
        }
      }
    }
  }
}
