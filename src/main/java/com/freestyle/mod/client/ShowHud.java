package com.freestyle.mod.client;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.IeltsBank;
import com.freestyle.mod.battle.IeltsSpeakingPacing;
import com.freestyle.mod.battle.JudgeFail;
import com.freestyle.mod.battle.Layer;
import com.freestyle.mod.battle.Round;
import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

final class ShowHud {
  static final ResourceLocation COLD = gui("cold.png");
  static final ResourceLocation HOT = gui("hot.png");
  private static final ResourceLocation BALL = gui("ball.png");
  private static final ResourceLocation ICICLES = gui("icicles.png");
  private static final ResourceLocation THERMO = gui("thermo.png");
  private static final ResourceLocation FROST = gui("frost_corner.png");
  private static final ResourceLocation POWDER =
      new ResourceLocation("textures/misc/powder_snow_outline.png");
  private static final ResourceLocation VIGNETTE =
      new ResourceLocation("textures/misc/vignette.png");
  private static final int GOLD = 16766554;
  private static final int MOB = 16751164;
  private static final int PLAYER = 7268095;
  private static final int PARTNER = 9215231;
  private static final int PARTNER_DARK = 3029642;
  private static final int ICE = 12448767;
  private static final int RED = 16730698;
  private static final int[] RHYME = new int[] {16744302, 7259903, 8183984, 16766042, 11898111};
  private static final int MOB_PLATE = 16757626;
  static final int NAME_PARTNER = 9414856;
  static final int NAME_ME = 13152888;
  static final int NAME_RIVAL = 13146232;
  private static final int PANEL = -233828328;
  private static final int EDGE = -12828584;
  private static final int CELL = -14934486;
  private static final int CELL_ON = -13946810;
  private static final int INK = 1381660;
  private static final double NEUTRAL = 0.3333333333333333;
  private static final long FLY_NANOS = 900000000L;
  private static final float FADE_S = 0.7F;
  private static final int THERMO_W = 53;
  private static final int THERMO_H = 188;
  private static final int ROW_H = 18;
  private static final int GAP = 3;
  private static final int VISIBLE = 5;
  private static final int AREA = 186;
  private static final int WORD_W = 128;
  private static Session tracked;
  private static List<ShowHud.Row> rows = List.of();
  private static long[] gradedAt = new long[0];
  private static final List<ShowHud.Fly> FLIES = new ArrayList<>();
  private static final Random RANDOM = new Random();
  private static final Map<ResourceLocation, Boolean> HAVE = new HashMap<>();
  private static double shownAcc;
  private static long lastFrame;
  private static long coldSince;
  private static float flyX;
  private static float flyY;
  private static double twitchTo = 0.3333333333333333;
  private static long twitchNext;
  private static double flyFrom = 0.0 / 0.0;
  private static float fade = 1.0F;
  private static boolean fadeLogged;
  private static final int GRADE_W = 66;
  private static boolean gradeRight = true;
  private static int thermoLeft = 2147483647;
  private static int thermoBottom;
  static final float ZERO_FROM = 0.5F;
  static final float CRACK_AT = 1.6F;

  private ShowHud() {}

  private static ResourceLocation gui(String name) {
    return new ResourceLocation("freestyle", "textures/gui/" + name);
  }

  static boolean active() {
    Session s = Session.current();
    return s != null && s.mode == Session.Mode.BATTLE && ClientConfig.fancyHud;
  }

  private static boolean have(ResourceLocation rl) {
    return HAVE.computeIfAbsent(
        rl, k -> Minecraft.getInstance().getResourceManager().getResource(k).isPresent());
  }

  static int panelTop(int sh) {
    return gridTop(sh) - 18;
  }

  private static int gridW() {
    return 317;
  }

  private static int gridTop(int sh) {
    return sh - 6 - 102;
  }

  private static int barHeight(Session s, int sh, double beat) {
    float k = (float) ease(Mth.clamp(beat + 1.0, 0.0, 1.0));
    if (s.phase == Session.Phase.RESULT) {
      k = fadeOut(s);
    }

    return Math.round(sh * 0.06F * k);
  }

  static float fadeOut(Session s) {
    float left = (float) s.resultNanos() / 1.0E9F - s.phaseAge();
    return (float) smooth(Mth.clamp(left / 0.7F, 0.0F, 1.0F));
  }

  static long revealAt(Session s) {
    long start = System.nanoTime() - (long) (s.phaseAge() * 1.0E9);
    return s.ai && s.verdict != null && s.verdictAt != 0L
        ? Math.max(start, s.verdictAt + 900000000L)
        : start;
  }

  static float resultAge(Session s) {
    return s.phase != Session.Phase.RESULT
        ? -1.0F
        : (float) (System.nanoTime() - revealAt(s)) / 1.0E9F;
  }

  private static float resultSpan(Session s) {
    return (float) s.resultNanos() / 1.0E9F - (s.phaseAge() - resultAge(s));
  }

  private static boolean noContest(Session s) {
    return s.ai && s.judgeFailed;
  }

  static boolean cold(Session s) {
    return s.cold() && !noContest(s);
  }

  static boolean absoluteZero(Session s) {
    return s.absoluteZero() && !noContest(s);
  }

  static void renderBackdrop(GuiGraphics g, int sw, int sh) {
    Session s = Session.current();
    if (s != null
        && s.mode == Session.Mode.BATTLE
        && ClientConfig.fancyHud
        && (s.plan == null || !IeltsBank.isIelts(s.plan))) {
      double beat = s.beatPos();
      int bpl = s.beat.beatsPerLine();
      float dark = 0.35F;
      float r = 1.0F;
      float gb = 1.0F;
      float bl = 1.0F;
      if (s.phase == Session.Phase.PLAY && beat >= 0.0) {
        int b = (int) Math.floor(beat);
        double f = beat - b;
        float punch = Math.floorMod(b, bpl) == 0 ? 0.55F : 0.28F;
        dark = 0.28F + punch * (float) Math.pow(1.0 - f, 2.0);
      } else if (s.phase == Session.Phase.JUDGING && s.judging && s.judgeSince != 0L) {
        float t = (float) (System.nanoTime() - s.judgeSince) / 1.0E9F;
        dark =
            0.45F
                + 0.3F * Math.min(1.0F, t / 8.0F)
                + 0.12F * Math.abs((float) Math.sin(t * 3.141592653589793 * 2.0));
      } else if (s.phase == Session.Phase.RESULT
          && !s.won
          && !noContest(s)
          && resultAge(s) >= 0.0F) {
        if (s.frozen()) {
          dark = 0.8F;
          gb = 0.55F;
          bl = 0.12F;
        } else {
          dark = 0.9F;
          r = 0.08F;
          gb = 0.75F;
        }
      }

      if (s.phase == Session.Phase.RESULT) {
        dark *= fadeOut(s);
      }

      RenderSystem.disableDepthTest();
      RenderSystem.depthMask(false);
      RenderSystem.enableBlend();
      RenderSystem.blendFuncSeparate(
          SourceFactor.ZERO, DestFactor.ONE_MINUS_SRC_COLOR, SourceFactor.ONE, DestFactor.ZERO);
      g.setColor(dark * r, dark * gb, dark * bl, 1.0F);
      g.blit(VIGNETTE, 0, 0, -90, 0.0F, 0.0F, sw, sh, sw, sh);
      g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      RenderSystem.defaultBlendFunc();
      RenderSystem.depthMask(true);
      RenderSystem.enableDepthTest();
      int h = barHeight(s, sh, beat);
      if (h > 0) {
        g.fill(0, 0, sw, h, -16777216);
        g.fill(0, sh - h, sw, sh, -16777216);
      }
    }
  }

  static void render(GuiGraphics g, Font font, Session s, int sw, int sh) {
    g.pose().pushPose();
    g.pose().translate(0.0F, 0.0F, 300.0F);
    RenderSystem.enableBlend();
    draw(g, font, s, sw, sh);
    forfeitHint(g, font, sw, sh);
    g.pose().popPose();
  }

  static void forfeitHint(GuiGraphics g, Font font, int sw, int sh) {
    if (ClientBattle.forfeitHint()) {
      Component c =
          Component.translatableWithFallback(
              "freestyle.hud.forfeit", "Нажми Esc ещё раз — сдаться (поражение)");
      float scale = fit(font, c.getString(), sw - 40, 1.6F);
      badge(g, font, c, sw / 2, sh / 2 - 20, scale, 16777215, 11540504);
    }
  }

  private static void draw(GuiGraphics g, Font font, Session s, int sw, int sh) {
    sync(s);
    double beat = s.beatPos();
    if (s.plan != null && IeltsBank.isIelts(s.plan)) {
      if (s.phase == Session.Phase.PLAY) {
        renderIeltsSpeakingHud(g, font, s, beat, sw, sh, 6);
      } else if (s.phase == Session.Phase.JUDGING) {
        renderIeltsJudgingHud(g, font, s, sw);
      }
      return;
    }

    int bpl = s.beat.beatsPerLine();
    int top = barHeight(s, sh, beat);
    if (resultAge(s) >= 0.0F) {
      fade = fadeOut(s);
      if (fade < 1.0F && !fadeLogged) {
        fadeLogged = true;
        FreestyleMod.LOGGER.info("Battle result fade id={}", s.plan.id());
      }

      g.setColor(1.0F, 1.0F, 1.0F, fade);
      renderResult(g, font, s, sw, sh, top);
      renderLoyaltyChange(g, font, s, sw, top);
      renderThermo(g, font, s, sw, sh, top);
      renderCard(g, font, s, sw, sh, top);
      g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
      fade = 1.0F;
    } else if (beat < bpl
        && s.phase == Session.Phase.PLAY
        && (s.plan == null || !IeltsBank.isIelts(s.plan))) {
      renderVersus(g, font, s, beat, sw, sh);
    } else if (s.plan != null && IeltsBank.isIelts(s.plan) && s.phase != Session.Phase.JUDGING) {
      renderIeltsSpeakingHud(g, font, s, beat, sw, sh, top);
    } else {
      renderHeader(g, font, s, sw, top + 3);
      boolean verdict = s.verdictAt != 0L && !s.judging;
      Session.Turn turn = s.phase == Session.Phase.PLAY ? s.turnAt(beat) : Session.Turn.END;
      if (s.phase == Session.Phase.JUDGING && s.judging) {
        renderJudging(g, font, s, sw, top + 24);
      } else if (s.phase == Session.Phase.PLAY && beat < s.countInBeats + 1) {
        renderCountdown(g, font, s, beat, sw, top + 24);
      } else if (!verdict) {
        renderBanner(g, font, s, turn, beat, sw, top + 24);
      }

      if (!verdict) {
        renderGrid(g, font, s, beat, sw, sh);
      }

      renderThermo(g, font, s, sw, sh, top);
      renderFlies(g, font);
      if (s.micActive() && s.phase == Session.Phase.PLAY) {
        int lh = Math.round(s.level * 50.0F);
        int x = sw / 2 - gridW() / 2 - 12;
        int b = sh - 8;
        g.fill(x - 1, b - 51, x + 4, b + 1, -16777216);
        g.fill(x, b - lh, x + 3, b, -11141291);
      }
    }
  }

