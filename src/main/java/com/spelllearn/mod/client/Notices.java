package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class Notices {
  private static final List<Notices.Note> NOTES = new ArrayList<>();
  private static final int MAX = 4;
  private static final long LIFE = 6000000000L;
  private static final int PANEL = -233828328;

  private Notices() {}

  public static void add(Component text, int color) {
    add(text, color, 6000000000L);
  }

  public static void add(Component text, int color, int seconds) {
    add(text, color, seconds > 0 ? seconds * 1000000000L : 6000000000L);
  }

  static void add(Component text, int color, long lifeNanos) {
    NOTES.add(new Notices.Note(text, color & 16777215, System.nanoTime(), lifeNanos));

    while (NOTES.size() > 4) {
      NOTES.remove(0);
    }

    SpellLearnMod.LOGGER.info("Notice: {}", text.getString());
  }

  static void drop(Component text) {
    NOTES.removeIf(n -> n.text == text);
  }

  static void clear() {
    NOTES.clear();
  }

  static void render(GuiGraphics g, int sw, int sh) {
    if (!NOTES.isEmpty()) {
      Minecraft mc = Minecraft.getInstance();
      if (!mc.options.hideGui) {
        Font font = mc.font;
        long now = System.nanoTime();
        int y = ShowHud.active() ? Math.round(sh * 0.3F) : 6;
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 400.0F);
        Iterator<Notices.Note> it = NOTES.iterator();

        while (it.hasNext()) {
          Notices.Note n = it.next();
          float age = (float) (now - n.born) / 1.0E9F;
          float life = (float) n.life / 1.0E9F;
          if (age > life) {
            it.remove();
          } else {
            float in = Math.min(1.0F, age / 0.2F);
            float out = Math.max(0.0F, (age - (life - 0.3F)) / 0.3F);
            int w = Math.min(font.width(n.text) + 14, sw - 16);
            int x = 6 - Math.round((w + 10) * (1.0F - ease(in) + ease(out)));
            List<FormattedCharSequence> lines = font.split(n.text, w - 12);
            int h = 6 + lines.size() * 10;
            g.fill(x - 1, y - 1, x + w + 1, y + h + 1, -16777216);
            g.fill(x, y, x + w, y + h, -233828328);
            g.fill(x, y, x + 3, y + h, 0xFF000000 | n.color);

            for (int i = 0; i < lines.size(); i++) {
              g.drawString(font, lines.get(i), x + 8, y + 4 + i * 10, 0xFF000000 | n.color, false);
            }

            y += h + 4;
          }
        }

        g.pose().popPose();
      }
    }
  }

  private static float ease(float x) {
    return 1.0F - (1.0F - x) * (1.0F - x) * (1.0F - x);
  }

  private record Note(Component text, int color, long born, long life) {}
}
