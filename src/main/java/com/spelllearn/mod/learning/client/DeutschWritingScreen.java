package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** German program writing exam: a lesson-based writing task graded offline. */
public final class DeutschWritingScreen extends DeutschExamScreen {
  private final DeutschExamBank.WritingTask task;
  private MultiLineEditBox editor;
  private Button submitBtn;
  private boolean submitted;
  private String savedText = "";
  private int scroll;
  private int maxScroll;

  public DeutschWritingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      CourseCatalog.Lesson lesson) {
    super("Deutsch · Schreiben", examId, mobEntityId, mobName, 3, targetScore, lesson);
    this.task = DeutschExamBank.writingTaskForLesson(lesson, examId * 53L + 11L);
  }

  public DeutschWritingScreen(
      int examId, int mobEntityId, String mobName, int targetScore, CourseCatalog.Lesson lesson) {
    this(examId, mobEntityId, mobName, 1, targetScore, lesson);
  }

  @Override
  protected void init() {
    if (this.editor != null && !this.submitted) {
      this.savedText = this.editor.getValue();
    }
    this.clearWidgets();
    int margin = 14;
    int top = 42;
    int leftW = Math.max(210, (int) ((this.width - margin * 2) * 0.45));
    int rightX = margin + leftW + 10;
    int rightW = this.width - margin - rightX;
    int editorH = Math.max(120, this.height - top - 48);
    this.editor =
        new MultiLineEditBox(
            this.font,
            rightX,
            top,
            rightW,
            editorH,
            Component.literal("Schreiben Sie hier auf Deutsch..."),
            Component.literal("Aufsatz"));
    this.editor.setCharacterLimit(8000);
    this.editor.setValue(this.savedText);
    this.editor.active = !this.submitted;
    this.editor.visible = !this.submitted;
    this.addRenderableWidget(this.editor);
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
  }

  private void gradeAndSubmit() {
    String text = this.editor == null ? this.savedText : this.editor.getValue();
    this.savedText = text;
    int words = DeutschExamBank.countWords(text);
    if (words < 10) {
      return;
    }
    int score = DeutschExamBank.writingScorePercent(this.task, text);
    this.submitted = true;
    if (this.editor != null) {
      this.editor.active = false;
      this.editor.visible = false;
    }
    this.sendResult(score, this.task.topic() + " · " + words + " Wörter");
    if (this.submitBtn != null) {
      this.submitBtn.setMessage(Component.literal("Schließen"));
    }
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll + (delta > 0 ? -24 : 24)));
    return true;
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.renderExamHeader(g, "Schreiben");
    int margin = 14;
    int top = 42;
    int footerY = this.height - 34;
    int totalW = this.width - margin * 2;
    int leftW = Math.max(210, (int) (totalW * 0.45));
    int leftH = Math.max(100, footerY - top - 4);
    g.fill(margin, top, margin + leftW, top + leftH, 0xFF131826);
    g.fill(margin, top, margin + leftW, top + 1, 0xFF33415C);
    int textW = leftW - 18;
    g.enableScissor(margin + 2, top + 2, margin + leftW - 2, top + leftH - 2);
    int y = top + 8 - this.scroll;
    if (this.lesson != null) {
      String heading = this.task.topic().isBlank() ? this.lesson.title() : this.task.topic();
      y = this.drawWrapped(g, heading, margin + 9, y, textW, 0xFF66E3FF);
      if (!this.lesson.ruTitle().isBlank()) {
        y = this.drawWrapped(g, this.lesson.ruTitle(), margin + 9, y, textW, 0xFF9FB0D6);
      }
      if (!this.lesson.block().isBlank() || !this.lesson.book().isBlank()) {
        y =
            this.drawWrapped(
                    g,
                    (this.lesson.block() + " · " + this.lesson.book()).strip(),
                    margin + 9,
                    y,
                    textW,
                    0xFF9FB0D6)
                + 4;
      }
    }
    if (this.submitted) {
      String result =
          "ERGEBNIS: "
              + this.resultScore
              + "% / Ziel "
              + this.targetScore
              + "% — "
              + (this.passed() ? "BESTANDEN!" : "NICHT BESTANDEN");
      g.drawString(this.font, result, margin + 9, y, this.passed() ? 0xFF66FF88 : 0xFFFF6666, true);
      y += 16;
    } else {
      String kindLabel =
          "sentences".equalsIgnoreCase(this.task.kind())
              ? "Aufgabe (Sätze schreiben):"
              : "Aufgabe (Aufsatz / Text):";
      y = this.drawWrapped(g, kindLabel, margin + 9, y, textW, 0xFFFFD24A);
      y = this.drawWrapped(g, this.task.prompt(), margin + 9, y, textW, 0xFFFFFFFF) + 4;
      if (!this.task.requiredWords().isEmpty()) {
        y =
            this.drawWrapped(
                g,
                "Wörter aus der Lektion: " + String.join(", ", this.task.requiredWords()),
                margin + 9,
                y,
                textW,
                0xFF9FB0D6);
      }
    }
    int contentH = y + this.scroll - (top + 8);
    this.maxScroll = Math.max(0, contentH - (leftH - 22));
    this.scroll = Math.min(this.scroll, this.maxScroll);
    g.disableScissor();
    if (this.maxScroll > 0) {
      g.drawString(
          this.font, "Колесо мыши — прокрутка", margin + 9, top + leftH - 12, 0xFF7D8BA8, false);
    }
    String draft = this.editor != null ? this.editor.getValue() : this.savedText;
    int words = DeutschExamBank.countWords(draft);
    int goal = this.task.minWords();
    String counter = "Wörter: " + words + " / " + goal + "+";
    g.drawString(
        this.font,
        counter,
        this.width - margin - this.font.width(counter),
        footerY - 12,
        words >= goal ? 0xFF66FF88 : 0xFFFFCC44,
        false);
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
