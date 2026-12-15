package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.core.WordDifficulty;
import com.freestyle.mod.learning.net.LearningNet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Typed active-recall cast. Voice is available from the [V] key and the codex screen. */
public final class SpellCastScreen extends Screen {
  private final String track;
  private LearningNet.TrackView view;
  private EditBox input;
  private Button submit;
  private String status = "";
  private String example = "";
  private int statusColor = 0xFF9FB0D6;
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

  @Override
  protected void init() {
    this.clearWidgets();
    int cx = this.width / 2;
    int cy = this.height / 2;
    this.input =
        new EditBox(this.font, cx - 130, cy - 8, 260, 20, Component.literal("Type the word"));
    this.input.setMaxLength(64);
    this.input.setValue("");
    this.input.setEditable(!this.awaiting);
    this.input.setFocused(true);
    this.setInitialFocus(this.input);
    this.addRenderableWidget(this.input);

    this.submit =
        Button.builder(Component.literal("Cast"), b -> this.submit())
            .bounds(cx - 130, cy + 20, 126, 20)
            .build();
    this.addRenderableWidget(this.submit);
    this.addRenderableWidget(
        Button.builder(Component.literal("Close"), b -> this.onClose())
            .bounds(cx + 4, cy + 20, 126, 20)
            .build());
  }

  private void submit() {
    if (this.awaiting || this.input == null) {
      return;
    }
    String answer = this.input.getValue().strip();
    if (answer.isEmpty()) {
      this.status = "Type the word first.";
      this.statusColor = 0xFFFFD24A;
      this.example = "";
      return;
    }
    LearningNet.TrackView current = LearningClient.view(this.track);
    if (current == null) {
      this.status = "No learning track synced.";
      this.statusColor = 0xFFFF5555;
      return;
    }
    this.view = current;
    this.awaiting = true;
    this.input.setEditable(false);
    this.status = "Checking...";
    this.example = "";
    this.statusColor = 0xFF9FB0D6;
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
    this.statusColor = feedback.success() ? 0xFF55FF55 : 0xFFFF5555;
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
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    int cx = this.width / 2;
    int y = this.height / 2 - 100;
    g.drawCenteredString(this.font, "SPELL RECALL", cx, y, 0xFFFFD24A);
    boolean trialForSpell =
        LearningClient.isTrialActive() && this.track.equals(LearningClient.trialTrack());
    String bound = LearningClient.boundSpellForWord(this.track, this.view.wordId());
    String spellLine;
    if (trialForSpell) {
      spellLine =
          this.track.toUpperCase()
              + " · "
              + LearningClient.spellName(LearningClient.trialSpell())
              + " · SKILL TEST "
              + LearningClient.trialSuccesses()
              + "/"
              + LearningClient.trialRequired();
    } else if (!bound.isBlank()) {
      int boundLevel = LearningClient.spellLevel(bound);
      WordEntry boundWord = LearningClient.wordEntry(this.track, this.view.wordId());
      int difficulty = LearningClient.boundDifficulty(boundWord, bound);
      spellLine =
          this.track.toUpperCase()
              + " · voice word: "
              + LearningClient.spellName(bound)
              + (boundLevel > 0 ? " Lv" + boundLevel : " (locked)")
              + " · "
              + WordDifficulty.label(difficulty);
    } else {
      spellLine = this.track.toUpperCase() + " · voice recall · this word casts no spell";
    }
    g.drawCenteredString(this.font, spellLine, cx, y + 14, 0xFF9FB0D6);
    g.drawCenteredString(this.font, "Word for: " + this.view.prompt(), cx, y + 34, 0xFFE6EAFF);
    long cooldown = LearningClient.isDebug() ? 0L : LearningClient.cooldownRemainingMs(this.track);
    String chargesLine =
        "Charges: "
            + this.view.charges()
            + (cooldown > 0 ? "  ·  cooldown " + ((cooldown + 999L) / 1000L) + "s" : "")
            + "  ·  type + Enter; only voice [V] casts spells";
    g.drawCenteredString(this.font, chargesLine, cx, y + 48, 0xFF9FB0D6);
    if (LearningClient.isTrialActive() && this.track.equals(LearningClient.trialTrack())) {
      g.drawCenteredString(
          this.font,
          "SKILL TEST: "
              + LearningClient.trialSuccesses()
              + "/"
              + LearningClient.trialRequired()
              + " · "
              + LearningClient.spellName(LearningClient.trialSpell())
              + " · cancel in /learn skills",
          cx,
          y + 59,
          0xFFFFD24A);
    } else {
      java.util.List<String> focus = LearningClient.wordCategories(this.track, this.view.wordId());
      if (!focus.isEmpty()) {
        g.drawCenteredString(
            this.font, "IELTS focus: " + String.join(", ", focus), cx, y + 59, 0xFF66E3FF);
      }
    }
    int statusY = y + 72;
    if (!this.status.isBlank()) {
      statusY =
          drawCenteredWrapped(
              g, this.status, cx, statusY, this.statusColor, Math.max(120, this.width - 40));
    }
    if (!this.example.isBlank()) {
      drawCenteredWrapped(
          g,
          "Example: " + this.example,
          cx,
          Math.max(statusY + 2, this.height / 2 + 52),
          0xFF9FB0D6,
          Math.max(120, this.width - 40));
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