  private static void sync(Session s) {
    long now = System.nanoTime();
    if (tracked != s) {
      tracked = s;
      gradedAt = new long[s.round.lines.size()];
      FLIES.clear();
      shownAcc = 0.3333333333333333;
      lastFrame = now;
      coldSince = 0L;
      twitchTo = 0.3333333333333333;
      twitchNext = 0L;
      flyFrom = 0.0 / 0.0;
      fadeLogged = false;
      rows = buildRows(s);
    }

    double dt = Math.min(0.1, (now - lastFrame) / 1.0E9);
    lastFrame = now;
    thermoTarget(s, now, dt);
    if (!s.ai) {
      for (int i = 0; i < gradedAt.length; i++) {
        Round.Line l = s.round.lines.get(i);
        if (l.grade != Round.Grade.NONE && gradedAt[i] == 0L) {
          gradedAt[i] = now;
          ResourceLocation icon =
              l.grade == Round.Grade.PERFECT ? COLD : (l.grade == Round.Grade.MISS ? HOT : null);
          FLIES.add(
              new ShowHud.Fly(
                  gradeLabel(l.grade),
                  gradeColor(l.grade),
                  icon,
                  now,
                  (RANDOM.nextFloat() - 0.5F) * 20.0F));
        }
      }
    }
  }

  private static void thermoTarget(Session s, long now, double dt) {
    if (!s.ai) {
      double acc =
          s.phase == Session.Phase.PLAY
              ? s.round.gradedAccuracy()
              : (s.phase == Session.Phase.JUDGING ? s.rhythm : s.finalAccuracy);
      shownAcc =
          shownAcc
              + ((Double.isNaN(acc) ? 0.3333333333333333 : acc) - shownAcc)
                  * Math.min(1.0, dt * 3.0);
    } else if (s.judging) {
      float t = s.judgeSince == 0L ? 0.0F : (float) (now - s.judgeSince) / 1.0E9F;
      if (now >= twitchNext) {
        double amp = 0.1 + 0.22 * Math.min(1.0F, t / 8.0F);
        twitchTo =
            Mth.clamp(0.3333333333333333 + (RANDOM.nextDouble() * 2.0 - 1.0) * amp, 0.02, 0.98);
        twitchNext =
            now
                + (long)
                    ((0.09 + RANDOM.nextDouble() * (0.4 - 0.25 * Math.min(1.0F, t / 8.0F)))
                        * 1.0E9);
      }

      shownAcc = shownAcc + (twitchTo - shownAcc) * Math.min(1.0, dt * 16.0);
    } else if (s.verdict != null && s.verdictAt != 0L) {
      if (Double.isNaN(flyFrom)) {
        flyFrom = shownAcc;
      }

      double k = Mth.clamp((now - s.verdictAt) / 9.0E8, 0.0, 1.0);
      shownAcc = flyFrom + (s.finalAccuracy - flyFrom) * back(k);
    } else {
      double goal =
          s.phase == Session.Phase.RESULT && !s.judgeFailed ? s.finalAccuracy : 0.3333333333333333;
      shownAcc = shownAcc + (goal - shownAcc) * Math.min(1.0, dt * 3.0);
    }
  }

  private static List<ShowHud.Row> buildRows(Session s) {
    List<ShowHud.Row> out = new ArrayList<>();

    for (int i = 0; i < s.mobLines.size(); i++) {
      Session.MobLine m = s.mobLines.get(i);
      int color = s.plan.isPvp() ? RHYME[(i / 4 + 2) % RHYME.length] : 16757626;
      out.add(
          new ShowHud.Row(
              true,
              m.startBeat(),
              m.text(),
              BattleHud.lastWord(m.text()),
              i,
              color,
              BattleHud.lastWord(m.altText())));
    }

    int per = Math.max(1, s.plan.playerLines());

    for (int i = 0; i < s.round.lines.size(); i++) {
      Round.Line l = s.round.lines.get(i);
      int color = RHYME[s.plan.rhymeBlock(i / per, i % per) % RHYME.length];
      out.add(
          new ShowHud.Row(
              false,
              l.startBeat,
              "",
              l.word,
              i,
              color,
              Layer.at(s.plan.alt().words(), i / per, i % per, l.word)));
    }

    out.sort(Comparator.comparingDouble(ShowHud.Row::start));
    return out;
  }

  private static void renderVersus(
      GuiGraphics g, Font font, Session s, double beat, int sw, int sh) {
    int bpl = s.beat.beatsPerLine();
    double in = ease(Mth.clamp(beat / 0.6, 0.0, 1.0));
    double out = ease(Mth.clamp((beat - (bpl - 0.6)) / 0.6, 0.0, 1.0));
    int off = (int) Math.round((1.0 - in + out) * sw / 2.0);
    int half = sw / 2;
    Minecraft mc = Minecraft.getInstance();
    g.fillGradient(-off, 0, half - off, sh, -15720886, -16381412);
    g.fill(half - off - 4, 0, half - off, sh, -12604939);
    g.fillGradient(half + off, 0, sw + off, sh, -11923440, -14940666);
    g.fill(half + off, 0, half + off + 4, sh, -42436);
    int size = Math.round(sh * 0.2F);
    int lx = half / 2 - off;
    int rx = half + half / 2 + off;
    int cy = sh / 2 - 26;
    if (mc.player != null) {
      g.fill(lx - size / 2 - 3, cy - size / 2 - 3, lx + size / 2 + 3, cy + size / 2 + 3, -12604939);
      PlayerFaceRenderer.draw(
          g, mc.player.getSkinTextureLocation(), lx - size / 2, cy - size / 2, size);
    }

    text(
        g,
        font,
        Component.literal(alias()),
        lx,
        cy + size / 2 + 10,
        fit(font, alias(), half - 20, 2.0F),
        7268095,
        true);
    Entity e = mc.level == null ? null : mc.level.getEntity(s.plan.mobEntity());
    if (s.plan.isPvp()) {
      g.fill(rx - size / 2 - 3, cy - size / 2 - 3, rx + size / 2 + 3, cy + size / 2 + 3, -26052);
      ResourceLocation skin =
          e instanceof AbstractClientPlayer p
              ? p.getSkinTextureLocation()
              : DefaultPlayerSkin.getDefaultSkin();
      PlayerFaceRenderer.draw(g, skin, rx - size / 2, cy - size / 2, size);
      Component rival = mobAlias(s);
      text(
          g,
          font,
          rival,
          rx,
          cy + size / 2 + 10,
          Math.min(2.0F, (half - 30.0F) / Math.max(1, font.width(rival))),
          16751164,
          true);
      text(
          g,
          font,
          Component.literal("(").append(s.plan.mobName()).append(")"),
          rx,
          cy + size / 2 + 30,
          1.2F,
          16777215,
          true);
      badge(
          g,
          font,
          Component.translatableWithFallback("freestyle.hud.pvp", "PVP"),
          rx,
          cy + size / 2 + 44,
          1.2F,
          1381660,
          -26052);
    } else {
      if (e instanceof LivingEntity mob) {
        int scale =
            (int) Math.max(4.0, size * 1.2 / Math.max(mob.getBbHeight(), mob.getBbWidth() * 0.8F));
        InventoryScreen.renderEntityInInventoryFollowsMouse(
            g, rx, cy + size / 2 + 4, scale, -30.0F, -10.0F, mob);
      }

      versusMobLabels(g, font, s, rx, cy, size, half);
    }

    versusCenter(g, font, s, beat, sh, in, half, cy, bpl);
  }

  private static void versusMobLabels(
      GuiGraphics g, Font font, Session s, int rx, int cy, int size, int half) {
    Component mobAlias = mobAlias(s);
    float aliasScale = Math.min(2.0F, (half - 30.0F) / Math.max(1, font.width(mobAlias)));
    text(g, font, mobAlias, rx, cy + size / 2 + 10, aliasScale, 16751164, true);
    String count =
        s.plan.challengeMax() > 1 ? " " + s.plan.challenge() + "/" + s.plan.challengeMax() : "";
    text(
        g,
        font,
        Component.literal("(").append(s.plan.mobName()).append(count + ")"),
        rx,
        cy + size / 2 + 30,
        1.2F,
        16777215,
        true);
    Component tier = upper(BattleHud.tierName(s.plan.tier()));
    if (s.plan.stage() > 0) {
      Component st =
          s.plan.stage() == 1
              ? Component.translatableWithFallback("freestyle.hud.stage1", "ЗЛОЙ")
              : Component.translatableWithFallback("freestyle.hud.stage2", "В ЯРОСТИ");
      tier = tier.copy().append(" · ").append(st);
    }

    badge(
        g,
        font,
        tier,
        rx,
        cy + size / 2 + 44,
        1.2F,
        1381660,
        0xFF000000 | (s.plan.stage() == 2 ? 16730698 : 16751164));
  }

  private static void versusCenter(
      GuiGraphics g,
      Font font,
      Session s,
      double beat,
      int sh,
      double in,
      int half,
      int cy,
      int bpl) {
    if (in > 0.6) {
      double f = beat - Math.floor(beat);
      float pulse = 1.0F + 0.25F * (float) Math.pow(1.0 - f, 3.0);
      float shake = (float) (1.0 - f) * 2.5F;
      float jx = (RANDOM.nextFloat() - 0.5F) * shake;
      float jy = (RANDOM.nextFloat() - 0.5F) * shake;
      text(
          g,
          font,
          Component.translatableWithFallback("freestyle.hud.vs", "VS"),
          half + jx,
          cy - 20 + jy,
          Math.min(6.0F, sh / 50.0F) * pulse,
          16766554,
          true);
      int lit = (int) Math.floor(beat);
      int dy = cy + 56;

      for (int i = 0; i < bpl; i++) {
        int r = i == 0 ? 5 : 3;
        int dx = half + (int) Math.round((i - (bpl - 1) / 2.0) * 16.0);
        g.fill(dx - r - 1, dy - r - 1, dx + r + 1, dy + r + 1, -16777216);
        g.fill(dx - r, dy - r, dx + r, dy + r, i <= lit ? -10662 : -12961222);
      }
    }
  }

  private static void renderCountdown(
      GuiGraphics g, Font font, Session s, double beat, int sw, int y) {
    int b = (int) Math.floor(beat);
    double f = beat - b;
    float pop = 1.0F + 0.35F * (float) Math.pow(1.0 - f, 4.0);
    Component c;
    int color;
    float scale;
    if (b < s.countInBeats) {
      int n = s.countInBeats - b;
      c = Component.literal(Integer.toString(n));
      color = n == 1 ? 16730698 : (n == 2 ? 16766554 : 16777215);
      scale = 3.0F * pop;
    } else {
      c = Component.translatableWithFallback("freestyle.hud.go", "ПОГНАЛИ!");
      color = 5635967;
      scale = 2.4F * pop;
    }

    text(g, font, c, sw / 2.0F, y + 12 - 4.5F * scale, scale, color, true);
  }

  private static void renderHeader(GuiGraphics g, Font font, Session s, int sw, int y) {
    MutableComponent line = Component.literal(alias()).withStyle(s1 -> s1.withColor(7268095));
    if (s.plan.isDuo()) {
      line.append(Component.literal(" + ").withStyle(ChatFormatting.WHITE))
          .append(Component.literal(s.plan.duo().partner()).withStyle(s1 -> s1.withColor(9215231)));
    }

    line.append(Component.literal("  VS  ").withStyle(ChatFormatting.WHITE))
        .append(mobAlias(s).copy().withStyle(st -> st.withColor(16751164)))
        .append(Component.literal("  ·  ").withStyle(ChatFormatting.GRAY))
        .append(
            (s.plan.isPvp()
                    ? Component.translatableWithFallback("freestyle.hud.pvp", "PVP")
                    : upper(BattleHud.tierName(s.plan.tier())))
                .copy()
                .withStyle(ChatFormatting.GRAY));
    badge(g, font, line, sw / 2, y, 1.0F, 16777215, -233828328);
  }

