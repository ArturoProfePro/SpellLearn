package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.client.ClientConfig;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import com.spelllearn.mod.voice.Mic;
import com.spelllearn.mod.voice.Voice;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * German free-speaking task: the player records a real answer about the current lesson topic and
 * Vosk (full German model, unconstrained) transcribes it; the answer is graded on covered key ideas
 * and fluency, never by repeating a phrase.
 */
public final class DeutschSpeakingScreen extends DeutschExamScreen {
  private final DeutschExamBank.SpeakingPrompt task;
  private boolean submitted;
  private boolean recording;
  private boolean processing;
  private Thread recordThread;
  private volatile TargetDataLine activeMic;
  private String status = "Нажмите «Antworten (Aufnahme)» и говорите по-немецки.";
  private int statusColor = 0xFF9FB0D6;
  private String heard = "";
  private int lastScore = -1;

  public DeutschSpeakingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      CourseCatalog.Lesson lesson) {
    super("Deutsch · Sprechen", examId, mobEntityId, mobName, 0, targetScore, lesson);
    this.task = DeutschExamBank.speakingPromptForLesson(lesson, examId * 37L + 5L);
  }

  public DeutschSpeakingScreen(
      int examId, int mobEntityId, String mobName, int targetScore, CourseCatalog.Lesson lesson) {
    this(examId, mobEntityId, mobName, 1, targetScore, lesson);
  }

  @Override
  protected void init() {
    this.clearWidgets();
    int footerY = this.height - 30;
    this.addRenderableWidget(
        Button.builder(
                Component.literal(this.mobEntityId >= 0 ? "Aufgeben (-HP)" : "Abbrechen"),
                b -> this.onClose())
            .bounds(14, footerY, 110, 20)
            .build());
    String label =
        this.submitted
            ? "Schließen"
            : (this.processing ? "..." : (this.recording ? "Stopp" : "Antworten (Aufnahme)"));
    Button action =
        Button.builder(Component.literal(label), b -> this.onAction())
            .bounds(this.width - 14 - 170, footerY, 170, 20)
            .build();
    action.active = !this.processing;
    this.addRenderableWidget(action);
  }

  private void onAction() {
    if (this.submitted) {
      this.onClose();
    } else if (this.recording) {
      this.stopRecording();
    } else if (!this.processing) {
      this.startRecording();
    }
  }

  private void stopRecording() {
    if (!this.recording) {
      return;
    }
    this.recording = false;
    this.processing = true;
    this.status = "Обрабатываю ответ...";
    this.statusColor = 0xFF9FB0D6;
    this.init();
  }

  private void startRecording() {
    if (this.recording || this.processing || this.submitted) {
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    if (!Voice.ready("de")) {
      Voice.loadAsync(mc.gameDirectory.toPath(), "de");
      this.status =
          Voice.loading("de")
              ? "Немецкая модель речи загружается... повторите через пару секунд."
              : "Не удалось загрузить немецкую модель речи: " + String.valueOf(Voice.error("de"));
      this.statusColor = 0xFFFFD24A;
      this.init();
      return;
    }
    this.recording = true;
    this.processing = false;
    this.heard = "";
    this.lastScore = -1;
    this.status = "Слушаю... говорите по-немецки (до 25 сек, пауза завершает ответ).";
    this.statusColor = 0xFFB58CFF;
    this.init();
    this.recordThread =
        new Thread(
            () -> {
              TargetDataLine line = null;
              Voice.Recognizer recognizer = null;
              String result = "";
              String error = null;
              try {
                line = Mic.open(ClientConfig.mic);
                this.activeMic = line;
                line.start();
                recognizer = new Voice.Recognizer("de");
                List<Voice.Word> finals = new ArrayList<>();
                byte[] buf = new byte[640];
                long start = System.currentTimeMillis();
                long maxUntil = start + 25000L;
                long lastVoice = start;
                boolean spoke = false;
                String lastHeard = "";
                while (this.recording && System.currentTimeMillis() < maxUntil) {
                  int avail = line.available();
                  if (avail <= 0) {
                    Thread.sleep(20L);
                    continue;
                  }
                  int read = line.read(buf, 0, Math.min(buf.length, avail));
                  if (read <= 0) {
                    continue;
                  }
                  List<Voice.Word> got = recognizer.feed(buf, read);
                  if (got != null && !got.isEmpty()) {
                    boolean finalSegment = false;
                    for (Voice.Word word : got) {
                      if (!word.partial()) {
                        finalSegment = true;
                        break;
                      }
                    }
                    if (finalSegment) {
                      finals.addAll(got);
                    }
                    String heardNow = Voice.joinWords(got);
                    if (!heardNow.equals(lastHeard)) {
                      lastHeard = heardNow;
                      spoke = true;
                      lastVoice = System.currentTimeMillis();
                    }
                  }
                  if (spoke && System.currentTimeMillis() - lastVoice >= 2000L) {
                    break;
                  }
                }
                List<Voice.Word> tail = recognizer.flush();
                if (tail != null && !tail.isEmpty()) {
                  finals.addAll(tail);
                }
                result = Voice.joinWords(finals);
              } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
              } finally {
                if (recognizer != null) {
                  recognizer.close();
                }
                if (line != null) {
                  try {
                    line.stop();
                    line.close();
                  } catch (Exception ignored) {
                  }
                }
                if (this.activeMic == line) {
                  this.activeMic = null;
                }
              }
              String finalResult = result;
              String finalError = error;
              mc.execute(
                  () -> {
                    if (mc.screen == this) {
                      this.finishRecording(finalResult, finalError);
                    } else {
                      this.recording = false;
                      this.processing = false;
                    }
                  });
            },
            "Deutsch-Exam-Speaking");
    this.recordThread.setDaemon(true);
    this.recordThread.start();
  }

  private void finishRecording(String result, String error) {
    this.recording = false;
    this.processing = false;
    if (error != null) {
      this.status = "Ошибка микрофона: " + error;
      this.statusColor = 0xFFFF6666;
      this.init();
      return;
    }
    this.heard = result == null ? "" : result;
    if (this.heard.isBlank()) {
      this.lastScore = 0;
      this.status = "Ничего не услышано. Попробуйте ещё раз и говорите громче.";
      this.statusColor = 0xFFFFD24A;
      this.init();
      return;
    }
    int words = DeutschExamBank.countWords(this.heard);
    int score =
        DeutschExamBank.speakingScorePercent(
            this.heard, this.task.expectedKeywords(), this.task.minWords());
    this.lastScore = score;
    this.submitted = true;
    this.status = "Sprechen abgeschlossen!";
    this.statusColor = 0xFF66FF88;
    this.sendResult(score, this.task.title() + " · " + words + " Wörter");
    this.init();
  }

  @Override
  protected void cleanup() {
    this.recording = false;
    this.processing = false;
    TargetDataLine line = this.activeMic;
    if (line != null) {
      try {
        line.stop();
        line.close();
      } catch (Exception ignored) {
      }
    }
    if (this.recordThread != null) {
      this.recordThread.interrupt();
      this.recordThread = null;
    }
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.renderExamHeader(g, "Sprechen");
    int margin = 14;
    int top = 42;
    int bottom = this.height - 38;
    int panelW = Math.min(740, this.width - margin * 2);
    int px = (this.width - panelW) / 2;
    g.fill(px, top, px + panelW, bottom, 0xFF141A29);
    g.fill(px, top, px + panelW, top + 1, 0xFF33415C);
    int textW = panelW - 24;
    int y = top + 10;
    y = this.drawWrapped(g, "AUFGABE: " + this.task.title(), px + 12, y, textW, 0xFFFFD24A);
    y = this.drawWrapped(g, this.task.text(), px + 12, y, textW, 0xFFFFFFFF) + 4;
    y =
        this.drawWrapped(
                g,
                "Mindestens "
                    + this.task.minWords()
                    + " Wörter · freie Antwort auf Deutsch (kein Nachsprechen).",
                px + 12,
                y,
                textW,
                0xFF66E3FF)
            + 4;
    if (!this.task.tips().isEmpty()) {
      y = this.drawWrapped(g, "Tipps:", px + 12, y, textW, 0xFF9FB0D6);
      for (String tip : this.task.tips()) {
        y = this.drawWrapped(g, "• " + tip, px + 16, y, textW - 4, 0xFF9FB0D6);
      }
      y += 4;
    }
    if (this.submitted) {
      String line =
          "ERGEBNIS: "
              + this.resultScore
              + "% / Ziel "
              + this.targetScore
              + "% — "
              + (this.passed() ? "BESTANDEN!" : "NICHT BESTANDEN");
      g.fill(px + 8, y - 2, px + panelW - 8, y + 18, this.passed() ? 0xFF163D22 : 0xFF42191E);
      g.drawString(this.font, line, px + 12, y + 4, this.passed() ? 0xFF66FF88 : 0xFFFF6666, true);
      y += 28;
    }
    if (!this.status.isBlank()) {
      y = this.drawWrapped(g, this.status, px + 12, y, textW, this.statusColor) + 3;
    }
    if (!this.heard.isBlank()) {
      y = this.drawWrapped(g, "Услышано: " + this.heard, px + 12, y, textW, 0xFFE6EBF7) + 2;
    }
    if (this.lastScore >= 0) {
      y =
          this.drawWrapped(
              g,
              "Bewertung: " + this.lastScore + "% (Schlüsselideen + Sprechumfang)",
              px + 12,
              y,
              textW,
              this.lastScore >= this.targetScore ? 0xFF66FF88 : 0xFFFFD24A);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private int drawWrapped(GuiGraphics g, String text, int x, int y, int width, int color) {
    if (text == null || text.isBlank()) {
      return y;
    }
    for (FormattedCharSequence line :
        this.font.split(Component.literal(text), Math.max(20, width))) {
      g.drawString(this.font, line, x, y, color, false);
      y += 10;
    }
    return y;
  }
}
