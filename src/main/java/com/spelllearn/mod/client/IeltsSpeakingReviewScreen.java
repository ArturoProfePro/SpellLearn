package com.spelllearn.mod.client;

import com.spelllearn.mod.audio.IeltsSpeechPlayback;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.IeltsFluencyAnalyzer;
import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsMistakeTracker;
import com.spelllearn.mod.battle.IeltsSpeakingPacing;
import com.spelllearn.mod.server.AiJudge;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

public final class IeltsSpeakingReviewScreen extends Screen {
  private final String mobName;
  private final String partLabel;
  private final String topic;
  private final AiJudge.Verdict verdict;
  private final IeltsSpeechPlayback playback;
  private final IeltsMistakeTracker.Snapshot stats;
  private final IeltsSpeakingPacing.TimingSummary timing;
  private final IeltsFluencyAnalyzer.Metrics fluency;
  private final Runnable onFinishReview;
  private final AtomicBoolean finished = new AtomicBoolean(false);
  private final List<MistakeHit> mistakeHits = new ArrayList<>();
  private Button playBtn;
  private Button autoPauseBtn;
  private int leftScroll;
  private int leftMaxScroll;
  private int rightScroll;
  private int rightMaxScroll;
  private int barX;
  private int barY;
  private int barW;
  private int barH;

  public IeltsSpeakingReviewScreen(
      int battleId,
      String mobName,
      String partLabel,
      String topic,
      AiJudge.Verdict verdict,
      byte[] pcm,
      IeltsSpeakingPacing.TimingSummary timing,
      IeltsFluencyAnalyzer.Metrics fluency,
      Runnable onFinishReview) {
    super(Component.literal("IELTS Speaking Review · #" + battleId));
    this.mobName = mobName == null ? "Examiner" : mobName;
    this.partLabel = partLabel == null ? "Part 1" : partLabel;
    this.topic = topic == null ? "Speaking" : topic;
    this.verdict = verdict;
    this.playback = new IeltsSpeechPlayback(pcm, verdict != null ? verdict.mistakes() : List.of());
    Minecraft mc = Minecraft.getInstance();
    String pKey = mc != null && mc.player != null ? mc.player.getUUID().toString() : "";
    this.stats = IeltsMistakeTracker.reloadAndSnapshot(pKey);
    this.timing = timing;
    this.fluency = fluency;
    this.onFinishReview = onFinishReview;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    this.clearWidgets();
    int margin = 14;
    int btnY = this.height - 30;

    this.playBtn =
        Button.builder(
                Component.literal(this.playLabel()),
                b -> {
                  this.playback.togglePause();
                  b.setMessage(Component.literal(this.playLabel()));
                })
            .bounds(margin, btnY, 96, 20)
            .build();
    this.addRenderableWidget(this.playBtn);

    this.addRenderableWidget(
        Button.builder(
                Component.literal("Restart"),
                b -> {
                  this.playback.restart();
                })
            .bounds(margin + 102, btnY, 64, 20)
            .build());

    this.addRenderableWidget(
        Button.builder(
                Component.literal("Speak Fix (TTS)"),
                b -> {
                  List<IeltsMistake> ms = this.mistakes();
                  if (!ms.isEmpty()) {
                    int idx = Math.max(0, this.playback.activeMistakeIndex());
                    if (idx >= ms.size()) {
                      idx = 0;
                    }
                    this.playback.speakMistakeNow(idx);
                  }
                })
            .bounds(margin + 172, btnY, 108, 20)
            .build());

    this.autoPauseBtn =
        Button.builder(
                Component.literal(this.autoPauseLabel()),
                b -> {
                  this.playback.setAutoPause(!this.playback.isAutoPause());
                  b.setMessage(Component.literal(this.autoPauseLabel()));
                })
            .bounds(margin + 286, btnY, 114, 20)
            .build();
    this.addRenderableWidget(this.autoPauseBtn);

    this.addRenderableWidget(
        Button.builder(Component.literal("Finish Review & Resolve"), b -> this.finishOnceAndClose())
            .bounds(this.width - margin - 166, btnY, 166, 20)
            .build());

    if (this.playback.hasAudio()
        && !this.playback.isPlaying()
        && !this.playback.isTtsSpeaking()
        && this.playback.currentSec() < 0.05F) {
      this.playback.play();
    }
  }

