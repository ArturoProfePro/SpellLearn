package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.client.ClientConfig;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import com.spelllearn.mod.learning.core.SpeechMatch;
import com.spelllearn.mod.voice.Mic;
import com.spelllearn.mod.voice.Voice;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** German program speaking exam: Vosk (de) phrase checks from the lesson's speaking tasks. */
public final class DeutschSpeakingScreen extends DeutschExamScreen {
  private final CourseCatalog.SpeakingExercise exercise;
  private final int required;
  private final Set<Integer> matchedPhrases = new HashSet<>();
  private final List<Float> ratios = new ArrayList<>();
  private int phraseIndex;
  private boolean submitted;
  private boolean checking;
  private Thread checkThread;
  private volatile TargetDataLine activeMic;
  private String status = "Нажми «Sprechen prüfen» и произнеси фразу по-немецки.";
  private int statusColor = 0xFF9FB0D6;
  private String heard = "";
  private float lastMatch = -1F;

  public DeutschSpeakingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      CourseCatalog.Lesson lesson) {
    super("Deutsch · Sprechen", examId, mobEntityId, mobName, 0, targetScore, lesson);
    this.exercise = DeutschExamBank.pickSpeakingExercise(tier, examId * 37L + 5L, lesson);
    this.required = Math.min(3, Math.max(1, this.exercise.phrases().size()));
  }

  public DeutschSpeakingScreen(
      int examId, int mobEntityId, String mobName, int targetScore, CourseCatalog.Lesson lesson) {
    this(examId, mobEntityId, mobName, 1, targetScore, lesson);
  }

  private String currentPhrase() {
    if (this.exercise.phrases().isEmpty()) {
      return "";
    }
    return this.exercise.phrases().get(this.phraseIndex % this.exercise.phrases().size());
  }

  private String currentTitle() {
    if (!this.exercise.tasks().isEmpty()) {
      return this.exercise.tasks().get(0).title();
    }
    return this.lesson == null ? "Sprechen" : this.lesson.title();
  }

  private void advancePhrase() {
    int size = this.exercise.phrases().size();
    if (size == 0) {
      return;
    }
    for (int step = 1; step <= size; step++) {
      int candidate = (this.phraseIndex + step) % size;
      if (!this.matchedPhrases.contains(candidate)) {
        this.phraseIndex = candidate;
        return;
      }
    }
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
    Button checkBtn =
        Button.builder(
                Component.literal(this.submitted ? "Schließen" : "Sprechen prüfen"),
                b -> {
                  if (this.submitted) {
                    this.onClose();
                  } else {
                    this.startPhraseCheck();
                  }
                })
            .bounds(this.width - 14 - 130, footerY, 130, 20)
            .build();
    checkBtn.active = !this.checking;
    this.addRenderableWidget(checkBtn);
  }

  private void startPhraseCheck() {
    if (this.checking || this.submitted) {
      return;
    }
    String target = this.currentPhrase();
    if (target.isBlank()) {
      this.status = "В уроке нет фраз для произношения.";
      this.statusColor = 0xFFFF6666;
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    if (!Voice.ready("de")) {
      Voice.loadAsync(mc.gameDirectory.toPath(), "de");
      this.status =
          Voice.loading("de")
              ? "Немецкая модель речи загружается... повтори через пару секунд."
              : "Не удалось загрузить модель речи: " + String.valueOf(Voice.error("de"));
      this.statusColor = 0xFFFFD24A;
      return;
    }
    this.checking = true;
    this.heard = "";
    this.lastMatch = -1F;
    this.status = "Слушаю... произнеси фразу";
    this.statusColor = 0xFFB58CFF;
    this.init();
    this.checkThread =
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
                List<String> grammar = new ArrayList<>();
                for (String p : this.exercise.phrases()) {
                  grammar.addAll(Arrays.asList(p.split("\\s+")));
                }
                grammar.addAll(Arrays.asList(target.split("\\s+")));
                recognizer = new Voice.Recognizer("de", grammar);
                byte[] buf = new byte[640];
                List<Voice.Word> last = List.of();
                long until = System.currentTimeMillis() + 6000L;
                long quietUntil = -1L;
                boolean finalHeard = false;
                while (this.checking && System.currentTimeMillis() < until) {
                  if (quietUntil > 0 && System.currentTimeMillis() >= quietUntil) {
                    break;
                  }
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
                    last = got;
                    for (Voice.Word word : got) {
                      if (!word.partial()) {
                        finalHeard = true;
                        quietUntil = System.currentTimeMillis() + 500L;
                        break;
                      }
                    }
                  }
                }
                if (!finalHeard) {
                  List<Voice.Word> finalWords = recognizer.flush();
                  if (finalWords != null && !finalWords.isEmpty()) {
                    last = finalWords;
                  }
                }
                result = Voice.joinWords(last);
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
                      this.finishPhraseCheck(finalResult, finalError, target);
                    } else {
                      this.checking = false;
                    }
                  });
            },
            "Deutsch-Exam-Speaking");
    this.checkThread.setDaemon(true);
    this.checkThread.start();
  }

  private void finishPhraseCheck(String result, String error, String target) {
    this.checking = false;
    if (error != null) {
      this.status = "Ошибка микрофона: " + error;
      this.statusColor = 0xFFFF6666;
      this.init();
      return;
    }
    this.heard = result == null ? "" : result;
    if (this.heard.isBlank()) {
      this.lastMatch = 0F;
      this.status = "Ничего не услышал. Попробуй ещё раз.";
      this.statusColor = 0xFFFFD24A;
      this.init();
      return;
    }
    this.lastMatch = SpeechMatch.matchRatio(this.heard, target);
    if (this.lastMatch >= 0.65F) {
      this.matchedPhrases.add(this.phraseIndex % Math.max(1, this.exercise.phrases().size()));
      this.ratios.add(this.lastMatch);
      if (this.ratios.size() >= this.required) {
        int score = DeutschExamBank.speakingScorePercent(this.ratios, this.required);
        this.submitted = true;
        this.status = "Sprechen abgeschlossen!";
        this.statusColor = 0xFF66FF88;
        this.sendResult(score, this.currentTitle() + " · " + this.ratios.size() + " Phrasen");
      } else {
        this.status = "Erkannt (" + Math.round(this.lastMatch * 100F) + "%). Nächste Phrase.";
        this.statusColor = 0xFF66FF88;
        this.advancePhrase();
      }
    } else {
      this.status =
          "Совпадение "
              + Math.round(this.lastMatch * 100F)
              + "% (нужно 65%). Произнеси ещё раз чётче.";
      this.statusColor = 0xFFFFD24A;
    }
    this.init();
  }

  @Override
  protected void cleanup() {
    this.checking = false;
    TargetDataLine line = this.activeMic;
    if (line != null) {
      try {
        line.stop();
        line.close();
      } catch (Exception ignored) {
      }
    }
    if (this.checkThread != null) {
      this.checkThread.interrupt();
      this.checkThread = null;
    }
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.renderExamHeader(g, "Sprechen");
    int margin = 14;
    int top = 42;
    int bottom = this.height - 38;
    int panelW = Math.min(720, this.width - margin * 2);
    int px = (this.width - panelW) / 2;
    g.fill(px, top, px + panelW, bottom, 0xFF141A29);
    g.fill(px, top, px + panelW, top + 1, 0xFF33415C);
    int textW = panelW - 24;
    int y = top + 10;
    CourseCatalog.SpeakingTask task =
        this.exercise.tasks().isEmpty()
            ? new CourseCatalog.SpeakingTask("Sprechen", this.lesson.title())
            : this.exercise.tasks().get(0);
    y = drawWrapped(g, "AUFGABE: " + task.title(), px + 12, y, textW, 0xFFFFD24A);
    y = drawWrapped(g, task.text(), px + 12, y, textW, 0xFFFFFFFF) + 4;
    if (!this.exercise.tips().isEmpty()) {
      y = drawWrapped(g, "Tipps:", px + 12, y, textW, 0xFF9FB0D6);
      for (String tip : this.exercise.tips()) {
        y = drawWrapped(g, "• " + tip, px + 16, y, textW - 4, 0xFF9FB0D6);
      }
      y += 4;
    }
    y =
        drawWrapped(
                g,
                "Phrasen: "
                    + this.ratios.size()
                    + "/"
                    + this.required
                    + " · Aufgabe: "
                    + this.currentTitle(),
                px + 12,
                y,
                textW,
                0xFF66E3FF)
            + 6;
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
    } else if (!this.exercise.phrases().isEmpty()) {
      String phrase = this.currentPhrase();
      y = drawWrapped(g, "Sprich diese Phrase:", px + 12, y, textW, 0xFFFFD24A);
      y = drawWrapped(g, "„" + phrase + "“", px + 12, y + 2, textW, 0xFF8CFF9E) + 8;
      if (!this.status.isBlank()) {
        y = drawWrapped(g, this.status, px + 12, y, textW, this.statusColor) + 3;
      }
      if (!this.heard.isBlank()) {
        y = drawWrapped(g, "Услышано: " + this.heard, px + 12, y, textW, 0xFF9FB0D6);
      }
      if (this.lastMatch >= 0F) {
        y =
            drawWrapped(
                g,
                "Совпадение: " + Math.round(this.lastMatch * 100F) + "%",
                px + 12,
                y,
                textW,
                this.lastMatch >= 0.65F ? 0xFF66FF88 : 0xFFFFD24A);
      }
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
