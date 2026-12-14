package com.freestyle.mod.server;

import com.freestyle.mod.Config;
import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.BattlePlan;
import com.freestyle.mod.battle.BeatInfo;
import com.freestyle.mod.battle.PvpResult;
import com.freestyle.mod.battle.RhymeBank;
import com.freestyle.mod.battle.Tier;
import com.freestyle.mod.net.Net;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class PvpManager {
  private static final double MAX_DISTANCE = 16.0;
  private static final int CHALLENGE_TICKS = 200;
  private static final int LINES = 8;
  private static final int TIER = 3;
  private static final int REPORT_SLACK = 3600;
  private static final int NOTICE_GOLD = 16766554;
  private static final int NOTICE_GRAY = 13159642;
  public static float botAccuracy = 0.4F;
  public static float botAccuracyA = -1.0F;
  private static final Map<UUID, PvpManager.Challenge> CHALLENGES = new HashMap<>();
  private static final Map<UUID, PvpManager.Duel> BY_PLAYER = new HashMap<>();
  private static final Random RANDOM = new Random();

  private PvpManager() {}

  public static boolean busy(UUID player) {
    return BY_PLAYER.containsKey(player);
  }

  private static String name(ServerPlayer p) {
    return p.getName().getString();
  }

  @SubscribeEvent
  public static void onAttack(AttackEntityEvent e) {
    if (e.getTarget() instanceof Player) {
      e.setCanceled(true);
      if (e.getEntity() instanceof ServerPlayer p && e.getTarget() instanceof ServerPlayer target) {
        hit(p, target);
      }
    }
  }

  public static void hit(ServerPlayer p, ServerPlayer target) {
    if (p.isAlive()
        && target.isAlive()
        && !BattleManager.busy(p.getUUID())
        && !BattleManager.busy(target.getUUID())) {
      if (!WorldSetup.done(p)) {
        WorldSetup.ask(p);
      } else {
        long wait = BattleManager.readyIn(p);
        if (wait > 0L) {
          Net.toPlayer(
              p,
              new Net.Notice(
                  Component.translatableWithFallback(
                      "freestyle.battle.cooldown",
                      "Отдышись: ещё %s с",
                      new Object[] {(wait + 19L) / 20L}),
                  13159642));
        } else if (!(p.distanceTo(target) > 16.0)) {
          long tick = p.server.getTickCount();
          PvpManager.Challenge back = CHALLENGES.get(target.getUUID());
          if (back != null && back.to.equals(p.getUUID()) && back.until >= tick) {
            CHALLENGES.remove(target.getUUID());
            if (WorldSetup.done(target)) {
              FreestyleMod.LOGGER.info("PvP accept from={} to={}", name(p), name(target));
              start(target, p);
            }
          } else {
            PvpManager.Challenge mine = CHALLENGES.get(p.getUUID());
            if (mine == null || !mine.to.equals(target.getUUID()) || mine.until < tick) {
              CHALLENGES.put(p.getUUID(), new PvpManager.Challenge(target.getUUID(), tick + 200L));
              FreestyleMod.LOGGER.info("PvP challenge from={} to={}", name(p), name(target));
              Net.toPlayer(
                  target,
                  new Net.Notice(
                      Component.translatableWithFallback(
                          "freestyle.pvp.challenged",
                          "%s вызывает тебя на баттл",
                          new Object[] {BattleManager.playerTitle(p)}),
                      16766554,
                      10));
              Net.toPlayer(
                  p,
                  new Net.Notice(
                      Component.translatableWithFallback(
                          "freestyle.pvp.sent",
                          "Вызов отправлен: %s. Ждём ответного удара 10 с",
                          new Object[] {BattleManager.playerTitle(target)}),
                      13159642,
                      10));
            }
          }
        }
      }
    }
  }

  public static void start(ServerPlayer a, ServerPlayer b) {
    int id = BattleManager.newId();
    Tier tier = Tier.of(3);
    BeatInfo beat = BattleManager.beat(3);
    String langA = BattleManager.lang(a);
    String langB = BattleManager.lang(b);
    boolean easy = WorldSetup.easy(a.server);
    List<String> recentA = BattleManager.recentRhymes(a);
    List<String> wordsA =
        RhymeBank.forRounds(langA, 3, 0, 1, 8, (Boolean) Config.MAT.get(), easy, RANDOM, recentA)
            .get(0);
    BattleManager.saveRecentRhymes(a, recentA);
    List<String> recentB = BattleManager.recentRhymes(b);
    int groupsA = 2;

    for (String k : recentA.subList(Math.max(0, recentA.size() - groupsA), recentA.size())) {
      recentB.remove(k);
      recentB.add(k);
    }

    List<String> wordsB =
        RhymeBank.forRounds(langB, 3, 0, 1, 8, (Boolean) Config.MAT.get(), easy, RANDOM, recentB)
            .get(0);
    BattleManager.saveRecentRhymes(b, recentB);
    String judge = WorldSetup.effectiveJudge(a.server);
    Map<String, List<String>> byLangA = new HashMap<>(Map.of(langA, wordsA));
    Map<String, List<String>> byLangB = new HashMap<>(Map.of(langB, wordsB));

    List<String> languages =
        new ArrayList<>(new LinkedHashSet<>(List.of("ru", "en", "de", langA, langB)));
    for (String l : languages) {
      byLangA.computeIfAbsent(
          l,
          k ->
              RhymeBank.forRounds(
                      k,
                      3,
                      0,
                      1,
                      8,
                      (Boolean) Config.MAT.get(),
                      easy,
                      RANDOM,
                      new ArrayList<>(recentA))
                  .get(0));
      byLangB.computeIfAbsent(
          l,
          k ->
              RhymeBank.forRounds(
                      k,
                      3,
                      0,
                      1,
                      8,
                      (Boolean) Config.MAT.get(),
                      easy,
                      RANDOM,
                      new ArrayList<>(recentB))
                  .get(0));
    }

    String altA = langB;
    String altB = langA;
    BattlePlan planA =
        plan(
            id,
            a,
            b,
            beat,
            tier,
            wordsA,
            wordsB,
            1,
            judge,
            langA,
            new BattlePlan.Alt(
                altA,
                BattleManager.playerTitle(b).getString(),
                "",
                List.of(byLangB.get(altA)),
                List.of(byLangA.get(altA))));
    BattlePlan planB =
        plan(
            id,
            b,
            a,
            beat,
            tier,
            wordsB,
            wordsA,
            2,
            judge,
            langB,
            new BattlePlan.Alt(
                altB,
                BattleManager.playerTitle(a).getString(),
                "",
                List.of(byLangA.get(altB)),
                List.of(byLangB.get(altB))));
    long tick = a.server.getTickCount();
    long length = Math.round(beat.beatTime(planA.endBeat(beat.beatsPerLine())) * 20.0);
    PvpManager.Duel d =
        new PvpManager.Duel(
            id, a, b, planA, planB, beat, judge, tick, tick + length, tick + length + 3600L);
    BY_PLAYER.put(a.getUUID(), d);
    BY_PLAYER.put(b.getUUID(), d);
    CHALLENGES.remove(a.getUUID());
    CHALLENGES.remove(b.getUUID());

    for (ServerPlayer p : List.of(a, b)) {
      if (!(p instanceof FakePlayer)) {
        if (BattleManager.standing(p)) {
          BattleManager.anchor(p, "start");
        }

        BattleManager.forget(p);
      }
    }

    Net.toPlayer(a, new Net.Start(planA));
    Net.toPlayer(b, new Net.Start(planB));
    FreestyleMod.LOGGER.info(
        "PvP start a={} b={} beat={} id={} judge={} wordsA={} wordsB={}",
        new Object[] {name(a), name(b), beat.id(), id, judge, wordsA, wordsB});
    plate(d, tick);
  }

  private static BattlePlan plan(
      int id,
      ServerPlayer me,
      ServerPlayer rival,
      BeatInfo beat,
      Tier tier,
      List<String> mine,
      List<String> theirs,
      int order,
      String judge,
      String lang,
      BattlePlan.Alt alt) {
    return new BattlePlan(
        id,
        rival.getId(),
        "player",
        rival.getName(),
        BattleManager.playerTitle(rival).getString(),
        "",
        "",
        3,
        1,
        1,
        0,
        beat.id(),
        (float) tier.window,
        (float) tier.threshold,
        "pvp",
        List.of(1),
        List.of(new ArrayList<>(theirs)),
        List.of(new ArrayList<>(mine)),
        0,
        lang,
        order,
        BattlePlan.judgeCode(judge),
        alt,
        BattlePlan.Duo.NONE);
  }

  private static void plate(PvpManager.Duel d, long tick) {
    Component a = BattleManager.playerTitle(d.a);
    Component b = BattleManager.playerTitle(d.b);
    double seconds = (tick - d.start) / 20.0;
    Plates.show(
        d.id,
        d.a.serverLevel(),
        Plates.spot(d.a, d.b),
        List.of(d.a, d.b),
        Plates.vs(a, b),
        Plates.status(d.planA, d.beat, seconds),
        d.planA,
        a.getString(),
        seconds);
  }

  private static void plateOver(
      PvpManager.Duel d, Component status, int outcome, float accA, float accB) {
    Plates.over(
        d.id,
        d.a.serverLevel(),
        Plates.spot(d.a, d.b),
        List.of(d.a, d.b),
        Plates.vs(BattleManager.playerTitle(d.a), BattleManager.playerTitle(d.b)),
        status,
        outcome,
        accA,
        accB);
  }

  @SubscribeEvent
  public static void onServerTick(ServerTickEvent e) {
    if (e.phase == Phase.END) {
      MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
      if (server != null) {
        long tick = server.getTickCount();
        if (tick % 20L == 0L) {
          CHALLENGES.values().removeIf(c -> c.until < tick);
        }

        for (PvpManager.Duel d : new ArrayList<>(new LinkedHashSet<>(BY_PLAYER.values()))) {
          tickDuel(d, tick);
        }
      }
    }
  }

  private static void tickDuel(PvpManager.Duel d, long tick) {
    String reason = null;

    for (ServerPlayer p : List.of(d.a, d.b)) {
      if (p.isRemoved() && !(p instanceof FakePlayer) || !p.isAlive()) {
        reason = "death";
      }
    }

    if (reason == null && (d.a.level() != d.b.level() || d.a.distanceToSqr(d.b) > 256.0)) {
      reason = "distance";
    }

    if (reason == null && tick > d.deadline) {
      reason = "timeout";
    }

    if (reason != null) {
      abort(d, reason);
    } else {
      for (ServerPlayer p : List.of(d.a, d.b)) {
        if (!(p instanceof FakePlayer)) {
          BattleManager.hold(p);
        }
      }

      if ((tick - d.start) % 20L == 0L) {
        plate(d, tick);
      }

      if (!d.botSent
          && tick > d.end + 40L
          && (d.a instanceof FakePlayer || d.b instanceof FakePlayer)) {
        d.botSent = true;

        for (ServerPlayer bot : List.of(d.a, d.b)) {
          if (bot instanceof FakePlayer && BY_PLAYER.get(bot.getUUID()) == d) {
            if (!d.ai()) {
              report(d, bot, bot == d.a && botAccuracyA >= 0.0F ? botAccuracyA : botAccuracy);
            } else {
              float[] starts = new float[8];
              Arrays.fill(starts, 0.0F / 0.0F);
              FreestyleMod.LOGGER.info("PvP bot audio sent id={}", d.id);
              onTake(bot, d.id, new ServerJudge.Take(new byte[30000], starts, 0.0F));
            }
          }
        }
      }
    }
  }

  @SubscribeEvent
  public static void onLogout(PlayerLoggedOutEvent e) {
    PvpManager.Duel d = BY_PLAYER.get(e.getEntity().getUUID());
    if (d != null) {
      abort(d, "logout");
    }
  }

  static void reset(UUID player) {
    CHALLENGES.remove(player);
    CHALLENGES.values().removeIf(c -> c.to.equals(player));
    PvpManager.Duel d = BY_PLAYER.get(player);
    if (d != null) {
      abort(d, "reset");
    }
  }

  @SubscribeEvent
  public static void onStopping(ServerStoppingEvent e) {
    for (PvpManager.Duel d : new ArrayList<>(BY_PLAYER.values())) {
      release(d);
    }

    BY_PLAYER.clear();
    CHALLENGES.clear();
  }

  public static boolean onReport(ServerPlayer sender, Net.Report r) {
    PvpManager.Duel d = BY_PLAYER.get(sender.getUUID());
    if (d == null) {
      return false;
    }

    if (d.id != r.id()) {
      return true;
    }

    if (r.abort().equals("forfeit")) {
      FreestyleMod.LOGGER.info("PvP forfeit player={} id={}", name(sender), d.id);
      ServerPlayer winner = d.other(sender);
      float base = (float) Tier.of(3).threshold;
      finish(
          d,
          winner == d.a,
          winner == d.a ? base : 0.0F,
          winner == d.a ? 0.0F : base,
          "forfeit",
          null);
    } else if (r.abort().equals("nocontest")) {
      noContest(d, "");
    } else if (!r.abort().isEmpty()) {
      abort(d, r.abort());
    } else if (!d.ai()) {
      report(d, sender, Mth.clamp(r.accuracy(), 0.0F, 1.0F));
    }

    return true;
  }

  private static void report(PvpManager.Duel d, ServerPlayer from, float acc) {
    if (from == d.a) {
      d.accA = acc;
    } else {
      d.accB = acc;
    }

    FreestyleMod.LOGGER.info(
        "PvP report player={} accuracy={} id={}",
        new Object[] {name(from), String.format(Locale.ROOT, "%.2f", acc), d.id});
    if (d.accA != null && d.accB != null) {
      finish(d, d.accA.floatValue() > d.accB.floatValue() + 1.0E-4, d.accA, d.accB, "rhythm", null);
    }
  }

  static boolean onTake(ServerPlayer sender, int id, ServerJudge.Take t) {
    PvpManager.Duel d = BY_PLAYER.get(sender.getUUID());
    if (d == null) {
      return false;
    }

    if (d.id == id && d.ai()) {
      if (sender == d.a) {
        d.takeA = t;
      } else {
        d.takeB = t;
      }

      FreestyleMod.LOGGER.info(
          "PvP audio from={} bytes={} voiced={}s id={}",
          new Object[] {
            name(sender), t.pcm().length, String.format(Locale.ROOT, "%.1f", t.voiced()), d.id
          });
      if (d.takeA != null && d.takeB != null && !d.asked) {
        d.asked = true;
        PvpJudge.Take ta =
            new PvpJudge.Take(
                BattleManager.playerTitle(d.a).getString(),
                ServerJudge.playerRound(d.planA, d.beat),
                d.takeA.wav(),
                d.takeA.starts(),
                d.takeA.silent());
        PvpJudge.Take tb =
            new PvpJudge.Take(
                BattleManager.playerTitle(d.b).getString(),
                ServerJudge.playerRound(d.planB, d.beat),
                d.takeB.wav(),
                d.takeB.starts(),
                d.takeB.silent());
        BattlePlan plan = d.a instanceof FakePlayer ? d.planB : d.planA;
        FreestyleMod.LOGGER.info("AI judge thinking id={} pvp", d.id);
        MinecraftServer server = sender.server;
        PvpJudge.judge(plan, ta, tb, RandomSource.create(), d.judge)
            .whenComplete(
                (r, err) ->
                    server.execute(
                        () -> {
                          if (BY_PLAYER.get(d.a.getUUID()) != d) {
                            FreestyleMod.LOGGER.info("AI judge late verdict ignored id={}", d.id);
                          } else if (r != null) {
                            FreestyleMod.LOGGER.info(
                                "AI judge pvp score_a={} score_b={} winner={} comment=\"{}\"",
                                new Object[] {
                                  r.a().score(), r.b().score(), r.aWon() ? "a" : "b", r.comment()
                                });
                            finish(
                                d,
                                r.aWon(),
                                Mth.clamp(r.a().score(), 0, 100) / 100.0F,
                                Mth.clamp(r.b().score(), 0, 100) / 100.0F,
                                "ai",
                                r);
                          } else {
                            Throwable cause =
                                err != null && err.getCause() != null ? err.getCause() : err;
                            FreestyleMod.LOGGER.warn(
                                "AI judge failed: {}", cause == null ? "?" : cause.getMessage());
                            noContest(
                                d,
                                cause != null && cause.getMessage() != null
                                    ? cause.getMessage()
                                    : "");
                          }
                        }));
        return true;
      } else {
        return true;
      }
    } else {
      return true;
    }
  }

  private static void release(PvpManager.Duel d) {
    BY_PLAYER.remove(d.a.getUUID());
    BY_PLAYER.remove(d.b.getUUID());

    for (ServerPlayer p : List.of(d.a, d.b)) {
      if (!(p instanceof FakePlayer)) {
        BattleManager.releasePlayer(p);
      }
    }
  }

  private static void finish(
      PvpManager.Duel d, boolean aWon, float accA, float accB, String judge, PvpResult r) {
    release(d);
    FreestyleMod.LOGGER.info(
        "PvP result a={} b={} winner={} judge={} id={}",
        new Object[] {
          String.format(Locale.ROOT, "%.2f", accA),
          String.format(Locale.ROOT, "%.2f", accB),
          name(aWon ? d.a : d.b),
          judge,
          d.id
        });
    plateOver(d, Plates.won(BattleManager.playerTitle(aWon ? d.a : d.b)), aWon ? 1 : 2, accA, accB);
    Net.toPlayer(d.a, new Net.PvpEnd(d.id, aWon ? 1 : 2, accA, accB, r));
    Net.toPlayer(d.b, new Net.PvpEnd(d.id, aWon ? 2 : 1, accB, accA, r));
  }

  private static void noContest(PvpManager.Duel d, String error) {
    release(d);
    FreestyleMod.LOGGER.info("PvP result a=- b=- winner=none judge=failed id={}", d.id);
    plateOver(d, Plates.noContest(), 3, 0.0F, 0.0F);

    for (ServerPlayer p : List.of(d.a, d.b)) {
      if (!p.hasDisconnected()) {
        Net.toPlayer(
            p,
            new Net.End(
                d.id, 3, 0.0F, 0.0F, error.length() > 300 ? error.substring(0, 300) : error));
      }
    }
  }

  private static void abort(PvpManager.Duel d, String reason) {
    release(d);
    FreestyleMod.LOGGER.info("PvP aborted reason={} id={}", reason, d.id);
    if (!reason.equals("server_stop")) {
      plateOver(d, Plates.aborted(), 0, 0.0F, 0.0F);

      Component msg =
          switch (reason) {
            case "distance" ->
                Component.translatableWithFallback(
                    "freestyle.pvp.abort.distance", "Баттл прерван: вы разошлись слишком далеко.");
            case "death", "logout" ->
                Component.translatableWithFallback(
                    "freestyle.pvp.abort.gone", "Баттл прерван: соперник пропал.");
            case "stop" ->
                Component.translatableWithFallback(
                    "freestyle.battle.abort.stop", "Баттл остановлен.");
            case "timeout" ->
                Component.translatableWithFallback(
                    "freestyle.battle.abort.timeout", "Баттл прерван: результат так и не пришёл.");
            default ->
                Component.translatableWithFallback(
                    "freestyle.battle.abort", "Баттл отменён без итога.");
          };

      for (ServerPlayer p : List.of(d.a, d.b)) {
        if (!p.hasDisconnected()) {
          Net.toPlayer(p, new Net.End(d.id, 0, 0.0F, 0.0F, ""));
          Net.toPlayer(p, new Net.Notice(msg, 13159642));
        }
      }
    }
  }

  private record Challenge(UUID to, long until) {}

  private static final class Duel {
    final int id;
    final ServerPlayer a;
    final ServerPlayer b;
    final BattlePlan planA;
    final BattlePlan planB;
    final BeatInfo beat;
    final String judge;
    final long start;
    final long deadline;
    final long end;
    Float accA;
    Float accB;
    ServerJudge.Take takeA;
    ServerJudge.Take takeB;
    boolean asked;
    boolean botSent;

    Duel(
        int id,
        ServerPlayer a,
        ServerPlayer b,
        BattlePlan planA,
        BattlePlan planB,
        BeatInfo beat,
        String judge,
        long start,
        long end,
        long deadline) {
      this.id = id;
      this.a = a;
      this.b = b;
      this.planA = planA;
      this.planB = planB;
      this.beat = beat;
      this.judge = judge;
      this.start = start;
      this.end = end;
      this.deadline = deadline;
    }

    boolean ai() {
      return WorldSetup.ai(this.judge);
    }

    ServerPlayer other(ServerPlayer p) {
      return p == this.a ? this.b : this.a;
    }
  }
}
