package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.SpellDefinition;
import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.core.SpellProgression;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Quest-book style skill tree for action spells and their activator words. */
public final class SkillBookScreen extends Screen {
  private static final LearningCatalog CATALOG = LearningCatalog.loadDefault();
  private static final List<SpellDefinition> SPELLS = SpellDefinition.builtins();
  private static final int GOLD = 0xFFFFD24A;
  private static final int GREY = 0xFF9FB0D6;
  private static final int GREEN = 0xFF55FF55;
  private static final int CYAN = 0xFF66E3FF;
  private static final int RED = 0xFFFF5555;
  private static final int TOP = 38;
  private static final int CARD_H = 124;
  private static final int CARD_GAP = 8;

  public SkillBookScreen() {
    super(Component.literal("Skill Book"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  public void refresh() {
    this.init();
  }

  @Override
  protected void init() {
    this.clearWidgets();
    boolean starterChosen = !LearningClient.starterSpell().isBlank();
    int theory = LearningClient.theoryPoints();
    for (int i = 0; i < SPELLS.size(); i++) {
      SpellDefinition spell = SPELLS.get(i);
      int cardY = TOP + i * (CARD_H + CARD_GAP);
      int level = LearningClient.spellLevel(spell.id());
      String label;
      boolean active;
      boolean choose = !starterChosen;
      boolean startTest = false;
      if (choose) {
        label = "Choose starter";
        active = true;
      } else if (level >= SpellProgression.MAX_LEVEL) {
        label = "MAX";
        active = false;
      } else {
        int target = SpellProgression.nextTargetLevel(level);
        int required = SpellProgression.theoryRequired(target);
        if (theory >= required) {
          label = "Test Lv" + target;
          active = true;
          startTest = true;
        } else {
          label = "Theory " + theory + "/" + required;
          active = false;
        }
      }
      final boolean doStartTest = startTest;
      Button button =
          Button.builder(
                  Component.literal(label),
                  b -> {
                    if (doStartTest) {
                      LearningClient.startSkillTest(spell.id());
                    } else {
                      LearningClient.sendChooseSpell(spell.id());
                    }
                  })
              .bounds(this.width - 138, cardY + 16, 108, 20)
              .build();
      button.active = active;
      this.addRenderableWidget(button);
    }
    this.addRenderableWidget(
        Button.builder(Component.literal("Close"), b -> this.onClose())
            .bounds(this.width - 96, this.height - 30, 76, 20)
            .build());
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    int theory = LearningClient.theoryPoints();
    g.drawCenteredString(this.font, "SKILL BOOK · Theory " + theory, this.width / 2, 10, GOLD);
    String starter = LearningClient.starterSpell();
    String subtitle =
        starter.isBlank()
            ? "Pick ONE starter spell. Theory + skill tests unlock and upgrade."
            : "Starter: " + LearningClient.spellName(starter) + " · upgrade with theory + tests";
    g.drawCenteredString(this.font, subtitle, this.width / 2, 22, GREY);

    String track = LearningClient.activeTrack();
    var pack = CATALOG.pack(track);
    for (int i = 0; i < SPELLS.size(); i++) {
      SpellDefinition spell = SPELLS.get(i);
      int cardY = TOP + i * (CARD_H + CARD_GAP);
      int level = LearningClient.spellLevel(spell.id());
      boolean unlocked = level > 0;
      g.fill(20, cardY, this.width - 20, cardY + CARD_H, 0xCC101624);
      g.renderOutline(20, cardY, this.width - 40, CARD_H, unlocked ? 0xFF345078 : 0xFF3A2430);

      String title =
          spell.displayName()
              + (unlocked ? " · Lv " + level : " · LOCKED")
              + (spell.id().equals(starter) ? " · starter" : "");
      g.drawString(this.font, title, 30, cardY + 7, unlocked ? GREEN : GOLD, false);
      g.drawString(this.font, spell.description(), 30, cardY + 19, GREY, false);

      String requirement;
      int reqColor;
      if (starter.isBlank()) {
        requirement = "Pick this as your free starter spell";
        reqColor = CYAN;
      } else if (level >= SpellProgression.MAX_LEVEL) {
        requirement = "Mastered — maximum level";
        reqColor = GREEN;
      } else {
        int target = SpellProgression.nextTargetLevel(level);
        int reqTheory = SpellProgression.theoryRequired(target);
        int reqTrial = SpellProgression.trialRequired(target);
        requirement =
            "Next Lv"
                + target
                + ": Theory "
                + theory
                + "/"
                + reqTheory
                + " · test "
                + reqTrial
                + " words";
        reqColor = theory >= reqTheory ? GREEN : GOLD;
      }
      g.drawString(this.font, requirement, 30, cardY + 31, reqColor, false);
      int previewLevel = unlocked ? level : 1;
      g.drawString(
          this.font,
          (unlocked ? "Effect: " : "At Lv1: ") + effectSummary(spell, previewLevel),
          30,
          cardY + 43,
          CYAN,
          false);

      String activators = "";
      if (pack != null) {
        List<WordEntry> words = SpellProgression.activators(pack.words(), spell.id());
        activators = words.stream().map(WordEntry::word).collect(Collectors.joining(", "));
      }
      String activatorLine = "Activator words: " + (activators.isBlank() ? "none" : activators);
      int textWidth = Math.max(120, this.width - 30 - 128);
      int y = cardY + 57;
      for (var line : this.font.split(Component.literal(activatorLine), textWidth)) {
        if (y > cardY + CARD_H - 10) {
          g.drawString(this.font, "...", 30, y, RED, false);
          break;
        }
        g.drawString(this.font, line, 30, y, 0xFFE6EAFF, false);
        y += 10;
      }
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private static String effectSummary(SpellDefinition spell, int level) {
    int cooldown = SpellProgression.cooldownMs(spell.cooldownMs(), level) / 1000;
    return switch (spell.id()) {
      case "dash" ->
          String.format(Locale.ROOT, "dash x%.2f", SpellProgression.dashVelocity(level))
              + " · cooldown "
              + cooldown
              + "s";
      case "haste" ->
          "Haste "
              + SpellProgression.hasteAmplifier(level)
              + " · "
              + SpellProgression.hasteSeconds(level)
              + "s · cooldown "
              + cooldown
              + "s";
      case "prospect" ->
          "radius "
              + SpellProgression.prospectRadius(level)
              + " blocks · cooldown "
              + cooldown
              + "s";
      default -> "cooldown " + cooldown + "s";
    };
  }
}
