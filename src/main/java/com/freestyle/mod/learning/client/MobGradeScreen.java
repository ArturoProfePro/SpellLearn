package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.DefaultMobGrades;
import com.freestyle.mod.learning.api.MobGrade;
import com.freestyle.mod.learning.api.MobGradeCatalog;
import com.freestyle.mod.learning.api.MobRole;
import com.freestyle.mod.learning.api.ThreatGrade;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** RPG bestiary of mob roles and threat grades. Read-only; no entity behaviour is changed. */
public final class MobGradeScreen extends Screen {
  private static final DefaultMobGrades GRADES = new DefaultMobGrades();
  private static final int ROW_HEIGHT = 36;

  private int scroll;
  private int maxScroll;
  private int margin;

  public MobGradeScreen() {
    super(Component.literal("Mob Codex"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private void computeLayout() {
    this.margin = Math.max(16, Math.min(24, this.width / 32));
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.margin,
            this.height - 28,
            90,
            20,
            "Close [ESC]",
            b -> this.onClose(),
            LearningUi.RED,
            null));
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    if (this.maxScroll > 0) {
      this.scroll =
          Math.max(0, Math.min(this.maxScroll, this.scroll - (int) Math.round(delta * 30.0)));
      return true;
    }
    return super.mouseScrolled(mouseX, mouseY, delta);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    int x = this.margin;
    LearningUi.iconFrame(g, "minecraft:spyglass", x, 9, 26, LearningUi.CYAN, true);
    g.pose().pushPose();
    g.pose().translate(x + 34.0F, 11.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "BESTIARY · ROLE & THREAT", 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    g.drawString(
        this.font,
        "Know the power of every creature before you challenge it",
        x + 34,
        27,
        LearningUi.MUTED,
        false);

    List<MobGrade> grades = MobGradeCatalog.knownGrades(GRADES);
    int panelX = this.margin;
    int panelY = 48;
    int panelW = this.width - this.margin * 2;
    int panelH = Math.max(100, this.height - 48 - 36);
    LearningUi.panel(g, panelX, panelY, panelW, panelH, true);
    int contentTop = panelY + 28;
    int contentBottom = panelY + panelH - 8;
    int viewHeight = contentBottom - contentTop;

    int listX = panelX + 8;
    int listW = panelW - 26;
    int roleX = listX + Math.round(listW * 0.58F);
    int powerX = listX + listW - 58;
    g.drawString(this.font, "THREAT", listX + 8, panelY + 10, LearningUi.GOLD, true);
    g.drawString(this.font, "CREATURE", listX + 56, panelY + 10, LearningUi.GOLD, true);
    g.drawString(this.font, "ROLE", roleX, panelY + 10, LearningUi.GOLD, true);
    g.drawString(this.font, "POWER", powerX, panelY + 10, LearningUi.GOLD, true);
    LearningUi.divider(g, panelX + 8, panelY + 23, panelW - 16, LearningUi.GOLD_DARK);

    int totalHeight = grades.size() * ROW_HEIGHT + 4;
    this.maxScroll = Math.max(0, totalHeight - viewHeight);
    if (this.scroll > this.maxScroll) {
      this.scroll = this.maxScroll;
    }
    g.enableScissor(listX, contentTop, listX + listW, contentBottom);
    int y = contentTop - this.scroll;
    for (int i = 0; i < grades.size(); i++) {
      MobGrade grade = grades.get(i);
      int rowY = y + i * ROW_HEIGHT;
      if (rowY + ROW_HEIGHT >= contentTop && rowY <= contentBottom) {
        this.renderRow(g, grade, listX, rowY, listW, i);
      }
    }
    g.disableScissor();

    if (this.maxScroll > 0) {
      int trackX = panelX + panelW - 10;
      g.fill(trackX, contentTop, trackX + 4, contentBottom, 0xFF111827);
      int trackH = contentBottom - contentTop;
      int thumbH =
          Math.max(
              18, Math.round(trackH * (viewHeight / (float) Math.max(viewHeight, totalHeight))));
      int thumbY =
          contentTop + Math.round((trackH - thumbH) * (this.scroll / (float) this.maxScroll));
      g.fill(trackX, thumbY, trackX + 4, thumbY + thumbH, LearningUi.CYAN);
    }
    int count = grades.size();
    String footer = count + " creatures · wheel: scroll";
    g.drawString(
        this.font,
        footer,
        this.width - this.margin - this.font.width(footer),
        this.height - 23,
        LearningUi.MUTED,
        false);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderRow(GuiGraphics g, MobGrade grade, int x, int y, int w, int index) {
    int rowH = ROW_HEIGHT - 4;
    boolean boss = grade.boss();
    int threatColor = color(grade.threat());
    g.fill(x, y, x + w, y + rowH, boss ? 0xDD2A1A24 : (index % 2 == 0 ? 0xCC141C2E : 0xAA101625));
    LearningUi.border(g, x, y, w, rowH, boss ? LearningUi.RED : 0x553F4660);
    if (boss) {
      g.fill(x + 1, y + 5, x + 4, y + rowH - 5, LearningUi.RED);
    }
    String threat = grade.threat().name();
    int badgeW = 26;
    g.fill(x + 10, y + (rowH - 18) / 2, x + 10 + badgeW, y + (rowH - 18) / 2 + 18, 0xEE0B101C);
    LearningUi.border(g, x + 10, y + (rowH - 18) / 2, badgeW, 18, threatColor);
    g.drawCenteredString(this.font, threat, x + 10 + badgeW / 2, y + (rowH - 8) / 2, threatColor);
    int roleX = x + Math.round(w * 0.58F);
    int powerX = x + w - 58;
    String id = grade.mobId().replace("minecraft:", "");
    g.drawString(
        this.font,
        clip(id, Math.max(30, roleX - (x + 56) - 8)),
        x + 56,
        y + 6,
        LearningUi.TEXT,
        true);
    g.drawString(
        this.font,
        clip(String.join(" · ", grade.reasons()), w - 68),
        x + 56,
        y + 18,
        LearningUi.MUTED,
        false);
    g.drawString(
        this.font,
        clip(role(grade.role()), Math.max(20, powerX - roleX - 6)),
        roleX,
        y + 10,
        threatColor,
        false);
    g.drawString(
        this.font, Integer.toString(grade.powerScore()), powerX, y + 10, threatColor, true);
  }

  private static String role(MobRole role) {
    return role.name().toLowerCase(Locale.ROOT).replace('_', ' ');
  }

  private static int color(ThreatGrade grade) {
    return switch (grade) {
      case S -> 0xFFFF5555;
      case A -> 0xFFFFD166;
      case B -> 0xFF66E3FF;
      case C -> 0xFF9FB0D6;
      case D -> 0xFF77DD77;
    };
  }

  private String clip(String text, int maxWidth) {
    if (maxWidth <= 10 || this.font.width(text) <= maxWidth) {
      return text;
    }
    String suffix = "...";
    int end = text.length();
    while (end > 1 && this.font.width(text.substring(0, end) + suffix) > maxWidth) {
      end--;
    }
    return text.substring(0, end) + suffix;
  }
}
