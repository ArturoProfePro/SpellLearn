package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.SpellDefinition;
import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.core.SpellProgression;
import java.util.List;
import java.util.Locale;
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
  private static final int TOP = 36;
  private static final int CARD_GAP = 6;
  private static final int BOTTOM_RESERVED = 44;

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

  private int cardHeight() {
    int available = Math.max(150, this.height - TOP - BOTTOM_RESERVED);
    return Math.max(72, Math.min(116, (available - CARD_GAP * 2) / 3));
  }

  private int cardY(int index) {
    return TOP + index * (cardHeight() + CARD_GAP);
  }

  @Override
  protected void init() {
    this.clearWidgets();
    boolean starterChosen = !LearningClient.starterSpell().isBlank();
    String equipped = LearningClient.equippedSpell();
    int progress = LearningClient.progressPoints();
    int unlockedCount = unlockedSpells(starterChosen);
    int cardH = cardHeight();
    for (int i = 0; i < SPELLS.size(); i++) {
      SpellDefinition spell = SPELLS.get(i);
      int cardY = cardY(i);
      int level = LearningClient.spellLevel(spell.id());
      boolean trialHere =
          LearningClient.isTrialActive() && spell.id().equals(LearningClient.trialSpell());
      String label;
      boolean active;
      boolean startTest = false;
      boolean choose = !starterChosen;
      if (trialHere) {
        label = "Test " + LearningClient.trialSuccesses() + "/" + LearningClient.trialRequired();
        active = false;
      } else if (choose) {
        label = "Choose starter";
        active = true;
      } else if (level >= SpellProgression.MAX_LEVEL) {
        label = "MAX";
        active = false;
      } else {
        int target = SpellProgression.nextTargetLevel(level);
        int required = SpellProgression.progressRequired(level, unlockedCount);
        if (progress >= required) {
          label = level == 0 ? "Unlock test" : "Test Lv" + target;
          active = true;
          startTest = true;
        } else {
          label = "Progress " + progress + "/" + required;
          active = false;
        }
      }
      final boolean doStartTest = startTest;
      Button action =
          Button.builder(
                  Component.literal(label),
                  b -> {
                    if (doStartTest) {
                      LearningClient.startSkillTest(spell.id());
                    } else {
                      LearningClient.sendChooseSpell(spell.id());
                    }
                  })
              .bounds(this.width - 138, cardY + 12, 108, 20)
              .build();
      action.active = active;
      this.addRenderableWidget(action);

      if (starterChosen && level > 0 && cardH >= 74) {
        boolean isEquipped = spell.id().equals(equipped);
        Button equip =
            Button.builder(
                    Component.literal(isEquipped ? "Equipped" : "Equip"),
                    b -> LearningClient.sendEquipSpell(spell.id()))
                .bounds(this.width - 138, cardY + 36, 108, 20)
                .build();
        equip.active = !isEquipped;
        this.addRenderableWidget(equip);
      }
    }
    if (LearningClient.isTrialActive()) {
      this.addRenderableWidget(
          Button.builder(Component.literal("Cancel test"), b -> LearningClient.cancelSkillTest())
              .bounds(this.width - 196, this.height - 30, 90, 20)
              .build());
    }
    this.addRenderableWidget(
        Button.builder(Component.literal("Close"), b -> this.onClose())
            .bounds(this.width - 96, this.height - 30, 76, 20)
            .build());
  }

  private static int unlockedSpells(boolean starterChosen) {
    int count = 0;
    for (SpellDefinition spell : SPELLS) {
      if (LearningClient.spellLevel(spell.id()) > 0) {
        count++;
      }
    }
    if (count == 0 && starterChosen) {
      count = 1;
    }
    return count;
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0E17);
    int progress = LearningClient.progressPoints();
    String title = "SKILL BOOK · Progress " + progress;
    if (LearningClient.isTrialActive()) {
      title +=
          " · TEST "
              + LearningClient.trialSuccesses()
              + "/"
              + LearningClient.trialRequired()
              + " "
              + LearningClient.shortSpellName(LearningClient.trialSpell());
    }
    g.drawCenteredString(this.font, title, this.width / 2, 8, GOLD);
    String starter = LearningClient.starterSpell();
    String equipped = LearningClient.equippedSpell();
    String subtitle =
        starter.isBlank()
            ? "Pick ONE free starter spell. Progress + skill tests unlock and upgrade."
            : "Starter: "
                + LearningClient.spellName(starter)
                + " · Equipped: "
                + LearningClient.spellName(equipped);
    g.drawCenteredString(this.font, subtitle, this.width / 2, 20, GREY);

    String track = LearningClient.activeTrack();
    var pack = CATALOG.pack(track);
    int unlockedCount = unlockedSpells(!starter.isBlank());
    int cardH = cardHeight();
    for (int i = 0; i < SPELLS.size(); i++) {
      SpellDefinition spell = SPELLS.get(i);
      int cardY = cardY(i);
      int level = LearningClient.spellLevel(spell.id());
      boolean unlocked = level > 0;
      boolean trialHere =
          LearningClient.isTrialActive() && spell.id().equals(LearningClient.trialSpell());
      g.fill(20, cardY, this.width - 20, cardY + cardH, 0xCC101624);
      g.renderOutline(20, cardY, this.width - 40, cardH, unlocked ? 0xFF345078 : 0xFF3A2430);

      String titleLine =
          spell.displayName()
              + (unlocked ? " · Lv " + level : " · LOCKED")
              + (spell.id().equals(starter) ? " · starter" : "")
              + (spell.id().equals(equipped) ? " · equipped" : "")
              + (trialHere
                  ? " · TEST "
                      + LearningClient.trialSuccesses()
                      + "/"
                      + LearningClient.trialRequired()
                  : "");
      g.drawString(this.font, titleLine, 30, cardY + 6, unlocked ? GREEN : GOLD, false);
      g.drawString(this.font, spell.description(), 30, cardY + 16, GREY, false);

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
        int reqProgress = SpellProgression.progressRequired(level, unlockedCount);
        int reqTrial = SpellProgression.trialRequired(target);
        requirement =
            (level == 0 ? "Unlock" : "Next Lv" + target)
                + ": Progress "
                + progress
                + "/"
                + reqProgress
                + " · test "
                + reqTrial
                + " words";
        reqColor = progress >= reqProgress ? GREEN : GOLD;
      }
      g.drawString(this.font, requirement, 30, cardY + 26, reqColor, false);
      int previewLevel = unlocked ? level : 1;
      g.drawString(
          this.font,
          (unlocked ? "Effect: " : "At Lv1: ") + effectSummary(spell, previewLevel),
          30,
          cardY + 36,
          CYAN,
          false);

      int activatorCount = 0;
      if (pack != null) {
        List<WordEntry> words = SpellProgression.activators(pack.words(), spell.id());
        activatorCount = words.size();
      }
      String activatorLine =
          activatorCount > 0
              ? "Activators: "
                  + activatorCount
                  + " words in "
                  + track.toUpperCase(Locale.ROOT)
                  + " pack — recall them in the test"
              : "Activators: none in active pack";
      int textWidth = Math.max(120, this.width - 30 - 128);
      int y = cardY + 48;
      for (var line : this.font.split(Component.literal(activatorLine), textWidth)) {
        if (y > cardY + cardH - 10) {
          g.drawString(this.font, "...", 30, y, RED, false);
          break;
        }
        g.drawString(this.font, line, 30, y, 0xFFE6EAFF, false);
        y += 10;
      }
    }
    g.drawString(
        this.font,
        "EN progress: mastered/3 + IELTS · DE: theory + mastered/4",
        20,
        this.height - 24,
        GREY,
        false);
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
