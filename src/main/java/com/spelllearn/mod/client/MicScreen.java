package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.voice.Mic;
import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class MicScreen extends Screen {
  private static final int W = 320;
  private static final int ROW = 24;
  private static final int ROWS = 6;
  private static final int GOLD = 16766554;
  private static final int LABEL = 13159642;
  private final List<String> mics = new ArrayList<>();
  private String picked = ClientConfig.mic;
  private int scroll;
  private int top;
  private boolean listening;
  private volatile int probe;
  private volatile float level;
  private volatile boolean dead;
  private float shown;
  private final Screen parent;

  public MicScreen(Screen parent) {
    super(Component.translatableWithFallback("spelllearn.mic.title", "Микрофон"));
    this.parent = parent;
  }

  protected void init() {
    if (this.mics.isEmpty()) {
      this.mics.add("");
      this.mics.addAll(Mic.devices());
      if (!this.mics.contains(this.picked)) {
        this.picked = "";
      }

      this.scroll = Math.max(0, Math.min(this.mics.indexOf(this.picked) - 6 + 1, this.maxScroll()));
      SpellLearnMod.LOGGER.info(
          "Mic screen open devices={} now=\"{}\"", this.mics.size() - 1, this.picked);
    }

    int rows = Math.min(6, this.mics.size());
    this.top = Math.max(6, (this.height - (rows * 24 + 124)) / 2);
    int left = this.width / 2 - 160;

    for (int i = 0; i < rows; i++) {
      String name = this.mics.get(this.scroll + i);
      this.addRenderableWidget(
          new SetupScreen.Plate(
              left,
              this.top + 44 + i * 24,
              320,
              20,
              this.label(name),
              b -> this.pick(name),
              () -> name.equals(this.picked)));
    }

    this.addRenderableWidget(
        new SetupScreen.Plate(
            this.width / 2 - 70,
            this.top + 96 + rows * 24,
            140,
            24,
            Component.translatableWithFallback("spelllearn.setup.done", "Готово"),
            b -> this.done(),
            () -> true));
    if (!this.listening) {
      this.listening = true;
      this.listen();
    }
  }

  private Component label(String name) {
    if (name.isEmpty()) {
      return Component.translatableWithFallback("spelllearn.mic.system", "Системный по умолчанию");
    } else {
      return this.font.width(name) <= 304
          ? Component.literal(name)
          : Component.literal(this.font.plainSubstrByWidth(name, 304 - this.font.width("…")) + "…");
    }
  }

  private int maxScroll() {
    return Math.max(0, this.mics.size() - 6);
  }

  private void pick(String name) {
    if (!name.equals(this.picked)) {
      this.picked = name;
      this.listen();
    }
  }

  private void listen() {
    int mine = ++this.probe;
    String name = this.picked;
    this.level = 0.0F;
    this.dead = false;
    Thread t =
        new Thread(
            () -> {
              TargetDataLine line = null;

              try {
                line = Mic.open(name);
                line.start();
                byte[] buf = new byte[1600];

                while (this.probe == mine) {
                  int n = line.read(buf, 0, buf.length);
                  if (n <= 0) {
                    break;
                  }

                  int peak = 0;

                  for (int i = 0; i + 1 < n; i += 2) {
                    peak = Math.max(peak, Math.abs((short) (buf[i + 1] << 8 | buf[i] & 0xFF)));
                  }

                  if (this.probe == mine) {
                    this.level = peak / 32768.0F;
                  }
                }
              } catch (Exception e) {
                if (this.probe == mine) {
                  this.dead = true;
                }

                SpellLearnMod.LOGGER.warn(
                    "Mic screen: \"{}\" did not open: {}", name, e.toString());
              } finally {
                if (line != null) {
                  line.stop();
                  line.close();
                }
              }
            },
            "SpellLearn-MicLevel");
    t.setDaemon(true);
    t.start();
  }

  private void done() {
    if (!this.picked.equals(ClientConfig.mic)) {
      ClientConfig.mic = this.picked;
      ClientConfig.save();
    }

    SpellLearnMod.LOGGER.info("Mic set name=\"{}\"", this.picked);
    this.onClose();
  }

  public void removed() {
    this.probe++;
  }

  public void onClose() {
    this.minecraft.setScreen(this.parent);
  }

  public boolean isPauseScreen() {
    return false;
  }

  public boolean mouseScrolled(double x, double y, double delta) {
    int next = Math.max(0, Math.min(this.maxScroll(), this.scroll - (int) Math.signum(delta)));
    if (next != this.scroll) {
      this.scroll = next;
      this.rebuildWidgets();
    }

    return true;
  }

  public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    g.fill(0, 0, this.width, this.height, -536212976);
    int cx = this.width / 2;
    int left = cx - 160;
    int rows = Math.min(6, this.mics.size());
    int bottom = this.top + 44 + rows * 24;
    g.pose().pushPose();
    g.pose().translate(cx, this.top, 0.0F);
    g.pose().scale(2.0F, 2.0F, 1.0F);
    g.drawString(this.font, this.title, -this.font.width(this.title) / 2, 0, 16766554, true);
    g.pose().popPose();
    g.fill(left - 12, this.top + 32, left + 320 + 12, bottom + 40, -233828328);
    g.renderOutline(left - 12, this.top + 32, 344, bottom + 8 - this.top, -12828584);
    if (this.maxScroll() > 0) {
      int track = rows * 24 - 4;
      int bar = Math.max(8, track * 6 / this.mics.size());
      int y = this.top + 44 + (track - bar) * this.scroll / this.maxScroll();
      g.fill(left + 320 + 4, y, left + 320 + 7, y + bar, -9801584);
    }

    float db = this.level > 0.0F ? (float) (20.0 * Math.log10(this.level)) : -100.0F;
    float want = Math.max(0.0F, Math.min(1.0F, (db + 50.0F) / 50.0F));
    this.shown = want > this.shown ? want : Math.max(want, this.shown - 0.03F);
    int y = bottom + 20;
    if (this.dead) {
      g.drawCenteredString(
          this.font,
          Component.translatableWithFallback("spelllearn.mic.dead", "Микрофон не открылся"),
          cx,
          bottom + 12,
          16738906);
    } else {
      g.drawString(
          this.font,
          Component.translatableWithFallback("spelllearn.mic.level", "Уровень"),
          left,
          bottom + 6,
          13159642,
          false);
      g.fill(left, y, left + 320, y + 8, -14934486);
      g.fill(
          left,
          y,
          left + Math.round(320.0F * this.shown),
          y + 8,
          this.level > 0.97F ? -38310 : -9509121);
      g.renderOutline(left, y, 320, 8, -12828584);
    }

    super.render(g, mouseX, mouseY, partialTick);
  }
}
