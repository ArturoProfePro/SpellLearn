package com.freestyle.mod.learning.client;

import com.freestyle.mod.client.Notices;
import com.freestyle.mod.learning.api.TheoryNode;
import com.freestyle.mod.learning.content.TheoryCatalog;
import com.freestyle.mod.learning.core.TheoryProgress;
import com.freestyle.mod.learning.net.LearningNet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Minimal ACQUIRE-themed quest book for theory. Currently used by the German track. */
public final class TheoryScreen extends Screen {
  private static final TheoryCatalog CATALOG = TheoryCatalog.loadDefault();
  private static final int GOLD = 0xFFFFD24A;
  private static final int GREY = 0xFF9FB0D6;
  private static final int GREEN = 0xFF55FF55;
  private static final int RED = 0xFFFF5555;

  private final String track;
  private List<TheoryNode> nodes;
  private int selected;
  private boolean selectionInitialized;
  private int textScroll;
  private int maxTextScroll;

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

  @Override
  protected void init() {
    this.clearWidgets();
    int x = 20;
    int y = 48;
    if (this.nodes.isEmpty()) {
      this.addRenderableWidget(
          Button.builder(Component.literal("Close"), b -> this.onClose())
              .bounds(20, this.height - 34, 80, 20)
              .build());
      return;
    }
    Set<String> done = this.doneSet();
    if (!this.selectionInitialized) {
      int recommended = TheoryProgress.recommendedIndex(this.nodes, done);
      this.selected = Math.max(0, recommended);
      this.selectionInitialized = true;
    }
    this.selected = Math.max(0, Math.min(this.selected, this.nodes.size() - 1));
    int step = Math.max(15, Math.min(22, (this.height - y - 46) / Math.max(1, this.nodes.size())));
    int buttonHeight = Math.max(13, step - 2);
    for (int i = 0; i < this.nodes.size(); i++) {
      final int index = i;
      TheoryNode node = this.nodes.get(i);
      boolean isDone = TheoryProgress.isDone(node, done);
      boolean unlocked = TheoryProgress.isUnlocked(node, done);
      String prefix = (i == this.selected ? "▶ " : "") + (isDone ? "✓ " : (unlocked ? "" : "· "));
      this.addRenderableWidget(
          Button.builder(
                  Component.literal(prefix + node.title()),
                  b -> {
                    this.selected = index;
                    this.textScroll = 0;
                    this.init();
                  })
              .bounds(x, y + i * step, 250, buttonHeight)
              .build());
    }
    TheoryNode node = this.nodes.get(this.selected);
    boolean isDone = TheoryProgress.isDone(node, done);
    boolean unlocked = TheoryProgress.isUnlocked(node, done);
    Button progress =
        Button.builder(Component.literal(isDone ? "Reopen" : "Mark done"), b -> this.toggle(node))
            .bounds(110, this.height - 34, 100, 20)
            .build();
    progress.active = isDone || unlocked;
    this.addRenderableWidget(progress);
    this.addRenderableWidget(
        Button.builder(Component.literal("Practice"), b -> this.practice(node))
            .bounds(220, this.height - 34, 90, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Close"), b -> this.onClose())
            .bounds(20, this.height - 34, 80, 20)
            .build());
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
          GOLD,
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
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    if (this.maxTextScroll > 0 && mouseX >= 280) {
      this.textScroll =
          Math.max(
              0, Math.min(this.maxTextScroll, this.textScroll - (int) Math.round(delta * 24.0)));
      return true;
    }
    return super.mouseScrolled(mouseX, mouseY, delta);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    String title = "THEORY BOOK · " + this.track.toUpperCase();
    if (!this.nodes.isEmpty()) {
      int completed = TheoryProgress.completedCount(this.nodes, this.doneSet());
      title += " · " + completed + "/" + this.nodes.size();
    }
    g.drawCenteredString(this.font, title, this.width / 2, 14, GOLD);
    if (this.nodes.isEmpty()) {
      g.drawCenteredString(this.font, "No theory for this track yet.", this.width / 2, 80, GREY);
      super.render(g, mouseX, mouseY, partialTick);
      return;
    }
    g.drawCenteredString(
        this.font, "↑↓ theme · C done/reopen · P practice · ESC close", this.width / 2, 28, GREY);

    Set<String> done = this.doneSet();
    TheoryNode node = this.nodes.get(this.selected);
    int x = 290;
    int panelTop = 48;
    int panelBottom = this.height - 44;
    int width = Math.max(120, this.width - x - 10);
    int startY = panelTop - this.textScroll;
    int y = startY;
    g.enableScissor(x - 2, panelTop - 2, this.width - 6, panelBottom + 2);
    for (var line : this.font.split(Component.literal(node.title()), width)) {
      g.drawString(this.font, line, x, y, 0xFFE6EAFF, true);
      y += 10;
    }
    y += 4;
    boolean isDone = TheoryProgress.isDone(node, done);
    boolean unlocked = TheoryProgress.isUnlocked(node, done);
    String status = isDone ? "DONE" : (unlocked ? "AVAILABLE" : "LOCKED");
    g.drawString(
        this.font, "STATUS: " + status, x, y, isDone ? GREEN : (unlocked ? GOLD : RED), false);
    y += 12;
    if (!isDone && !unlocked) {
      for (var line :
          this.font.split(
              Component.literal(
                  "Finish first: "
                      + String.join(", ", TheoryProgress.missingPrerequisites(node, done))),
              width)) {
        g.drawString(this.font, line, x, y, RED, false);
        y += 10;
      }
      y += 3;
    }
    String guidedPrompt = LearningClient.wordPrompt(this.track, node.practiceWordId());
    if (!guidedPrompt.isBlank()) {
      for (var line :
          this.font.split(Component.literal("Guided practice: " + guidedPrompt), width)) {
        g.drawString(this.font, line, x, y, GOLD, false);
        y += 10;
      }
      if (!isDone) {
        for (var line :
            this.font.split(
                Component.literal("Press [P] Practice and recall this word before [C] Mark done."),
                width)) {
          g.drawString(this.font, line, x, y, 0xFFE6EAFF, false);
          y += 10;
        }
      }
      y += 2;
    }
    if (!node.summary().isBlank()) {
      for (var line : this.font.split(Component.literal(node.summary()), width)) {
        g.drawString(this.font, line, x, y, 0xFF66E3FF, false);
        y += 10;
      }
      y += 4;
    }
    for (String paragraph : node.paragraphs()) {
      for (var line : this.font.split(Component.literal(paragraph), width)) {
        g.drawString(this.font, line, x, y, 0xFFE6EAFF, false);
        y += 10;
      }
      y += 5;
    }
    if (!node.examples().isEmpty()) {
      g.drawString(this.font, "Examples:", x, y, GOLD, false);
      y += 12;
      for (String example : node.examples()) {
        for (var line : this.font.split(Component.literal("• " + example), width)) {
          g.drawString(this.font, line, x, y, 0xFF9FB0D6, false);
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
      g.drawString(this.font, "wheel: scroll", this.width - 80, 28, GREY, false);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }
}
