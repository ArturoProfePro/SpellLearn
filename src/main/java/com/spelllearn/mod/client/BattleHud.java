package com.spelllearn.mod.client;

import com.spelllearn.mod.battle.BattlePlan;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.Round;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.IGuiOverlay;

public final class BattleHud implements IGuiOverlay {
  private static final int W = 340;
  private static final int YELLOW = 16766554;
  private static final int MOB_COLOR = 16755251;
  private static final int PLAYER_COLOR = 5635925;

  public void render(ForgeGui gui, GuiGraphics g, float partialTick, int sw, int sh) {
    Session s = Session.current();
    if (s != null) {
      Font font = Minecraft.getInstance().font;
      double beat = s.beatPos();
      if (s.mode == Session.Mode.BATTLE
          && (ClientConfig.fancyHud || (s.plan != null && IeltsBank.isIelts(s.plan)))) {
        ShowHud.render(g, font, s, sw, sh);
      } else if (s.mode == Session.Mode.BATTLE) {
        if (s.phase == Session.Phase.RESULT) {
          this.renderResult(g, font, s, sw, sh);
        } else {
          this.renderBattle(g, font, s, beat, sw, sh);
        }

        ShowHud.forfeitHint(g, font, sw, sh);
      } else {
        int x0 = (sw - 340) / 2;
        int y0 = (int) (sh * 0.58);
        g.fill(x0 - 8, y0 - 26, x0 + 340 + 8, y0 + 52, -1610612736);
        if (s.mode == Session.Mode.CALIBRATE) {
          this.renderCalibration(g, font, s, beat, x0, y0);
        } else {
          this.renderTest(g, font, s, beat, x0, y0);
        }

        this.micLevel(g, s, x0, y0 + 48);
      }
    }
  }

  static int panelTop(int sh) {
    return ClientConfig.fancyHud ? ShowHud.panelTop(sh) : sh - 92 - 72;
  }