  private static Component mobAlias(Session s) {
    String alias = s.plan.shownAlias();
    return (Component) (alias.isEmpty() ? s.plan.mobName() : Component.literal(alias));
  }

  static String signed(int v) {
    return v > 0 ? "+" + v : (v < 0 ? "−" + -v : "0");
  }

  static int loyaltyColor(int v) {
    return v > 0 ? 5954670 : (v < 0 ? 16734810 : 11053232);
  }

  private static void renderLoyaltyChange(GuiGraphics g, Font font, Session s, int sw, int top) {
    if (ClientBattle.loyaltyId == s.plan.id()) {
      float age =
          Math.min((float) (System.nanoTime() - ClientBattle.loyaltyAt) / 1.0E9F, resultAge(s));
      if (!(age < 0.5F)) {
        float appear = (float) ease(Mth.clamp((age - 0.5F) / 0.35F, 0.0F, 1.0F));
        float in = appear * fadeOut(s);
        int from = ClientBattle.loyaltyFrom;
        int to = ClientBattle.loyaltyTo;
        Component c = Component.literal("LOYALTY " + signed(to - from));
        float scale = 1.5F * (1.0F + 0.3F * (1.0F - appear));
        int w = (int) (font.width(c) * scale) + 10;
        int x = (int) (8.0F + w / 2.0F - (1.0F - in) * (w + 16));
        badge(g, font, c, x, top + 64, scale, 1381660, loyaltyColor(to - from));
      }
    }
  }

  private static void renderBanner(
      GuiGraphics g, Font font, Session s, Session.Turn turn, double beat, int sw, int y) {
    Component banner;
    int color;
    switch (turn) {
      case MOB:
        banner =
            Component.translatableWithFallback(
                "freestyle.hud.mob_turn", "Ход: %s", new Object[] {mobAlias(s)});
        color = 16751164;
        break;
      case PLAYER:
        if (s.partnerAt(beat)) {
          banner =
              Component.translatableWithFallback(
                  "freestyle.hud.mob_turn", "Ход: %s", new Object[] {s.plan.duo().partner()});
          color = 9215231;
        } else {
          banner = Component.translatableWithFallback("freestyle.hud.your_turn", "ТВОЙ ХОД");
          color = 5635967;
        }
        break;
      case COUNT_IN:
        banner = Component.translatableWithFallback("freestyle.hud.get_ready", "Приготовься!");
        color = 16766554;
        break;
      default:
        banner = Component.translatableWithFallback("freestyle.hud.judging", "Толпа решает...");
        color = 16777215;
    }

    double f = beat - Math.floor(beat);
    float pulse =
        s.phase == Session.Phase.PLAY ? 1.0F + 0.07F * (float) Math.pow(1.0 - f, 3.0) : 1.0F;
    text(g, font, upper(banner), sw / 2.0F, y, 2.0F * pulse, color, true);
  }

  private static void renderJudging(GuiGraphics g, Font font, Session s, int sw, int y) {
    long now = System.nanoTime();
    float t = s.judgeSince == 0L ? 0.0F : (float) (now - s.judgeSince) / 1.0E9F;
    float tension = Math.min(1.0F, t / 10.0F);
    int dots = (int) (now / 300000000L % 4L);
    Component c =
        upper(Component.translatableWithFallback("freestyle.hud.judge_thinking", "Судья думает"));
    float pulse =
        1.0F
            + (0.05F + 0.05F * tension)
                * Math.abs((float) Math.sin(t * 3.141592653589793 * (2.0 + t * 0.15)));
    float jitter = 0.4F + 1.4F * tension;
    float jx = (RANDOM.nextFloat() - 0.5F) * jitter;
    float jy = (RANDOM.nextFloat() - 0.5F) * jitter;
    float scale = 2.6F * pulse;
    text(g, font, c, sw / 2.0F + jx, y + jy, scale, 16766554, true);
    if (dots > 0) {
      g.pose().pushPose();
      g.pose().translate(sw / 2.0F + jx + font.width(c) * scale / 2.0F, y + jy, 0.0F);
      g.pose().scale(scale, scale, 1.0F);
      outlined(
          g, font, Component.literal(".".repeat(dots)).getVisualOrderText(), 0.0F, 0.0F, 16766554);
      g.pose().popPose();
    }
  }

  private static void renderCard(GuiGraphics g, Font font, Session s, int sw, int sh, int bar) {
    float age = resultAge(s);
    if (!(age < 0.0F)) {
      boolean draw = noContest(s);
      boolean ielts = s.plan != null && IeltsBank.isIelts(s.plan);
      float k = (float) ease(Math.min(1.0F, age / 0.3F));
      int w = Math.min(Math.min(sw - 40, 380), 2 * (Math.min(thermoLeft, sw) - 10 - sw / 2));
      int pad = 8;
      float cs = 1.4F;
      List<FormattedCharSequence> lines = List.of();
      if (draw) {
        lines =
            font.split(
                Component.translatableWithFallback(
                    "freestyle.hud.card.no_contest", "Судья не ответил — ничья"),
                (int) ((w - 2 * pad) / cs));
      } else if (s.verdict != null && !s.verdict.comment().isEmpty()) {
        String comment =
            ielts
                ? s.verdict.comment()
                : Layer.pick(s.plan.lang(), s.verdict.comment(), s.verdict.commentAlt());
        lines = font.split(Component.literal("«" + comment + "»"), (int) ((w - 2 * pad) / cs));
      }

      int maxLines = ielts ? 4 : 3;
      if (lines.size() > maxLines) {
        lines = lines.subList(0, maxLines);
      }

      List<FormattedCharSequence> why = List.of();
      if (draw) {
        why =
            font.split(
                Component.translatableWithFallback(
                    "freestyle.hud.card.why",
                    "Причина: %s",
                    new Object[] {JudgeFail.reason(s.judgeError)}),
                w - 2 * pad);
        if (why.size() > 3) {
          why = why.subList(0, 3);
        }
      }

      int plateH = draw ? 0 : 36;
      int linesH = Math.round(lines.size() * 10 * cs);
      int whyH = why.isEmpty() ? 0 : 4 + why.size() * 10;
      int h = 10 + plateH + (lines.isEmpty() ? 0 : (draw ? 0 : 6) + linesH) + whyH + 8;
      int bottom = sh - bar - 8;
      int top = bottom - h;
      int x0 = sw / 2 - w / 2;
      g.pose().pushPose();
      g.pose().translate(0.0F, (1.0F - fadeOut(s)) * (h + bar + 16), 0.0F);
      float scale = 1.0F + 0.35F * (1.0F - k);
      g.pose().translate(sw / 2.0F, top + h / 2.0F, 0.0F);
      g.pose().scale(scale, scale, 1.0F);
      g.pose().translate(-sw / 2.0F, -(top + h / 2.0F), 0.0F);
      g.fill(x0 - 2, top - 2, x0 + w + 2, bottom + 2, -10662);
      g.fill(x0, top, x0 + w, bottom, -233828328);
      Component title =
          draw
              ? Component.translatableWithFallback(
                  "freestyle.hud.card.title_failed", "СУДЬЯ МОЛЧИТ")
              : (ielts
                  ? Component.literal("IELTS EXAMINER")
                  : (s.ai
                      ? Component.translatableWithFallback("freestyle.hud.card.by_judge", "СУДЬЯ")
                      : Component.translatableWithFallback(
                          "freestyle.hud.card.by_rhythm", "РИТМ")));
      tab(g, font, title, x0 - 2, top - 1, 1381660, -10662);
      int y = top + 10;
      if (!draw) {
        int signW = 34;
        int pw = (w - 2 * pad - signW) / 2;
        if (ielts) {
          int mobBandScore = Math.round(Mth.clamp(s.mobAccuracy, 0.0F, 1.0F) * 100.0F);
          int meBandScore = Math.round(Mth.clamp(s.finalAccuracy, 0.0F, 1.0F) * 100.0F);
          int meColor = s.won ? 0x55FF55 : 0xFF5555;
          bandPlate(
              g,
              font,
              "TARGET",
              16751164,
              "Band " + IeltsBank.formatBand(mobBandScore),
              16777215,
              !s.won,
              x0 + pad,
              y,
              pw,
              plateH);
          bandPlate(
              g,
              font,
              alias(),
              7268095,
              "Band " + IeltsBank.formatBand(meBandScore),
              meColor,
              s.won,
              x0 + w - pad - pw,
              y,
              pw,
              plateH);
          String sign = s.won ? "✓" : "✗";
          text(
              g,
              font,
              Component.literal(sign),
              sw / 2.0F,
              y + plateH / 2.0F - 13.0F,
              3.0F,
              meColor,
              true);
        } else {
          int mobDeg = Round.degrees(Mth.clamp(s.mobAccuracy, 0.0F, 1.0F));
          int meDeg = Round.degrees(s.finalAccuracy);
          String rival =
              s.plan.isPvp()
                  ? mobAlias(s).getString()
                  : s.plan.mobName().getString().toUpperCase(Locale.ROOT);
          tempPlate(g, font, rival, 16751164, mobDeg, !s.won, x0 + pad, y, pw, plateH);
          tempPlate(g, font, alias(), 7268095, meDeg, s.won, x0 + w - pad - pw, y, pw, plateH);
          String sign = mobDeg > meDeg ? ">" : (mobDeg < meDeg ? "<" : "=");
          text(
              g,
              font,
              Component.literal(sign),
              sw / 2.0F,
              y + plateH / 2.0F - 13.0F,
              3.0F,
              16777215,
              true);
        }
        y += plateH + 6;
      }

      int color = draw ? 16751210 : 16777215;

      for (FormattedCharSequence l : lines) {
        g.pose().pushPose();
        g.pose().translate(sw / 2.0F, y, 0.0F);
        g.pose().scale(cs, cs, 1.0F);
        g.drawString(font, l, -font.width(l) / 2, 0, color, false);
        g.pose().popPose();
        y += Math.round(10.0F * cs);
      }

      y += 4;

      for (FormattedCharSequence l : why) {
        g.drawString(font, l, sw / 2 - font.width(l) / 2, y, 13159642, false);
        y += 10;
      }

      g.pose().popPose();
    }
  }

  private static void renderIeltsJudgingHud(GuiGraphics g, Font font, Session s, int sw) {
    if (s.awaitingReview) {
      return;
    }
    long elapsedMs =
        s.judgeSince == 0L ? 0L : Math.max(0L, (System.nanoTime() - s.judgeSince) / 1000000L);
    int secs = (int) (elapsedMs / 1000L);
    String dots = ".".repeat((int) ((elapsedMs / 400L) % 3L) + 1);
    int w = Math.min(340, sw - 28);
    int h = 42;
    int x0 = (sw - w) / 2;
    int y0 = 12;
    g.fill(x0 - 1, y0 - 1, x0 + w + 1, y0 + h + 1, 0xFF3A5A8C);
    g.fill(x0, y0, x0 + w, y0 + h, 0xCC0D1422);
    g.drawCenteredString(font, "IELTS EXAMINER GRADING" + dots, sw / 2, y0 + 8, 0xFFD86B);
    g.drawCenteredString(
        font,
        "Elapsed: " + secs + "s · Audio & TTS review will open automatically",
        sw / 2,
        y0 + 24,
        0xB8C6DB);
  }

