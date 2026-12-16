package com.spelllearn.mod.server;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.BattlePlan;
import com.spelllearn.mod.battle.BeatInfo;
import com.spelllearn.mod.net.Net;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;

final class Plates {
  private static final double RANGE = 48.0;
  private static final Map<Integer, Integer> SEEN = new HashMap<>();
  private static final Map<Integer, Plates.Sent> SENT = new HashMap<>();

  private Plates() {}

  static Vec3 spot(Entity a, Entity b) {
    double top = Math.max(a.getY() + a.getBbHeight(), b.getY() + b.getBbHeight());
    return new Vec3((a.getX() + b.getX()) / 2.0, top + 0.3, (a.getZ() + b.getZ()) / 2.0);
  }

  static Component vs(Component a, Component b) {
    return Component.translatableWithFallback(
        "spelllearn.plate.vs", "%s VS %s", new Object[] {a, b});
  }

  static Component status(BattlePlan plan, BeatInfo beat, double seconds) {
    if (beat == null) {
      return Component.empty();
    } else {
      int bpl = beat.beatsPerLine();
      double pos = beat.beatAt(seconds);
      if (pos < plan.countIn(bpl)) {
        return Component.translatableWithFallback("spelllearn.plate.countin", "отсчёт…");
      } else if (pos >= plan.endBeat(bpl)) {
        return plan.ai()
            ? Component.translatableWithFallback("spelllearn.plate.judging", "судья думает…")
            : Component.translatableWithFallback("spelllearn.plate.tally", "подводят итог…");
      } else {
        return Component.empty();
      }
    }
  }

  static void over(
      int id,
      ServerLevel level,
      Vec3 at,
      List<? extends Entity> fighters,
      Component vs,
      Component status,
      int outcome,
      float mine,
      float rival) {
    show(id, level, at, fighters, vs, status, true, null, "", -1.0, outcome, mine, rival);
  }

  static void show(
      int id,
      ServerLevel level,
      Vec3 at,
      List<? extends Entity> fighters,
      Component vs,
      Component status,
      BattlePlan view,
      String reader,
      double seconds) {
    show(id, level, at, fighters, vs, status, false, view, reader, seconds, -1, 0.0F, 0.0F);
  }

  private static void show(
      int id,
      ServerLevel level,
      Vec3 at,
      List<? extends Entity> fighters,
      Component vs,
      Component status,
      boolean over,
      BattlePlan view,
      String reader,
      double seconds,
      int outcome,
      float mine,
      float rival) {
    List<ServerPlayer> to = new ArrayList<>();

    for (ServerPlayer p : level.players()) {
      if (!(p instanceof FakePlayer) && !fighters.contains(p) && !(p.distanceToSqr(at) > 2304.0)) {
        to.add(p);
      }
    }

    if (view != null) {
      Plates.Sent sent = SENT.get(id);
      if (sent == null || sent.duo != view.isDuo()) {
        sent = new Plates.Sent(view.isDuo(), new HashSet<>());
        SENT.put(id, sent);
      }

      Set<UUID> now = new HashSet<>();

      for (ServerPlayer p : to) {
        now.add(p.getUUID());
        if (!sent.to.contains(p.getUUID())) {
          Net.toPlayer(p, new Net.Spectate(view, reader, (float) seconds));
        }
      }

      sent.to.retainAll(now);
      sent.to.addAll(now);
    }

    if (over) {
      SENT.remove(id);
    }

    Net.BattlePlate msg =
        new Net.BattlePlate(
            id, at.x, at.y, at.z, vs, status, over, (float) seconds, outcome, mine, rival);

    for (ServerPlayer p : to) {
      Net.toPlayer(p, msg);
    }

    Integer before = over ? SEEN.remove(id) : SEEN.put(id, to.size());
    if (over || before == null || before != to.size()) {
      SpellLearnMod.LOGGER.info(
          "Battle plate id={} to={} players{} status=\"{}\"{}",
          new Object[] {
            id,
            to.size(),
            over ? " over" : "",
            status.getString(),
            over
                ? String.format(
                    Locale.ROOT, " outcome=%d mine=%.2f rival=%.2f", outcome, mine, rival)
                : ""
          });
    }
  }

  static Component won(Component winner) {
    return Component.translatableWithFallback(
        "spelllearn.plate.won", "победил %s", new Object[] {winner});
  }

  static Component noContest() {
    return Component.translatableWithFallback(
        "spelllearn.plate.nocontest", "ничья — судья не ответил");
  }

  static Component aborted() {
    return Component.translatableWithFallback("spelllearn.plate.aborted", "баттл прерван");
  }

  private record Sent(boolean duo, Set<UUID> to) {}
}
