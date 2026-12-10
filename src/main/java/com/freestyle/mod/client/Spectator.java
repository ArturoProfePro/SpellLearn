package com.freestyle.mod.client;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.FreestyleSounds;
import com.freestyle.mod.audio.BeatPlayer;
import com.freestyle.mod.battle.BattlePlan;
import com.freestyle.mod.battle.BeatInfo;
import com.freestyle.mod.battle.Layer;
import com.freestyle.mod.battle.Round;
import com.freestyle.mod.net.Net;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

public final class Spectator {
  private static final long STALE_NANOS = 2500000000L;
  private static final long OVER_NANOS = 4000000000L;
  private static final double FULL = 4.0;
  private static final double SILENT = 12.0;
  private static final long IDLE_NANOS = 1500000000L;
  private static final double RAP_AHEAD = 0.25;
  private static final long FLY_NANOS = 900000000L;
  private static final double NEUTRAL = 0.3333333333333333;
  private static final double RING_DROP = 1.2;
  private static final int ROWS = 5;
  private static final int ROW_H = 18;
  private static final int GAP = 3;
  private static final int AREA = 186;
  private static final int WORD_W = 128;
  private static final int GRID_W = 317;
  private static final int THERMO_W = 36;
  private static final int LABEL_H = 22;
  static final int BODY_W = 359;
  static final int BODY_H = 124;
  private static final int GOLD = 16766554;
  private static final int MOB = 16751164;
  private static final int PARTNER = 9215231;
  private static final int ICE = 12448767;
  private static final int MOB_PLATE = 16757626;
  private static final int[] RHYME = new int[] {16744302, 7259903, 8183984, 16766042, 11898111};
  private static final int CELL = -14934486;
  private static final int CELL_ON = -13946810;
  private static final Map<Integer, Spectator.Watch> WATCHES = new HashMap<>();
  private static final RandomSource RANDOM = RandomSource.create();

  private Spectator() {}

  public static void watch(Net.Spectate m) {
    BattlePlan plan = m.plan();
    BeatInfo beat = BeatInfo.find(plan.beatId());
    if (beat == null) {
      FreestyleMod.LOGGER.info("Spectate skipped id={} no beat {}", plan.id(), plan.beatId());
    } else {
      Spectator.Watch old = WATCHES.remove(plan.id());
      if (old != null) {
        stopBeat(old, "replan");
        stopRoll(old);
      }

      Spectator.Watch w = new Spectator.Watch(plan, beat, m.reader());
      w.t0 = System.nanoTime() - (long) (m.seconds() * 1.0E9);
      w.until = System.nanoTime() + 2500000000L;
      build(w);
      w.pcm =
          old != null && old.beat == beat
              ? old.pcm
              : CompletableFuture.supplyAsync(
                  () -> {
                    try {
                      return BeatPlayer.decode(beat.resource());
                    } catch (Exception e) {
                      FreestyleMod.LOGGER.warn(
                          "Spectate beat {} not decoded: {}", beat.id(), e.toString());
                      return null;
                    }
                  });
      WATCHES.put(plan.id(), w);
      FreestyleMod.LOGGER.info(
          "Spectate start id={} beat={} from={}s pvp={} duo={} reader=\"{}\" rows={}",
          new Object[] {
            plan.id(),
            beat.id(),
            fmt(m.seconds()),
            plan.isPvp(),
            plan.isDuo(),
            m.reader(),
            w.rows.size()
          });
    }
  }

  private static void build(Spectator.Watch w) {
    BattlePlan plan = w.plan;
    int bpl = w.beat.beatsPerLine();

    for (int r = 0; r < plan.rounds(); r++) {
      List<String> verse = plan.verses().get(r);

      for (int i = 0; i < verse.size(); i++) {
        String line = verse.get(i);
        String alt = Layer.at(plan.alt().verses(), r, i, line);
        double start = plan.mobStart(r, bpl) + (double) i * bpl;
        if (plan.isPvp()) {
          w.rows.add(
              new Spectator.Row(
                  true, start, null, null, line, alt, RHYME[(i / 4 + 2) % RHYME.length], false));
        } else {
          w.rows.add(
              new Spectator.Row(
                  true,
                  start,
                  MobRap.of(line, bpl),
                  MobRap.of(alt, bpl).cells(),
                  BattleHud.lastWord(line),
                  BattleHud.lastWord(alt),
                  16757626,
                  false));
        }
      }

      List<String> words = plan.words().get(r);

      for (int i = 0; i < words.size(); i++) {
        w.rows.add(
            new Spectator.Row(
                false,
                plan.playerStart(r, bpl) + (double) i * bpl,
                null,
                null,
                words.get(i),
                Layer.at(plan.alt().words(), r, i, words.get(i)),
                RHYME[plan.rhymeBlock(r, i) % RHYME.length],
                plan.isDuo() && !BattlePlan.byFirst(i)));
      }
    }

    w.rows.sort(Comparator.comparingDouble(Spectator.Row::start));
  }