  private static void renderIeltsSpeakingHud(
      GuiGraphics g, Font font, Session s, double beat, int sw, int sh, int top) {
    int totalRounds = Math.max(1, s.plan.rounds());
    int r = Math.max(0, Math.min(totalRounds - 1, s.ieltsRoundIndex()));
    boolean prep = s.ieltsInPrep();
    IeltsSpeakingPacing.Target target = s.ieltsPacingTarget();
    double elapsedSec = s.ieltsPhaseElapsedSec();
    String keyName = ClientEvents.SPEAK_DONE.getTranslatedKeyMessage().getString();
    if (keyName == null || keyName.isBlank()) {
      keyName = "Enter";
    }

    int w = Math.min(448, sw - 28);
    int x0 = (sw - w) / 2;
    int pad = 10;

    List<String> qLines =
        r < s.plan.verses().size() ? s.plan.verses().get(r) : List.of("Speak clearly.");
    int per = Math.max(1, s.plan.playerLines());
    int wordOffset = r * per;

    int headerH = 26;
    int statusH = 14;
    int questionH = qLines.size() * 11 + 8;
    int guideH = 16;
    int chipsH = 20;
    int footerH = 16;
    int h = headerH + statusH + questionH + guideH + chipsH + footerH + 16;
    int bottom = sh - Math.max(top, 8) - 10;
    int y0 = Math.max(top + 6, bottom - h);

    IeltsSpeakingPacing.Zone zone =
        prep ? IeltsSpeakingPacing.Zone.TOO_SHORT : IeltsSpeakingPacing.zoneOf(target, elapsedSec);
    boolean blind = !prep && ClientConfig.isBlindTimerActive(s.plan.tier());
    int borderColor =
        prep
            ? 0xFFFFCC44
            : (blind
                ? 0xFF4A78C2
                : switch (zone) {
                  case TOO_SHORT -> 0xFFD8A83C;
                  case SWEET_SPOT -> 0xFF45D86B;
                  case TOO_LONG ->
                      ((System.currentTimeMillis() / 350L) % 2L == 0L) ? 0xFFFF5555 : 0xFFAA2222;
                });

    // Translucent exam panel with live pace-colored border
    g.fill(x0 - 2, y0 - 2, x0 + w + 2, y0 + h + 2, borderColor);
    g.fill(x0, y0, x0 + w, y0 + h, -434890984);

    String part = IeltsBank.partLabel(s.plan.tier());
    String targetBand = IeltsBank.formatBand(IeltsBank.targetScore(s.plan.tier()));
    int y = y0 + 6;
    g.drawString(
        font,
        "IELTS " + part + " · Band " + targetBand + " · Turn " + (r + 1) + "/" + totalRounds,
        x0 + pad,
        y,
        16766554,
        false);

    String rightLabel;
    int phaseColor;
    boolean ttsPrep = s.ieltsIsPreparingTts();
    if (ttsPrep) {
      String dots = ".".repeat((int) ((System.currentTimeMillis() / 350L) % 3L) + 1);
      rightLabel = "PREPARING TTS" + dots;
      phaseColor = 0x77E5FF;
    } else if (prep) {
      int left = Math.max(0, (int) Math.ceil(target.prepSec() - elapsedSec));
      rightLabel = "PREPARE " + IeltsSpeakingPacing.formatSec(left);
      phaseColor = 0xFFCC44;
    } else if (blind) {
      rightLabel = "BLIND TIMER · " + target.rangeText();
      phaseColor = 0x77B5FF;
    } else {
      String elapsedStr = IeltsSpeakingPacing.formatSec((int) Math.floor(elapsedSec));
      rightLabel = "SPEAK " + elapsedStr + " / " + target.rangeText();
      phaseColor = IeltsSpeakingPacing.zoneColor(zone);
    }
    g.drawString(font, rightLabel, x0 + w - pad - font.width(rightLabel), y, phaseColor, false);

    // 3-zone Time-Sense Pace Bar (or TTS loading / hidden Blind Timer bar)
    int barY = y + 12;
    int barW = w - 2 * pad;
    int barH = 6;
    if (ttsPrep) {
      g.fill(x0 + pad, barY, x0 + pad + barW, barY + barH, 0xFF1A2538);
      int segW = Math.max(24, barW / 4);
      int pos = (int) ((System.currentTimeMillis() / 12L) % Math.max(1, barW - segW));
      g.fill(x0 + pad + pos, barY, x0 + pad + pos + segW, barY + barH, 0xFF55DDFF);
    } else if (prep) {
      double prepFrac = Math.max(0.0, Math.min(1.0, elapsedSec / Math.max(1.0, target.prepSec())));
      g.fill(x0 + pad, barY, x0 + pad + barW, barY + barH, 0xFF22222A);
      g.fill(
          x0 + pad,
          barY,
          x0 + pad + Math.max(2, (int) Math.round(barW * prepFrac)),
          barY + barH,
          0xFFFFCC44);
    } else if (blind) {
      g.fill(x0 + pad, barY, x0 + pad + barW, barY + barH, 0xFF1A2538);
      int pulseW = (int) (barW * (0.18 + 0.08 * Math.sin(System.currentTimeMillis() / 420.0)));
      int pulseX = x0 + pad + (barW - pulseW) / 2;
      g.fill(pulseX, barY, pulseX + pulseW, barY + barH, 0xFF3E6BB3);
    } else {
      int minX = x0 + pad + (int) Math.round(barW * IeltsSpeakingPacing.minMarkerFraction(target));
      int maxX = x0 + pad + (int) Math.round(barW * IeltsSpeakingPacing.maxMarkerFraction(target));
      // Dim background showing the 3 target zones
      g.fill(x0 + pad, barY, minX, barY + barH, 0xFF3A311A);
      g.fill(minX, barY, maxX, barY + barH, 0xFF173D24);
      g.fill(maxX, barY, x0 + pad + barW, barY + barH, 0xFF421A1D);
      // Active fill up to current time
      int curW =
          Math.max(2, (int) Math.round(barW * IeltsSpeakingPacing.barFraction(target, elapsedSec)));
      g.fill(x0 + pad, barY, x0 + pad + curW, barY + barH, 0xFF000000 | phaseColor);
      // Crisp MIN and MAX marker ticks
      g.fill(minX, barY - 2, minX + 1, barY + barH + 2, 0xFFFFFFFF);
      g.fill(maxX, barY - 2, maxX + 1, barY + barH + 2, 0xFFFFFFFF);
    }

    // Live Time-Sense Coaching Line
    int sy = barY + 10;
    String statusLine =
        ttsPrep
            ? "Preparing Examiner Voice (Kokoro-82M UK)... Timer starts when ready · ["
                + keyName
                + "] Skip"
            : (prep
                ? "Listen to the question · Press [" + keyName + "] to start speaking immediately"
                : (blind
                    ? "BLIND TIMER ON — trust your internal clock ("
                        + target.rangeText()
                        + ") & press ["
                        + keyName
                        + "] when done"
                    : IeltsSpeakingPacing.liveHint(target, elapsedSec, keyName)));
    g.drawString(font, statusLine, x0 + pad, sy, prep ? 0xFFE6EAFF : phaseColor, false);

    // Examiner question (always visible)
    int qy = sy + 13;
    g.fill(x0 + pad - 2, qy - 2, x0 + w - pad + 2, qy + qLines.size() * 11 + 2, 0xCC12141E);
    for (int i = 0; i < qLines.size(); i++) {
      g.drawString(font, qLines.get(i), x0 + pad + 2, qy + i * 11 + 1, 16777215, false);
    }

    // Soft structure phase indicator synced to target maxSec
    int gy = qy + qLines.size() * 11 + 6;
    String[] steps = {"1.Answer", "2.Reason", "3.Example", "4.Wrap-up"};
    double structProg = Math.min(0.999, elapsedSec / Math.max(1.0, target.maxSec()));
    int activeStep = prep ? -1 : Math.min(3, (int) Math.floor(structProg * 4.0));
    int gx = x0 + pad;
    for (int i = 0; i < steps.length; i++) {
      int col = i == activeStep ? 0x55FFFF : 0x888C9E;
      String lbl = i == activeStep ? "[" + steps[i] + "]" : steps[i];
      g.drawString(font, lbl, gx, gy, col, false);
      gx += font.width(lbl) + 10;
    }

    // Free-order target word checklist pills
    int cy = gy + 14;
    int cx = x0 + pad;
    for (int i = 0; i < per && (wordOffset + i) < s.round.lines.size(); i++) {
      Round.Line ln = s.round.lines.get(wordOffset + i);
      boolean used = ln.grade != Round.Grade.NONE;
      String chip = (used ? "✓ " : "• ") + ln.word;
      int cw = font.width(chip) + 8;
      if (cx + cw > x0 + w - pad - 12) {
        break;
      }
      int bg = used ? 0xFF194D28 : 0xFF262A3A;
      int fg = used ? 0xFF66FF88 : 0xFFE6EAFF;
      g.fill(cx, cy - 2, cx + cw, cy + 11, bg);
      g.drawString(font, chip, cx + 4, cy, fg, false);
      cx += cw + 5;
    }

    // Bottom manual control bar
    int fy = cy + 16;
    boolean lastTurn = (r + 1 >= totalRounds);
    String actionText =
        prep
            ? "[" + keyName + "] Start Speaking Now"
            : (lastTurn
                ? "[" + keyName + "] Finish & Submit Answer"
                : "[" + keyName + "] Finish Turn -> Next Question");
    int btnBg =
        prep
            ? 0xFF2B3448
            : (zone == IeltsSpeakingPacing.Zone.SWEET_SPOT
                ? 0xFF19522B
                : (zone == IeltsSpeakingPacing.Zone.TOO_LONG ? 0xFF662226 : 0xFF2B3448));
    int btnFg =
        prep
            ? 0xFFE6EAFF
            : (zone == IeltsSpeakingPacing.Zone.SWEET_SPOT
                ? 0xFF88FFAA
                : (zone == IeltsSpeakingPacing.Zone.TOO_LONG ? 0xFFFFAAAA : 0xFFD0D8EE));
    int bw = font.width(actionText) + 12;
    g.fill(x0 + pad, fy - 2, x0 + pad + bw, fy + 10, btnBg);
    g.drawString(font, actionText, x0 + pad + 6, fy, btnFg, false);

    String escHint = "Esc x2: Forfeit";
    g.drawString(font, escHint, x0 + w - pad - 12 - font.width(escHint), fy, 0xFF8A93A8, false);

    if (s.micActive() && s.phase == Session.Phase.PLAY) {
      int lh = Math.round(s.level * 18.0F);
      int mx = x0 + w - pad - 4;
      int mb = fy + 9;
      g.fill(mx - 1, mb - 19, mx + 4, mb + 1, -16777216);
      g.fill(mx, mb - lh, mx + 3, mb, -11141291);
    }
  }

