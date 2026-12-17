package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * German reading/grammar exam. Mob exams use the Studienkolleg bank (gap-fill texts from the 100
 * original tests); if the bank is unavailable it falls back to vocabulary MCQs from the lesson.
 */
public final class DeutschReadingScreen extends DeutschExamScreen {
  private final DeutschExamBank.ReadingExam exam;
  private final List<DeutschExamBank.ChoiceQuestion> questions;
  private final Map<Integer, Integer> selected = new HashMap<>();
  private final List<OptionRect> optionHits = new ArrayList<>();
  private final Map<Integer, String> drafts = new HashMap<>();
  private final Map<Integer, EditBox> inputs = new HashMap<>();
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
    this.exam = DeutschExamBank.pickReading(tier, seed);
    this.questions = this.exam == null ? DeutschExamBank.readingQuestions(lesson, seed) : List.of();
  }

  public DeutschReadingScreen(
      int examId, int mobEntityId, String mobName, int targetScore, CourseCatalog.Lesson lesson) {
    this(examId, mobEntityId, mobName, 1, targetScore, lesson);
  }

  @Override
  protected void init() {
    for (Map.Entry<Integer, EditBox> e : this.inputs.entrySet()) {
      this.drafts.put(e.getKey(), e.getValue().getValue());
    }
    this.clearWidgets();
    this.inputs.clear();
    if (this.exam != null) {
      List<DeutschExamBank.ReadingQuestion> qs = this.exam.questions();
      for (int i = 0; i < qs.size(); i++) {
        EditBox box = new EditBox(this.font, 0, -100, 260, 16, Component.literal("Antwort"));
        box.setMaxLength(160);
        box.setValue(this.drafts.getOrDefault(i, ""));
        box.setEditable(!this.submitted);
        this.addRenderableWidget(box);
        this.inputs.put(i, box);
      }
    }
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
    if (this.exam != null) {
      this.gradeGapExam();
      return;
    }
    if (this.questions.isEmpty()) {
      this.sendResult(0, "no German reading questions");
      this.submitted = true;
      if (this.submitBtn != null) {
        this.submitBtn.setMessage(Component.literal("Schließen"));
      }
      return;
    }
    int correct = 0;
    for (int i = 0; i < this.questions.size(); i++) {
      Integer chosen = this.selected.get(i);
      if (chosen != null && chosen == this.questions.get(i).correctIndex()) {
        correct++;
      }
    }
    this.correctCount = correct;
    int score = DeutschExamBank.percent(correct, this.questions.size());
    this.submitted = true;
    this.sendResult(
        score, this.lesson.title() + " · " + correct + "/" + this.questions.size() + " richtig");
    if (this.submitBtn != null) {
      this.submitBtn.setMessage(Component.literal("Schließen"));
    }
  }

  private void gradeGapExam() {
    List<DeutschExamBank.ReadingQuestion> qs = this.exam.questions();
    if (qs.isEmpty()) {
      this.sendResult(0, "no German reading questions");
      this.submitted = true;
      return;
    }
    for (Map.Entry<Integer, EditBox> e : this.inputs.entrySet()) {
      this.drafts.put(e.getKey(), e.getValue().getValue());
    }
    int correct = 0;
    for (int i = 0; i < qs.size(); i++) {
      if (DeutschExamBank.matchesListeningAnswer(
          this.drafts.getOrDefault(i, ""), qs.get(i).answer())) {
        correct++;
      }
    }
    this.correctCount = correct;
    int score = DeutschExamBank.percent(correct, qs.size());
    this.submitted = true;
    for (EditBox box : this.inputs.values()) {
      box.setEditable(false);
      box.setVisible(false);
    }
    this.sendResult(score, this.exam.title() + " · " + correct + "/" + qs.size() + " richtig");
    if (this.submitBtn != null) {
      this.submitBtn.setMessage(Component.literal("Schließen"));
    }
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    this.scroll = Mth.clamp(this.scroll + (delta > 0 ? -24 : 24), 0, this.maxScroll);
    return true;
  }

  @Override
  public boolean mouseClicked(double mx, double my, int button) {
    if (!this.submitted && this.exam == null && button == 0) {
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
    int y;
    if (this.exam != null) {
      y = this.renderGapExam(g, px, panelW, top, bottom, textW);
    } else {
      y = this.renderMcqExam(g, px, panelW, top, bottom, textW);
    }
    int total = y + this.scroll - top;
    this.maxScroll = Math.max(0, total - (bottom - top) + 16);
    g.disableScissor();
    super.render(g, mouseX, mouseY, partialTick);
  }

  private int renderGapExam(GuiGraphics g, int px, int panelW, int top, int bottom, int textW) {
    DeutschExamBank.ReadingExam ex = this.exam;
    int y = top + 10 - this.scroll;
    y = this.drawWrapped(g, ex.title(), px + 12, y, textW, 0xFF66E3FF);
    y = this.drawWrapped(g, ex.level() + " · " + ex.format(), px + 12, y, textW, 0xFF9FB0D6) + 2;
    if (!ex.instructions().isBlank()) {
      y = this.drawWrapped(g, ex.instructions(), px + 12, y, textW, 0xFFFFD24A) + 4;
    }
    y = this.drawParagraphs(g, ex.text(), px + 12, y, textW, 0xFFFFFFFF) + 8;
    if (this.submitted) {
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
              + ex.questions().size()
              + ")";
      g.fill(px + 8, y - 2, px + panelW - 8, y + 18, this.passed() ? 0xFF163D22 : 0xFF42191E);
      g.drawString(
          this.font, resultLine, px + 12, y + 4, this.passed() ? 0xFF66FF88 : 0xFFFF6666, true);
      y += 28;
    }
    String prefix =
        "correction".equalsIgnoreCase(ex.kind())
            ? "Fehler korrigieren — schreiben Sie das richtige Wort:"
            : "Lücken — ergänzen Sie das fehlende Wort:";
    y = this.drawWrapped(g, prefix, px + 12, y, textW, 0xFFFFD24A) + 3;
    List<DeutschExamBank.ReadingQuestion> qs = ex.questions();
    for (int i = 0; i < qs.size(); i++) {
      DeutschExamBank.ReadingQuestion q = qs.get(i);
      y = this.drawWrapped(g, "(" + q.number() + ")", px + 12, y, textW, 0xFFFFFFFF) + 2;
      EditBox box = this.inputs.get(i);
      boolean visible = y >= top + 2 && y + 18 <= bottom - 2;
      if (box != null) {
        box.setX(px + 14);
        box.setY(y);
        box.setWidth(Math.min(300, textW - 20));
        box.setVisible(visible && !this.submitted);
      }
      y += 20;
      if (this.submitted) {
        String draft = this.drafts.getOrDefault(i, "");
        boolean ok = DeutschExamBank.matchesListeningAnswer(draft, q.answer());
        String line;
        if (!q.wrong().isBlank()) {
          line = (ok ? "✓ " : "✗ ") + "falsch: " + q.wrong() + " → richtig: " + q.answer();
        } else {
          line = (ok ? "✓ richtig: " : "✗ richtig: ") + q.answer();
        }
        y = this.drawWrapped(g, line, px + 14, y, textW - 10, ok ? 0xFF55FF55 : 0xFFFF6666) + 1;
        if (!q.explanation().isBlank()) {
          y = this.drawWrapped(g, q.explanation(), px + 14, y, textW - 10, 0xFF9FB0D6) + 2;
        }
      }
      y += 4;
    }
    return y;
  }

  private int renderMcqExam(GuiGraphics g, int px, int panelW, int top, int bottom, int textW) {
    int y = top + 10 - this.scroll;
    if (this.lesson != null) {
      String sub =
          this.lesson.title()
              + (this.lesson.ruTitle().isBlank() ? "" : " · " + this.lesson.ruTitle())
              + (this.lesson.book().isBlank() ? "" : " · " + this.lesson.block());
      y = this.drawWrapped(g, sub, px + 12, y, textW, 0xFF66E3FF);
      y = this.drawWrapped(g, this.lesson.overview(), px + 12, y + 2, textW, 0xFF9FB0D6) + 8;
      if (!this.lesson.goals().isEmpty()) {
        y = this.drawWrapped(g, "Ziele:", px + 12, y, textW, 0xFFFFD24A);
        for (String goal : this.lesson.goals()) {
          y = this.drawWrapped(g, "• " + goal, px + 16, y, textW - 4, 0xFFD6DCF0);
        }
        y += 8;
      }
    }
    if (this.submitted) {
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
              + this.questions.size()
              + ")";
      g.fill(px + 8, y - 2, px + panelW - 8, y + 18, this.passed() ? 0xFF163D22 : 0xFF42191E);
      g.drawString(
          this.font, resultLine, px + 12, y + 4, this.passed() ? 0xFF66FF88 : 0xFFFF6666, true);
      y += 28;
    }
    if (this.questions.isEmpty()) {
      y = this.drawWrapped(g, "Keine Aufgaben geladen.", px + 12, y, textW, 0xFFFF6666);
    }
    for (int i = 0; i < this.questions.size(); i++) {
      DeutschExamBank.ChoiceQuestion q = this.questions.get(i);
      y =
          this.drawWrapped(
                  g, "Frage " + (i + 1) + ". " + q.prompt(), px + 12, y + 2, textW, 0xFFFFFFFF)
              + 3;
      Integer chosen = this.selected.get(i);
      for (int j = 0; j < q.options().size(); j++) {
        String option = q.options().get(j);
        boolean sel = chosen != null && chosen == j;
        boolean isCorrect = j == q.correctIndex();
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
          int lineH = 10;
          if (y + lineH >= top && y <= bottom) {
            g.fill(px + 12, y - 1, px + panelW - 12, y + lineH + 1, bg);
            g.drawString(this.font, line, px + 16, y, fg, false);
          }
          y += lineH + 1;
        }
        if (!this.submitted) {
          int y1 = Math.max(top, startY - 1);
          int y2 = Math.min(bottom, y + 2);
          if (y2 > y1) {
            this.optionHits.add(new OptionRect(px + 12, y1, px + panelW - 12, y2, i, j));
          }
        }
        y += 3;
      }
      y += 6;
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
