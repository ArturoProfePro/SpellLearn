package com.spelllearn.mod.server;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.client.RapNames;
import com.spelllearn.mod.migration.LegacyMigration;
import com.spelllearn.mod.net.Net;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class WorldSetup {
  public static final String FAST = "fast";
  public static final String ACCURATE = "accurate";
  public static final String RHYTHM = "rhythm";
  public static final int ALIAS_MAX = 24;
  private static final String TAG = "spelllearn_setup";
  private static final String DATA = "spelllearn_world";

  private WorldSetup() {}

  static boolean easy(MinecraftServer server) {
    return data(server).easy;
  }

  /** English program always uses IELTS exams; the legacy rap-battle mode is removed. */
  public static boolean ielts(MinecraftServer server) {
    return true;
  }

  public static String ieltsSkill(MinecraftServer server) {
    String s = data(server).ieltsSkill;
    return s == null || s.isBlank() ? "all" : s;
  }

  static void ielts(ServerPlayer p, String arg) {
    WorldSetup.WorldData d = data(p.server);
    String clean = arg.toLowerCase(java.util.Locale.ROOT);
    if (!clean.isEmpty()) {
      if (!host(p) && !p.hasPermissions(2)) {
        p.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.ielts.no_op", "Менять режим может только хозяин мира или оператор.")
                .withStyle(ChatFormatting.RED));
        return;
      }

      if (clean.equals("on")
          || clean.equals("ielts")
          || clean.equals("true")
          || clean.equals("all")) {
        d.ieltsMode = 1;
        d.ieltsSkill = "all";
        d.setDirty();
      } else if (clean.equals("speaking")
          || clean.equals("reading")
          || clean.equals("listening")
          || clean.equals("writing")
          || clean.equals("plan")) {
        d.ieltsMode = 1;
        d.ieltsSkill = clean;
        d.setDirty();
      }
      SpellLearnMod.LOGGER.info(
          "IELTS mode ieltsMode={} skill={} active={} by={}",
          d.ieltsMode,
          d.ieltsSkill,
          ielts(p.server),
          p.getName().getString());
    }

    String skillLabel = ieltsSkill(p.server).toUpperCase(java.util.Locale.ROOT);
    p.sendSystemMessage(
        Component.literal("IELTS Mode: ON (Skill=" + skillLabel + ", Target Band 5.5-7.5)")
            .withStyle(ChatFormatting.GREEN));
  }

  static void words(ServerPlayer p, String arg) {
    WorldSetup.WorldData d = data(p.server);
    if (!arg.isEmpty()) {
      if (!host(p) && !p.hasPermissions(2)) {
        p.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.words.no_op", "Менять слова может только хозяин мира или оператор.")
                .withStyle(ChatFormatting.RED));
        return;
      }

      d.easy = arg.equals("easy");
      d.setDirty();
      SpellLearnMod.LOGGER.info("Words mode easy={} by={}", d.easy, p.getName().getString());
    }

    p.sendSystemMessage(
        (d.easy
                ? Component.translatableWithFallback(
                    "spelllearn.words.easy", "Слова в этом мире: только простые.")
                : Component.translatableWithFallback(
                    "spelllearn.words.normal", "Слова в этом мире: обычные, по уровню моба."))
            .withStyle(ChatFormatting.GRAY));
  }

  private static WorldSetup.WorldData data(MinecraftServer server) {
    DimensionDataStorage storage = server.overworld().getDataStorage();
    WorldSetup.WorldData legacy =
        storage.get(WorldSetup.WorldData::load, LegacyMigration.LEGACY_WORLD_DATA);
    if (legacy != null) {
      WorldSetup.WorldData current = storage.get(WorldSetup.WorldData::load, DATA);
      if (current == null) {
        storage.set(DATA, legacy);
        current = legacy;
        SpellLearnMod.LOGGER.info("Migrated legacy world data to {}", DATA);
      }
      return current;
    }
    return (WorldSetup.WorldData)
        storage.computeIfAbsent(WorldSetup.WorldData::load, WorldSetup.WorldData::new, DATA);
  }

  private static CompoundTag tag(ServerPlayer p) {
    LegacyMigration.migratePlayer(p);
    CompoundTag persisted = p.getPersistentData().getCompound("PlayerPersisted");
    CompoundTag t = persisted.getCompound("spelllearn_setup");
    persisted.put("spelllearn_setup", t);
    p.getPersistentData().put("PlayerPersisted", persisted);
    return t;
  }

  public static boolean done(ServerPlayer p) {
    return tag(p).getBoolean("done");
  }

  static String alias(ServerPlayer p) {
    return tag(p).getString("alias");
  }

  static boolean host(ServerPlayer p) {
    return !p.server.isDedicatedServer() && p.server.isSingleplayerOwner(p.getGameProfile());
  }

  static String judge(MinecraftServer server) {
    if (server.isDedicatedServer()) {
      return JudgeConfig.serverJudge;
    }

    String j = data(server).judge;
    return j.isEmpty() ? "rhythm" : mode(j);
  }

  static String effectiveJudge(MinecraftServer server) {
    String j = judge(server);
    return ai(j) && JudgeConfig.ready(j) ? j : "rhythm";
  }

  public static String mode(String raw) {
    return !"fast".equals(raw) && !"ai".equals(raw)
        ? ("accurate".equals(raw) ? "accurate" : "rhythm")
        : "fast";
  }

  public static boolean ai(String mode) {
    return !"rhythm".equals(mode(mode));
  }

  public static Component judgeName(String mode) {
    return switch (mode(mode)) {
      case "fast" ->
          Component.translatableWithFallback(
              "spelllearn.setup.judge.fast", "быстрый судья Gemini + ритм");
      case "accurate" ->
          Component.translatableWithFallback(
              "spelllearn.setup.judge.accurate", "точный судья Gemini + ритм");
      default -> Component.translatableWithFallback("spelllearn.setup.judge.rhythm", "только ритм");
    };
  }

  public static String cleanAlias(String raw) {
    String name = raw.replaceAll("§.", "").strip();
    if (name.length() > 24) {
      name = name.substring(0, 24).strip();
    }

    return name;
  }

  @SubscribeEvent
  public static void onServerStarting(ServerStartingEvent e) {
    JudgeConfig.load();
    LegacyMigration.migratePufferfishSkills(e.getServer());
  }

  @SubscribeEvent
  public static void onLogin(PlayerLoggedInEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      LegacyMigration.migratePlayer(p);
      boolean deutsch = "de".equals(com.spelllearn.mod.SpellLearnMod.LEARNING.examMode(p));
      migrate(p);
      if (!deutsch && ielts(p.server) && !done(p)) {
        autoCompleteIeltsSetup(p);
      }
      send(p);
      if (!deutsch && ielts(p.server)) {
        BattleManager.showDailyPlan(p);
      }
    }
  }

  private static void autoCompleteIeltsSetup(ServerPlayer p) {
    String alias = cleanAlias(p.getName().getString());
    if (alias.isEmpty()) {
      alias = "Candidate";
    }
    CompoundTag t = tag(p);
    t.putBoolean("done", true);
    t.putString("alias", alias);
    if (host(p)) {
      WorldSetup.WorldData d = data(p.server);
      if (d.judge.isEmpty()) {
        d.judge =
            JudgeConfig.ready(FAST) ? FAST : (JudgeConfig.ready(ACCURATE) ? ACCURATE : RHYTHM);
        d.setDirty();
      }
      t.putString("judge", d.judge);
    }
    SpellLearnMod.LOGGER.info(
        "Auto-completed IELTS setup on login player={} judge={}", alias, judge(p.server));
  }

  private static void migrate(ServerPlayer p) {
    if (host(p) && done(p)) {
      WorldSetup.WorldData d = data(p.server);
      String old = tag(p).getString("judge");
      if (d.judge.isEmpty() && !old.isEmpty()) {
        d.judge = mode(old);
        d.setDirty();
        SpellLearnMod.LOGGER.info(
            "World judge migrated from player={} judge={}", p.getName().getString(), d.judge);
      }
    }
  }

  public static void reload(MinecraftServer server) {
    JudgeConfig.load();

    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
      send(p);
    }
  }

  /** Called after a player permanently chooses a race from the onboarding screen. */
  public static void onRaceChosen(ServerPlayer p) {
    migrate(p);
    send(p);
    if (!"de".equals(SpellLearnMod.LEARNING.examMode(p)) && ielts(p.server)) {
      BattleManager.showDailyPlan(p);
    }
  }

  static void send(ServerPlayer p) {
    CompoundTag t = tag(p);
    boolean deutsch = "de".equals(com.spelllearn.mod.SpellLearnMod.LEARNING.examMode(p));
    // The English IELTS setup/alias screen is not part of the Deutsch program mode.
    Net.toPlayer(
        p,
        new Net.SetupState(
            t.getBoolean("done") || deutsch,
            t.getString("alias"),
            judge(p.server),
            Loyalty.get(p),
            host(p),
            JudgeConfig.ready(judge(p.server))));
  }

  static void ask(ServerPlayer p) {
    Net.toPlayer(
        p,
        new Net.Notice(
            host(p)
                ? Component.translatableWithFallback(
                    "spelllearn.setup.first", "Сначала выбери псевдоним и судью.")
                : Component.translatableWithFallback(
                    "spelllearn.setup.first_alias", "Сначала выбери псевдоним."),
            16766554));
    send(p);
  }

  public static void onChoice(ServerPlayer p, String rawAlias, String judge) {
    if (done(p)) {
      p.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.setup.already",
                  "Псевдоним и судья уже выбраны — в этом мире они не меняются.")
              .withStyle(ChatFormatting.YELLOW));
      SpellLearnMod.LOGGER.info("Setup refused player={} reason=already", p.getName().getString());
      send(p);
    } else {
      String alias = cleanAlias(rawAlias);
      if (alias.isEmpty()) {
        alias = RapNames.random(new Random(), BattleManager.lang(p));
      }

      CompoundTag t = tag(p);
      t.putBoolean("done", true);
      t.putString("alias", alias);
      boolean host = host(p);
      if (host) {
        WorldSetup.WorldData d = data(p.server);
        d.judge = mode(judge);
        d.setDirty();
        t.putString("judge", d.judge);
      }

      SpellLearnMod.LOGGER.info(
          "Setup player={} alias={} judge={}{}",
          new Object[] {p.getName().getString(), alias, judge(p.server), host ? " host" : ""});
      if (host) {
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
          send(other);
        }
      } else {
        send(p);
      }
    }
  }

  public static void reset(ServerPlayer sender, String target) {
    if (!sender.hasPermissions(2)) {
      sender.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.setup.no_op", "Сбрасывать выбор может только оператор.")
              .withStyle(ChatFormatting.RED));
    } else {
      ServerPlayer who =
          target.isEmpty() ? sender : sender.server.getPlayerList().getPlayerByName(target);
      if (who == null) {
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.progress.no_player", "Нет игрока %s", new Object[] {target})
                .withStyle(ChatFormatting.RED));
      } else {
        tag(who).putBoolean("done", false);
        SpellLearnMod.LOGGER.info("Setup reset player={}", who.getName().getString());
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.setup.reset",
                    "Выбор %s сброшен — экран настройки откроется снова.",
                    new Object[] {who.getName()})
                .withStyle(ChatFormatting.GRAY));
        send(who);
      }
    }
  }

  static void status(ServerPlayer p) {
    String mode = judge(p.server);
    p.sendSystemMessage(
        Component.translatableWithFallback(
                "spelllearn.ai.mode",
                "Судья в этом мире: %s (не меняется)",
                new Object[] {judgeName(mode)})
            .withStyle(ChatFormatting.GRAY));
    if (JudgeConfig.hasPremium()) {
      p.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.ai.premium",
                  "Премиум-ключ задан: оба судьи идут через сервер VKM, остальные ключи не используются")
              .withStyle(ChatFormatting.GOLD));
    }

    Component key =
        !JudgeConfig.hasKey()
            ? Component.translatableWithFallback(
                "spelllearn.ai.key_none", "не задан — судья выключен")
            : Component.translatableWithFallback(
                "spelllearn.ai.key_set",
                "задан (%s симв.)",
                new Object[] {JudgeConfig.aiKey.length()});
    p.sendSystemMessage(
        Component.translatableWithFallback(
                "spelllearn.ai.status3",
                "Судья Gemini (судит сервер мира): ключ %s; быстрый — %s (до %s с), точный — %s (до %s с)",
                new Object[] {
                  key,
                  JudgeConfig.modelFast,
                  JudgeConfig.timeoutFastS,
                  JudgeConfig.modelAccurate,
                  JudgeConfig.timeoutS
                })
            .withStyle(ChatFormatting.GRAY));
    Component groq =
        !JudgeConfig.hasGroq()
            ? Component.translatableWithFallback("spelllearn.ai.groq_none", "не задан")
            : Component.translatableWithFallback(
                "spelllearn.ai.key_set",
                "задан (%s симв.)",
                new Object[] {JudgeConfig.groqKey.length()});
    p.sendSystemMessage(
        Component.translatableWithFallback(
                "spelllearn.ai.groq",
                "Groq (groq_key — с ним быстрый судья идёт через Groq, точный остаётся у Gemini): ключ %s; расшифровка — %s, судья — %s",
                new Object[] {groq, JudgeConfig.groqWhisper, JudgeConfig.groqModel})
            .withStyle(ChatFormatting.GRAY));
    if (JudgeConfig.hasCustom()) {
      p.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.ai.custom",
                  "Свой API (быстрый судья идёт туда): %s, модель %s",
                  new Object[] {JudgeConfig.customUrl, JudgeConfig.customModel})
              .withStyle(ChatFormatting.GRAY));
    }

    if (JudgeConfig.proxy != null) {
      p.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.ai.proxy",
                  "Запросы судьи идут через прокси %s:%s",
                  new Object[] {JudgeConfig.proxy.getHostString(), JudgeConfig.proxy.getPort()})
              .withStyle(ChatFormatting.GRAY));
    }

    p.sendSystemMessage(
        (p.server.isDedicatedServer()
                ? Component.translatableWithFallback(
                    "spelllearn.ai.where_server",
                    "Настройки — в config/spelllearn-server.properties сервера: judge, ai_key, ai_model_fast, ai_model_accurate, ai_timeout_fast_s, ai_timeout_s")
                : Component.translatableWithFallback(
                    "spelllearn.ai.where_host",
                    "Настройки — в config/spelllearn-client.properties хозяина мира: ai_key, ai_model_fast, ai_model_accurate, ai_timeout_fast_s, ai_timeout_s"))
            .withStyle(ChatFormatting.DARK_GRAY));
  }

  private static final class WorldData extends SavedData {
    String judge = "";
    boolean easy;
    int ieltsMode;
    String ieltsSkill = "all";

    static WorldSetup.WorldData load(CompoundTag tag) {
      WorldSetup.WorldData d = new WorldSetup.WorldData();
      d.judge = tag.getString("judge");
      d.easy = tag.getBoolean("easy");
      d.ieltsMode = tag.getInt("ieltsMode");
      String sk = tag.getString("ieltsSkill");
      d.ieltsSkill = sk.isEmpty() ? "all" : sk;
      return d;
    }

    public CompoundTag save(CompoundTag tag) {
      tag.putString("judge", this.judge);
      tag.putBoolean("easy", this.easy);
      tag.putInt("ieltsMode", this.ieltsMode);
      tag.putString("ieltsSkill", this.ieltsSkill == null ? "all" : this.ieltsSkill);
      return tag;
    }
  }
}