  static void plate(Net.BattlePlate m) {
    Spectator.Watch w = WATCHES.get(m.id());
    if (w != null && !w.over) {
      long now = System.nanoTime();
      w.at = new Vec3(m.x(), m.y(), m.z());
      if (m.over()) {
        w.over = true;
        w.until = now + 4000000000L;
        w.outcome = m.outcome();
        w.mine = m.mine();
        w.rival = m.rival();
        w.overAt = now;
        result(w, now);
      } else {
        w.until = now + 2500000000L;
        if (!(m.seconds() < 0.0F)) {
          long est = now - (long) (m.seconds() * 1.0E9);
          if (Math.abs(est - w.t0) > 150000000L) {
            w.t0 = est;
          } else {
            w.t0 = w.t0 + (est - w.t0) / 5L;
          }

          BeatPlayer p = w.player;
          if (p != null && !w.driftLogged) {
            double drift = p.time() - w.server();
            if (Math.abs(drift) > 0.3) {
              w.driftLogged = true;
              FreestyleMod.LOGGER.info(
                  "Spectate drift id={} beat-server={}s", w.plan.id(), fmt(drift));
            }
          }
        }
      }
    }
  }

  private static void result(Spectator.Watch w, long now) {
    stopRoll(w);
    int o = w.outcome;
    if (o == 1 || o == 2 || o == 3) {
      if (w.plan.ai()) {
        cue(w, now, (SoundEvent) FreestyleSounds.JUDGE_BOOM.get(), 1.0F);
      }

      long at = now + 900000000L;
      boolean pvp = w.plan.isPvp();
      float win = o == 1 ? w.mine : w.rival;
      String what;
      if (o == 3) {
        what = "nocontest";
        cue(w, at, (SoundEvent) SoundEvents.NOTE_BLOCK_BASS.value(), 0.7F);
      } else if ((o == 1 || pvp) && win >= 0.8998999761581421) {
        boolean zero = win >= 0.9799000190734863;
        what = zero ? "zero" : "cold";
        cue(w, at, SoundEvents.PLAYER_HURT_FREEZE, 1.0F);
        cue(w, at, SoundEvents.POWDER_SNOW_BREAK, 0.8F);
        long shatter = at + 350000000L;
        if (zero) {
          cue(w, shatter, SoundEvents.GLASS_BREAK, 0.55F);
          cue(w, shatter, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.7F);
        }

        cue(w, shatter, SoundEvents.GLASS_BREAK, 0.8F);
        cue(w, shatter, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F);
        if (zero) {
          long crack = at + 1600000023L;
          cue(w, crack, SoundEvents.GLASS_BREAK, 0.5F);
          cue(w, crack, SoundEvents.PLAYER_HURT_FREEZE, 0.6F);
          cue(w, crack, SoundEvents.AMETHYST_BLOCK_BREAK, 0.5F);
          cue(w, crack, SoundEvents.POWDER_SNOW_BREAK, 0.5F);
        }
      } else if (o != 1 && !pvp) {
        if (w.plan.ai() && Round.chill(w.rival) >= 0.0F) {
          what = "frozen";
          cue(w, at, SoundEvents.PLAYER_HURT_FREEZE, 0.9F);
          cue(w, at, SoundEvents.POWDER_SNOW_BREAK, 0.7F);
          cue(w, at, SoundEvents.VILLAGER_NO, 0.8F);
        } else {
          what = "lose";
          cue(w, at, SoundEvents.VILLAGER_NO, 0.8F);
          cue(w, at, SoundEvents.ANVIL_LAND, 0.7F);
          cue(w, at, SoundEvents.FIRE_EXTINGUISH, 1.0F);
        }
      } else {
        what = "win";
        cue(w, at, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0F);
        cue(w, at, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F);
        cue(w, at, SoundEvents.TOTEM_USE, 1.3F);
      }

      FreestyleMod.LOGGER.info(
          "Spectate result id={} outcome={} mine={} rival={} sound={}{}",
          new Object[] {
            w.plan.id(),
            o,
            String.format(Locale.ROOT, "%.2f", w.mine),
            String.format(Locale.ROOT, "%.2f", w.rival),
            what,
            w.plan.ai() ? "+boom" : ""
          });
    }
  }

