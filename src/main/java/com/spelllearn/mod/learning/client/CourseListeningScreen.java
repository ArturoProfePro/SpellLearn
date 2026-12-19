package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.audio.IeltsAudioPlayer;
import com.spelllearn.mod.client.listening.ListeningMode;
import com.spelllearn.mod.client.listening.ListeningModeUi;
import com.spelllearn.mod.learning.content.CourseCatalog;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Interactive German listening trainer: bundled native-speed audio + comprehension questions. */
public final class CourseListeningScreen extends Screen {
  private final CourseCatalog.Lesson lesson;
  private IeltsAudioPlayer player;
  private String audioError = "";
  private boolean showTranscript;
  private boolean showAnswers;
  private int scroll;
  private int maxScroll;
  private List<Line> lines = List.of();

  private int margin;
  private int panelX;
  private int panelY;
  private int panelW;
  private int panelH;
  private int contentTop;
  private int contentBottom;
  private int contentW;
  private LearningUi.RpgButton playBtn;

  public CourseListeningScreen(CourseCatalog.Lesson lesson) {
    super(Component.literal("Hörverstehen"));
    this.lesson = lesson;
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private void computeLayout() {
    this.margin = Math.max(12, Math.min(20, this.width / 36));
    this.panelX = this.margin;
    this.panelY = 46;
    this.panelW = this.width - this.margin * 2;
    this.panelH = Math.max(120, this.height - this.panelY - 70);
    this.contentTop = this.panelY + 34;
    this.contentBottom = this.panelY + this.panelH - 8;
    this.contentW = Math.max(80, this.panelW - 34);
  }

  @Override
  protected void init() {
    ListeningMode.begin(this);
    this.clearWidgets();
    this.computeLayout();
    if (this.player == null) {
      CourseCatalog.ListeningExercise listening = this.lesson.listening();
      Path path = listening == null ? null : CourseAudio.extract(listening.audio());
      if (path == null) {
        this.audioError = "Audio resource missing";
      } else {
        this.player = new IeltsAudioPlayer(path.toString(), 0);
      }
    }
    int row1 = this.height - 62;
    int x = this.margin;
    this.playBtn =
        LearningUi.RpgButton.of(
            x,
            row1,
            56,
            20,
            "Play",
            b -> {
              if (this.player != null) {
                this.player.togglePause();
              }
            },
            LearningUi.GOLD,
            "minecraft:note_block");
    this.addRenderableWidget(this.playBtn);
    x += 60;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            x,
            row1,
            46,
            20,
            "-10s",
            b -> {
              if (this.player != null) {
                this.player.seekRelative(-10);
              }
            },
            LearningUi.CYAN,
            null));
    x += 50;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            x,
            row1,
            58,
            20,
            "Restart",
            b -> {
              if (this.player != null) {
                this.player.restart(0);
              }
            },
            LearningUi.CYAN,
            null));
    x += 62;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            x,
            row1,
            84,
            20,
            this.showTranscript ? "Транскрипт ✓" : "Транскрипт",
            b -> {
              this.showTranscript = !this.showTranscript;
              this.init();
            },
            LearningUi.PURPLE,
            null));
    x += 88;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            x,
            row1,
            76,
            20,
            this.showAnswers ? "Ответы ✓" : "Ответы",
            b -> {
              this.showAnswers = !this.showAnswers;
              this.init();
            },
            LearningUi.GREEN,
            null));

    int toggleX = x + 76 + 4;
    int toggleRoom = this.width - this.margin - toggleX;
    if (toggleRoom >= 56) {
      this.addRenderableWidget(
          LearningUi.RpgButton.of(
              toggleX,
              row1,
              Math.min(104, toggleRoom),
              20,
              ListeningModeUi.toggleLabel().getString(),
              b -> {
                ListeningMode.toggle();
                b.setMessage(ListeningModeUi.toggleLabel());
              },
              LearningUi.CYAN,
              null));
    }

    int row2 = this.height - 32;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.margin, row2, 88, 20, "← К курсу", b -> this.onClose(), LearningUi.RED, null));
    this.rebuildLines();
  }

  private void closePlayer() {
    ListeningMode.end(this);
    if (this.player != null) {
      this.player.close();
    }
  }

  @Override
  public void removed() {
    this.closePlayer();
    super.removed();
  }

  @Override
  public void onClose() {
    this.closePlayer();
    if (this.minecraft != null) {
      this.minecraft.setScreen(new CourseScreen(this.lesson.id()));
    }
  }

  private void rebuildLines() {
    List<Line> out = new ArrayList<>();
    CourseCatalog.ListeningExercise listening = this.lesson.listening();
    if (listening == null) {
      this.lines = List.of(new Line(null, 0, 0, 5));
      this.maxScroll = 0;
      return;
    }
    if (!listening.instructions().isBlank()) {
      this.addWrapped(out, listening.instructions(), LearningUi.MUTED, this.contentW);
      out.add(Line.blank(5));
    }
    out.add(new Line(Component.literal("ВОПРОСЫ").getVisualOrderText(), LearningUi.GOLD, 0, 10));
    out.add(Line.blank(2));
    for (int i = 0; i < listening.questions().size(); i++) {
      CourseCatalog.Question q = listening.questions().get(i);
      this.addWrapped(out, "Q" + (i + 1) + ". " + q.prompt(), LearningUi.TEXT, this.contentW);
      if (this.showAnswers) {
        this.addWrapped(out, "   → " + q.answer(), LearningUi.GREEN, this.contentW);
      }
      out.add(Line.blank(4));
    }
    if (this.showTranscript) {
      out.add(Line.blank(4));
      out.add(
          new Line(Component.literal("ТРАНСКРИПТ").getVisualOrderText(), LearningUi.GOLD, 0, 10));
      out.add(Line.blank(2));
      for (CourseCatalog.TranscriptLine line : listening.transcript()) {
        String text = line.speaker().isBlank() ? line.text() : line.speaker() + ": " + line.text();
        this.addWrapped(out, text, LearningUi.CYAN, this.contentW);
        out.add(Line.blank(2));
      }
    }
    this.lines = List.copyOf(out);
    int total = 0;
    for (Line line : this.lines) {
      total += line.height;
    }
    int viewH = Math.max(10, this.contentBottom - this.contentTop);
    this.maxScroll = Math.max(0, total - viewH);
    this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));
  }

  private void addWrapped(List<Line> out, String text, int color, int width) {
    if (text == null || text.isBlank()) {
      return;
    }
    for (FormattedCharSequence seq : this.font.split(Component.literal(text), width)) {
      out.add(new Line(seq, color, 0, 10));
    }
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 32 && this.player != null) {
      this.player.togglePause();
      return true;
    }
    if (key == 84) {
      this.showTranscript = !this.showTranscript;
      this.init();
      return true;
    }
    if (key == 65) {
      this.showAnswers = !this.showAnswers;
      this.init();
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    int step = (int) Math.round(-delta * 28.0);
    this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll + step));
    return true;
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    int x = this.margin;
    LearningUi.iconFrame(g, "minecraft:note_block", x, 9, 26, LearningUi.PURPLE, true);
    g.pose().pushPose();
    g.pose().translate(x + 34.0F, 10.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "HÖRVERSTEHEN", 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    g.drawString(
        this.font,
        "Урок " + this.lesson.number() + " · " + this.lesson.title(),
        x + 34,
        27,
        LearningUi.MUTED,
        false);
    String badge = this.lesson.block() + " · Неделя " + this.lesson.week();
    int bw = LearningUi.badgeWidth(this.font, badge);
    LearningUi.badge(g, this.font, this.width - this.margin - bw, 14, badge, LearningUi.PURPLE);

    LearningUi.panel(g, this.panelX, this.panelY, this.panelW, this.panelH, true);
    CourseCatalog.ListeningExercise listening = this.lesson.listening();
    String title = listening == null ? "Hörverstehen" : listening.title();
    LearningUi.iconFrame(
        g, "minecraft:bell", this.panelX + 10, this.panelY + 8, 20, LearningUi.GOLD, false);
    this.drawScaled(
        g, title, this.panelX + 36, this.panelY + 12, this.panelW - 140, LearningUi.GOLD, true);
    String count = listening == null ? "" : listening.questions().size() + " Fragen";
    int cw = LearningUi.badgeWidth(this.font, count);
    LearningUi.badge(
        g,
        this.font,
        this.panelX + this.panelW - cw - 10,
        this.panelY + 10,
        count,
        LearningUi.CYAN);
    LearningUi.divider(
        g, this.panelX + 8, this.panelY + 29, this.panelW - 16, LearningUi.GOLD_DARK);

    g.enableScissor(
        this.panelX + 2, this.contentTop, this.panelX + this.panelW - 12, this.contentBottom);
    int y = this.contentTop - this.scroll;
    int tx = this.panelX + 10;
    for (Line line : this.lines) {
      if (line.text == null) {
        y += line.height;
        continue;
      }
      if (y + line.height >= this.contentTop && y <= this.contentBottom) {
        g.drawString(this.font, line.text, tx, y, line.color, false);
      }
      y += line.height;
    }
    g.disableScissor();
    if (this.maxScroll > 0) {
      int trackX = this.panelX + this.panelW - 8;
      int trackH = this.contentBottom - this.contentTop;
      int thumbH =
          Math.max(
              16, Math.round(trackH * (trackH / (float) Math.max(trackH + this.maxScroll, 1))));
      int thumbY =
          this.contentTop + Math.round((trackH - thumbH) * (this.scroll / (float) this.maxScroll));
      g.fill(trackX, this.contentTop, trackX + 3, this.contentBottom, 0xFF111827);
      g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, LearningUi.PURPLE);
    }

    if (this.playBtn != null) {
      boolean playing = this.player != null && this.player.isPlaying();
      this.playBtn.setMessage(Component.literal(playing ? "Pause" : "Play"));
    }
    int statusY = this.height - 26;
    String status;
    int statusColor = LearningUi.MUTED;
    if (this.player == null) {
      status = this.audioError.isBlank() ? "Audio unavailable" : this.audioError;
      statusColor = LearningUi.RED;
    } else if (!this.player.error().isBlank()) {
      status = "Audio error: " + this.player.error();
      statusColor = LearningUi.RED;
    } else {
      int sec = this.player.elapsedSeconds();
      status =
          (this.player.isPlaying() ? "Playing " : "Paused ")
              + String.format("%d:%02d", sec / 60, sec % 60)
              + " · Space play/pause · T transcript · A answers";
      statusColor = this.player.isPlaying() ? LearningUi.GREEN : LearningUi.MUTED;
    }
    this.drawScaled(
        g,
        status,
        this.margin + 96,
        statusY,
        this.width - this.margin - (this.margin + 96) - 6,
        statusColor,
        false);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void drawScaled(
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

  private record Line(FormattedCharSequence text, int color, int indent, int height) {
    static Line blank(int height) {
      return new Line(null, 0, 0, height);
    }
  }
}