  private void renderBattle(GuiGraphics g, Font font, Session s, double beat, int sw, int sh) {
    BattlePlan plan = s.plan;
    int x0 = (sw - 340) / 2;
    int y0 = sh - 92;
    g.fill(x0 - 8, panelTop(sh), x0 + 340 + 8, y0 + 48, -1207959552);
    Session.Turn turn = s.phase == Session.Phase.JUDGING ? Session.Turn.END : s.turnAt(beat);
    Component banner;
    int bannerColor;
    switch (turn) {
      case COUNT_IN:
        banner = Component.translatableWithFallback("spelllearn.hud.get_ready", "Приготовься!");
        bannerColor = 16766554;
        break;
      case MOB:
        banner =
            Component.translatableWithFallback(
                "spelllearn.hud.mob_turn", "Ход: %s", new Object[] {plan.mobName()});
        bannerColor = 16755251;
        break;
      case PLAYER:
        banner = Component.translatableWithFallback("spelllearn.hud.your_turn", "ТВОЙ ХОД");
        bannerColor = 5635925;
        break;
      default:
        banner =
            s.judging
                ? Component.translatableWithFallback(
                    "spelllearn.hud.judge_thinking", "Судья думает")
                : Component.translatableWithFallback("spelllearn.hud.judging", "Толпа решает...");
        bannerColor = 16777215;
    }

    drawScaled(
        g,
        font,
        banner.copy().withStyle(ChatFormatting.BOLD),
        x0 + 170,
        y0 - 66,
        1.5F,
        bannerColor);
    this.renderHeader(g, font, s, x0, y0 - 46);
    int bpl = s.beat.beatsPerLine();
    switch (turn) {
      case COUNT_IN:
        center(
            g,
            font,
            Component.translatableWithFallback(
                "spelllearn.hud.first", "Первым читает %s", new Object[] {plan.mobName()}),
            x0,
            y0 - 30,
            11184810);
        int left = (int) Math.ceil(s.countInBeats - beat);
        if (left <= bpl) {
          drawScaled(
              g,
              font,
              Component.literal(Integer.toString(Math.max(1, left))),
              x0 + 170,
              y0 - 8,
              2.0F,
              16777215);
        }

        if (!s.mobLines.isEmpty()) {
          center(
              g,
              font,
              Component.literal(s.mobLines.get(0).text(s.plan.showAlt())),
              x0,
              y0 + 24,
              7829367);
        }
        break;
      case MOB:
        int idxx = s.mobLineAt(beat);
        if (idxx >= 0) {
          Session.MobLine l = s.mobLines.get(idxx);
          this.drawVerse(g, font, l.text(s.plan.showAlt()), x0, y0 - 30);
          this.drawBeats(g, beat, x0, y0, bpl, l.startBeat(), -1);
          this.drawWord(
              g,
              font,
              lastWord(l.text(s.plan.showAlt())),
              slotX(x0, bpl - 1, bpl),
              y0,
              16777215,
              -21965);
          if (idxx + 1 < s.mobLines.size()
              && s.mobLines.get(idxx + 1).startBeat() == l.startBeat() + bpl) {
            center(
                g,
                font,
                Component.literal(s.mobLines.get(idxx + 1).text(s.plan.showAlt())),
                x0,
                y0 + 22,
                7829367);
          } else {
            Round.Line first = firstLineAfter(s.round, l.startBeat());
            if (first != null) {
              this.drawLine(g, font, first, beat, x0, y0 + 26, false);
            }
          }
        }
        break;
      case PLAYER:
        int idx = s.round.lineAt(beat);
        if (idx >= 0) {
          Round.Line l = s.round.lines.get(idx);
          int turnLine = idx % plan.playerLines();
          g.drawString(font, turnLine + 1 + "/" + plan.playerLines(), x0, y0 - 30, 10066329, false);
          this.drawLine(g, font, l, beat, x0, y0, true);
          if (idx + 1 < s.round.lines.size()
              && s.round.lines.get(idx + 1).startBeat == l.startBeat + bpl) {
            this.drawLine(g, font, s.round.lines.get(idx + 1), beat, x0, y0 + 26, false);
          }
        }
        break;
      default:
        center(
            g,
            font,
            Component.translatableWithFallback(
                "spelllearn.hud.final",
                "Точность: %s%%",
                new Object[] {Math.round(s.round.accuracy() * 100.0)}),
            x0,
            y0 - 8,
            16777215);
    }

    if (turn != Session.Turn.MOB && !s.ai) {
      this.drawGradeLabel(g, font, s.round, beat, x0, y0 - 30);
    }

    if (s.micActive()) {
      if (!s.lastHeard.isEmpty()) {
        g.drawString(
            font,
            Component.translatableWithFallback(
                "spelllearn.hud.heard", "слышу: %s", new Object[] {s.lastHeard}),
            x0,
            y0 + 38,
            7829367,
            false);
      }

      this.micLevel(g, s, x0, y0 + 44);
    }
  }

  private void renderHeader(GuiGraphics g, Font font, Session s, int x0, int y) {
    BattlePlan plan = s.plan;
    int barR = x0 + 340 - 32;
    int barL = barR - 100;
    Component label = Component.translatableWithFallback("spelllearn.hud.crowd", "Толпа");
    int labelX = barL - 5 - font.width(label);
    g.drawString(font, label, labelX, y, 11184810, false);
    MutableComponent left =
        plan.mobName()
            .copy()
            .withStyle(new ChatFormatting[] {ChatFormatting.BOLD, ChatFormatting.WHITE})
            .append(
                Component.literal("  ")
                    .append(
                        Component.translatableWithFallback(
                            "spelllearn.hud.tier",
                            "ур. %s · %s",
                            new Object[] {plan.tier(), tierName(plan.tier())}))
                    .withStyle(ChatFormatting.GRAY));
    int avail = labelX - 8 - x0;
    int w = font.width(left);
    if (w <= avail) {
      g.drawString(font, left, x0, y, 16777215, true);
    } else {
      float k = (float) avail / w;
      g.pose().pushPose();
      g.pose().translate(x0, y + (1.0F - k) * 4.0F, 0.0F);
      g.pose().scale(k, k, 1.0F);
      g.drawString(font, left, 0, 0, 16777215, true);
      g.pose().popPose();
    }

    double acc = s.phase == Session.Phase.PLAY ? s.round.gradedAccuracy() : s.round.accuracy();
    float thr = plan.threshold();
    g.fill(barL, y, barR, y + 8, 1358954495);
    if (!Double.isNaN(acc)) {
      int fill = barL + (int) Math.round(Mth.clamp(acc, 0.0, 1.0) * (barR - barL));
      g.fill(barL, y, fill, y + 8, acc >= thr - 1.0E-4 ? -11149995 : -2076592);
    }

    int tx = barL + Math.round(thr * (barR - barL));
    g.fill(tx - 1, y - 2, tx + 1, y + 10, -1);
    String pct = Double.isNaN(acc) ? "—" : Math.round(acc * 100.0) + "%";
    g.drawString(font, pct, barR + 4, y, 16777215, true);
  }

