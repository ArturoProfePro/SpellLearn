package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.SpellDefinition;
import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.core.SpellProgression;
import com.freestyle.mod.learning.core.WordDifficulty;
import com.freestyle.mod.learning.net.LearningNet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** RPG grimoire of active skills, their levels, activators and unlock tests. */
public final class SkillBookScreen extends Screen {
  private static final LearningCatalog CATALOG = LearningCatalog.loadDefault();
  private static final List<SpellDefinition> SPELLS = SpellDefinition.builtins();
  private static final int PER_PAGE = 4;
  private static final int COLS = 2;
  private static final int ROWS = 2;
  private static final int GAP = 10;

  private int page;
  private boolean trialFocusDone;
  private int margin;
  private int contentTop;
  private int cardW;
  private int cardH;

  public SkillBookScreen() {
    super(Component.literal("Skill Grimoire"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private int pageCount() {
    return Math.max(1, (SPELLS.size() + PER_PAGE - 1) / PER_PAGE);
  }

  private int cardX(int slot) {
    int col = slot % COLS;
    return this.margin + col * (this.cardW + GAP);
  }

  private int cardY(int slot) {
    int row = slot / COLS;
    return this.contentTop + row * (this.cardH + GAP);
  }

  private void computeLayout() {
    this.margin = Math.max(14, Math.min(24, this.width / 32));
    this.contentTop = 54;
    int bottom = this.height - 38;
    int contentH = Math.max(120, bottom - this.contentTop);
    this.cardW = Math.max(150, (this.width - 2 * this.margin - GAP) / COLS);
    this.cardH = Math.max(92, (contentH - GAP) / ROWS);
  }

  public void refresh() {
    this.init();
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.computeLayout();
    int pages = this.pageCount();
    int trialIndex = indexOfSpell(LearningClient.trialSpell());
    if (!this.trialFocusDone && LearningClient.isTrialActive() && trialIndex >= 0) {
      this.page = trialIndex / PER_PAGE;
      this.trialFocusDone = true;
    }
    this.page = Math.max(0, Math.min(pages - 1, this.page));

    boolean starterChosen = !LearningClient.starterSpell().isBlank();
    int progress = LearningClient.progressPoints();
    int unlockedCount = LearningClient.unlockedSpellIds().size();
    int start = this.page * PER_PAGE;
    int end = Math.min(SPELLS.size(), start + PER_PAGE);
    for (int i = start; i < end; i++) {
      SpellDefinition spell = SPELLS.get(i);
      int slot = i - start;
      int x = this.cardX(slot);
      int y = this.cardY(slot);
      int actionW = 116;
      int actionH = 20;
      int actionX = x + this.cardW - actionW - 10;
      int actionY = y + this.cardH - actionH - 8;
      int level = LearningClient.spellLevel(spell.id());
      boolean trialHere =
          LearningClient.isTrialActive() && spell.id().equals(LearningClient.trialSpell());
      String label;
      boolean active;
      boolean startTest = false;
      if (trialHere) {
        label = "Test " + LearningClient.trialSuccesses() + "/" + LearningClient.trialRequired();
        active = false;
      } else if (!starterChosen) {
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
      this.addRenderableWidget(
          LearningUi.RpgButton.of(
              actionX,
              actionY,
              actionW,
              actionH,
              label,
              b -> {
                if (doStartTest) {
                  LearningClient.startSkillTest(spell.id());
                } else {
                  LearningClient.sendChooseSpell(spell.id());
                }
              },
              LearningUi.spellAccent(spell.id()),
              null));
    }

    int footerY = this.height - 28;
    List<LearningNet.TrackView> views = LearningClient.views();
    int switchW = 112;
    var switchBtn =
        LearningUi.RpgButton.of(
            this.margin,
            footerY,
            switchW,
            20,
            "Track: " + LearningClient.activeTrack().toUpperCase(Locale.ROOT),
            b -> {
              if (views.size() > 1) {
                int current = 0;
                for (int i = 0; i < views.size(); i++) {
                  if (views.get(i).track().equals(LearningClient.activeTrack())) {
                    current = i;
                    break;
                  }
                }
                LearningClient.sendSetTrack(views.get((current + 1) % views.size()).track());
                this.page = 0;
                this.rebuild();
              }
            },
            LearningUi.CYAN,
            "minecraft:compass");
    switchBtn.active = views.size() > 1;
    this.addRenderableWidget(switchBtn);

    int centerX = this.width / 2;
    int pageW = 56;
    var prev =
        LearningUi.RpgButton.of(
            centerX - pageW - 2,
            footerY,
            pageW,
            20,
            "Prev",
            b -> {
              this.page = Math.floorMod(this.page - 1, pages);
              this.rebuild();
            },
            LearningUi.GOLD,
            null);
    prev.active = pages > 1;
    this.addRenderableWidget(prev);
    var next =
        LearningUi.RpgButton.of(
            centerX + 2,
            footerY,
            pageW,
            20,
            "Next",
            b -> {
              this.page = Math.floorMod(this.page + 1, pages);
              this.rebuild();
            },
            LearningUi.GOLD,
            null);
    next.active = pages > 1;
    this.addRenderableWidget(next);

    int closeW = 66;
    int closeX = this.width - this.margin - closeW;
    this.addRenderableWidget(
        LearningUi.RpgButton.of(
            closeX, footerY, closeW, 20, "Close", b -> this.onClose(), LearningUi.RED, null));
    if (LearningClient.isTrialActive()) {
      int cancelW = 84;
      this.addRenderableWidget(
          LearningUi.RpgButton.of(
              closeX - cancelW - 4,
              footerY,
              cancelW,
              20,
              "Cancel test",
              b -> LearningClient.cancelSkillTest(),
              LearningUi.PURPLE,
              null));
    }
  }

  private void rebuild() {
    this.init();
  }

  private static int indexOfSpell(String spellId) {
    for (int i = 0; i < SPELLS.size(); i++) {
      if (SPELLS.get(i).id().equals(spellId)) {
        return i;
      }
    }
    return -1;
  }

  @Override
  public boolean keyPressed(int key, int scan, int mods) {
    if (key == 263 || key == 267) {
      this.page = Math.floorMod(this.page - 1, this.pageCount());
      this.rebuild();
      return true;
    }
    if (key == 262 || key == 266) {
      this.page = Math.floorMod(this.page + 1, this.pageCount());
      this.rebuild();
      return true;
    }
    return super.keyPressed(key, scan, mods);
  }

  @Override
  public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
    if (this.pageCount() > 1 && delta != 0.0) {
      int step = delta > 0.0 ? -1 : 1;
      this.page = Math.floorMod(this.page + step, this.pageCount());
      this.rebuild();
      return true;
    }
    return super.mouseScrolled(mouseX, mouseY, delta);
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    this.computeLayout();
    LearningUi.backdrop(g, this.width, this.height);
    this.renderHeader(g);
    this.renderCards(g);
    g.drawCenteredString(
        this.font,
        "Page " + (this.page + 1) + "/" + this.pageCount() + " · wheel/arrows to turn pages",
        this.width / 2,
        this.height - 40,
        LearningUi.MUTED);
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderHeader(GuiGraphics g) {
    int x = this.margin;
    LearningUi.iconFrame(g, "irons_spellbooks:copper_spell_book", x, 9, 28, LearningUi.GOLD, true);
    g.pose().pushPose();
    g.pose().translate(x + 36.0F, 10.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "SKILL GRIMOIRE", 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    int unlocked = LearningClient.unlockedSpellIds().size();
    g.drawString(
        this.font,
        "Track: "
            + LearningClient.activeTrack().toUpperCase(Locale.ROOT)
            + " · "
            + unlocked
            + "/"
            + SPELLS.size()
            + " skills · Progress "
            + LearningClient.progressPoints()
            + " · binds adapt to mistakes/mastery",
        x + 36,
        27,
        LearningUi.MUTED,
        false);
    String starter = LearningClient.starterSpell();
    String info =
        starter.isBlank()
            ? "Choose ONE free starter skill"
            : "Starter: " + LearningClient.spellName(starter) + " · R + remembered word casts";
    int iw = LearningUi.badgeWidth(this.font, info);
    LearningUi.badge(
        g,
        this.font,
        Math.max(x + 220, this.width - this.margin - iw),
        15,
        info,
        starter.isBlank() ? LearningUi.GOLD : LearningUi.GREEN);
    if (LearningClient.isTrialActive()) {
      String trial =
          "SKILL TEST "
              + LearningClient.trialSuccesses()
              + "/"
              + LearningClient.trialRequired()
              + " · "
              + LearningClient.shortSpellName(LearningClient.trialSpell());
      int tw = LearningUi.badgeWidth(this.font, trial);
      LearningUi.badge(g, this.font, this.width - this.margin - tw, 31, trial, LearningUi.PURPLE);
    }
  }

  private void renderCards(GuiGraphics g) {
    String track = LearningClient.activeTrack();
    var pack = CATALOG.pack(track);
    String starter = LearningClient.starterSpell();
    int progress = LearningClient.progressPoints();
    int unlockedCount = LearningClient.unlockedSpellIds().size();
    int start = this.page * PER_PAGE;
    int end = Math.min(SPELLS.size(), start + PER_PAGE);
    for (int i = start; i < end; i++) {
      SpellDefinition spell = SPELLS.get(i);
      int slot = i - start;
      int x = this.cardX(slot);
      int y = this.cardY(slot);
      int w = this.cardW;
      int h = this.cardH;
      int level = LearningClient.spellLevel(spell.id());
      boolean unlocked = level > 0;
      boolean trialHere =
          LearningClient.isTrialActive() && spell.id().equals(LearningClient.trialSpell());
      boolean highlighted = unlocked || trialHere || starter.isBlank();
      int accent = LearningUi.spellAccent(spell.id());
      LearningUi.panel(g, x, y, w, h, highlighted);
      if (unlocked || trialHere) {
        LearningUi.border(g, x, y, w, h, trialHere ? LearningUi.PURPLE : accent);
      }
      g.fill(x + 1, y + 8, x + 4, y + h - 8, accent);

      LearningUi.iconFrame(
          g, LearningUi.spellIcon(spell.id()), x + 10, y + 10, 34, accent, unlocked || trialHere);
      String name = spell.displayName();
      int nameX = x + 52;
      int nameMax = w - 52 - 12;
      if (trialHere) {
        String badge =
            "TEST " + LearningClient.trialSuccesses() + "/" + LearningClient.trialRequired();
        int bw = LearningUi.badgeWidth(this.font, badge);
        LearningUi.badge(g, this.font, x + w - bw - 8, y + 8, badge, LearningUi.PURPLE);
        nameMax -= bw + 2;
      }
      g.drawString(
          this.font, clip(name, nameMax), nameX, y + 10, unlocked ? accent : LearningUi.GOLD, true);
      String rank = level > 0 ? "Lv " + level + " " + LearningUi.stars(level, 3) : "Locked";
      g.drawString(
          this.font, rank, nameX, y + 22, unlocked ? LearningUi.GOLD : LearningUi.MUTED, false);
      this.drawScaled(g, spell.description(), nameX, y + 36, w - 64, LearningUi.MUTED, false);

      WordEntry boundWord = LearningClient.boundWord(track, spell.id());
      int difficulty = LearningClient.boundDifficulty(boundWord, spell.id());
      int previewLevel = unlocked ? level : 1;
      this.drawScaled(
          g,
          (unlocked ? "Effect: " : "At Lv1: ") + effectSummary(spell, previewLevel, difficulty),
          nameX,
          y + 50,
          w - 64,
          LearningUi.CYAN,
          false);

      int dividerY = y + 65;
      if (h > 110) {
        LearningUi.divider(g, x + 10, dividerY, w - 20, LearningUi.BORDER_DIM);
      }
      int voiceY = dividerY + 7;
      g.drawString(
          this.font, "DYNAMIC VOICE ACTIVATOR", x + 12, voiceY, LearningUi.GOLD_DARK, false);
      String voiceLine;
      int voiceColor;
      if (boundWord == null) {
        voiceLine = "Not bound yet";
        voiceColor = LearningUi.MUTED;
      } else {
        voiceLine =
            boundWord.word()
                + "  ["
                + WordDifficulty.label(difficulty)
                + "]"
                + (unlocked ? "  · press R and speak it" : "");
        voiceColor = LearningUi.difficultyColor(difficulty);
      }
      int voiceMax = w - 24;
      this.drawScaled(g, voiceLine, x + 12, voiceY + 12, voiceMax, voiceColor, false);

      int reqY = voiceY + 28;
      String requirement;
      int reqColor;
      if (starter.isBlank()) {
        requirement = "Pick this as your starter skill";
        reqColor = LearningUi.CYAN;
      } else if (level >= SpellProgression.MAX_LEVEL) {
        requirement = "Mastered — maximum level";
        reqColor = LearningUi.GREEN;
      } else {
        int target = SpellProgression.nextTargetLevel(level);
        int reqProgress = SpellProgression.progressRequired(level, unlockedCount);
        int reqTrial = SpellProgression.trialRequired(target);
        requirement =
            (level == 0 ? "Unlock" : "Next Lv" + target)
                + ": progress "
                + progress
                + "/"
                + reqProgress
                + " · test "
                + reqTrial
                + " words";
        reqColor = progress >= reqProgress ? LearningUi.GREEN : LearningUi.GOLD;
      }
      if (reqY + 10 < y + h - 8) {
        this.drawScaled(g, requirement, x + 12, reqY, w - 24, reqColor, false);
      }
      if (starter.isBlank()) {
        int barW = Math.max(30, w - 24);
        int barY = reqY + 12;
        if (barY + 6 < y + h - 8) {
          LearningUi.progressBar(g, x + 12, barY, barW, 6, 0.0F, accent);
        }
      } else if (level < SpellProgression.MAX_LEVEL) {
        int req = SpellProgression.progressRequired(level, unlockedCount);
        int barW = Math.max(30, w - 24);
        int barY = reqY + 12;
        if (barY + 6 < y + h - 8 && req > 0) {
          float pct = progress / (float) req;
          LearningUi.progressBar(
              g, x + 12, barY, barW, 6, pct, progress >= req ? LearningUi.GREEN : accent);
        }
      }
    }
  }

  private static String effectSummary(SpellDefinition spell, int level, int difficulty) {
    int cooldown = SpellProgression.cooldownMs(spell.cooldownMs(), level) / 1000;
    String effect =
        switch (spell.id()) {
          case "dash" ->
              String.format(
                  Locale.ROOT, "dash x%.2f", SpellProgression.dashVelocity(level, difficulty));
          case "haste" ->
              "Haste "
                  + SpellProgression.hasteAmplifier(level)
                  + " · "
                  + SpellProgression.hasteSeconds(level, difficulty)
                  + "s";
          case "prospect" ->
              "radius " + SpellProgression.prospectRadius(level, difficulty) + " blocks";
          case "heal" -> "heal " + SpellProgression.healAmount(level, difficulty) + " HP";
          case "shield" ->
              "shield "
                  + SpellProgression.shieldAmount(level, difficulty)
                  + " HP · "
                  + SpellProgression.shieldSeconds(level, difficulty)
                  + "s";
          case "fireball" -> SpellProgression.fireballCount(level) + " ember bolt(s)";
          case "frost" ->
              "radius "
                  + SpellProgression.frostRadius(level, difficulty)
                  + " · freeze "
                  + SpellProgression.frostTicks(level, difficulty) / 20
                  + "s";
          case "leap" ->
              String.format(
                  Locale.ROOT, "leap x%.2f", SpellProgression.leapVelocity(level, difficulty));
          case "lightning" ->
              String.format(
                  Locale.ROOT,
                  "%.0f dmg · range %d",
                  SpellProgression.lightningDamage(level, difficulty),
                  SpellProgression.lightningRange(level));
          case "veil" -> "invisible " + SpellProgression.veilSeconds(level, difficulty) + "s";
          case "lumen" -> "night vision " + SpellProgression.lumenSeconds(level, difficulty) + "s";
          case "strength" ->
              "Strength "
                  + SpellProgression.strengthAmplifier(level)
                  + " · "
                  + SpellProgression.strengthSeconds(level, difficulty)
                  + "s";
          case "tide" ->
              "water breathing "
                  + SpellProgression.tideSeconds(level, difficulty)
                  + "s · grace "
                  + SpellProgression.tideGraceSeconds(level, difficulty)
                  + "s";
          default -> "effect";
        };
    return effect + " · cooldown " + cooldown + "s";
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
