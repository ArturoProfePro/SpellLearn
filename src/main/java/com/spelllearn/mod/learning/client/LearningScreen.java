package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.client.ApiScreen;
import com.spelllearn.mod.learning.api.TheoryNode;
import com.spelllearn.mod.learning.content.TheoryCatalog;
import com.spelllearn.mod.learning.core.LearningRules;
import com.spelllearn.mod.learning.core.TheoryProgress;
import com.spelllearn.mod.learning.net.LearningNet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * RPG-styled character codex: tracks, daily trial, charges and entry points to all learning
 * screens. Layout is responsive: 480x270 (GUI scale 4) must stay readable without overlaps.
 */
public final class LearningScreen extends Screen {
  private static final TheoryCatalog THEORY = TheoryCatalog.loadDefault();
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
  private int cardH = 82;
  private boolean compact;
  private boolean resetArmed;

  public LearningScreen() {
    super(Component.literal("Learning Codex"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private void computeLayout() {
    this.compact = this.height < 330;
    this.margin = Math.max(10, Math.min(24, this.width / 32));
    this.contentTop = 44;
    this.contentBottom = this.height - 32;
    int gap = 10;
    int minLeft = this.compact ? 150 : 190;
    this.leftW = Math.max(minLeft, Math.min(310, Math.round(this.width * 0.37F)));
    this.leftX = this.margin;
    this.leftY = this.contentTop;
    this.leftH = Math.max(120, this.contentBottom - this.contentTop);
    this.rightX = this.leftX + this.leftW + gap;
    this.rightY = this.contentTop;
    this.rightW = Math.max(170, this.width - this.margin - this.rightX);
    this.rightH = this.leftH;
    this.compact = this.compact || this.rightH < 235;

    int tracksTop = this.leftY + 34;
    int tipReserve = 20;
    int cardsBottom = this.leftY + this.leftH - tipReserve;
    int count = Math.max(1, LearningClient.views().size());
    int avail = Math.max(1, cardsBottom - tracksTop);
    int computed = (avail - CARD_GAP * (count - 1)) / count;
    this.cardH = Math.max(60, Math.min(82, computed));
  }

  private int trackCardY(int index) {
    return this.leftY + 34 + index * (this.cardH + CARD_GAP);
  }

  private int actionPad() {
    return this.compact ? 8 : 12;
  }

  private int actionButtonH() {
    return this.compact ? 22 : 26;
  }

  private int actionButtonGap() {
    return this.compact ? 4 : 7;
  }

  private int actionTop() {
    int pad = this.actionPad();
    int h = this.actionButtonH();
    return this.compact
        ? this.rightY + this.rightH - pad - h
        : this.rightY + this.rightH - pad - h * 2 - this.actionButtonGap();
  }

  private void addFooterButton(
      int x, int y, int w, int h, String label, Runnable click, int accent, String icon) {
    this.addRenderableWidget(
        LearningUi.RpgButton.of(x, y, w, h, label, b -> click.run(), accent, icon));
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    List<LearningNet.TrackView> views = LearningClient.views();
    String race = LearningClient.raceId();
    String raceLabel = LearningClient.raceLabel();
    int footerY = this.height - 28;
    int modeW = this.compact ? Math.min(150, Math.max(118, this.width / 4)) : 166;
    LearningUi.RpgButton raceButton =
        LearningUi.RpgButton.of(
            this.margin,
            footerY,
            modeW,
            20,
            "Race: " + raceLabel + (race.isBlank() ? " [G]" : ""),
            b -> {
              if (LearningClient.raceChosen()) {
                LearningClient.notifyRaceLocked();
              } else {
                Minecraft.getInstance().setScreen(new RaceSelectScreen());
              }
            },
            LearningUi.GOLD,
            "minecraft:compass");
    raceButton.active = !LearningClient.raceChosen();
    this.addRenderableWidget(raceButton);

    int gap = 4;
    int bw = Math.max(44, Math.min(78, (this.width - 2 * this.margin - modeW - gap * 4) / 4));
    int closeX = this.width - this.margin - bw;
    int mobsX = closeX - bw - gap;
    int statsX = mobsX - bw - gap;
    int aiX = statsX - bw - gap;
    this.addFooterButton(
        aiX,
        footerY,
        bw,
        20,
        "AI [H]",
        () -> Minecraft.getInstance().setScreen(new ApiScreen(this)),
        LearningUi.GOLD,
        null);
    this.addFooterButton(
        statsX, footerY, bw, 20, "Stats [S]", LearningClient::requestStats, LearningUi.CYAN, null);
    this.addFooterButton(
        mobsX,
        footerY,
        bw,
        20,
        "Mobs [M]",
        LearningClient::openMobCodex,
        LearningUi.PURPLE,
        "minecraft:spyglass");
    this.addFooterButton(
        closeX, footerY, bw, 20, "Close [ESC]", this::onClose, LearningUi.RED, null);

    int resetW = this.compact ? 66 : 76;
    int resetH = this.compact ? 14 : 16;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            this.leftX + this.leftW - 10 - resetW,
            this.leftY + (this.compact ? 4 : 5),
            resetW,
            resetH,
            this.resetArmed ? "Confirm?" : "Reset",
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
    int pad = this.actionPad();
    int btnH = this.actionButtonH();
    int btnGap = this.actionButtonGap();
    String[][] labels = {
      {
        "Type [P]",
        "Voice [V]",
        "Grimoire [L]",
        "de".equals(LearningClient.activeTrack()) ? "Programm [T]" : "Theory [T]"
      }
    };
    int[] accents = {LearningUi.CYAN, LearningUi.GREEN, LearningUi.GOLD, LearningUi.PURPLE};
    String[] icons = {"minecraft:writable_book", "minecraft:bell", null, "minecraft:book"};
    Runnable[] actions = {
      LearningClient::openCastScreen,
      LearningClient::startVoice,
      LearningClient::openGrimoire,
      LearningClient::openTheory
    };
    if (this.compact) {
      int gapX = 4;
      int btnW = Math.max(40, (this.rightW - pad * 2 - gapX * 3) / 4);
      int y = this.actionTop();
      for (int i = 0; i < 4; i++) {
        int x = this.rightX + pad + i * (btnW + gapX);
        this.addFooterButton(x, y, btnW, btnH, labels[0][i], actions[i], accents[i], null);
      }
    } else {
      int btnW = Math.max(90, (this.rightW - pad * 2 - btnGap) / 2);
      int secondRowY = this.rightY + this.rightH - pad - btnH;
      int firstRowY = secondRowY - btnH - btnGap;
      int col2 = this.rightX + pad + btnW + btnGap;
      this.addFooterButton(
          this.rightX + pad, firstRowY, btnW, btnH, labels[0][0], actions[0], accents[0], icons[0]);
      this.addFooterButton(
          col2, firstRowY, btnW, btnH, labels[0][1], actions[1], accents[1], icons[1]);
      this.addFooterButton(
          this.rightX + pad,
          secondRowY,
          btnW,
          btnH,
          labels[0][2],
          actions[2],
          accents[2],
          icons[2]);
      this.addFooterButton(
          col2, secondRowY, btnW, btnH, labels[0][3], actions[3], accents[3], icons[3]);
    }
  }

  public void refresh() {
    this.init();
  }

  private void rebuild() {
    this.init();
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
      LearningClient.openGrimoire();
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
      LearningClient.notifyRaceLocked();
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
        if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + this.cardH) {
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
    boolean hasEn = LearningClient.views().stream().anyMatch(v -> "en".equals(v.track()));
    String countdown = hasEn ? LearningClient.examCountdown() : "";
    int descRight = this.width - this.margin;
    if (!countdown.isBlank()) {
      String text = "IELTS · " + countdown;
      int bw = LearningUi.badgeWidth(this.font, text);
      int badgeX = this.width - this.margin - bw;
      LearningUi.badge(g, this.font, badgeX, 15, text, LearningUi.CYAN);
      descRight = badgeX - 8;
    }
    int descX = x + 34;
    this.drawScaled(
        g,
        "Character sheet of words, spellbook magic and daily trials",
        descX,
        27,
        Math.max(40, descRight - descX),
        LearningUi.MUTED,
        false);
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
      String hint =
          LearningClient.raceChosen() ? "Join a world first." : "Choose your race to begin.";
      this.drawScaled(
          g, hint, this.leftX + 12, this.leftY + 68, this.leftW - 24, LearningUi.MUTED, false);
    } else {
      for (int i = 0; i < views.size(); i++) {
        LearningNet.TrackView view = views.get(i);
        int x = this.leftX + 8;
        int y = this.trackCardY(i);
        int w = this.leftW - 16;
        int h = this.cardH;
        boolean active = view.track().equals(LearningClient.activeTrack());
        boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int accent = trackAccent(view.track());
        LearningUi.panel(g, x, y, w, h, active);
        if (hover && !active) {
          LearningUi.border(g, x, y, w, h, accent);
        }
        g.fill(x + 1, y + 6, x + 4, y + h - 6, accent);
        boolean stacked = h < 78;
        int iconSize = stacked ? 20 : 24;
        LearningUi.iconFrame(
            g,
            "de".equals(view.track()) ? "minecraft:book" : "minecraft:writable_book",
            x + 10,
            y + (stacked ? 5 : 9),
            iconSize,
            accent,
            active);
        String title = view.title();
        int titleX = x + 42;
        int titleMax = w - 42 - (active ? 18 : 8);
        this.drawScaled(
            g,
            title,
            titleX,
            y + (stacked ? 5 : 8),
            titleMax,
            active ? LearningUi.GOLD : LearningUi.TEXT,
            false);
        if (active) {
          g.drawString(this.font, "★", x + w - 15, y + (stacked ? 4 : 7), LearningUi.GOLD, true);
        }
        int chargesY = y + (stacked ? 16 : 22);
        LearningUi.charges(g, x + 42, chargesY, view.charges(), LearningRules.MAX_CHARGES);
        g.drawString(
            this.font,
            view.charges() + "/" + LearningRules.MAX_CHARGES,
            x + 111,
            chargesY + (stacked ? 1 : 3),
            LearningUi.MUTED,
            false);
        int dailyY = y + (stacked ? 29 : 42);
        g.drawString(
            this.font,
            "Daily " + view.dailyCorrect() + "/" + view.dailyGoal(),
            x + 42,
            dailyY,
            LearningUi.TEXT,
            false);
        float dailyPct =
            view.dailyGoal() <= 0 ? 0.0F : view.dailyCorrect() / (float) view.dailyGoal();
        int barX = x + 42;
        int barW = w - 54;
        int barY = dailyY + (stacked ? 10 : 11);
        LearningUi.progressBar(
            g, barX, barY, barW, stacked ? 4 : 6, dailyPct, active ? accent : LearningUi.GOLD_DARK);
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
        int lineY = y + (stacked ? 46 : 65);
        this.drawScaled(g, line, x + 10, lineY, w - 20, LearningUi.MUTED, false);
      }
    }
    String tip =
        this.compact
            ? "R — cast Iron spell · J — history"
            : "R — voice-cast Iron spell (word in Grimoire) · L — Grimoire · J — history";
    this.drawScaled(
        g,
        tip,
        this.leftX + 10,
        this.leftY + this.leftH - 16,
        this.leftW - 20,
        LearningUi.MUTED,
        false);
  }

  private void renderTrial(GuiGraphics g) {
    LearningUi.panel(g, this.rightX, this.rightY, this.rightW, this.rightH, true);
    int headerTitleY = this.rightY + (this.compact ? 9 : 12);
    LearningUi.item(
        g, "minecraft:enchanted_book", this.rightX + 10, this.rightY + (this.compact ? 5 : 8));
    g.drawString(this.font, "TODAY'S TRIAL", this.rightX + 30, headerTitleY, LearningUi.GOLD, true);
    LearningUi.divider(
        g,
        this.rightX + 8,
        this.rightY + (this.compact ? 23 : 27),
        this.rightW - 16,
        LearningUi.GOLD_DARK);
    LearningNet.TrackView view = LearningClient.activeView();
    if (view == null) {
      g.drawCenteredString(
          this.font,
          LearningClient.raceChosen() ? "No active track synced." : "Choose your race first.",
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
        g,
        this.font,
        this.rightX + this.rightW - tbw - 10,
        this.rightY + (this.compact ? 5 : 8),
        trackBadge,
        accent);

    int boxX = this.rightX + 12;
    int boxY = this.rightY + (this.compact ? 28 : 34);
    int boxW = this.rightW - 24;
    int boxH = this.compact ? 40 : 58;
    LearningUi.darkPanel(g, boxX, boxY, boxW, boxH);
    g.drawCenteredString(
        this.font,
        "SAY THE WORD FOR",
        boxX + boxW / 2,
        boxY + (this.compact ? 4 : 7),
        LearningUi.MUTED);
    String prompt = view.prompt();
    float maxScale = this.compact ? 1.55F : 1.7F;
    float scale = Math.min(maxScale, (boxW - 18.0F) / Math.max(1, this.font.width(prompt)));
    scale = Math.max(0.45F, scale);
    float wordHeight = 9.0F * scale;
    float wordY = Math.max(boxY + 15.0F, boxY + boxH - 5.0F - wordHeight);
    g.pose().pushPose();
    g.pose().translate(boxX + boxW / 2.0F, wordY, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, prompt, -this.font.width(prompt) / 2, 0, LearningUi.TEXT, true);
    g.pose().popPose();

    int statsY = boxY + boxH + (this.compact ? 5 : 10);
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
    int barsY = statsY + (this.compact ? 20 : 22);
    float dailyPct = view.dailyGoal() <= 0 ? 0.0F : view.dailyCorrect() / (float) view.dailyGoal();
    this.drawScaled(
        g,
        "DAILY GOAL  " + view.dailyCorrect() + "/" + view.dailyGoal(),
        leftCol,
        barsY,
        colW,
        LearningUi.TEXT,
        false);
    LearningUi.progressBar(
        g, leftCol, barsY + 12, colW, this.compact ? 5 : 7, dailyPct, LearningUi.GREEN);
    if (view.dayStreak() > 0) {
      this.drawScaled(
          g,
          "Streak: " + view.dayStreak() + " day(s)",
          leftCol,
          barsY + (this.compact ? 21 : 24),
          colW,
          LearningUi.MUTED,
          false);
    } else {
      this.drawScaled(
          g,
          "No streak yet",
          leftCol,
          barsY + (this.compact ? 21 : 24),
          colW,
          LearningUi.MUTED,
          false);
    }

    float masteredPct = view.totalWords() <= 0 ? 0.0F : view.mastered() / (float) view.totalWords();
    this.drawScaled(
        g,
        "MASTERED  " + view.mastered() + "/" + view.totalWords(),
        rightCol,
        barsY,
        colW,
        LearningUi.TEXT,
        false);
    LearningUi.progressBar(
        g, rightCol, barsY + 12, colW, this.compact ? 5 : 7, masteredPct, accent);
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
    this.drawScaled(
        g, dueLine, rightCol, barsY + (this.compact ? 21 : 24), colW, LearningUi.MUTED, false);

    int pointsY = barsY + (this.compact ? 38 : 44);
    int bookSpells = LearningClient.equippedSpellIds().size();
    String progressBadge =
        this.compact ? "SPELLBOOK " + bookSpells : "SPELLBOOK " + bookSpells + " spell(s)";
    int pbw = LearningUi.badge(g, this.font, boxX, pointsY, progressBadge, LearningUi.GOLD);
    String skillsText =
        this.compact
            ? "Bound "
                + LearningClient.spellBindings().size()
                + " · Progress "
                + LearningClient.progressPoints()
            : "Bound words "
                + LearningClient.spellBindings().size()
                + " · Learning progress "
                + LearningClient.progressPoints();
    this.drawScaled(
        g, skillsText, boxX + pbw + 6, pointsY + 4, boxW - pbw - 6, LearningUi.MUTED, false);

    int pointsEnd = pointsY + 15;
    int buttonsTop = this.actionTop();
    String hint =
        "P type · V voice · R Iron voice-cast · L Grimoire · T theory/program · H AI · J history";
    if (!this.compact && pointsEnd + 12 <= buttonsTop) {
      this.drawScaled(
          g, hint, boxX, Math.min(pointsEnd + 7, buttonsTop - 11), boxW, LearningUi.MUTED, false);
    } else if (this.compact && pointsEnd + 10 <= buttonsTop) {
      this.drawScaled(
          g,
          "P type · V voice · R cast · L book · T theory",
          boxX,
          pointsEnd + 4,
          boxW,
          LearningUi.MUTED,
          false);
    }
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
