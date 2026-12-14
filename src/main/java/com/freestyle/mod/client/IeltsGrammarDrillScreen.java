package com.freestyle.mod.client;

import com.freestyle.mod.battle.IeltsBank;
import com.freestyle.mod.battle.IeltsGrammarDrill;
import com.freestyle.mod.battle.IeltsMistake;
import com.freestyle.mod.battle.IeltsMistakeTracker;
import com.freestyle.mod.battle.IeltsSkill;
import com.freestyle.mod.net.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Fast 20-second Grammar Fix Micro-Drill targeting the player's own systematic IELTS errors. */
public final class IeltsGrammarDrillScreen extends Screen {
  private final int examId;
  private final int mobEntityId;
  private final String mobName;
  private final int tier;
  private final int targetScore;
  private final List<IeltsGrammarDrill.Item> items;
  private final List<IeltsMistake> missed = new ArrayList<>();
  private final List<Button> optionButtons = new ArrayList<>();
  private int currentIdx;
  private int selectedIdx = -1;
  private int correctCount;
  private boolean answeredCurrent;
  private boolean completed;
  private boolean resultSent;
  private int finalBand;
  private Button nextBtn;

  public IeltsGrammarDrillScreen(
      int examId, int mobEntityId, String mobName, int tier, int targetScore) {
    super(Component.literal("IELTS Grammar Fix Drill"));
    this.examId = examId;
    this.mobEntityId = mobEntityId;
    this.mobName = mobName == null ? "Grammar Coach" : mobName;
    this.tier = tier;
    this.targetScore = targetScore;
    Minecraft mc = Minecraft.getInstance();
    String pKey = mc != null && mc.player != null ? mc.player.getUUID().toString() : "";
    IeltsMistakeTracker.Snapshot snap = IeltsMistakeTracker.reloadAndSnapshot(pKey);
    this.items = IeltsGrammarDrill.buildDrill(snap, 3, new Random());
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    this.clearWidgets();
    this.optionButtons.clear();
    int panelW = Math.min(440, this.width - 28);
    int x0 = (this.width - panelW) / 2;
    int btnY = this.height - 34;

    if (!this.completed && this.currentIdx < this.items.size()) {
      IeltsGrammarDrill.Item item = this.items.get(this.currentIdx);
      int optY = Math.max(132, this.height / 2 - 18);
      for (int i = 0; i < item.options().size(); i++) {
        final int idx = i;
        String prefix = (char) ('A' + i) + ") ";
        Button b =
            Button.builder(
                    Component.literal(prefix + item.options().get(i)),
                    btn -> this.chooseOption(idx))
                .bounds(x0 + 14, optY + i * 26, panelW - 28, 22)
                .build();
        b.active = !this.answeredCurrent;
        this.optionButtons.add(b);
        this.addRenderableWidget(b);
      }
    }

    String nextLabel =
        this.completed
            ? "Close & Return"
            : (this.currentIdx + 1 >= this.items.size() ? "Finish Drill" : "Next Question ->");
    this.nextBtn =
        Button.builder(
                Component.literal(nextLabel),
                b -> {
                  if (this.completed) {
                    this.onClose();
                  } else if (this.answeredCurrent) {
                    this.advance();
                  }
                })
            .bounds(x0 + panelW - 140, btnY, 130, 20)
            .build();
    this.nextBtn.active = this.answeredCurrent || this.completed;
    this.addRenderableWidget(this.nextBtn);

    if (!this.completed) {
      this.addRenderableWidget(
          Button.builder(
                  Component.literal(this.mobEntityId >= 0 ? "Forfeit (-HP)" : "Cancel"),
                  b -> this.onClose())
              .bounds(x0 + 10, btnY, 96, 20)
              .build());
    }
  }

  private void chooseOption(int idx) {
    if (this.answeredCurrent || this.completed || this.currentIdx >= this.items.size()) {
      return;
    }
    this.selectedIdx = idx;
    this.answeredCurrent = true;
    IeltsGrammarDrill.Item item = this.items.get(this.currentIdx);
    if (idx == item.correctIndex()) {
      this.correctCount++;
    } else {
      String picked = idx >= 0 && idx < item.options().size() ? item.options().get(idx) : "(none)";
      String fix = item.options().get(item.correctIndex());
      this.missed.add(new IeltsMistake(item.category(), picked, fix, item.ruleRu(), -1.0F));
    }
    for (Button b : this.optionButtons) {
      b.active = false;
    }
    if (this.nextBtn != null) {
      this.nextBtn.active = true;
    }
  }

