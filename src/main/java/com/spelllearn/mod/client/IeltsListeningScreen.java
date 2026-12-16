package com.spelllearn.mod.client;

import com.spelllearn.mod.audio.IeltsAudioPlayer;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.IeltsGrader;
import com.spelllearn.mod.battle.IeltsOfflineBank;
import com.spelllearn.mod.battle.IeltsStuckState;
import com.spelllearn.mod.net.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public final class IeltsListeningScreen extends Screen {
  private final int examId;
  private final int mobEntityId;
  private final String mobName;
  private final int tier;
  private final int targetScore;
  private IeltsOfflineBank.ListeningExam exam;
  private IeltsAudioPlayer player;

  private final Map<Integer, String> selectedOptions = new HashMap<>();
  private final Map<Integer, EditBox> textInputs = new HashMap<>();
  private final Map<Integer, String> draftTexts = new HashMap<>();
  private final List<OptionRect> optionHits = new ArrayList<>();

  private int scroll;
  private int maxScroll;
  private boolean submitted;
  private boolean resultSent;
  private int resultBand;
  private int correctCount;
  private Button playBtn;
  private Button submitBtn;
  private Button nextBtn;

  public IeltsListeningScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      IeltsOfflineBank.ListeningExam exam) {
    super(Component.literal("IELTS Listening Exam"));
    this.examId = examId;
    this.mobEntityId = mobEntityId;
    this.mobName = mobName;
    this.tier = tier;
    this.targetScore = targetScore;
    this.exam = exam;
    this.player = new IeltsAudioPlayer(exam.audioPath(), exam.startTimeSec());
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
      if ("text".equals(qs.get(i).kind())) {
        EditBox box = new EditBox(this.font, 0, -100, 160, 16, Component.literal("Answer"));
        box.setMaxLength(64);
        box.setValue(this.draftTexts.getOrDefault(i, ""));
        box.setEditable(!this.submitted);
        this.addRenderableWidget(box);
        this.textInputs.put(i, box);
      }
    }

    int margin = 16;
    this.playBtn =
        Button.builder(
                Component.literal(this.player.isPlaying() ? "Pause" : "Play Audio"),
                b -> {
                  this.player.togglePause();
                  b.setMessage(Component.literal(this.player.isPlaying() ? "Pause" : "Play Audio"));
                })
            .bounds(margin, 28, 76, 18)
            .build();
    this.addRenderableWidget(this.playBtn);

    this.addRenderableWidget(
        Button.builder(Component.literal("-10s"), b -> this.player.seekRelative(-10))
            .bounds(margin + 80, 28, 42, 18)
            .build());

    this.addRenderableWidget(
        Button.builder(
                Component.literal("Restart"), b -> this.player.restart(this.exam.startTimeSec()))
            .bounds(margin + 126, 28, 58, 18)
            .build());

    int btnY = this.height - 30;
    this.nextBtn =
        Button.builder(
                Component.literal("Next Test"),
                b -> {
                  if (!this.submitted) {
                    this.player.close();
                    this.exam = ClientIelts.nextListeningExam();
                    this.player =
                        new IeltsAudioPlayer(this.exam.audioPath(), this.exam.startTimeSec());
                    this.selectedOptions.clear();
                    this.draftTexts.clear();
                    this.scroll = 0;
                    this.init();
                    this.player.play();
                  }
                })
            .bounds(margin, btnY, 84, 20)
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

    if (!this.submitted && this.player.hasAudio() && !this.player.isPlaying()) {
      this.player.play();
      this.playBtn.setMessage(Component.literal("Pause"));
    }
  }

  private String userAnswer(int qIdx) {
    IeltsOfflineBank.ExamQuestion q = this.exam.questions().get(qIdx);
    if ("text".equals(q.kind())) {
      EditBox b = this.textInputs.get(qIdx);
      return b != null ? b.getValue().strip() : this.draftTexts.getOrDefault(qIdx, "");
    }
    return this.selectedOptions.getOrDefault(qIdx, "");
  }

  private void gradeAndSubmit() {
    this.submitted = true;
    this.player.pause();
    if (this.playBtn != null) {
      this.playBtn.setMessage(Component.literal("Play Audio"));
    }
    int ok = 0;
    List<IeltsOfflineBank.ExamQuestion> qs = this.exam.questions();
    for (int i = 0; i < qs.size(); i++) {
      EditBox b = this.textInputs.get(i);
      if (b != null) {
        b.setEditable(false);
      }
      if (IeltsGrader.matchesAnswer(this.userAnswer(i), qs.get(i).answer())) {
        ok++;
      }
    }
    this.correctCount = ok;
    this.resultBand = IeltsGrader.scoreToBandScore(ok, Math.max(1, qs.size()));
    if (this.submitBtn != null) {
      this.submitBtn.setMessage(Component.literal("Close & Return"));
    }
    if (this.nextBtn != null) {
      this.nextBtn.active = false;
    }

    String summary = this.exam.title() + " · " + ok + "/" + qs.size() + " correct";
    this.resultSent = true;
    if (this.minecraft != null && this.minecraft.getConnection() != null) {
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId, this.mobEntityId, 2, this.resultBand, this.targetScore, false, summary));
    }
  }

  @Override
  public void removed() {
    this.sendAbortOnce();
    this.player.close();
    super.removed();
  }

  @Override
  public void onClose() {
    this.sendAbortOnce();
    this.player.close();
    super.onClose();
  }

  private void sendAbortOnce() {
    if (!IeltsStuckState.needsAbort(this.resultSent)) {
      return;
    }
    this.resultSent = true;
    if (this.minecraft != null && this.minecraft.getConnection() != null) {
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId, this.mobEntityId, 2, 0, this.targetScore, true, "cancelled"));
    }
  }

  @Override
  public boolean mouseScrolled(double mx, double my, double delta) {
    int step = delta > 0 ? -24 : 24;
    this.scroll = Mth.clamp(this.scroll + step, 0, this.maxScroll);
    return true;
  }

  @Override
  public boolean mouseClicked(double mx, double my, int btn) {
    if (!this.submitted && btn == 0) {
      int top = 54;
      int bot = this.height - 38;
      if (my >= top && my <= bot) {
        for (OptionRect r : this.optionHits) {
          if (mx >= r.x1 && mx <= r.x2 && my >= r.y1 && my <= r.y2) {
            this.selectedOptions.put(r.qIdx, r.value);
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
    int margin = 16;
    int top = 54;
    int bot = this.height - 38;
    int paneH = Math.max(80, bot - top);
    int panelW = Math.min(680, this.width - margin * 2);
    int px = (this.width - panelW) / 2;

    if (this.playBtn != null) {
      this.playBtn.setMessage(Component.literal(this.player.isPlaying() ? "Pause" : "Play Audio"));
    }

    String hdr =
        "IELTS LISTENING · vs "
            + this.mobName
            + " · Target Band "
            + IeltsBank.formatBand(this.targetScore);
    g.drawString(this.font, hdr, margin, 10, 0xFFFFD24A, true);
    String titleRight = this.exam.title();
    g.drawString(
        this.font,
        titleRight,
        this.width - margin - this.font.width(titleRight),
        10,
        0xFF66E3FF,
        false);

    int sec = this.player.elapsedSeconds();
    String audioStatus =
        !this.player.hasAudio()
            ? "Audio file missing (offline mode)"
            : (!this.player.error().isBlank()
                ? "Audio error: " + this.player.error()
                : (this.player.isPlaying() ? "Playing " : "Paused ")
                    + String.format("%d:%02d", sec / 60, sec % 60));
    g.drawString(this.font, audioStatus, margin + 194, 33, 0xFF9FB0D6, false);

    // Question container
    g.fill(px, top, px + panelW, bot, 0xFF141A29);
    g.fill(px, top, px + panelW, top + 1, 0xFF33415C);
    for (EditBox b : this.textInputs.values()) {
      b.visible = false;
    }
    this.optionHits.clear();

    g.enableScissor(px + 2, top + 2, px + panelW - 2, bot - 2);
    int qy = top + 10 - this.scroll;
    int textW = panelW - 24;

    if (this.submitted) {
      boolean pass = this.resultBand >= this.targetScore;
      g.fill(px + 8, qy - 2, px + panelW - 8, qy + 18, pass ? 0xFF163D22 : 0xFF42191E);
      g.drawString(
          this.font,
          "RESULT: Band "
              + IeltsBank.formatBand(this.resultBand)
              + (pass ? " — PASS!" : " — FAIL")
              + " ("
              + this.correctCount
              + "/"
              + this.exam.questions().size()
              + ")",
          px + 12,
          qy + 4,
          pass ? 0xFF66FF88 : 0xFFFF6666,
          true);
      qy += 24;
    }

    for (FormattedCharSequence line :
        this.font.split(Component.literal(this.exam.instructions()), textW)) {
      g.drawString(this.font, line, px + 10, qy, 0xFFFFD24A, false);
      qy += 10;
    }
    qy += 8;

    List<IeltsOfflineBank.ExamQuestion> qs = this.exam.questions();
    for (int i = 0; i < qs.size(); i++) {
      IeltsOfflineBank.ExamQuestion q = qs.get(i);
      String qHead = "Q" + q.number() + ". " + q.prompt();
      for (FormattedCharSequence line : this.font.split(Component.literal(qHead), textW)) {
        if (qy >= top - 14 && qy <= bot + 4) {
          g.drawString(this.font, line, px + 10, qy, 0xFFFFFFFF, false);
        }
        qy += 11;
      }
      qy += 2;

      if ("text".equals(q.kind())) {
        EditBox box = this.textInputs.get(i);
        if (box != null) {
          box.setX(px + 12);
          box.setY(qy);
          box.setWidth(Math.min(200, textW - 12));
          box.visible = qy >= top + 2 && qy + 16 <= bot - 2;
        }
        qy += 20;
      } else {
        String chosen = this.selectedOptions.getOrDefault(i, "");
        for (String opt : q.options()) {
          boolean sel = opt.equals(chosen);
          int boxBg = sel ? 0xFF2B4C7E : 0xFF1E2538;
          int boxFg = sel ? 0xFFFFE169 : 0xFFD6DCF0;
          List<FormattedCharSequence> wrapped =
              this.font.split(Component.literal((sel ? "[●] " : "[ ] ") + opt), textW - 16);
          int optH = Math.max(14, wrapped.size() * 10 + 4);
          if (qy >= top - optH && qy <= bot + 4) {
            g.fill(px + 12, qy, px + panelW - 12, qy + optH, boxBg);
            int oy = qy + 3;
            for (FormattedCharSequence wl : wrapped) {
              g.drawString(this.font, wl, px + 16, oy, boxFg, false);
              oy += 10;
            }
            int clipY1 = Math.max(top, qy);
            int clipY2 = Math.min(bot, qy + optH);
            if (clipY2 > clipY1) {
              this.optionHits.add(
                  new OptionRect(px + 12, clipY1, px + panelW - 12, clipY2, i, opt));
            }
          }
          qy += optH + 3;
        }
      }

      if (this.submitted) {
        boolean isOk = IeltsGrader.matchesAnswer(this.userAnswer(i), q.answer());
        String keyLine = (isOk ? "✓ Correct: " : "✗ Answer: ") + q.answer();
        g.drawString(this.font, keyLine, px + 12, qy, isOk ? 0xFF55FF55 : 0xFFFF6666, false);
        qy += 11;
        if (!q.evidence().isBlank()) {
          for (FormattedCharSequence el :
              this.font.split(Component.literal("Transcript: " + q.evidence()), textW - 10)) {
            g.drawString(this.font, el, px + 12, qy, 0xFF8BE9FD, false);
            qy += 10;
          }
        }
      }
      qy += 8;
    }

    int totalH = qy + this.scroll - top;
    this.maxScroll = Math.max(0, totalH - paneH + 16);
    g.disableScissor();

    super.render(g, mouseX, mouseY, partialTick);
  }

  private record OptionRect(int x1, int y1, int x2, int y2, int qIdx, String value) {}
}
