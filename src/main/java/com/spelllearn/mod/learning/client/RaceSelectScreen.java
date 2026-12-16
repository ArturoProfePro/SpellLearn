package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.core.LearnerRace;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Mandatory first-join onboarding: choose a permanent learning race (learning domain lock). */
public final class RaceSelectScreen extends Screen {
  private int margin;
  private int gap;
  private int cardY;
  private int cardW;
  private int cardH;
  private boolean compact;

  public RaceSelectScreen() {
    super(Component.translatableWithFallback("spelllearn.race.title", "ВЫБОР РАСЫ"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  public boolean shouldCloseOnEsc() {
    return false;
  }

  private void computeLayout() {
    this.margin = Math.max(10, Math.min(24, this.width / 32));
    this.gap = this.compactWidth() ? 6 : 10;
    this.cardY = this.height < 330 ? 44 : 48;
    int footer = 22;
    int totalW = this.width - this.margin * 2 - this.gap * 2;
    this.cardW = Math.max(96, totalW / 3);
    int bottom = this.height - footer;
    this.cardH = Math.max(120, bottom - this.cardY - 6);
    this.compact = this.cardH < 190 || this.width < 520;
  }

  private boolean compactWidth() {
    return this.width < 560;
  }

  private static int accent(LearnerRace race) {
    return switch (race) {
      case EN -> LearningUi.CYAN;
      case DE -> LearningUi.GOLD;
      case BOTH -> LearningUi.PURPLE;
    };
  }

  private static String fallbackName(LearnerRace race) {
    return switch (race) {
      case EN -> "Английский · IELTS";
      case DE -> "Немецкий · B1→B2";
      case BOTH -> "Полиглот";
    };
  }

  private static String fallbackDesc(LearnerRace race) {
    return switch (race) {
      case EN ->
          "Только английский: IELTS-экзамены на мобах, English-слова, английская ветка дерева.";
      case DE -> "Только немецкий: программа Vlad Popov B1→B2, уроки, Deutsch-экзамены, без IELTS.";
      case BOTH ->
          "Оба языка: English IELTS + Deutsch B1→B2, переключение активного трека кликом/стрелками.";
    };
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    List<LearnerRace> races = List.of(LearnerRace.values());
    for (int i = 0; i < races.size(); i++) {
      LearnerRace race = races.get(i);
      int x = this.cardX(i);
      int btnX = x + 8;
      int btnW = this.cardW - 16;
      int btnY = this.cardY + this.cardH - 30;
      String label =
          Component.translatableWithFallback("spelllearn.race.choose", "Выбрать").getString()
              + " ["
              + (i + 1)
              + "]";
      this.addRenderableWidget(
          LearningUi.RpgButton.of(
              btnX,
              btnY,
              btnW,
              22,
              label,
              b -> LearningClient.sendChooseRace(race.id()),
              accent(race),
              null));
    }
  }

  private int cardX(int index) {
    return this.margin + index * (this.cardW + this.gap);
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 256) {
      return true;
    }
    int digit = key - 49;
    if (digit >= 0 && digit < LearnerRace.values().length) {
      LearningClient.sendChooseRace(LearnerRace.values()[digit].id());
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    this.drawCenteredScaled(
        g,
        Component.translatableWithFallback("spelllearn.race.title", "ВЫБОР РАСЫ").getString(),
        this.width / 2,
        9,
        this.width - this.margin * 2,
        1.45F,
        LearningUi.GOLD,
        true);
    this.drawCenteredScaled(
        g,
        Component.translatableWithFallback(
                "spelllearn.race.subtitle",
                "Кем ты будешь и что будешь изучать. Выбор фиксируется навсегда.")
            .getString(),
        this.width / 2,
        27,
        this.width - this.margin * 2,
        1.0F,
        LearningUi.MUTED,
        false);

    LearnerRace[] races = LearnerRace.values();
    for (int i = 0; i < races.length; i++) {
      this.renderCard(g, races[i], i, mouseX, mouseY);
    }
    this.drawCenteredScaled(
        g,
        Component.translatableWithFallback(
                "spelllearn.race.footer",
                "Раса определяет твою программу, треки, награды и экзамены — сменить её нельзя.")
            .getString(),
        this.width / 2,
        this.height - 16,
        this.width - this.margin * 2,
        1.0F,
        LearningUi.MUTED,
        false);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderCard(GuiGraphics g, LearnerRace race, int index, int mouseX, int mouseY) {
    int x = this.cardX(index);
    int y = this.cardY;
    int w = this.cardW;
    int h = this.cardH;
    int accent = accent(race);
    boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    LearningUi.panel(g, x, y, w, h, hover);
    LearningUi.border(g, x, y, w, h, accent);
    g.fill(x + 1, y + 4, x + 4, y + h - 4, accent);
    int iconSize = this.compact ? 24 : 28;
    LearningUi.iconFrame(g, raceIcon(race), x + (w - iconSize) / 2, y + 7, iconSize, accent, true);
    String name =
        Component.translatableWithFallback(race.nameKey(), fallbackName(race)).getString();
    this.drawCenteredScaled(
        g, name, x + w / 2, y + (this.compact ? 34 : 39), w - 12, 1.0F, accent, true);
    String domain =
        Component.translatableWithFallback(
                "spelllearn.race." + race.id() + ".domain", domainFallback(race))
            .getString();
    this.drawCenteredScaled(
        g, domain, x + w / 2, y + (this.compact ? 45 : 51), w - 12, 0.9F, LearningUi.GOLD, false);
    LearningUi.divider(g, x + 8, y + (this.compact ? 57 : 63), w - 16, LearningUi.GOLD_DARK);

    String desc =
        Component.translatableWithFallback(race.descriptionKey(), fallbackDesc(race)).getString();
    List<FormattedCharSequence> lines = this.font.split(Component.literal(desc), w - 16);
    int descY = y + (this.compact ? 63 : 70);
    int maxLines = Math.max(2, (h - 110) / 10);
    for (int i = 0; i < lines.size() && i < maxLines; i++) {
      g.drawString(this.font, lines.get(i), x + 8, descY + i * 10, LearningUi.MUTED, false);
    }

    String lock =
        Component.translatableWithFallback("spelllearn.race.permanent", "Навсегда").getString();
    this.drawCenteredScaled(
        g, lock, x + w / 2, y + h - 44, w - 16, 0.9F, LearningUi.GOLD_DARK, false);
  }

  private static String domainFallback(LearnerRace race) {
    return switch (race) {
      case EN -> "English only · IELTS";
      case DE -> "Deutsch only · B1→B2";
      case BOTH -> "English + Deutsch";
    };
  }

  private static String raceIcon(LearnerRace race) {
    return switch (race) {
      case EN -> "minecraft:writable_book";
      case DE -> "minecraft:book";
      case BOTH -> "minecraft:enchanted_book";
    };
  }

  private void drawCenteredScaled(
      GuiGraphics g,
      String text,
      int cx,
      int y,
      int maxWidth,
      float scale,
      int color,
      boolean shadow) {
    if (text == null || text.isEmpty() || maxWidth <= 4) {
      return;
    }
    int width = this.font.width(text);
    float s = Math.min(scale, maxWidth / (float) Math.max(1, width));
    if (scale <= 1.0F) {
      s = Math.min(1.0F, maxWidth / (float) Math.max(1, width));
    }
    if (s <= 0.0F) {
      return;
    }
    g.pose().pushPose();
    g.pose().translate(cx, y, 0.0F);
    g.pose().scale(s, s, 1.0F);
    g.drawString(this.font, text, -width / 2, 0, color, shadow);
    g.pose().popPose();
  }
}