  private List<IeltsMistake> mistakes() {
    return this.verdict != null && this.verdict.mistakes() != null
        ? this.verdict.mistakes()
        : List.of();
  }

  private String playLabel() {
    if (this.playback.isTtsSpeaking()) {
      return "TTS Speaking...";
    }
    return this.playback.isPlaying() ? "Pause" : "Play Voice";
  }

  private String autoPauseLabel() {
    return "Auto-Pause: " + (this.playback.isAutoPause() ? "ON" : "OFF");
  }

  private void finishOnceAndClose() {
    this.playback.close();
    if (this.minecraft != null && this.minecraft.screen == this) {
      this.minecraft.setScreen(null);
    }
    if (this.finished.compareAndSet(false, true) && this.onFinishReview != null) {
      this.onFinishReview.run();
    }
  }

  @Override
  public void onClose() {
    this.playback.close();
    super.onClose();
    if (this.finished.compareAndSet(false, true) && this.onFinishReview != null) {
      this.onFinishReview.run();
    }
  }

  @Override
  public boolean mouseScrolled(double mx, double my, double delta) {
    int margin = 14;
    int totalW = this.width - margin * 2;
    int leftW = (int) (totalW * 0.58);
    int step = delta > 0 ? -18 : 18;
    if (mx < margin + leftW + 4) {
      this.leftScroll = Mth.clamp(this.leftScroll + step, 0, this.leftMaxScroll);
    } else {
      this.rightScroll = Mth.clamp(this.rightScroll + step, 0, this.rightMaxScroll);
    }
    return true;
  }

