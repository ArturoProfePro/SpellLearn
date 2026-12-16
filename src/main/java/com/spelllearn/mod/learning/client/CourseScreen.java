package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.content.CourseCatalog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** RPG reader for Vlad Popov's Deutsch B1 -> B2 program with lesson progress. */
public final class CourseScreen extends Screen {
  private static final CourseCatalog CATALOG = CourseCatalog.loadDefault();
  private static final int ROW_H = 17;

  private final String initialId;
  private final List<Unit> units = new ArrayList<>();

  private int selected = -1;
  private int mode;
  private int leftScroll;
  private int rightScroll;
  private int rightMaxScroll;
  private int leftMaxScroll;

  private int margin;
  private int leftX;
  private int leftY;
  private int leftW;
  private int leftH;
  private int rightX;
  private int rightY;
  private int rightW;
  private int rightH;
  private int contentTop;
  private int contentBottom;
  private int contentW;

  private List<Line> lines = List.of();

  public CourseScreen() {
    this("");
  }

  public CourseScreen(String initialId) {
    super(Component.literal("Deutsch B1 → B2"));
    this.initialId = initialId == null ? "" : initialId;
    for (CourseCatalog.Lesson lesson : CATALOG.lessons()) {
      this.units.add(new Unit(lesson.id(), lesson, null));
    }
    for (CourseCatalog.Extra extra : CATALOG.extras()) {
      this.units.add(new Unit(extra.id(), null, extra));
    }
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  public void refresh() {
    this.init();
  }

  private void computeLayout() {
    this.margin = Math.max(12, Math.min(20, this.width / 36));
    this.leftX = this.margin;
    this.leftY = 46;
    this.leftW = Math.max(190, Math.min(210, Math.round(this.width * 0.4F)));
    this.leftH = Math.max(140, this.height - this.leftY - 36);
    this.rightX = this.leftX + this.leftW + 10;
    this.rightY = this.leftY;
    this.rightW = Math.max(180, this.width - this.margin - this.rightX);
    this.rightH = this.leftH;
  }

  private Unit selectedUnit() {
    if (this.selected < 0 || this.selected >= this.units.size()) {
      return null;
    }
    return this.units.get(this.selected);
  }

  private int indexOf(String id) {
    for (int i = 0; i < this.units.size(); i++) {
      if (this.units.get(i).id.equals(id)) {
        return i;
      }
    }
    return -1;
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    if (this.selected < 0) {
      int wanted = this.indexOf(this.initialId);
      if (wanted >= 0) {
        this.selected = wanted;
      } else {
        this.selected = 0;
        for (int i = 0; i < this.units.size(); i++) {
          Unit unit = this.units.get(i);
          if (unit.lesson != null && !LearningClient.courseLessonDone(unit.id)) {
            this.selected = i;
            break;
          }
        }
      }
    }
    this.selected = Math.max(0, Math.min(this.units.size() - 1, this.selected));
    Unit unit = this.selectedUnit();
    int footerY = this.height - 28;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.margin, footerY, 78, 20, "Close", b -> this.onClose(), LearningUi.RED, null));
    if (unit != null && unit.lesson != null) {
      boolean done = LearningClient.courseLessonDone(unit.id);
      int markW = 124;
      int markX = this.width - this.margin - markW;
      this.addRenderableWidget(
          LearningUi.RpgButton.of(
              markX,
              footerY,
              markW,
              20,
              done ? "Пройден ✓" : "Отметить урок",
              b -> LearningClient.sendCourseProgress(unit.id, !done),
              done ? LearningUi.GREEN : LearningUi.GOLD,
              done ? "minecraft:written_book" : "minecraft:writable_book"));
      this.buildTabs(unit);
    }
    this.buildLines();
  }

  private void buildTabs(Unit unit) {
    int pad = 10;
    int gap = 3;
    int bw = Math.max(38, (this.rightW - pad * 2 - gap * 3) / 4);
    int y = this.rightY + 47;
    int x = this.rightX + pad;
    int[] accents = {
      this.mode == 0 ? LearningUi.GOLD : LearningUi.BORDER,
      this.mode == 1 ? LearningUi.CYAN : LearningUi.BORDER,
      LearningUi.PURPLE,
      LearningUi.GREEN
    };
    String[] labels = {"Урок", "Слова", "Hören", "Sprechen"};
    for (int i = 0; i < 4; i++) {
      final int index = i;
      int bx = x + i * (bw + gap);
      this.addRenderableWidget(
          LearningUi.RpgButton.of(
              bx,
              y,
              bw,
              17,
              labels[i],
              b -> {
                if (index == 0) {
                  this.mode = 0;
                  this.rightScroll = 0;
                  this.init();
                } else if (index == 1) {
                  this.mode = 1;
                  this.rightScroll = 0;
                  this.init();
                } else if (index == 2) {
                  this.openListening();
                } else {
                  this.openSpeaking();
                }
              },
              accents[i],
              null));
    }
  }

  private void openListening() {
    Unit unit = this.selectedUnit();
    if (unit != null && unit.lesson != null) {
      this.minecraft.setScreen(new CourseListeningScreen(unit.lesson));
    }
  }

  private void openSpeaking() {
    Unit unit = this.selectedUnit();
    if (unit != null && unit.lesson != null) {
      this.minecraft.setScreen(new CourseSpeakingScreen(unit.lesson));
    }
  }

  private void buildLines() {
    Unit unit = this.selectedUnit();
    List<Line> out = new ArrayList<>();
    this.contentTop = this.rightY + (unit != null && unit.lesson != null ? 70 : 42);
    this.contentBottom = this.rightY + this.rightH - 8;
    this.contentW = Math.max(80, this.rightW - 34);
    if (unit != null) {
      if (unit.lesson != null && this.mode == 1) {
        this.buildVocab(out, unit.lesson);
      } else if (unit.lesson != null) {
        this.buildSections(out, unit.lesson.sections());
      } else {
        this.buildSections(out, unit.extra.sections());
      }
    }
    this.lines = List.copyOf(out);
    int total = 0;
    for (Line line : this.lines) {
      total += line.height();
    }
    int viewH = Math.max(10, this.contentBottom - this.contentTop);
    this.rightMaxScroll = Math.max(0, total - viewH);
    this.rightScroll = Math.max(0, Math.min(this.rightScroll, this.rightMaxScroll));
  }

  private void buildSections(List<Line> out, List<CourseCatalog.Section> sections) {
    for (CourseCatalog.Section section : sections) {
      if (!section.title().isBlank()) {
        this.addWrapped(out, "◆ " + section.title(), LearningUi.GOLD, this.contentW, true);
        out.add(Line.blank(4));
      }
      for (String raw : section.lines()) {
        if (raw.isBlank()) {
          out.add(Line.blank(4));
          continue;
        }
        int color = LearningUi.TEXT;
        if (raw.startsWith("▸ ")) {
          color = LearningUi.GOLD_DARK;
        } else if (raw.startsWith("☐ ")) {
          color = LearningUi.MUTED;
        } else if (raw.startsWith("☑ ")) {
          color = LearningUi.GREEN;
        } else if (raw.contains(" | ")) {
          color = LearningUi.MUTED;
        } else if (raw.startsWith("• ")) {
          color = LearningUi.TEXT;
        }
        this.addWrapped(out, raw, color, this.contentW, raw.startsWith("▸ "));
      }
      out.add(Line.blank(6));
    }
  }

  private void buildVocab(List<Line> out, CourseCatalog.Lesson lesson) {
    this.addWrapped(
        out,
        "СЛОВАРЬ УРОКА · " + lesson.vocab().size() + " слов",
        LearningUi.GOLD,
        this.contentW,
        true);
    out.add(Line.blank(5));
    for (int i = 0; i < lesson.vocab().size(); i++) {
      CourseCatalog.VocabItem item = lesson.vocab().get(i);
      this.addWrapped(out, item.de(), LearningUi.GOLD, this.contentW, false);
      if (!item.ru().isBlank()) {
        this.addWrapped(out, "  " + item.ru(), LearningUi.TEXT, this.contentW, false);
      }
      if (!item.example().isBlank()) {
        this.addWrapped(out, "  " + item.example(), LearningUi.CYAN, this.contentW, false);
      }
      if (i + 1 < lesson.vocab().size()) {
        out.add(Line.blank(6));
      }
    }
  }

  private void addWrapped(List<Line> out, String text, int color, int width, boolean indent) {
    if (text == null || text.isEmpty()) {
      return;
    }
    int wrapWidth = Math.max(40, width - (indent ? 8 : 0));
    for (FormattedCharSequence seq : this.font.split(Component.literal(text), wrapWidth)) {
      out.add(new Line(seq, color, indent ? 6 : 0));
    }
  }

  private void selectUnit(int index) {
    if (index < 0 || index >= this.units.size() || index == this.selected) {
      return;
    }
    this.selected = index;
    this.mode = 0;
    this.rightScroll = 0;
    int page = Math.max(1, this.leftListHeight() / ROW_H);
    if (this.selected < this.leftScroll) {
      this.leftScroll = this.selected;
    } else if (this.selected >= this.leftScroll + page) {
      this.leftScroll = this.selected - page + 1;
    }
    this.init();
  }

  private int leftListHeight() {
    return Math.max(20, this.leftH - 38);
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 264) {
      this.selectUnit(this.selected + 1);
      return true;
    }
    if (key == 265) {
      this.selectUnit(this.selected - 1);
      return true;
    }
    if (key == 263) {
      if (this.mode > 0) {
        this.mode = 0;
        this.rightScroll = 0;
        this.init();
      }
      return true;
    }
    if (key == 262) {
      Unit unit = this.selectedUnit();
      if (unit != null && unit.lesson != null && this.mode == 0) {
        this.mode = 1;
        this.rightScroll = 0;
        this.init();
      }
      return true;
    }
    if (key == 72) {
      Unit unit = this.selectedUnit();
      if (unit != null && unit.lesson != null) {
        this.openListening();
      }
      return true;
    }
    if (key == 83 && this.mode == 0) {
      Unit unit = this.selectedUnit();
      if (unit != null && unit.lesson != null) {
        this.openSpeaking();
        return true;
      }
    }
    if (key == 266 || key == 267) {
      int step = (key == 266 ? -1 : 1) * 80;
      this.rightScroll = Math.max(0, Math.min(this.rightMaxScroll, this.rightScroll + step));
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    if (mouseX < this.leftX + this.leftW) {
      int max = Math.max(0, this.units.size() * ROW_H - this.leftListHeight());
      this.leftMaxScroll = max;
      int step = (int) Math.round(-delta * ROW_H * 1.5);
      this.leftScroll = Math.max(0, Math.min(max, this.leftScroll + step));
      return true;
    }
    int step = (int) Math.round(-delta * 28.0);
    this.rightScroll = Math.max(0, Math.min(this.rightMaxScroll, this.rightScroll + step));
    return true;
  }

  @Override
  public boolean mouseClicked(double mouseX, double mouseY, int button) {
    if (super.mouseClicked(mouseX, mouseY, button)) {
      return true;
    }
    if (button == 0) {
      int top = this.leftY + 30;
      int bottom = top + this.leftListHeight();
      if (mouseX >= this.leftX + 6
          && mouseX < this.leftX + this.leftW - 6
          && mouseY >= top
          && mouseY < bottom) {
        int index = (int) ((mouseY - top + this.leftScroll) / ROW_H);
        if (index >= 0 && index < this.units.size()) {
          this.selectUnit(index);
          return true;
        }
      }
    }
    return false;
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    this.renderHeader(g);
    this.renderLeft(g, mouseX, mouseY);
    this.renderRight(g);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderHeader(GuiGraphics g) {
    int x = this.margin;
    LearningUi.iconFrame(g, "minecraft:book", x, 9, 26, LearningUi.GOLD, true);
    g.pose().pushPose();
    g.pose().translate(x + 34.0F, 10.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "DEUTSCH B1 → B2", 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    g.drawString(
        this.font,
        "Учебный план Vlad Popov · 24 недели · Hören & Sprechen",
        x + 34,
        27,
        LearningUi.MUTED,
        false);
    long done =
        CATALOG.lessons().stream().filter(l -> LearningClient.courseLessonDone(l.id())).count();
    String badge = "Пройдено " + done + "/" + CATALOG.lessons().size();
    int bw = LearningUi.badgeWidth(this.font, badge);
    LearningUi.badge(
        g,
        this.font,
        this.width - this.margin - bw,
        14,
        badge,
        done > 0 ? LearningUi.GREEN : LearningUi.GOLD);
  }

  private void renderLeft(GuiGraphics g, int mouseX, int mouseY) {
    LearningUi.panel(g, this.leftX, this.leftY, this.leftW, this.leftH, false);
    LearningUi.item(g, "minecraft:writable_book", this.leftX + 8, this.leftY + 8);
    g.drawString(this.font, "ПРОГРАММА", this.leftX + 28, this.leftY + 12, LearningUi.GOLD, true);
    LearningUi.divider(g, this.leftX + 8, this.leftY + 27, this.leftW - 16, LearningUi.GOLD_DARK);
    int listTop = this.leftY + 30;
    int listH = this.leftListHeight();
    int totalH = this.units.size() * ROW_H;
    this.leftMaxScroll = Math.max(0, totalH - listH);
    this.leftScroll = Math.max(0, Math.min(this.leftScroll, this.leftMaxScroll));
    g.enableScissor(this.leftX + 2, listTop, this.leftX + this.leftW - 2, listTop + listH);
    int rowX = this.leftX + 7;
    int rowW = this.leftW - 14;
    for (int i = 0; i < this.units.size(); i++) {
      int y = listTop + i * ROW_H - this.leftScroll;
      if (y + ROW_H < listTop || y > listTop + listH) {
        continue;
      }
      Unit unit = this.units.get(i);
      boolean sel = i == this.selected;
      boolean hover = mouseX >= rowX && mouseX < rowX + rowW && mouseY >= y && mouseY < y + ROW_H;
      int bg = sel ? 0xEE2B3552 : (hover ? 0xCC1D2740 : 0x88101626);
      g.fill(rowX, y, rowX + rowW, y + ROW_H - 2, bg);
      if (sel) {
        LearningUi.border(g, rowX, y, rowW, ROW_H - 2, LearningUi.GOLD);
      } else if (hover) {
        LearningUi.border(g, rowX, y, rowW, ROW_H - 2, LearningUi.BORDER_DIM);
      }
      int accent = blockColor(unit.block);
      String tag = unit.tag;
      g.drawString(this.font, tag, rowX + 4, y + 4, accent, true);
      boolean done = unit.lesson != null && LearningClient.courseLessonDone(unit.id);
      int titleMax = rowW - 34 - (done ? 10 : 0);
      String title = unit.title;
      if (unit.lesson != null) {
        title = String.format("%02d %s", unit.lesson.number(), unit.title);
      }
      this.drawScaled(
          g, title, rowX + 23, y + 4, titleMax, sel ? LearningUi.TEXT : LearningUi.MUTED, false);
      if (done) {
        g.drawString(this.font, "✓", rowX + rowW - 11, y + 4, LearningUi.GREEN, false);
      }
    }
    g.disableScissor();
    if (this.leftMaxScroll > 0) {
      int trackX = this.leftX + this.leftW - 5;
      int thumbH = Math.max(14, Math.round(listH * (listH / (float) Math.max(listH, totalH))));
      int thumbY =
          listTop + Math.round((listH - thumbH) * (this.leftScroll / (float) this.leftMaxScroll));
      g.fill(trackX, listTop, trackX + 3, listTop + listH, 0xFF111827);
      g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, LearningUi.GOLD);
    }
  }

  private void renderRight(GuiGraphics g) {
    LearningUi.panel(g, this.rightX, this.rightY, this.rightW, this.rightH, true);
    Unit unit = this.selectedUnit();
    if (unit == null) {
      return;
    }
    LearningUi.iconFrame(
        g,
        unit.lesson != null ? "minecraft:book" : "minecraft:written_book",
        this.rightX + 9,
        this.rightY + 8,
        22,
        blockColor(unit.block),
        true);
    String badge = unit.lesson != null ? unit.block + " · Неделя " + unit.lesson.week() : unit.tag;
    int bw = LearningUi.badgeWidth(this.font, badge);
    LearningUi.badge(
        g,
        this.font,
        this.rightX + this.rightW - bw - 9,
        this.rightY + 8,
        badge,
        blockColor(unit.block));
    int titleMax = this.rightW - 48 - bw - 14;
    this.drawScaled(
        g,
        unit.title,
        this.rightX + 37,
        this.rightY + 8,
        Math.max(40, titleMax),
        LearningUi.GOLD,
        true);
    String subtitle = unit.lesson != null ? unit.lesson.ruTitle() : unit.extra.subtitle();
    this.drawScaled(
        g, subtitle, this.rightX + 37, this.rightY + 20, this.rightW - 50, LearningUi.MUTED, false);
    if (unit.lesson != null) {
      this.drawScaled(
          g,
          unit.lesson.book(),
          this.rightX + 10,
          this.rightY + 33,
          this.rightW - 20,
          LearningUi.GOLD_DARK,
          false);
    }
    LearningUi.divider(
        g, this.rightX + 8, this.rightY + 44, this.rightW - 16, LearningUi.GOLD_DARK);

    int top = this.contentTop;
    int bottom = this.contentBottom;
    g.enableScissor(this.rightX + 2, top, this.rightX + this.rightW - 12, bottom);
    int y = top - this.rightScroll;
    int x = this.rightX + 10;
    for (Line line : this.lines) {
      if (line.text == null) {
        y += line.height;
        continue;
      }
      if (y + line.height >= top && y <= bottom) {
        g.drawString(this.font, line.text, x + line.indent, y, line.color, false);
      }
      y += line.height;
    }
    g.disableScissor();
    if (this.rightMaxScroll > 0) {
      int trackX = this.rightX + this.rightW - 8;
      int trackH = bottom - top;
      int thumbH =
          Math.max(
              16,
              Math.round(trackH * (trackH / (float) Math.max(trackH + this.rightMaxScroll, 1))));
      int thumbY =
          top + Math.round((trackH - thumbH) * (this.rightScroll / (float) this.rightMaxScroll));
      g.fill(trackX, top, trackX + 3, bottom, 0xFF111827);
      g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, LearningUi.GOLD);
    }
  }

  private static int blockColor(String block) {
    if (block == null) {
      return LearningUi.MUTED;
    }
    return switch (block) {
      case "B1" -> LearningUi.CYAN;
      case "B2" -> LearningUi.PURPLE;
      case "C1" -> LearningUi.GOLD;
      case "A2" -> LearningUi.GREEN;
      case "PL" -> LearningUi.GOLD_DARK;
      case "E1", "E2" -> LearningUi.RED;
      default -> LearningUi.MUTED;
    };
  }

  private void drawScaled(
      GuiGraphics g, String text, int x, int y, int maxWidth, int color, boolean shadow) {
    if (text == null || text.isEmpty() || maxWidth <= 4) {
      return;
    }
    float scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(text)));
    g.pose().pushPose();
    g.pose().translate(x, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, text, 0, 0, color, shadow);
    g.pose().popPose();
  }

  private static final class Unit {
    final String id;
    final String title;
    final String tag;
    final String block;
    final CourseCatalog.Lesson lesson;
    final CourseCatalog.Extra extra;

    Unit(String id, CourseCatalog.Lesson lesson, CourseCatalog.Extra extra) {
      this.id = id;
      this.lesson = lesson;
      this.extra = extra;
      if (lesson != null) {
        this.title = lesson.title();
        this.block = lesson.block();
        this.tag = lesson.block();
      } else {
        this.title = extra.title();
        this.tag =
            switch (extra.id()) {
              case "plan" -> "PL";
              case "a2" -> "A2";
              case "exam_b1" -> "E1";
              case "exam_b2" -> "E2";
              default -> "AN";
            };
        this.block = this.tag;
      }
    }
  }

  private record Line(FormattedCharSequence text, int color, int indent, int height) {
    Line(FormattedCharSequence text, int color, int indent) {
      this(text, color, indent, 10);
    }

    static Line blank(int height) {
      return new Line(null, 0, 0, height);
    }
  }
}
