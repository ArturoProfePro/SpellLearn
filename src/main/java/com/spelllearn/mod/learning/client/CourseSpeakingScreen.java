package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.audio.IeltsSpeechPlayback;
import com.spelllearn.mod.client.ClientConfig;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.core.SpeechMatch;
import com.spelllearn.mod.voice.Mic;
import com.spelllearn.mod.voice.Voice;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * German speaking trainer: prompts, model phrases, Vosk phrase check and mic recording/playback.
 */
public final class CourseSpeakingScreen extends Screen {
  private final CourseCatalog.Lesson lesson;
  private final CourseCatalog.SpeakingExercise exercise;

  private int taskIndex;
  private int phraseIndex;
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

  private LearningUi.RpgButton recordBtn;
  private LearningUi.RpgButton playRecBtn;
  private LearningUi.RpgButton checkBtn;
  private LearningUi.RpgButton prevTaskBtn;
  private LearningUi.RpgButton nextTaskBtn;
  private LearningUi.RpgButton prevPhraseBtn;
  private LearningUi.RpgButton nextPhraseBtn;

  private volatile boolean recording;
  private volatile boolean stopRequested;
  private volatile ByteArrayOutputStream recordBuffer;
  private volatile TargetDataLine activeMic;
  private Thread recordThread;
  private volatile boolean checking;
  private Thread checkThread;
  private byte[] recordedPcm;
  private IeltsSpeechPlayback playback;
  private double recordedSeconds;
  private String status = "";
  private int statusColor = LearningUi.MUTED;
  private String heard = "";
  private float match = -1.0F;

  public CourseSpeakingScreen(CourseCatalog.Lesson lesson) {
    super(Component.literal("Sprechen"));
    this.lesson = lesson;
    this.exercise = lesson.speaking();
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
    this.panelH = Math.max(110, this.height - this.panelY - 100);
    this.contentTop = this.panelY + 34;
    this.contentBottom = this.panelY + this.panelH - 8;
    this.contentW = Math.max(80, this.panelW - 34);
  }

  private CourseCatalog.SpeakingTask currentTask() {
    if (this.exercise.tasks().isEmpty()) {
      return new CourseCatalog.SpeakingTask("Sprechen", this.lesson.title());
    }
    return this.exercise.tasks().get(Math.floorMod(this.taskIndex, this.exercise.tasks().size()));
  }

