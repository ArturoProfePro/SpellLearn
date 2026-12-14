package com.freestyle.mod.client;

import com.freestyle.mod.battle.IeltsBank;
import com.freestyle.mod.battle.IeltsGrader;
import com.freestyle.mod.battle.IeltsMistake;
import com.freestyle.mod.battle.IeltsMistakeTracker;
import com.freestyle.mod.battle.IeltsOfflineBank;
import com.freestyle.mod.battle.IeltsStuckState;
import com.freestyle.mod.battle.IeltsTask1Chart;
import com.freestyle.mod.battle.IeltsWritingPacing;
import com.freestyle.mod.net.Net;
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

  @Override
  protected void init() {
    if (this.editor != null) {
      this.savedDraft = this.editor.getValue();
    }
    this.clearWidgets();

    int margin = 14;
    int top = 36;
    int totalW = this.width - margin * 2;
    int leftW = Math.max(210, (int) (totalW * 0.44));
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
    this.editor.visible = !(this.done && this.showAnnotatedDiff);
    this.addRenderableWidget(this.editor);
    if (!this.done) {
      this.setInitialFocus(this.editor);
    }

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
            .bounds(margin, btnY, 126, 20)
            .build();
    this.modeBtn.active = !this.done;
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
                    }
                  }
                })
            .bounds(margin + 132, btnY, 84, 20)
            .build();
    this.nextBtn.active = !this.done;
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
                  }
                })
            .bounds(margin + 222, btnY, 88, 20)
            .build();
    this.diffToggleBtn.visible = this.done;
    this.addRenderableWidget(this.diffToggleBtn);

    this.submitBtn =
        Button.builder(
                Component.literal(this.done ? "Finish Review & Resolve" : "Submit Essay"),
                b -> {
                  if (this.done) {
                    this.onClose();
                  } else if (!this.awaitingVerdict) {
                    this.submitEssay();
                  }
                })
            .bounds(this.width - margin - 148, btnY, 148, 20)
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
            .bounds(this.width - margin - 242, btnY, 88, 20)
            .build();
    this.offlineBtn.visible = !this.done && this.verdict != null && this.verdict.bandScore() < 0;
    this.addRenderableWidget(this.offlineBtn);

    Button cancelBtn =
        Button.builder(
                Component.literal(this.mobEntityId >= 0 ? "Forfeit (-HP)" : "Cancel"),
                b -> this.onClose())
            .bounds(this.width - margin - 324, btnY, 76, 20)
            .build();
    cancelBtn.visible = !this.done;
    this.addRenderableWidget(cancelBtn);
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
    }
    if (this.nextBtn != null) {
      this.nextBtn.active = false;
    }
    if (this.diffToggleBtn != null) {
      this.diffToggleBtn.visible = true;
      this.diffToggleBtn.setMessage(Component.literal(this.diffBtnLabel()));
    }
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
    int margin = 14;
    int totalW = this.width - margin * 2;
    int leftW = Math.max(210, (int) (totalW * 0.44));
    int step = delta > 0 ? -18 : 18;
    if (mx >= margin && mx <= margin + leftW) {
      this.promptScroll = Mth.clamp(this.promptScroll + step, 0, this.promptMaxScroll);
      return true;
    }
    if (this.done && this.showAnnotatedDiff && mx > margin + leftW) {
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
    int margin = 14;
    int top = 36;
    int totalW = this.width - margin * 2;
    int leftW = Math.max(210, (int) (totalW * 0.44));
    int leftH = Math.max(110, this.height - top - 52);
    int rightX = margin + leftW + 10;
    int rightW = totalW - leftW - 10;

    // Header
    long elapsed = Math.max(0L, (System.nanoTime() - this.openedAtNs) / 1_000_000_000L);
    String title =
        (this.done ? "IELTS WRITING REVIEW · vs " : "IELTS WRITING · vs ")
            + this.mobName
            + " · Target Band "
            + IeltsBank.formatBand(this.targetScore);
    g.drawString(this.font, title, margin, 12, 0xFFFFD24A, true);
    String timeStr = String.format(Locale.ROOT, "%d:%02d", elapsed / 60, elapsed % 60);
    g.drawString(
        this.font, timeStr, this.width - margin - this.font.width(timeStr), 12, 0xFF9FB0D6, false);

    // Left panel background + fixed footer
    g.fill(margin, top, margin + leftW, top + leftH, 0xFF131826);
    g.fill(margin, top, margin + leftW, top + 1, 0xFF33415C);
    int footerH = 38;
    int scrollBot = top + leftH - footerH;
    int scrollPaneH = Math.max(40, scrollBot - (top + 4));

    g.enableScissor(margin + 2, top + 2, margin + leftW - 2, scrollBot - 2);
    int y = top + 8 - this.promptScroll;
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
    this.promptMaxScroll = Math.max(0, totalPromptH - scrollPaneH + 10);
    g.disableScissor();

    // Fixed footer inside left panel: Big-6 live check + Word count
    g.fill(margin, scrollBot, margin + leftW, top + leftH, 0xFF101420);
    g.fill(margin, scrollBot, margin + leftW, scrollBot + 1, 0xFF2B3750);
    String draft = this.editor != null ? this.editor.getValue() : this.savedDraft;
    int wc = IeltsGrader.countWords(draft);
    int goal = this.wordGoal();
    int wcCol = wc >= goal ? 0xFF55FF55 : 0xFFFFCC44;
    if (this.done && this.verdict != null) {
      int errCount = this.verdict.mistakes() == null ? 0 : this.verdict.mistakes().size();
      g.drawString(
          this.font,
          "Errors flagged: " + errCount + " · Click Finish Review to resolve exam",
          margin + 8,
          scrollBot + 5,
          0xFF66E3FF,
          false);
    } else {
      List<String> warns = IeltsGrader.detectBig6Warnings(draft);
      if (!warns.isEmpty()) {
        for (FormattedCharSequence line :
            this.font.split(Component.literal("Big-6: " + warns.get(0)), textW)) {
          g.drawString(this.font, line, margin + 8, scrollBot + 5, 0xFFFF8866, false);
          break;
        }
      } else if (this.chartHitW > 0) {
        g.drawString(
            this.font,
            "Hover chart for values · Click chart to zoom",
            margin + 8,
            scrollBot + 5,
            0xFF7D8BA8,
            false);
      } else if (this.promptMaxScroll > 0) {
        g.drawString(
            this.font,
            "Scroll left panel for full prompt/verdict",
            margin + 8,
            scrollBot + 5,
            0xFF7D8BA8,
            false);
      }
    }
    g.drawString(
        this.font, "Words: " + wc + " / " + goal + "+", margin + 8, scrollBot + 21, wcCol, false);

    // Right Panel: Annotated Essay View when Review Active & Diff enabled
    if (this.done && this.showAnnotatedDiff) {
      this.renderAnnotatedEssayPanel(g, rightX, top, rightW, leftH);
    }

    super.render(g, this.chartZoomed ? -1 : mouseX, this.chartZoomed ? -1 : mouseY, partialTick);

    if (this.chartZoomed && !this.done && this.prompt != null) {
      IeltsTask1Chart.Spec zoomSpec = IeltsTask1Chart.forPrompt(this.prompt.id());
      if (zoomSpec != null) {
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 260.0F);
        g.fill(0, 0, this.width, this.height, 0xCC060912);
        int zw = Math.min(this.width - 28, 680);
        int zh =
            Math.min(
                this.height - 28,
                Math.max(220, IeltsChartRenderer.measureHeight(zoomSpec, zw, true)));
        int zx = (this.width - zw) / 2;
        int zy = (this.height - zh) / 2;
        IeltsChartRenderer.render(g, this.font, zoomSpec, zx, zy, zw, zh, mouseX, mouseY, true);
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

    IeltsTask1Chart.Spec chartSpec = IeltsTask1Chart.forPrompt(this.prompt.id());
    if (chartSpec != null) {
      String questionOnly = IeltsTask1Chart.stripDataBlock(this.prompt.prompt());
      for (FormattedCharSequence line : this.font.split(Component.literal(questionOnly), textW)) {
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(this.font, line, x, y, 0xFFFFFFFF, false);
        }
        y += 10;
      }
      y += 6;
      int ch = IeltsChartRenderer.measureHeight(chartSpec, textW, false);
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
        IeltsChartRenderer.render(g, this.font, chartSpec, x, y, textW, ch, mouseX, mouseY, false);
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
    if (y >= top - 12 && y <= scrollBot + 4) {
      g.drawString(this.font, resStr, x, y, vCol, true);
    }
    y += 13;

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
    if (y >= top - 12 && y <= scrollBot + 4) {
      g.drawString(this.font, "MISTAKES & HOW TO FIX (" + ms.size() + "):", x, y, 0xFF66E3FF, true);
    }
    y += 12;

    if (ms.isEmpty()) {
      if (y >= top - 12 && y <= scrollBot + 4) {
        g.drawString(this.font, "Clean run — 0 concrete errors flagged!", x, y, 0xFF66FF88, false);
      }
      y += 13;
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
      if (y >= top - 12 && y <= scrollBot + 4) {
        g.drawString(this.font, hdr, x, y, 0xFFFFD24A, true);
      }
      y += 12;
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
        if (y >= top - 12 && y <= scrollBot + 4) {
          g.drawString(
              this.font, line, x, y, cs.cleanStreak() >= 3 ? 0xFF66FF88 : 0xFFE6EAFF, false);
        }
        y += 10;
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

    int y = top + 8 - this.rightScroll;
    int textW = width - 18;
    g.drawString(
        this.font,
        "ANNOTATED ESSAY (RED = mistake · GREEN = [-> fix]):",
        x + 8,
        y,
        0xFF66E3FF,
        true);
    y += 14;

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
