package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.net.LearningNet;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Small in-game codex: day's word, charges and spell entry points for both tracks. */
public final class LearningScreen extends Screen {
  private static final int GOLD = 0xFFFFD24A;
  private static final int GREY = 0xFF9FB0D6;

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
              .bounds(20, y, Math.min(300, this.width - 40), 20)
              .build());
      y += 24;
    }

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
        Button.builder(Component.literal("Quick cast"), b -> LearningClient.quickCast())
            .bounds(240, btnY, 104, 20)
            .build());
    this.addRenderableWidget(
        Button.builder(Component.literal("Theory"), b -> LearningClient.openTheory())
            .bounds(350, btnY, 76, 20)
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

  private void rebuild() {
    this.init();
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    g.drawCenteredString(this.font, "LEARNING CODEX", this.width / 2, 12, GOLD);
    g.drawCenteredString(
        this.font,
        "R = quick cast · V = voice recall · /learn = this screen",
        this.width / 2,
        24,
        GREY);

    int y = 70;
    for (LearningNet.TrackView view : LearningClient.views()) {
      boolean active = view.track().equals(LearningClient.activeTrack());
      int color = active ? 0xFF55FF55 : 0xFFE6EAFF;
      String title =
          (active ? "▶ " : "  ")
              + view.title()
              + "  ·  "
              + view.charges()
              + " charges  ·  "
              + LearningClient.spellName(view.spell());
      g.drawString(this.font, title, 20, y, color, false);
      g.drawString(
          this.font,
          "    Say: " + view.prompt() + "   [" + view.track() + "]",
          20,
          y + 11,
          GREY,
          false);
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