  private void renderResult(GuiGraphics g, Font font, Session s, int sw, int sh) {
    Component title =
        s.won
            ? Component.translatableWithFallback("spelllearn.hud.win", "ПОБЕДА!")
                .withStyle(ChatFormatting.BOLD)
            : Component.translatableWithFallback("spelllearn.hud.lose", "ПОРАЖЕНИЕ")
                .withStyle(ChatFormatting.BOLD);
    Component sub =
        Component.translatableWithFallback(
            "spelllearn.hud.result",
            "Толпа за тебя: %s%% · нужно %s%%",
            new Object[] {
              Math.round(s.finalAccuracy * 100.0F), Math.round(s.plan.threshold() * 100.0F)
            });
    float scale = Math.min(3.0F, (sw - 40.0F) / font.width(title));
    int tw = (int) (font.width(title) * scale);
    int boxW = Math.max(tw, font.width(sub)) + 32;
    int cx = sw / 2;
    int top = sh / 2 - 70;
    int bottom = top + (int) (9.0F * scale) + 28;
    int color = s.won ? 5635925 : 16733525;
    g.fill(cx - boxW / 2 - 2, top - 10, cx + boxW / 2 + 2, bottom + 2, 0xFF000000 | color);
    g.fill(cx - boxW / 2, top - 8, cx + boxW / 2, bottom, -535818224);
    drawScaled(g, font, title, cx, top, scale, color);
    g.drawString(font, sub, cx - font.width(sub) / 2, bottom - 14, 16777215, true);
  }

  private void drawVerse(GuiGraphics g, Font font, String text, int x0, int y) {
    int sp = text.lastIndexOf(32);
    MutableComponent line =
        Component.literal(sp < 0 ? "" : text.substring(0, sp + 1))
            .withStyle(ChatFormatting.WHITE)
            .append(
                Component.literal(sp < 0 ? text : text.substring(sp + 1))
                    .withStyle(new ChatFormatting[] {ChatFormatting.YELLOW, ChatFormatting.BOLD}));
    int w = font.width(line);
    if (w <= 340) {
      g.drawString(font, line, x0 + (340 - w) / 2, y, 16777215, true);
    } else {
      float k = 340.0F / w;
      g.pose().pushPose();
      g.pose().translate(x0, y + (1.0F - k) * 4.0F, 0.0F);
      g.pose().scale(k, k, 1.0F);
      g.drawString(font, line, 0, 0, 16777215, true);
      g.pose().popPose();
    }
  }

  static String lastWord(String text) {
    return text.strip().substring(lastWordStart(text)).replaceAll("[^\\p{L}\\p{N}]+$", "").strip();
  }

  static int lastWordStart(String text) {
    String[] parts = text.strip().split(" ");
    int end = text.strip().length();

    for (int i = parts.length - 1; i >= 0; i--) {
      int start = end - parts[i].length();
      if (parts[i].chars().anyMatch(Character::isLetterOrDigit)) {
        return start;
      }

      end = start - 1;
    }

    return 0;
  }

  private static Round.Line firstLineAfter(Round round, double beat) {
    for (Round.Line l : round.lines) {
      if (l.startBeat > beat) {
        return l;
      }
    }

    return null;
  }