  private static void bandPlate(
      GuiGraphics g,
      Font font,
      String name,
      int nameColor,
      String bandText,
      int bandColor,
      boolean winner,
      int x,
      int y,
      int w,
      int h) {
    g.fill(x, y, x + w, y + h, winner ? -13751782 : -14934486);
    if (winner) {
      outline(g, x - 1, y - 1, x + w + 1, y + h + 1, -10662);
    }

    float ns = Math.min(1.0F, (w - 8.0F) / Math.max(1, font.width(name)));
    g.pose().pushPose();
    g.pose().translate(x + w / 2.0F, y + 4, 0.0F);
    g.pose().scale(ns, ns, 1.0F);
    g.drawString(font, name, -font.width(name) / 2, 0, nameColor, false);
    g.pose().popPose();
    float sc = Math.min(1.6F, (w - 6.0F) / Math.max(1, font.width(bandText)));
    g.pose().pushPose();
    g.pose().translate(x + w / 2.0F, y + 16, 0.0F);
    g.pose().scale(sc, sc, 1.0F);
    g.drawString(font, bandText, -font.width(bandText) / 2, 0, bandColor, false);
    g.pose().popPose();
  }

  private static void tempPlate(
      GuiGraphics g,
      Font font,
      String name,
      int nameColor,
      int degrees,
      boolean winner,
      int x,
      int y,
      int w,
      int h) {
    g.fill(x, y, x + w, y + h, winner ? -13751782 : -14934486);
    if (winner) {
      outline(g, x - 1, y - 1, x + w + 1, y + h + 1, -10662);
    }

    float ns = Math.min(1.0F, (w - 8.0F) / Math.max(1, font.width(name)));
    g.pose().pushPose();
    g.pose().translate(x + w / 2.0F, y + 4, 0.0F);
    g.pose().scale(ns, ns, 1.0F);
    g.drawString(font, name, -font.width(name) / 2, 0, nameColor, false);
    g.pose().popPose();
    String t = deg(degrees);
    float sc = Math.min(2.0F, (w - 6.0F) / Math.max(1, font.width(t)));
    g.pose().pushPose();
    g.pose().translate(x + w / 2.0F, y + 15, 0.0F);
    g.pose().scale(sc, sc, 1.0F);
    g.drawString(font, t, -font.width(t) / 2, 0, degColor(degrees), false);
    g.pose().popPose();
  }

  static String deg(int d) {
    return (d > 0 ? "+" : (d < 0 ? "−" : "")) + Math.abs(d) + "°";
  }

  static int degColor(int d) {
    return d <= -15 ? 12448767 : (d >= 15 ? 16747088 : 16777215);
  }

