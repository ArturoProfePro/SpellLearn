package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.learning.client.LearningClient;
import com.spelllearn.mod.learning.net.LearningNet;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * Clean exam-history journal. It shows real IELTS bands / Deutsch percentages from the server and
 * never shows the removed rap-battle scoreboard (degrees, loyalty, mob rounds, offline tug bar).
 */
public final class ExamHistoryScreen extends Screen {
  private static final int GOLD = 16766554;
  private static final int TEXT = 15264498;
  private static final int MUTED = 10133684;
  private static final int PASS = 12448767;
  private static final int FAIL = 16747088;
  private static final int ACCENT = -10662;
  private static final int BG_A = 0xF20A0F1D;
  private static final int BG_B = 0xF2191126;
  private static final int PANEL = 0xF20D1424;
  private static final int CELL = 0xEE151E32;
  private static final int CELL_SELECTED = 0xEE202C48;

  private List<LearningNet.ExamRecord> entries = List.of();
  private int selected;
  private int listScroll;
  private boolean loading = true;

  private ExamHistoryScreen() {
    super(Component.translatableWithFallback("spelllearn.history.title", "EXAM HISTORY"));
  }

  public static void open() {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player == null) {
      return;
    }
    if (Session.inBattle()) {
      Notices.add(
          Component.translatableWithFallback(
              "spelllearn.history.busy", "The exam journal will open after the exam"),
          16766554);
      return;
    }
    ExamHistoryScreen screen = new ExamHistoryScreen();
    screen.entries = LearningClient.examHistory();
    screen.loading = screen.entries.isEmpty();
    mc.setScreen(screen);
    LearningClient.requestExamHistory();
    SpellLearnMod.LOGGER.info("Exam history open records={}", screen.entries.size());
  }

  public void refresh() {
    this.entries = LearningClient.examHistory();
    this.loading = false;
    this.selected = Mth.clamp(this.selected, 0, Math.max(0, this.entries.size() - 1));
  }

  public boolean isPauseScreen() {
    return true;
  }

  private int panelW() {
    return Math.min(620, this.width - 24);
  }

  private int panelH() {
    return Math.min(380, this.height - 24);
  }

  private int panelX() {
    return (this.width - this.panelW()) / 2;
  }

  private int panelY() {
    return (this.height - this.panelH()) / 2;
  }

  private int listX() {
    return this.panelX() + 12;
  }

  private int listW() {
    return Math.min(210, Math.max(130, (this.panelW() - 36) * 36 / 100));
  }

  private int viewTop() {
    return this.panelY() + 38;
  }

  private int viewBottom() {
    return this.panelY() + this.panelH() - 12;
  }

  private int detailX() {
    return this.listX() + this.listW() + 10;
  }

  private int detailW() {
    return this.panelX() + this.panelW() - 12 - this.detailX();
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (ClientEvents.EXAM_HISTORY.matches(key, scan)) {
      this.onClose();
      return true;
    }
    if (!this.entries.isEmpty() && (key == 264 || key == 265)) {
      this.select(this.selected + (key == 264 ? 1 : -1));
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public boolean mouseClicked(double mx, double my, int button) {
    if (mx >= this.listX()
        && mx < this.listX() + this.listW()
        && my >= this.viewTop()
        && my < this.viewBottom()) {
      int index = (int) ((my - this.viewTop() + this.listScroll) / 32.0);
      if (index >= 0 && index < this.entries.size()) {
        this.select(index);
      }
      return true;
    }
    return super.mouseClicked(mx, my, button);
  }

  @Override
  public boolean mouseScrolled(double mx, double my, double delta) {
    if (mx < this.detailX()) {
      int view = this.viewBottom() - this.viewTop();
      int max = Math.max(0, this.entries.size() * 32 - view);
      this.listScroll = Mth.clamp(this.listScroll - (int) (delta * 32.0), 0, max);
    }
    return true;
  }

  private void select(int index) {
    this.selected = Mth.clamp(index, 0, Math.max(0, this.entries.size() - 1));
    int view = this.viewBottom() - this.viewTop();
    int rowTop = this.selected * 32;
    if (rowTop < this.listScroll) {
      this.listScroll = rowTop;
    } else if (rowTop + 32 > this.listScroll + view) {
      this.listScroll = rowTop + 32 - view;
    }
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float partialTick) {
    g.fillGradient(0, 0, this.width, this.height, BG_A, BG_B);
    g.fillGradient(0, 0, this.width, 26, 0x66000000, 0x00000000);
    int px = this.panelX();
    int py = this.panelY();
    int pw = this.panelW();
    int ph = this.panelH();
    g.fill(px, py, px + pw, py + ph, PANEL);
    g.renderOutline(px, py, pw, ph, 0xFF3F4660);
    g.fill(px, py, px + pw, py + 28, 0xEE111A2C);
    g.fill(px + 1, py + 28, px + pw - 1, py + 29, 0x668B7A5A);

    Component title =
        Component.translatableWithFallback("spelllearn.history.title", "EXAM HISTORY");
    g.drawString(this.font, title, px + 12, py + 10, GOLD, true);
    Component count =
        Component.translatableWithFallback(
            "spelllearn.history.count", "exams: %s", new Object[] {this.entries.size()});
    g.drawString(this.font, count, px + pw - 12 - this.font.width(count), py + 10, MUTED, false);

    this.renderList(g, mx, my);
    this.renderDetail(g);
    Component hint =
        Component.translatableWithFallback(
            "spelllearn.history.hint", "Esc / J — close · ↑↓ — select");
    g.drawString(
        this.font,
        hint,
        this.width / 2 - this.font.width(hint) / 2,
        py + ph - this.font.lineHeight - 4,
        MUTED,
        false);
    super.render(g, mx, my, partialTick);
  }

  private void renderList(GuiGraphics g, int mx, int my) {
    int x = this.listX();
    int w = this.listW();
    int top = this.viewTop();
    int bottom = this.viewBottom() - 14;
    g.fill(x, top, x + w, bottom, 0xEE0B1120);
    g.renderOutline(x, top, w, bottom - top, 0xFF2E3752);
    g.enableScissor(x, top, x + w, bottom);
    for (int i = 0; i < this.entries.size(); i++) {
      int y = top + i * 32 - this.listScroll;
      if (y + 32 < top || y > bottom) {
        continue;
      }
      LearningNet.ExamRecord e = this.entries.get(i);
      boolean hover =
          mx >= x && mx < x + w && my >= Math.max(y, top) && my < Math.min(y + 32, bottom);
      boolean active = i == this.selected;
      g.fill(x + 1, y + 1, x + w - 1, y + 31, active ? CELL_SELECTED : (hover ? 0xEE1B263D : CELL));
      if (active) {
        g.renderOutline(x + 1, y + 1, w - 2, 30, ACCENT);
      }
      int strip = e.passed() ? PASS : FAIL;
      g.fill(x + 1, y + 1, x + 4, y + 31, 0xFF000000 | strip);
      String skill = e.skill().isBlank() ? "—" : e.skill();
      String tag = "de".equals(e.program()) ? "DE" : "EN";
      String meta = tag + " · " + this.dateShort(e.timestamp());
      g.drawString(this.font, this.clip(skill, w - 12), x + 8, y + 6, TEXT, false);
      g.drawString(this.font, meta, x + 8, y + 18, MUTED, false);
      String score = this.scoreShort(e);
      g.drawString(
          this.font,
          score,
          x + w - 6 - this.font.width(score),
          y + 6,
          e.passed() ? PASS : FAIL,
          false);
    }
    g.disableScissor();
    if (this.entries.isEmpty()) {
      Component empty =
          this.loading
              ? Component.translatableWithFallback("spelllearn.history.loading", "Loading…")
              : Component.translatableWithFallback("spelllearn.history.list_empty", "No exams yet");
      g.drawCenteredString(this.font, empty, x + w / 2, top + 14, MUTED);
    }
    int max = Math.max(0, this.entries.size() * 32 - (bottom - top));
    if (max > 0) {
      int barH =
          Math.max(14, (bottom - top) * (bottom - top) / Math.max(1, this.entries.size() * 32));
      int barY = top + (bottom - top - barH) * this.listScroll / max;
      g.fill(x + w - 3, top, x + w - 1, bottom, 0x55FFFFFF);
      g.fill(x + w - 3, barY, x + w - 1, barY + barH, ACCENT);
    }
  }

  private void renderDetail(GuiGraphics g) {
    int x = this.detailX();
    int w = this.detailW();
    int top = this.viewTop();
    int bottom = this.viewBottom() - 14;
    g.fill(x, top, x + w, bottom, 0xEE0E1626);
    g.renderOutline(x, top, w, bottom - top, 0xFF2E3752);
    int y = top + 10;
    if (this.entries.isEmpty()) {
      Component empty =
          this.loading
              ? Component.translatableWithFallback("spelllearn.history.loading", "Loading…")
              : Component.translatableWithFallback(
                  "spelllearn.history.empty",
                  "No completed exams yet. Hit a mob to start an exam for your selected program.");
      for (FormattedCharSequence line : this.font.split(empty, w - 24)) {
        g.drawString(this.font, line, x + 12, y, TEXT, false);
        y += 11;
      }
      return;
    }
    LearningNet.ExamRecord e =
        this.entries.get(Mth.clamp(this.selected, 0, this.entries.size() - 1));
    Component result =
        e.passed()
            ? Component.translatableWithFallback("spelllearn.history.passed", "PASSED")
            : Component.translatableWithFallback("spelllearn.history.failed", "FAILED");
    g.pose().pushPose();
    g.pose().translate(x + 12, y, 0.0F);
    g.pose().scale(1.45F, 1.45F, 1.0F);
    g.drawString(this.font, result, 0, 0, e.passed() ? PASS : FAIL, false);
    g.pose().popPose();
    y += 24;

    Component program =
        "de".equals(e.program())
            ? Component.translatableWithFallback("spelllearn.history.program.de", "DEUTSCH B1→B2")
            : Component.translatableWithFallback("spelllearn.history.program.ielts", "IELTS");
    int pw = this.font.width(program) + 10;
    g.fill(x + 12, y, x + 12 + pw, y + 14, 0xEE1B2A44);
    g.renderOutline(x + 12, y, pw, 14, 0xFF66E3FF);
    g.drawString(this.font, program, x + 17, y + 3, 0xFF66E3FF, false);
    y += 22;

    this.line(
        g,
        x + 12,
        y,
        w - 24,
        "spelllearn.history.skill",
        "Skill",
        e.skill().isBlank() ? "—" : e.skill(),
        TEXT);
    y += 13;
    if (!e.topic().isBlank()) {
      Component topic =
          Component.translatableWithFallback(
              "spelllearn.history.topic", "Topic / notes: %s", new Object[] {e.topic()});
      for (FormattedCharSequence line : this.font.split(topic, w - 24)) {
        g.drawString(this.font, line, x + 12, y, TEXT, false);
        y += 10;
      }
      y += 4;
    }
    if (!e.mobName().isBlank()) {
      Component mob =
          Component.translatableWithFallback(
              "spelllearn.history.mob", "Mob / examiner: %s", new Object[] {e.mobName()});
      g.drawString(this.font, mob, x + 12, y, MUTED, false);
      y += 13;
    }
    if (!e.timestamp().isBlank()) {
      g.drawString(this.font, e.timestamp(), x + 12, y, MUTED, false);
      y += 16;
    }

    Component scoreLine =
        "de".equals(e.program())
            ? Component.translatableWithFallback(
                "spelllearn.history.score.de",
                "Result: %s%% / target %s%%",
                new Object[] {e.score(), e.target()})
            : Component.translatableWithFallback(
                "spelllearn.history.score.en",
                "Band %s / target %s",
                new Object[] {IeltsBank.formatBand(e.score()), IeltsBank.formatBand(e.target())});
    g.drawString(this.font, scoreLine, x + 12, y, GOLD, true);
    y += 16;
    float ratio =
        e.target() <= 0 ? 0.0F : Math.min(1.0F, e.score() / (float) Math.max(1, e.target()));
    this.bar(g, x + 12, y, w - 24, 8, ratio, e.passed() ? PASS : FAIL);
  }

  private void line(
      GuiGraphics g, int x, int y, int maxW, String key, String fallback, String value, int color) {
    Component text =
        Component.translatableWithFallback(key, fallback + ": %s", new Object[] {value});
    g.drawString(this.font, this.clip(text.getString(), maxW), x, y, color, false);
  }

  private void bar(GuiGraphics g, int x, int y, int w, int h, float ratio, int color) {
    float pct = Mth.clamp(ratio, 0.0F, 1.0F);
    g.fill(x, y, x + w, y + h, 0xFF0A0F1C);
    g.renderOutline(x, y, w, h, 0xFF3A3550);
    if (pct > 0.0F) {
      g.fill(x + 1, y + 1, x + 1 + Math.round((w - 2) * pct), y + h - 1, 0xFF000000 | color);
    }
  }

  private String scoreShort(LearningNet.ExamRecord e) {
    if ("de".equals(e.program())) {
      return e.score() + "%";
    }
    return IeltsBank.formatBand(e.score());
  }

  private String dateShort(String timestamp) {
    if (timestamp == null || timestamp.isBlank()) {
      return "—";
    }
    if (timestamp.length() >= 16) {
      return timestamp.substring(5, 16);
    }
    return timestamp;
  }

  private String clip(String value, int maxWidth) {
    if (value == null) {
      return "";
    }
    if (this.font.width(value) <= maxWidth) {
      return value;
    }
    return this.font.plainSubstrByWidth(value, Math.max(0, maxWidth - this.font.width("…"))) + "…";
  }
}
