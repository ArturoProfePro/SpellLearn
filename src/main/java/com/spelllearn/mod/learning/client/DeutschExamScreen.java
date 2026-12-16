package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.battle.IeltsStuckState;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.net.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Shared plumbing for German B1→B2 program exam screens. */
public abstract class DeutschExamScreen extends Screen {
  protected final int examId;
  protected final int mobEntityId;
  protected final String mobName;
  protected final int skillCode;
  protected final int targetScore;
  protected final CourseCatalog.Lesson lesson;
  protected boolean resultSent;
  protected int resultScore = -1;
  protected final long openedAtNs = System.nanoTime();

  protected DeutschExamScreen(
      String title,
      int examId,
      int mobEntityId,
      String mobName,
      int skillCode,
      int targetScore,
      CourseCatalog.Lesson lesson) {
    super(Component.literal(title));
    this.examId = examId;
    this.mobEntityId = mobEntityId;
    this.mobName = mobName == null ? "" : mobName;
    this.skillCode = skillCode;
    this.targetScore = targetScore;
    this.lesson = lesson;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  protected void sendResult(int scorePercent, String summary) {
    if (this.resultSent) {
      return;
    }
    this.resultSent = true;
    this.resultScore = Math.max(0, Math.min(100, scorePercent));
    if (this.minecraft != null && this.minecraft.getConnection() != null) {
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId,
              this.mobEntityId,
              this.skillCode,
              this.resultScore,
              this.targetScore,
              false,
              summary == null ? "" : summary));
    }
  }

  protected void sendAbortOnce() {
    if (!IeltsStuckState.needsAbort(this.resultSent)) {
      return;
    }
    this.resultSent = true;
    if (this.minecraft != null && this.minecraft.getConnection() != null) {
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId,
              this.mobEntityId,
              this.skillCode,
              0,
              this.targetScore,
              true,
              "cancelled"));
    }
  }

  protected void cleanup() {}

  @Override
  public void removed() {
    this.sendAbortOnce();
    this.cleanup();
    super.removed();
  }

  @Override
  public void onClose() {
    this.sendAbortOnce();
    this.cleanup();
    super.onClose();
  }

  protected void renderExamHeader(GuiGraphics g, String skillLabel) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    String title = "DEUTSCH B1→B2 · " + skillLabel + " · vs " + this.mobName;
    String right = "Ziel " + this.targetScore + "%";
    int maxTitle = this.width - 28 - this.font.width(right) - 10;
    if (this.font.width(title) > maxTitle && maxTitle > 30) {
      float scale = Math.max(0.5F, maxTitle / (float) this.font.width(title));
      g.pose().pushPose();
      g.pose().translate(14.0F, 12.0F, 0.0F);
      g.pose().scale(scale, scale, 1.0F);
      g.drawString(this.font, title, 0, 0, 0xFFFFD24A, true);
      g.pose().popPose();
    } else {
      g.drawString(this.font, title, 14, 12, 0xFFFFD24A, true);
    }
    g.drawString(this.font, right, this.width - 14 - this.font.width(right), 12, 0xFF66E3FF, false);
  }

  protected boolean passed() {
    return this.resultScore >= this.targetScore;
  }
}
