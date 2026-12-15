package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.TheoryNode;
import com.freestyle.mod.learning.content.TheoryCatalog;
import com.freestyle.mod.learning.core.TheoryProgress;
import com.freestyle.mod.learning.net.LearningNet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Small in-game codex: day's word, charges and spell entry points for both tracks. */
public final class LearningScreen extends Screen {
  private static final int GOLD = 0xFFFFD24A;
  private static final int GREY = 0xFF9FB0D6;
  private static final TheoryCatalog THEORY = TheoryCatalog.loadDefault();

  public LearningScreen() {
    super(Component.literal("Learning Codex"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    this.clearWidgets();
    List<LearningNet.TrackView> views = LearningClient.views();
    int y = 34;
    for (LearningNet.TrackView view : views) {
      final String track = view.track();
      String label = (track.equals(LearningClient.activeTrack()) ? "★ " : "") + view.title();
      this.addRenderableWidget(
          Button.builder(
                  Component.literal(label),
                  b -> {
                    LearningClient.sendSetTrack(track);
                    this.rebuild();
                  })
              .bounds(20, y, Math.min(280, this.width - 170), 20)
              .build());
      y += 24;
    }

    String program = currentProgram(views);
    String nextProgram = nextProgram(program);
    this.addRenderableWidget(
        Button.builder(
                Component.literal("Program: " + program),
                b -> {
                  LearningClient.sendSetProgram(nextProgram);
                  this.rebuild();
                })
            .bounds(this.width - 140, 34, 120, 20)
            .build());

    int btnY = this.height - 58;
    this.addRenderableWidget(
        Button.builder(Component.literal("Type recall"), b -> LearningClient.openCastScreen())
            .bounds(20, btnY, 104, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Voice recall"), b -> LearningClient.startVoice())
            .bounds(130, btnY, 104, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Spell Book"), b -> LearningClient.openSkillBook())
            .bounds(240, btnY, 104, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Theory"), b -> LearningClient.openTheory())
            .bounds(350, btnY, 76, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(
                Component.literal(LearningClient.starterSpell().isBlank() ? "Skills ★" : "Skills"),
                b -> LearningClient.openSkillBook())
            .bounds(20, this.height - 30, 76, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Stats"), b -> LearningClient.requestStats())
            .bounds(this.width - 276, this.height - 30, 76, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Mobs"), b -> LearningClient.openMobCodex())
            .bounds(this.width - 186, this.height - 30, 76, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Close"), b -> this.onClose())
            .bounds(this.width - 96, this.height - 30, 76, 20)
            .build());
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
    if (key == 71) {
      List<LearningNet.TrackView> views = LearningClient.views();
      LearningClient.sendSetProgram(nextProgram(currentProgram(views)));
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    boolean hasEn = LearningClient.views().stream().anyMatch(v -> "en".equals(v.track()));
    String countdown = hasEn ? LearningClient.examCountdown() : "";
    g.drawCenteredString(
        this.font,
        countdown.isBlank() ? "LEARNING CODEX" : "LEARNING CODEX · " + countdown,
        this.width / 2,
        12,
        GOLD);
    g.drawCenteredString(
        this.font,
        "↑↓ track · P practice · L skills · T theory · S/M/G · ESC",
        this.width / 2,
        24,
        GREY);

    int y = 70;
    for (LearningNet.TrackView view : LearningClient.views()) {
      boolean active = view.track().equals(LearningClient.activeTrack());
      int color = active ? 0xFF55FF55 : 0xFFE6EAFF;
      String bound = LearningClient.boundSpellForWord(view.track(), view.wordId());
      String title =
          (active ? "▶ " : "  ")
              + view.title()
              + "  ·  "
              + view.charges()
              + " charges"
              + (bound.isBlank() ? "" : "  ·  voice: " + LearningClient.shortSpellName(bound));
      g.drawString(this.font, title, 20, y, color, false);
      String secondLine = "    Say: " + view.prompt() + "   [" + view.track() + "]";
      if (view.dailyGoal() > 0) {
        secondLine += "  ·  today " + view.dailyCorrect() + "/" + view.dailyGoal();
      }
      if (view.dayStreak() > 0) {
        secondLine += "  ·  streak " + view.dayStreak();
      }
      if (view.totalWords() > 0) {
        secondLine +=
            "  ·  mastered " + view.mastered() + "/" + view.totalWords() + "  ·  due " + view.due();
      }
      List<TheoryNode> theoryNodes = THEORY.forTrack(view.track());
      if (!theoryNodes.isEmpty()) {
        Set<String> done = new HashSet<>(view.theoryDone());
        secondLine +=
            "  ·  theory "
                + TheoryProgress.completedCount(theoryNodes, done)
                + "/"
                + theoryNodes.size();
      }
      g.drawString(this.font, secondLine, 20, y + 11, GREY, false);
      y += 40;
    }
    if (LearningClient.views().isEmpty()) {
      g.drawCenteredString(
          this.font, "No tracks synced. Join a world first.", this.width / 2, 80, 0xFFFF5555);
    }
    if (LearningClient.listening()) {
      g.drawString(this.font, "LISTENING...", 20, this.height - 54, 0xFF55FF55, false);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }
}
