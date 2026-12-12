package com.freestyle.mod.client;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.BattlePlan;
import com.freestyle.mod.battle.BeatInfo;
import com.freestyle.mod.battle.IeltsBank;
import com.freestyle.mod.battle.Lang;
import com.freestyle.mod.net.Net;
import com.freestyle.mod.server.AiJudge;
import com.freestyle.mod.server.WorldSetup;
import com.freestyle.mod.voice.Voice;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class ClientBattle {
  private static double sim = -1.0;
  private static final int WARN = 16766554;
  private static final int BAD = 16738906;
  private static boolean setupDone;
  private static String alias = "";
  private static String judge = "rhythm";
  private static boolean host;
  private static boolean aiReady;
  private static boolean setupPending;
  static int loyaltyNow;
  private static String lastLang;
  private static int duoAskId = -1;
  private static long duoAskUntil;
  private static Component duoAskText;
  static int loyaltyId = -1;
  static int loyaltyFrom;
  static int loyaltyTo;
  static long loyaltyAt;
  private static final long ESC_WINDOW = 2000000000L;
  static long escAt;

  private ClientBattle() {}

  public static void setSim(double value) {
    sim = value;
  }

  public static String lang() {
    return Lang.of(Minecraft.getInstance().getLanguageManager().getSelected());
  }

  static boolean voiceReady(String lang, Consumer<Component> show) {
    if (Voice.ready(lang)) {
      return true;
    }

    if (Voice.error(lang) == null) {
      Voice.loadAsync(Minecraft.getInstance().gameDirectory.toPath(), lang);
    }

    if (Voice.loading(lang)) {
      show.accept(
          Component.translatableWithFallback(
              "freestyle.voice.loading",
              "Модель распознавания ещё загружается, подожди пару секунд."));
    } else {
      show.accept(
          Component.translatableWithFallback(
              "freestyle.voice.failed",
              "Распознавание не запустилось: %s",
              new Object[] {String.valueOf(Voice.error(lang))}));
    }

    return false;
  }

  public static void setup(Net.SetupState state) {
    boolean done = state.done();
    setupDone = done;
    alias = state.alias();
    judge = state.judge();
    loyaltyNow = state.loyalty();
    host = state.host();
    aiReady = state.aiReady();
    Minecraft mc = Minecraft.getInstance();
    if (done) {
      setupPending = false;
      if (mc.screen instanceof SetupScreen) {
        mc.setScreen(null);
      }
    } else if (!(mc.screen instanceof SetupScreen)) {
      setupPending = true;
    }
  }

  static void tick() {
    Minecraft mc = Minecraft.getInstance();
    String lang = lang();
    if (!lang.equals(lastLang)) {
      if (lastLang != null) {
        Voice.loadAsync(mc.gameDirectory.toPath(), lang);
      }

      lastLang = lang;
    }

    if (setupPending && mc.player != null && mc.screen == null) {
      setupPending = false;
      mc.setScreen(new SetupScreen(alias));
      FreestyleMod.LOGGER.info("Setup screen open");
    }
  }

  static void logout() {
    setupDone = false;
    setupPending = false;
    alias = "";
    judge = "rhythm";
    host = false;
    aiReady = false;
    loyaltyNow = 0;
    loyaltyId = -1;
  }

  static boolean setupDone() {
    return setupDone;
  }

  static String alias() {
    return alias;
  }

  static boolean host() {
    return host;
  }

  static boolean aiReady() {
    return aiReady;
  }

  static String worldJudge() {
    return WorldSetup.mode(judge);
  }

  static void choose(String raw, String mode) {
    Net.toServer(new Net.SetupChoice(WorldSetup.cleanAlias(raw), mode));
  }

  public static void start(BattlePlan plan) {
    start(plan, 0.0);
  }

  public static void start(BattlePlan plan, double joinAt) {
    BeatInfo beat = BeatInfo.find(plan.beatId());
    if (beat == null) {
      Notices.add(
          Component.translatableWithFallback(
              "freestyle.battle.no_beat",
              "Нет бита %s — баттл отменён.",
              new Object[] {plan.beatId()}),
          16738906);
      abort(plan.id(), "beat");
    } else if (sim < 0.0
        && !plan.ai()
        && !voiceReady(
            plan.lang(), c -> Notices.add(c, Voice.loading(plan.lang()) ? 16766554 : 16738906))) {
      abort(plan.id(), "voice");
    } else {
      try {
        Session.startBattle(plan, beat, sim, joinAt);
        BattleFx.aim(Session.current());
        FreestyleMod.LOGGER.info(
            "Battle client start beat={} sim={}",
            beat.id(),
            sim < 0.0 ? "off" : String.format(Locale.ROOT, "%.2f", sim));
      } catch (Session.MicUnavailable e) {
        Notices.add(
            Component.translatableWithFallback(
                "freestyle.mic.failed",
                "Микрофон не открылся: %s. Выбери другой: /voice",
                new Object[] {e.getMessage()}),
            16738906);
        abort(plan.id(), "mic");
      } catch (Exception e) {
        FreestyleMod.LOGGER.error("Battle start failed", e);
        Notices.add(
            Component.translatableWithFallback(
                "freestyle.start.failed",
                "Не удалось начать: %s",
                new Object[] {String.valueOf(e.getMessage())}),
            16738906);
        abort(plan.id(), "error");
      }
    }
  }

  public static void end(int id, int outcome, float accuracy, float mobAccuracy, String mobLine) {
    Session s = Session.current();
    if (s != null && s.plan != null && s.plan.id() == id) {
      if (outcome == 0) {
        Session.stopCurrent(false);
      } else if (IeltsBank.isIelts(s.plan)) {
        s.finishIelts(outcome, accuracy, mobAccuracy, mobLine);
      } else if (outcome == 3) {
        s.showNoContest(mobLine);
      } else {
        s.showResult(outcome == 1, accuracy, mobAccuracy, mobLine);
      }
    }
  }

  public static void verdict(int id, AiJudge.Verdict verdict, String error) {
    Session s = Session.current();
    if (s != null && s.plan != null && s.plan.id() == id) {
      s.serverVerdict(verdict, error);
    } else {
      FreestyleMod.LOGGER.info("AI judge late verdict ignored id={}", id);
    }
  }

  public static void duoAsk(int id, Component from, int seconds) {
    Session s = Session.current();
    if (s != null && s.plan != null && s.plan.id() == id) {
      duoAskId = id;
      duoAskUntil = System.nanoTime() + seconds * 1000000000L;
      duoAskText =
          Component.translatableWithFallback(
              "freestyle.duo.ask",
              "%s хочет читать с тобой — [%s] принять / [%s] отклонить",
              new Object[] {
                from,
                ClientEvents.DUO_YES.getTranslatedKeyMessage(),
                ClientEvents.DUO_NO.getTranslatedKeyMessage()
              });
      Notices.add(duoAskText, 16766554, Math.max(1, seconds));
      FreestyleMod.LOGGER.info("Duo ask shown id={} seconds={}", id, seconds);
    }
  }

  static void duoKeys() {
    boolean yes = false;
    boolean no = false;

    while (ClientEvents.DUO_YES.consumeClick()) {
      yes = true;
    }

    while (ClientEvents.DUO_NO.consumeClick()) {
      no = true;
    }

    if (duoAskId >= 0 && (yes || no)) {
      Session s = Session.current();
      boolean live =
          s != null && s.plan != null && s.plan.id() == duoAskId && System.nanoTime() < duoAskUntil;
      if (live) {
        Net.toServer(new Net.DuoAnswer(duoAskId, yes));
        FreestyleMod.LOGGER.info("Duo answer sent id={} accept={}", duoAskId, yes);
      }

      Notices.drop(duoAskText);
      duoAskId = -1;
    }
  }

  public static void duoJoin(int id, BattlePlan.Duo duo, BattlePlan plan) {
    Session s = Session.current();
    if (s != null && s.plan != null && s.plan.id() == id) {
      s.duoJoin(duo, plan);
      Notices.add(
          Component.translatableWithFallback(
              "freestyle.duo.joined", "%s читает с тобой", new Object[] {duo.partner()}),
          5954670);
    }
  }

  public static void pvpEnd(Net.PvpEnd e) {
    Session s = Session.current();
    if (s != null && s.plan != null && s.plan.id() == e.id()) {
      s.showPvp(e.outcome() == 1, e.mine(), e.rival(), e.result());
    }
  }

  public static void loyalty(int id, int from, int to) {
    loyaltyId = id;
    loyaltyFrom = from;
    loyaltyTo = to;
    loyaltyAt = System.nanoTime();
    loyaltyNow = to;
    BattleLog.loyalty(id, from, to);
    FreestyleMod.LOGGER.info("Loyalty client id={} {} -> {}", new Object[] {id, from, to});
  }

  public static boolean locked() {
    Session s = Session.current();
    return s != null && s.mode == Session.Mode.BATTLE && s.phase != Session.Phase.RESULT;
  }

  public static void escape() {
    Session s = Session.current();
    if (locked()) {
      long now = System.nanoTime();
      if (escAt != 0L && now - escAt < 2000000000L) {
        escAt = 0L;
        s.forfeit();
        Net.toServer(new Net.Report(s.plan.id(), 0.0F, 0.0F, "forfeit"));
        FreestyleMod.LOGGER.info("Battle forfeit sent id={}", s.plan.id());
      } else {
        escAt = now;
        FreestyleMod.LOGGER.info("Battle forfeit armed id={}", s.plan.id());
      }
    }
  }

  static boolean forfeitHint() {
    return escAt != 0L && System.nanoTime() - escAt < 2000000000L && locked();
  }

  static void report(int id, float accuracy, float mobAccuracy) {
    Net.toServer(new Net.Report(id, accuracy, mobAccuracy, ""));
  }

  static void noContest(int id) {
    Net.toServer(new Net.Report(id, 0.0F, 0.0F, "nocontest"));
  }

  static void abort(int id, String reason) {
    Net.toServer(new Net.Report(id, 0.0F, 0.0F, reason));
  }
}
