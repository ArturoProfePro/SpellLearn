package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.content.CourseCatalog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * German lesson presentation shown when a mob triggers the lesson stage: the player reads the
 * explanation, vocabulary, transcript and speaking tips for the next curriculum topic, then
 * finishes the lesson to mark it as taught.
 */
public final class DeutschLessonScreen extends DeutschExamScreen {
  private boolean submitted;
  private int scroll;
  private int maxScroll;
  private Button doneBtn;

  public DeutschLessonScreen(
      int examId,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      CourseCatalog.Lesson lesson) {
    super("Deutsch · Lektion", examId, mobEntityId, mobName, 0, targetScore, lesson);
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
    this.doneBtn =
        Button.builder(
                Component.literal(this.submitted ? "Schließen" : "Lektion gelernt"),
                b -> {
                  if (this.submitted) {
                    this.onClose();
                  } else {
                    this.finishLesson();
                  }
                })
            .bounds(this.width - 14 - 150, footerY, 150, 20)
            .build();
    this.addRenderableWidget(this.doneBtn);
  }

  private void finishLesson() {
    if (this.submitted) {
      return;
    }
    this.submitted = true;
    String title = this.lesson == null ? "Lektion" : this.lesson.title();
    this.sendResult(100, title + " · Lektion gelernt");
    if (this.doneBtn != null) {
      this.doneBtn.setMessage(Component.literal("Schließen"));
    }
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    this.scroll = Mth.clamp(this.scroll + (delta > 0 ? -24 : 24), 0, this.maxScroll);
    return true;
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.renderExamHeader(g, "Lektion");
    int margin = 14;
    int top = 42;
    int bottom = this.height - 38;
    int panelW = Math.min(760, this.width - margin * 2);
    int px = (this.width - panelW) / 2;
    g.fill(px, top, px + panelW, bottom, 0xFF141A29);
    g.fill(px, top, px + panelW, top + 1, 0xFF33415C);
    int textW = panelW - 24;
    g.enableScissor(px + 2, top + 2, px + panelW - 2, bottom - 2);
    int y = top + 10 - this.scroll;
    if (this.lesson != null) {
      y = this.drawWrapped(g, this.lesson.title(), px + 12, y, textW, 0xFF66E3FF);
      if (!this.lesson.ruTitle().isBlank()) {
        y = this.drawWrapped(g, this.lesson.ruTitle(), px + 12, y, textW, 0xFF9FB0D6);
      }
      String meta =
          (this.lesson.block() + " · Woche " + this.lesson.week() + " · " + this.lesson.book())
              .strip();
      y = this.drawWrapped(g, meta, px + 12, y, textW, 0xFF9FB0D6) + 2;
      if (this.submitted) {
        y = this.drawResultBanner(g, px, panelW, y);
      }
      if (!this.lesson.overview().isBlank()) {
        y = this.drawWrapped(g, this.lesson.overview(), px + 12, y + 2, textW, 0xFFFFFFFF) + 5;
      }
      if (!this.lesson.goals().isEmpty()) {
        y = this.drawWrapped(g, "ZIELE", px + 12, y, textW, 0xFFFFD24A);
        for (String goal : this.lesson.goals()) {
          y = this.drawWrapped(g, "• " + goal, px + 16, y, textW - 4, 0xFFD6DCF0);
        }
        y += 6;
      }
      for (CourseCatalog.Section section : this.lesson.sections()) {
        String st = section.title();
        if (st.contains("Упражн") || st.contains("Ключи")) {
          continue;
        }
        y = this.drawWrapped(g, st.toUpperCase(), px + 12, y + 2, textW, 0xFFFFD24A) + 2;
        for (String line : section.lines()) {
          if (line == null || line.isBlank()) {
            y += 4;
            continue;
          }
          y = this.drawWrapped(g, line.strip(), px + 14, y, textW - 6, 0xFFE6EBF7);
        }
        y += 7;
      }
      if (!this.lesson.vocab().isEmpty()) {
        y = this.drawWrapped(g, "WORTSCHATZ", px + 12, y + 2, textW, 0xFFFFD24A) + 2;
        for (CourseCatalog.VocabItem item : this.lesson.vocab()) {
          y = this.drawWrapped(g, item.de() + " — " + item.ru(), px + 14, y, textW - 6, 0xFFFFFFFF);
          if (!item.example().isBlank()) {
            y = this.drawWrapped(g, "   " + item.example(), px + 14, y, textW - 6, 0xFF9FB0D6);
          }
        }
        y += 7;
      }
      CourseCatalog.ListeningExercise listening = this.lesson.listening();
      if (listening != null && !listening.transcript().isEmpty()) {
        y = this.drawWrapped(g, "HÖRTEXT", px + 12, y + 2, textW, 0xFFFFD24A) + 2;
        for (CourseCatalog.TranscriptLine line : listening.transcript()) {
          String text =
              line.speaker().isBlank() ? line.text() : line.speaker() + ": " + line.text();
          y = this.drawWrapped(g, text, px + 14, y, textW - 6, 0xFFE6EBF7);
        }
        y += 7;
      }
      if (!this.lesson.speaking().tips().isEmpty()) {
        y = this.drawWrapped(g, "SPRECHTIPPS", px + 12, y + 2, textW, 0xFFFFD24A);
        for (String tip : this.lesson.speaking().tips()) {
          y = this.drawWrapped(g, "• " + tip, px + 14, y, textW - 6, 0xFFD6DCF0);
        }
        y += 6;
      }
    }
    this.maxScroll = Math.max(0, y + this.scroll - top + 12 - (bottom - top - 12));
    this.scroll = Mth.clamp(this.scroll, 0, this.maxScroll);
    g.disableScissor();
    if (this.maxScroll > 0) {
      g.drawString(this.font, "Колесо мыши — прокрутка", px + 12, bottom - 11, 0xFF7D8BA8, false);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private int drawResultBanner(GuiGraphics g, int px, int panelW, int y) {
    String line =
        "LEKTION GELERNT · "
            + (this.lesson == null ? "" : this.lesson.id())
            + " · Weiter mit dem Test!";
    g.fill(px + 8, y - 2, px + panelW - 8, y + 18, 0xFF163D22);
    g.drawString(this.font, line, px + 12, y + 4, 0xFF66FF88, true);
    return y + 26;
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