  private static void cue(Spectator.Watch w, long at, SoundEvent sound, float pitch) {
    w.cues.add(new Spectator.Cue(at, sound, pitch));
  }

  static void clear() {
    for (Spectator.Watch w : WATCHES.values()) {
      stopBeat(w, "clear");
      stopRoll(w);
    }

    WATCHES.clear();
  }

  private static boolean busy() {
    return Session.current() != null;
  }

  static boolean hasBody(int id) {
    return !busy() && WATCHES.containsKey(id);
  }

  static void tick() {
    if (!WATCHES.isEmpty()) {
      Minecraft mc = Minecraft.getInstance();
      long now = System.nanoTime();
      Iterator<Spectator.Watch> it = WATCHES.values().iterator();
      Spectator.Watch nearest = null;
      double best = 1.7976931348623157E308;

      while (it.hasNext()) {
        Spectator.Watch w = it.next();
        if (now <= w.until && mc.level != null) {
          double d = distance(mc, w);
          if (d < best) {
            best = d;
            nearest = w;
          }
        } else {
          stopBeat(w, w.over ? "over" : "stale");
          stopRoll(w);
          FreestyleMod.LOGGER.info(
              "Spectate stop id={} reason={}", w.plan.id(), w.over ? "over" : "stale");
          it.remove();
        }
      }

      for (Spectator.Watch w : WATCHES.values()) {
        double d = w == nearest ? best : 1.7976931348623157E308;
        double near = d >= 12.0 ? 0.0 : (d <= 4.0 ? 1.0 : smooth((12.0 - d) / 8.0));
        if (busy()) {
          near = 0.0;
        }

        w.near = (float) near;
        double q = Math.round(near * 4.0) / 4.0;
        if (q != w.loggedGain && w.at != null) {
          w.loggedGain = q;
          FreestyleMod.LOGGER.info(
              "Spectate volume id={} dist={} gain={}",
              new Object[] {
                w.plan.id(),
                fmt1(d == 1.7976931348623157E308 ? -1.0 : d),
                String.format(Locale.ROOT, "%.2f", q)
              });
        }

        double settings =
            mc.options.getSoundSourceVolume(SoundSource.MASTER)
                * mc.options.getSoundSourceVolume(SoundSource.RECORDS);
        w.target = settings * near * phaseGain(w);
        audio(w, near > 0.0 && phaseGain(w) > 0.0, now);
        turn(w);
        if (w.judging() && w.roll == null && near > 0.0) {
          w.roll = new Spectator.Roll(w);
          mc.getSoundManager().play(w.roll);
          FreestyleMod.LOGGER.info("Spectate roll start id={}", w.plan.id());
        }

        Iterator<Spectator.Cue> ci = w.cues.iterator();

        while (ci.hasNext()) {
          Spectator.Cue c = ci.next();
          if (c.at <= now) {
            ci.remove();
            if (near > 0.0) {
              mc.getSoundManager()
                  .play(
                      new SimpleSoundInstance(
                          c.sound.getLocation(),
                          SoundSource.MASTER,
                          (float) near,
                          c.pitch,
                          RandomSource.create(),
                          false,
                          0,
                          Attenuation.NONE,
                          0.0,
                          0.0,
                          0.0,
                          true));
            }
          }
        }
      }
    }
  }

  private static void turn(Spectator.Watch w) {
    int bpl = w.beat.beatsPerLine();
    double pos = w.beatPos();
    int cur = current(w, pos);
    String who = cur >= 0 && !(pos >= w.plan.endBeat(bpl)) ? reader(w, w.rows.get(cur)) : "";
    if (!who.equals(w.turn)) {
      w.turn = who;
      if (!who.isEmpty()) {
        FreestyleMod.LOGGER.info("Spectate turn id={} reader=\"{}\"", w.plan.id(), who);
      }
    }
  }

  private static double phaseGain(Spectator.Watch w) {
    if (w.over) {
      return 0.0;
    } else {
      return w.plan.ai() && w.beatPos() >= w.plan.endBeat(w.beat.beatsPerLine()) ? 0.0 : 1.0;
    }
  }

