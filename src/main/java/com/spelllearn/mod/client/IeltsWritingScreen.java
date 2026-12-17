package com.spelllearn.mod.client;

import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.IeltsGrader;
import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsMistakeTracker;
import com.spelllearn.mod.battle.IeltsOfflineBank;
import com.spelllearn.mod.battle.IeltsStuckState;
import com.spelllearn.mod.battle.IeltsTask1Chart;
import com.spelllearn.mod.battle.IeltsWritingPacing;
import com.spelllearn.mod.net.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public final class IeltsWritingScreen extends Screen {
  private final int examId;
  private final int mobEntityId;
  private final String mobName;
  private final int tier;
  private final int targetScore;
  private final String taskFilter;
  private IeltsOfflineBank.WritingExam prompt;
  private int promptIndex;
  private int promptScroll;
  private int promptMaxScroll;
  private int rightScroll;
  private int rightMaxScroll;
  private boolean sprintMode = true;
  private boolean awaitingVerdict;
  private boolean done;
  private boolean resultSent;
  private boolean recordedLocally;
  private boolean showAnnotatedDiff = true;
  private Net.IeltsWritingVerdict verdict;
  private IeltsMistakeTracker.Snapshot mistakeStats;
  private MultiLineEditBox editor;
  private Button submitBtn;
  private Button offlineBtn;
  private Button modeBtn;
  private Button nextBtn;
  private Button diffToggleBtn;
  private Button cancelBtn;
  private String savedDraft = "";
  private boolean chartZoomed;
  private int chartHitX;
  private int chartHitY;
  private int chartHitW;
  private int chartHitH;
  private final long openedAtNs = System.nanoTime();

  public IeltsWritingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      IeltsOfflineBank.WritingExam prompt,
      int promptIndex) {
    this(examId, mobEntityId, mobName, tier, targetScore, prompt, promptIndex, "");
  }

  public IeltsWritingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      IeltsOfflineBank.WritingExam prompt,
      int promptIndex,
      String taskFilter) {
    super(Component.literal("IELTS Writing Exam"));
    this.examId = examId;
    this.mobEntityId = mobEntityId;
    this.mobName = mobName;
    this.tier = tier;
    this.targetScore = targetScore;
    this.taskFilter = taskFilter == null ? "" : taskFilter;
    this.prompt = prompt;
    this.promptIndex = promptIndex;
    this.sprintMode = tier < 5;
  }

  public int examId() {
    return this.examId;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private boolean compact() {
    return this.width < 560 || this.height < 330;
  }

  private int margin() {
    return this.compact() ? 6 : 14;
  }

  private int panelGap() {
    return this.compact() ? 4 : 10;
  }

  private int panelTop() {
    return this.compact() ? 24 : 36;
  }

  private int controlY() {
    return this.height - 20 - (this.compact() ? 6 : 12);
  }

  private int panelHeight() {
    return Math.max(110, this.controlY() - 6 - this.panelTop());
  }

  private int leftPanelW() {
    int total = this.width - this.margin() * 2;
    int minLeft = this.compact() ? 180 : 210;
    return Math.min(total - 150, Math.max(minLeft, (int) (total * 0.44)));
  }

  private int rightPanelX() {
    return this.margin() + this.leftPanelW() + this.panelGap();
  }

  private int rightPanelW() {
    return this.width - this.margin() * 2 - this.leftPanelW() - this.panelGap();
  }

  private int controlPadding() {
    return this.compact() ? 6 : 12;
  }

  private int controlGap() {
    return this.compact() ? 3 : 6;
  }

  private String submitLabel() {
    if (this.done) {
      return "Finish Review & Resolve";
    }
    if (this.awaitingVerdict) {
      return "Grading...";
    }
    if (this.verdict != null && this.verdict.bandScore() < 0) {
      return "Retry AI";
    }
    return "Submit Essay";
  }

  private void layoutButtons() {
    int y = this.controlY();
    int gap = this.controlGap();
    int pad = this.controlPadding();
    int right = this.width - this.margin();
    if (this.submitBtn != null) {
      int w = Math.max(60, this.font.width(this.submitBtn.getMessage().getString()) + pad);
      this.submitBtn.setWidth(w);
      this.submitBtn.setX(right - w);
      this.submitBtn.setY(y);
      right -= w + gap;
    }
    if (this.diffToggleBtn != null && this.diffToggleBtn.visible) {
      int w = Math.max(48, this.font.width(this.diffToggleBtn.getMessage().getString()) + pad);
      this.diffToggleBtn.setWidth(w);
      this.diffToggleBtn.setX(right - w);
      this.diffToggleBtn.setY(y);
      right -= w + gap;
    }
    int x = this.margin();
    for (Button b : new Button[] {this.modeBtn, this.nextBtn, this.cancelBtn, this.offlineBtn}) {
      if (b == null || !b.visible) {
        continue;
      }
      int w = Math.max(44, this.font.width(b.getMessage().getString()) + pad);
      b.setWidth(w);
      b.setX(x);
      b.setY(y);
      x += w + gap;
    }
  }

  private void drawFitted(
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

  @Override
  protected void init() {
    if (this.editor != null) {
      this.savedDraft = this.editor.getValue();
    }
    this.clearWidgets();

    int margin = this.margin();
    int top = this.panelTop();
    int leftW = this.leftPanelW();
    int rightX = this.rightPanelX();
    int rightW = this.rightPanelW();
    int editorH = this.panelHeight();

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
    this.editor.visible = !(this.done && this.showAnnotatedDiff);
    this.addRenderableWidget(this.editor);
    if (!this.done) {
      this.setInitialFocus(this.editor);
    }

    boolean review = this.done && this.verdict != null && this.verdict.bandScore() >= 0;
    int btnY = this.controlY();
    this.modeBtn =
        Button.builder(
                Component.literal(this.modeLabel()),
                b -> {
                  if (!this.awaitingVerdict && !this.done) {
                    this.sprintMode = !this.sprintMode;
                    b.setMessage(Component.literal(this.modeLabel()));
                    this.layoutButtons();
                  }
                })
            .bounds(margin, btnY, 110, 20)
            .build();
    this.modeBtn.active = !this.done && !this.awaitingVerdict;
    this.modeBtn.visible = !review;
    this.addRenderableWidget(this.modeBtn);

    this.nextBtn =
        Button.builder(
                Component.literal("Next Prompt"),
                b -> {
                  if (!this.awaitingVerdict && !this.done) {
                    this.prompt = ClientIelts.nextWritingPrompt(this.taskFilter);
                    this.promptIndex++;
                    this.promptScroll = 0;
                    this.chartZoomed = false;
                    this.chartHitW = 0;
                    if (this.modeBtn != null) {
                      this.modeBtn.setMessage(Component.literal(this.modeLabel()));
                      this.layoutButtons();
                    }
                  }
                })
            .bounds(margin, btnY, 72, 20)
            .build();
    this.nextBtn.active = !this.done && !this.awaitingVerdict;
    this.nextBtn.visible = !review;
    this.addRenderableWidget(this.nextBtn);

    this.diffToggleBtn =
        Button.builder(
                Component.literal(this.diffBtnLabel()),
                b -> {
                  if (this.done) {
                    this.showAnnotatedDiff = !this.showAnnotatedDiff;
                    b.setMessage(Component.literal(this.diffBtnLabel()));
                    if (this.editor != null) {
                      this.editor.visible = !this.showAnnotatedDiff;
                    }
                    this.layoutButtons();
                  }
                })
            .bounds(margin, btnY, 60, 20)
            .build();
    this.diffToggleBtn.visible = review;
    this.addRenderableWidget(this.diffToggleBtn);

    this.submitBtn =
        Button.builder(
                Component.literal(this.submitLabel()),
                b -> {
                  if (this.done) {
                    this.onClose();
                  } else if (!this.awaitingVerdict) {
                    this.submitEssay();
                  }
                })
            .bounds(margin, btnY, 80, 20)
            .build();
    this.submitBtn.active = !this.awaitingVerdict;
    this.addRenderableWidget(this.submitBtn);

    this.offlineBtn =
        Button.builder(
                Component.literal("Grade Offline"),
                b -> {
                  if (!this.done && !this.awaitingVerdict) {
                    this.submitOffline();
                  }
                })
            .bounds(margin, btnY, 80, 20)
            .build();
    this.offlineBtn.visible = !this.done && this.verdict != null && this.verdict.bandScore() < 0;
    this.addRenderableWidget(this.offlineBtn);

    this.cancelBtn =
        Button.builder(
                Component.literal(this.mobEntityId >= 0 ? "Forfeit (-HP)" : "Cancel"),
                b -> this.onClose())
            .bounds(margin, btnY, 72, 20)
            .build();
    this.cancelBtn.visible = !review;
    this.addRenderableWidget(this.cancelBtn);
    this.layoutButtons();
  }

  private String diffBtnLabel() {
    return this.showAnnotatedDiff ? "View: Diff" : "View: Raw";
  }

  private boolean isTask1() {
    return this.prompt != null && "task1".equalsIgnoreCase(this.prompt.task().strip());
  }

  private IeltsWritingPacing.Rule pacingRule() {
    return IeltsWritingPacing.forExam(this.tier, this.isTask1(), this.sprintMode);
  }

  private int wordGoal() {
    return this.pacingRule().minWords();
  }

  private String modeLabel() {
    return this.pacingRule().modeLabel();
  }

  private void submitEssay() {
    String essay = this.editor.getValue().strip();
    int wc = IeltsGrader.countWords(essay);
    if (wc < this.pacingRule().submitMinWords()) {
      return;
    }
    this.savedDraft = essay;
    this.awaitingVerdict = true;
    this.submitBtn.active = false;
    this.submitBtn.setMessage(Component.literal("Grading..."));
    this.layoutButtons();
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
    String essay = this.editor != null ? this.editor.getValue().strip() : this.savedDraft;
    this.savedDraft = essay;
    int words = IeltsGrader.countWords(essay);
    List<String> warns = IeltsGrader.detectBig6Warnings(essay);
    int goal = this.wordGoal();
    int est = words >= goal ? 65 : (words >= Math.max(40, goal / 2) ? 60 : 50);
    if (warns.size() >= 3) {
      est = Math.max(40, est - 5);
    }
    int band = IeltsBank.roundToHalfBandScore(est);
    boolean passed = band >= this.targetScore;
    List<IeltsMistake> offlineMistakes =
        IeltsMistake.detectOfflineWritingMistakes(essay, this.isTask1());
    String pKey =
        this.minecraft != null && this.minecraft.player != null
            ? this.minecraft.player.getUUID().toString()
            : null;
    String pName =
        this.minecraft != null && this.minecraft.player != null
            ? this.minecraft.player.getName().getString()
            : "";
    this.recordedLocally = true;
    IeltsMistakeTracker.recordSession(
        pKey,
        pName,
        "writing",
        this.prompt.task() + " " + this.prompt.questionType(),
        band,
        offlineMistakes);
    String criteria = "Offline Estimate · " + words + " words · " + warns.size() + " Big-6 flags";
    String fix = warns.isEmpty() ? "Clean Big-6 check!" : warns.get(0);
    String ru = "Засчитано локально (оффлайн-проверка).";
    Net.IeltsWritingVerdict v =
        new Net.IeltsWritingVerdict(
            this.examId, band, this.targetScore, passed, criteria, fix, ru, offlineMistakes);
    this.applyVerdict(v);
  }

  public void applyVerdict(Net.IeltsWritingVerdict v) {
    this.awaitingVerdict = false;
    this.verdict = v;
    if (v.bandScore() < 0) {
      this.done = false;
      if (this.editor != null) {
        this.editor.visible = true;
      }
      if (this.submitBtn != null) {
        this.submitBtn.active = true;
        this.submitBtn.setMessage(Component.literal("Retry AI"));
      }
      if (this.offlineBtn != null) {
        this.offlineBtn.visible = true;
        this.offlineBtn.active = true;
      }
      if (this.modeBtn != null) {
        this.modeBtn.visible = true;
        this.modeBtn.active = true;
      }
      if (this.nextBtn != null) {
        this.nextBtn.visible = true;
        this.nextBtn.active = true;
      }
      if (this.cancelBtn != null) {
        this.cancelBtn.visible = true;
      }
      if (this.diffToggleBtn != null) {
        this.diffToggleBtn.visible = false;
      }
      this.layoutButtons();
      return;
    }
    this.done = true;
    this.chartZoomed = false;
    this.chartHitW = 0;
    this.showAnnotatedDiff = true;
    this.promptScroll = 0;
    this.rightScroll = 0;
    String pKey =
        this.minecraft != null && this.minecraft.player != null
            ? this.minecraft.player.getUUID().toString()
            : null;
    if (!this.recordedLocally
        && this.minecraft != null
        && this.minecraft.getSingleplayerServer() == null
        && pKey != null) {
      this.recordedLocally = true;
      String pName =
          this.minecraft.player != null ? this.minecraft.player.getName().getString() : "";
      IeltsMistakeTracker.recordSession(
          pKey,
          pName,
          "writing",
          this.prompt.task() + " " + this.prompt.questionType(),
          v.bandScore(),
          v.mistakes() == null ? List.of() : v.mistakes());
    }
    this.mistakeStats = IeltsMistakeTracker.reloadAndSnapshot(pKey);
    if (this.editor != null) {
      this.savedDraft = this.editor.getValue();
      this.editor.visible = false;
    }
    if (this.submitBtn != null) {
      this.submitBtn.active = true;
      this.submitBtn.setMessage(Component.literal("Finish Review & Resolve"));
    }
    if (this.offlineBtn != null) {
      this.offlineBtn.visible = false;
    }
    if (this.modeBtn != null) {
      this.modeBtn.active = false;
      this.modeBtn.visible = false;
    }
    if (this.nextBtn != null) {
      this.nextBtn.active = false;
      this.nextBtn.visible = false;
    }
    if (this.cancelBtn != null) {
      this.cancelBtn.visible = false;
    }
    if (this.diffToggleBtn != null) {
      this.diffToggleBtn.visible = true;
      this.diffToggleBtn.active = true;
      this.diffToggleBtn.setMessage(Component.literal(this.diffBtnLabel()));
    }
    this.layoutButtons();
  }

  private void sendFinalResolutionOnce() {
    if (this.done && !this.resultSent && this.verdict != null && this.verdict.bandScore() >= 0) {
      this.resultSent = true;
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId,
              this.mobEntityId,
              3,
              this.verdict.bandScore(),
              this.verdict.targetScore(),
              false,
              this.verdict.criteriaLine()));
    }
  }

  @Override
  public void onClose() {
    if (this.done) {
      this.sendFinalResolutionOnce();
    }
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
              this.examId, this.mobEntityId, 3, 0, this.targetScore, true, "cancelled"));
    }
  }

  @Override
  public boolean mouseScrolled(double mx, double my, double delta) {
    if (this.chartZoomed) {
      return true;
    }
    int margin = this.margin();
    int leftW = this.leftPanelW();
    if (mx >= margin && mx <= margin + leftW) {
      int step = delta > 0 ? -10 : 10;
      this.promptScroll = Mth.clamp(this.promptScroll + step, 0, this.promptMaxScroll);
      return true;
    }
    if (this.done && this.showAnnotatedDiff && mx > margin + leftW) {
      int step = delta > 0 ? -11 : 11;
      this.rightScroll = Mth.clamp(this.rightScroll + step, 0, this.rightMaxScroll);
      return true;
    }
    return super.mouseScrolled(mx, my, delta);
  }

  @Override
  public boolean mouseClicked(double mx, double my, int button) {
    if (this.chartZoomed) {
      this.chartZoomed = false;
      return true;
    }
    if (!this.done
        && button == 0
        && this.chartHitW > 0
        && mx >= this.chartHitX
        && mx <= this.chartHitX + this.chartHitW
        && my >= this.chartHitY
        && my <= this.chartHitY + this.chartHitH) {
      this.chartZoomed = true;
      return true;
    }
    return super.mouseClicked(mx, my, button);
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (this.chartZoomed && key == 256) {
      this.chartZoomed = false;
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    int margin = this.margin();
    int top = this.panelTop();
    int leftW = this.leftPanelW();
    int leftH = this.panelHeight();
    int rightX = this.rightPanelX();
    int rightW = this.rightPanelW();
    int headerY = this.compact() ? 5 : 10;

    // Header
    long elapsed = Math.max(0L, (System.nanoTime() - this.openedAtNs) / 1_000_000_000L);
    String title =
        (this.done ? "IELTS WRITING REVIEW · vs " : "IELTS WRITING · vs ")
            + this.mobName
            + " · Target Band "
            + IeltsBank.formatBand(this.targetScore);
    String timeStr = String.format(Locale.ROOT, "%d:%02d", elapsed / 60, elapsed % 60);
    int timeW = this.font.width(timeStr);
    this.drawFitted(
        g, title, margin, headerY, this.width - margin * 2 - timeW - 8, 0xFFFFD24A, true);
    g.drawString(this.font, timeStr, this.width - margin - timeW, headerY, 0xFF9FB0D6, false);

    // Left panel background + fixed footer
    g.fill(margin, top, margin + leftW, top + leftH, 0xFF131826);
    g.fill(margin, top, margin + leftW, top + 1, 0xFF33415C);
    int footerH = this.compact() ? 34 : 38;
    int scrollBot = top + leftH - footerH;
    int scrollPaneH = Math.max(40, scrollBot - (top + 4));

    g.enableScissor(margin + 2, top + 2, margin + leftW - 2, scrollBot - 2);
    int y = top + 6 - this.promptScroll;
    int textW = leftW - 16;

    if (this.done && this.verdict != null && this.verdict.bandScore() >= 0) {
      this.chartHitW = 0;
      y = this.renderReviewLeftPanel(g, margin + 8, y, top, scrollBot, textW);
    } else {
      y =
          this.renderPromptLeftPanel(
              g,
              margin + 8,
              y,
              top,
              scrollBot,
              textW,
              this.chartZoomed ? -1 : mouseX,
              this.chartZoomed ? -1 : mouseY);
    }

    int totalPromptH = y + this.promptScroll - top;
    this.promptMaxScroll = Math.max(0, totalPromptH - scrollPaneH + 8);
    g.disableScissor();

    if (this.promptMaxScroll > 0) {
      int trackX = margin + leftW - 4;
      int trackTop = top + 4;
      int trackH = Math.max(10, scrollBot - top - 8);
      g.fill(trackX, trackTop, trackX + 2, trackTop + trackH, 0x5533415C);
      int thumbH = Math.max(10, Math.min(trackH, trackH * scrollPaneH / Math.max(1, totalPromptH)));
      int thumbY =
          trackTop
              + Mth.clamp(
                  (trackH - thumbH) * this.promptScroll / Math.max(1, this.promptMaxScroll),
                  0,
                  Math.max(0, trackH - thumbH));
      g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xFF66E3FF);
    }

    // Fixed footer inside left panel: Big-6 live check + Word count
    g.fill(margin, scrollBot, margin + leftW, top + leftH, 0xFF101420);
    g.fill(margin, scrollBot, margin + leftW, scrollBot + 1, 0xFF2B3750);
    String draft = this.editor != null ? this.editor.getValue() : this.savedDraft;
    int wc = IeltsGrader.countWords(draft);
    int goal = this.wordGoal();
    int wcCol = wc >= goal ? 0xFF55FF55 : 0xFFFFCC44;
    int footerMsgY = scrollBot + (this.compact() ? 4 : 5);
    int footerWordsY = scrollBot + (this.compact() ? 19 : 21);
    if (this.done && this.verdict != null) {
      int errCount = this.verdict.mistakes() == null ? 0 : this.verdict.mistakes().size();
      this.drawFitted(
          g,
          "Errors: " + errCount + " · Finish Review to resolve",
          margin + 8,
          footerMsgY,
          textW,
          0xFF66E3FF,
          false);
    } else {
      List<String> warns = IeltsGrader.detectBig6Warnings(draft);
      if (!warns.isEmpty()) {
        for (FormattedCharSequence line :
            this.font.split(Component.literal("Big-6: " + warns.get(0)), textW)) {
          g.drawString(this.font, line, margin + 8, footerMsgY, 0xFFFF8866, false);
          break;
        }
      } else if (this.chartHitW > 0) {
        this.drawFitted(g, "Click chart to zoom", margin + 8, footerMsgY, textW, 0xFF7D8BA8, false);
      } else if (this.promptMaxScroll > 0) {
        this.drawFitted(
            g,
            "Scroll left panel for full prompt/verdict",
            margin + 8,
            footerMsgY,
            textW,
            0xFF7D8BA8,
            false);
      }
    }
    g.drawString(
        this.font, "Words: " + wc + " / " + goal + "+", margin + 8, footerWordsY, wcCol, false);

    // Right Panel: Annotated Essay View when Review Active & Diff enabled
    if (this.done && this.showAnnotatedDiff) {
      this.renderAnnotatedEssayPanel(g, rightX, top, rightW, leftH);
    }

    super.render(g, this.chartZoomed ? -1 : mouseX, this.chartZoomed ? -1 : mouseY, partialTick);

    if (this.chartZoomed && !this.done && this.prompt != null) {
      Task1ChartImages.Loaded zoomImage = Task1ChartImages.get(this.prompt);
      if (zoomImage != null && zoomImage.available()) {
        int maxW = Math.max(80, this.width - 28);
        int maxH = Math.max(80, this.height - 28);
        float scale = Math.min(maxW / (float) zoomImage.width(), maxH / (float) zoomImage.height());
        int zw = Math.max(1, Math.round(zoomImage.width() * scale));
        int zh = Math.max(1, Math.round(zoomImage.height() * scale));
        int zx = (this.width - zw) / 2;
        int zy = (this.height - zh) / 2;
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 260.0F);
        g.fill(0, 0, this.width, this.height, 0xCC060912);
        g.fill(zx - 3, zy - 3, zx + zw + 3, zy + zh + 3, 0xFFF5F6FA);
        g.fill(zx - 1, zy - 1, zx + zw + 1, zy + zh + 1, 0xFF345078);
        g.blit(
            zoomImage.texture(),
            zx,
            zy,
            zw,
            zh,
            0.0F,
            0.0F,
            zoomImage.width(),
            zoomImage.height(),
            zoomImage.width(),
            zoomImage.height());
        g.pose().popPose();
      }
    }
  }

  private int renderPromptLeftPanel(
      GuiGraphics g, int x, int y, int top, int scrollBot, int textW, int mouseX, int mouseY) {
    String topicHdr =
        this.prompt.task().toUpperCase(Locale.ROOT)
            + " · "
            + this.prompt.questionType()
            + " · "
            + this.prompt.topic();
    for (FormattedCharSequence line : this.font.split(Component.literal(topicHdr), textW)) {
      if (y >= top - 12 && y <= scrollBot + 4) {
        g.drawString(this.font, line, x, y, 0xFF66E3FF, false);
      }
      y += 10;
    }
    IeltsWritingPacing.Rule rule = this.pacingRule();
    for (FormattedCharSequence line :
        this.font.split(Component.literal("Goal: " + rule.instruction()), textW)) {
      if (y >= top - 12 && y <= scrollBot + 4) {
        g.drawString(this.font, line, x, y, 0xFFFFD86B, false);
      }
      y += 10;
    }
    y += 4;

    Task1ChartImages.Loaded chartImage = Task1ChartImages.get(this.prompt);
    if (chartImage != null && chartImage.available()) {
      String questionOnly = IeltsTask1Chart.stripDataBlock(this.prompt.prompt());
      for (FormattedCharSequence line : this.font.split(Component.literal(questionOnly), textW)) {
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, line, x, y, 0xFFFFFFFF, false);
        }
        y += 10;
      }
      y += 6;
      int ch =
          Math.max(
              40, (int) Math.round(textW * (chartImage.height() / (double) chartImage.width())));
      int visTop = Math.max(top, y);
      int visBot = Math.min(scrollBot, y + ch);
      if (visBot > visTop) {
        this.chartHitX = x;
        this.chartHitY = visTop;
        this.chartHitW = textW;
        this.chartHitH = visBot - visTop;
      } else {
        this.chartHitW = 0;
      }
      if (y + ch >= top && y <= scrollBot) {
        g.fill(x - 1, y - 1, x + textW + 1, y + ch + 1, 0xFF345078);
        g.fill(x, y, x + textW, y + ch, 0xFFF5F6FA);
        g.blit(
            chartImage.texture(),
            x,
            y,
            textW,
            ch,
            0.0F,
            0.0F,
            chartImage.width(),
            chartImage.height(),
            chartImage.width(),
            chartImage.height());
      }
      y += ch + 6;
    } else {
      this.chartHitW = 0;
      String[] rawLines = this.prompt.prompt().split("\\r?\\n");
      boolean inData = false;
      for (String rawLine : rawLines) {
        if (rawLine.isBlank()) {
          y += 5;
          continue;
        }
        if (rawLine.startsWith("DATA")) {
          inData = true;
        }
        int col = inData ? 0xFFAAE8FF : 0xFFFFFFFF;
        for (FormattedCharSequence line : this.font.split(Component.literal(rawLine), textW)) {
          if (y >= top - 12 && y <= scrollBot + 4) {
            g.drawString(this.font, line, x, y, col, false);
          }
          y += 10;
        }
      }
    }
    y += 6;

    if (!this.prompt.tip().isBlank()) {
      for (FormattedCharSequence line :
          this.font.split(Component.literal("Tip: " + this.prompt.tip()), textW)) {
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, line, x, y, 0xFFB0B8CE, false);
        }
        y += 10;
      }
      y += 6;
    }

    if (this.verdict != null && this.verdict.bandScore() < 0) {
      if (y >= top - 12 && y <= scrollBot + 4) {
        g.drawString(this.font, "AI TIMEOUT — SAVED", x, y, 0xFFFFCC44, true);
      }
      y += 13;
      for (FormattedCharSequence line :
          this.font.split(Component.literal(this.verdict.ruTip()), textW)) {
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, line, x, y, 0xFFE6EAFF, false);
        }
        y += 10;
      }
    }
    return y;
  }

  private int renderReviewLeftPanel(
      GuiGraphics g, int x, int y, int top, int scrollBot, int textW) {
    String resStr =
        "BAND "
            + IeltsBank.formatBand(this.verdict.bandScore())
            + " / "
            + IeltsBank.formatBand(this.verdict.targetScore())
            + (this.verdict.passed() ? " · PASS!" : " · FAIL");
    int vCol = this.verdict.passed() ? 0xFF55FF55 : 0xFFFF6666;
    for (FormattedCharSequence line : this.font.split(Component.literal(resStr), textW)) {
      if (y >= top - 12 && y <= scrollBot + 4) {
        g.drawString(this.font, line, x, y, vCol, true);
      }
      y += 10;
    }
    y += 3;

    List<String> summaryLines = new ArrayList<>();
    summaryLines.add(this.verdict.criteriaLine());
    if (!this.verdict.fixLine().isBlank()) {
      summaryLines.add("Band 7 Upgrade: " + this.verdict.fixLine());
    }
    if (!this.verdict.ruTip().isBlank()) {
      summaryLines.add("RU: " + this.verdict.ruTip());
    }
    for (String sl : summaryLines) {
      for (FormattedCharSequence line : this.font.split(Component.literal(sl), textW)) {
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, line, x, y, 0xFFE6EAFF, false);
        }
        y += 10;
      }
    }
    y += 6;

    List<IeltsMistake> ms = this.verdict.mistakes() == null ? List.of() : this.verdict.mistakes();
    for (FormattedCharSequence line :
        this.font.split(Component.literal("MISTAKES & HOW TO FIX (" + ms.size() + "):"), textW)) {
      if (y >= top - 12 && y <= scrollBot + 4) {
        g.drawString(this.font, line, x, y, 0xFF66E3FF, true);
      }
      y += 10;
    }
    y += 2;

    if (ms.isEmpty()) {
      for (FormattedCharSequence line :
          this.font.split(Component.literal("Clean run — 0 concrete errors flagged!"), textW)) {
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, line, x, y, 0xFF66FF88, false);
        }
        y += 10;
      }
      y += 3;
    } else {
      for (int i = 0; i < ms.size(); i++) {
        IeltsMistake m = ms.get(i);
        String head = "#" + (i + 1) + " · " + IeltsMistake.labelRu(m.category());
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, head, x, y, 0xFFFFD24A, false);
        }
        y += 10;
        if (!m.quote().isBlank()) {
          for (FormattedCharSequence line :
              this.font.split(Component.literal("  - \"" + m.quote() + "\""), textW)) {
            if (y >= top - 12 && y <= scrollBot + 4) {
              g.drawString(this.font, line, x, y, 0xFFFF7777, false);
            }
            y += 10;
          }
        }
        if (!m.fix().isBlank()) {
          for (FormattedCharSequence line :
              this.font.split(Component.literal("  + \"" + m.fix() + "\""), textW)) {
            if (y >= top - 12 && y <= scrollBot + 4) {
              g.drawString(this.font, line, x, y, 0xFF66FF88, false);
            }
            y += 10;
          }
        }
        if (!m.reasonRu().isBlank()) {
          for (FormattedCharSequence line :
              this.font.split(Component.literal("    " + m.reasonRu()), textW)) {
            if (y >= top - 12 && y <= scrollBot + 4) {
              g.drawString(this.font, line, x, y, 0xFF9FB0D6, false);
            }
            y += 10;
          }
        }
        y += 4;
      }
    }

    if (this.mistakeStats != null && !this.mistakeStats.topCategories().isEmpty()) {
      y += 4;
      String hdr =
          "SYSTEMATIC STATS ("
              + this.mistakeStats.totalSessions()
              + " sessions · "
              + this.mistakeStats.totalMistakes()
              + " total):";
      for (FormattedCharSequence line : this.font.split(Component.literal(hdr), textW)) {
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, line, x, y, 0xFFFFD24A, true);
        }
        y += 10;
      }
      y += 2;
      int shown = Math.min(5, this.mistakeStats.topCategories().size());
      for (int i = 0; i < shown; i++) {
        IeltsMistakeTracker.CategoryStat cs = this.mistakeStats.topCategories().get(i);
        String line =
            "  • "
                + IeltsMistake.labelRu(cs.category())
                + ": "
                + cs.totalCount()
                + " (W:"
                + cs.writingCount()
                + " S:"
                + cs.speakingCount()
                + ")";
        int col = cs.cleanStreak() >= 3 ? 0xFF66FF88 : 0xFFE6EAFF;
        for (FormattedCharSequence wrapped : this.font.split(Component.literal(line), textW)) {
          if (y >= top - 12 && y <= scrollBot + 4) {
            g.drawString(this.font, wrapped, x, y, col, false);
          }
          y += 10;
        }
      }
      if (!this.mistakeStats.recommendedDrills().isEmpty()) {
        y += 3;
        for (FormattedCharSequence line :
            this.font.split(
                Component.literal("Next Drill: " + this.mistakeStats.recommendedDrills().get(0)),
                textW)) {
          if (y >= top - 12 && y <= scrollBot + 4) {
            g.drawString(this.font, line, x, y, 0xFF66E3FF, false);
          }
          y += 10;
        }
      }
    }
    return y;
  }

  private void renderAnnotatedEssayPanel(GuiGraphics g, int x, int top, int width, int height) {
    g.fill(x, top, x + width, top + height, 0xFF121723);
    g.fill(x, top, x + width, top + 1, 0xFF33415C);
    int bot = top + height;
    int paneH = Math.max(40, height - 8);
    g.enableScissor(x + 2, top + 2, x + width - 2, bot - 2);

    int y = top + 6 - this.rightScroll;
    int textW = width - 18;
    for (FormattedCharSequence line :
        this.font.split(
            Component.literal("ANNOTATED ESSAY (RED = mistake · GREEN = [-> fix]):"), textW)) {
      if (y >= top - 11 && y <= bot + 4) {
        g.drawString(this.font, line, x + 8, y, 0xFF66E3FF, true);
      }
      y += 11;
    }
    y += 3;

    List<IeltsMistake> ms =
        this.verdict != null && this.verdict.mistakes() != null
            ? this.verdict.mistakes()
            : List.of();
    String essay = this.savedDraft == null ? "" : this.savedDraft;
    for (String para : essay.split("\\r?\\n")) {
      if (para.isBlank()) {
        y += 6;
        continue;
      }
      Component annotated = buildAnnotatedParagraph(para, ms);
      for (FormattedCharSequence line : this.font.split(annotated, textW)) {
        if (y >= top - 12 && y <= bot + 4) {
          g.drawString(this.font, line, x + 8, y, 0xFFE6EAFF, false);
        }
        y += 11;
      }
      y += 5;
    }

    int totalH = y + this.rightScroll - top;
    this.rightMaxScroll = Math.max(0, totalH - paneH + 12);
    g.disableScissor();
    if (this.rightMaxScroll > 0) {
      int trackX = x + width - 4;
      int trackTop = top + 4;
      int trackH = Math.max(10, height - 8);
      g.fill(trackX, trackTop, trackX + 2, trackTop + trackH, 0x5533415C);
      int thumbH = Math.max(10, Math.min(trackH, trackH * paneH / Math.max(1, totalH)));
      int thumbY =
          trackTop
              + Mth.clamp(
                  (trackH - thumbH) * this.rightScroll / Math.max(1, this.rightMaxScroll),
                  0,
                  Math.max(0, trackH - thumbH));
      g.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, 0xFF66E3FF);
    }
  }

  private static Component buildAnnotatedParagraph(String para, List<IeltsMistake> mistakes) {
    if (mistakes == null || mistakes.isEmpty()) {
      return Component.literal(para);
    }
    String lowPara = para.toLowerCase(Locale.ROOT);
    record MatchSpan(int start, int end, IeltsMistake mistake) {}
    List<MatchSpan> spans = new ArrayList<>();
    for (IeltsMistake m : mistakes) {
      if (m.quote() == null || m.quote().isBlank()) {
        continue;
      }
      String qLow = m.quote().strip().toLowerCase(Locale.ROOT);
      int from = 0;
      while (from < lowPara.length()) {
        int hit = lowPara.indexOf(qLow, from);
        if (hit < 0) {
          break;
        }
        int hitEnd = hit + qLow.length();
        boolean overlaps = false;
        for (MatchSpan s : spans) {
          if (hit < s.end() && hitEnd > s.start()) {
            overlaps = true;
            break;
          }
        }
        if (!overlaps) {
          spans.add(new MatchSpan(hit, hitEnd, m));
          break;
        }
        from = hitEnd;
      }
    }
    if (spans.isEmpty()) {
      return Component.literal(para);
    }
    spans.sort((a, b) -> Integer.compare(a.start(), b.start()));
    MutableComponent out = Component.empty();
    int cursor = 0;
    for (MatchSpan s : spans) {
      if (s.start() > cursor) {
        out.append(Component.literal(para.substring(cursor, s.start())));
      }
      out.append(
          Component.literal(para.substring(s.start(), s.end()))
              .withStyle(Style.EMPTY.withColor(ChatFormatting.RED).withUnderlined(true)));
      if (!s.mistake().fix().isBlank()) {
        out.append(
            Component.literal(" [-> " + s.mistake().fix() + "]")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN)));
      }
      cursor = s.end();
    }
    if (cursor < para.length()) {
      out.append(Component.literal(para.substring(cursor)));
    }
    return out;
  }
}
