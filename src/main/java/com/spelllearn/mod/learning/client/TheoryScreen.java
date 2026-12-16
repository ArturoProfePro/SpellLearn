package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.client.Notices;
import com.spelllearn.mod.learning.api.TheoryNode;
import com.spelllearn.mod.learning.content.TheoryCatalog;
import com.spelllearn.mod.learning.core.TheoryProgress;
import com.spelllearn.mod.learning.net.LearningNet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** RPG quest-book for theory chapters. Currently used by the German track. */
public final class TheoryScreen extends Screen {
  private static final TheoryCatalog CATALOG = TheoryCatalog.loadDefault();

  private final String track;
  private List<TheoryNode> nodes;
  private int selected;
  private boolean selectionInitialized;
  private int textScroll;
  private int maxTextScroll;
  private int margin;
  private int leftX;
  private int leftY;
  private int leftW;
  private int leftH;
  private int rightX;
  private int rightY;
  private int rightW;
  private int rightH;

  public TheoryScreen(String track) {
    super(Component.literal("Theory Book"));
    this.track = track;
    this.nodes = CATALOG.forTrack(track);
  }

  public void refresh() {
    this.init();
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private Set<String> doneSet() {
    LearningNet.TrackView view = LearningClient.view(this.track);
    return view == null ? Set.of() : new HashSet<>(view.theoryDone());
  }

  private void computeLayout() {
    this.margin = Math.max(12, Math.min(22, this.width / 34));
    this.leftX = this.margin;
    this.leftY = 46;
    this.leftW = Math.max(190, Math.min(270, Math.round(this.width * 0.31F)));
    this.leftH = Math.max(140, this.height - this.leftY - 38);
    this.rightX = this.leftX + this.leftW + 10;
    this.rightY = this.leftY;
    this.rightW = Math.max(180, this.width - this.margin - this.rightX);
    this.rightH = this.leftH;
  }

  private int chapterStep() {
    if (this.nodes.isEmpty()) {
      return 22;
    }
    return Math.max(18, Math.min(27, (this.leftH - 38) / this.nodes.size()));
  }

  private int chapterY(int index) {
    return this.leftY + 32 + index * this.chapterStep();
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    int footerY = this.height - 30;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.margin,
            footerY,
            86,
            22,
            "Close [ESC]",
            b -> this.onClose(),
            LearningUi.RED,
            null));
    if (this.nodes.isEmpty()) {
      return;
    }
    if (!this.selectionInitialized) {
      int recommended = TheoryProgress.recommendedIndex(this.nodes, this.doneSet());
      this.selected = Math.max(0, recommended);
      this.selectionInitialized = true;
    }
    this.selected = Math.max(0, Math.min(this.selected, this.nodes.size() - 1));
    TheoryNode node = this.nodes.get(this.selected);
    Set<String> done = this.doneSet();
    boolean isDone = TheoryProgress.isDone(node, done);
    boolean unlocked = TheoryProgress.isUnlocked(node, done);
    int rightEdge = this.width - this.margin;
    var doneButton =
        LearningUi.RpgButton.of(
            rightEdge - 118,
            footerY,
            118,
            22,
            isDone ? "Reopen [C]" : "Mark done [C]",
            b -> this.toggle(node),
            isDone ? LearningUi.GREEN : LearningUi.GOLD,
            isDone ? "minecraft:written_book" : "minecraft:writable_book");
    doneButton.active = isDone || unlocked;
    this.addRenderableWidget(doneButton);
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            rightEdge - 118 - 96 - 6,
            footerY,
            96,
            22,
            "Practice [P]",
            b -> this.practice(node),
            LearningUi.CYAN,
            "minecraft:bell"));
  }

  private void practice(TheoryNode node) {
    String wordId = node.practiceWordId();
    if (wordId == null || wordId.isBlank()) {
      LearningClient.openCastScreen();
      return;
    }
    LearningClient.startGuidedPractice(this.track, wordId);
  }

  private void toggle(TheoryNode node) {
    Set<String> done = this.doneSet();
    boolean isDone = TheoryProgress.isDone(node, done);
    if (!isDone && !TheoryProgress.isUnlocked(node, done)) {
      Notices.add(
          Component.literal("[Learning] Theory locked. Finish prerequisite themes first."),
          LearningUi.GOLD,
          4);
      return;
    }
    LearningClient.sendTheoryProgress(this.track, node.id(), !isDone);
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 80 && !this.nodes.isEmpty()) {
      this.practice(this.nodes.get(this.selected));
      return true;
    }
    if (key == 67 && !this.nodes.isEmpty()) {
      this.toggle(this.nodes.get(this.selected));
      return true;
    }
    if ((key == 264 || key == 265) && !this.nodes.isEmpty()) {
      int direction = key == 264 ? 1 : -1;
      this.selected = Math.floorMod(this.selected + direction, this.nodes.size());
      this.textScroll = 0;
      this.init();
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public boolean mouseClicked(double mouseX, double mouseY, int button) {
    if (super.mouseClicked(mouseX, mouseY, button)) {
      return true;
    }
    if (button == 0 && !this.nodes.isEmpty()) {
      int step = this.chapterStep();
      for (int i = 0; i < this.nodes.size(); i++) {
        int y = this.chapterY(i);
        if (mouseX >= this.leftX + 8
            && mouseX < this.leftX + this.leftW - 8
            && mouseY >= y
            && mouseY < y + step - 3) {
          if (this.selected != i) {
            this.selected = i;
            this.textScroll = 0;
            this.init();
          }
          return true;
        }
      }
    }
    return false;
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    if (this.maxTextScroll > 0 && mouseX >= this.rightX) {
      this.textScroll =
          Math.max(
              0, Math.min(this.maxTextScroll, this.textScroll - (int) Math.round(delta * 24.0)));
      return true;
    }
    return super.mouseScrolled(mouseX, mouseY, delta);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    this.renderHeader(g);
    this.renderChapters(g, mouseX, mouseY);
    this.renderChapterText(g);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderHeader(GuiGraphics g) {
    int x = this.margin;
    LearningUi.iconFrame(g, "minecraft:book", x, 9, 26, LearningUi.PURPLE, true);
    g.pose().pushPose();
    g.pose().translate(x + 34.0F, 11.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(
        this.font, "THEORY BOOK · " + this.track.toUpperCase(), 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    g.drawString(
        this.font,
        "Choose a chapter, practice its word, then mark it done",
        x + 34,
        27,
        LearningUi.MUTED,
        false);
    if (!this.nodes.isEmpty()) {
      String badge =
          "Completed "
              + TheoryProgress.completedCount(this.nodes, this.doneSet())
              + "/"
              + this.nodes.size();
      int bw = LearningUi.badgeWidth(this.font, badge);
      LearningUi.badge(g, this.font, this.width - this.margin - bw, 14, badge, LearningUi.GREEN);
    }
  }

  private void renderChapters(GuiGraphics g, int mouseX, int mouseY) {
    LearningUi.panel(g, this.leftX, this.leftY, this.leftW, this.leftH, false);
    LearningUi.item(g, "minecraft:written_book", this.leftX + 10, this.leftY + 8);
    g.drawString(this.font, "CHAPTERS", this.leftX + 30, this.leftY + 12, LearningUi.GOLD, true);
    LearningUi.divider(g, this.leftX + 8, this.leftY + 27, this.leftW - 16, LearningUi.GOLD_DARK);
    if (this.nodes.isEmpty()) {
      g.drawCenteredString(
          this.font,
          "No theory for this track yet.",
          this.leftX + this.leftW / 2,
          this.leftY + 54,
          LearningUi.MUTED);
      return;
    }
    Set<String> done = this.doneSet();
    int step = this.chapterStep();
    int rowH = step - 3;
    for (int i = 0; i < this.nodes.size(); i++) {
      TheoryNode node = this.nodes.get(i);
      boolean isDone = TheoryProgress.isDone(node, done);
      boolean unlocked = TheoryProgress.isUnlocked(node, done);
      boolean sel = i == this.selected;
      int x = this.leftX + 8;
      int y = this.chapterY(i);
      int w = this.leftW - 16;
      boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + rowH;
      int bg = sel ? 0xEE2B3552 : (hover ? 0xCC1D2740 : 0x99101626);
      g.fill(x, y, x + w, y + rowH, bg);
      if (sel) {
        LearningUi.border(g, x, y, w, rowH, LearningUi.GOLD);
      } else if (hover) {
        LearningUi.border(g, x, y, w, rowH, LearningUi.BORDER);
      } else {
        LearningUi.border(g, x, y, w, rowH, 0x553F4660);
      }
      int stateColor = isDone ? LearningUi.GREEN : (unlocked ? LearningUi.GOLD : LearningUi.RED);
      String number = String.format("%02d", i + 1);
      g.drawString(this.font, number, x + 5, y + (rowH - 8) / 2, stateColor, false);
      String mark = isDone ? "✓" : (sel ? "▶" : (unlocked ? "·" : "×"));
      g.drawString(this.font, mark, x + 22, y + (rowH - 8) / 2, stateColor, false);
      this.drawScaled(
          g,
          node.title(),
          x + 34,
          y + (rowH - 8) / 2,
          w - 40,
          sel ? LearningUi.TEXT : (unlocked || isDone ? LearningUi.TEXT : LearningUi.MUTED),
          false);
    }
  }

  private void renderChapterText(GuiGraphics g) {
    LearningUi.panel(g, this.rightX, this.rightY, this.rightW, this.rightH, true);
    if (this.nodes.isEmpty()) {
      g.drawCenteredString(
          this.font,
          "English track is practice-first.",
          this.rightX + this.rightW / 2,
          this.rightY + this.rightH / 2 - 12,
          LearningUi.GOLD);
      g.drawCenteredString(
          this.font,
          "No theory chapters required — go practice!",
          this.rightX + this.rightW / 2,
          this.rightY + this.rightH / 2 + 2,
          LearningUi.MUTED);
      return;
    }
    Set<String> done = this.doneSet();
    TheoryNode node = this.nodes.get(this.selected);
    boolean isDone = TheoryProgress.isDone(node, done);
    boolean unlocked = TheoryProgress.isUnlocked(node, done);
    int x = this.rightX + 12;
    int panelTop = this.rightY + 34;
    int panelBottom = this.rightY + this.rightH - 8;
    int width = this.rightW - 48;
    LearningUi.item(g, "minecraft:book", x, this.rightY + 9);
    String status = isDone ? "COMPLETED" : (unlocked ? "AVAILABLE" : "LOCKED");
    int statusColor = isDone ? LearningUi.GREEN : (unlocked ? LearningUi.GOLD : LearningUi.RED);
    int sw = LearningUi.badgeWidth(this.font, status);
    int badgeX = this.rightX + this.rightW - sw - 10;
    LearningUi.badge(g, this.font, badgeX, this.rightY + 9, status, statusColor);
    this.drawScaled(
        g,
        node.title(),
        x + 20,
        this.rightY + 13,
        Math.max(30, badgeX - (x + 20) - 6),
        LearningUi.GOLD,
        true);
    LearningUi.divider(
        g, this.rightX + 8, this.rightY + 27, this.rightW - 16, LearningUi.GOLD_DARK);

    int startY = panelTop - this.textScroll;
    int y = startY;
    g.enableScissor(this.rightX + 2, panelTop, this.rightX + this.rightW - 10, panelBottom);
    if (!isDone && !unlocked) {
      for (var line :
          this.font.split(
              Component.literal(
                  "Finish first: "
                      + String.join(", ", TheoryProgress.missingPrerequisites(node, done))),
              width)) {
        g.drawString(this.font, line, x, y, LearningUi.RED, false);
        y += 10;
      }
      y += 4;
    }
    String guidedPrompt = LearningClient.wordPrompt(this.track, node.practiceWordId());
    if (!guidedPrompt.isBlank()) {
      List<FormattedCharSequence> promptLines =
          this.font.split(Component.literal("Guided practice: " + guidedPrompt), width - 8);
      List<FormattedCharSequence> instructionLines =
          isDone
              ? List.of()
              : this.font.split(
                  Component.literal(
                      "Press [P] Practice and recall this word before [C] Mark done."),
                  width - 8);
      int boxH = 9 + (promptLines.size() + instructionLines.size()) * 10;
      LearningUi.darkPanel(g, x - 4, y - 3, width + 12, boxH);
      y += 4;
      for (FormattedCharSequence line : promptLines) {
        g.drawString(this.font, line, x, y, LearningUi.GOLD, false);
        y += 10;
      }
      for (FormattedCharSequence line : instructionLines) {
        g.drawString(this.font, line, x, y + 1, LearningUi.TEXT, false);
        y += 11;
      }
      y += 10;
    }
    if (!node.summary().isBlank()) {
      for (var line : this.font.split(Component.literal(node.summary()), width)) {
        g.drawString(this.font, line, x, y, LearningUi.CYAN, false);
        y += 10;
      }
      y += 4;
    }
    for (String paragraph : node.paragraphs()) {
      for (var line : this.font.split(Component.literal(paragraph), width)) {
        g.drawString(this.font, line, x, y, LearningUi.TEXT, false);
        y += 10;
      }
      y += 5;
    }
    if (!node.examples().isEmpty()) {
      g.drawString(this.font, "Examples:", x, y, LearningUi.GOLD, true);
      y += 12;
      for (String example : node.examples()) {
        for (var line : this.font.split(Component.literal("• " + example), width)) {
          g.drawString(this.font, line, x, y, LearningUi.MUTED, false);
          y += 10;
        }
      }
    }
    g.disableScissor();
    int totalHeight = y - startY;
    this.maxTextScroll = Math.max(0, totalHeight - (panelBottom - panelTop));
    if (this.textScroll > this.maxTextScroll) {
      this.textScroll = this.maxTextScroll;
    }
    if (this.maxTextScroll > 0) {
      int trackX = this.rightX + this.rightW - 8;
      g.fill(trackX, panelTop, trackX + 4, panelBottom, 0xFF111827);
      int trackH = panelBottom - panelTop;
      int thumbH =
          Math.max(
              16, Math.round(trackH * (panelBottom - panelTop) / (float) Math.max(1, totalHeight)));
      int thumbY =
          panelTop + Math.round((trackH - thumbH) * (this.textScroll / (float) this.maxTextScroll));
      g.fill(trackX, thumbY, trackX + 4, thumbY + thumbH, LearningUi.GOLD);
    }
    if (this.maxTextScroll > 0) {
      g.drawString(
          this.font, "wheel: scroll", this.margin + 100, this.height - 24, LearningUi.MUTED, false);
    }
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

  private String clip(String text, int maxWidth) {
    if (this.font.width(text) <= maxWidth) {
      return text;
    }
    String suffix = "...";
    int end = text.length();
    while (end > 1 && this.font.width(text.substring(0, end) + suffix) > maxWidth) {
      end--;
    }
    return text.substring(0, end) + suffix;
  }
}
