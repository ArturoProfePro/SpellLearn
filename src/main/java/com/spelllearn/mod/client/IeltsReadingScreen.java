package com.spelllearn.mod.client;

import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.IeltsGrader;
import com.spelllearn.mod.battle.IeltsOfflineBank;
import com.spelllearn.mod.battle.IeltsStuckState;
import com.spelllearn.mod.net.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public final class IeltsReadingScreen extends Screen {
  private final int examId;
  private final int mobEntityId;
  private final String mobName;
  private final int tier;
  private final int targetScore;
  private IeltsOfflineBank.ReadingExam exam;

  private final Map<Integer, String> selectedOptions = new HashMap<>();
  private final Map<Integer, LinkedHashSet<String>> multiSelections = new HashMap<>();
  private final Map<Integer, EditBox> textInputs = new HashMap<>();
  private final Map<Integer, String> draftTexts = new HashMap<>();
  private final List<OptionRect> optionHits = new ArrayList<>();

  private int passageScroll;
  private int passageMaxScroll;
  private int questionScroll;
  private int questionMaxScroll;
  private boolean submitted;
  private boolean resultSent;
  private int resultBand;
  private int correctCount;
  private int totalMarks;
  private Button submitBtn;
  private Button nextBtn;
  private final long openedAtNs = System.nanoTime();

  public IeltsReadingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      IeltsOfflineBank.ReadingExam exam) {
    super(Component.literal("IELTS Reading Exam"));
    this.examId = examId;
    this.mobEntityId = mobEntityId;
    this.mobName = mobName;
    this.tier = tier;
    this.targetScore = targetScore;
    this.exam = exam;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    for (Map.Entry<Integer, EditBox> e : this.textInputs.entrySet()) {
      this.draftTexts.put(e.getKey(), e.getValue().getValue());
    }
    this.clearWidgets();
    this.textInputs.clear();

    List<IeltsOfflineBank.ExamQuestion> qs = this.exam.questions();
    for (int i = 0; i < qs.size(); i++) {
      IeltsOfflineBank.ExamQuestion q = qs.get(i);
      if ("text".equals(q.kind())) {
        EditBox box = new EditBox(this.font, 0, -100, 140, 16, Component.literal("Answer"));
        box.setMaxLength(64);
        box.setValue(this.draftTexts.getOrDefault(i, ""));
        box.setEditable(!this.submitted);
        this.addRenderableWidget(box);
        this.textInputs.put(i, box);
      }
    }

    int margin = 14;
    int btnY = this.height - 30;
    this.nextBtn =
        Button.builder(
                Component.literal("Next Passage"),
                b -> {
                  if (!this.submitted) {
                    this.exam = ClientIelts.nextReadingExam();
                    this.selectedOptions.clear();
                    this.multiSelections.clear();
                    this.draftTexts.clear();
                    this.passageScroll = 0;
                    this.questionScroll = 0;
                    this.init();
                  }
                })
            .bounds(margin, btnY, 96, 20)
            .build();
    this.nextBtn.active = !this.submitted;
    this.addRenderableWidget(this.nextBtn);

    this.submitBtn =
        Button.builder(
                Component.literal(this.submitted ? "Close & Return" : "Submit Answers"),
                b -> {
                  if (this.submitted) {
                    this.onClose();
                  } else {
                    this.gradeAndSubmit();
                  }
                })
            .bounds(this.width - margin - 120, btnY, 120, 20)
            .build();
    this.addRenderableWidget(this.submitBtn);

    this.addRenderableWidget(
        Button.builder(
                Component.literal(this.mobEntityId >= 0 ? "Forfeit (-HP)" : "Cancel"),
                b -> this.onClose())
            .bounds(this.width - margin - 208, btnY, 82, 20)
            .build());
  }

  private String userAnswer(int qIdx) {
    IeltsOfflineBank.ExamQuestion q = this.exam.questions().get(qIdx);
    if ("text".equals(q.kind())) {
      EditBox b = this.textInputs.get(qIdx);
      return b != null ? b.getValue().strip() : this.draftTexts.getOrDefault(qIdx, "");
    }
    if ("multi".equals(q.kind())) {
      LinkedHashSet<String> picked = this.multiSelections.get(qIdx);
      if (picked == null || picked.isEmpty()) {
        return "";
      }
      List<String> ordered = new ArrayList<>();
      for (String opt : q.options()) {
        if (picked.contains(opt)) {
          ordered.add(opt);
        }
      }
      return String.join("\n", ordered);
    }
    return this.selectedOptions.getOrDefault(qIdx, "");
  }

  private void gradeAndSubmit() {
    this.submitted = true;
    int ok = 0;
    int marks = 0;
    List<IeltsOfflineBank.ExamQuestion> qs = this.exam.questions();
    for (int i = 0; i < qs.size(); i++) {
      EditBox b = this.textInputs.get(i);
      if (b != null) {
        b.setEditable(false);
      }
      IeltsOfflineBank.ExamQuestion q = qs.get(i);
      marks += q.marks();
      ok += IeltsGrader.scoreQuestion(q.kind(), this.userAnswer(i), q.answer(), q.marks());
    }
    this.correctCount = ok;
    this.totalMarks = marks;
    this.resultBand = IeltsGrader.scoreToBandScore(ok, Math.max(1, marks));
    if (this.submitBtn != null) {
      this.submitBtn.setMessage(Component.literal("Close & Return"));
    }
    if (this.nextBtn != null) {
      this.nextBtn.active = false;
    }

    String summary = this.exam.title() + " · " + ok + "/" + marks + " correct";
    this.resultSent = true;
    if (this.minecraft != null && this.minecraft.getConnection() != null) {
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId, this.mobEntityId, 1, this.resultBand, this.targetScore, false, summary));
    }
  }

  @Override
  public void onClose() {
    this.sendAbortOnce();
    super.onClose();
  }

  @Override
  public void removed() {
    this.sendAbortOnce();
    super.removed();
  }

  private void sendAbortOnce() {
    if (!IeltsStuckState.needsAbort(this.resultSent)) {
      return;
    }
    this.resultSent = true;
    if (this.minecraft != null && this.minecraft.getConnection() != null) {
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId, this.mobEntityId, 1, 0, this.targetScore, true, "cancelled"));
    }
  }

  @Override
  public boolean mouseScrolled(double mx, double my, double delta) {
    int step = delta > 0 ? -24 : 24;
    int midX = 14 + (this.width - 28) * 54 / 100;
    if (mx < midX) {
      this.passageScroll = Mth.clamp(this.passageScroll + step, 0, this.passageMaxScroll);
    } else {
      this.questionScroll = Mth.clamp(this.questionScroll + step, 0, this.questionMaxScroll);
    }
    return true;
  }

  @Override
  public boolean mouseClicked(double mx, double my, int btn) {
    if (!this.submitted && btn == 0) {
      int top = 34;
      int bot = this.height - 38;
      if (my >= top && my <= bot) {
        for (OptionRect r : this.optionHits) {
          if (mx >= r.x1 && mx <= r.x2 && my >= r.y1 && my <= r.y2) {
            IeltsOfflineBank.ExamQuestion q = this.exam.questions().get(r.qIdx);
            if ("multi".equals(q.kind())) {
              LinkedHashSet<String> picked =
                  this.multiSelections.computeIfAbsent(r.qIdx, ignored -> new LinkedHashSet<>());
              if (picked.contains(r.value)) {
                picked.remove(r.value);
              } else if (picked.size() < q.numbers().size()) {
                picked.add(r.value);
              }
            } else {
              this.selectedOptions.put(r.qIdx, r.value);
            }
            return true;
          }
        }
      }
    }
    return super.mouseClicked(mx, my, btn);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    int margin = 14;
    int top = 34;
    int bot = this.height - 38;
    int paneH = Math.max(80, bot - top);
    int totalW = this.width - margin * 2;
    int leftW = totalW * 54 / 100 - 4;
    int rightX = margin + leftW + 8;
    int rightW = totalW - leftW - 8;

    // Header
    long elapsed = Math.max(0L, (System.nanoTime() - this.openedAtNs) / 1_000_000_000L);
    String rightHdr =
        this.submitted
            ? "Score "
                + this.correctCount
                + "/"
                + (this.totalMarks > 0 ? this.totalMarks : this.exam.questions().size())
                + " · Band "
                + IeltsBank.formatBand(this.resultBand)
            : String.format("Scroll panels · %d:%02d", elapsed / 60, elapsed % 60);
    int rightCol =
        this.submitted
            ? (this.resultBand >= this.targetScore ? 0xFF55FF55 : 0xFFFF5555)
            : 0xFF9FB0D6;
    int rightHdrW = this.font.width(rightHdr);
    g.drawString(this.font, rightHdr, this.width - margin - rightHdrW, 11, rightCol, true);
    String hdr =
        "IELTS READING · vs "
            + this.mobName
            + " · Target Band "
            + IeltsBank.formatBand(this.targetScore);
    String hdrFit = this.fitText(hdr, Math.max(20, this.width - margin * 2 - rightHdrW - 6));
    g.drawString(this.font, hdrFit, margin, 11, 0xFFFFD24A, true);

    // Left panel: Passage
    g.fill(margin, top, margin + leftW, bot, 0xFF121723);
    g.fill(margin, top, margin + leftW, top + 1, 0xFF33415C);
    g.enableScissor(margin + 2, top + 2, margin + leftW - 2, bot - 2);
    int py = top + 8 - this.passageScroll;
    int pTextW = leftW - 18;
    for (FormattedCharSequence line :
        this.font.split(Component.literal(this.exam.title()), pTextW)) {
      g.drawString(this.font, line, margin + 8, py, 0xFF66E3FF, true);
      py += 11;
    }
    py += 6;
    for (String para : this.exam.paragraphs()) {
      for (FormattedCharSequence line : this.font.split(Component.literal(para), pTextW)) {
        if (py >= top - 14 && py <= bot + 4) {
          g.drawString(this.font, line, margin + 8, py, 0xFFE6EAFF, false);
        }
        py += 11;
      }
      py += 7;
    }
    int totalPassageH = py + this.passageScroll - top;
    this.passageMaxScroll = Math.max(0, totalPassageH - paneH + 16);
    g.disableScissor();

    // Right panel: Questions
    g.fill(rightX, top, rightX + rightW, bot, 0xFF141A29);
    g.fill(rightX, top, rightX + rightW, top + 1, 0xFF33415C);
    for (EditBox b : this.textInputs.values()) {
      b.visible = false;
    }
    this.optionHits.clear();

    g.enableScissor(rightX + 2, top + 2, rightX + rightW - 2, bot - 2);
    int qy = top + 8 - this.questionScroll;
    int qTextW = rightW - 18;

    if (this.submitted) {
      boolean pass = this.resultBand >= this.targetScore;
      g.fill(rightX + 6, qy - 2, rightX + rightW - 6, qy + 18, pass ? 0xFF163D22 : 0xFF42191E);
      g.drawString(
          this.font,
          "RESULT: Band "
              + IeltsBank.formatBand(this.resultBand)
              + (pass ? " — PASS!" : " — FAIL")
              + " ("
              + this.correctCount
              + "/"
              + (this.submitted ? this.totalMarks : this.exam.questions().size())
              + ")",
          rightX + 10,
          qy + 4,
          pass ? 0xFF66FF88 : 0xFFFF6666,
          true);
      qy += 24;
    }

    if (!this.exam.instructions().isBlank()) {
      qy =
          this.drawWrappedBlock(
              g, this.exam.instructions(), rightX + 8, qy, qTextW, 0xFFFFD24A, top, bot);
      qy += 6;
    }
    String lastGroupInstructions = null;

    List<IeltsOfflineBank.ExamQuestion> qs = this.exam.questions();
    for (int i = 0; i < qs.size(); i++) {
      IeltsOfflineBank.ExamQuestion q = qs.get(i);
      String groupInstructions = q.instructions() == null ? "" : q.instructions().strip();
      if (!groupInstructions.isEmpty() && !groupInstructions.equals(lastGroupInstructions)) {
        if (qy > top + 8) {
          qy += 4;
        }
        qy =
            this.drawWrappedBlock(
                g, groupInstructions, rightX + 8, qy, qTextW, 0xFFFFD24A, top, bot);
        qy += 4;
        lastGroupInstructions = groupInstructions;
      }
      String qHead = q.label() + ". " + q.prompt();
      for (FormattedCharSequence line : this.font.split(Component.literal(qHead), qTextW)) {
        if (qy >= top - 14 && qy <= bot + 4) {
          g.drawString(this.font, line, rightX + 8, qy, 0xFFFFFFFF, false);
        }
        qy += 11;
      }
      qy += 2;

      if ("text".equals(q.kind())) {
        EditBox box = this.textInputs.get(i);
        if (box != null) {
          box.setX(rightX + 10);
          box.setY(qy);
          box.setWidth(Math.min(180, qTextW - 12));
          box.visible = qy >= top + 2 && qy + 16 <= bot - 2;
        }
        qy += 20;
      } else {
        String chosen = this.selectedOptions.getOrDefault(i, "");
        LinkedHashSet<String> picked = this.multiSelections.get(i);
        boolean multi = "multi".equals(q.kind());
        for (String opt : q.options()) {
          boolean sel = multi ? (picked != null && picked.contains(opt)) : opt.equals(chosen);
          int boxBg = sel ? 0xFF2B4C7E : 0xFF1E2538;
          int boxFg = sel ? 0xFFFFE169 : 0xFFD6DCF0;
          String marker = multi ? (sel ? "[x] " : "[ ] ") : (sel ? "[●] " : "[ ] ");
          List<FormattedCharSequence> wrapped =
              this.font.split(Component.literal(marker + opt), qTextW - 14);
          int optH = Math.max(14, wrapped.size() * 10 + 4);
          if (qy >= top - optH && qy <= bot + 4) {
            g.fill(rightX + 10, qy, rightX + rightW - 10, qy + optH, boxBg);
            int oy = qy + 3;
            for (FormattedCharSequence wl : wrapped) {
              g.drawString(this.font, wl, rightX + 14, oy, boxFg, false);
              oy += 10;
            }
            int clipY1 = Math.max(top, qy);
            int clipY2 = Math.min(bot, qy + optH);
            if (clipY2 > clipY1) {
              this.optionHits.add(
                  new OptionRect(rightX + 10, clipY1, rightX + rightW - 10, clipY2, i, opt));
            }
          }
          qy += optH + 3;
        }
      }

      if (this.submitted) {
        int got = IeltsGrader.scoreQuestion(q.kind(), this.userAnswer(i), q.answer(), q.marks());
        boolean isOk = got >= q.marks();
        String keyLine =
            (isOk
                    ? "✓ Correct: "
                    : (got > 0 ? "Partial (" + got + "/" + q.marks() + "): " : "✗ Answer: "))
                + q.answer();
        for (FormattedCharSequence kl : this.font.split(Component.literal(keyLine), qTextW - 8)) {
          if (qy >= top - 14 && qy <= bot + 4) {
            g.drawString(this.font, kl, rightX + 10, qy, isOk ? 0xFF55FF55 : 0xFFFF6666, false);
          }
          qy += 10;
        }
        qy += 1;
        if (!q.evidence().isBlank()) {
          for (FormattedCharSequence el :
              this.font.split(Component.literal("Evidence: " + q.evidence()), qTextW - 8)) {
            g.drawString(this.font, el, rightX + 10, qy, 0xFF8BE9FD, false);
            qy += 10;
          }
        }
      }
      qy += 8;
    }
    int totalQH = qy + this.questionScroll - top;
    this.questionMaxScroll = Math.max(0, totalQH - paneH + 16);
    g.disableScissor();

    super.render(g, mouseX, mouseY, partialTick);
  }

  private record OptionRect(int x1, int y1, int x2, int y2, int qIdx, String value) {}

  private String fitText(String text, int maxWidth) {
    if (text == null || text.isEmpty() || maxWidth <= 0) {
      return "";
    }
    if (this.font.width(text) <= maxWidth) {
      return text;
    }
    String ellipsis = "…";
    int room = Math.max(0, maxWidth - this.font.width(ellipsis));
    return this.font.plainSubstrByWidth(text, room) + ellipsis;
  }

  private int drawWrappedBlock(
      GuiGraphics g, String text, int x, int y, int width, int color, int clipTop, int clipBottom) {
    if (text == null || text.isEmpty()) {
      return y;
    }
    for (String rawLine : text.split("\\r?\\n")) {
      String line = rawLine.strip();
      if (line.isEmpty()) {
        y += 4;
        continue;
      }
      for (FormattedCharSequence wrapped : this.font.split(Component.literal(line), width)) {
        if (y >= clipTop - 14 && y <= clipBottom + 4) {
          g.drawString(this.font, wrapped, x, y, color, false);
        }
        y += 10;
      }
    }
    return y;
  }
}
