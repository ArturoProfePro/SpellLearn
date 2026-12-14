package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.DefaultMobGrades;
import com.freestyle.mod.learning.api.MobGrade;
import com.freestyle.mod.learning.api.MobGradeCatalog;
import com.freestyle.mod.learning.api.MobRole;
import com.freestyle.mod.learning.api.ThreatGrade;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Read-only mob grade/role codex. No entity behaviour is changed. */
public final class MobGradeScreen extends Screen {
  private static final DefaultMobGrades GRADES = new DefaultMobGrades();
  private static final int GOLD = 0xFFFFD24A;
  private static final int GREY = 0xFF9FB0D6;

  public MobGradeScreen() {
    super(Component.literal("Mob Codex"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.addRenderableWidget(
        Button.builder(Component.literal("Close"), b -> this.onClose())
            .bounds(20, this.height - 34, 80, 20)
            .build());
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    g.drawCenteredString(this.font, "MOB CODEX · ROLE & THREAT", this.width / 2, 14, GOLD);
    g.drawString(this.font, "id", 20, 34, GREY, false);
    g.drawString(this.font, "role", 150, 34, GREY, false);
    g.drawString(this.font, "threat", 280, 34, GREY, false);
    g.drawString(this.font, "power", 335, 34, GREY, false);

    List<MobGrade> grades = MobGradeCatalog.knownGrades(GRADES);
    int y = 48;
    for (MobGrade grade : grades) {
      int color = color(grade.threat());
      String id = grade.mobId().replace("minecraft:", "");
      g.drawString(this.font, id, 20, y, 0xFFE6EAFF, false);
      g.drawString(this.font, role(grade.role()), 150, y, color, false);
      g.drawString(this.font, grade.threat().name(), 280, y, color, true);
      g.drawString(this.font, Integer.toString(grade.powerScore()), 335, y, color, false);
      String why = clip(String.join(" · ", grade.reasons()), this.width - 90);
      g.drawString(this.font, why, 80, y + 10, GREY, false);
      y += 26;
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private static String role(MobRole role) {
    return role.name().toLowerCase(Locale.ROOT).replace('_', ' ');
  }

  private static int color(ThreatGrade grade) {
    return switch (grade) {
      case S -> 0xFFFF5555;
      case A -> 0xFFFFD24A;
      case B -> 0xFF66E3FF;
      case C -> 0xFF9FB0D6;
      case D -> 0xFF77DD77;
    };
  }

  private String clip(String text, int maxWidth) {
    if (this.font.width(text) <= maxWidth) {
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