  private void advance() {
    if (this.currentIdx + 1 < this.items.size()) {
      this.currentIdx++;
      this.selectedIdx = -1;
      this.answeredCurrent = false;
      this.init();
      return;
    }
    this.completed = true;
    int total = Math.max(1, this.items.size());
    this.finalBand = this.correctCount == total ? 85 : (this.correctCount * 2 >= total ? 70 : 45);
    if (!this.missed.isEmpty()) {
      Minecraft mc = Minecraft.getInstance();
      String pKey = mc != null && mc.player != null ? mc.player.getUUID().toString() : "";
      IeltsMistakeTracker.recordSession(
          null, pKey, "Grammar Drill", "Micro-Drill", this.finalBand, this.missed);
    }
    if (!this.resultSent && this.examId >= 0) {
      this.resultSent = true;
      String summary = "Grammar Fix Drill · " + this.correctCount + "/" + total + " fixed";
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId,
              this.mobEntityId,
              IeltsSkill.WRITING.code,
              this.finalBand,
              this.targetScore,
              false,
              summary));
    }
    this.init();
  }

  @Override
  public void onClose() {
    if (!this.resultSent && this.examId >= 0) {
      this.resultSent = true;
      Net.toServer(
          new Net.IeltsExamResult(
              this.examId,
              this.mobEntityId,
              IeltsSkill.WRITING.code,
              0,
              this.targetScore,
              true,
              "Cancelled"));
    }
    super.onClose();
  }

  @Override
  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, 0xE60B0F19);
    int panelW = Math.min(440, this.width - 28);
    int x0 = (this.width - panelW) / 2;
    int y0 = 20;
    int y1 = this.height - 44;

    g.fill(x0 - 1, y0 - 1, x0 + panelW + 1, y1 + 1, 0xFF3A5A8C);
    g.fill(x0, y0, x0 + panelW, y1, 0xFF121826);

    String hdr =
        "20s GRAMMAR FIX DRILL · vs "
            + this.mobName
            + " · Target Band "
            + IeltsBank.formatBand(this.targetScore);
    g.drawString(this.font, hdr, x0 + 12, y0 + 10, 0xFFFFD24A, true);

    String prog =
        this.completed
            ? ("Done: " + this.correctCount + "/" + this.items.size())
            : ("Q " + (this.currentIdx + 1) + "/" + this.items.size());
    g.drawString(
        this.font, prog, x0 + panelW - 12 - this.font.width(prog), y0 + 10, 0xFF77E5FF, true);

    if (this.completed) {
      boolean pass = this.finalBand >= this.targetScore;
      int cy = y0 + 52;
      g.drawCenteredString(
          this.font,
          "DRILL COMPLETE — Band "
              + IeltsBank.formatBand(this.finalBand)
              + (pass ? " (PASS!)" : " (TRY AGAIN)"),
          this.width / 2,
          cy,
          pass ? 0xFF55FF55 : 0xFFFF6666);
      g.drawCenteredString(
          this.font,
          "Fixed " + this.correctCount + " / " + this.items.size() + " systematic grammar traps",
          this.width / 2,
          cy + 18,
          0xFFE6EAFF);
    } else if (this.currentIdx < this.items.size()) {
      IeltsGrammarDrill.Item item = this.items.get(this.currentIdx);
      String tag =
          (item.fromPlayerHistory() ? "YOUR PAST ERROR · " : "TARGETED DRILL · ")
              + IeltsMistake.labelRu(item.category());
      g.drawString(
          this.font,
          tag,
          x0 + 14,
          y0 + 30,
          item.fromPlayerHistory() ? 0xFFFF9966 : 0xFF77B5FF,
          false);

      int sy = y0 + 48;
      for (FormattedCharSequence line :
          this.font.split(Component.literal(item.brokenSentence()), panelW - 28)) {
        g.drawString(this.font, line, x0 + 14, sy, 0xFFFFFFFF, false);
        sy += 12;
      }

      if (this.answeredCurrent) {
        boolean right = this.selectedIdx == item.correctIndex();
        int fy = Math.max(216, this.height / 2 + 66);
        String verdict =
            right
                ? "✓ CORRECT! (" + item.options().get(item.correctIndex()) + ")"
                : "✗ Correct fix: " + item.options().get(item.correctIndex());
        g.drawString(this.font, verdict, x0 + 14, fy, right ? 0xFF55FF55 : 0xFFFF6666, true);
        int ry = fy + 14;
        for (FormattedCharSequence line :
            this.font.split(Component.literal(item.ruleRu()), panelW - 28)) {
          if (ry < y1 - 12) {
            g.drawString(this.font, line, x0 + 14, ry, 0xFFB8C6DB, false);
          }
          ry += 11;
        }
      }
    }

    super.render(g, mouseX, mouseY, partialTick);
  }
}
