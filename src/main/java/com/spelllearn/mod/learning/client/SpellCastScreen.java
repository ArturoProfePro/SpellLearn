package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.core.LearningRules;
import com.spelllearn.mod.learning.net.LearningNet;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** RPG word-recall ritual screen used for typed practice and recall. */
public final class SpellCastScreen extends Screen {
  private final String track;
  private LearningNet.TrackView view;
  private EditBox input;
  private LearningUi.RpgButton submit;
  private String status = "";
  private String example = "";
  private int statusColor = LearningUi.MUTED;
  private boolean awaiting;
  private long ignoreCharsUntil;

  private boolean compact;
  private int px;
  private int py;
  private int pw;
  private int ph;
  private int inset;
  private int inputX;
  private int inputY;
  private int inputW;
  private int inputH;
  private int inputLabelY;
  private int btnY;
  private int btnH;
  private int promptLabelY;
  private int promptY;
  private int infoY;
  private int focusY;
  private int feedbackTop;
  private int feedbackBottom;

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

  private void computeLayout() {
    this.compact = this.height < 330;
    int margin = this.compact ? 12 : 30;
    this.pw = Math.min(540, Math.max(280, this.width - margin * 2));
    int minH = this.compact ? 180 : 220;
    this.ph = Math.min(280, Math.max(minH, this.height - margin * 2));
    this.px = (this.width - this.pw) / 2;
    this.py = Math.max(this.compact ? 8 : 16, (this.height - this.ph) / 2);
    this.inset = this.compact ? 34 : 46;
    this.inputX = this.px + this.inset;
    this.inputW = this.pw - this.inset * 2;
    this.btnH = this.compact ? 22 : 24;
    if (this.compact) {
      this.btnY = this.py + this.ph - 10 - this.btnH;
      this.inputH = 18;
      this.inputY = this.btnY - 8 - this.inputH;
      this.inputLabelY = this.inputY - 11;
      this.promptLabelY = this.py + 38;
      this.promptY = this.py + 51;
      this.infoY = this.py + 78;
      this.focusY = this.py + 97;
      this.feedbackTop = this.py + 112;
      this.feedbackBottom = Math.max(this.feedbackTop + 10, this.inputLabelY - 4);
    } else {
      this.btnY = this.py + this.ph - 46;
      this.inputH = 20;
      this.inputY = this.py + this.ph - 78;
      this.inputLabelY = this.py + this.ph - 90;
      this.promptLabelY = this.py + 43;
      this.promptY = this.py + 60;
      this.infoY = this.py + 96;
      this.focusY = this.py + 118;
      this.feedbackTop = this.py + 132;
      this.feedbackBottom = Math.max(this.feedbackTop + 10, this.inputLabelY - 4);
    }
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    this.ignoreCharsUntil = Util.getMillis() + 180L;
    int cx = this.width / 2;
    this.input =
        new EditBox(
            this.font,
            this.inputX,
            this.inputY,
            this.inputW,
            this.inputH,
            Component.literal("Type the word"));
    this.input.setMaxLength(64);
    this.input.setValue("");
    this.input.setEditable(!this.awaiting);
    this.addRenderableWidget(this.input);
    this.setFocused(this.input);

    int btnW = Math.min(154, Math.max(70, (this.pw - this.inset * 2 - 10) / 2));
    this.submit =
        LearningUi.RpgButton.of(
            cx - btnW - 5,
            this.btnY,
            btnW,
            this.btnH,
            "Ritual [Enter]",
            b -> this.submit(),
            LearningUi.GOLD,
            "minecraft:enchanted_book");
    this.submit.active = !this.awaiting;
    this.addRenderableWidget(this.submit);
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            cx + 5,
            this.btnY,
            btnW,
            this.btnH,
            "Close [ESC]",
            b -> this.onClose(),
            LearningUi.RED,
            null));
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
      this.setFocused(this.input);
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
      this.setFocused(this.input);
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
  public boolean charTyped(char codePoint, int modifiers) {
    if (Util.getMillis() < this.ignoreCharsUntil) {
      return true;
    }
    return super.charTyped(codePoint, modifiers);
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
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    int cx = this.width / 2;
    LearningUi.panel(g, this.px, this.py, this.pw, this.ph, true);

    int iconSize = this.compact ? 22 : 24;
    int iconX = this.px + (this.compact ? 10 : 12);
    int iconY = this.py + (this.compact ? 7 : 9);
    LearningUi.iconFrame(
        g, "minecraft:writable_book", iconX, iconY, iconSize, LearningUi.GOLD, true);
    g.drawString(
        this.font,
        "WORD RITUAL",
        iconX + iconSize + 8,
        this.py + (this.compact ? 9 : 11),
        LearningUi.GOLD,
        true);
    String trackBadge = this.track.toUpperCase(Locale.ROOT) + " · " + this.view.charges();
    int tbw = LearningUi.badgeWidth(this.font, trackBadge);
    LearningUi.badge(
        g,
        this.font,
        this.px + this.pw - tbw - 12,
        this.py + (this.compact ? 7 : 10),
        trackBadge,
        LearningUi.CYAN);
    LearningUi.divider(
        g, this.px + 10, this.py + (this.compact ? 30 : 34), this.pw - 20, LearningUi.GOLD_DARK);

    g.drawCenteredString(
        this.font, "SPEAK OR TYPE THE WORD FOR", cx, this.promptLabelY, LearningUi.MUTED);
    String prompt = this.view.prompt();
    float scale =
        Math.min(
            this.compact ? 1.55F : 1.8F, (this.pw - 50.0F) / Math.max(1, this.font.width(prompt)));
    scale = Math.max(0.45F, scale);
    float promptHeight = 9.0F * scale;
    float promptDrawY = Math.max(this.promptY, this.infoY - 10 - promptHeight);
    g.pose().pushPose();
    g.pose().translate(cx, promptDrawY, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, prompt, -this.font.width(prompt) / 2, 0, LearningUi.TEXT, true);
    g.pose().popPose();

    g.drawString(this.font, "CHARGES", this.px + 16, this.infoY + 3, LearningUi.GOLD, true);
    LearningUi.charges(
        g, this.px + 72, this.infoY - 1, this.view.charges(), LearningRules.MAX_CHARGES);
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
      rightInfo = "R = IRON SPELL VOICE CAST";
      rightColor = LearningUi.MUTED;
    }
    int rw = LearningUi.badgeWidth(this.font, rightInfo);
    LearningUi.badge(
        g, this.font, this.px + this.pw - rw - 12, this.infoY - 3, rightInfo, rightColor);

    List<String> focus = LearningClient.wordCategories(this.track, this.view.wordId());
    if (!focus.isEmpty()) {
      this.drawCenteredScaled(
          g,
          "IELTS focus: " + String.join(", ", focus),
          cx,
          this.focusY,
          Math.max(100, this.pw - 40),
          LearningUi.CYAN);
    }
    this.renderFeedbackBlock(g, cx);

    this.drawScaled(
        g,
        "TYPE THE WORD",
        this.inputX,
        this.inputLabelY,
        Math.max(70, this.inputW - 4),
        LearningUi.GOLD_DARK);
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

  private void renderFeedbackBlock(GuiGraphics g, int cx) {
    if ((this.status == null || this.status.isBlank())
        && (this.example == null || this.example.isBlank())) {
      return;
    }
    int maxWidth = Math.max(100, this.pw - 2 * this.inset);
    int maxLines = Math.max(1, (this.feedbackBottom - this.feedbackTop + 2) / 10);
    List<FormattedCharSequence> statusLines =
        this.status == null || this.status.isBlank()
            ? List.of()
            : this.font.split(Component.literal(this.status), maxWidth);
    List<FormattedCharSequence> exampleLines =
        this.example == null || this.example.isBlank()
            ? List.of()
            : this.font.split(Component.literal("Example: " + this.example), maxWidth);
    int shownStatus = Math.min(statusLines.size(), maxLines);
    int exampleSlots = maxLines - shownStatus;
    int shownExample = Math.min(exampleLines.size(), exampleSlots);
    int blockHeight = (shownStatus + shownExample) * 10;
    int reserved = Math.max(blockHeight, this.feedbackBottom - this.feedbackTop);
    int y = this.feedbackTop + Math.max(0, (reserved - blockHeight) / 2);
    for (int i = 0; i < shownStatus; i++) {
      g.drawCenteredString(this.font, statusLines.get(i), cx, y, this.statusColor);
      y += 10;
    }
    for (int i = 0; i < shownExample; i++) {
      g.drawCenteredString(this.font, exampleLines.get(i), cx, y, LearningUi.MUTED);
      y += 10;
    }
  }

  private void drawScaled(GuiGraphics g, String text, int x, int y, int maxWidth, int color) {
    if (text == null || text.isEmpty() || maxWidth <= 4) {
      return;
    }
    float scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(text)));
    g.pose().pushPose();
    g.pose().translate(x, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, text, 0, 0, color, false);
    g.pose().popPose();
  }

  private void drawCenteredScaled(
      GuiGraphics g, String text, int cx, int y, int maxWidth, int color) {
    if (text == null || text.isEmpty() || maxWidth <= 4) {
      return;
    }
    float scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(text)));
    g.pose().pushPose();
    g.pose().translate(cx, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, text, -this.font.width(text) / 2, 0, color, false);
    g.pose().popPose();
  }
}