  static Component tierName(int tier) {
    return switch (tier) {
      case 1 -> Component.translatableWithFallback("spelllearn.tier.1", "Мелочь");
      case 2 -> Component.translatableWithFallback("spelllearn.tier.2", "Шпана");
      case 3 -> Component.translatableWithFallback("spelllearn.tier.3", "Середняк");
      case 4 -> Component.translatableWithFallback("spelllearn.tier.4", "Серьёзный");
      default -> Component.translatableWithFallback("spelllearn.tier.5", "Босс");
    };
  }

  private void renderCalibration(GuiGraphics g, Font font, Session s, double beat, int x0, int y0) {
    if (beat < s.countInBeats) {
      center(
          g,
          font,
          Component.translatableWithFallback(
              "spelllearn.hud.calibrate", "Калибровка. Говори «та» на каждый щелчок"),
          x0,
          y0 - 18,
          16777215);
      center(
          g,
          font,
          Component.translatableWithFallback(
              "spelllearn.hud.calibrate_in",
              "начинаем через %s",
              new Object[] {(int) Math.ceil(s.countInBeats - beat)}),
          x0,
          y0 + 20,
          11184810);
    } else {
      int left = (int) Math.ceil(s.countInBeats + 16 - beat);
      center(
          g,
          font,
          Component.translatableWithFallback(
              "spelllearn.hud.calibrate_go",
              "та! та! та!   осталось %s",
              new Object[] {Math.max(0, left)}),
          x0,
          y0 - 18,
          16766554);
    }

    this.drawBeats(g, beat, x0, y0 + 4, 4, Math.floor(Math.max(beat, 0.0) / 4.0) * 4.0, -1);
  }

  private void renderTest(GuiGraphics g, Font font, Session s, double beat, int x0, int y0) {
    Round r = s.round;
    int idx = r.lineAt(beat);
    center(
        g,
        font,
        Component.translatableWithFallback(
            "spelllearn.hud.score", "Очки: %s", new Object[] {r.score()}),
        x0,
        y0 - 18,
        16766554);
    if (beat < s.countInBeats) {
      int left = (int) Math.ceil(s.countInBeats - beat);
      Component text =
          left > 4
              ? Component.translatableWithFallback("spelllearn.hud.get_ready", "Приготовься!")
              : Component.literal(Integer.toString(left));
      drawScaled(g, font, text, x0 + 170, y0 + 2, 2.0F, 16777215);
      if (!r.lines.isEmpty()) {
        this.drawLine(g, font, r.lines.get(0), beat, x0, y0 + 32, false);
      }
    } else if (idx >= 0) {
      this.drawLine(g, font, r.lines.get(idx), beat, x0, y0, true);
      if (idx + 1 < r.lines.size()) {
        this.drawLine(g, font, r.lines.get(idx + 1), beat, x0, y0 + 32, false);
      }

      g.drawString(font, idx + 1 + "/" + r.lines.size(), x0, y0 - 18, 8947848, false);
    }

    if (!s.lastHeard.isEmpty()) {
      g.drawString(
          font,
          Component.translatableWithFallback(
              "spelllearn.hud.heard", "слышу: %s", new Object[] {s.lastHeard}),
          x0,
          y0 + 42,
          7829367,
          false);
    }

    this.drawGradeLabel(g, font, r, beat, x0, y0 - 18);
  }

  private void drawGradeLabel(GuiGraphics g, Font font, Round r, double beat, int x0, int y) {
    for (Round.Line l : r.lines) {
      if (l.grade != Round.Grade.NONE) {
        double since = beat - l.targetBeat;
        if (!(since < 0.0) && !(since > 3.0)) {
          Component label =
              switch (l.grade) {
                case PERFECT ->
                    Component.translatableWithFallback("spelllearn.grade.perfect", "COLD");
                case GOOD -> Component.translatableWithFallback("spelllearn.grade.good", "ХОЛОДНО");
                case OK ->
                    l.errorMs < 0.0
                        ? Component.translatableWithFallback("spelllearn.hud.early", "РАНО")
                        : Component.translatableWithFallback("spelllearn.hud.late", "ПОЗДНО");
                default -> Component.translatableWithFallback("spelllearn.grade.miss", "МИМО");
              };
          float alpha = (float) Mth.clamp(1.0 - since / 3.0, 0.0, 1.0);
          int a = Math.max(8, (int) (alpha * 255.0F)) << 24;
          g.drawString(
              font,
              label,
              x0 + 340 - font.width(label),
              y,
              gradeColor(l.grade) & 16777215 | a,
              true);
        }
      }
    }
  }

