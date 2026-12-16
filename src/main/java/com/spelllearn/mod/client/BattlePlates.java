package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.net.Net;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class BattlePlates {
  private static final long STALE_NANOS = 2500000000L;
  private static final long OVER_NANOS = 4000000000L;
  private static final float FADE_S = 0.5F;
  private static final int PAD = 6;
  static final int PANEL_W = 371;
  private static final double PANEL_BLOCKS = 2.5;
  private static final double UNIT = 0.006738544474393531;
  private static final int GOLD = 16766554;
  private static final int FILL = -401600488;
  private static final int EDGE = -10662;
  private static final Map<Integer, BattlePlates.Plate> PLATES = new HashMap<>();

  private BattlePlates() {}

  public static void update(Net.BattlePlate m) {
    Spectator.plate(m);
    BattlePlates.Plate p = PLATES.get(m.id());
    long now = System.nanoTime();
    boolean fresh = p == null;
    if (p == null) {
      p = new BattlePlates.Plate();
      PLATES.put(m.id(), p);
    } else if (p.over) {
      return;
    }

    boolean changed = fresh || !m.status().getString().equals(p.status.getString()) || m.over();
    p.at = new Vec3(m.x(), m.y(), m.z());
    p.vs = m.vs();
    p.status = m.status();
    p.over = m.over();
    p.until = m.over() ? now + 4000000000L : now + 2500000000L;
    if (changed) {
      SpellLearnMod.LOGGER.info(
          "Battle plate {} id={} text=\"{} | {}\"",
          new Object[] {
            m.over() ? "over" : (fresh ? "show" : "status"),
            m.id(),
            m.vs().getString(),
            m.status().getString()
          });
    }
  }

  static void clear() {
    PLATES.clear();
    Spectator.clear();
  }

  static void render(RenderLevelStageEvent e) {
    if (e.getStage() == Stage.AFTER_PARTICLES && !PLATES.isEmpty()) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
        PLATES.clear();
      } else {
        long now = System.nanoTime();
        Vec3 c = e.getCamera().getPosition();
        Matrix4f view = e.getPoseStack().last().pose();
        Matrix4f proj = e.getProjectionMatrix();
        float gw = mc.getWindow().getGuiScaledWidth();
        float gh = mc.getWindow().getGuiScaledHeight();
        Iterator<BattlePlates.Plate> it = PLATES.values().iterator();

        while (it.hasNext()) {
          BattlePlates.Plate p = it.next();
          if (now > p.until) {
            it.remove();
          } else {
            Vector4f v =
                new Vector4f(
                    (float) (p.at.x - c.x), (float) (p.at.y - c.y), (float) (p.at.z - c.z), 1.0F);
            v.mul(view);
            v.mul(proj);
            p.visible = v.w() > 0.3F;
            if (p.visible) {
              p.sx = (v.x() / v.w() * 0.5F + 0.5F) * gw;
              p.sy = (0.5F - v.y() / v.w() * 0.5F) * gh;
              p.k =
                  (float)
                      Math.min(
                          0.006738544474393531 * proj.m11() * gh / 2.0 / v.w(), 0.9 * gw / 371.0);
            }
          }
        }
      }
    }
  }

  static void renderGui(GuiGraphics g) {
    if (!PLATES.isEmpty()) {
      Font font = Minecraft.getInstance().font;
      long now = System.nanoTime();
      Component title =
          Component.translatableWithFallback("spelllearn.plate.title", "⚔ БАТТЛ")
              .withStyle(ChatFormatting.BOLD);

      for (Entry<Integer, BattlePlates.Plate> en : PLATES.entrySet()) {
        BattlePlates.Plate p = en.getValue();
        if (p.visible && now <= p.until) {
          float alpha = Math.min(1.0F, (float) (p.until - now) / 1.0E9F / 0.5F);
          boolean body = Spectator.hasBody(en.getKey());
          boolean status = !p.status.getString().isEmpty();
          int head = 26 + (status ? 11 : 0);
          int w =
              body
                  ? 371
                  : Math.max(font.width(title), Math.max(font.width(p.vs), font.width(p.status)))
                      + 12;
          int h = head + (body ? 130 : 4);
          g.pose().pushPose();
          g.pose().translate(p.sx, p.sy, 0.0F);
          g.pose().scale(p.k, p.k, 1.0F);
          g.setColor(1.0F, 1.0F, 1.0F, Math.max(0.0F, alpha));
          int x0 = -w / 2;
          int y0 = -h;
          g.fill(x0 - 1, y0 - 1, x0 + w + 1, y0 + h + 1, -10662);
          g.fill(x0, y0, x0 + w, y0 + h, -401600488);
          g.drawCenteredString(font, title, 0, y0 + 6, 16766554);
          g.drawCenteredString(font, p.vs, 0, y0 + 6 + 11, 16777215);
          if (status) {
            g.drawCenteredString(font, p.status, 0, y0 + 6 + 22, p.over ? 16766554 : 12106956);
          }

          if (body) {
            Spectator.body(g, font, en.getKey(), x0 + 6, y0 + head, p.sx, p.sy, p.k);
          }

          g.pose().popPose();
          g.flush();
          g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
      }
    }
  }

  private static final class Plate {
    Vec3 at;
    Component vs;
    Component status;
    boolean over;
    long until;
    boolean visible;
    float sx;
    float sy;
    float k;
  }
}