  private static void renderGrid(GuiGraphics g, Font font, Session s, double beat, int sw, int sh) {
    if (!rows.isEmpty()) {
      gradeRight =
          thermoLeft - 4 >= sw / 2 + gridW() / 2 + 8 + 66 || thermoBottom < gridTop(sh) - 18;
      int bpl = s.beat.beatsPerLine();
      int x0 = sw / 2 - gridW() / 2;
      int top = gridTop(sh);
      int bottom = sh - 6;
      int step = 21;
      boolean started = beat >= s.countInBeats;
      int cur = started ? (int) Math.floor((beat - s.countInBeats) / bpl) : 0;
      cur = Math.min(cur, rows.size() - 1);
      double local = started ? beat - rows.get(cur).start() : -1.0;
      double scroll =
          cur
              + (started && cur < rows.size() - 1
                  ? smooth(Mth.clamp((local - (bpl - 0.5)) / 0.5, 0.0, 1.0))
                  : 0.0);
      g.fill(x0 - 6, top - 6, x0 + gridW() + 6, bottom + 4, -12828584);
      g.fill(x0 - 5, top - 5, x0 + gridW() + 5, bottom + 3, -233828328);
      g.enableScissor(x0 - 96, top - 4, x0 + gridW() + 96, bottom + 3);
      int first = (int) Math.floor(scroll);

      for (int i = first; i <= first + 5; i++) {
        if (i >= 0) {
          int y = top + (int) Math.round((i - scroll) * step);
          if (i >= rows.size()) {
            ghostRow(g, x0, y, bpl, i - rows.size());
          } else {
            boolean active = started && i == cur && local < bpl;
            if (rows.get(i).mob) {
              mobRow(g, font, s, rows.get(i), active, i < cur, local, x0, y, bpl);
            } else {
              playerRow(g, font, s, rows.get(i), active, local, x0, y, bpl);
            }
          }
        }
      }

      g.disableScissor();
      int curY = top + (int) Math.round((cur - scroll) * step);
      flyX = x0 + 186 + 3 + 64.0F;
      flyY = curY - 14;
      ShowHud.Row now = rows.get(cur);
      if (s.plan.isPvp() && now.mob) {
        Component tab =
            Component.translatableWithFallback(
                "freestyle.hud.pvp_reads", "читает %s", new Object[] {mobAlias(s)});
        tab(g, font, tab, x0 - 6, top - 6, 16777215, -8765932);
      } else if (!now.mob && s.round.lines.get(now.index).partner) {
        Component tab =
            Component.translatableWithFallback(
                "freestyle.hud.pvp_reads", "читает %s", new Object[] {s.plan.duo().partner()});
        tab(g, font, tab, x0 - 6, top - 6, 16777215, -13747574);
      } else if (!s.plan.isPvp() && (now.mob || !started)) {
        String from = s.plan.shownMobLang();
        Component lang =
            from.isEmpty()
                ? Component.translatableWithFallback("freestyle.hud.lang_default", "мобьего")
                : Component.literal(from);
        Component tab =
            Component.translatableWithFallback(
                "freestyle.hud.translation", "перевод с %s", new Object[] {lang});
        tab(g, font, tab, x0 - 6, top - 6, 16777215, -8765932);
      } else {
        int combo = s.ai ? 0 : combo(s.round);
        if (combo >= 2) {
          Component c =
              Component.translatableWithFallback(
                  "freestyle.hud.combo", "x%s КОМБО", new Object[] {combo});
          int w = font.width(c) + 8;
          tab(
              g,
              font,
              c,
              x0 + gridW() + 6 - w,
              top - 6,
              1381660,
              0xFF000000 | (combo >= 4 ? 16743679 : 16766554));
        }

        int per = Math.max(1, s.plan.playerLines());
        Component n =
            Component.translatableWithFallback(
                "freestyle.hud.line", "СТРОКА %s/%s", new Object[] {now.index % per + 1, per});
        tab(g, font, n, x0 - 6, top - 6, 16777215, -14788044);
      }

      if (started && local >= 0.0 && local < bpl) {
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 20.0F);
        ball(g, x0, cur, curY, step, local, bpl);
        g.pose().popPose();
      }
    }
  }

  private static void ghostRow(GuiGraphics g, int x0, int y, int bpl, int k) {
    int a = (int) (192.0 * Math.max(0.0, 1.0 - 0.3 * (k + 1)));
    if (a > 0) {
      int cw = cellW(bpl);

      for (int c = 0; c < bpl - 1; c++) {
        int cx = x0 + c * (cw + 3);
        g.fill(cx, y, cx + cw, y + 18, a << 24 | 1842730);
      }

      g.fill(x0 + 186 + 3, y, x0 + gridW(), y + 18, a << 24 | 1842730);
    }
  }

  private static int cellW(int bpl) {
    int n = Math.max(1, bpl - 1);
    return (186 - (n - 1) * 3) / n;
  }

  private static float cellCenter(int x0, int c, int bpl) {
    return x0 + c * (cellW(bpl) + 3) + cellW(bpl) / 2.0F;
  }

  private static void playerRow(
      GuiGraphics g,
      Font font,
      Session s,
      ShowHud.Row row,
      boolean active,
      double local,
      int x0,
      int y,
      int bpl) {
    Round.Line l = s.round.lines.get(row.index);
    int cw = cellW(bpl);
    boolean partner = l.partner;
    boolean named = !active && (s.plan.isDuo() || s.plan.isPvp());

    for (int c = 0; c < bpl - 1; c++) {
      int cx = x0 + c * (cw + 3);
      g.fill(cx, y, cx + cw, y + 18, active ? (partner ? -14797488 : -13946810) : -14934486);
      int mx = cx + cw / 2;
      int my = y + 9;
      boolean on = active && local >= c && local < c + 1;
      int r = on ? 3 : 2;
      if (!named || c != 0) {
        g.fill(
            mx - r,
            my - r,
            mx + r,
            my + r,
            on ? 0xFF000000 | (partner ? 9215231 : 16766554) : -9801848);
      }

      if (partner && on) {
        g.fill(cx, y + 18 - 2, cx + cw, y + 18, -7561985);
      }
    }

    if (named) {
      cellText(
          g,
          font,
          partner ? s.plan.duo().partner() : alias(),
          x0,
          y,
          cw,
          partner ? 9414856 : 13152888,
          1.0F);
    }

    int color = row.color;
    float pop = 1.0F;
    float shake = 0.0F;
    int glow = 0;
    long at = gradedAt.length > row.index ? gradedAt[row.index] : 0L;
    if (!s.ai && l.grade != Round.Grade.NONE && at != 0L) {
      float age = (float) (System.nanoTime() - at) / 1.0E9F;
      if (l.grade == Round.Grade.MISS) {
        color = 14698568;
        shake = (float) Math.sin(age * 70.0F) * 4.0F * Math.max(0.0F, 1.0F - age / 0.45F);
      } else {
        pop = 1.0F + 0.35F * Math.max(0.0F, 1.0F - age / 0.3F);
        if (age < 0.15F) {
          glow = (int) ((1.0F - age / 0.15F) * 64.0F);
        }
      }

      badgeGrade(g, font, l.grade, x0, y);
    } else if (active) {
      double f = local - Math.floor(local);
      pop = 1.0F + 0.06F * (float) Math.pow(1.0 - f, 3.0);
    }

    plate(g, font, row.word(s.plan.showAlt()), x0 + 186 + 3, y, color, pop, shake, glow);
    if (active) {
      outline(g, x0 - 1, y - 1, x0 + gridW() + 1, y + 18 + 1, partner ? -7561985 : -1);
    }
  }

  private static void mobRow(
      GuiGraphics g,
      Font font,
      Session s,
      ShowHud.Row row,
      boolean active,
      boolean past,
      double local,
      int x0,
      int y,
      int bpl) {
    boolean alt = s.plan.showAlt();
    String[] cells = s.mobLines.get(row.index).cells(alt);
    boolean rap = cells != null;
    if (cells == null) {
      cells = new String[0];
    }

    int cw = cellW(bpl);

    for (int c = 0; c < bpl - 1; c++) {
      int cx = x0 + c * (cw + 3);
      boolean now = active && local >= c && local < c + 1;
      boolean read = past || active && local >= c + 1;
      g.fill(cx, y, cx + cw, y + 18, now ? -11915694 : (active ? -13425606 : -14934486));
      if (now) {
        g.fill(cx, y + 18 - 2, cx + cw, y + 18, -26052);
      }

      if (!rap) {
        if (!active && c == 0) {
          cellText(g, font, s.plan.shownAlias(), cx, y, cw, 13146232, 1.0F);
        } else {
          int r = now ? 3 : 2;
          g.fill(cx + cw / 2 - r, y + 9 - r, cx + cw / 2 + r, y + 9 + r, now ? -26052 : -9801848);
        }
      } else {
        String t = c < cells.length ? cells[c] : "";
        if (!t.isEmpty()) {
          int color = now ? 16766554 : (read ? 8291224 : (active ? 16777215 : 14212328));
          float pop = now ? 1.0F + 0.15F * (float) Math.pow(1.0 - (local - c), 3.0) : 1.0F;
          cellText(g, font, t, cx, y, cw, color, pop);
        }
      }
    }

    boolean landed = active && local >= bpl - 1;
    float pop =
        landed ? 1.0F + 0.25F * (float) Math.max(0.0, 1.0 - (local - (bpl - 1)) * 2.5) : 1.0F;
    plate(g, font, row.word(alt), x0 + 186 + 3, y, row.color, pop, 0.0F, 0);
    if (active) {
      outline(g, x0 - 1, y - 1, x0 + gridW() + 1, y + 18 + 1, -26052);
    }
  }

  static void cellText(
      GuiGraphics g, Font font, String t, int cx, int y, int cw, int color, float pop) {
    float room = cw - 4.0F;
    float one = Math.min(1.1F, room / Math.max(1, font.width(t)));
    String[] lines = new String[] {t};
    float scale = one;
    int sp = t.indexOf(32);
    if (one < 0.8F && sp > 0) {
      int best = sp;

      for (int i = sp; i >= 0; i = t.indexOf(32, i + 1)) {
        if (Math.abs(i - t.length() / 2) < Math.abs(best - t.length() / 2)) {
          best = i;
        }
      }

      String a = t.substring(0, best);
      String b = t.substring(best + 1);
      float two = Math.min(0.9F, room / Math.max(1, Math.max(font.width(a), font.width(b))));
      if (two > one) {
        lines = new String[] {a, b};
        scale = two;
      }
    }

    float lineH = 9.0F * scale;
    g.pose().pushPose();
    g.pose().translate(cx + cw / 2.0F, y + 9.0F, 0.0F);
    g.pose().scale(pop, pop, 1.0F);
    float y0 = -lines.length * lineH / 2.0F + 0.5F * scale;

    for (int i = 0; i < lines.length; i++) {
      g.pose().pushPose();
      g.pose().translate(0.0F, y0 + i * lineH, 0.0F);
      g.pose().scale(scale, scale, 1.0F);
      g.drawString(font, lines[i], -font.width(lines[i]) / 2, 0, color, false);
      g.pose().popPose();
    }

    g.pose().popPose();
  }

  static void plate(
      GuiGraphics g,
      Font font,
      String word,
      int x,
      int y,
      int color,
      float pop,
      float shake,
      int glow) {
    float cx = x + 64.0F + shake;
    float cy = y + 9.0F;
    if (glow > 0) {
      g.fill(x - 4, y - 4, x + 128 + 4, y + 18 + 4, glow << 24 | color & 16777215);
    }

    g.pose().pushPose();
    g.pose().translate(cx, cy, 0.0F);
    g.pose().scale(pop, pop, 1.0F);
    int hw = 64;
    int hh = 9;
    g.fill(-hw, -hh, hw, hh, 0xFF000000 | color);
    g.fill(-hw, hh - 2, hw, hh, 0xFF000000 | darker(color));
    Component c = Component.literal(word);
    float s = Math.min(1.6F, 120.0F / Math.max(1, font.width(c)));
    g.pose().scale(s, s, 1.0F);
    g.drawString(font, c, -font.width(c) / 2, -4, 1381660, false);
    g.pose().popPose();
  }

  private static void badgeGrade(GuiGraphics g, Font font, Round.Grade grade, int x0, int y) {
    Component t = gradeLabel(grade);
    ResourceLocation icon =
        grade == Round.Grade.PERFECT ? COLD : (grade == Round.Grade.MISS ? HOT : null);
    int w = font.width(t) + 8 + (icon != null ? 12 : 0);
    int x = gradeRight ? x0 + gridW() + 8 : x0 - 18 - w;
    g.fill(x, y, x + w, y + 18, -233828328);
    g.fill(x, y + 18 - 2, x + w, y + 18, 0xFF000000 | gradeColor(grade));
    int tx = x + 4;
    if (icon != null) {
      icon(g, icon, tx, y + 4, 10);
      tx += 12;
    }

    g.drawString(font, t, tx, y + 5, gradeColor(grade), false);
  }

  private static void ball(
      GuiGraphics g, int x0, int cur, int curY, int step, double local, int bpl) {
    for (int k = 4; k >= 0; k--) {
      double t = local - 0.045 * k;
      int row = cur;
      int rowY = curY;
      if (t < 0.0) {
        if (cur == 0) {
          continue;
        }

        row = cur - 1;
        rowY = curY - step;
        t += bpl;
      }

      float[] p = ballPos(x0, row, rowY, rowY + step, t, bpl);
      int r = k == 0 ? 5 : Math.max(1, 4 - k);
      int alpha = k == 0 ? 255 : 176 - k * 37;
      if (k == 0 && have(BALL)) {
        RenderSystem.enableBlend();
        g.blit(BALL, (int) p[0] - 5, (int) p[1] - 5, 10, 10, 0.0F, 0.0F, 16, 16, 16, 16);
      } else {
        int c = alpha << 24 | 16747038;
        g.fill((int) p[0] - r, (int) p[1] - r, (int) p[0] + r, (int) p[1] + r, c);
        if (k == 0) {
          g.fill((int) p[0] - r, (int) p[1] + r - 2, (int) p[0] + r, (int) p[1] + r, -4173302);
          g.fill((int) p[0] - 3, (int) p[1] - 3, (int) p[0] - 1, (int) p[1] - 1, -7232);
        }
      }
    }
  }

  private static float rest(int row, int rowY) {
    return rows.get(row).mob ? rowY - 1 : rowY + 9.0F;
  }

  private static float[] ballPos(int x0, int row, int rowY, int nextY, double local, int bpl) {
    int i = (int) Math.floor(local);
    double f = local - i;
    float wordX = x0 + 186 + 3 + 64.0F;
    float onWord = rowY - 2;
    float dots = rest(row, rowY);
    if (i >= bpl - 1) {
      if (row + 1 >= rows.size()) {
        return new float[] {
          wordX, onWord - (float) Math.sin(Math.min(1.0, f * 2.0) * 3.141592653589793) * 4.0F
        };
      }

      float tx = cellCenter(x0, 0, bpl);
      float ty = rest(row + 1, nextY);
      float y = (float) Mth.lerp(f, onWord, ty) - (float) Math.sin(f * 3.141592653589793) * 18.0F;
      return new float[] {(float) Mth.lerp(smooth(f), wordX, tx), y};
    } else {
      float from = cellCenter(x0, i, bpl);
      boolean last = i + 1 >= bpl - 1;
      float to = last ? wordX : cellCenter(x0, i + 1, bpl);
      float y =
          (float) Mth.lerp(f, dots, last ? onWord : dots)
              - (float) Math.sin(f * 3.141592653589793) * 13.0F;
      return new float[] {(float) Mth.lerp(f, from, to), y};
    }
  }

  private static void renderThermo(GuiGraphics g, Font font, Session s, int sw, int sh, int top) {
    int y0 = top + 6;
    float byH = (sh - top - 4 - y0) / 188.0F;
    float byW = (sw / 2.0F - gridW() / 2.0F - 16.0F) / 53.0F;
    float zoom = Mth.clamp(Math.min(Math.min(byH, byW), 0.8F * sh / 188.0F), 0.75F, 2.5F);
    float slide =
        s.phase == Session.Phase.RESULT ? (1.0F - fadeOut(s)) * (53.0F * zoom + 12.0F) : 0.0F;
    thermoLeft = Math.round(sw - 6 - 53.0F * zoom);
    thermoBottom = Math.round(y0 + 188.0F * zoom);
    g.pose().pushPose();
    g.pose().translate(sw - 6 + slide, y0, 0.0F);
    g.pose().scale(zoom, zoom, 1.0F);
    int y = 0;
    int fw = 24;
    int fh = 128;
    int px1 = 0;
    int fx = px1 - 4 - fw;
    int px0 = fx - 24;
    int fy = y + 22;
    int tubeX0 = fx + 9;
    int tubeX1 = fx + 15;
    int tubeTop = fy + 6;
    int tubeBottom = fy + 111;
    int bulbX = fx + 12;
    int bulbY = fy + 118;
    double a = Mth.clamp(shownAcc, 0.0, 1.0);
    int deg = Round.degrees(a);
    boolean zero = s.phase == Session.Phase.RESULT && absoluteZero(s) && resultAge(s) >= 0.0F;
    float za = zero ? resultAge(s) : 0.0F;
    float burst = zero ? (float) Math.pow(Mth.clamp((za - 0.5F) / 1.1F, 0.0F, 1.0F), 3.0) : 0.0F;
    boolean cracked = zero && za >= 1.6F;
    if (zero) {
      deg = zeroDegrees(s, za);
    }

    g.fill(px0 - 1, y - 1, px1 + 1, fy + fh + 38, -12828584);
    g.fill(px0, y, px1, fy + fh + 37, -233828328);
    icon(g, COLD, px0 + 3, y + 3, 14);
    g.drawString(font, "COLD", px0 + 19, y + 6, 12448767, false);
    if (deg <= -51) {
      if (coldSince == 0L) {
        coldSince = System.nanoTime();
      }

      float age = (float) (System.nanoTime() - coldSince) / 1.0E9F;
      float pop = 1.0F + 0.6F * Math.max(0.0F, 1.0F - age / 0.35F);
      int size = (int) (18.0F * pop);
      icon(g, COLD, (px0 + px1) / 2 - size / 2, y - size - 2, size);
    } else {
      coldSince = 0L;
    }

    int mercury = cracked ? 12579071 : lerpColor(16726831, 5224703, (float) a);
    int level = tubeBottom - (int) Math.round(a * (tubeBottom - tubeTop));
    if (zero) {
      level = cracked ? tubeTop : Math.round(Mth.lerp(burst, level, y - 34));
    }

    boolean art = have(THERMO);
    if (!art) {
      g.fill(tubeX0 - 2, fy + 2, tubeX1 + 2, tubeBottom + 3, -1512204);
      disc(g, bulbX, bulbY, 9, -1512204);
    }

    g.fill(tubeX0, fy + 4, tubeX1, tubeBottom + 3, -14539473);
    g.fill(tubeX0, Math.max(level, fy + 4), tubeX1, tubeBottom + 3, 0xFF000000 | mercury);
    disc(g, bulbX, bulbY, 7, 0xFF000000 | mercury);
    if (art) {
      RenderSystem.enableBlend();
      g.blit(THERMO, fx, fy, fw, fh, 0.0F, 0.0F, fw, fh, fw, fh);
    }

    if (zero && !cracked && level < fy + 4) {
      g.fill(tubeX0, level, tubeX1, fy + 4, 0xFF000000 | lerpColor(5224703, 16777215, burst));
    }

    for (int d = 30; d >= -60; d -= 15) {
      int ty = tubeBottom - (int) Math.round((30 - d) / 90.0 * (tubeBottom - tubeTop));
      if (!art) {
        g.fill(fx + 16, ty, fx + 20, ty + 1, -4669744);
      }

      if (d % 30 == 0) {
        String lbl = d > 0 ? "+" + d : Integer.toString(d);
        g.drawString(
            font,
            lbl,
            fx - 1 - font.width(lbl),
            ty - 4,
            d <= -30 ? 12448767 : (d > 0 ? 16752768 : 16777215),
            false);
      }
    }

    if (deg < -15) {
      float k = (float) Mth.clamp((-15 - deg) / 45.0, 0.0, 1.0);
      int h = 3 + Math.round(13.0F * k);
      if (have(ICICLES)) {
        RenderSystem.enableBlend();
        g.blit(ICICLES, fx - 1, y + 18, px1 - fx, h, 0.0F, 0.0F, px1 - fx, 16, 64, 16);
      } else {
        for (int x = fx; x < px1 - 2; x += 5) {
          int len = (int) (h * (0.6 + 0.4 * Math.abs(Math.sin(x * 1.7))));

          for (int j = 0; j < len; j++) {
            int w = Math.max(1, 3 - j * 3 / Math.max(1, len));
            g.fill(x - w / 2, y + 18 + j, x - w / 2 + w, y + 19 + j, -2230529);
          }
        }
      }
    }

    if (!s.ai && !s.plan.isPvp() || resultAge(s) >= 0.0F && !noContest(s)) {
      int mob = Round.degrees(Mth.clamp(s.mobAccuracy, 0.0F, 1.0F));
      int my = tubeBottom - (int) Math.round((30 - mob) / 90.0 * (tubeBottom - tubeTop));
      g.fill(fx + 2, my - 1, fx + fw - 2, my + 1, -26052);
      g.fill(fx + fw - 2, my - 3, fx + fw, my + 3, -26052);
    }

    if (cracked) {
      thermoCracks(g, s, px0, y, px1, fy + fh + 37, tubeX0, tubeX1, fy + 4, za - 1.6F);
    }

    icon(g, HOT, px0 + 3, fy + fh + 4, 14);
    g.drawString(
        font,
        Component.translatableWithFallback("freestyle.hud.heat", "ЖАРА"),
        px0 + 19,
        fy + fh + 7,
        16747088,
        false);
    String t = (deg > 0 ? "+" : (deg < 0 ? "−" : "")) + Math.abs(deg) + "°";
    g.pose().pushPose();
    float jit = zero && !cracked ? burst * 1.5F : 0.0F;
    g.pose()
        .translate(
            (px0 + px1) / 2.0F + jit * (float) Math.sin(za * 70.0F),
            fy + fh + 21 + jit * (float) Math.cos(za * 53.0F),
            0.0F);
    float ts = Math.min(1.5F, (float) (px1 - px0 - 4) / font.width(t));
    g.pose().scale(ts, ts, 1.0F);
    g.drawString(
        font,
        t,
        -font.width(t) / 2,
        0,
        deg <= -15 ? 12448767 : (deg >= 15 ? 16747088 : 16777215),
        false);
    g.pose().popPose();
    g.pose().popPose();
  }

  private static void renderFlies(GuiGraphics g, Font font) {
    long now = System.nanoTime();
    Iterator<ShowHud.Fly> it = FLIES.iterator();

    while (it.hasNext()) {
      ShowHud.Fly f = it.next();
      float a = (float) (now - f.born) / 1.0E9F;
      if (a > 1.0F) {
        it.remove();
      } else {
        float y = flyY - (float) ease(Math.min(1.0, a / 0.8)) * 30.0F;
        float scale =
            2.0F
                * (a < 0.1F
                    ? 0.5F + a * 5.0F
                    : (a > 0.75F ? Math.max(0.05F, 1.0F - (a - 0.75F) * 4.0F) : 1.0F));
        g.pose().pushPose();
        g.pose().translate(flyX, y, 0.0F);
        g.pose().mulPose(Axis.ZP.rotationDegrees(f.tilt * (1.0F - a)));
        g.pose().scale(scale, scale, 1.0F);
        int tw = font.width(f.text);
        int ix = f.icon != null ? -tw / 2 - 6 : -tw / 2;
        if (f.icon != null) {
          icon(g, f.icon, ix - 1, -5, 10);
        }

        outlined(
            g, font, f.text.getVisualOrderText(), f.icon != null ? ix + 11 : ix, -4.0F, f.color);
        g.pose().popPose();
      }
    }
  }

  private static int combo(Round r) {
    int streak = 0;

    for (Round.Line l : r.lines) {
      if (!l.partner) {
        if (l.grade == Round.Grade.NONE) {
          break;
        }

        streak = l.grade == Round.Grade.MISS ? 0 : streak + 1;
      }
    }

    return streak;
  }

  static Component gradeLabel(Round.Grade grade) {
    return switch (grade) {
      case PERFECT -> Component.translatableWithFallback("freestyle.grade.perfect", "COLD");
      case GOOD -> Component.translatableWithFallback("freestyle.grade.good", "ХОЛОДНО");
      case OK -> Component.translatableWithFallback("freestyle.grade.ok", "ПРОХЛАДНО");
      default -> Component.translatableWithFallback("freestyle.grade.miss", "МИМО");
    };
  }

  static int gradeColor(Round.Grade grade) {
    return switch (grade) {
      case PERFECT -> 12448767;
      case GOOD -> 7259903;
      case OK -> 10479816;
      default -> 16738876;
    };
  }

  private static void renderResult(GuiGraphics g, Font font, Session s, int sw, int sh, int top) {
    float age = resultAge(s);
    boolean cold = cold(s);
    boolean zero = absoluteZero(s);
    boolean draw = noContest(s);
    float chill = draw ? -1.0F : s.chill();
    boolean frozen = !draw && s.frozen();
    if (zero) {
      frost(g, sw, sh, zeroFrost(s, age));
      if (age >= 1.6F) {
        screenFreeze(g, s, sw, sh, age - 1.6F);
      }
    } else if (cold) {
      frost(g, sw, sh, frostAmount(age));
    } else if (chill >= 0.0F) {
      frost(g, sw, sh, frostAmount(age) * Mth.clamp(0.3F + 0.7F * chill, 0.3F, 1.0F));
    }

    if (age < 0.25F && !draw) {
      int alpha = (int) (Math.pow(1.0F - age / 0.25F, 2.0) * (s.won ? 192 : 160));
      g.fill(
          0,
          0,
          sw,
          sh,
          alpha << 24 | (s.won ? (cold ? 14546687 : 16777215) : (frozen ? 12578815 : 16719904)));
    }

    float out = 1.0F - fadeOut(s);
    g.pose().pushPose();
    g.pose().translate(0.0F, -out * (top + 70), 0.0F);
    boolean mat = BattleFx.mat();
    Component title;
    int color;
    if (draw) {
      title = Component.translatableWithFallback("freestyle.hud.draw", "НИЧЬЯ");
      color = 16777215;
    } else if (cold) {
      title = Component.literal("COLD");
      color = 12448767;
    } else if (s.won) {
      title =
          mat
              ? Component.translatableWithFallback("freestyle.hud.win_mat", "РАЗЪЕБАЛ!")
              : Component.translatableWithFallback("freestyle.hud.win_clean", "УНИЧТОЖИЛ!");
      color = 16766554;
    } else {
      title =
          mat
              ? Component.translatableWithFallback("freestyle.hud.lose_mat", "ТЕБЯ РАЗЪЕБАЛИ")
              : Component.translatableWithFallback("freestyle.hud.lose_clean", "ТЕБЯ УНИЧТОЖИЛИ");
      color = 16730698;
    }

    ResourceLocation side = draw ? null : (!cold && !frozen ? (s.won ? null : HOT) : COLD);
    float room = 2.0F * (Math.min(thermoLeft, sw) - 8 - sw / 2.0F) - (side != null ? 12 : 0);
    float base =
        Math.min(
            fit(font, title.getString(), sw - 120, cold ? 6.0F : 4.5F),
            room / (font.width(title) + (side != null ? 19.8F : 0.0F)));
    float pop =
        age < 0.25F
            ? 1.0F + 1.0F * (1.0F - age / 0.25F)
            : 1.0F + 0.03F * (float) Math.sin(age * 8.0F);
    float jx =
        !s.won && !draw
            ? (float) Math.sin(age * 60.0F) * 4.0F * Math.max(0.0F, 1.0F - age / 1.2F)
            : 0.0F;
    float y = top + 14;
    float scale = base * pop;
    text(g, font, title, sw / 2.0F + jx, y, scale, color, true);
    float tw = font.width(title) * scale;
    int iconSize = (int) (9.0F * scale * 1.1F);
    if (side != null) {
      icon(g, side, (int) (sw / 2.0F - tw / 2.0F - iconSize - 6.0F + jx), (int) y, iconSize);
      icon(g, side, (int) (sw / 2.0F + tw / 2.0F + 6.0F + jx), (int) y, iconSize);
    }

    float next = y + 9.0F * scale + 6.0F;
    if (cold) {
      int iw = (int) Math.min(sw - 40, tw + 20.0F);
      int ih = 12;
      if (have(ICICLES)) {
        RenderSystem.enableBlend();

        for (int x = 0; x < iw; x += 64) {
          int w = Math.min(64, iw - x);
          g.blit(ICICLES, sw / 2 - iw / 2 + x, (int) next - 6, w, ih, 0.0F, 0.0F, w, 16, 64, 16);
        }
      } else {
        for (int x = sw / 2 - iw / 2; x < sw / 2 + iw / 2; x += 6) {
          int len = 4 + (int) (8.0 * Math.abs(Math.sin(x * 0.9)));

          for (int j = 0; j < len; j++) {
            g.fill(x, (int) next - 6 + j, x + Math.max(1, 3 - j / 3), (int) next - 5 + j, -2230529);
          }
        }
      }

      next += 8.0F;
    }

    if (draw) {
      g.pose().popPose();
      resultVs(g, font, s, sw, sh, top);
    } else {
      int deg = zero ? zeroDegrees(s, age) : Round.degrees(s.finalAccuracy);
      Component temp =
          zero && age >= 1.6F
              ? Component.translatableWithFallback("freestyle.hud.zero", "АБСОЛЮТНЫЙ НОЛЬ −273°")
              : Component.literal((deg > 0 ? "+" : (deg < 0 ? "−" : "")) + Math.abs(deg) + "°");
      float ts = fit(font, temp.getString(), sw - 160, 2.4F);
      float tx = sw / 2.0F;
      if (zero && age < 1.6F) {
        float k = Mth.clamp((age - 0.5F) / 1.1F, 0.0F, 1.0F);
        tx += k * k * 3.0F * (float) Math.sin(age * 71.0F);
      } else if (zero) {
        float st = age - 1.6F;
        if (st < 0.2F) {
          ts *= 1.0F + 1.2F * (1.0F - st / 0.2F);
        }
      }

      text(g, font, temp, tx, next, ts, s.won ? 12448767 : 16747088, true);
      g.pose().popPose();
      resultVs(g, font, s, sw, sh, top);
    }
  }

  private static void resultVs(GuiGraphics g, Font font, Session s, int sw, int sh, int top) {
    MutableComponent vs =
        Component.literal(alias())
            .withStyle(st -> st.withColor(7268095))
            .append(Component.literal("  VS  ").withStyle(ChatFormatting.WHITE))
            .append(mobAlias(s).copy().withStyle(st -> st.withColor(16751164)));
    int bar = Math.round(sh * 0.06F);
    int y = sh - Math.max(top, 14) + (Math.max(bar, 14) - 14) / 2;
    badge(
        g,
        font,
        vs,
        sw / 2,
        y + Math.round((1.0F - fadeOut(s)) * 20.0F),
        1.0F,
        16777215,
        -233828328);
  }

  private static int zeroDegrees(Session s, float age) {
    int from = Round.degrees(s.finalAccuracy);
    float k = Mth.clamp((age - 0.5F) / 1.1F, 0.0F, 1.0F);
    return age >= 1.6F ? -273 : Math.round(Mth.lerp(k * k * k, from, -273.0F));
  }

  private static float zeroFrost(Session s, float age) {
    float end = resultSpan(s);
    if (age < 0.8F) {
      return (float) ease(age / 0.8F) * 0.8F;
    } else {
      return age < 1.6F ? 0.8F : Mth.clamp(end - 0.6F - age, 0.0F, 1.0F);
    }
  }

  private static void screenFreeze(GuiGraphics g, Session s, int sw, int sh, float t) {
    float end = resultSpan(s) - 1.6F;
    float fade = Mth.clamp(end - 0.6F - t, 0.0F, 1.0F);
    if (!(fade <= 0.0F)) {
      if (t < 0.3F) {
        int a = (int) (Math.pow(1.0F - t / 0.3F, 2.0) * 224.0);
        g.fill(0, 0, sw, sh, a << 24 | 16055551);
      }

      int tint = (int) (64.0F * fade);
      g.fillGradient(0, 0, sw, sh, tint << 24 | 12578815, tint / 2 << 24 | 10477567);
      float grow = (float) ease(Math.min(1.0F, t / 0.25F));
      Random r = new Random(s.plan.id() * 31L + 7L);
      int alpha = (int) (232.0F * fade);
      float ox = sw * 0.22F;
      float oy = sh * 0.78F;

      for (int i = 0; i < 9; i++) {
        double ang = -2.9845130209103035 + i * 0.4908738521234052 + (r.nextDouble() - 0.5) * 0.25;
        crack(
            g, r, ox, oy, ang, (0.35F + r.nextFloat() * 0.45F) * Math.max(sw, sh) * grow, alpha, 2);
      }
    }
  }

  private static void crack(
      GuiGraphics g, Random r, float x, float y, double ang, float len, int alpha, int depth) {
    float left = len;

    while (left > 0.0F) {
      float seg = Math.min(left, 10.0F + r.nextFloat() * 18.0F);
      ang += (r.nextDouble() - 0.5) * 0.7;
      float nx = x + (float) Math.cos(ang) * seg;
      float ny = y + (float) Math.sin(ang) * seg;
      line(g, x + 1.0F, y + 1.0F, nx + 1.0F, ny + 1.0F, alpha / 2 << 24 | 1722986);
      line(g, x, y, nx, ny, alpha << 24 | 16055551);
      if (depth > 0 && r.nextFloat() < 0.22F) {
        crack(
            g,
            r,
            nx,
            ny,
            ang + (r.nextBoolean() ? 0.7 : -0.7),
            left * 0.4F,
            alpha * 3 / 4,
            depth - 1);
      }

      x = nx;
      y = ny;
      left -= seg;
    }
  }

  private static void line(GuiGraphics g, float x0, float y0, float x1, float y1, int color) {
    int n = (int) Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));

    for (int i = 0; i <= n; i++) {
      float k = n == 0 ? 0.0F : (float) i / n;
      int x = Math.round(Mth.lerp(k, x0, x1));
      int y = Math.round(Mth.lerp(k, y0, y1));
      g.fill(x, y, x + 1, y + 1, color);
    }
  }

  private static void thermoCracks(
      GuiGraphics g,
      Session s,
      int x0,
      int y0,
      int x1,
      int y1,
      int tubeX0,
      int tubeX1,
      int tubeTop,
      float t) {
    int frostA = (int) (112.0F * Math.min(1.0F, t / 0.6F));
    g.fillGradient(x0, y0, x1, y1, frostA << 24 | 15137023, frostA / 3 << 24 | 15137023);
    Random r = new Random(s.plan.id() * 17L + 3L);
    float cx = (tubeX0 + tubeX1) / 2.0F;
    float grow = (float) ease(Math.min(1.0F, t / 0.2F));

    for (int i = 0; i < 6; i++) {
      double ang = r.nextDouble() * 3.141592653589793 * 2.0;
      float sy = tubeTop + r.nextFloat() * (y1 - tubeTop) * 0.6F;
      crack(g, r, cx, sy, ang, (14.0F + r.nextFloat() * 24.0F) * grow, 255, 1);
    }

    if (!(t > 1.2F)) {
      for (int i = 0; i < 14; i++) {
        float vx = (r.nextFloat() - 0.5F) * 160.0F;
        float vy = -40.0F - r.nextFloat() * 120.0F;
        float px = cx + vx * t;
        float py = tubeTop + vy * t + 260.0F * t * t;
        int sz = 1 + r.nextInt(3);
        int a = (int) (255.0F * (1.0F - t / 1.2F));
        g.fill(
            (int) px,
            (int) py,
            (int) px + sz,
            (int) py + sz,
            a << 24 | (i % 3 == 0 ? 16777215 : 12578815));
      }
    }
  }

  private static float frostAmount(float age) {
    if (age < 0.8F) {
      return (float) ease(age / 0.8F);
    } else {
      return age < 3.4F ? 1.0F : Math.max(0.0F, 1.0F - (age - 3.4F) / 1.1F);
    }
  }

  private static void frost(GuiGraphics g, int sw, int sh, float k) {
    if (!(k <= 0.01F)) {
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      g.setColor(1.0F, 1.0F, 1.0F, k * 0.85F * fade);
      g.blit(POWDER, 0, 0, -90, 0.0F, 0.0F, sw, sh, sw, sh);
      g.setColor(1.0F, 1.0F, 1.0F, fade);
      int c = (int) (sh * 0.42F);
      if (have(FROST)) {
        g.setColor(1.0F, 1.0F, 1.0F, k * fade);

        for (int i = 0; i < 4; i++) {
          boolean right = i % 2 == 1;
          boolean down = i >= 2;
          g.pose().pushPose();
          g.pose().translate(right ? sw : 0.0F, down ? sh : 0.0F, 0.0F);
          g.pose().scale(right ? -1.0F : 1.0F, down ? -1.0F : 1.0F, 1.0F);
          g.blit(FROST, 0, 0, c, c, 0.0F, 0.0F, 64, 64, 64, 64);
          g.pose().popPose();
        }

        g.setColor(1.0F, 1.0F, 1.0F, fade);
      } else {
        int a = (int) (k * 176.0F);
        int edge = a << 24 | 15137023;
        g.fillGradient(0, 0, sw, c / 2, edge, 15137023);
        g.fillGradient(0, sh - c / 2, sw, sh, 15137023, edge);
      }
    }
  }

  static String alias() {
    if (!ClientBattle.alias().isEmpty()) {
      return ClientBattle.alias();
    }

    Minecraft mc = Minecraft.getInstance();
    return mc.player == null ? "?" : mc.player.getName().getString();
  }

  private static void badge(
      GuiGraphics g, Font font, Component c, int cx, int y, float scale, int textColor, int bg) {
    int w = (int) (font.width(c) * scale) + 10;
    int h = (int) (9.0F * scale) + 5;
    g.fill(cx - w / 2 - 1, y - 1, cx + w / 2 + 1, y + h + 1, -16777216);
    g.fill(cx - w / 2, y, cx + w / 2, y + h, bg | 0xFF000000);
    g.pose().pushPose();
    g.pose().translate(cx, y + 3, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    g.drawString(font, c, -font.width(c) / 2, 0, textColor, false);
    g.pose().popPose();
  }

  private static void tab(
      GuiGraphics g, Font font, Component c, int x, int bottom, int textColor, int bg) {
    int w = font.width(c) + 8;
    g.fill(x, bottom - 13, x + w, bottom, -16777216);
    g.fill(x + 1, bottom - 12, x + w - 1, bottom, bg);
    g.drawString(font, c, x + 4, bottom - 10, textColor, false);
  }

  static void icon(GuiGraphics g, ResourceLocation rl, int x, int y, int size) {
    if (have(rl)) {
      RenderSystem.enableBlend();
      g.blit(rl, x, y, size, size, 0.0F, 0.0F, 32, 32, 32, 32);
    } else {
      boolean cold = rl == COLD;
      int c1 = cold ? -8398593 : -34262;
      int c2 = cold ? -1508609 : -11686;
      g.fill(x + size / 4, y, x + size - size / 4, y + size, c1);
      g.fill(x, y + size / 4, x + size, y + size - size / 4, c1);
      g.fill(x + size / 3, y + size / 3, x + size - size / 3, y + size - size / 3, c2);
    }
  }

  static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
    for (int dy = -r; dy <= r; dy++) {
      int half = (int) Math.round(Math.sqrt(r * r - dy * dy));
      g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
    }
  }

  static void outline(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
    g.fill(x0, y0, x1, y0 + 1, color);
    g.fill(x0, y1 - 1, x1, y1, color);
    g.fill(x0, y0, x0 + 1, y1, color);
    g.fill(x1 - 1, y0, x1, y1, color);
  }

  private static void outlined(
      GuiGraphics g, Font font, FormattedCharSequence seq, float x, float y, int color) {
    font.drawInBatch8xOutline(
        seq, x, y, color, 0, g.pose().last().pose(), g.bufferSource(), 15728880);
    g.flush();
  }

  private static Component upper(Component c) {
    return Component.literal(c.getString().toUpperCase(Locale.ROOT));
  }

  private static float fit(Font font, String text, int width, float max) {
    int w = font.width(text);
    return w == 0 ? max : Math.min(max, (width - 10.0F) / w);
  }

  private static int darker(int c) {
    int r = (c >> 16 & 0xFF) * 3 / 4;
    int gg = (c >> 8 & 0xFF) * 3 / 4;
    int b = (c & 0xFF) * 3 / 4;
    return r << 16 | gg << 8 | b;
  }

  static int lerpColor(int a, int b, float t) {
    int r = (int) Mth.lerp(t, a >> 16 & 0xFF, b >> 16 & 0xFF);
    int gg = (int) Mth.lerp(t, a >> 8 & 0xFF, b >> 8 & 0xFF);
    int bb = (int) Mth.lerp(t, a & 0xFF, b & 0xFF);
    return r << 16 | gg << 8 | bb;
  }

  private static double ease(double x) {
    return 1.0 - Math.pow(1.0 - x, 3.0);
  }

  static double smooth(double x) {
    return x * x * (3.0 - 2.0 * x);
  }

  static double back(double x) {
    double c = 1.7;
    return 1.0 + (c + 1.0) * Math.pow(x - 1.0, 3.0) + c * Math.pow(x - 1.0, 2.0);
  }

  private static void text(
      GuiGraphics g,
      Font font,
      Component c,
      float cx,
      float y,
      float scale,
      int color,
      boolean outline) {
    FormattedCharSequence seq = c.getVisualOrderText();
    int w = font.width(seq);
    g.pose().pushPose();
    g.pose().translate(cx, y, 0.0F);
    g.pose().scale(scale, scale, 1.0F);
    if (outline) {
      outlined(g, font, seq, -w / 2.0F, 0.0F, color);
    } else {
      g.drawString(font, seq, -w / 2, 0, color, false);
    }

    g.pose().popPose();
  }

  private record Fly(Component text, int color, ResourceLocation icon, long born, float tilt) {}

  private record Row(
      boolean mob, double start, String text, String word, int index, int color, String altWord) {
    String word(boolean alt) {
      return alt ? this.altWord : this.word;
    }
  }
}