  @Override
  public boolean mouseClicked(double mx, double my, int btn) {
    if (btn == 0) {
      if (mx >= this.barX
          && mx <= this.barX + this.barW
          && my >= this.barY - 4
          && my <= this.barY + this.barH + 4
          && this.barW > 0) {
        float frac = (float) ((mx - this.barX) / (double) this.barW);
        this.playback.seekToSec(frac * Math.max(0.1F, this.playback.durationSec()));
        return true;
      }
      for (MistakeHit hit : this.mistakeHits) {
        if (mx >= hit.x1 && mx <= hit.x2 && my >= hit.y1 && my <= hit.y2) {
          this.playback.jumpToMistake(hit.index);
          return true;
        }
      }
    }
    return super.mouseClicked(mx, my, btn);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    if (this.playBtn != null) {
      this.playBtn.setMessage(Component.literal(this.playLabel()));
    }
    g.fill(0, 0, this.width, this.height, 0xEA0B0E17);
    int margin = 14;
    int totalW = this.width - margin * 2;

    // Header
    boolean pass = this.verdict != null && this.verdict.playerWon();
    String bandStr = this.verdict != null ? IeltsBank.formatBand(this.verdict.score()) : "-";
    String targetStr = this.verdict != null ? IeltsBank.formatBand(this.verdict.mobScore()) : "-";
    String hdr =
        "IELTS SPEAKING REVIEW · " + this.partLabel + " · " + this.topic + " vs " + this.mobName;
    g.drawString(this.font, hdr, margin, 10, 0xFFFFD24A, true);
    String resTag = "Band " + bandStr + " / " + targetStr + (pass ? " · PASS" : " · FAIL");
    g.drawString(
        this.font,
        resTag,
        this.width - margin - this.font.width(resTag),
        10,
        pass ? 0xFF55FF55 : 0xFFFF6666,
        true);
    if (this.timing != null && this.timing.turns() > 0) {
      String paceTag = this.timing.compactLabel();
      int paceX = this.width - margin - this.font.width(resTag) - 12 - this.font.width(paceTag);
      if (paceX > margin + this.font.width(hdr) + 8) {
        g.drawString(this.font, paceTag, paceX, 10, 0xFF000000 | this.timing.colorRgb(), false);
      }
    }

    // Interactive Audio Timeline Bar
    this.barX = margin;
    this.barY = 28;
    this.barW = totalW;
    this.barH = 14;
    g.fill(this.barX, this.barY, this.barX + this.barW, this.barY + this.barH, 0xFF1A2234);
    float dur = Math.max(0.1F, this.playback.durationSec());
    float cur = this.playback.currentSec();
    int fillW = Math.round(Mth.clamp(cur / dur, 0.0F, 1.0F) * this.barW);
    g.fill(this.barX, this.barY, this.barX + fillW, this.barY + this.barH, 0xFF2B6CB0);

    List<IeltsMistake> ms = this.mistakes();
    int activeIdx = this.playback.activeMistakeIndex();
    for (int i = 0; i < ms.size(); i++) {
      float frac = Mth.clamp(ms.get(i).timestampSec() / dur, 0.0F, 1.0F);
      int mxPos = this.barX + Math.round(frac * (this.barW - 4));
      int markerCol = i == activeIdx ? 0xFFFFD24A : 0xFFFF5555;
      g.fill(mxPos, this.barY - 2, mxPos + 3, this.barY + this.barH + 2, markerCol);
    }

    String statusText =
        this.playback.isTtsSpeaking()
            ? "TTS Correction Speaking (Playback Paused) · Click bar or mistake to jump"
            : (this.playback.isPlaying()
                ? "Playing your voice — auto-pauses at red markers"
                : (this.playback.hasAudio()
                    ? "Paused — click Play Voice or any mistake below"
                    : "No audio captured — click a mistake to hear TTS fix"));
    String timerText =
        String.format(Locale.ROOT, "%.1fs / %.1fs", cur, this.playback.durationSec());
    g.drawString(this.font, statusText, margin, 46, 0xFF9FB0D6, false);
    g.drawString(
        this.font,
        timerText,
        this.width - margin - this.font.width(timerText),
        46,
        0xFFE6EAFF,
        false);

    // Split Panels
    int top = 60;
    int bot = this.height - 38;
    int paneH = Math.max(80, bot - top);
    int leftW = Math.max(220, (int) (totalW * 0.58));
    int rightX = margin + leftW + 10;
    int rightW = Math.max(150, totalW - leftW - 10);

    // Left Panel: Active Mistake Spotlight + Clickable Mistake Timeline + Transcript
    g.fill(margin, top, margin + leftW, bot, 0xFF131826);
    g.fill(margin, top, margin + leftW, top + 1, 0xFF33415C);
    this.mistakeHits.clear();
    g.enableScissor(margin + 2, top + 2, margin + leftW - 2, bot - 2);
    int ly = top + 8 - this.leftScroll;
    int lTextW = leftW - 18;

    if (this.verdict != null && !this.verdict.comment().isBlank()) {
      for (FormattedCharSequence line :
          this.font.split(Component.literal(this.verdict.comment()), lTextW)) {
        if (ly >= top - 12 && ly <= bot + 4) {
          g.drawString(this.font, line, margin + 8, ly, 0xFFFFFFFF, false);
        }
        ly += 10;
      }
      ly += 5;
    }

    if (activeIdx >= 0 && activeIdx < ms.size()) {
      IeltsMistake active = ms.get(activeIdx);
      int boxTop = ly;
      int boxH = 48;
      if (boxTop + boxH >= top && boxTop <= bot) {
        g.fill(margin + 6, boxTop, margin + leftW - 6, boxTop + boxH, 0xFF1F2840);
      }
      g.drawString(
          this.font,
          "ACTIVE #" + (activeIdx + 1) + " · " + IeltsMistake.labelRu(active.category()),
          margin + 10,
          ly + 4,
          0xFFFFD24A,
          true);
      g.drawString(
          this.font,
          "You: " + trimText(active.quote(), 46),
          margin + 10,
          ly + 16,
          0xFFFF7777,
          false);
      g.drawString(
          this.font, "Say: " + trimText(active.fix(), 46), margin + 10, ly + 27, 0xFF66FF88, false);
      g.drawString(
          this.font,
          "RU: " + trimText(active.reasonRu(), 48),
          margin + 10,
          ly + 38,
          0xFF66E3FF,
          false);
      ly += boxH + 8;
    }

    g.drawString(
        this.font,
        "MISTAKES FOUND (" + ms.size() + ") — click any item to replay & hear TTS:",
        margin + 8,
        ly,
        0xFF66E3FF,
        true);
    ly += 13;

    if (ms.isEmpty()) {
      g.drawString(
          this.font,
          "No specific grammar/pronunciation mistakes flagged this round!",
          margin + 8,
          ly,
          0xFF66FF88,
          false);
      ly += 14;
    } else {
      for (int i = 0; i < ms.size(); i++) {
        IeltsMistake m = ms.get(i);
        int cardStart = ly;
        String head =
            String.format(
                Locale.ROOT,
                "#%d [%.1fs] %s",
                i + 1,
                m.timestampSec(),
                IeltsMistake.labelRu(m.category()));
        List<FormattedCharSequence> qLines =
            this.font.split(
                Component.literal("\"" + m.quote() + "\" -> \"" + m.fix() + "\""), lTextW - 6);
        List<FormattedCharSequence> rLines =
            m.reasonRu().isBlank()
                ? List.of()
                : this.font.split(Component.literal(m.reasonRu()), lTextW - 6);
        int cardH = 14 + qLines.size() * 10 + rLines.size() * 10 + 4;
        if (cardStart + cardH >= top && cardStart <= bot) {
          g.fill(
              margin + 6,
              cardStart,
              margin + leftW - 6,
              cardStart + cardH,
              i == activeIdx ? 0xFF283554 : 0xFF182032);
          this.mistakeHits.add(
              new MistakeHit(i, margin + 6, cardStart, margin + leftW - 6, cardStart + cardH));
        }
        int cy = cardStart + 3;
        g.drawString(this.font, head, margin + 10, cy, 0xFFFFD24A, false);
        cy += 11;
        for (FormattedCharSequence line : qLines) {
          if (cy >= top - 12 && cy <= bot + 4) {
            g.drawString(this.font, line, margin + 10, cy, 0xFFE6EAFF, false);
          }
          cy += 10;
        }
        for (FormattedCharSequence line : rLines) {
          if (cy >= top - 12 && cy <= bot + 4) {
            g.drawString(this.font, line, margin + 10, cy, 0xFF9FB0D6, false);
          }
          cy += 10;
        }
        ly = cardStart + cardH + 5;
      }
    }

    ly += 6;
    g.drawString(this.font, "FULL TRANSCRIPT:", margin + 8, ly, 0xFF9FB0D6, true);
    ly += 12;
    String tr =
        this.verdict != null && !this.verdict.transcript().isBlank()
            ? this.verdict.transcript()
            : "(no speech recognized)";
    for (FormattedCharSequence line : this.font.split(Component.literal(tr), lTextW)) {
      if (ly >= top - 12 && ly <= bot + 4) {
        g.drawString(this.font, line, margin + 8, ly, 0xFFD0D8EC, false);
      }
      ly += 10;
    }

    int totalLeftH = ly + this.leftScroll - top;
    this.leftMaxScroll = Math.max(0, totalLeftH - paneH + 12);
    g.disableScissor();

    // Right Panel: All-Time Systematic Error Stats & Recommended Drills
    g.fill(rightX, top, rightX + rightW, bot, 0xFF131826);
    g.fill(rightX, top, rightX + rightW, top + 1, 0xFF33415C);
    g.enableScissor(rightX + 2, top + 2, rightX + rightW - 2, bot - 2);
    int ry = top + 8 - this.rightScroll;
    int rTextW = rightW - 18;
    if (this.timing != null && this.timing.turns() > 0) {
      g.drawString(
          this.font,
          "TIME SENSE (" + this.timing.target().partLabel() + ")",
          rightX + 8,
          ry,
          0xFF000000 | this.timing.colorRgb(),
          true);
      ry += 12;
      g.drawString(this.font, this.timing.compactLabel(), rightX + 8, ry, 0xFFE6EAFF, false);
      ry += 11;
      for (FormattedCharSequence line :
          this.font.split(Component.literal(this.timing.advice()), rTextW)) {
        if (ry >= top - 12 && ry <= bot + 4) {
          g.drawString(this.font, line, rightX + 8, ry, 0xFF9FB0D6, false);
        }
        ry += 10;
      }
      ry += 6;
    }
    if (this.fluency != null && this.fluency.wordCount() > 0) {
      g.drawString(
          this.font,
          "FLUENCY (WPM & PAUSES)",
          rightX + 8,
          ry,
          0xFF000000 | this.fluency.colorRgb(),
          true);
      ry += 12;
      g.drawString(this.font, this.fluency.compactLabel(), rightX + 8, ry, 0xFFE6EAFF, false);
      ry += 11;
      for (FormattedCharSequence line :
          this.font.split(Component.literal(this.fluency.advice()), rTextW)) {
        if (ry >= top - 12 && ry <= bot + 4) {
          g.drawString(this.font, line, rightX + 8, ry, 0xFF9FB0D6, false);
        }
        ry += 10;
      }
      ry += 6;
    }

    g.drawString(
        this.font,
        "SYSTEMATIC STATS ("
            + this.stats.totalSessions()
            + " sessions · "
            + this.stats.totalMistakes()
            + " errors)",
        rightX + 8,
        ry,
        0xFFFFD24A,
        true);
    ry += 14;

    List<IeltsMistakeTracker.CategoryStat> topCats = this.stats.topCategories();
    int maxCount = topCats.isEmpty() ? 1 : Math.max(1, topCats.get(0).totalCount());
    int shown = Math.min(6, topCats.size());
    for (int i = 0; i < shown; i++) {
      IeltsMistakeTracker.CategoryStat cs = topCats.get(i);
      String row =
          IeltsMistake.labelRu(cs.category())
              + " · "
              + cs.totalCount()
              + " (W:"
              + cs.writingCount()
              + " S:"
              + cs.speakingCount()
              + ")";
      if (ry >= top - 12 && ry <= bot + 4) {
        g.drawString(this.font, trimText(row, 42), rightX + 8, ry, 0xFFFFFFFF, false);
      }
      ry += 10;
      int barLen = Math.max(6, Math.round(((float) cs.totalCount() / maxCount) * (rTextW - 4)));
      if (ry >= top - 8 && ry <= bot + 4) {
        g.fill(rightX + 8, ry, rightX + 8 + rTextW - 4, ry + 5, 0xFF1F2840);
        g.fill(
            rightX + 8,
            ry,
            rightX + 8 + barLen,
            ry + 5,
            cs.cleanStreak() >= 3 ? 0xFF55FF55 : 0xFFFF6666);
      }
      ry += 9;
    }

    ry += 6;
    g.drawString(this.font, "NEXT TARGETED DRILLS:", rightX + 8, ry, 0xFF66E3FF, true);
    ry += 12;
    for (String drill : this.stats.recommendedDrills()) {
      for (FormattedCharSequence line : this.font.split(Component.literal("• " + drill), rTextW)) {
        if (ry >= top - 12 && ry <= bot + 4) {
          g.drawString(this.font, line, rightX + 8, ry, 0xFFD6E4FF, false);
        }
        ry += 10;
      }
      ry += 4;
    }

    int totalRightH = ry + this.rightScroll - top;
    this.rightMaxScroll = Math.max(0, totalRightH - paneH + 12);
    g.disableScissor();

    super.render(g, mouseX, mouseY, partialTick);
  }

  private static String trimText(String s, int max) {
    if (s == null) {
      return "";
    }
    return s.length() <= max ? s : s.substring(0, max - 3) + "...";
  }

  private record MistakeHit(int index, int x1, int y1, int x2, int y2) {}
}
