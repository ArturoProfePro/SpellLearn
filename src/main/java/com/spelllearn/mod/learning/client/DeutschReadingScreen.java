package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * German reading test scoped to one learned lesson. Every question is answered by clicking the
 * right option: Richtig/Falsch comprehension statements or the correct word for a gap/correction
 * text from the Studienkolleg bank. Falls back to vocabulary MCQs only if the bank is unavailable.
 */
public final class DeutschReadingScreen extends DeutschExamScreen {
  private final DeutschExamBank.ReadingExam exam;
  private final List<DeutschExamBank.ChoiceQuestion> fallbackQuestions;
  private final Map<Integer, Integer> selected = new HashMap<>();
  private final List<OptionRect> optionHits = new ArrayList<>();
  private boolean submitted;
  private int correctCount;
  private int scroll;
  private int maxScroll;
  private Button submitBtn;

  public DeutschReadingScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      CourseCatalog.Lesson lesson) {
    super("Deutsch · Lesen", examId, mobEntityId, mobName, 1, targetScore, lesson);
    long seed = examId * 7919L + 17L;
    DeutschExamBank.ReadingExam picked = DeutschExamBank.readingExamForLesson(lesson, seed);
    if (picked != null && !picked.questions().isEmpty()) {
      this.exam = picked;
      this.fallbackQuestions = List.of();
    } else {
      this.exam = null;
      this.fallbackQuestions = DeutschExamBank.readingQuestions(lesson, seed);
    }
  }

  public DeutschReadingScreen(
      int examId, int mobEntityId, String mobName, int targetScore, CourseCatalog.Lesson lesson) {
    this(examId, mobEntityId, mobName, 1, targetScore, lesson);
  }

  private int questionCount() {
    return this.exam != null ? this.exam.questions().size() : this.fallbackQuestions.size();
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
    if (this.questionCount() == 0) {
      this.sendResult(0, "no German reading questions");
      this.submitted = true;
      if (this.submitBtn != null) {
        this.submitBtn.setMessage(Component.literal("Schließen"));
      }
      return;
    }
    int correct = 0;
    if (this.exam != null) {
      List<DeutschExamBank.ReadingQuestion> qs = this.exam.questions();
      for (int i = 0; i < qs.size(); i++) {
        Integer chosen = this.selected.get(i);
        if (chosen != null && chosen == qs.get(i).correctIndex()) {
          correct++;
        }
      }
    } else {
      for (int i = 0; i < this.fallbackQuestions.size(); i++) {
        Integer chosen = this.selected.get(i);
        if (chosen != null && chosen == this.fallbackQuestions.get(i).correctIndex()) {
          correct++;
        }
      }
    }
    this.correctCount = correct;
    int score = DeutschExamBank.percent(correct, this.questionCount());
    this.submitted = true;
    String title = this.exam != null ? this.exam.title() : this.lesson.title();
    this.sendResult(score, title + " · " + correct + "/" + this.questionCount() + " richtig");
    if (this.submitBtn != null) {
      this.submitBtn.setMessage(Component.literal("Schließen"));
    }
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    this.scroll = Mth.clamp(this.scroll + (delta > 0 ? -24 : 24), 0, Math.max(0, this.maxScroll));
    return true;
  }

  @Override
  public boolean mouseClicked(double mx, double my, int button) {
    if (!this.submitted && button == 0) {
      for (OptionRect r : this.optionHits) {
        if (mx >= r.x1 && mx <= r.x2 && my >= r.y1 && my <= r.y2) {
          this.selected.put(r.question, r.option);
          return true;
        }
      }
    }
    return super.mouseClicked(mx, my, button);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.renderExamHeader(g, "Lesen");
    int margin = 14;
    int top = 40;
    int bottom = this.height - 38;
    int panelW = Math.min(720, this.width - margin * 2);
    int px = (this.width - panelW) / 2;
    g.fill(px, top, px + panelW, bottom, 0xFF141A29);
    g.fill(px, top, px + panelW, top + 1, 0xFF33415C);
    int textW = panelW - 24;
    this.optionHits.clear();
    g.enableScissor(px + 2, top + 2, px + panelW - 2, bottom - 2);
    int y =
        this.exam != null
            ? this.renderBankExam(g, px, panelW, top, bottom, textW)
            : this.renderFallbackExam(g, px, panelW, top, bottom, textW);
    this.maxScroll = Math.max(0, y + this.scroll - top + 12 - (bottom - top - 12));
    this.scroll = Mth.clamp(this.scroll, 0, this.maxScroll);
    g.disableScissor();
    if (this.maxScroll > 0) {
      g.drawString(this.font, "Колесо мыши — прокрутка", px + 12, bottom - 11, 0xFF7D8BA8, false);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private int renderBankExam(GuiGraphics g, int px, int panelW, int top, int bottom, int textW) {
    DeutschExamBank.ReadingExam ex = this.exam;
    int y = top + 10 - this.scroll;
    y = this.drawWrapped(g, ex.title(), px + 12, y, textW, 0xFF66E3FF);
    y = this.drawWrapped(g, ex.level() + " · " + ex.format(), px + 12, y, textW, 0xFF9FB0D6) + 2;
    if (!ex.instructions().isBlank()) {
      y = this.drawWrapped(g, ex.instructions(), px + 12, y, textW, 0xFFFFD24A) + 4;
    }
    y = this.drawParagraphs(g, ex.text(), px + 12, y, textW, 0xFFFFFFFF) + 8;
    if (this.submitted) {
      y = this.drawResultBanner(g, px, panelW, y);
    }
    List<DeutschExamBank.ReadingQuestion> qs = ex.questions();
    for (int i = 0; i < qs.size(); i++) {
      DeutschExamBank.ReadingQuestion q = qs.get(i);
      String prompt = q.prompt().isBlank() ? "Frage " + (i + 1) : q.prompt();
      Integer chosen = this.selected.get(i);
      y =
          this.drawOptionBlock(
              g,
              px,
              panelW,
              top,
              bottom,
              textW,
              y,
              i,
              prompt,
              q.options(),
              q.correctIndex(),
              chosen);
      if (this.submitted) {
        String answerLine =
            (chosen != null && chosen == q.correctIndex() ? "✓ " : "✗ ")
                + "Richtig: "
                + q.options().get(q.correctIndex());
        y =
            this.drawWrapped(
                    g,
                    answerLine,
                    px + 14,
                    y,
                    textW - 10,
                    chosen != null && chosen == q.correctIndex() ? 0xFF55FF55 : 0xFFFF6666)
                + 1;
        if (!q.explanation().isBlank()) {
          y = this.drawWrapped(g, q.explanation(), px + 14, y, textW - 10, 0xFF9FB0D6) + 2;
        }
      }
      y += 7;
    }
    return y;
  }

  private int renderFallbackExam(
      GuiGraphics g, int px, int panelW, int top, int bottom, int textW) {
    int y = top + 10 - this.scroll;
    if (this.lesson != null) {
      String sub =
          this.lesson.title()
              + (this.lesson.ruTitle().isBlank() ? "" : " · " + this.lesson.ruTitle());
      y = this.drawWrapped(g, sub, px + 12, y, textW, 0xFF66E3FF) + 4;
    }
    if (this.submitted) {
      y = this.drawResultBanner(g, px, panelW, y);
    }
    if (this.fallbackQuestions.isEmpty()) {
      y = this.drawWrapped(g, "Keine Aufgaben geladen.", px + 12, y, textW, 0xFFFF6666);
    }
    for (int i = 0; i < this.fallbackQuestions.size(); i++) {
      DeutschExamBank.ChoiceQuestion q = this.fallbackQuestions.get(i);
      y =
          this.drawOptionBlock(
              g,
              px,
              panelW,
              top,
              bottom,
              textW,
              y,
              i,
              "Frage " + (i + 1) + ". " + q.prompt(),
              q.options(),
              q.correctIndex(),
              this.selected.get(i));
      y += 7;
    }
    return y;
  }

  private int drawResultBanner(GuiGraphics g, int px, int panelW, int y) {
    String resultLine =
        "ERGEBNIS: "
            + this.resultScore
            + "% / Ziel "
            + this.targetScore
            + "% — "
            + (this.passed() ? "BESTANDEN!" : "NICHT BESTANDEN")
            + " ("
            + this.correctCount
            + "/"
            + this.questionCount()
            + ")";
    g.fill(px + 8, y - 2, px + panelW - 8, y + 18, this.passed() ? 0xFF163D22 : 0xFF42191E);
    g.drawString(
        this.font, resultLine, px + 12, y + 4, this.passed() ? 0xFF66FF88 : 0xFFFF6666, true);
    return y + 28;
  }

  private int drawOptionBlock(
      GuiGraphics g,
      int px,
      int panelW,
      int top,
      int bottom,
      int textW,
      int y,
      int questionIndex,
      String prompt,
      List<String> options,
      int correctIndex,
      Integer chosen) {
    y = this.drawWrapped(g, prompt, px + 12, y + 2, textW, 0xFFFFFFFF) + 3;
    for (int j = 0; j < options.size(); j++) {
      String option = options.get(j);
      boolean sel = chosen != null && chosen == j;
      boolean isCorrect = j == correctIndex;
      int bg = sel ? 0xFF2B4C7E : 0xFF1E2538;
      int fg = sel ? 0xFFFFE169 : 0xFFD6DCF0;
      if (this.submitted && isCorrect) {
        bg = 0xFF1D4D2A;
        fg = 0xFF8CFF9E;
      } else if (this.submitted && sel) {
        bg = 0xFF4A1F24;
        fg = 0xFFFF8888;
      }
      String label = (sel ? "[●] " : "[ ] ") + (char) ('A' + j) + ") " + option;
      int startY = y;
      for (FormattedCharSequence line : this.font.split(Component.literal(label), textW - 14)) {
        if (y + 10 >= top && y <= bottom) {
          g.fill(px + 12, y - 1, px + panelW - 12, y + 11, bg);
          g.drawString(this.font, line, px + 16, y, fg, false);
        }
        y += 11;
      }
      if (!this.submitted) {
        int y1 = Math.max(top, startY - 1);
        int y2 = Math.min(bottom, y + 2);
        if (y2 > y1) {
          this.optionHits.add(new OptionRect(px + 12, y1, px + panelW - 12, y2, questionIndex, j));
        }
      }
      y += 3;
    }
    return y;
  }

  private int drawParagraphs(GuiGraphics g, String text, int x, int y, int width, int color) {
    if (text == null || text.isBlank()) {
      return y;
    }
    for (String paragraph : text.split("\n")) {
      if (paragraph.isBlank()) {
        y += 4;
        continue;
      }
      y = this.drawWrapped(g, paragraph, x, y, width, color);
    }
    return y;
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

  private record OptionRect(int x1, int y1, int x2, int y2, int question, int option) {}
}
