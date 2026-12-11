package com.freestyle.mod.client;

import com.freestyle.mod.battle.IeltsBank;
import com.freestyle.mod.battle.IeltsGrader;
import com.freestyle.mod.battle.IeltsOfflineBank;
import com.freestyle.mod.net.Net;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class IeltsWritingScreen extends Screen {
  private final int examId;
  private final int mobEntityId;
  private final String mobName;
  private final int tier;
  private final int targetScore;
  private IeltsOfflineBank.WritingExam prompt;
  private int promptIndex;
  private boolean sprintMode = true;
  private boolean awaitingVerdict;
  private boolean done;
  private Net.IeltsWritingVerdict verdict;
  private MultiLineEditBox editor;
  private Button submitBtn;
  private Button offlineBtn;
  private Button modeBtn;
  private Button nextBtn;
  private String savedDraft = "";
  private final long openedAtNs = System.nanoTime();

  public IeltsWritingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      IeltsOfflineBank.WritingExam prompt,
      int promptIndex) {
    super(Component.literal("IELTS Writing Exam"));
    this.examId = examId;
    this.mobEntityId = mobEntityId;
    this.mobName = mobName;
    this.tier = tier;
    this.targetScore = targetScore;
    this.prompt = prompt;
    this.promptIndex = promptIndex;
  }

  public int examId() {
    return this.examId;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    if (this.editor != null) {
      this.savedDraft = this.editor.getValue();
    }
    this.clearWidgets();

    int margin = 14;
    int top = 36;
    int totalW = this.width - margin * 2;
    int leftW = Math.max(190, (int) (totalW * 0.40));
    int rightX = margin + leftW + 10;
    int rightW = totalW - leftW - 10;
    int editorH = Math.max(110, this.height - top - 52);

    this.editor =
        new MultiLineEditBox(
            this.font,
            rightX,
            top,
            rightW,
            editorH,
            Component.literal("Write your IELTS response here (check Big-6 before submitting)..."),
            Component.literal("Essay"));
    this.editor.setCharacterLimit(8000);
    this.editor.setValue(this.savedDraft);
    this.addRenderableWidget(this.editor);
    this.setInitialFocus(this.editor);

    int btnY = this.height - 32;
    this.modeBtn =
        Button.builder(
                Component.literal(this.modeLabel()),
                b -> {
                  if (!this.awaitingVerdict && !this.done) {
                    this.sprintMode = !this.sprintMode;
                    b.setMessage(Component.literal(this.modeLabel()));
                  }
                })
            .bounds(margin, btnY, 130, 20)
            .build();
    this.addRenderableWidget(this.modeBtn);

    this.nextBtn =
        Button.builder(
                Component.literal("Next Prompt"),
                b -> {
                  if (!this.awaitingVerdict && !this.done) {
                    this.prompt = ClientIelts.nextWritingPrompt();
                    this.promptIndex++;
                  }
                })
            .bounds(margin + 136, btnY, 92, 20)
            .build();
    this.addRenderableWidget(this.nextBtn);

    this.submitBtn =
        Button.builder(
                Component.literal(this.done ? "Close & Return" : "Submit Essay"),
                b -> {
                  if (this.done) {
                    this.onClose();
                  } else if (!this.awaitingVerdict) {
                    this.submitEssay();
                  }
                })
            .bounds(this.width - margin - 115, btnY, 115, 20)
            .build();
    this.addRenderableWidget(this.submitBtn);

    this.offlineBtn =
        Button.builder(
                Component.literal("Grade Offline"),
                b -> {
                  if (!this.done && !this.awaitingVerdict) {
                    this.submitOffline();
                  }
                })
            .bounds(this.width - margin - 208, btnY, 88, 20)
            .build();
    this.offlineBtn.visible = this.verdict != null && this.verdict.bandScore() < 0;
    this.addRenderableWidget(this.offlineBtn);

    this.addRenderableWidget(
        Button.builder(Component.literal("Cancel"), b -> this.onClose())
            .bounds(this.width - margin - 274, btnY, 60, 20)
            .build());
  }

  private String modeLabel() {
    return this.sprintMode ? "Mode: Sprint (>=90w)" : "Mode: Full (>=250w)";
  }

  private void submitEssay() {
    String essay = this.editor.getValue().strip();
    int wc = IeltsGrader.countWords(essay);
    if (wc < 15) {
      return;
    }
    this.awaitingVerdict = true;
    this.submitBtn.active = false;
    this.submitBtn.setMessage(Component.literal("Grading..."));
    Net.toServer(
        new Net.IeltsWritingSubmit(
            this.examId,
            this.mobEntityId,
            this.tier,
            this.targetScore,
            this.prompt.task() + " " + this.prompt.questionType(),
            this.prompt.prompt(),
            essay,
            this.sprintMode));
  }

  private void submitOffline() {
    String essay = this.editor.getValue().strip();
    int words = IeltsGrader.countWords(essay);
    List<String> warns = IeltsGrader.detectBig6Warnings(essay);
    int goal = this.sprintMode ? 90 : 250;
    int est = words >= goal ? 65 : (words >= Math.max(45, goal / 2) ? 60 : 50);
    if (warns.size() >= 3) {
      est = Math.max(40, est - 5);
    }
    int band = IeltsBank.roundToHalfBandScore(est);
    boolean passed = band >= this.targetScore;
    String criteria = "Offline Estimate · " + words + " words · " + warns.size() + " Big-6 flags";
    String fix = warns.isEmpty() ? "Clean Big-6 check!" : warns.get(0);
    String ru = "Засчитано локально (оффлайн-проверка).";
    this.verdict =
        new Net.IeltsWritingVerdict(this.examId, band, this.targetScore, passed, criteria, fix, ru);
    this.done = true;
    this.awaitingVerdict = false;
    if (this.submitBtn != null) {
      this.submitBtn.active = true;
      this.submitBtn.setMessage(Component.literal("Close & Return"));
    }
    if (this.offlineBtn != null) {
      this.offlineBtn.visible = false;
    }
    if (this.modeBtn != null) {
      this.modeBtn.active = false;
    }
    if (this.nextBtn != null) {
      this.nextBtn.active = false;
    }
    Net.toServer(
        new Net.IeltsExamResult(
            this.examId, this.mobEntityId, 3, band, this.targetScore, false, criteria));
  }

  public void applyVerdict(Net.IeltsWritingVerdict v) {
    this.awaitingVerdict = false;
    this.verdict = v;
    if (v.bandScore() < 0) {
      this.done = false;
      if (this.submitBtn != null) {
        this.submitBtn.active = true;
        this.submitBtn.setMessage(Component.literal("Retry AI"));
      }
      if (this.offlineBtn != null) {
        this.offlineBtn.visible = true;
        this.offlineBtn.active = true;
      }
      return;
    }
    this.done = true;
    if (this.submitBtn != null) {
      this.submitBtn.active = true;
      this.submitBtn.setMessage(Component.literal("Close & Return"));
    }
    if (this.offlineBtn != null) {
      this.offlineBtn.visible = false;
    }
    if (this.modeBtn != null) {
      this.modeBtn.active = false;
    }
    if (this.nextBtn != null) {
      this.nextBtn.active = false;
    }
  }

  @Override
  public void onClose() {
    if (!this.done && !this.awaitingVerdict) {
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId, this.mobEntityId, 3, 0, this.targetScore, true, "cancelled"));
    }
    super.onClose();
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    int margin = 14;
    int top = 36;
    int totalW = this.width - margin * 2;
    int leftW = Math.max(190, (int) (totalW * 0.40));
    int leftH = Math.max(110, this.height - top - 52);

    // Header
    long elapsed = Math.max(0L, (System.nanoTime() - this.openedAtNs) / 1_000_000_000L);
    String title =
        "IELTS WRITING · vs "
            + this.mobName
            + " · Target Band "
            + IeltsBank.formatBand(this.targetScore);
    g.drawString(this.font, title, margin, 12, 0xFFFFD24A, true);
    String timeStr = String.format("%d:%02d", elapsed / 60, elapsed % 60);
    g.drawString(
        this.font, timeStr, this.width - margin - this.font.width(timeStr), 12, 0xFF9FB0D6, false);

    // Left panel background
    g.fill(margin, top, margin + leftW, top + leftH, 0xFF131826);
    g.fill(margin, top, margin + leftW, top + 1, 0xFF33415C);

    int y = top + 8;
    int textW = leftW - 16;
    String topicHdr =
        this.prompt.task().toUpperCase()
            + " · "
            + this.prompt.questionType()
            + " · "
            + this.prompt.topic();
    for (FormattedCharSequence line : this.font.split(Component.literal(topicHdr), textW)) {
      g.drawString(this.font, line, margin + 8, y, 0xFF66E3FF, false);
      y += 10;
    }
    y += 4;

    for (FormattedCharSequence line :
        this.font.split(Component.literal(this.prompt.prompt()), textW)) {
      if (y > top + leftH - 70) {
        break;
      }
      g.drawString(this.font, line, margin + 8, y, 0xFFFFFFFF, false);
      y += 11;
    }
    y += 6;

    if (!this.prompt.tip().isBlank() && y < top + leftH - 50) {
      for (FormattedCharSequence line :
          this.font.split(Component.literal("Tip: " + this.prompt.tip()), textW)) {
        if (y > top + leftH - 42) {
          break;
        }
        g.drawString(this.font, line, margin + 8, y, 0xFFB0B8CE, false);
        y += 10;
      }
    }

    // Live metrics + Big-6 check or AI Verdict at bottom of left panel
    String draft = this.editor != null ? this.editor.getValue() : "";
    int wc = IeltsGrader.countWords(draft);
    int goal = this.sprintMode ? 90 : 250;
    int wcCol = wc >= goal ? 0xFF55FF55 : 0xFFFFCC44;
    int infoY = top + leftH - 36;

    if (this.verdict != null) {
      boolean recoverable = this.verdict.bandScore() < 0;
      int vCol = recoverable ? 0xFFFFCC44 : (this.verdict.passed() ? 0xFF55FF55 : 0xFFFF5555);
      String resStr =
          recoverable
              ? "AI TIMEOUT — SAVED"
              : "BAND "
                  + IeltsBank.formatBand(this.verdict.bandScore())
                  + (this.verdict.passed() ? " · PASS!" : " · FAIL");
      g.drawString(this.font, resStr, margin + 8, y + 4, vCol, true);
      int vy = y + 16;
      List<String> feedbackLines = new ArrayList<>();
      feedbackLines.add(this.verdict.criteriaLine());
      if (!this.verdict.fixLine().isBlank()) {
        feedbackLines.add("Fix: " + this.verdict.fixLine());
      }
      if (!this.verdict.ruTip().isBlank()) {
        feedbackLines.add("RU: " + this.verdict.ruTip());
      }
      for (String fl : feedbackLines) {
        for (FormattedCharSequence line : this.font.split(Component.literal(fl), textW)) {
          if (vy > top + leftH - 12) {
            break;
          }
          g.drawString(this.font, line, margin + 8, vy, 0xFFE6EAFF, false);
          vy += 10;
        }
      }
    } else {
      List<String> warns = IeltsGrader.detectBig6Warnings(draft);
      if (!warns.isEmpty() && y + 6 < infoY - 12) {
        for (FormattedCharSequence line :
            this.font.split(Component.literal("Big-6: " + warns.get(0)), textW)) {
          g.drawString(this.font, line, margin + 8, infoY - 14, 0xFFFF8866, false);
          break;
        }
      }
      g.drawString(
          this.font, "Words: " + wc + " / " + goal + "+", margin + 8, infoY + 12, wcCol, false);
    }

    super.render(g, mouseX, mouseY, partialTick);
  }
}
