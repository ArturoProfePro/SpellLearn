package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.audio.IeltsAudioPlayer;
import com.spelllearn.mod.client.listening.ListeningMode;
import com.spelllearn.mod.client.listening.ListeningModeUi;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** German program listening exam: bundled lesson audio + comprehension questions. */
public final class DeutschListeningScreen extends DeutschExamScreen {
  private final CourseCatalog.ListeningExercise listening;
  private final Map<Integer, String> drafts = new HashMap<>();
  private final Map<Integer, EditBox> inputs = new HashMap<>();
  private IeltsAudioPlayer player;
  private boolean submitted;
  private int correctCount;
  private int scroll;
  private int maxScroll;
  private Button submitBtn;
  private Button playBtn;

  public DeutschListeningScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      CourseCatalog.Lesson lesson) {
    super("Deutsch · Hören", examId, mobEntityId, mobName, 2, targetScore, lesson);
    this.listening = DeutschExamBank.listeningExerciseForLesson(lesson);
  }

  public DeutschListeningScreen(
      int examId, int mobEntityId, String mobName, int targetScore, CourseCatalog.Lesson lesson) {
    this(examId, mobEntityId, mobName, 1, targetScore, lesson);
  }

  @Override
  protected void init() {
    ListeningMode.begin(this);
    for (Map.Entry<Integer, EditBox> e : this.inputs.entrySet()) {
      this.drafts.put(e.getKey(), e.getValue().getValue());
    }
    this.clearWidgets();
    this.inputs.clear();
    if (this.player == null && this.listening != null) {
      Path path = CourseAudio.extract(this.listening.audio());
      if (path != null) {
        this.player = new IeltsAudioPlayer(path.toString(), 0);
      }
    }
    List<CourseCatalog.Question> qs =
        this.listening == null ? List.of() : this.listening.questions();
    for (int i = 0; i < qs.size(); i++) {
      EditBox box = new EditBox(this.font, 0, -100, 260, 16, Component.literal("Antwort"));
      box.setMaxLength(160);
      box.setValue(this.drafts.getOrDefault(i, ""));
      box.setEditable(!this.submitted);
      this.addRenderableWidget(box);
      this.inputs.put(i, box);
    }
    this.playBtn =
        Button.builder(
                Component.literal(
                    this.player != null && this.player.isPlaying() ? "Pause" : "Play"),
                b -> {
                  if (this.player != null) {
                    this.player.togglePause();
                  }
                })
            .bounds(14, 32, 64, 18)
            .build();
    this.playBtn.active = this.player != null;
    this.addRenderableWidget(this.playBtn);
    Button minus =
        Button.builder(
                Component.literal("-10s"),
                b -> {
                  if (this.player != null) {
                    this.player.seekRelative(-10);
                  }
                })
            .bounds(82, 32, 44, 18)
            .build();
    minus.active = this.player != null;
    this.addRenderableWidget(minus);
    Button restart =
        Button.builder(
                Component.literal("Restart"),
                b -> {
                  if (this.player != null) {
                    this.player.restart(0);
                  }
                })
            .bounds(130, 32, 62, 18)
            .build();
    restart.active = this.player != null;
    this.addRenderableWidget(restart);
    int footerY = this.height - 30;
    this.addRenderableWidget(
        Button.builder(
                Component.literal(this.mobEntityId >= 0 ? "Aufgeben (-HP)" : "Abbrechen"),
                b -> this.onClose())
            .bounds(14, footerY, 110, 20)
            .build());
    this.submitBtn =
        Button.builder(
                Component.literal(this.submitted ? "Schließen" : "Abgeben"),
                b -> {
                  if (this.submitted) {
                    this.onClose();
                  } else {
                    this.gradeAndSubmit();
                  }
                })
            .bounds(this.width - 14 - 120, footerY, 120, 20)
            .build();
    this.addRenderableWidget(this.submitBtn);
    int discordGapLeft = 14 + 110 + 6;
    int discordGapRight = this.width - 14 - 120 - 6;
    if (discordGapRight - discordGapLeft >= 60) {
      int discordW = Math.min(104, discordGapRight - discordGapLeft);
      int discordX =
          discordGapLeft + Math.max(0, (discordGapRight - discordGapLeft - discordW) / 2);
      this.addRenderableWidget(
          Button.builder(
                  ListeningModeUi.toggleLabel(),
                  b -> {
                    ListeningMode.toggle();
                    b.setMessage(ListeningModeUi.toggleLabel());
                  })
              .bounds(discordX, footerY, discordW, 20)
              .build());
    }
    if (!this.submitted
        && this.player != null
        && this.player.hasAudio()
        && !this.player.isPlaying()) {
      this.player.play();
    }
  }

  private void gradeAndSubmit() {
    if (this.listening == null || this.listening.questions().isEmpty()) {
      this.sendResult(0, "no German listening questions");
      this.submitted = true;
      if (this.submitBtn != null) {
        this.submitBtn.setMessage(Component.literal("Schließen"));
      }
      return;
    }
    for (Map.Entry<Integer, EditBox> e : this.inputs.entrySet()) {
      this.drafts.put(e.getKey(), e.getValue().getValue());
    }
    if (this.player != null) {
      this.player.pause();
    }
    int ok = 0;
    List<CourseCatalog.Question> qs = this.listening.questions();
    for (int i = 0; i < qs.size(); i++) {
      if (DeutschExamBank.matchesListeningAnswer(
          this.drafts.getOrDefault(i, ""), qs.get(i).answer())) {
        ok++;
      }
    }
    this.correctCount = ok;
    int score = DeutschExamBank.percent(ok, qs.size());
    this.submitted = true;
    for (EditBox box : this.inputs.values()) {
      box.setEditable(false);
    }
    this.sendResult(score, listening.title() + " · " + ok + "/" + qs.size() + " richtig");
    if (this.submitBtn != null) {
      this.submitBtn.setMessage(Component.literal("Schließen"));
    }
  }

  @Override
  protected void cleanup() {
    ListeningMode.end(this);
    if (this.player != null) {
      this.player.close();
      this.player = null;
    }
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    this.scroll = Mth.clamp(this.scroll + (delta > 0 ? -24 : 24), 0, this.maxScroll);
    return true;
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.renderExamHeader(g, "Hören");
    int margin = 14;
    int top = 54;
    int bottom = this.height - 38;
    int panelW = Math.min(720, this.width - margin * 2);
    int px = (this.width - panelW) / 2;
    if (this.playBtn != null) {
      this.playBtn.setMessage(
          Component.literal(this.player != null && this.player.isPlaying() ? "Pause" : "Play"));
    }
    String audioStatus =
        this.player == null || !this.player.hasAudio()
            ? "Audio fehlt"
            : (!this.player.error().isBlank()
                ? "Audiofehler: " + this.player.error()
                : (this.player.isPlaying() ? "Spielt " : "Pause ")
                    + String.format(
                        "%d:%02d",
                        this.player.elapsedSeconds() / 60, this.player.elapsedSeconds() % 60));
    g.drawString(this.font, audioStatus, 202, 37, 0xFF9FB0D6, false);
    g.fill(px, top, px + panelW, bottom, 0xFF141A29);
    g.fill(px, top, px + panelW, top + 1, 0xFF33415C);
    for (EditBox box : this.inputs.values()) {
      box.setVisible(false);
    }
    int textW = panelW - 24;
    g.enableScissor(px + 2, top + 2, px + panelW - 2, bottom - 2);
    int y = top + 10 - this.scroll;
    if (this.listening != null) {
      y = this.drawWrapped(g, this.listening.title(), px + 12, y, textW, 0xFF66E3FF) + 2;
      if (!this.listening.instructions().isBlank()) {
        y = this.drawWrapped(g, this.listening.instructions(), px + 12, y, textW, 0xFFFFD24A) + 4;
      }
    }
    if (this.submitted) {
      String line =
          "ERGEBNIS: "
              + this.resultScore
              + "% / Ziel "
              + this.targetScore
              + "% — "
              + (this.passed() ? "BESTANDEN!" : "NICHT BESTANDEN")
              + " ("
              + this.correctCount
              + "/"
              + (this.listening == null ? 0 : this.listening.questions().size())
              + ")";
      g.fill(px + 8, y - 2, px + panelW - 8, y + 18, this.passed() ? 0xFF163D22 : 0xFF42191E);
      g.drawString(this.font, line, px + 12, y + 4, this.passed() ? 0xFF66FF88 : 0xFFFF6666, true);
      y += 26;
    }
    if (this.listening != null) {
      List<CourseCatalog.Question> qs = this.listening.questions();
      for (int i = 0; i < qs.size(); i++) {
        CourseCatalog.Question q = qs.get(i);
        y =
            this.drawWrapped(
                    g, "Frage " + (i + 1) + ". " + q.prompt(), px + 12, y, textW, 0xFFFFFFFF)
                + 3;
        boolean visible = y >= top + 2 && y + 18 <= bottom - 2;
        EditBox box = this.inputs.get(i);
        if (box != null) {
          box.setX(px + 14);
          box.setY(y);
          box.setWidth(Math.min(300, textW - 20));
          box.setVisible(visible && !this.submitted);
        }
        y += 20;
        if (this.submitted) {
          String answer = q.answer();
          boolean ok =
              DeutschExamBank.matchesListeningAnswer(this.drafts.getOrDefault(i, ""), answer);
          y =
              this.drawWrapped(
                      g,
                      (ok ? "✓ Richtig: " : "✗ Antwort: ") + answer,
                      px + 14,
                      y,
                      textW - 10,
                      ok ? 0xFF55FF55 : 0xFFFF6666)
                  + 5;
        }
        y += 4;
      }
    }
    int total = y + this.scroll - top;
    this.maxScroll = Math.max(0, total - (bottom - top) + 16);
    g.disableScissor();
    super.render(g, mouseX, mouseY, partialTick);
  }

  private int drawWrapped(GuiGraphics g, String text, int x, int y, int width, int color) {
    if (text == null || text.isBlank()) {
      return y;
    }
    for (FormattedCharSequence line :
        this.font.split(Component.literal(text), Math.max(20, width))) {
      if (y >= 44 && y <= this.height) {
        g.drawString(this.font, line, x, y, color, false);
      }
      y += 10;
    }
    return y;
  }
}
