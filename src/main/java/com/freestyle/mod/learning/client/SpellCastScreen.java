package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.core.LearningRules;
import com.freestyle.mod.learning.net.LearningNet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** RPG word-recall ritual screen used for practice and skill tests. */
public final class SpellCastScreen extends Screen {
  private final String track;
  private LearningNet.TrackView view;
  private EditBox input;
  private LearningUi.RpgButton submit;
  private String status = "";
  private String example = "";
  private int statusColor = LearningUi.MUTED;
  private boolean awaiting;

  public SpellCastScreen(LearningNet.TrackView view) {
    super(Component.literal("Spell Recall"));
    this.view = view;
    this.track = view.track();
  }

  public String track() {
    return this.track;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private int panelW() {
    return Math.min(540, Math.max(300, this.width - 60));
  }

  private int panelH() {
    return Math.min(280, Math.max(220, this.height - 90));
  }

  private int panelX() {
    return (this.width - this.panelW()) / 2;
  }

  private int panelY() {
    return Math.max(16, (this.height - this.panelH()) / 2);
  }

  @Override
  protected void init() {
    this.clearWidgets();
    int px = this.panelX();
    int py = this.panelY();
    int pw = this.panelW();
    int ph = this.panelH();
    int cx = this.width / 2;
    this.input =
        new EditBox(
            this.font, px + 46, py + ph - 78, pw - 92, 20, Component.literal("Type the word"));
    this.input.setMaxLength(64);
    this.input.setValue("");
    this.input.setEditable(!this.awaiting);
    this.input.setFocused(true);
    this.setInitialFocus(this.input);
    this.addRenderableWidget(this.input);

    int btnY = py + ph - 46;
    int btnW = Math.min(154, (pw - 46) / 2);
    this.submit =
        LearningUi.RpgButton.of(
            cx - btnW - 5,
            btnY,
            btnW,
            24,
            "Ritual [Enter]",
            b -> this.submit(),
            LearningUi.GOLD,
            "minecraft:enchanted_book");
    this.submit.active = !this.awaiting;
    this.addRenderableWidget(this.submit);
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            cx + 5, btnY, btnW, 24, "Close [ESC]", b -> this.onClose(), LearningUi.RED, null));
  }

  private void submit() {
    if (this.awaiting || this.input == null) {
      return;
    }
    String answer = this.input.getValue().strip();
    if (answer.isEmpty()) {
      this.status = "Type the word first.";
      this.statusColor = LearningUi.GOLD;
      this.example = "";
      return;
    }
    LearningNet.TrackView current = LearningClient.view(this.track);
    if (current == null) {
      this.status = "No learning track synced.";
      this.statusColor = LearningUi.RED;
      return;
    }
    this.view = current;
    this.awaiting = true;
    this.input.setEditable(false);
    this.status = "Checking...";
    this.example = "";
    this.statusColor = LearningUi.MUTED;
    if (this.submit != null) {
      this.submit.active = false;
    }
    LearningClient.sendAttempt(this.track, current.wordId(), answer, 0);
  }

  public void onFeedback(LearningNet.Feedback feedback) {
    this.awaiting = false;
    this.refreshView();
    if (this.input != null) {
      this.input.setEditable(true);
      this.input.setFocused(true);
      // The server advances to another word on mistakes too, so never keep the old answer.
      this.input.setValue("");
    }
    if (this.submit != null) {
      this.submit.active = true;
    }
    String expected = feedback.expected() == null ? "" : feedback.expected();
    String message = feedback.message() == null ? "" : feedback.message();
    boolean showExpected = !expected.isBlank() && !message.contains(expected);
    this.status = message + (showExpected ? "  →  " + expected : "");
    this.example = feedback.example() == null ? "" : feedback.example().strip();
    this.statusColor = feedback.success() ? LearningUi.GREEN : LearningUi.RED;
  }

  /** Called after a fresh Sync arrives so the prompt and charges reflect the new server state. */
  public void onSync() {
    this.refreshView();
  }

  private void refreshView() {
    LearningNet.TrackView current = LearningClient.view(this.track);
    if (current != null) {
      this.view = current;
    }
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if ((key == 257 || key == 335) && !this.awaiting) {
      this.submit();
      return true;
    }
    if (key == 259 && this.input != null && !this.awaiting && Screen.hasControlDown()) {
      this.input.setValue("");
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    LearningUi.backdrop(g, this.width, this.height);
    int px = this.panelX();
    int py = this.panelY();
    int pw = this.panelW();
    int ph = this.panelH();
    int cx = this.width / 2;
    LearningUi.panel(g, px, py, pw, ph, true);

    boolean trialForSpell =
        LearningClient.isTrialActive() && this.track.equals(LearningClient.trialTrack());
    String title = trialForSpell ? "SKILL TRIAL" : "WORD RITUAL";
    LearningUi.iconFrame(
        g,
        trialForSpell ? "minecraft:enchanted_book" : "minecraft:writable_book",
        px + 12,
        py + 9,
        24,
        trialForSpell ? LearningUi.PURPLE : LearningUi.GOLD,
        true);
    g.drawString(this.font, title, px + 44, py + 11, LearningUi.GOLD, true);
    String trackBadge = this.track.toUpperCase(Locale.ROOT) + " · " + this.view.charges();
    int tbw = LearningUi.badgeWidth(this.font, trackBadge);
    LearningUi.badge(g, this.font, px + pw - tbw - 12, py + 10, trackBadge, LearningUi.CYAN);
    LearningUi.divider(g, px + 10, py + 34, pw - 20, LearningUi.GOLD_DARK);

    g.drawCenteredString(this.font, "SPEAK OR TYPE THE WORD FOR", cx, py + 43, LearningUi.MUTED);
    String prompt = this.view.prompt();
    float scale = Math.min(1.8F, (pw - 70.0F) / Math.max(1, this.font.width(prompt)));
    scale = Math.max(0.85F, scale);
    g.pose().pushPose();
    g.pose().translate(cx, py + 60.0F, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, prompt, -this.font.width(prompt) / 2, 0, LearningUi.TEXT, true);
    g.pose().popPose();

    int infoY = py + 96;
    g.drawString(this.font, "CHARGES", px + 16, infoY + 3, LearningUi.GOLD, true);
    LearningUi.charges(g, px + 72, infoY - 1, this.view.charges(), LearningRules.MAX_CHARGES);
    long cooldown = LearningClient.isDebug() ? 0L : LearningClient.cooldownRemainingMs(this.track);
    String rightInfo;
    int rightColor;
    if (cooldown > 0) {
      rightInfo = "COOLDOWN " + ((cooldown + 999L) / 1000L) + "s";
      rightColor = LearningUi.RED;
    } else if (LearningClient.isDebug()) {
      rightInfo = "DEBUG CAST";
      rightColor = LearningUi.CYAN;
    } else {
      rightInfo = "R = VOICE SKILL CAST";
      rightColor = LearningUi.MUTED;
    }
    int rw = LearningUi.badgeWidth(this.font, rightInfo);
    LearningUi.badge(g, this.font, px + pw - rw - 12, infoY - 3, rightInfo, rightColor);

    int lineY = infoY + 22;
    if (trialForSpell) {
      String trial =
          "SKILL TEST "
              + LearningClient.trialSuccesses()
              + "/"
              + LearningClient.trialRequired()
              + " · "
              + LearningClient.spellName(LearningClient.trialSpell());
      int tw = LearningUi.badgeWidth(this.font, trial);
      LearningUi.badge(g, this.font, cx - tw / 2, lineY, trial, LearningUi.PURPLE);
      lineY += 20;
    } else {
      List<String> focus = LearningClient.wordCategories(this.track, this.view.wordId());
      if (!focus.isEmpty()) {
        g.drawCenteredString(
            this.font, "IELTS focus: " + String.join(", ", focus), cx, lineY, LearningUi.CYAN);
      }
      lineY += 14;
    }
    if (!this.status.isBlank()) {
      lineY =
          drawCenteredWrapped(g, this.status, cx, lineY, this.statusColor, Math.max(120, pw - 48));
    }
    if (!this.example.isBlank()) {
      drawCenteredWrapped(
          g,
          "Example: " + this.example,
          cx,
          Math.max(lineY + 2, py + ph - 118),
          LearningUi.MUTED,
          Math.max(120, pw - 48));
    }
    g.drawString(this.font, "TYPE THE WORD", px + 46, py + ph - 90, LearningUi.GOLD_DARK, false);
    if (this.input != null) {
      LearningUi.border(
          g,
          this.input.getX() - 2,
          this.input.getY() - 2,
          this.input.getWidth() + 4,
          this.input.getHeight() + 4,
          this.awaiting ? LearningUi.BORDER_DIM : LearningUi.GOLD);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private int drawCenteredWrapped(
      GuiGraphics g, String text, int cx, int y, int color, int maxWidth) {
    for (var line : this.font.split(Component.literal(text), maxWidth)) {
      g.drawCenteredString(this.font, line, cx, y, color);
      y += 10;
    }
    return y;
  }
}
