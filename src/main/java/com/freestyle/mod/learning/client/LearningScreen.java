package com.freestyle.mod.learning.client;

import com.freestyle.mod.client.ApiScreen;
import com.freestyle.mod.learning.api.TheoryNode;
import com.freestyle.mod.learning.content.TheoryCatalog;
import com.freestyle.mod.learning.core.LearningRules;
import com.freestyle.mod.learning.core.TheoryProgress;
import com.freestyle.mod.learning.net.LearningNet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * RPG-styled character codex: tracks, daily trial, charges and entry points to all learning
 * screens.
 */
public final class LearningScreen extends Screen {
  private static final TheoryCatalog THEORY = TheoryCatalog.loadDefault();
  private static final int TRACK_CARD_HEIGHT = 82;
  private static final int CARD_GAP = 8;

  private int margin;
  private int contentTop;
  private int contentBottom;
  private int leftX;
  private int leftY;
  private int leftW;
  private int leftH;
  private int rightX;
  private int rightY;
  private int rightW;
  private int rightH;
  private boolean resetArmed;

  public LearningScreen() {
    super(Component.literal("Learning Codex"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private void computeLayout() {
    this.margin = Math.max(12, Math.min(24, this.width / 32));
    this.contentTop = 48;
    this.contentBottom = this.height - 36;
    int gap = 10;
    this.leftW = Math.max(196, Math.min(310, Math.round(this.width * 0.38F)));
    this.leftX = this.margin;
    this.leftY = this.contentTop;
    this.leftH = Math.max(120, this.contentBottom - this.contentTop);
    this.rightX = this.leftX + this.leftW + gap;
    this.rightY = this.contentTop;
    this.rightW = Math.max(180, this.width - this.margin - this.rightX);
    this.rightH = this.leftH;
  }

  private int trackCardY(int index) {
    return this.leftY + 34 + index * (TRACK_CARD_HEIGHT + CARD_GAP);
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    List<LearningNet.TrackView> views = LearningClient.views();
    String program = currentProgram(views);
    String nextProgram = nextProgram(program);
    int footerY = this.height - 28;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.margin,
            footerY,
            166,
            20,
            "Mode: " + modeLabel(program) + " [G]",
            b -> {
              LearningClient.sendSetProgram(nextProgram);
              this.rebuild();
            },
            LearningUi.GOLD,
            "minecraft:compass"));

    int gap = 6;
    int bw = Math.max(44, Math.min(78, (this.width - 2 * this.margin - 166 - gap * 4) / 4));
    int closeX = this.width - this.margin - bw;
    int mobsX = closeX - bw - gap;
    int statsX = mobsX - bw - gap;
    int aiX = statsX - bw - gap;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            aiX,
            footerY,
            bw,
            20,
            "AI [H]",
            b -> Minecraft.getInstance().setScreen(new ApiScreen(this)),
            LearningUi.GOLD,
            null));
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            statsX,
            footerY,
            bw,
            20,
            "Stats [S]",
            b -> LearningClient.requestStats(),
            LearningUi.CYAN,
            null));
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            mobsX,
            footerY,
            bw,
            20,
            "Mobs [M]",
            b -> LearningClient.openMobCodex(),
            LearningUi.PURPLE,
            "minecraft:spyglass"));
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            closeX, footerY, bw, 20, "Close [ESC]", b -> this.onClose(), LearningUi.RED, null));

    int resetW = 76;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.leftX + this.leftW - 10 - resetW,
            this.leftY + 5,
            resetW,
            16,
            this.resetArmed ? "Confirm reset?" : "Reset",
            b -> {
              if (!this.resetArmed) {
                this.resetArmed = true;
                this.rebuild();
              } else {
                this.resetArmed = false;
                LearningClient.resetProgress();
                this.rebuild();
              }
            },
            LearningUi.RED,
            null));

    if (LearningClient.activeView() == null) {
      return;
    }
    int btnH = 26;
    int btnGap = 7;
    int pad = 12;
    int btnW = Math.max(90, (this.rightW - pad * 2 - btnGap) / 2);
    int secondRowY = this.rightY + this.rightH - pad - btnH;
    int firstRowY = secondRowY - btnH - btnGap;
    int col2 = this.rightX + pad + btnW + btnGap;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.rightX + pad,
            firstRowY,
            btnW,
            btnH,
            "Type Recall [P]",
            b -> LearningClient.openCastScreen(),
            LearningUi.CYAN,
            "minecraft:writable_book"));
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            col2,
            firstRowY,
            btnW,
            btnH,
            "Voice Recall [V]",
            b -> LearningClient.startVoice(),
            LearningUi.GREEN,
            "minecraft:bell"));
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.rightX + pad,
            secondRowY,
            btnW,
            btnH,
            "Grimoire [L]",
            b -> LearningClient.openSkillBook(),
            LearningUi.GOLD,
            "irons_spellbooks:copper_spell_book"));
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            col2,
            secondRowY,
            btnW,
            btnH,
            "de".equals(LearningClient.activeTrack()) ? "Programm [T]" : "Theory [T]",
            b -> LearningClient.openTheory(),
            LearningUi.PURPLE,
            "minecraft:book"));
  }

  public void refresh() {
    this.init();
  }

  private void rebuild() {
    this.init();
  }

  private static String currentProgram(List<LearningNet.TrackView> views) {
    if (views.size() >= 2) {
      return "both";
    }
    if (views.size() == 1) {
      return views.get(0).track();
    }
    return "both";
  }

  private static String nextProgram(String current) {
    return switch (current) {
      case "both" -> "en";
      case "en" -> "de";
      default -> "both";
    };
  }

  private static String modeLabel(String program) {
    return switch (program) {
      case "en" -> "EN · IELTS";
      case "de" -> "DE · B1→B2";
      default -> "BOTH";
    };
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 258 || key == 264 || key == 265) {
      List<LearningNet.TrackView> views = LearningClient.views();
      if (views.size() > 1) {
        int current = 0;
        for (int i = 0; i < views.size(); i++) {
          if (views.get(i).track().equals(LearningClient.activeTrack())) {
            current = i;
            break;
          }
        }
        int direction = key == 264 ? 1 : (key == 265 ? -1 : 1);
        int next = Math.floorMod(current + direction, views.size());
        LearningClient.sendSetTrack(views.get(next).track());
      }
      return true;
    }
    if (key == 83) {
      LearningClient.requestStats();
      return true;
    }
    if (key == 77) {
      LearningClient.openMobCodex();
      return true;
    }
    if (key == 84) {
      LearningClient.openTheory();
      return true;
    }
    if (key == 76) {
      LearningClient.openSkillBook();
      return true;
    }
    if (key == 80) {
      LearningClient.openCastScreen();
      return true;
    }
    if (key == 86) {
      LearningClient.startVoice();
      return true;
    }
    if (key == 71) {
      List<LearningNet.TrackView> views = LearningClient.views();
      LearningClient.sendSetProgram(nextProgram(currentProgram(views)));
      return true;
    }
    if (key == 72) {
      Minecraft.getInstance().setScreen(new ApiScreen(this));
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public boolean mouseClicked(double mouseX, double mouseY, int button) {
    if (super.mouseClicked(mouseX, mouseY, button)) {
      return true;
    }
    if (button == 0) {
      List<LearningNet.TrackView> views = LearningClient.views();
      for (int i = 0; i < views.size(); i++) {
        int x = this.leftX + 8;
        int y = this.trackCardY(i);
        int w = this.leftW - 16;
        if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + TRACK_CARD_HEIGHT) {
          String track = views.get(i).track();
          if (!track.equals(LearningClient.activeTrack())) {
            LearningClient.sendSetTrack(track);
            this.rebuild();
          }
          return true;
        }
      }
    }
    return false;
  }

  private static int trackAccent(String track) {
    return "de".equals(track) ? LearningUi.GOLD : LearningUi.CYAN;
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    this.renderHeader(g);
    this.renderTracks(g, mouseX, mouseY);
    this.renderTrial(g);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderHeader(GuiGraphics g) {
    int x = this.margin;
    LearningUi.iconFrame(g, "minecraft:writable_book", x, 10, 26, LearningUi.GOLD, true);
    g.pose().pushPose();
    g.pose().translate(x + 34.0F, 11.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "LEARNING CODEX", 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    g.drawString(
        this.font,
        "Character sheet of words, skills and daily trials",
        x + 34,
        27,
        LearningUi.MUTED,
        false);

    boolean hasEn = LearningClient.views().stream().anyMatch(v -> "en".equals(v.track()));
    String countdown = hasEn ? LearningClient.examCountdown() : "";
    if (!countdown.isBlank()) {
      String text = "IELTS · " + countdown;
      int bw = LearningUi.badgeWidth(this.font, text);
      LearningUi.badge(g, this.font, this.width - this.margin - bw, 15, text, LearningUi.CYAN);
    }
  }

  private void renderTracks(GuiGraphics g, int mouseX, int mouseY) {
    LearningUi.panel(g, this.leftX, this.leftY, this.leftW, this.leftH, false);
    LearningUi.item(g, "minecraft:book", this.leftX + 10, this.leftY + 8);
    g.drawString(this.font, "TRACKS", this.leftX + 30, this.leftY + 12, LearningUi.GOLD, true);
    LearningUi.divider(g, this.leftX + 8, this.leftY + 27, this.leftW - 16, LearningUi.GOLD_DARK);

    List<LearningNet.TrackView> views = LearningClient.views();
    if (views.isEmpty()) {
      g.drawCenteredString(
          this.font,
          "No tracks synced yet.",
          this.leftX + this.leftW / 2,
          this.leftY + 52,
          LearningUi.RED);
      g.drawCenteredString(
          this.font,
          "Join a world first.",
          this.leftX + this.leftW / 2,
          this.leftY + 66,
          LearningUi.MUTED);
      return;
    }
    for (int i = 0; i < views.size(); i++) {
      LearningNet.TrackView view = views.get(i);
      int x = this.leftX + 8;
      int y = this.trackCardY(i);
      int w = this.leftW - 16;
      int h = TRACK_CARD_HEIGHT;
      boolean active = view.track().equals(LearningClient.activeTrack());
      boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
      int accent = trackAccent(view.track());
      LearningUi.panel(g, x, y, w, h, active);
      if (hover && !active) {
        LearningUi.border(g, x, y, w, h, accent);
      }
      g.fill(x + 1, y + 8, x + 4, y + h - 8, accent);
      LearningUi.iconFrame(
          g,
          "de".equals(view.track()) ? "minecraft:book" : "minecraft:writable_book",
          x + 10,
          y + 9,
          24,
          accent,
          active);
      String title = view.title();
      this.drawScaled(
          g, title, x + 42, y + 8, w - 64, active ? LearningUi.GOLD : LearningUi.TEXT, false);
      if (active) {
        g.drawString(this.font, "★", x + w - 16, y + 7, LearningUi.GOLD, true);
      }
      LearningUi.charges(g, x + 42, y + 22, view.charges(), LearningRules.MAX_CHARGES);
      g.drawString(
          this.font,
          view.charges() + "/" + LearningRules.MAX_CHARGES,
          x + 110,
          y + 25,
          LearningUi.MUTED,
          false);
      g.drawString(
          this.font,
          "Daily " + view.dailyCorrect() + "/" + view.dailyGoal(),
          x + 42,
          y + 42,
          LearningUi.TEXT,
          false);
      float dailyPct =
          view.dailyGoal() <= 0 ? 0.0F : view.dailyCorrect() / (float) view.dailyGoal();
      int barX = x + 42;
      int barW = w - 54;
      LearningUi.progressBar(
          g, barX, y + 53, barW, 6, dailyPct, active ? accent : LearningUi.GOLD_DARK);
      String line =
          "Mastered " + view.mastered() + "/" + view.totalWords() + " · Due " + view.due();
      List<TheoryNode> nodes = THEORY.forTrack(view.track());
      if ("de".equals(view.track())) {
        line += " · Programm " + LearningClient.courseDone().size() + "/20";
      } else if (!nodes.isEmpty()) {
        Set<String> done = new HashSet<>(view.theoryDone());
        line += " · Theory " + TheoryProgress.completedCount(nodes, done) + "/" + nodes.size();
      }
      if (view.dayStreak() > 0) {
        line += " · Streak " + view.dayStreak();
      }
      this.drawScaled(g, line, x + 10, y + 65, w - 20, LearningUi.MUTED, false);
    }
    String tip = "R — voice skill cast (word in Grimoire) · L — Grimoire · J — history";
    this.drawScaled(
        g,
        tip,
        this.leftX + 12,
        this.leftY + this.leftH - 18,
        this.leftW - 24,
        LearningUi.MUTED,
        false);
  }

  private void renderTrial(GuiGraphics g) {
    LearningUi.panel(g, this.rightX, this.rightY, this.rightW, this.rightH, true);
    LearningNet.TrackView view = LearningClient.activeView();
    LearningUi.item(g, "minecraft:enchanted_book", this.rightX + 10, this.rightY + 8);
    g.drawString(
        this.font, "TODAY'S TRIAL", this.rightX + 30, this.rightY + 12, LearningUi.GOLD, true);
    LearningUi.divider(
        g, this.rightX + 8, this.rightY + 27, this.rightW - 16, LearningUi.GOLD_DARK);
    if (view == null) {
      g.drawCenteredString(
          this.font,
          "No active track synced.",
          this.rightX + this.rightW / 2,
          this.rightY + this.rightH / 2,
          LearningUi.MUTED);
      return;
    }
    int accent = trackAccent(view.track());
    String trackBadge =
        view.track().toUpperCase(java.util.Locale.ROOT)
            + " · "
            + view.language().toUpperCase(java.util.Locale.ROOT);
    int tbw = LearningUi.badgeWidth(this.font, trackBadge);
    LearningUi.badge(
        g, this.font, this.rightX + this.rightW - tbw - 10, this.rightY + 8, trackBadge, accent);

    int boxX = this.rightX + 12;
    int boxY = this.rightY + 34;
    int boxW = this.rightW - 24;
    int boxH = 58;
    LearningUi.darkPanel(g, boxX, boxY, boxW, boxH);
    g.drawCenteredString(
        this.font, "SAY THE WORD FOR", boxX + boxW / 2, boxY + 7, LearningUi.MUTED);
    String prompt = view.prompt();
    float scale = Math.min(1.7F, (boxW - 28.0F) / Math.max(1, this.font.width(prompt)));
    scale = Math.max(0.8F, scale);
    g.pose().pushPose();
    g.pose().translate(boxX + boxW / 2.0F, boxY + 25.0F, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, prompt, -this.font.width(prompt) / 2, 0, LearningUi.TEXT, true);
    g.pose().popPose();

    int statsY = boxY + boxH + 10;
    g.drawString(this.font, "CHARGES", boxX, statsY, LearningUi.GOLD, true);
    LearningUi.charges(g, boxX + 56, statsY - 3, view.charges(), LearningRules.MAX_CHARGES);
    long cooldown = LearningClient.cooldownRemainingMs(view.track());
    if (cooldown > 0) {
      String cd = "COOLDOWN " + ((cooldown + 999L) / 1000L) + "s";
      LearningUi.badge(
          g,
          this.font,
          boxX + boxW - LearningUi.badgeWidth(this.font, cd),
          statsY - 5,
          cd,
          LearningUi.RED);
    }

    int colW = (boxW - 10) / 2;
    int leftCol = boxX;
    int rightCol = boxX + colW + 10;
    int barsY = statsY + 22;
    float dailyPct = view.dailyGoal() <= 0 ? 0.0F : view.dailyCorrect() / (float) view.dailyGoal();
    g.drawString(
        this.font,
        "DAILY GOAL  " + view.dailyCorrect() + "/" + view.dailyGoal(),
        leftCol,
        barsY,
        LearningUi.TEXT,
        false);
    LearningUi.progressBar(g, leftCol, barsY + 12, colW, 7, dailyPct, LearningUi.GREEN);
    if (view.dayStreak() > 0) {
      g.drawString(
          this.font,
          "Streak: " + view.dayStreak() + " day(s)",
          leftCol,
          barsY + 24,
          LearningUi.MUTED,
          false);
    } else {
      g.drawString(this.font, "No streak yet", leftCol, barsY + 24, LearningUi.MUTED, false);
    }

    float masteredPct = view.totalWords() <= 0 ? 0.0F : view.mastered() / (float) view.totalWords();
    g.drawString(
        this.font,
        "MASTERED  " + view.mastered() + "/" + view.totalWords(),
        rightCol,
        barsY,
        LearningUi.TEXT,
        false);
    LearningUi.progressBar(g, rightCol, barsY + 12, colW, 7, masteredPct, accent);
    String dueLine = "Due: " + view.due();
    List<TheoryNode> theoryNodes = THEORY.forTrack(view.track());
    if ("de".equals(view.track())) {
      dueLine += " · Programm: " + LearningClient.courseDone().size() + "/20";
    } else if (!theoryNodes.isEmpty()) {
      Set<String> theoryDone = new HashSet<>(view.theoryDone());
      dueLine +=
          " · Theory: "
              + TheoryProgress.completedCount(theoryNodes, theoryDone)
              + "/"
              + theoryNodes.size();
    }
    this.drawScaled(g, dueLine, rightCol, barsY + 24, colW, LearningUi.MUTED, false);

    int pointsY = barsY + 44;
    int progressPoints = LearningClient.progressPoints();
    int unlocked = LearningClient.unlockedSpellIds().size();
    String progressBadge = "SKILL PROGRESS " + progressPoints;
    int pbw = LearningUi.badge(g, this.font, boxX, pointsY, progressBadge, LearningUi.GOLD);
    String skillsText =
        "Unlocked skills "
            + unlocked
            + "/"
            + com.freestyle.mod.learning.core.SpellProgression.SPELL_IDS.size();
    g.drawString(this.font, skillsText, boxX + pbw + 8, pointsY + 4, LearningUi.MUTED, false);

    if (LearningClient.isTrialActive()) {
      String trial =
          "SKILL TEST "
              + LearningClient.trialSuccesses()
              + "/"
              + LearningClient.trialRequired()
              + " · "
              + LearningClient.spellName(LearningClient.trialSpell());
      int tw = LearningUi.badgeWidth(this.font, trial);
      if (boxX + tw <= boxX + boxW) {
        LearningUi.badge(g, this.font, boxX, pointsY + 20, trial, LearningUi.PURPLE);
      }
    }
    String hint = "P type · V voice · L Grimoire · T theory/program · H AI · J history";
    this.drawScaled(g, hint, boxX, this.rightY + this.rightH - 96, boxW, LearningUi.MUTED, false);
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