  private String currentPhrase() {
    if (this.exercise.phrases().isEmpty()) {
      return "";
    }
    return this.exercise
        .phrases()
        .get(Math.floorMod(this.phraseIndex, this.exercise.phrases().size()));
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    int rowA = this.height - 84;
    int x = this.margin;
    this.prevTaskBtn =
        LearningUi.RpgButton.of(
            x,
            rowA,
            82,
            20,
            "< Задание",
            b -> {
              if (!this.busy()) {
                this.taskIndex =
                    Math.floorMod(this.taskIndex - 1, Math.max(1, this.exercise.tasks().size()));
                this.scroll = 0;
                this.init();
              }
            },
            LearningUi.GOLD,
            null);
    this.addRenderableWidget(this.prevTaskBtn);
    x += 86;
    this.nextTaskBtn =
        LearningUi.RpgButton.of(
            x,
            rowA,
            82,
            20,
            "Задание >",
            b -> {
              if (!this.busy()) {
                this.taskIndex =
                    Math.floorMod(this.taskIndex + 1, Math.max(1, this.exercise.tasks().size()));
                this.scroll = 0;
                this.init();
              }
            },
            LearningUi.GOLD,
            null);
    this.addRenderableWidget(this.nextTaskBtn);
    x += 86;
    this.prevPhraseBtn =
        LearningUi.RpgButton.of(
            x,
            rowA,
            62,
            20,
            "< Фраза",
            b -> {
              if (!this.busy()) {
                this.phraseIndex =
                    Math.floorMod(
                        this.phraseIndex - 1, Math.max(1, this.exercise.phrases().size()));
                this.heard = "";
                this.match = -1.0F;
                this.stopPlayback();
                this.rebuildLines();
              }
            },
            LearningUi.CYAN,
            null);
    this.addRenderableWidget(this.prevPhraseBtn);
    x += 66;
    this.nextPhraseBtn =
        LearningUi.RpgButton.of(
            x,
            rowA,
            62,
            20,
            "Фраза >",
            b -> {
              if (!this.busy()) {
                this.phraseIndex =
                    Math.floorMod(
                        this.phraseIndex + 1, Math.max(1, this.exercise.phrases().size()));
                this.heard = "";
                this.match = -1.0F;
                this.stopPlayback();
                this.rebuildLines();
              }
            },
            LearningUi.CYAN,
            null);
    this.addRenderableWidget(this.nextPhraseBtn);
    x += 66;
    this.recordBtn =
        LearningUi.RpgButton.of(
            x,
            rowA,
            104,
            20,
            "Записать",
            b -> {
              if (this.recording) {
                this.stopRequested = true;
                this.status = "Останавливаю запись...";
                this.statusColor = LearningUi.GOLD;
                this.rebuildLines();
              } else if (!this.checking) {
                this.startRecording();
              }
            },
            LearningUi.RED,
            "minecraft:bell");
    this.addRenderableWidget(this.recordBtn);

    int rowB = this.height - 56;
    this.playRecBtn =
        LearningUi.RpgButton.of(
            this.margin,
            rowB,
            108,
            20,
            "Играть запись",
            b -> {
              if (this.recordedPcm == null || this.playback == null) {
                this.status = "Сначала запишите ответ.";
                this.statusColor = LearningUi.GOLD;
                this.rebuildLines();
                return;
              }
              this.playback.togglePause();
            },
            LearningUi.GREEN,
            null);
    this.addRenderableWidget(this.playRecBtn);
    this.checkBtn =
        LearningUi.RpgButton.of(
            this.margin + 112,
            rowB,
            128,
            20,
            "Проверить речь",
            b -> this.startPhraseCheck(),
            LearningUi.PURPLE,
            null);
    this.addRenderableWidget(this.checkBtn);
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.margin + 244,
            rowB,
            84,
            20,
            "← К курсу",
            b -> this.onClose(),
            LearningUi.RED,
            null));
    this.rebuildLines();
  }

  private boolean busy() {
    return this.recording || this.checking;
  }

  private void stopPlayback() {
    if (this.playback != null) {
      if (this.playback.isPlaying()) {
        this.playback.togglePause();
      }
    }
  }

  private void startRecording() {
    this.stopPlayback();
    this.recordedPcm = null;
    this.recordedSeconds = 0.0;
    this.recording = true;
    this.stopRequested = false;
    this.heard = "";
    this.match = -1.0F;
    this.status = "Идёт запись... говорите!";
    this.statusColor = LearningUi.GOLD;
    this.rebuildLines();
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    this.recordBuffer = buffer;
    Minecraft mc = Minecraft.getInstance();
    this.recordThread =
        new Thread(
            () -> {
              TargetDataLine line = null;
              String error = null;
              long start = System.currentTimeMillis();
              try {
                line = Mic.open(ClientConfig.mic);
                this.activeMic = line;
                line.start();
                byte[] buf = new byte[640];
                long until = start + 60_000L;
                while (!this.stopRequested && System.currentTimeMillis() < until) {
                  int avail = line.available();
                  if (avail <= 0) {
                    Thread.sleep(15L);
                    continue;
                  }
                  int read = line.read(buf, 0, Math.min(buf.length, avail));
                  if (read > 0) {
                    buffer.write(buf, 0, read);
                  }
                }
              } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
              } finally {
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
              String finalError = error;
              long elapsed = System.currentTimeMillis() - start;
              mc.execute(
                  () -> {
                    if (mc.screen == this) {
                      this.finishRecording(finalError, elapsed);
                    } else {
                      this.recording = false;
                    }
                  });
            },
            "Course-Speaking-Record");
    this.recordThread.setDaemon(true);
    this.recordThread.start();
  }

  private void finishRecording(String error, long elapsedMs) {
    this.recording = false;
    this.stopRequested = false;
    if (error != null) {
      this.status = "Ошибка микрофона: " + error;
      this.statusColor = LearningUi.RED;
      this.rebuildLines();
      return;
    }
    byte[] pcm = this.recordBuffer == null ? new byte[0] : this.recordBuffer.toByteArray();
    if (pcm.length < 320) {
      this.status = "Слишком короткая запись. Попробуйте ещё раз.";
      this.statusColor = LearningUi.GOLD;
      this.rebuildLines();
      return;
    }
    if (this.playback != null) {
      this.playback.close();
    }
    this.recordedPcm = pcm;
    this.recordedSeconds = pcm.length / 32000.0;
    this.playback = new IeltsSpeechPlayback(pcm, List.of());
    this.status =
        String.format("Записано %.1f сек. Нажмите «Играть запись».", this.recordedSeconds);
    this.statusColor = LearningUi.GREEN;
    this.rebuildLines();
  }

  private void startPhraseCheck() {
    if (this.busy()) {
      return;
    }
    String phrase = this.currentPhrase();
    if (phrase.isBlank()) {
      this.status = "Нет фразы для проверки.";
      this.statusColor = LearningUi.RED;
      this.rebuildLines();
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    if (!Voice.ready("de")) {
      Voice.loadAsync(mc.gameDirectory.toPath(), "de");
      this.status =
          Voice.loading("de")
              ? "Модель немецкой речи загружается... повторите через пару секунд."
              : "Не удалось загрузить модель речи: " + String.valueOf(Voice.error("de"));
      this.statusColor = LearningUi.GOLD;
      this.rebuildLines();
      return;
    }
    this.stopPlayback();
    this.checking = true;
    this.heard = "";
    this.match = -1.0F;
    this.status = "Слушаю... произнесите фразу";
    this.statusColor = LearningUi.PURPLE;
    this.rebuildLines();
    String target = phrase;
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
                long until = System.currentTimeMillis() + 5500L;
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
            "Course-Speaking-Check");
    this.checkThread.setDaemon(true);
    this.checkThread.start();
  }

  private void finishPhraseCheck(String result, String error, String target) {
    this.checking = false;
    if (error != null) {
      this.status = "Ошибка микрофона: " + error;
      this.statusColor = LearningUi.RED;
      this.rebuildLines();
      return;
    }
    this.heard = result;
    if (result == null || result.isBlank()) {
      this.match = 0.0F;
      this.status = "Ничего не услышал. Попробуйте громче и ближе к микрофону.";
      this.statusColor = LearningUi.GOLD;
      this.rebuildLines();
      return;
    }
    this.match = SpeechMatch.matchRatio(result, target);
    int pct = Math.round(this.match * 100.0F);
    this.status = "Совпадение: " + pct + "%";
    this.statusColor = this.match >= 0.65F ? LearningUi.GREEN : LearningUi.GOLD;
    this.rebuildLines();
  }

  private void cleanupThreads() {
    this.stopRequested = true;
    this.checking = false;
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
    if (this.checkThread != null) {
      this.checkThread.interrupt();
      this.checkThread = null;
    }
    if (this.playback != null) {
      this.playback.close();
    }
  }

  @Override
  public void removed() {
    this.cleanupThreads();
    super.removed();
  }

  @Override
  public void onClose() {
    this.cleanupThreads();
    if (this.minecraft != null) {
      this.minecraft.setScreen(new CourseScreen(this.lesson.id()));
    }
  }

  private void rebuildLines() {
    List<Line> out = new ArrayList<>();
    CourseCatalog.SpeakingTask task = this.currentTask();
    this.addWrapped(
        out,
        "ЗАДАНИЕ "
            + (this.taskIndex + 1)
            + "/"
            + Math.max(1, this.exercise.tasks().size())
            + " · "
            + task.title(),
        LearningUi.GOLD,
        this.contentW);
    this.addWrapped(out, task.text(), LearningUi.TEXT, this.contentW);
    out.add(Line.blank(5));
    if (!this.exercise.tips().isEmpty()) {
      this.addWrapped(out, "СОВЕТЫ", LearningUi.GOLD_DARK, this.contentW);
      for (String tip : this.exercise.tips()) {
        this.addWrapped(out, "• " + tip, LearningUi.MUTED, this.contentW);
      }
      out.add(Line.blank(5));
    }
    String phrase = this.currentPhrase();
    this.addWrapped(
        out,
        "ФРАЗА ДЛЯ ПРОИЗНОШЕНИЯ · "
            + (this.phraseIndex + 1)
            + "/"
            + Math.max(1, this.exercise.phrases().size()),
        LearningUi.GOLD,
        this.contentW);
    if (!phrase.isBlank()) {
      this.addWrapped(out, phrase, LearningUi.CYAN, this.contentW);
    }
    out.add(Line.blank(5));
    if (!this.status.isBlank()) {
      this.addWrapped(out, this.status, this.statusColor, this.contentW);
    }
    if (!this.heard.isBlank()) {
      this.addWrapped(out, "Услышано: " + this.heard, LearningUi.MUTED, this.contentW);
    }
    if (this.match >= 0.0F) {
      this.addWrapped(
          out,
          "Совпадение: " + Math.round(this.match * 100.0F) + "%",
          this.match >= 0.65F ? LearningUi.GREEN : LearningUi.GOLD,
          this.contentW);
    }
    if (this.recordedPcm != null && !this.recording) {
      this.addWrapped(
          out,
          String.format("Запись готова: %.1f сек.", this.recordedSeconds),
          LearningUi.GREEN,
          this.contentW);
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
      out.add(new Line(seq, color, 10));
    }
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
    LearningUi.iconFrame(g, "minecraft:bell", x, 9, 26, LearningUi.GREEN, true);
    g.pose().pushPose();
    g.pose().translate(x + 34.0F, 10.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "SPRECHEN", 0, 0, LearningUi.GOLD, true);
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
    LearningUi.badge(g, this.font, this.width - this.margin - bw, 14, badge, LearningUi.GREEN);

    LearningUi.panel(g, this.panelX, this.panelY, this.panelW, this.panelH, true);
    LearningUi.iconFrame(
        g, "minecraft:goat_horn", this.panelX + 10, this.panelY + 8, 20, LearningUi.GOLD, false);
    this.drawScaled(
        g,
        "Sprechen · " + this.lesson.title(),
        this.panelX + 36,
        this.panelY + 12,
        this.panelW - 48,
        LearningUi.GOLD,
        true);
    String mode = this.recording ? "● REC" : (this.checking ? "● VOSK" : "Vosk · запись");
    int mw = LearningUi.badgeWidth(this.font, mode);
    LearningUi.badge(
        g,
        this.font,
        this.panelX + this.panelW - mw - 10,
        this.panelY + 10,
        mode,
        this.recording ? LearningUi.RED : (this.checking ? LearningUi.PURPLE : LearningUi.CYAN));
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
      g.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, LearningUi.GREEN);
    }

    if (this.recordBtn != null) {
      this.recordBtn.setMessage(Component.literal(this.recording ? "■ Стоп" : "● Записать"));
      this.recordBtn.active = !this.checking;
    }
    if (this.playRecBtn != null) {
      boolean playing = this.playback != null && this.playback.isPlaying();
      this.playRecBtn.setMessage(Component.literal(playing ? "Пауза" : "Играть запись"));
      this.playRecBtn.active = this.recordedPcm != null && !this.recording;
    }
    if (this.checkBtn != null) {
      this.checkBtn.setMessage(Component.literal(this.checking ? "Слушаю..." : "Проверить речь"));
      this.checkBtn.active = !this.busy();
    }
    boolean nav = !this.busy();
    if (this.prevTaskBtn != null) {
      this.prevTaskBtn.active = nav;
    }
    if (this.nextTaskBtn != null) {
      this.nextTaskBtn.active = nav;
    }
    if (this.prevPhraseBtn != null) {
      this.prevPhraseBtn.active = nav;
    }
    if (this.nextPhraseBtn != null) {
      this.nextPhraseBtn.active = nav;
    }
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

  private record Line(FormattedCharSequence text, int color, int height) {
    static Line blank(int height) {
      return new Line(null, 0, height);
    }
  }
}
