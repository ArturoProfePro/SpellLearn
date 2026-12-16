package com.spelllearn.mod.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.Layer;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class MobBubbles {
  private static final int MAX_W = 150;
  private static final int PAD = 5;
  private static final int TAIL = 10;
  private static final float CHARS_PER_S = 40.0F;
  private static final float FADE_S = 0.7F;
  private static final double SCREEN_SCALE = 0.0034;
  private static final int FILL = -592142;
  private static final int EDGE = -15724520;
  private static final int INK = 1381660;
  private static final int WHO = 12079642;
  private static final List<MobBubbles.Bubble> BUBBLES = new ArrayList<>();

  private MobBubbles() {}

  private static MobBubbles.Layout layout(Font font, Component who, Component text) {
    List<String> lines = new ArrayList<>();
    int width = font.width(who.copy().withStyle(ChatFormatting.BOLD));

    for (FormattedText part : font.getSplitter().splitLines(text, 150, Style.EMPTY)) {
      String s = part.getString().strip();
      lines.add(s);
      width = Math.max(width, font.width(s));
    }

    if (lines.size() > 6) {
      lines = new ArrayList<>(lines.subList(0, 6));
    }

    int n = 0;

    for (String l : lines) {
      n += l.length();
    }

    return new MobBubbles.Layout(lines, width, n);
  }

  public static void add(int entity, double x, double y, double z, Component who, Component text) {
    Minecraft mc = Minecraft.getInstance();
    Font font = mc.font;
    MobBubbles.Layout main = layout(font, who, text);
    long start = System.nanoTime();
    Session s = Session.current();
    if (s != null
        && s.mode == Session.Mode.BATTLE
        && s.phase == Session.Phase.PLAY
        && s.plan.mobEntity() == entity) {
      double left = s.beat.beatsPerLine() - s.beatPos();
      if (left > 0.0) {
        start += (long) (left * s.beat.beatLength() * 1.0E9);
      }
    }

    if (s != null
        && s.mode == Session.Mode.BATTLE
        && s.phase == Session.Phase.RESULT
        && s.plan.mobEntity() == entity) {
      start = Math.max(start, ShowHud.revealAt(s));
    }

    boolean low =
        s != null
            && s.mode == Session.Mode.BATTLE
            && s.phase != Session.Phase.PLAY
            && s.plan.mobEntity() == entity;
    BUBBLES.removeIf(b -> b.entity == entity);
    BUBBLES.add(new MobBubbles.Bubble(entity, new Vec3(x, y, z), who, text, main, start, low));
    SpellLearnMod.LOGGER.info(
        "Bubble entity={} lines={} text=\"{}\"",
        new Object[] {entity, main.lines.size(), text.getString()});
  }

  static void clear() {
    BUBBLES.clear();
  }

  static void render(RenderLevelStageEvent e) {
    if (e.getStage() == Stage.AFTER_PARTICLES && !BUBBLES.isEmpty()) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
        BUBBLES.clear();
      } else {
        long now = System.nanoTime();
        Camera cam = e.getCamera();
        Vec3 c = cam.getPosition();
        Matrix4f view = e.getPoseStack().last().pose();
        Matrix4f proj = e.getProjectionMatrix();
        float gw = mc.getWindow().getGuiScaledWidth();
        float gh = mc.getWindow().getGuiScaledHeight();
        Iterator<MobBubbles.Bubble> it = BUBBLES.iterator();

        while (it.hasNext()) {
          MobBubbles.Bubble b = it.next();
          if (now > b.end) {
            it.remove();
          } else {
            b.seen = false;
            if (now >= b.start) {
              Entity ent = mc.level.getEntity(b.entity);
              if (ent != null) {
                b.top = ent.getPosition(e.getPartialTick()).add(0.0, ent.getBbHeight(), 0.0);
                b.mobW = ent.getBbWidth();
                b.mobH = ent.getBbHeight();
              }

              Vec3 head = b.top.add(0.0, b.low ? -b.mobH : -Math.min(0.5, b.mobH * 0.2), 0.0);
              Vec3 toCam = c.subtract(head);
              Vec3 at =
                  head.add(
                      toCam
                          .normalize()
                          .scale(Math.min(Math.max(0.6, b.mobW * 0.6), toCam.length() * 0.4)));
              float s = (float) Math.max(0.004, 0.0034 * at.distanceTo(c));
              b.gap = (float) ((Math.min(b.mobW * 0.5, 1.0) + 0.12) / s) + 10.0F;
              Vector4f v =
                  new Vector4f(
                      (float) (at.x - c.x), (float) (at.y - c.y), (float) (at.z - c.z), 1.0F);
              v.mul(view);
              v.mul(proj);
              b.seen = v.w() > 0.05F;
              if (b.seen) {
                b.sx = (v.x() / v.w() * 0.5F + 0.5F) * gw;
                b.sy = (0.5F - v.y() / v.w() * 0.5F) * gh;
                b.k = 0.0034F * proj.m11() * gh / 2.0F;
              }
            }
          }
        }
      }
    }
  }

  static void renderGui(GuiGraphics g) {
    if (!BUBBLES.isEmpty()) {
      Minecraft mc = Minecraft.getInstance();
      long now = System.nanoTime();
      Session s = Session.current();

      for (MobBubbles.Bubble b : BUBBLES) {
        if (s != null
            && s.mode == Session.Mode.BATTLE
            && s.phase == Session.Phase.RESULT
            && b.entity == s.plan.mobEntity()) {
          b.end =
              Math.min(
                  b.end, now + (long) (((float) s.resultNanos() / 1.0E9F - s.phaseAge()) * 1.0E9));
        }

        if (b.seen && now >= b.start && now <= b.end) {
          float age = (float) (now - b.start) / 1.0E9F;
          float alpha = Math.min(1.0F, (float) (b.end - now) / 1.0E9F / 0.7F);
          float pop =
              (age < 0.15F ? 0.6F + 0.4F * ease(age / 0.15F) : 1.0F) * (0.85F + 0.15F * alpha);
          g.pose().pushPose();
          g.pose().translate(b.sx, b.sy, 0.0F);
          g.pose().scale(b.k * pop, b.k * pop, 1.0F);
          g.setColor(1.0F, 1.0F, 1.0F, alpha);
          draw(mc.font, g.pose().last().pose(), g.bufferSource(), b, b.gap, (int) (age * 40.0F));
          g.pose().popPose();
          g.flush();
          g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        }
      }
    }
  }

  private static void draw(
      Font font, Matrix4f m, MultiBufferSource buf, MobBubbles.Bubble b, float gap, int shown) {
    int light = 15728880;
    MobBubbles.Layout lay = b.layout(font);
    if (lay != b.main && b.main.chars > 0) {
      shown = (int) ((long) shown * lay.chars / b.main.chars);
    }

    int w = lay.width + 10;
    int h = 20 + lay.lines.size() * 10 - 1;
    float x0 = gap;
    float x1 = gap + w;
    float y0 = b.low ? -h * 0.15F : -h * 0.75F;
    float y1 = y0 + h;
    float ty = b.low ? y0 + 7.0F : y1 - 7.0F;
    VertexConsumer vc = buf.getBuffer(RenderType.textBackground());
    rect(vc, m, x0 - 1.0F, y0 - 1.0F, x1 + 1.0F, y0, -15724520, light);
    rect(vc, m, x0 - 1.0F, y1, x1 + 1.0F, y1 + 1.0F, -15724520, light);
    rect(vc, m, x1, y0, x1 + 1.0F, y1, -15724520, light);
    rect(vc, m, x0, y0, x1, y1, -592142, light);
    rect(vc, m, x0 - 1.0F, y0, x0, ty - 5.0F, -15724520, light);
    rect(vc, m, x0 - 1.0F, ty - 5.0F, x0, ty + 4.0F, -592142, light);
    rect(vc, m, x0 - 1.0F, ty + 4.0F, x0, y1, -15724520, light);

    for (int j = 0; j < 10; j++) {
      float x = x0 - 2.0F - j;
      float up = 5.0F * (1.0F - j / 10.0F);
      float down = 4.0F * (1.0F - j / 10.0F);
      rect(vc, m, x, ty - up, x + 1.0F, ty + down, -592142, light);
      rect(vc, m, x, ty - up - 1.0F, x + 1.0F, ty - up, -15724520, light);
      rect(vc, m, x, ty + down, x + 1.0F, ty + down + 1.0F, -15724520, light);
    }

    rect(vc, m, x0 - 2.0F - 10.0F, ty - 1.0F, x0 - 1.0F - 10.0F, ty + 1.0F, -15724520, light);
    float cx = (x0 + x1) / 2.0F;
    Component who = b.who.copy().withStyle(ChatFormatting.BOLD);
    font.drawInBatch(
        who,
        cx - font.width(who) / 2.0F,
        y0 + 5.0F,
        -4697574,
        false,
        m,
        buf,
        DisplayMode.POLYGON_OFFSET,
        0,
        light);
    float y = y0 + 5.0F + 10.0F;
    int left = shown;

    for (String line : lay.lines) {
      if (left <= 0) {
        break;
      }

      String part = line.length() > left ? line.substring(0, left) : line;
      left -= line.length();
      font.drawInBatch(
          part,
          cx - font.width(line) / 2.0F,
          y,
          -15395556,
          false,
          m,
          buf,
          DisplayMode.POLYGON_OFFSET,
          0,
          light);
      y += 10.0F;
    }
  }

  private static void rect(
      VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int argb, int light) {
    float a = (argb >>> 24) / 255.0F;
    float r = (argb >> 16 & 0xFF) / 255.0F;
    float g = (argb >> 8 & 0xFF) / 255.0F;
    float bl = (argb & 0xFF) / 255.0F;
    vc.vertex(m, x0, y1, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
    vc.vertex(m, x1, y1, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
    vc.vertex(m, x1, y0, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
    vc.vertex(m, x0, y0, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
    vc.vertex(m, x0, y0, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
    vc.vertex(m, x1, y0, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
    vc.vertex(m, x1, y1, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
    vc.vertex(m, x0, y1, 0.0F).color(r, g, bl, a).uv2(light).endVertex();
  }

  private static float ease(float x) {
    return 1.0F - (1.0F - x) * (1.0F - x) * (1.0F - x);
  }

  private static final class Bubble {
    final int entity;
    Vec3 top;
    float mobW;
    float mobH;
    final Component who;
    final Component text;
    final MobBubbles.Layout main;
    MobBubbles.Layout ru;
    MobBubbles.Layout en;
    final long start;
    long end;
    final boolean low;
    boolean seen;
    float sx;
    float sy;
    float k;
    float gap;

    Bubble(
        int entity,
        Vec3 top,
        Component who,
        Component text,
        MobBubbles.Layout main,
        long start,
        boolean low) {
      this.entity = entity;
      this.low = low;
      this.top = top;
      this.mobW = 0.6F;
      this.mobH = 1.0F;
      this.who = who;
      this.text = text;
      this.main = main;
      if ("ru".equals(Layer.now())) {
        this.ru = main;
      } else {
        this.en = main;
      }

      int n = main.chars;
      this.start = start;
      float typing = n / 40.0F;
      float hold = Math.max(3.5F, Math.min(5.5F, 2.5F + n * 0.03F));
      this.end = start + (long) ((typing + hold) * 1.0E9);
    }

    MobBubbles.Layout layout(Font font) {
      boolean isRu = "ru".equals(Layer.now());
      MobBubbles.Layout l = isRu ? this.ru : this.en;
      if (l == null) {
        l = MobBubbles.layout(font, this.who, this.text);
        if (isRu) {
          this.ru = l;
        } else {
          this.en = l;
        }
      }

      return l;
    }
  }

  private record Layout(List<String> lines, int width, int chars) {}
}