  private static void audio(Spectator.Watch w, boolean wanted, long now) {
    if (w.player == null) {
      if (wanted && w.pcm != null && w.pcm.isDone()) {
        BeatPlayer.Pcm pcm = w.pcm.getNow(null);
        if (pcm != null) {
          BeatInfo beat = w.beat;
          int countIn = w.plan.countIn(beat.beatsPerLine());
          double from = w.server();
          BeatPlayer p = BeatPlayer.of(pcm, w::volume);
          p.align(beat.trackShift(countIn), beat.beatTime(countIn));
          p.loopSections(
              beat.lineStart(countIn),
              4.0 * beat.barLength(),
              beat.barLength(),
              beat.bars() > 0
                  ? beat.firstBeat() + beat.bars() * beat.barLength()
                  : 1.7976931348623157E308);
          p.startAt(from);
          w.gain = 0.0;

          try {
            p.start();
          } catch (Exception e) {
            FreestyleMod.LOGGER.warn("Spectate beat failed id={}: {}", w.plan.id(), e.toString());
            w.pcm = null;
            return;
          }

          w.player = p;
          w.quietSince = 0L;
          w.rapSched = 0;
          w.rapNext = 0;
          FreestyleMod.LOGGER.info(
              "Spectate beat on id={} beat={} from={}s",
              new Object[] {w.plan.id(), beat.id(), fmt(from)});
        }
      }
    } else if (!wanted && !(w.gain > 0.002)) {
      if (w.quietSince == 0L) {
        w.quietSince = now;
      } else if (now - w.quietSince > 1500000000L) {
        stopBeat(w, "quiet");
      }
    } else {
      w.quietSince = 0L;
    }
  }

  private static void stopBeat(Spectator.Watch w, String why) {
    BeatPlayer p = w.player;
    if (p != null) {
      double drift = p.time() - w.server();
      w.player = null;
      p.stop();
      FreestyleMod.LOGGER.info(
          "Spectate beat off id={} reason={} drift={}s",
          new Object[] {w.plan.id(), why, fmt(drift)});
    }
  }

  private static void stopRoll(Spectator.Watch w) {
    if (w.roll != null) {
      Minecraft.getInstance().getSoundManager().stop(w.roll);
      w.roll = null;
      FreestyleMod.LOGGER.info("Spectate roll stop id={}", w.plan.id());
    }
  }

  private static double smooth(double x) {
    x = Mth.clamp(x, 0.0, 1.0);
    return x * x * (3.0 - 2.0 * x);
  }

  private static double distance(Minecraft mc, Spectator.Watch w) {
    if (mc.player != null && w.at != null) {
      Vec3 ring = w.at.subtract(0.0, 1.2, 0.0);
      return mc.player.getEyePosition().distanceTo(ring);
    } else {
      return 1.7976931348623157E308;
    }
  }

  static void frame() {
    if (!WATCHES.isEmpty() && !busy()) {
      for (Spectator.Watch w : WATCHES.values()) {
        if (w.player != null && !w.plan.isPvp() && !w.over) {
          rap(w);
        }
      }
    }
  }

  private static void rap(Spectator.Watch w) {
    double pos = w.beatPos();
    double ahead = pos + 0.25 / w.beat.beatLength();
    List<Spectator.Row> rows = w.rows;

    while (w.rapSched < rows.size()) {
      Spectator.Row r = rows.get(w.rapSched);
      float[] at = r.rap == null ? new float[0] : r.rap.at();
      if (w.rapNext >= at.length) {
        if (r.rap != null && w.rapCount > 0) {
          FreestyleMod.LOGGER.info(
              "Spectate rap id={} beat={} syllables={}",
              new Object[] {w.plan.id(), fmt1(r.start), w.rapCount});
        }

        w.rapSched++;
        w.rapNext = 0;
        w.rapCount = 0;
      } else {
        double b = r.start + at[w.rapNext];
        if (b > ahead) {
          break;
        }

        if (pos - b < 0.25 && syllable(w, r, w.rapNext)) {
          w.rapCount++;
        }

        w.rapNext++;
      }
    }
  }

