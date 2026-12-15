package com.freestyle.mod.learning.client;

import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.core.WordDifficulty;
import com.freestyle.mod.learning.net.LearningNet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Grimoire of the player's equipped Iron's spellbook. Each spell in the book is paired with a
 * dynamic vocabulary activator word; R + remembered word casts that Iron's spell through the book.
 */
public final class GrimoireScreen extends Screen {
  private static final LearningCatalog CATALOG = LearningCatalog.loadDefault();
  private static final int PER_PAGE = 4;
  private static final int COLS = 2;
  private static final int ROWS = 2;
  private static final int GAP = 10;

  private int page;
  private int margin;
  private int contentTop;
  private int cardW;
  private int cardH;

  public GrimoireScreen() {
    super(Component.literal("Spellbook Grimoire"));
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  private List<String> spells() {
    return LearningClient.equippedSpellIds();
  }

  private int pageCount() {
    return Math.max(1, (this.spells().size() + PER_PAGE - 1) / PER_PAGE);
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
    this.contentTop = 58;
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
    this.page = Math.max(0, Math.min(pages - 1, this.page));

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
  }

  private void rebuild() {
    this.init();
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
    if (this.pageCount() > 1) {
      g.drawCenteredString(
          this.font,
          "Page " + (this.page + 1) + "/" + this.pageCount() + " · wheel/arrows to turn pages",
          this.width / 2,
          this.height - 40,
          LearningUi.MUTED);
    }
    super.render(g, mouseX, mouseY, partialTick);
  }

  private void renderHeader(GuiGraphics g) {
    int x = this.margin;
    LearningUi.iconFrame(g, "irons_spellbooks:copper_spell_book", x, 9, 28, LearningUi.GOLD, true);
    g.pose().pushPose();
    g.pose().translate(x + 36.0F, 10.0F, 0.0F);
    g.pose().scale(1.25F, 1.25F, 1.0F);
    g.drawString(this.font, "SPELLBOOK GRIMOIRE", 0, 0, LearningUi.GOLD, true);
    g.pose().popPose();
    int spells = this.spells().size();
    g.drawString(
        this.font,
        "Track: "
            + LearningClient.activeTrack().toUpperCase(Locale.ROOT)
            + " · "
            + spells
            + " spell(s) in book · "
            + LearningClient.spellBindings().size()
            + " bound word(s) · words adapt to mistakes/mastery",
        x + 36,
        28,
        LearningUi.MUTED,
        false);
    String info =
        spells == 0
            ? "Equip an Iron's spellbook (G Curios) or hold one"
            : "R + remembered word casts the Iron's spell · mana/cooldown from book";
    int iw = LearningUi.badgeWidth(this.font, info);
    LearningUi.badge(
        g,
        this.font,
        Math.max(x + 220, this.width - this.margin - iw),
        15,
        info,
        spells == 0 ? LearningUi.GOLD : LearningUi.GREEN);
  }

  private void renderCards(GuiGraphics g) {
    String track = LearningClient.activeTrack();
    List<String> spells = this.spells();
    if (spells.isEmpty()) {
      int panelW = Math.min(520, this.width - 60);
      int panelX = (this.width - panelW) / 2;
      int panelY = this.contentTop + 20;
      LearningUi.panel(g, panelX, panelY, panelW, 108, true);
      g.drawCenteredString(
          this.font, "No spellbook spells synced.", this.width / 2, panelY + 20, LearningUi.GOLD);
      g.drawCenteredString(
          this.font,
          "Equip an Iron's spellbook in Curios (G) or hold it, then reopen the Grimoire [L].",
          this.width / 2,
          panelY + 40,
          LearningUi.TEXT);
      g.drawCenteredString(
          this.font,
          "Spells in your book are bound to words from your active learning track.",
          this.width / 2,
          panelY + 58,
          LearningUi.MUTED);
      g.drawCenteredString(
          this.font,
          "Press R, say the remembered word, and the spell casts through your book.",
          this.width / 2,
          panelY + 76,
          LearningUi.MUTED);
      return;
    }
    int pages = this.pageCount();
    int start = this.page * PER_PAGE;
    int end = Math.min(spells.size(), start + PER_PAGE);
    var pack = CATALOG.pack(track);
    for (int i = start; i < end; i++) {
      String spellId = spells.get(i);
      int slot = i - start;
      int x = this.cardX(slot);
      int y = this.cardY(slot);
      int w = this.cardW;
      int h = this.cardH;
      int level = LearningClient.spellLevel(spellId);
      int accent = LearningUi.GOLD;
      LearningUi.panel(g, x, y, w, h, true);
      LearningUi.border(g, x, y, w, h, accent);
      g.fill(x + 1, y + 8, x + 4, y + h - 8, accent);
      LearningUi.iconFrame(
          g, "irons_spellbooks:copper_spell_book", x + 10, y + 10, 34, accent, true);
      String name = LearningClient.spellName(spellId);
      int nameX = x + 52;
      int nameMax = w - 52 - 12;
      g.drawString(this.font, clip(name, nameMax), nameX, y + 10, accent, true);
      g.drawString(
          this.font,
          "Iron's spell · Lv " + Math.max(1, level),
          nameX,
          y + 22,
          LearningUi.GOLD,
          false);
      String desc = LearningClient.spellDescription(spellId);
      if (desc == null || desc.isBlank()) {
        desc = "Bound to your equipped spellbook.";
      }
      this.drawScaled(g, desc, nameX, y + 36, w - 64, LearningUi.MUTED, false);
      int dividerY = y + 52;
      if (h > 96) {
        LearningUi.divider(g, x + 10, dividerY, w - 20, LearningUi.BORDER_DIM);
      }
      int voiceY = dividerY + 7;
      g.drawString(
          this.font, "DYNAMIC VOICE ACTIVATOR", x + 12, voiceY, LearningUi.GOLD_DARK, false);
      WordEntry boundWord =
          track == null || spellId == null ? null : LearningClient.boundWord(track, spellId);
      int difficulty = LearningClient.boundDifficulty(boundWord, spellId);
      String voiceLine;
      int voiceColor;
      if (boundWord == null) {
        voiceLine = "Not bound yet — reopen after next sync";
        voiceColor = LearningUi.MUTED;
      } else {
        voiceLine =
            boundWord.word()
                + "  ["
                + WordDifficulty.label(difficulty)
                + "]  · press R and speak it";
        voiceColor = LearningUi.difficultyColor(difficulty);
      }
      this.drawScaled(g, voiceLine, x + 12, voiceY + 12, w - 24, voiceColor, false);
      int bottomY = y + h - 16;
      if (bottomY > voiceY + 24) {
        this.drawScaled(
            g,
            "Cast via Iron's Spells — book slot, mana and cooldown are checked by the spellbook.",
            x + 12,
            bottomY,
            w - 24,
            LearningUi.MUTED,
            false);
      }
    }
    if (pages > 1 && end > start) {
      this.drawScaled(
          g,
          "Bound words rotate from mistakes, mastery and IELTS imports; your equipped book decides which spells are castable.",
          this.margin,
          this.height - 40,
          this.width - 2 * this.margin,
          LearningUi.MUTED,
          false);
    }
  }

  private void drawScaled(
      GuiGraphics g, String text, int x, int y, int maxWidth, int color, boolean shadow) {
    if (text == null || text.isEmpty() || maxWidth <= 4) {
      return;
    }
    String clipped = clip(text, maxWidth);
    float scale = Math.min(1.0F, maxWidth / (float) Math.max(1, this.font.width(clipped)));
    g.pose().pushPose();
    g.pose().translate(x, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(this.font, clipped, 0, 0, color, shadow);
    g.pose().popPose();
  }

  private String clip(String text, int maxWidth) {
    if (text == null || this.font.width(text) <= maxWidth) {
      return text == null ? "" : text;
    }
    String suffix = "...";
    int end = text.length();
    while (end > 1 && this.font.width(text.substring(0, end) + suffix) > maxWidth) {
      end--;
    }
    return text.substring(0, end) + suffix;
  }
}