  private void drawLine(
      GuiGraphics g, Font font, Round.Line l, double beat, int x0, int y, boolean active) {
    int beats = (int) Math.round(l.targetBeat - l.startBeat) + 1;
    int dim = active ? -1 : 1627389951;
    this.drawBeats(g, active ? beat : -1.0, x0, y, beats, l.startBeat, dim);
    int wordColor =
        l.grade == Round.Grade.NONE ? (active ? 16777215 : 7829367) : gradeColor(l.grade);
    int border =
        l.grade == Round.Grade.NONE
            ? (active ? -10662 : 1627379290)
            : 0xFF000000 | gradeColor(l.grade);
    this.drawWord(g, font, l.word, slotX(x0, beats - 1, beats), y, wordColor, border);
  }

  private void drawWord(
      GuiGraphics g, Font font, String word, int cx, int y, int color, int border) {
    int ww = font.width(word) + 10;
    g.fill(cx - ww / 2 - 1, y - 7, cx + ww / 2 + 1, y + 9, border);
    g.fill(cx - ww / 2, y - 6, cx + ww / 2, y + 8, -15396822);
    g.drawString(font, word, cx - font.width(word) / 2, y - 2, color, false);
  }

  private void drawBeats(
      GuiGraphics g, double beat, int x0, int y, int beats, double startBeat, int color) {
    for (int i = 0; i < beats - 1; i++) {
      int x = slotX(x0, i, beats);
      boolean on = beat >= startBeat + i && beat < startBeat + i + 1.0;
      g.fill(x - 4, y + 1, x + 4, y + 4, on ? -10662 : color);
    }

    if (!(beat < startBeat) && !(beat >= startBeat + beats)) {
      double local = beat - startBeat;
      int i = (int) Math.floor(local);
      double f = local - i;
      int xa = slotX(x0, i, beats);
      int xb = slotX(x0, Math.min(i + 1, beats - 1), beats);
      double bx = i >= beats - 1 ? xa : Mth.lerp(f, xa, xb);
      double by = y - 4 - Math.sin(f * 3.141592653589793) * 12.0;
      int px = (int) bx;
      int py = (int) by;
      g.fill(px - 3, py - 3, px + 3, py + 3, -9250584);
    }
  }

  private void micLevel(GuiGraphics g, Session s, int x0, int yBottom) {
    int lh = Math.round(s.level * 60.0F);
    g.fill(x0 - 6, yBottom - 60, x0 - 3, yBottom, 1090519039);
    g.fill(x0 - 6, yBottom - lh, x0 - 3, yBottom, -11141291);
  }

  private static int slotX(int x0, int i, int beats) {
    return x0 + 20 + (int) (270.0 * ((double) i / Math.max(1, beats - 1)));
  }

  private static int gradeColor(Round.Grade grade) {
    return switch (grade) {
      case PERFECT -> 5635925;
      case GOOD -> 52326;
      case OK -> 16777045;
      case MISS -> 16733525;
      default -> 16777215;
    };
  }

  private static void center(GuiGraphics g, Font font, Component text, int x0, int y, int color) {
    g.drawString(font, text, x0 + (340 - font.width(text)) / 2, y, color, true);
  }

  private static void drawScaled(
      GuiGraphics g, Font font, Component text, int cx, int y, float scale, int color) {
    g.pose().pushPose();
    g.pose().translate(cx, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(font, text, -font.width(text) / 2, 0, color, true);
    g.pose().popPose();
  }
}