  private static boolean syllable(Spectator.Watch w, Spectator.Row r, int i) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.level != null && mc.player != null) {
      if (mc.level.getEntity(w.plan.mobEntity()) instanceof Mob mob && !mob.isSilent()) {
        MobRap.Clip clip = MobRap.clip(MobRap.sound(mob), RANDOM);
        if (clip == null) {
          clip = MobRap.clip((SoundEvent) SoundEvents.NOTE_BLOCK_BIT.value(), RANDOM);
        }

        if (clip == null) {
          return false;
        }

        float[] at = r.rap.at();
        int bpl = w.beat.beatsPerLine();
        double next = i + 1 < at.length ? at[i + 1] : Math.max(bpl, at[i] + 0.5);
        double d = mc.player.getEyePosition().distanceTo(mob.getEyePosition());
        float near = (float) (d >= 12.0 ? 0.0 : (d <= 4.0 ? 1.0 : smooth((12.0 - d) / 8.0)));
        if (near <= 0.0F) {
          return false;
        }

        float gain = Math.min(1.0F, r.rap.volume()[i] * clip.volume()) * near;
        float settings =
            mc.options.getSoundSourceVolume(SoundSource.MASTER)
                * mc.options.getSoundSourceVolume(mob.getSoundSource());
        float pitch = Mth.clamp(r.rap.pitch()[i] * clip.pitch(), 0.5F, 2.0F);
        w.player.schedule(
            clip.pcm(),
            clip.rate(),
            w.beat.beatTime(r.start + at[i]),
            (next - at[i]) * w.beat.beatLength(),
            gain,
            pitch,
            settings);
        return true;
      } else {
        return false;
      }
    } else {
      return false;
    }
  }

  private static int current(Spectator.Watch w, double pos) {
    int cur = -1;

    for (int i = 0; i < w.rows.size(); i++) {
      if (w.rows.get(i).start <= pos) {
        cur = i;
      }
    }

    return cur;
  }

  static void body(GuiGraphics g, Font font, int id, int x0, int y0, float sx, float sy, float k) {
    Spectator.Watch w = WATCHES.get(id);
    if (w != null && !w.rows.isEmpty()) {
      int bpl = w.beat.beatsPerLine();
      double pos = w.beatPos();
      int top = y0 + 22;
      int step = 21;
      boolean done = w.over || pos >= w.plan.endBeat(bpl);
      int cur = Math.max(0, current(w, pos));
      boolean started = !done && pos >= w.rows.get(0).start;
      double local = started ? pos - w.rows.get(cur).start : -1.0;
      boolean joined =
          cur + 1 < w.rows.size()
              && w.rows.get(cur + 1).start <= w.rows.get(cur).start + bpl + 0.001;
      double scroll = cur + (started && joined ? smooth((local - (bpl - 0.5)) / 0.5) : 0.0);
      g.fill(x0 - 2, top - 2, x0 + 317 + 2, top + 5 * step - 3 + 2, -16777216);
      g.enableScissor(
          Math.round(sx + (x0 - 4) * k),
          Math.round(sy + (top - 12) * k),
          Math.round(sx + (x0 + 317 + 4) * k),
          Math.round(sy + (top + 5 * step - 3) * k));
      if (done) {
        for (int j = 0; j < 5; j++) {
          ghost(g, x0, top + j * step, bpl, j);
        }
      } else {
        int first = (int) Math.floor(scroll);

        for (int i = first; i <= first + 5; i++) {
          int y = top + (int) Math.round((i - scroll) * step);
          if (i >= w.rows.size()) {
            ghost(g, x0, y, bpl, i - w.rows.size());
          } else {
            row(
                g,
                font,
                w,
                w.rows.get(i),
                i,
                started && i == cur && local < bpl,
                i < cur,
                local,
                x0,
                y,
                bpl);
          }
        }

        if (started && local >= 0.0 && local < bpl) {
          int curY = top + (int) Math.round((cur - scroll) * step);
          int nextY = cur + 1 < w.rows.size() && joined ? curY + step : -2147483648;
          ball(g, x0, curY, nextY, local, bpl);
        }
      }

      g.disableScissor();
      if (!done) {
        Spectator.Row head = w.rows.get(started ? cur : 0);
        int edge = head.mob ? 16751164 : (head.partner ? 9215231 : 16766554);
        Component who =
            Component.translatableWithFallback(
                "freestyle.spectate.reads", "читает %s", new Object[] {reader(w, head)});
        int tw = font.width(who) + 8;
        g.fill(x0 - 2, y0 + 1, x0 - 2 + tw, y0 + 13, 0xFF000000 | edge);
        g.drawString(font, who, x0 + 2, y0 + 3, 1381660, false);
      }

      thermo(g, font, w, x0 + 317 + 6, y0 + 1, top + 5 * step - 3);
    }
  }

  private static void row(
      GuiGraphics g,
      Font font,
      Spectator.Watch w,
      Spectator.Row r,
      int idx,
      boolean active,
      boolean past,
      double local,
      int x0,
      int y,
      int bpl) {
    boolean alt = w.plan.showAlt();
    int cw = (186 - (bpl - 2) * 3) / Math.max(1, bpl - 1);
    String[] cells =
        r.rap == null ? null : (alt && r.altCells != null ? r.altCells : r.rap.cells());
    boolean named = !active && cells == null && (w.plan.isDuo() || w.plan.isPvp());

    for (int c = 0; c < bpl - 1; c++) {
      int cx = x0 + c * (cw + 3);
      boolean now = active && local >= c && local < c + 1;
      int on = r.mob ? -11915694 : (r.partner ? -14797488 : -13946810);
      g.fill(
          cx,
          y,
          cx + cw,
          y + 18,
          now
              ? on
              : (active ? (r.mob ? -13425606 : (r.partner ? -14797488 : -13946810)) : -14934486));
      if (now) {
        g.fill(
            cx,
            y + 18 - 2,
            cx + cw,
            y + 18,
            0xFF000000 | (r.mob ? 16751164 : (r.partner ? 9215231 : 16766554)));
      }

      if (named && c == 0) {
        int color = r.mob ? 13146232 : (r.partner ? 9414856 : 13152888);
        ShowHud.cellText(g, font, reader(w, r), cx, y, cw, color, 1.0F);
      } else {
        String t = cells != null && c < cells.length ? cells[c] : "";
        if (t.isEmpty()) {
          if (cells == null) {
            int d = now ? 3 : 2;
            g.fill(
                cx + cw / 2 - d,
                y + 9 - d,
                cx + cw / 2 + d,
                y + 9 + d,
                now
                    ? 0xFF000000 | (r.mob ? 16751164 : (r.partner ? 9215231 : 16766554))
                    : -9801848);
          }
        } else {
          boolean read = past || active && local >= c + 1;
          float pop = now ? 1.0F + 0.15F * (float) Math.pow(1.0 - (local - c), 3.0) : 1.0F;
          ShowHud.cellText(
              g,
              font,
              t,
              cx,
              y,
              cw,
              now ? 16766554 : (read ? 8291224 : (active ? 16777215 : 14212328)),
              pop);
        }
      }
    }

    boolean landed = active && local >= bpl - 1;
    float pop =
        landed ? 1.0F + 0.25F * (float) Math.max(0.0, 1.0 - (local - (bpl - 1)) * 2.5) : 1.0F;
    ShowHud.plate(g, font, alt ? r.altWord : r.word, x0 + 186 + 3, y, r.color, pop, 0.0F, 0);
    if (active) {
      ShowHud.outline(
          g,
          x0 - 1,
          y - 1,
          x0 + 317 + 1,
          y + 18 + 1,
          0xFF000000 | (r.mob ? 16751164 : (r.partner ? 9215231 : 16777215)));
    }
  }

  private static void ghost(GuiGraphics g, int x0, int y, int bpl, int k) {
    int a = (int) (192.0 * Math.max(0.0, 1.0 - 0.3 * (k + 1)));
    if (a > 0) {
      int cw = (186 - (bpl - 2) * 3) / Math.max(1, bpl - 1);

      for (int c = 0; c < bpl - 1; c++) {
        int cx = x0 + c * (cw + 3);
        g.fill(cx, y, cx + cw, y + 18, a << 24 | 1842730);
      }

      g.fill(x0 + 186 + 3, y, x0 + 317, y + 18, a << 24 | 1842730);
    }
  }

  private static void ball(GuiGraphics g, int x0, int y, int nextY, double local, int bpl) {
    int cw = (186 - (bpl - 2) * 3) / Math.max(1, bpl - 1);
    int i = (int) Math.floor(Mth.clamp(local, 0.0, bpl - 0.001));
    double f = local - i;
    float word = x0 + 186 + 3 + 64.0F;
    float rest = y - 4;
    float bx;
    float by;
    if (i >= bpl - 1) {
      if (nextY == -2147483648) {
        bx = word;
        by = rest - (float) Math.sin(Math.min(1.0, f * 2.0) * 3.141592653589793) * 4.0F;
      } else {
        float tx = x0 + cw / 2.0F;
        bx = (float) Mth.lerp(smooth(f), word, tx);
        by = (float) Mth.lerp(f, rest, nextY - 4) - (float) Math.sin(f * 3.141592653589793) * 14.0F;
      }
    } else {
      float from = x0 + i * (cw + 3) + cw / 2.0F;
      float to = i + 1 >= bpl - 1 ? word : x0 + (i + 1) * (cw + 3) + cw / 2.0F;
      bx = (float) Mth.lerp(f, from, to);
      by = rest - (float) Math.sin(f * 3.141592653589793) * 9.0F;
    }

    int x = Math.round(bx);
    int yy = Math.round(by);
    g.fill(x - 4, yy - 4, x + 4, yy + 4, -16777216);
    g.fill(x - 3, yy - 3, x + 3, yy + 3, -26052);
    g.fill(x - 2, yy - 2, x, yy, -8016);
  }

  private static void thermo(
      GuiGraphics g, Font font, Spectator.Watch w, int x0, int y0, int bottom) {
    long now = System.nanoTime();
    double dt = w.lastFrame == 0L ? 0.0 : Math.min(0.1, (now - w.lastFrame) / 1.0E9);
    w.lastFrame = now;
    boolean verdict = w.outcome == 1 || w.outcome == 2;
    if (w.judging()) {
      if (w.judgeSince == 0L) {
        w.judgeSince = now;
      }

      float t = (float) (now - w.judgeSince) / 1.0E9F;
      if (now >= w.twitchNext) {
        double amp = 0.1 + 0.22 * Math.min(1.0F, t / 8.0F);
        w.twitchTo =
            Mth.clamp(0.3333333333333333 + (RANDOM.nextDouble() * 2.0 - 1.0) * amp, 0.02, 0.98);
        w.twitchNext =
            now
                + (long)
                    ((0.09 + RANDOM.nextDouble() * (0.4 - 0.25 * Math.min(1.0F, t / 8.0F)))
                        * 1.0E9);
      }

      w.shown = w.shown + (w.twitchTo - w.shown) * Math.min(1.0, dt * 16.0);
    } else if (verdict) {
      if (Double.isNaN(w.flyFrom)) {
        w.flyFrom = w.shown;
      }

      double k = Mth.clamp((now - w.overAt) / 9.0E8, 0.0, 1.0);
      w.shown = w.flyFrom + (w.mine - w.flyFrom) * ShowHud.back(k);
    } else {
      w.shown = w.shown + (0.3333333333333333 - w.shown) * Math.min(1.0, dt * 3.0);
    }

    int x1 = x0 + 36;
    g.fill(x0 - 1, y0 - 1, x1 + 1, bottom + 1, -12828584);
    g.fill(x0, y0, x1, bottom, -233828328);
    ShowHud.icon(g, ShowHud.COLD, x0 + 18 - 6, y0 + 2, 12);
    int cx = x0 + 12;
    int tubeTop = y0 + 18;
    int tubeBottom = bottom - 30;
    int bulbY = tubeBottom + 6;
    double a = Mth.clamp(w.shown, 0.0, 1.0);
    int mercury = ShowHud.lerpColor(16726831, 5224703, (float) a);
    int level = tubeBottom - (int) Math.round(a * (tubeBottom - tubeTop));
    g.fill(cx - 4, tubeTop - 2, cx + 4, tubeBottom + 2, -1512204);
    ShowHud.disc(g, cx, bulbY, 7, -1512204);
    g.fill(cx - 2, tubeTop, cx + 2, tubeBottom + 2, -14539473);
    g.fill(cx - 2, Math.max(level, tubeTop), cx + 2, tubeBottom + 2, 0xFF000000 | mercury);
    ShowHud.disc(g, cx, bulbY, 5, 0xFF000000 | mercury);

    for (int d = 30; d >= -60; d -= 30) {
      int ty = tubeBottom - (int) Math.round((30 - d) / 90.0 * (tubeBottom - tubeTop));
      g.fill(cx + 5, ty, cx + 8, ty + 1, -4669744);
      String lbl = d > 0 ? "+" + d : Integer.toString(d);
      g.pose().pushPose();
      g.pose().translate(cx + 9, ty - 2, 0.0F);
      g.pose().scale(0.6F, 0.6F, 1.0F);
      g.drawString(font, lbl, 0, 0, d <= -30 ? 12448767 : (d > 0 ? 16752768 : 16777215), false);
      g.pose().popPose();
    }

    boolean rivalKnown = !w.plan.ai() && !w.plan.isPvp() || verdict && now - w.overAt >= 900000000L;
    if (rivalKnown) {
      float r = verdict ? w.rival : w.plan.threshold();
      int ry = tubeBottom - Math.round(Mth.clamp(r, 0.0F, 1.0F) * (tubeBottom - tubeTop));
      g.fill(cx - 6, ry - 1, cx + 6, ry + 1, -26052);
    }

    int deg = Round.degrees(a);
    String t = ShowHud.deg(deg);
    float ts = Math.min(1.2F, 32.0F / Math.max(1, font.width(t)));
    g.pose().pushPose();
    g.pose().translate(x0 + 18.0F, bottom - 11, 0.0F);
    g.pose().scale(ts, ts, 1.0F);
    g.drawString(font, t, -font.width(t) / 2, 0, ShowHud.degColor(deg), false);
    g.pose().popPose();
  }

  private static String reader(Spectator.Watch w, Spectator.Row r) {
    if (r.mob) {
      String alias = w.plan.shownAlias();
      return alias.isEmpty() ? w.plan.mobName().getString() : alias;
    } else {
      return r.partner ? w.plan.duo().partner() : w.reader;
    }
  }

  private static String fmt(double v) {
    return String.format(Locale.ROOT, "%.3f", v);
  }

  private static String fmt1(double v) {
    return String.format(Locale.ROOT, "%.1f", v);
  }

  private record Cue(long at, SoundEvent sound, float pitch) {}

  private static final class Roll extends AbstractTickableSoundInstance {
    private final Spectator.Watch w;
    private final long born = System.nanoTime();

    Roll(Spectator.Watch w) {
      super(
          (SoundEvent) FreestyleSounds.DRUMROLL.get(), SoundSource.RECORDS, RandomSource.create());
      this.w = w;
      this.looping = true;
      this.delay = 0;
      this.relative = true;
      this.attenuation = Attenuation.NONE;
      this.volume = 0.35F * w.near;
    }

    public void tick() {
      if (this.w.judging() && Spectator.WATCHES.get(this.w.plan.id()) == this.w) {
        float t = (float) (System.nanoTime() - this.born) / 1.0E9F;
        this.volume =
            Math.max(0.001F, (0.35F + 0.65F * (1.0F - (float) Math.exp(-t / 6.0F))) * this.w.near);
        this.pitch = 1.0F + 0.12F * (1.0F - (float) Math.exp(-t / 10.0F));
      } else {
        this.volume -= 0.25F;
        if (this.volume <= 0.02F) {
          this.stop();
        }
      }
    }
  }

  private record Row(
      boolean mob,
      double start,
      MobRap.Pattern rap,
      String[] altCells,
      String word,
      String altWord,
      int color,
      boolean partner) {}

  private static final class Watch {
    final BattlePlan plan;
    final BeatInfo beat;
    final String reader;
    final List<Spectator.Row> rows = new ArrayList<>();
    long t0;
    boolean driftLogged;
    Vec3 at;
    long until;
    boolean over;
    CompletableFuture<BeatPlayer.Pcm> pcm;
    BeatPlayer player;
    volatile double target;
    volatile double gain;
    long quietSince;
    double loggedGain = -1.0;
    int rapSched;
    int rapNext;
    int rapCount;
    String turn = "";
    float near;
    int outcome = -1;
    float mine;
    float rival;
    long overAt;
    final List<Spectator.Cue> cues = new ArrayList<>();
    Spectator.Roll roll;
    double shown = 0.3333333333333333;
    long lastFrame;
    double twitchTo = 0.3333333333333333;
    long twitchNext;
    long judgeSince;
    double flyFrom = 0.0 / 0.0;

    Watch(BattlePlan plan, BeatInfo beat, String reader) {
      this.plan = plan;
      this.beat = beat;
      this.reader = reader;
    }

    double seconds() {
      BeatPlayer p = this.player;
      if (p != null) {
        double t = p.time();
        if (t >= 0.0) {
          return t;
        }
      }

      return this.server();
    }

    double server() {
      return (System.nanoTime() - this.t0) / 1.0E9;
    }

    double beatPos() {
      return this.beat.beatAt(this.seconds());
    }

    boolean judging() {
      return !this.over
          && this.plan.ai()
          && this.beatPos() >= this.plan.endBeat(this.beat.beatsPerLine());
    }

    double volume() {
      this.gain = this.gain + (this.target - this.gain) * 0.06;
      return this.gain;
    }
  }
}
