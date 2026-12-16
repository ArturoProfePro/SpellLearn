package com.spelllearn.mod.client;

import com.google.gson.JsonObject;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.server.AiJudge;
import com.spelllearn.mod.server.JudgeConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

public final class PremiumScreen extends Screen {
  private static final int W = 320;
  private static final int GOLD = 16766554;
  private static final int LABEL = 13159642;
  private static final int GREY = 9476266;
  private static final int GOOD = 7267978;
  private static final int BAD = 16738906;
  private static final String ABOUT =
      "Премиум-ключ выдаёт автор мода стримерам и ютуберам: судья работает сразу, без своих ключей, VPN и прокси. Ещё бывают временные ключи: автор кидает их в чат, и они работают только с быстрым судьёй.";
  private final Screen parent;
  private String key = ClientConfig.premiumKey;
  private Component status;
  private int statusColor;
  private int top;
  private int run;
  private boolean checking;

  PremiumScreen(Screen parent) {
    super(Component.translatableWithFallback("spelllearn.premium.title", "Премиум"));
    this.parent = parent;
  }

  protected void init() {
    this.top = Math.max(4, (this.height - 196) / 2);
    int left = this.width / 2 - 160;
    EditBox box =
        new PremiumScreen.Hidden(
            this.font,
            left,
            this.top + 106,
            320,
            16,
            Component.translatableWithFallback("spelllearn.premium.key", "Премиум-ключ"));
    box.setMaxLength(80);
    box.setFormatter(
        (s, pos) -> FormattedCharSequence.forward("*".repeat(s.length()), Style.EMPTY));
    box.setValue(this.key);
    box.moveCursorToStart();
    box.setResponder(
        s -> {
          String now = JudgeConfig.premium(s);
          if (!now.equals(this.key)) {
            this.status = null;
          }

          this.key = now;
        });
    this.addRenderableWidget(box);
    this.setInitialFocus(box);
    this.addRenderableWidget(
        new SetupScreen.Plate(
            left + 320 + 12 - 112,
            this.top - 3,
            112,
            16,
            Component.translatableWithFallback("spelllearn.premium.how", "Как получить ключ"),
            b -> this.minecraft.setScreen(new PremiumHowScreen(this)),
            () -> false));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 - 124,
            this.top + 172,
            120,
            20,
            Component.translatableWithFallback("spelllearn.api.check", "Проверить"),
            b -> this.check(),
            () -> false));
    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 + 4,
            this.top + 172,
            120,
            20,
            Component.translatableWithFallback("spelllearn.setup.done", "Готово"),
            b -> {
              this.save(() -> {});
              this.onClose();
            },
            () -> true));
  }

  private void save(Runnable after) {
    ClientConfig.premiumKey = this.key;
    ClientConfig.save();
    SpellLearnMod.LOGGER.info(
        "Premium screen saved premium={}", this.key.isEmpty() ? "none" : "set");
    ApiScreen.reload(this.minecraft, after);
  }

  private void check() {
    if (!this.checking) {
      if (this.key.isEmpty()) {
        this.say(
            Component.translatableWithFallback("spelllearn.premium.empty", "Ключ не вставлен."),
            16738906);
      } else {
        this.checking = true;
        int mine = ++this.run;
        this.say(
            Component.translatableWithFallback("spelllearn.premium.asking", "Проверяю ключ…"),
            9476266);
        this.save(
            () -> {
              try {
                AiJudge.premiumCheck()
                    .whenComplete(
                        (json, err) ->
                            this.minecraft.execute(
                                () -> {
                                  if (this.run == mine) {
                                    this.checking = false;
                                    if (err != null) {
                                      Throwable cause =
                                          err.getCause() != null ? err.getCause() : err;
                                      SpellLearnMod.LOGGER.warn(
                                          "Premium check failed: {}: {}",
                                          cause.getClass().getSimpleName(),
                                          cause.getMessage());
                                      this.say(
                                          Component.translatableWithFallback(
                                              "spelllearn.premium.no_link",
                                              "Нет связи с сервером VKM — проверь интернет и попробуй ещё раз."),
                                          16738906);
                                    } else {
                                      this.answer(json);
                                    }
                                  }
                                }));
              } catch (Exception e) {
                this.checking = false;
                SpellLearnMod.LOGGER.warn("Premium check failed: {}", e.toString());
                this.say(
                    Component.translatableWithFallback(
                        "spelllearn.premium.no_link",
                        "Нет связи с сервером VKM — проверь интернет и попробуй ещё раз."),
                    16738906);
              }
            });
      }
    }
  }

  private void answer(JsonObject json) {
    boolean ok =
        json.has("ok") && json.get("ok").isJsonPrimitive() && json.get("ok").getAsBoolean();
    String reason =
        json.has("reason") && json.get("reason").isJsonPrimitive()
            ? json.get("reason").getAsString()
            : "";
    int left =
        json.has("left") && json.get("left").isJsonPrimitive() ? json.get("left").getAsInt() : -1;
    SpellLearnMod.LOGGER.info(
        "Premium check ok={} reason={} left={} http={}",
        new Object[] {ok, reason.isEmpty() ? "-" : reason, left, json.get("http").getAsInt()});
    if (!ok) {
      this.say(
          switch (reason) {
            case "unknown" ->
                Component.translatableWithFallback(
                    "spelllearn.premium.unknown",
                    "Такого ключа нет — проверь, что вставил его целиком.");
            case "disabled" ->
                Component.translatableWithFallback(
                    "spelllearn.premium.disabled", "Ключ выключен автором мода.");
            case "expired" ->
                Component.translatableWithFallback(
                    "spelllearn.premium.expired", "Срок ключа закончился.");
            case "limit" ->
                Component.translatableWithFallback(
                    "spelllearn.premium.limit",
                    "Ключ верный, но баттлы на сегодня кончились — лимит обновится в полночь по Москве.");
            case "blocked" ->
                Component.translatableWithFallback(
                    "spelllearn.premium.blocked",
                    "Слишком много неверных ключей подряд — подожди десять минут.");
            default ->
                Component.translatableWithFallback(
                    "spelllearn.premium.upstream",
                    "Ключ верный, но судья VKM сейчас не отвечает — попробуй позже.");
          },
          16738906);
    } else {
      boolean fastOnly =
          json.has("fast_only")
              && json.get("fast_only").isJsonPrimitive()
              && json.get("fast_only").getAsBoolean();
      Component works =
          fastOnly
              ? Component.translatableWithFallback(
                  "spelllearn.premium.ok_fast", "Ключ работает — судит быстрый судья.")
              : Component.translatableWithFallback(
                  "spelllearn.premium.ok", "Ключ работает. Судья готов.");
      this.say(
          (Component)
              (left < 0
                  ? works
                  : Component.translatableWithFallback(
                      "spelllearn.premium.ok_and_left",
                      "%s Баттлов на сегодня: %s.",
                      new Object[] {works, left})),
          7267978);
    }
  }

  private void say(Component text, int color) {
    this.status = text;
    this.statusColor = color;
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
    int left = cx - 160;
    g.pose().pushPose();
    g.pose().translate(cx, this.top, 0.0F);
    g.pose().scale(1.5F, 1.5F, 1.0F);
    g.drawString(this.font, this.title, -this.font.width(this.title) / 2, 0, 16766554, true);
    g.pose().popPose();
    g.fill(left - 12, this.top + 18, left + 320 + 12, this.top + 166, -233828328);
    g.renderOutline(left - 12, this.top + 18, 344, 148, -12828584);
    int y = this.top + 28;

    for (FormattedCharSequence line :
        this.font.split(
            Component.translatableWithFallback(
                "spelllearn.premium.about",
                "Премиум-ключ выдаёт автор мода стримерам и ютуберам: судья работает сразу, без своих ключей, VPN и прокси. Ещё бывают временные ключи: автор кидает их в чат, и они работают только с быстрым судьёй."),
            320)) {
      g.drawString(this.font, line, left, y, 13159642, false);
      y += 10;
    }

    g.drawString(
        this.font,
        Component.translatableWithFallback("spelllearn.premium.key", "Премиум-ключ"),
        left,
        this.top + 95,
        13159642,
        false);
    if (JudgeConfig.premiumFast(this.key)) {
      g.drawString(
          this.font,
          Component.translatableWithFallback(
              "spelllearn.premium.temp", "Временный ключ: работает только с быстрым судьёй."),
          left,
          this.top + 127,
          16766554,
          false);
    }

    if (this.status != null) {
      y = this.top + 142;

      for (FormattedCharSequence line : this.font.split(this.status, 320)) {
        g.drawCenteredString(this.font, line, cx, y, this.statusColor);
        y += 10;
      }
    }

    super.render(g, mouseX, mouseY, partialTick);
  }

  private static final class Hidden extends EditBox {
    Hidden(Font font, int x, int y, int w, int h, Component label) {
      super(font, x, y, w, h, label);
    }

    public boolean keyPressed(int key, int scan, int mods) {
      return !Screen.isCopy(key) && !Screen.isCut(key) ? super.keyPressed(key, scan, mods) : true;
    }
  }
}
