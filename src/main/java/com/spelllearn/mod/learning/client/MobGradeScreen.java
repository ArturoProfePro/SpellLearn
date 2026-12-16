package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.learning.api.DefaultMobGrades;
import com.spelllearn.mod.learning.api.MobGrade;
import com.spelllearn.mod.learning.api.MobRole;
import com.spelllearn.mod.learning.api.ThreatGrade;
import com.spelllearn.mod.learning.net.LearningNet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/**
 * Bestiary of every registered mob. Shows server-authoritative exam progress and how many exams
 * remain before the player fully masters each mob type. Read-only: no entity behaviour changes.
 */
public final class MobGradeScreen extends Screen {
  private static final DefaultMobGrades GRADES = new DefaultMobGrades();
  private static final int ROW_HEIGHT = 36;

  private int scroll;
  private int maxScroll;
  private int margin;

  public MobGradeScreen() {
    super(Component.literal("Bestiary"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  public void refresh() {
    this.init();
  }

  private void computeLayout() {
    this.margin = Math.max(10, Math.min(24, this.width / 32));
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    int closeW = this.width < 420 ? 78 : 90;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.margin,
            this.height - 28,
            closeW,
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
    List<LearningNet.BestiaryEntry> entries = LearningClient.bestiary();
    int totalLeft = 0;
    for (LearningNet.BestiaryEntry entry : entries) {
      totalLeft += entry.remaining();
    }

    int x = this.margin;
    LearningUi.iconFrame(g, "minecraft:spyglass", x, 9, 26, LearningUi.CYAN, true);
    g.pose().pushPose();
    g.pose().translate(x + 34.0F, 11.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "BESTIARY · ALL MOBS", 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    String badge = "EXAMS LEFT: " + totalLeft;
    int bw = LearningUi.badgeWidth(this.font, badge);
    int badgeX = this.width - this.margin - bw;
    LearningUi.badge(
        g, this.font, badgeX, 15, badge, totalLeft == 0 ? LearningUi.GREEN : LearningUi.CYAN);
    int subtitleX = x + 34;
    this.drawScaled(
        g,
        "All registered mobs · exams left to defeat each one completely",
        subtitleX,
        27,
        Math.max(40, badgeX - 8 - subtitleX),
        LearningUi.MUTED,
        false);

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
    int roleX = listX + Math.round(listW * 0.56F);
    int examW = this.width < 600 ? 86 : 120;
    int examX = listX + listW - examW;
    g.drawString(this.font, "THREAT", listX + 8, panelY + 10, LearningUi.GOLD, true);
    g.drawString(this.font, "CREATURE", listX + 54, panelY + 10, LearningUi.GOLD, true);
    g.drawString(this.font, "ROLE", roleX, panelY + 10, LearningUi.GOLD, true);
    g.drawString(this.font, "EXAMS", examX, panelY + 10, LearningUi.GOLD, true);
    LearningUi.divider(g, panelX + 8, panelY + 23, panelW - 16, LearningUi.GOLD_DARK);

    if (entries.isEmpty()) {
      g.drawCenteredString(
          this.font,
          "Loading bestiary from server...",
          panelX + panelW / 2,
          panelY + panelH / 2 - 4,
          LearningUi.MUTED);
    } else {
      int totalHeight = entries.size() * ROW_HEIGHT + 4;
      this.maxScroll = Math.max(0, totalHeight - viewHeight);
      if (this.scroll > this.maxScroll) {
        this.scroll = this.maxScroll;
      }
      g.enableScissor(listX, contentTop, listX + listW, contentBottom);
      int y = contentTop - this.scroll;
      for (int i = 0; i < entries.size(); i++) {
        int rowY = y + i * ROW_HEIGHT;
        if (rowY + ROW_HEIGHT >= contentTop && rowY <= contentBottom) {
          this.renderRow(g, entries.get(i), listX, rowY, listW, i, roleX, examX, examW);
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
    }

    String footer = entries.size() + " mobs · " + totalLeft + " exams left · wheel: scroll";
    int footerMax = Math.max(40, this.width - 2 * this.margin - 102);
    this.drawRightScaled(
        g, footer, this.width - this.margin, this.height - 23, footerMax, LearningUi.MUTED);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderRow(
      GuiGraphics g,
      LearningNet.BestiaryEntry entry,
      int x,
      int y,
      int w,
      int index,
      int roleX,
      int examX,
      int examW) {
    MobGrade grade = GRADES.grade(entry.mobId(), entry.tier(), entry.hostile());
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
    int badgeY = y + (rowH - 18) / 2;
    g.fill(x + 10, badgeY, x + 10 + badgeW, badgeY + 18, 0xEE0B101C);
    LearningUi.border(g, x + 10, badgeY, badgeW, 18, threatColor);
    g.drawCenteredString(this.font, threat, x + 10 + badgeW / 2, y + (rowH - 8) / 2, threatColor);

    int nameX = x + 54;
    int creatureW = Math.max(40, roleX - nameX - 6);
    this.drawScaled(g, mobName(entry.mobId()), nameX, y + 5, creatureW, LearningUi.TEXT, true);
    this.drawScaled(g, entry.mobId(), nameX, y + 17, creatureW, LearningUi.MUTED, false);

    int roleW = Math.max(24, examX - roleX - 6);
    this.drawScaled(g, role(grade.role()), roleX, y + 11, roleW, threatColor, false);

    String progress = entry.wins() + "/" + entry.required();
    int progressColor =
        entry.mastered()
            ? LearningUi.GREEN
            : (entry.wins() > 0 ? LearningUi.GOLD : LearningUi.TEXT);
    g.drawString(this.font, progress, examX, y + 5, progressColor, false);
    String left;
    int leftColor;
    if (entry.mastered()) {
      left = "DONE";
      leftColor = LearningUi.GREEN;
    } else {
      left = "left " + entry.remaining();
      leftColor = entry.remaining() >= entry.required() ? LearningUi.RED : LearningUi.GOLD;
    }
    this.drawScaled(g, left, examX, y + 17, examW - 4, leftColor, false);
  }

  private String mobName(String mobId) {
    try {
      ResourceLocation id = new ResourceLocation(mobId);
      if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
        if (type != null && BuiltInRegistries.ENTITY_TYPE.getKey(type) != null) {
          return type.getDescription().getString();
        }
      }
    } catch (RuntimeException ignored) {
      // Fall through to the raw registry id for unknown/malformed entries.
    }
    return mobId;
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

  private void drawScaled(
      GuiGraphics g, String text, int x, int y, int maxWidth, int color, boolean shadow) {
    if (text == null || text.isEmpty() || maxWidth <= 4) {
      return;
    }
    float scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(text)));
    String draw = text;
    if (scale < 0.5F) {
      draw = this.clip(text, maxWidth);
      scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(draw)));
    }
    g.pose().pushPose();
    g.pose().translate(x, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, draw, 0, 0, color, shadow);
    g.pose().popPose();
  }

  private void drawRightScaled(
      GuiGraphics g, String text, int rightX, int y, int maxWidth, int color) {
    if (text == null || text.isEmpty() || maxWidth <= 4) {
      return;
    }
    float scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(text)));
    String draw = text;
    if (scale < 0.5F) {
      draw = this.clip(text, maxWidth);
      scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(draw)));
    }
    g.pose().pushPose();
    g.pose().translate(rightX, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, draw, -this.font.width(draw), 0, color, false);
    g.pose().popPose();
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
