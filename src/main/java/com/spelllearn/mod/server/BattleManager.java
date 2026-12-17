package com.spelllearn.mod.server;

import com.spelllearn.mod.Config;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.BattlePlan;
import com.spelllearn.mod.battle.BeatInfo;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.IeltsBossExam;
import com.spelllearn.mod.battle.IeltsCancelPenalty;
import com.spelllearn.mod.battle.IeltsDailyPlan;
import com.spelllearn.mod.battle.IeltsExamTimeouts;
import com.spelllearn.mod.battle.IeltsGrader;
import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsMistakeTracker;
import com.spelllearn.mod.battle.IeltsSkill;
import com.spelllearn.mod.battle.IeltsStuckState;
import com.spelllearn.mod.battle.IeltsWritingPacing;
import com.spelllearn.mod.battle.Lang;
import com.spelllearn.mod.battle.Layer;
import com.spelllearn.mod.battle.Progress;
import com.spelllearn.mod.battle.RhymeBank;
import com.spelllearn.mod.battle.Round;
import com.spelllearn.mod.battle.Tier;
import com.spelllearn.mod.battle.Verses;
import com.spelllearn.mod.migration.LegacyMigration;
import com.spelllearn.mod.net.Net;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;

public final class BattleManager {
  private static final double MAX_DISTANCE = 16.0;
  private static final double CHALLENGE_DISTANCE = 6.0;
  private static final int MOB_COOLDOWN = 600;
  private static final int PLAYER_COOLDOWN = 100;
  private static final int REPORT_SLACK = 3600;
  private static final Map<UUID, BattleManager.Battle> PARTNERS = new HashMap<>();
  private static final double DUO_LEAD = 1.0;
  private static final int DUO_WAIT = 300;
  public static float duoBotAccuracy = 0.5F;
  private static final Map<Integer, AiJudge.Verdict> VERDICTS = new HashMap<>();
  private static final Map<UUID, BattleManager.Battle> BY_PLAYER = new HashMap<>();
  private static final Map<UUID, BattleManager.Battle> BY_MOB = new HashMap<>();
  private static final Map<UUID, Long> MOB_READY = new HashMap<>();
  private static final Map<UUID, Long> PLAYER_READY = new HashMap<>();
  private static final Map<Mob, BattleManager.Fear> FEARED = new HashMap<>();
  private static final String WINS = "spelllearn_wins";
  private static final String RHYMES = "spelllearn_rhymes";
  private static final int RHYMES_KEEP = 60;
  private static final Random RANDOM = new Random();
  private static final Map<UUID, Long> WINNER_CREEPERS = new HashMap<>();
  private static final String HAD_NO_AI = "spelllearn_had_no_ai";
  public static final float COLD_FINALE = 0.9F;
  public static final float ABSOLUTE_ZERO = 0.98F;
  private static final int HIDE_AFTER = 60;
  private static final Map<UUID, Long> HIDDEN_UNTIL = new HashMap<>();
  private static final Map<UUID, Long> IGNORE_LOGGED = new HashMap<>();
  private static final double TAUNT_DISTANCE = 8.0;
  private static final int TAUNT_COOLDOWN = 800;
  private static final Map<UUID, Long> TAUNT_READY = new HashMap<>();
  private static final Map<UUID, Long> BUSY_NOTICE = new HashMap<>();
  private static final Map<UUID, Vec3> ANCHOR = new HashMap<>();
  private static final int NOTICE_GRAY = 13159642;
  private static final int NOTICE_GOLD = 16766554;
  private static final ExpiringMap<UUID, BattleManager.ActiveExam> ACTIVE_EXAMS =
      new ExpiringMap<>();
  private static final Map<UUID, BattleManager.ActiveExam> EXAM_MOBS = new HashMap<>();
  private static final ExpiringMap<UUID, BattleManager.BossGauntlet> BOSS_GAUNTLETS =
      new ExpiringMap<>();
  private static final Map<UUID, BattleManager.BossGauntlet> GAUNTLET_MOBS = new HashMap<>();
  private static final Map<UUID, Map<IeltsSkill, Integer>> PLAYER_BANDS = new HashMap<>();
  private static final Map<UUID, Map<String, List<IeltsSkill>>> RECENT_MOB_SKILLS = new HashMap<>();
  private static final Map<UUID, IeltsSkill> LAST_PLAYER_SKILL = new HashMap<>();
  private static final Map<Integer, Long> REVIEW_DEADLINES = new HashMap<>();
  private static int nextId = 1;
  private static String lastBeat = "";

  private BattleManager() {}

  @SubscribeEvent
  public static void onAttack(AttackEntityEvent e) {
    Entity target = e.getTarget();
    if (target instanceof PartEntity<?> part) {
      target = part.getParent();
    }

    if (target instanceof Mob mob) {
      e.setCanceled(true);
      if (e.getEntity() instanceof ServerPlayer player && mob.isAlive()) {
        clearStaleExam(player);
        if (!busy(player.getUUID())
            && !BY_MOB.containsKey(mob.getUUID())
            && !EXAM_MOBS.containsKey(mob.getUUID())
            && !GAUNTLET_MOBS.containsKey(mob.getUUID())
            && !FEARED.containsKey(mob)) {
          long wait =
              PLAYER_READY.getOrDefault(player.getUUID(), 0L) - player.server.getTickCount();
          if (wait > 0L) {
            player.displayClientMessage(
                Component.translatableWithFallback(
                    "spelllearn.battle.cooldown",
                    "Отдышись: ещё %s с",
                    new Object[] {(wait + 19L) / 20L}),
                true);
          } else {
            start(player, mob, "player");
          }
        } else if (busy(player.getUUID())) {
          busyHint(player);
        } else if (BY_MOB.containsKey(mob.getUUID())
            || EXAM_MOBS.containsKey(mob.getUUID())
            || GAUNTLET_MOBS.containsKey(mob.getUUID())) {
          player.displayClientMessage(
              Component.literal("[IELTS] This mob is currently examining another player!")
                  .withStyle(ChatFormatting.YELLOW),
              true);
        }
      }
    }
  }

  /**
   * A screen exam blocks the player from attacking. If an attack arrives while an exam lease is
   * active and no world battle exists, the exam screen was closed without a result. Clear the stale
   * lease immediately instead of leaving the player immortal until the watchdog fires.
   */
  private static void clearStaleExam(ServerPlayer player) {
    UUID id = player.getUUID();
    if (!IeltsStuckState.staleExam(
        ACTIVE_EXAMS.contains(id), BY_PLAYER.containsKey(id), PARTNERS.containsKey(id))) {
      return;
    }
    BattleManager.ActiveExam ex = ACTIVE_EXAMS.remove(id);
    if (ex == null) {
      return;
    }
    SpellLearnMod.LOGGER.warn(
        "Clearing stale IELTS exam on attack player={} examId={} skill={}",
        new Object[] {player.getName().getString(), ex.examId, ex.skill});
    releaseExamMob(ex);
    BossGauntlet g = BOSS_GAUNTLETS.get(id);
    if (g != null && g.mob == ex.mob) {
      abortBossGauntlet(player, g, "Exam screen closed — released");
    } else {
      releasePlayer(player);
      player.displayClientMessage(
          Component.translatableWithFallback(
                  "spelllearn.exam.stale", "Зависший экзамен снят — можно начинать новый.")
              .withStyle(ChatFormatting.GRAY),
          true);
    }
    PLAYER_READY.remove(id);
    HIDDEN_UNTIL.remove(id);
  }

  private static void busyHint(ServerPlayer player) {
    long tick = player.server.getTickCount();
    if (BUSY_NOTICE.getOrDefault(player.getUUID(), 0L) > tick) {
      return;
    }
    BUSY_NOTICE.put(player.getUUID(), tick + 80L);
    player.displayClientMessage(
        Component.translatableWithFallback(
                "spelllearn.busy.reset", "Занят: идёт экзамен. Подожди или перезайди, если завис.")
            .withStyle(ChatFormatting.GRAY),
        true);
  }

  @SubscribeEvent
  public static void onLivingAttack(LivingAttackEvent e) {
    LivingEntity target = e.getEntity();
    if (!target.level().isClientSide) {
      DamageSource src = e.getSource();
      if (!BattleDamage.isOurs(src) && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
        if (BY_MOB.containsKey(target.getUUID())
            || EXAM_MOBS.containsKey(target.getUUID())
            || GAUNTLET_MOBS.containsKey(target.getUUID())
            || busy(target.getUUID())) {
          e.setCanceled(true);
        } else if (target instanceof Player
            && (Boolean) Config.PEACEFUL_COMBAT.get()
            && (src.getEntity() instanceof Mob || src.getDirectEntity() instanceof Mob)
            && (!src.is(DamageTypeTags.IS_EXPLOSION)
                || src.getEntity() == null
                || !WINNER_CREEPERS.containsKey(src.getEntity().getUUID()))) {
          e.setCanceled(true);
        }
      }
    }
  }

  @SubscribeEvent
  public static void onChangeTarget(LivingChangeTargetEvent e) {
    if (e.getNewTarget() instanceof ServerPlayer p && e.getEntity() instanceof Mob mob) {
      String reason = ignoreReason(p, mob);
      if (reason != null) {
        e.setCanceled(true);
        logIgnore(mob, reason);
      }
    }
  }

  private static String ignoreReason(ServerPlayer p, Mob mob) {
    if (ACTIVE_EXAMS.get(p.getUUID()) != null || BOSS_GAUNTLETS.get(p.getUUID()) != null) {
      return "exam";
    }

    BattleManager.Battle b = battleOf(p);
    if (b != null
        ? b.mob == mob
        : HIDDEN_UNTIL.getOrDefault(p.getUUID(), 0L) <= p.server.getTickCount()) {
      if (BY_MOB.containsKey(mob.getUUID())) {
        return null;
      }

      ResourceLocation type = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
      return wins(p, type) >= maxWins(Tier.forMob(type, mob instanceof Enemy).level)
          ? "feared"
          : null;
    } else {
      return "battle";
    }
  }

  private static void logIgnore(Mob mob, String reason) {
    long tick = mob.getServer() == null ? 0L : mob.getServer().getTickCount();
    if (IGNORE_LOGGED.getOrDefault(mob.getUUID(), -1L) <= tick) {
      IGNORE_LOGGED.put(mob.getUUID(), tick + 100L);
      SpellLearnMod.LOGGER.info(
          "Ignore target mob={} reason={}",
          ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()),
          reason);
    }
  }

  static void forget(ServerPlayer p) {
    for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48.0))) {
      boolean brain =
          m.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)
              && m.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == p;
      if (m.getTarget() == p || brain) {
        String reason = ignoreReason(p, m);
        if (reason != null) {
          m.setTarget(null);
          if (brain) {
            m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
          }

          logIgnore(m, reason);
        }
      }
    }
  }

  @SubscribeEvent
  public static void onTravel(EntityTravelToDimensionEvent e) {
    if (BY_MOB.containsKey(e.getEntity().getUUID())) {
      e.setCanceled(true);
    }
  }

  @SubscribeEvent
  public static void onJoin(EntityJoinLevelEvent e) {
    if (!e.getLevel().isClientSide) {
      if (IeltsExamBooth.isOrphanBoothEntity(e.getEntity())) {
        e.getEntity().discard();
        return;
      }
      if (e.getEntity() instanceof Mob mob) {
        LegacyMigration.migrateMob(mob);
        CompoundTag data = mob.getPersistentData();
        if (data.contains(HAD_NO_AI) && !BY_MOB.containsKey(mob.getUUID())) {
          mob.setNoAi(data.getBoolean(HAD_NO_AI));
          data.remove(HAD_NO_AI);
        }
      }
    }
  }

  @SubscribeEvent
  public static void onServerTick(ServerTickEvent e) {
    if (e.phase == Phase.END) {
      MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
      if (server != null) {
        long tick = server.getTickCount();

        for (BattleManager.Battle b : new ArrayList<>(BY_PLAYER.values())) {
          tickBattle(b, tick);
        }

        tickFear(tick);
        if (tick % 10L == 0L) {
          MOB_READY.values().removeIf(t -> t < tick);
          WINNER_CREEPERS.values().removeIf(t -> t < tick);
          PLAYER_READY.values().removeIf(t -> t < tick);
          HIDDEN_UNTIL.values().removeIf(t -> t < tick);
          IGNORE_LOGGED.values().removeIf(t -> t < tick);
          BUSY_NOTICE.values().removeIf(t -> t < tick);
          expireExams(server, tick);
          expireGauntlets(server, tick);

          for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            forget(p);
          }

          if ((Boolean) Config.AUTO_CHALLENGE.get()) {
            scan(server, tick);
          }
        }

        if (tick % 20L == 5L) {
          taunts(server, tick);
        }
      }
    }
  }

  @SubscribeEvent
  public static void onLogout(PlayerLoggedOutEvent e) {
    BattleManager.Battle b = BY_PLAYER.get(e.getEntity().getUUID());
    if (b != null) {
      abort(b, "logout");
    }

    b = PARTNERS.get(e.getEntity().getUUID());
    if (b != null) {
      abort(b, "partner_logout");
    }

    BattleManager.ActiveExam ex = ACTIVE_EXAMS.remove(e.getEntity().getUUID());
    releaseExamMob(ex);
    BattleManager.BossGauntlet g = BOSS_GAUNTLETS.remove(e.getEntity().getUUID());
    releaseGauntletMob(g);
    IeltsExamBooth.clearById(e.getEntity().getUUID());
    ANCHOR.remove(e.getEntity().getUUID());
    RECENT_MOB_SKILLS.remove(e.getEntity().getUUID());
    LAST_PLAYER_SKILL.remove(e.getEntity().getUUID());
    BUSY_NOTICE.remove(e.getEntity().getUUID());
  }

  @SubscribeEvent
  public static void onDeath(LivingDeathEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      resetPlayer(p, false);
    }
  }

  @SubscribeEvent
  public static void onRespawn(PlayerRespawnEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      resetPlayer(p, false);
    }
  }

  @SubscribeEvent
  public static void onChangedDimension(PlayerChangedDimensionEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      resetPlayer(p, true);
    }
  }

  /**
   * Clears every battle/exam/gauntlet lease for a player. Used on death and stale-state cleanup.
   */
  public static void resetPlayer(ServerPlayer p) {
    resetPlayer(p, true);
  }

  private static void resetPlayer(ServerPlayer p, boolean notify) {
    UUID id = p.getUUID();
    SpellLearnMod.LOGGER.info(
        "Player state reset player={} notify={}", new Object[] {p.getName().getString(), notify});
    BattleManager.Battle b = BY_PLAYER.get(id);
    if (b != null) {
      abort(b, "reset");
    }
    b = PARTNERS.get(id);
    if (b != null) {
      abort(b, "reset");
    }
    releaseExamMob(ACTIVE_EXAMS.remove(id));
    releaseGauntletMob(BOSS_GAUNTLETS.remove(id));
    IeltsExamBooth.clear(p);
    PLAYER_READY.remove(id);
    HIDDEN_UNTIL.remove(id);
    BUSY_NOTICE.remove(id);
    ANCHOR.remove(id);
    if (notify && !p.hasDisconnected()) {
      p.sendSystemMessage(
          Component.literal("[IELTS] State reset: battles and exams cleared.")
              .withStyle(ChatFormatting.GRAY));
    }
  }

  private static BattleManager.Battle battleOf(ServerPlayer p) {
    BattleManager.Battle b = BY_PLAYER.get(p.getUUID());
    return b != null ? b : PARTNERS.get(p.getUUID());
  }

  private static List<ServerPlayer> members(BattleManager.Battle b) {
    return b.team.partner == null ? List.of(b.player) : List.of(b.player, b.team.partner);
  }

  private static Component teamTitle(BattleManager.Battle b) {
    return (Component)
        (b.team.partner == null
            ? playerTitle(b.player)
            : Component.translatableWithFallback(
                "spelllearn.plate.team",
                "%s + %s",
                new Object[] {playerTitle(b.player), playerTitle(b.team.partner)}));
  }

  @SubscribeEvent
  public static void onStopping(ServerStoppingEvent e) {
    for (BattleManager.Battle b : new ArrayList<>(BY_PLAYER.values())) {
      abort(b, "server_stop");
    }

    for (Entry<Mob, BattleManager.Fear> f : FEARED.entrySet()) {
      f.getKey().setNoAi(f.getValue().hadNoAi);
    }

    FEARED.clear();
    for (BattleManager.ActiveExam ex : ACTIVE_EXAMS.values()) {
      releaseExamMob(ex);
    }
    ACTIVE_EXAMS.clear();
    EXAM_MOBS.clear();
    for (BattleManager.BossGauntlet g : BOSS_GAUNTLETS.values()) {
      releaseGauntletMob(g);
    }
    BOSS_GAUNTLETS.clear();
    GAUNTLET_MOBS.clear();
    IeltsExamBooth.clearAll();
    RECENT_MOB_SKILLS.clear();
    LAST_PLAYER_SKILL.clear();
    REVIEW_DEADLINES.clear();
    MOB_READY.clear();
    PLAYER_READY.clear();
    WINNER_CREEPERS.clear();
    HIDDEN_UNTIL.clear();
    TAUNT_READY.clear();
    BUSY_NOTICE.clear();
  }

  static Component playerTitle(ServerPlayer p) {
    String alias = WorldSetup.alias(p);
    return (Component) (alias.isEmpty() ? p.getName() : Component.literal(alias));
  }

  public static String lang(ServerPlayer p) {
    return Lang.of(p.getLanguage());
  }

  private static Progress.Block progress(ResourceLocation type, int tier, String lang) {
    for (String l :
        lang.equals("ru")
            ? List.of("ru")
            : (lang.equals("de") ? List.of("de", "en") : List.of(lang, "ru"))) {
      Progress.Block b = Progress.of(type.toString(), l);
      if (b == null) {
        b = Progress.of("default_" + tier, l);
      }

      if (b != null) {
        return b;
      }
    }

    return null;
  }

  public static void onReport(ServerPlayer player, Net.Report r) {
    BattleManager.Battle b = battleOf(player);
    if (b != null && b.plan.id() == r.id()) {
      if (r.abort().equals("forfeit")) {
        SpellLearnMod.LOGGER.info(
            "Battle forfeit player={} mob={}{}",
            new Object[] {
              player.getName().getString(), b.plan.mobType(), b.team.partner != null ? " duo" : ""
            });
        boolean ieltsForfeit = IeltsBank.isIelts(b.plan);
        boolean isBoss = BOSS_GAUNTLETS.get(player.getUUID()) != null;
        finish(b, 0.0F, b.plan.threshold());
        if (ieltsForfeit) {
          applyForfeitDebuffs(player, b.mob, b.tier.level, isBoss);
        }
      } else if (r.abort().equals("nocontest")) {
        noContest(b);
      } else if (!r.abort().isEmpty()) {
        abort(b, r.abort());
      } else if (b.plan.ai()) {
        AiJudge.Verdict v = VERDICTS.get(b.plan.id());
        if (v != null) {
          finish(b, v.score() / 100.0F, v.mobScore() / 100.0F);
        }
      } else if (b.team.partner != null) {
        duoReport(b, player, Mth.clamp(r.accuracy(), 0.0F, 1.0F));
      } else {
        finish(b, Mth.clamp(r.accuracy(), 0.0F, 1.0F), r.mob());
      }
    }
  }

  private static void scan(MinecraftServer server, long tick) {
    for (ServerPlayer p : server.getPlayerList().getPlayers()) {
      if (p.isAlive()
          && !p.isSpectator()
          && !p.isCreative()
          && !busy(p.getUUID())
          && PLAYER_READY.getOrDefault(p.getUUID(), 0L) <= tick) {
        Mob best = null;
        double bestDist = 36.0;

        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(6.0))) {
          if (m.getTarget() == p
              && m.isAlive()
              && !BY_MOB.containsKey(m.getUUID())
              && !EXAM_MOBS.containsKey(m.getUUID())
              && !GAUNTLET_MOBS.containsKey(m.getUUID())
              && !FEARED.containsKey(m)
              && MOB_READY.getOrDefault(m.getUUID(), 0L) <= tick) {
            double d = m.distanceToSqr(p);
            if (d < bestDist && m.hasLineOfSight(p)) {
              best = m;
              bestDist = d;
            }
          }
        }

        if (best != null) {
          start(p, best, "mob");
        }
      }
    }
  }

  private static void start(ServerPlayer player, Mob mob, String by) {
    if (!SpellLearnMod.LEARNING.raceChosen(player)) {
      return;
    }
    boolean deutsch = "de".equals(SpellLearnMod.LEARNING.examMode(player));
    if (!deutsch && !WorldSetup.done(player)) {
      if (by.equals("player")) {
        WorldSetup.ask(player);
      }
      return;
    }
    ResourceLocation type = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
    int wins = wins(player, type);
    Tier tier = Tier.forMob(type, mob instanceof Enemy);
    int max = maxWins(tier.level);
    if (wins >= max) {
      scare(player, mob, type);
      return;
    }
    if (deutsch) {
      startDeutschExam(player, mob, type, tier);
      return;
    }
    boolean ieltsMode = WorldSetup.ielts(player.server);
    if (ieltsMode) {
      IeltsSkill locked = IeltsSkill.parse(WorldSetup.ieltsSkill(player.server));
      if (locked == null
          && IeltsBossExam.isBossExam(type.toString(), tier.level)
          && !BOSS_GAUNTLETS.contains(player.getUUID())) {
        startBossGauntlet(player, mob, type, tier);
        return;
      }
      IeltsSkill skill = pickIeltsSkill(player, type.toString());
      if (skill != IeltsSkill.SPEAKING) {
        startScreenExam(player, mob, type, tier, skill);
        return;
      }
    }
    startBattleBody(player, mob, type, tier, wins, by, ieltsMode);
  }

  private static String deutschSkillLabel(IeltsSkill skill) {
    if (skill == null) {
      return "Sprechen";
    }
    return switch (skill) {
      case READING -> "Lesen";
      case LISTENING -> "Hören";
      case WRITING -> "Schreiben";
      default -> "Sprechen";
    };
  }

  private static void startDeutschExam(
      ServerPlayer player, Mob mob, ResourceLocation type, Tier tier) {
    int examId = nextId++;
    int targetScore = IeltsBank.targetScore(tier.level);
    var task = SpellLearnMod.LEARNING.nextDeutschTask(player, tier.level);
    String lessonId = task.lessonId() == null ? "" : task.lessonId();
    String stage = task.stage() == null ? "test" : task.stage();
    IeltsSkill skill = IeltsSkill.forMob(type.toString(), "");
    boolean hadNoAi = mob.isNoAi();
    ground(mob);
    if (!GAUNTLET_MOBS.containsKey(mob.getUUID())) {
      mob.getPersistentData().putBoolean(HAD_NO_AI, hadNoAi);
    }
    mob.setNoAi(true);
    mob.getNavigation().stop();
    mob.setDeltaMovement(Vec3.ZERO);
    face(mob, player);
    forget(player);

    BattleManager.ActiveExam exam =
        new BattleManager.ActiveExam(
            examId, mob, type, tier.level, skill, targetScore, hadNoAi, "de", lessonId, stage);
    ACTIVE_EXAMS.put(
        player.getUUID(), exam, player.server.getTickCount(), IeltsExamTimeouts.forSkill(skill));
    EXAM_MOBS.put(mob.getUUID(), exam);
    IeltsExamBooth.spawn(player, mob, deutschSkillLabel(skill), targetScore);
    Net.toPlayer(
        player,
        new Net.IeltsOpenExam(
            examId,
            skill.code,
            mob.getId(),
            mob.getName().getString(),
            tier.level,
            targetScore,
            "de",
            lessonId,
            stage));
    String stageLabel = "lesson".equals(stage) ? "Lektion" : "Test";
    player.sendSystemMessage(
        Component.literal(
                "[Deutsch · "
                    + deutschSkillLabel(skill)
                    + " · "
                    + stageLabel
                    + "] Gegner: "
                    + mob.getName().getString()
                    + " · Ziel "
                    + targetScore
                    + "%")
            .withStyle(ChatFormatting.GOLD));
  }

  private static void startDeutschPracticeExam(ServerPlayer player, IeltsSkill skill) {
    int examId = nextId++;
    int targetScore = 60;
    var task = SpellLearnMod.LEARNING.nextDeutschTask(player, 2);
    String lessonId = task.lessonId() == null ? "" : task.lessonId();
    String stage = task.stage() == null ? "test" : task.stage();
    BattleManager.ActiveExam exam =
        new BattleManager.ActiveExam(
            examId, null, null, 2, skill, targetScore, false, "de", lessonId, stage);
    ACTIVE_EXAMS.put(
        player.getUUID(), exam, player.server.getTickCount(), IeltsExamTimeouts.forSkill(skill));
    Net.toPlayer(
        player,
        new Net.IeltsOpenExam(
            examId, skill.code, -1, "Übungsmodus", 2, targetScore, "de", lessonId, stage));
  }

  private static void startBattleBody(
      ServerPlayer player,
      Mob mob,
      ResourceLocation type,
      Tier tier,
      int wins,
      String by,
      boolean ieltsMode) {
    int max = maxWins(tier.level);
    int stage = Progress.stage(wins, max);
    int beatTier =
        stage >= 2 && tier.level < 5 && BeatInfo.hasTier(tier.level + 1)
            ? tier.level + 1
            : tier.level;
    BeatInfo beat =
        ieltsMode ? (tier.level >= 3 ? BeatInfo.IELTS_P2 : BeatInfo.IELTS_P1) : beat(beatTier);
    String lang = ieltsMode ? "en" : lang(player);
    int meetingNo = wins + 1;
    int lines = tier.lines + 2 * (Math.min(meetingNo, 5) - 1);
    String verseKey;
    List<Integer> numbers = new ArrayList<>();
    List<List<String>> verses = new ArrayList<>();
    List<List<String>> altVerses = new ArrayList<>();
    List<List<String>> words = new ArrayList<>();
    List<List<String>> altWords = new ArrayList<>();
    Verses.Section sec;
    Verses.Section altSec;
    String altLang = Layer.other(lang);
    Layer.Two alias;
    String mobLang;
    String altMobLang;
    Layer.Two intro;
    float threshold;
    IeltsBank.Prompt ieltsPrompt = null;

    if (ieltsMode) {
      List<String> recentIelts = recentIelts(player, tier.level);
      ieltsPrompt =
          IeltsBank.pickForPlan(
              tier.level, IeltsDailyPlan.today().speakingIds(), RANDOM, recentIelts);
      saveRecentIelts(player, tier.level, recentIelts);
      verseKey = IeltsBank.verseKey(tier.level);
      for (int r = 0; r < ieltsPrompt.rounds().size(); r++) {
        IeltsBank.RoundPrompt rp = ieltsPrompt.rounds().get(r);
        numbers.add(r + 1);
        verses.add(rp.lines());
        altVerses.add(rp.lines());
        words.add(rp.targets());
        altWords.add(rp.targets());
      }
      lines = words.isEmpty() ? tier.lines : words.get(0).size();
      sec =
          new Verses.Section(
              verseKey,
              List.of("en"),
              List.of(ieltsPrompt.examiner()),
              List.of(ieltsPrompt.intro()),
              List.of(ieltsPrompt.failLine()),
              List.of(ieltsPrompt.passLine()),
              verses);
      altSec = sec;
      alias = new Layer.Two(ieltsPrompt.examiner(), ieltsPrompt.examiner());
      mobLang = "en";
      altMobLang = "en";
      intro = new Layer.Two(ieltsPrompt.intro(), ieltsPrompt.intro());
      threshold = IeltsBank.targetScore(tier.level) / 100.0F;
    } else {
      BattleManager.Content main = content(type, tier.level, lang, meetingNo);
      BattleManager.Content other = content(type, tier.level, altLang, meetingNo);
      List<List<String>> pool = main.pool();
      verseKey = main.verseKey();
      List<Integer> order = new ArrayList<>();

      for (int i = 0; i < pool.size(); i++) {
        order.add(i);
      }

      if (!main.ordered()) {
        Collections.shuffle(order, RANDOM);
      }

      for (int r = 0; r < tier.rounds; r++) {
        int idx = order.get(r % order.size());
        numbers.add(idx + 1);
        verses.add(pool.get(idx));
        altVerses.add(other.pool().get(idx % other.pool().size()));
      }

      sec = main.sec();
      altSec = other.sec();
      List<String> recent = recentRhymes(player);
      words =
          RhymeBank.forRounds(
              lang,
              tier.level,
              stage,
              tier.rounds,
              lines,
              (Boolean) Config.MAT.get(),
              WorldSetup.easy(player.server),
              RANDOM,
              recent);
      altWords =
          RhymeBank.forRounds(
              altLang,
              tier.level,
              stage,
              tier.rounds,
              lines,
              (Boolean) Config.MAT.get(),
              WorldSetup.easy(player.server),
              RANDOM,
              new ArrayList<>(recent));
      saveRecentRhymes(player, recent);
      alias =
          sec.aliases().isEmpty() ? new Layer.Two("", "") : pick(sec.aliases(), altSec.aliases());
      mobLang = sec.lang().isEmpty() ? "" : sec.lang().get(0);
      altMobLang = altSec.lang().isEmpty() ? "" : altSec.lang().get(0);
      intro =
          Loyalty.line(
              player,
              "intro",
              pick(sec.intro(), altSec.intro()),
              playerTitle(player).getString(),
              RANDOM);
      threshold = (float) Math.min(0.95, tier.threshold + 0.1 * stage);
    }
    int loyalty = Loyalty.get(player);
    float window = (float) (tier.window * (stage == 0 ? 1.0 : (stage == 1 ? 0.85 : 0.7)));
    String judge = WorldSetup.effectiveJudge(player.server);
    if (WorldSetup.ai(WorldSetup.judge(player.server)) && !WorldSetup.ai(judge)) {
      Net.toPlayer(
          player,
          new Net.Notice(
              Component.translatableWithFallback(
                  "spelllearn.ai.lost_key",
                  "Судья-нейросеть выбран, но ключа ai_key нет — баттл судит только ритм."),
              16766554));
    }

    BattlePlan plan =
        new BattlePlan(
            nextId++,
            mob.getId(),
            type.toString(),
            mob.getName(),
            alias.main(),
            mobLang,
            intro.main(),
            tier.level,
            wins + 1,
            max,
            stage,
            beat.id(),
            window,
            threshold,
            verseKey,
            numbers,
            verses,
            words,
            loyalty,
            lang,
            BattlePlan.judgeCode(judge),
            new BattlePlan.Alt(altLang, alias.alt(), altMobLang, altVerses, altWords),
            BattlePlan.Duo.NONE);
    long tick = player.server.getTickCount();
    long length = Math.round(beat.beatTime(plan.endBeat(beat.beatsPerLine())) * 20.0);
    long extraTicks = ieltsPrompt != null ? 7200L : 3600L;
    BattleManager.Battle b =
        new BattleManager.Battle(
            plan,
            player,
            mob,
            tier,
            sec,
            altSec,
            mob.isNoAi(),
            tick + length + extraTicks,
            tick,
            beat,
            new BattleManager.Team());
    BY_PLAYER.put(player.getUUID(), b);
    BY_MOB.put(mob.getUUID(), b);
    if (standing(player)) {
      anchor(player, "start");
    } else {
      SpellLearnMod.LOGGER.info(
          "Battle anchor wait player={} y={} airborne",
          player.getName().getString(),
          fmt(player.getY()));
    }

    ground(mob);
    mob.getPersistentData().putBoolean("spelllearn_had_no_ai", mob.isNoAi());
    mob.setNoAi(true);
    mob.getNavigation().stop();
    mob.setDeltaMovement(Vec3.ZERO);
    face(mob, player);
    forget(player);
    Net.toPlayer(player, new Net.Start(plan));
    say(player, plan, intro);
    if (ieltsPrompt != null) {
      IeltsExamBooth.spawn(player, mob, "Speaking", IeltsBank.targetScore(tier.level));
      sendIeltsPromptCard(player, tier.level, ieltsPrompt);
    }
    SpellLearnMod.LOGGER.info(
        "Battle start mob={} tier={} beat={} by={} id={} stage={} challenge={}/{} verse={}#{} line1=\"{}\" words={} loyalty={} lang={} lines={} judge={}",
        new Object[] {
          type,
          tier.level,
          beat.id(),
          by,
          plan.id(),
          stage,
          wins + 1,
          max,
          verseKey,
          numbers.stream().map(String::valueOf).collect(Collectors.joining("+")),
          verses.get(0).get(0),
          words,
          loyalty,
          lang,
          lines,
          judge
        });
    SpellLearnMod.LOGGER.info(
        "Battle alt id={} lang={} alias=\"{}\" from=\"{}\" line1=\"{}\" words={}",
        new Object[] {
          plan.id(), altLang, alias.alt(), altMobLang, altVerses.get(0).get(0), altWords
        });
    plate(b, tick);
  }

  private static void sendIeltsPromptCard(ServerPlayer player, int tier, IeltsBank.Prompt p) {
    String targetBand = IeltsBank.formatBand(IeltsBank.targetScore(tier));
    player.sendSystemMessage(
        Component.literal(
                "[IELTS "
                    + IeltsBank.partLabel(tier)
                    + " — "
                    + p.topic()
                    + "] Target: Band "
                    + targetBand)
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    for (int r = 0; r < p.rounds().size(); r++) {
      IeltsBank.RoundPrompt rp = p.rounds().get(r);
      String q = String.join(" ", rp.lines());
      String prefix = p.rounds().size() > 1 ? "R" + (r + 1) + ": " : "Q: ";
      player.sendSystemMessage(Component.literal(prefix + q).withStyle(ChatFormatting.WHITE));
      player.sendSystemMessage(
          Component.literal("   Targets: " + String.join(", ", rp.targets()))
              .withStyle(ChatFormatting.AQUA));
    }
  }

  private static BattleManager.Content content(
      ResourceLocation type, int tier, String lang, int meetingNo) {
    Verses.Section base = Verses.forMob(type, tier, lang);
    Progress.Block prog = progress(type, tier, lang);
    Progress.Meeting meeting = prog == null ? null : prog.meeting(meetingNo);
    boolean own = meeting != null && !meeting.verses().isEmpty();
    List<List<String>> pool = own ? meeting.verses() : base.verses();
    Verses.Section sec =
        meeting == null
            ? base
            : new Verses.Section(
                base.key(),
                base.lang(),
                base.aliases(),
                or(meeting.intro(), base.intro()),
                or(meeting.win(), base.win()),
                or(meeting.lose(), base.lose()),
                pool);
    return new BattleManager.Content(
        sec, pool, own ? base.key() + ".e" + meetingNo : base.key(), own);
  }

  private static void tickBattle(BattleManager.Battle b, long tick) {
    ServerPlayer p = b.player;
    Mob mob = b.mob;
    String reason = null;
    if (p.isRemoved() || !p.isAlive()) {
      reason = "death";
    } else if (!mob.isRemoved() && mob.isAlive()) {
      if (p.level() != mob.level() || p.distanceToSqr(mob) > 256.0) {
        reason = "distance";
      } else if (tick > Math.max(b.deadline, REVIEW_DEADLINES.getOrDefault(b.plan.id(), 0L))) {
        reason = "timeout";
      }
    } else {
      reason = "mob_gone";
    }

    ServerPlayer q = b.team.partner;
    if (reason == null && q != null) {
      if ((!q.isRemoved() || q instanceof FakePlayer) && q.isAlive()) {
        if (q.level() != mob.level() || q.distanceToSqr(mob) > 256.0) {
          reason = "partner_distance";
        }
      } else {
        reason = "partner_gone";
      }
    }

    if (reason != null) {
      abort(b, reason);
    } else {
      face(mob, p);
      hold(p);
      if (q != null && !(q instanceof FakePlayer)) {
        hold(q);
      }

      tickTeam(b, tick);
      if ((tick - b.startTick) % 20L == 0L) {
        plate(b, tick);
      }
    }
  }

  private static Component mobTitle(BattlePlan plan) {
    return plan.aliasComponent();
  }

  private static void plate(BattleManager.Battle b, long tick) {
    if (IeltsBank.isIelts(b.plan)) {
      return;
    }
    double seconds = (tick - b.startTick) / 20.0;
    Component them = mobTitle(b.plan);
    ServerPlayer q = b.team.partner;
    BattlePlan view =
        q == null
            ? b.plan
            : b.plan.withDuo(new BattlePlan.Duo(1, playerTitle(q).getString(), q.getId()), 0);
    Plates.show(
        b.plan.id(),
        b.player.serverLevel(),
        Plates.spot(b.player, b.mob),
        members(b),
        Plates.vs(teamTitle(b), them),
        Plates.status(b.plan, b.beat, seconds),
        view,
        playerTitle(b.player).getString(),
        seconds);
  }

  private static void plateOver(
      BattleManager.Battle b, Component status, int outcome, float mine, float rival) {
    if (IeltsBank.isIelts(b.plan)) {
      return;
    }
    Plates.over(
        b.plan.id(),
        b.player.serverLevel(),
        Plates.spot(b.player, b.mob),
        members(b),
        Plates.vs(teamTitle(b), mobTitle(b.plan)),
        status,
        outcome,
        mine,
        rival);
  }

  @SubscribeEvent
  public static void onInteract(EntityInteract e) {
    if (e.getHand() == InteractionHand.MAIN_HAND
        && e.getEntity() instanceof ServerPlayer p
        && e.getTarget() instanceof ServerPlayer a) {
      BattleManager.Battle b = BY_PLAYER.get(a.getUUID());
      if (b != null) {
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
        askDuo(p, b);
      }
    }
  }

  public static boolean askDuo(ServerPlayer p, ServerPlayer a) {
    BattleManager.Battle b = BY_PLAYER.get(a.getUUID());
    if (b == null) {
      return false;
    }

    askDuo(p, b);
    return true;
  }

  private static void askDuo(ServerPlayer p, BattleManager.Battle b) {
    if (p != b.player && p.isAlive() && !busy(p.getUUID())) {
      boolean bot = p instanceof FakePlayer;
      if (!bot && !WorldSetup.done(p)) {
        WorldSetup.ask(p);
      } else {
        BattleManager.Team t = b.team;
        Component a = playerTitle(b.player);
        if (b.plan.playerLines() < 8) {
          Net.toPlayer(
              p,
              new Net.Notice(
                  Component.translatableWithFallback(
                      "spelllearn.duo.short",
                      "У %s короткий ход — вдвоём читают от %s строк",
                      new Object[] {a, 8}),
                  13159642));
        } else if (t.partner == null && t.asking == null) {
          if (p.level() == b.mob.level() && !(p.distanceTo(b.mob) > 16.0)) {
            long tick = p.server.getTickCount();
            long until =
                b.startTick
                    + Math.round(
                        (b.beat.beatTime(b.plan.playerStart(0, b.beat.beatsPerLine())) - 1.0)
                            * 20.0);
            if (tick >= until) {
              SpellLearnMod.LOGGER.info(
                  "Duo late from={} to={} id={}",
                  new Object[] {
                    p.getName().getString(), b.player.getName().getString(), b.plan.id()
                  });
              Net.toPlayer(
                  p,
                  new Net.Notice(
                      Component.translatableWithFallback(
                          "spelllearn.duo.late", "Поздно — ход уже начался"),
                      13159642));
            } else {
              t.asking = p;
              t.askUntil = until;
              SpellLearnMod.LOGGER.info(
                  "Duo request from={} to={} id={}",
                  new Object[] {
                    p.getName().getString(), b.player.getName().getString(), b.plan.id()
                  });
              Net.toPlayer(
                  b.player,
                  new Net.DuoAsk(b.plan.id(), playerTitle(p), (int) ((until - tick) / 20L)));
              Net.toPlayer(
                  p,
                  new Net.Notice(
                      Component.translatableWithFallback(
                          "spelllearn.duo.sent",
                          "Запрос отправлен: ждём, пока %s ответит",
                          new Object[] {a}),
                      13159642));
            }
          }
        } else {
          Net.toPlayer(
              p,
              new Net.Notice(
                  Component.translatableWithFallback(
                      "spelllearn.duo.taken", "%s уже читает не один", new Object[] {a}),
                  13159642));
        }
      }
    }
  }

  public static void onDuoAnswer(ServerPlayer a, int id, boolean accept) {
    BattleManager.Battle b = BY_PLAYER.get(a.getUUID());
    if (b != null && b.plan.id() == id && b.team.asking != null) {
      ServerPlayer p = b.team.asking;
      b.team.asking = null;
      Component who = playerTitle(a);
      if (!accept) {
        SpellLearnMod.LOGGER.info("Duo decline id={}", id);
        Net.toPlayer(
            p,
            new Net.Notice(
                Component.translatableWithFallback(
                    "spelllearn.duo.declined", "%s решил читать один", new Object[] {who}),
                13159642));
      } else {
        long tick = a.server.getTickCount();
        if (tick < b.team.askUntil
            && p.isAlive()
            && !busy(p.getUUID())
            && p.level() == b.mob.level()
            && !(p.distanceTo(b.mob) > 16.0)) {
          SpellLearnMod.LOGGER.info("Duo accept id={}", id);
          startDuo(b, p, tick);
        } else {
          SpellLearnMod.LOGGER.info("Duo expired id={} late", id);
          Net.toPlayer(
              p,
              new Net.Notice(
                  Component.translatableWithFallback(
                      "spelllearn.duo.late", "Поздно — ход уже начался"),
                  13159642));
        }
      }
    }
  }

  private static void startDuo(BattleManager.Battle b, ServerPlayer p, long tick) {
    BattleManager.Team t = b.team;
    String langA = b.plan.lang();
    String langB = lang(p);
    List<String> recentB = recentRhymes(p);
    List<List<String>> wordsB =
        RhymeBank.forRounds(
            langB,
            b.tier.level,
            b.plan.stage(),
            b.plan.rounds(),
            b.plan.playerLines(),
            (Boolean) Config.MAT.get(),
            WorldSetup.easy(p.server),
            RANDOM,
            recentB);
    saveRecentRhymes(p, recentB);
    List<List<String>> words = mixedWords(b.plan.words(), wordsB);
    BattlePlan.Duo forA = new BattlePlan.Duo(1, playerTitle(p).getString(), p.getId());
    BattlePlan.Duo forB =
        new BattlePlan.Duo(2, playerTitle(b.player).getString(), b.player.getId());
    BattlePlan.Alt altA =
        new BattlePlan.Alt(
            langB,
            b.plan.alt().mobAlias(),
            b.plan.alt().mobLang(),
            b.plan.alt().verses(),
            b.plan.alt().words());
    BattlePlan.Alt altB =
        new BattlePlan.Alt(
            langA,
            b.plan.alt().mobAlias(),
            b.plan.alt().mobLang(),
            b.plan.alt().verses(),
            b.plan.alt().words());
    BattlePlan judgePlan = b.plan.withDuo(forA, b.plan.loyalty(), langA, words, altA);
    BattlePlan planB = b.plan.withDuo(forB, Loyalty.get(p), langB, words, altB);
    t.partner = p;
    t.judgePlan = judgePlan;
    PARTNERS.put(p.getUUID(), b);
    if (!(p instanceof FakePlayer)) {
      if (standing(p)) {
        anchor(p, "duo");
      }

      forget(p);
    }

    float joinAt = (float) (tick - b.startTick) / 20.0F;
    Net.toPlayer(b.player, new Net.DuoJoin(b.plan.id(), forA, judgePlan));
    Net.toPlayer(p, new Net.DuoStart(planB, joinAt));
    SpellLearnMod.LOGGER.info(
        "Duo start id={} a={} b={} langA={} langB={} split={} at={}s",
        new Object[] {
          b.plan.id(),
          b.player.getName().getString(),
          p.getName().getString(),
          langA,
          langB,
          BattlePlan.split(b.plan.playerLines()),
          String.format(Locale.ROOT, "%.2f", joinAt)
        });
    plate(b, tick);
  }

  private static List<List<String>> mixedWords(
      List<List<String>> first, List<List<String>> second) {
    List<List<String>> out = new ArrayList<>();

    for (int r = 0; r < first.size(); r++) {
      List<String> row = new ArrayList<>();
      for (int i = 0; i < first.get(r).size(); i++) {
        row.add(BattlePlan.byFirst(i) ? first.get(r).get(i) : second.get(r).get(i));
      }
      out.add(row);
    }

    return out;
  }

  private static void tickTeam(BattleManager.Battle b, long tick) {
    BattleManager.Team t = b.team;
    if (t.asking != null && tick >= t.askUntil) {
      SpellLearnMod.LOGGER.info("Duo expired id={}", b.plan.id());
      Net.toPlayer(
          t.asking,
          new Net.Notice(
              Component.translatableWithFallback(
                  "spelllearn.duo.no_answer",
                  "%s не ответил — ход уже начался",
                  new Object[] {playerTitle(b.player)}),
              13159642));
      t.asking = null;
    }

    if (t.partner != null) {
      if (!b.plan.ai() && t.firstReport != 0L && tick > t.firstReport + 300L) {
        SpellLearnMod.LOGGER.info(
            "Duo report missing id={} a={} b={}",
            new Object[] {b.plan.id(), t.accA != null, t.accB != null});
        if (t.accA == null) {
          t.accA = 0.0F;
        }

        if (t.accB == null) {
          t.accB = 0.0F;
        }

        duoFinish(b);
      } else if (b.plan.ai() && !t.asked && t.firstTake != 0L && tick > t.firstTake + 300L) {
        SpellLearnMod.LOGGER.info(
            "Duo audio missing id={} a={} b={}",
            new Object[] {b.plan.id(), t.takeA != null, t.takeB != null});
        judgeDuo(b);
      } else {
        if (t.partner instanceof FakePlayer bot && !t.botSent && tick > b.deadline - 3600L + 40L) {
          t.botSent = true;
          if (!b.plan.ai()) {
            duoReport(b, bot, duoBotAccuracy);
          } else {
            float[] starts = new float[b.plan.rounds() * b.plan.playerLines()];
            Arrays.fill(starts, 0.0F / 0.0F);
            SpellLearnMod.LOGGER.info("Duo bot audio sent id={}", b.plan.id());
            duoTake(b, bot, new ServerJudge.Take(new byte[30000], starts, 0.0F));
          }
        }
      }
    }
  }

  private static void duoReport(BattleManager.Battle b, ServerPlayer from, float acc) {
    BattleManager.Team t = b.team;
    if (from == t.partner) {
      t.accB = acc;
    } else {
      t.accA = acc;
    }

    if (t.firstReport == 0L) {
      t.firstReport = from.server.getTickCount();
    }

    SpellLearnMod.LOGGER.info(
        "Duo report player={} accuracy={} id={}",
        new Object[] {
          from.getName().getString(), String.format(Locale.ROOT, "%.2f", acc), b.plan.id()
        });
    if (t.accA != null && t.accB != null) {
      duoFinish(b);
    }
  }

  private static void duoFinish(BattleManager.Battle b) {
    BattleManager.Team t = b.team;
    int per = b.plan.playerLines();
    int nA = 0;

    for (int i = 0; i < per; i++) {
      if (BattlePlan.byFirst(i)) {
        nA++;
      }
    }

    float acc = (t.accA * nA + t.accB * (per - nA)) / Math.max(1, per);
    finish(b, acc, b.plan.threshold());
  }

  private static void duoTake(BattleManager.Battle b, ServerPlayer p, ServerJudge.Take take) {
    BattleManager.Team t = b.team;
    if (p == t.partner) {
      t.takeB = take;
    } else {
      t.takeA = take;
    }

    if (t.firstTake == 0L) {
      t.firstTake = p.server.getTickCount();
    }

    SpellLearnMod.LOGGER.info(
        "Duo audio from={} bytes={} voiced={}s id={}",
        new Object[] {
          p.getName().getString(),
          take.pcm().length,
          String.format(Locale.ROOT, "%.1f", take.voiced()),
          b.plan.id()
        });
    if (t.takeA != null && t.takeB != null && !t.asked) {
      judgeDuo(b);
    }
  }

  private static void judgeDuo(BattleManager.Battle b) {
    BattleManager.Team t = b.team;
    t.asked = true;
    BattlePlan plan = t.judgePlan != null ? t.judgePlan : b.plan;
    int n = plan.rounds() * plan.playerLines();
    float[] none = new float[n];
    Arrays.fill(none, 0.0F / 0.0F);
    ServerJudge.Take ta =
        t.takeA != null ? t.takeA : new ServerJudge.Take(new byte[32000], none, 0.0F);
    ServerJudge.Take tb =
        t.takeB != null ? t.takeB : new ServerJudge.Take(new byte[32000], none, 0.0F);
    Round round = ServerJudge.playerRound(plan, b.beat);
    float voiced = ta.voiced() + tb.voiced();
    SpellLearnMod.LOGGER.info("AI judge thinking id={} duo", b.plan.id());
    CompletableFuture<AiJudge.Verdict> ask;
    if (voiced < ServerJudge.SILENCE_SECONDS) {
      SpellLearnMod.LOGGER.info(
          "AI judge skipped: silence voiced={}s duo", String.format(Locale.ROOT, "%.1f", voiced));
      ask =
          CompletableFuture.completedFuture(
              AiJudge.silence(plan.lang(), round.lines.size(), RandomSource.create()));
    } else {
      byte[] wa = ta.wav();
      byte[] wb = tb.wav();
      AiJudge.Pair pair =
          new AiJudge.Pair(
              playerTitle(b.player).getString(),
              playerTitle(t.partner).getString(),
              ta.starts(),
              tb.starts(),
              (wa.length - 44) / 32000.0F,
              (wb.length - 44) / 32000.0F);
      ask = AiJudge.judgeDuo(plan, round, wa, wb, pair, plan.judgeMode());
    }

    deliver(b, ask);
  }

  private static void deliver(BattleManager.Battle b, CompletableFuture<AiJudge.Verdict> ask) {
    int id = b.plan.id();
    MinecraftServer server = b.player.server;
    ask.whenComplete(
        (v, err) ->
            server.execute(
                () -> {
                  if (BY_PLAYER.get(b.player.getUUID()) != b) {
                    SpellLearnMod.LOGGER.info("AI judge late verdict ignored id={}", id);
                  } else {
                    if (v != null) {
                      VERDICTS.put(id, v);
                    }

                    Throwable cause = err != null && err.getCause() != null ? err.getCause() : err;
                    String error =
                        v != null ? "" : (cause == null ? "?" : String.valueOf(cause.getMessage()));

                    for (ServerPlayer q : members(b)) {
                      Net.toPlayer(q, new Net.JudgeVerdict(id, v, error));
                    }
                  }
                }));
  }

  static void onTake(ServerPlayer p, int id, ServerJudge.Take t) {
    BattleManager.Battle b = battleOf(p);
    if (b != null && b.plan.id() == id && b.plan.ai()) {
      if (b.team.partner != null) {
        duoTake(b, p, t);
      } else {
        Round round = ServerJudge.playerRound(b.plan, b.beat);
        CompletableFuture<AiJudge.Verdict> ask;
        if (t.silent()) {
          SpellLearnMod.LOGGER.info(
              "AI judge skipped: silence voiced={}s",
              String.format(Locale.ROOT, "%.1f", t.voiced()));
          ask =
              CompletableFuture.completedFuture(
                  AiJudge.silence(b.plan.lang(), round.lines.size(), RandomSource.create()));
        } else {
          ask =
              AiJudge.judge(
                  b.plan, round, t.wav(), t.starts(), WorldSetup.alias(p), b.plan.judgeMode());
        }

        MinecraftServer server = p.server;
        ask.whenComplete(
            (v, err) ->
                server.execute(
                    () -> {
                      if (BY_PLAYER.get(p.getUUID()) != b) {
                        SpellLearnMod.LOGGER.info("AI judge late verdict ignored id={}", id);
                      } else {
                        if (v != null) {
                          VERDICTS.put(id, v);
                          if (IeltsBank.isIelts(b.plan)) {
                            REVIEW_DEADLINES.put(id, server.getTickCount() + 20L * 600L);
                            IeltsMistakeTracker.recordSession(
                                p.getUUID().toString(),
                                p.getName().getString(),
                                "speaking",
                                IeltsBank.partLabel(b.plan.tier()),
                                v.score(),
                                v.mistakes());
                          }
                        }

                        Throwable cause =
                            err != null && err.getCause() != null ? err.getCause() : err;
                        Net.toPlayer(
                            p,
                            new Net.JudgeVerdict(
                                id,
                                v,
                                v != null
                                    ? ""
                                    : (cause == null ? "?" : String.valueOf(cause.getMessage()))));
                      }
                    }));
      }
    }
  }

  static boolean standing(ServerPlayer p) {
    return p.isInWater()
        || p.isInLava()
        || p.getAbilities().flying
        || p.isPassenger()
        || p.onClimbable()
        || !p.level().noCollision(p, p.getBoundingBox().move(0.0, -0.05, 0.0));
  }

  static void anchor(ServerPlayer p, String at) {
    ANCHOR.put(p.getUUID(), p.position());
    SpellLearnMod.LOGGER.info(
        "Battle anchor player={} y={} at={}",
        new Object[] {p.getName().getString(), fmt(p.getY()), at});
  }

  static void hold(ServerPlayer p) {
    Vec3 a = ANCHOR.get(p.getUUID());
    if (a == null) {
      if (standing(p)) {
        anchor(p, "landing");
      }
    } else if (!standing(p) && p.getY() < a.y - 0.5) {
      ANCHOR.remove(p.getUUID());
      SpellLearnMod.LOGGER.info(
          "Battle anchor wait player={} y={} falling", p.getName().getString(), fmt(p.getY()));
    } else if (!(p.position().distanceToSqr(a) < 0.25)) {
      SpellLearnMod.LOGGER.info(
          "Battle hold player={} drift={}",
          p.getName().getString(),
          String.format(Locale.ROOT, "%.2f", p.position().distanceTo(a)));
      p.setDeltaMovement(Vec3.ZERO);
      p.connection.teleport(a.x, a.y, a.z, p.getYRot(), p.getXRot());
    }
  }

  private static void ground(Mob mob) {
    if (!mob.isNoAi()
        && !mob.onGround()
        && !mob.isInWater()
        && !mob.isInLava()
        && !mob.isPassenger()
        && !mob.onClimbable()
        && !flies(mob)) {
      Vec3 from = mob.position();
      BlockHitResult hit =
          mob.level()
              .clip(
                  new ClipContext(
                      from, from.subtract(0.0, 64.0, 0.0), Block.COLLIDER, Fluid.ANY, mob));
      if (hit.getType() != Type.MISS) {
        mob.teleportTo(from.x, hit.getLocation().y, from.z);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.resetFallDistance();
        SpellLearnMod.LOGGER.info(
            "Battle mob ground mob={} from={} to={}",
            new Object[] {
              ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()), fmt(from.y), fmt(mob.getY())
            });
      }
    }
  }

  private static boolean flies(Mob mob) {
    return mob.isNoGravity()
        || mob instanceof FlyingMob
        || mob instanceof FlyingAnimal
        || mob instanceof Bat
        || mob instanceof Blaze
        || mob instanceof Vex
        || mob instanceof EnderDragon
        || mob instanceof WitherBoss
        || mob.getNavigation() instanceof FlyingPathNavigation;
  }

  public static boolean busy(UUID player) {
    return BY_PLAYER.containsKey(player)
        || PARTNERS.containsKey(player)
        || ACTIVE_EXAMS.contains(player)
        || BOSS_GAUNTLETS.contains(player);
  }

  static int newId() {
    return nextId++;
  }

  static BeatInfo beat(int tier) {
    BeatInfo beat = BeatInfo.forTier(tier, lastBeat, RANDOM);
    lastBeat = beat.id();
    return beat;
  }

  static void releasePlayer(ServerPlayer p) {
    ANCHOR.remove(p.getUUID());
    IeltsExamBooth.clear(p);
    long tick = p.server.getTickCount();
    PLAYER_READY.put(p.getUUID(), tick + 100L);
    HIDDEN_UNTIL.put(p.getUUID(), tick + 60L);
  }

  static long readyIn(ServerPlayer p) {
    return PLAYER_READY.getOrDefault(p.getUUID(), 0L) - p.server.getTickCount();
  }

  static String fmt(double v) {
    return String.format(Locale.ROOT, "%.2f", v);
  }

  private static void face(Mob mob, Player p) {
    double dx = p.getX() - mob.getX();
    double dz = p.getZ() - mob.getZ();
    double dy = p.getEyeY() - mob.getEyeY();
    float yaw = (float) (Mth.atan2(dz, dx) * 57.29577951308232) - 90.0F;
    if (mob instanceof EnderDragon) {
      yaw += 180.0F;
    }

    float pitch = (float) (-(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 57.29577951308232));
    mob.setYRot(yaw);
    mob.setYHeadRot(yaw);
    mob.setYBodyRot(yaw);
    mob.setXRot(pitch);
  }

  private static void release(BattleManager.Battle b) {
    VERDICTS.remove(b.plan.id());
    REVIEW_DEADLINES.remove(b.plan.id());
    BY_PLAYER.remove(b.player.getUUID());
    BY_MOB.remove(b.mob.getUUID());
    ANCHOR.remove(b.player.getUUID());
    IeltsExamBooth.clear(b.player);
    b.mob.setNoAi(b.hadNoAi);
    b.mob.getPersistentData().remove("spelllearn_had_no_ai");
    long tick = b.player.server.getTickCount();
    MOB_READY.put(b.mob.getUUID(), tick + 600L);
    PLAYER_READY.put(b.player.getUUID(), tick + 100L);
    HIDDEN_UNTIL.put(b.player.getUUID(), tick + 60L);
    ServerPlayer q = b.team.partner;
    if (q != null) {
      PARTNERS.remove(q.getUUID());
      ANCHOR.remove(q.getUUID());
      PLAYER_READY.put(q.getUUID(), tick + 100L);
      HIDDEN_UNTIL.put(q.getUUID(), tick + 60L);
    }
  }

  private static void expireExams(MinecraftServer server, long tick) {
    for (ExpiringMap.Expired<UUID, BattleManager.ActiveExam> expired :
        ACTIVE_EXAMS.removeExpired(tick)) {
      UUID id = expired.key();
      BattleManager.ActiveExam ex = expired.value();
      SpellLearnMod.LOGGER.warn(
          "IELTS exam expired player={} examId={} skill={}",
          new Object[] {id, ex.examId, ex.skill});
      releaseExamMob(ex);
      ServerPlayer p = server.getPlayerList().getPlayer(id);
      if (p == null) {
        continue;
      }
      BossGauntlet g = BOSS_GAUNTLETS.get(id);
      if (g != null && g.mob == ex.mob) {
        abortBossGauntlet(p, g, "Exam timed out — released");
      } else {
        releasePlayer(p);
        if (!p.hasDisconnected()) {
          p.sendSystemMessage(
              Component.literal("[IELTS] Exam timed out — released.")
                  .withStyle(ChatFormatting.GRAY));
        }
      }
    }
  }

  private static void expireGauntlets(MinecraftServer server, long tick) {
    for (ExpiringMap.Expired<UUID, BattleManager.BossGauntlet> expired :
        BOSS_GAUNTLETS.removeExpired(tick)) {
      ServerPlayer p = server.getPlayerList().getPlayer(expired.key());
      SpellLearnMod.LOGGER.warn(
          "IELTS boss exam expired player={} label={}",
          new Object[] {expired.key(), expired.value().label});
      if (p == null) {
        releaseGauntletMob(expired.value());
      } else {
        abortBossGauntlet(p, expired.value(), "Boss exam timed out — released");
      }
    }
  }

  private static void releaseExamMob(BattleManager.ActiveExam ex) {
    if (ex != null && ex.mob != null) {
      EXAM_MOBS.remove(ex.mob.getUUID());
      ex.mob.setNoAi(ex.hadNoAi);
      ex.mob.getPersistentData().remove(HAD_NO_AI);
    }
  }

  private static void releaseGauntletMob(BattleManager.BossGauntlet g) {
    if (g != null && g.mob != null) {
      GAUNTLET_MOBS.remove(g.mob.getUUID());
      g.mob.setNoAi(g.hadNoAi);
      g.mob.getPersistentData().remove(HAD_NO_AI);
    }
  }

  private static void finish(BattleManager.Battle b, float accuracy, float mobAccuracy) {
    boolean judged = VERDICTS.containsKey(b.plan.id());
    release(b);
    ServerPlayer p = b.player;
    Mob mob = b.mob;
    float rival = Mth.clamp(mobAccuracy, 0.0F, 1.0F);
    boolean win = accuracy >= rival - 1.0E-4;
    SpellLearnMod.LOGGER.info(
        "Battle result accuracy={} win={} mob={}",
        new Object[] {
          String.format(Locale.ROOT, "%.2f", accuracy),
          win,
          String.format(Locale.ROOT, "%.2f", rival)
        });
    int margin = Loyalty.forMargin(Round.degrees(accuracy) - Round.degrees(rival), b.tier.level);
    BossGauntlet gauntlet = BOSS_GAUNTLETS.get(p.getUUID());
    if (gauntlet != null && gauntlet.mob == mob && IeltsBank.isIelts(b.plan)) {
      int band = IeltsBank.roundToHalfBandScore(Math.round(accuracy * 100.0F));
      Net.toPlayer(
          p, new Net.End(b.plan.id(), band >= gauntlet.targetOverall ? 1 : 2, accuracy, rival, ""));
      recordSkillBand(p, IeltsSkill.SPEAKING, band);
      onGauntletStageComplete(p, gauntlet, IeltsSkill.SPEAKING, band);
      return;
    }
    boolean ielts = IeltsBank.isIelts(b.plan);
    Layer.Two line =
        ielts
            ? new Layer.Two("", "")
            : (win
                ? pick(b.lines.lose(), b.altLines.lose())
                : Loyalty.line(
                    p,
                    "win",
                    pick(b.lines.win(), b.altLines.win()),
                    playerTitle(p).getString(),
                    RANDOM));
    List<ServerPlayer> team = members(b);

    for (ServerPlayer q : team) {
      Net.toPlayer(q, new Net.End(b.plan.id(), win ? 1 : 2, accuracy, rival, line.main()));
    }

    Component me = playerTitle(p);
    Component them = b.plan.mobTitle();
    plateOver(b, Plates.won(win ? teamTitle(b) : mobTitle(b.plan)), win ? 1 : 2, accuracy, rival);
    if (b.team.partner != null) {
      SpellLearnMod.LOGGER.info(
          "Duo result id={} accuracy={} mob={} win={} a={} b={}",
          new Object[] {
            b.plan.id(),
            String.format(Locale.ROOT, "%.2f", accuracy),
            String.format(Locale.ROOT, "%.2f", rival),
            win,
            p.getName().getString(),
            b.team.partner.getName().getString()
          });
    }

    if (win) {
      if (!ielts) {
        say(p, b.plan, line);
      }
      Vec3 spot = mob.position();
      BattleDamage shame = BattleDamage.shame(p, me);
      if (mob instanceof TamableAnimal pet) {
        pet.setOwnerUUID(null);
      }

      boolean killed = mob.hurt(shame, 1000000.0F);
      SpellLearnMod.LOGGER.info("Battle win: {} dead={}", b.plan.mobType(), killed);
      ResourceLocation type = new ResourceLocation(b.plan.mobType());

      for (ServerPlayer q : team) {
        if (q != p) {
          int own = wins(q, type) + 1;
          boolean counted = b.plan.challenge() >= own;
          SpellLearnMod.LOGGER.info(
              "Duo progress player={} counted={} battle={} own={}",
              new Object[] {q.getName().getString(), counted, b.plan.challenge(), own});
          if (!counted) {
            Net.toPlayer(
                q,
                new Net.Notice(
                    own > maxWins(b.tier.level)
                        ? Component.translatableWithFallback(
                            "spelllearn.duo.progress.feared",
                            "Для тебя победа не засчитана: этот вид тебя и так боится")
                        : Component.translatableWithFallback(
                            "spelllearn.duo.progress.skip",
                            "Для тебя победа не засчитана: у тебя уже %s-я встреча с этим видом",
                            new Object[] {own}),
                    13159642));
            continue;
          }
        }

        countWin(q, type, b.plan.mobName(), b.tier.level);
        if (ielts) {
          int band = IeltsBank.roundToHalfBandScore(Math.round(accuracy * 100.0F));
          recordSkillBand(q, IeltsSkill.SPEAKING, band);
          IeltsMistakeTracker.recordExamHistory(
              q.getUUID().toString(),
              q.getName().getString(),
              "Speaking",
              IeltsBank.partLabel(b.tier.level),
              band,
              IeltsBank.targetScore(b.tier.level),
              true,
              mob.getName().getString(),
              "en");
        }
      }

      if (!ielts) {
        float chill = Round.chill(accuracy);
        if (chill >= 0.0F && (Boolean) Config.COLD_SNOW.get()) {
          boolean zero = accuracy >= 0.9799000190734863;
          ColdSnow.Result snow =
              ColdSnow.cover(
                  (ServerLevel) mob.level(), BlockPos.containing(spot), RANDOM, chill, zero);
          SpellLearnMod.LOGGER.info(
              "Cold finale snow={} spikes={} zero={} deg={} power={} at=mob",
              new Object[] {
                snow.snow(),
                snow.spikes(),
                zero,
                Round.degrees(accuracy),
                String.format(Locale.ROOT, "%.2f", chill)
              });
        }

        for (ServerPlayer q : team) {
          int before = Loyalty.get(q);
          Loyalty.add(q, margin, "win");
          sendLoyalty(q, b.plan.id(), before);
        }
      }
    } else {
      if (!ielts) {
        say(p, b.plan, line);
      }

      for (ServerPlayer q : team) {
        int before = Loyalty.get(q);
        float factor = !ielts && Config.LOYALTY_ENABLED.get() ? Loyalty.damageFactor(before) : 1.0F;
        float damage = b.tier.level >= 5 ? 1000000.0F : 3.0F * b.tier.level * factor;
        SpellLearnMod.LOGGER.info(
            "Battle lose base={} loyalty={} factor={}",
            new Object[] {3.0F * b.tier.level, before, String.format(Locale.ROOT, "%.2f", factor)});
        if (!ielts) {
          Loyalty.add(q, -margin, "lose");
          sendLoyalty(q, b.plan.id(), before);
        }
        if (!(q instanceof FakePlayer)) {
          q.hurt(BattleDamage.roast(mob, them, playerTitle(q)), damage);
          SpellLearnMod.LOGGER.info("Battle lose damage={} health={}", damage, q.getHealth());
        }
        if (ielts) {
          int band = IeltsBank.roundToHalfBandScore(Math.round(accuracy * 100.0F));
          recordSkillBand(q, IeltsSkill.SPEAKING, band);
          IeltsMistakeTracker.recordExamHistory(
              q.getUUID().toString(),
              q.getName().getString(),
              "Speaking",
              IeltsBank.partLabel(b.tier.level),
              band,
              IeltsBank.targetScore(b.tier.level),
              false,
              mob.getName().getString(),
              "en");
        }
      }

      float chill = judged ? Round.chill(rival) : -1.0F;
      if (!ielts && chill >= 0.0F && (Boolean) Config.COLD_SNOW.get()) {
        for (ServerPlayer q : team) {
          if (!(q instanceof FakePlayer)) {
            ColdSnow.Result snow =
                ColdSnow.cover(q.serverLevel(), q.blockPosition(), RANDOM, chill, false);
            SpellLearnMod.LOGGER.info(
                "Cold finale snow={} spikes={} zero=false deg={} power={} at=player",
                new Object[] {
                  snow.snow(),
                  snow.spikes(),
                  Round.degrees(rival),
                  String.format(Locale.ROOT, "%.2f", chill)
                });
          }
        }
      }

      if (mob instanceof Creeper creeper) {
        WINNER_CREEPERS.put(creeper.getUUID(), p.server.getTickCount() + 200L);
        creeper.ignite();
      }
    }
  }

  private static void abort(BattleManager.Battle b, String reason) {
    release(b);
    SpellLearnMod.LOGGER.info("Battle aborted reason={}", reason);
    BossGauntlet g = BOSS_GAUNTLETS.get(b.player.getUUID());
    boolean bossGauntlet = g != null && g.mob == b.mob;
    if (bossGauntlet) {
      abortBossGauntlet(b.player, g, "Exam aborted (" + reason + ")");
    }
    if (IeltsBank.isIelts(b.plan) && IeltsCancelPenalty.shouldPunishAbortReason(reason)) {
      applyCancelPenalty(b.player, b.mob, b.tier.level, bossGauntlet);
    }
    if (!reason.equals("server_stop")) {
      plateOver(b, Plates.aborted(), 0, 0.0F, 0.0F);
    }

    if (!reason.equals("server_stop")) {
      Component msg =
          switch (reason) {
            case "partner_gone", "partner_logout", "partner_distance" ->
                Component.translatableWithFallback(
                    "spelllearn.battle.abort.partner", "Баттл прерван: напарник ушёл.");
            case "distance" ->
                Component.translatableWithFallback(
                    "spelllearn.battle.abort.distance", "Баттл прерван: ты ушёл слишком далеко.");
            case "mob_gone" ->
                Component.translatableWithFallback(
                    "spelllearn.battle.abort.mob", "Баттл прерван: соперник пропал.");
            case "stop" ->
                Component.translatableWithFallback(
                    "spelllearn.battle.abort.stop", "Баттл остановлен.");
            case "timeout" ->
                Component.translatableWithFallback(
                    "spelllearn.battle.abort.timeout", "Баттл прерван: результат так и не пришёл.");
            default ->
                Component.translatableWithFallback(
                    "spelllearn.battle.abort", "Баттл отменён без итога.");
          };

      for (ServerPlayer q : members(b)) {
        if (!q.hasDisconnected()
            && !(q instanceof FakePlayer)
            && (q != b.player || !reason.equals("logout"))
            && (q != b.team.partner || !reason.equals("partner_logout"))) {
          Net.toPlayer(q, new Net.End(b.plan.id(), 0, 0.0F, 0.0F, ""));
          Net.toPlayer(q, new Net.Notice(msg, 13159642));
        }
      }
    }
  }

  private static void noContest(BattleManager.Battle b) {
    release(b);
    SpellLearnMod.LOGGER.info(
        "Battle no contest id={} mob={} reason=judge", b.plan.id(), b.plan.mobType());
    BossGauntlet g = BOSS_GAUNTLETS.get(b.player.getUUID());
    if (g != null && g.mob == b.mob) {
      abortBossGauntlet(b.player, g, "Speaking judge timed out — exam paused.");
    }
    plateOver(b, Plates.noContest(), 3, 0.0F, 0.0F);

    for (ServerPlayer q : members(b)) {
      if (!q.hasDisconnected()) {
        Net.toPlayer(q, new Net.End(b.plan.id(), 3, 0.0F, b.plan.threshold(), ""));
      }
    }
  }

  private static List<String> or(List<String> own, List<String> fallback) {
    return own.isEmpty() ? fallback : own;
  }

  private static String ieltsRecentKey(int tier) {
    return "spelllearn_ielts_recent_" + Math.max(1, Math.min(5, tier));
  }

  private static List<String> recentIelts(ServerPlayer p, int tier) {
    LegacyMigration.migratePlayer(p);
    ListTag tag =
        p.getPersistentData().getCompound("PlayerPersisted").getList(ieltsRecentKey(tier), 8);
    List<String> out = new ArrayList<>();
    for (int i = 0; i < tag.size(); i++) {
      String id = tag.getString(i);
      if (!id.isBlank()) {
        out.add(id);
      }
    }
    return out;
  }

  private static void saveRecentIelts(ServerPlayer p, int tier, List<String> recent) {
    LegacyMigration.migratePlayer(p);
    ListTag tag = new ListTag();
    int from = Math.max(0, recent.size() - 8);
    for (int i = from; i < recent.size(); i++) {
      tag.add(StringTag.valueOf(recent.get(i)));
    }
    CompoundTag persisted = p.getPersistentData().getCompound("PlayerPersisted");
    persisted.put(ieltsRecentKey(tier), tag);
    p.getPersistentData().put("PlayerPersisted", persisted);
  }

  static List<String> recentRhymes(ServerPlayer p) {
    LegacyMigration.migratePlayer(p);
    ListTag tag =
        p.getPersistentData().getCompound("PlayerPersisted").getList("spelllearn_rhymes", 8);
    List<String> out = new ArrayList<>();

    for (int i = 0; i < tag.size(); i++) {
      out.add(tag.getString(i));
    }

    return out;
  }

  static void saveRecentRhymes(ServerPlayer p, List<String> recent) {
    LegacyMigration.migratePlayer(p);
    ListTag tag = new ListTag();

    for (String k : recent.subList(Math.max(0, recent.size() - 60), recent.size())) {
      tag.add(StringTag.valueOf(k));
    }

    CompoundTag persisted = p.getPersistentData().getCompound("PlayerPersisted");
    persisted.put("spelllearn_rhymes", tag);
    p.getPersistentData().put("PlayerPersisted", persisted);
  }

  private static CompoundTag winsTag(ServerPlayer p) {
    LegacyMigration.migratePlayer(p);
    CompoundTag persisted = p.getPersistentData().getCompound("PlayerPersisted");
    CompoundTag wins = persisted.getCompound("spelllearn_wins");
    persisted.put("spelllearn_wins", wins);
    p.getPersistentData().put("PlayerPersisted", persisted);
    return wins;
  }

  private static int wins(ServerPlayer p, ResourceLocation type) {
    return winsTag(p).getInt(type.toString());
  }

  public static void setWins(ServerPlayer p, ResourceLocation type, int n) {
    winsTag(p).putInt(type.toString(), n);
  }

  private static int maxWins(int tier) {
    return Progress.maxWins(tier, (Integer) Config.PROGRESSION_WINS.get());
  }

  private static void countWin(ServerPlayer p, ResourceLocation type, Component name, int tier) {
    CompoundTag tag = winsTag(p);
    int n = tag.getInt(type.toString()) + 1;
    tag.putInt(type.toString(), n);
    int max = maxWins(tier);
    SpellLearnMod.LOGGER.info("Progress {} wins={}/{}", new Object[] {type, n, max});
    if (n == max) {
      boolean ieltsMode = WorldSetup.ielts(p.server);
      Net.toPlayer(
          p,
          new Net.Notice(
              ieltsMode
                  ? Component.literal("All IELTS exams mastered for «" + name.getString() + "»!")
                  : Component.translatableWithFallback(
                      "spelllearn.progress.feared",
                      "Все IELTS экзамены для вида «%s» пройдены!",
                      new Object[] {name}),
              16766554));
    }
  }

  private static void scare(ServerPlayer player, Mob mob, ResourceLocation type) {
    int level = Tier.forMob(type, mob instanceof Enemy).level;
    boolean ieltsMode = WorldSetup.ielts(player.server);
    Component who;
    Component text;
    if (ieltsMode) {
      who = mob.getName();
      text =
          Component.literal(
              "Band 7.0+ mastered! You already passed all IELTS exams with my species.");
    } else {
      String lang = lang(player);
      Progress.Block prog = progress(type, level, lang);
      Progress.Block altProg = progress(type, level, Layer.other(lang));
      Layer.Two line =
          prog != null && !prog.fear().isEmpty()
              ? pick(prog.fear(), altProg == null ? List.of() : altProg.fear())
              : null;
      who = alias(mob, type, level, lang);
      text =
          (Component)
              (line != null
                  ? Layer.dual(lang, line.main(), line.alt())
                  : Component.translatableWithFallback(
                      "spelllearn.fear.default", "Не-не-не, только не ты! Я пас!"));
    }
    MobSpeech.say(mob, who, text);
    FEARED.put(
        mob,
        new BattleManager.Fear(
            player, player.server.getTickCount() + 40, mob.isNoAi(), level >= 5));
    mob.setNoAi(true);
    mob.getNavigation().stop();
    face(mob, player);
    SpellLearnMod.LOGGER.info("Fear mob={} wins={}", type, wins(player, type));
  }

  private static void tickFear(long tick) {
    Iterator<Entry<Mob, BattleManager.Fear>> it = FEARED.entrySet().iterator();

    while (it.hasNext()) {
      Entry<Mob, BattleManager.Fear> e = it.next();
      Mob mob = e.getKey();
      BattleManager.Fear f = e.getValue();
      if (!mob.isRemoved() && mob.isAlive()) {
        if (mob.level() instanceof ServerLevel level) {
          mob.setYHeadRot(mob.getYRot() + (RANDOM.nextFloat() - 0.5F) * 40.0F);
          if (f.boss) {
            double w = mob.getBbWidth() * 0.5;
            level.sendParticles(
                ParticleTypes.FLAME,
                mob.getX(),
                mob.getY() + mob.getBbHeight() * 0.5,
                mob.getZ(),
                12,
                w,
                mob.getBbHeight() * 0.4,
                w,
                0.02);
          } else {
            level.sendParticles(
                ParticleTypes.SPLASH,
                mob.getX(),
                mob.getEyeY() + 0.3,
                mob.getZ(),
                3,
                0.25,
                0.1,
                0.25,
                0.05);
          }

          if (tick % 5L == 0L) {
            level.sendParticles(
                ParticleTypes.SMOKE,
                mob.getX(),
                mob.getY() + 0.2,
                mob.getZ(),
                2,
                0.2,
                0.05,
                0.2,
                0.01);
          }
        }

        if (tick >= f.dieAt) {
          it.remove();
          mob.setNoAi(f.hadNoAi);
          BattleDamage fear =
              f.boss
                  ? BattleDamage.shame(f.player, playerTitle(f.player))
                  : BattleDamage.fear(f.player, playerTitle(f.player));
          if (mob instanceof TamableAnimal pet) {
            pet.setOwnerUUID(null);
          }

          boolean dead = mob.hurt(fear, 1000000.0F);
          if (dead && !WorldSetup.ielts(f.player.server)) {
            Loyalty.add(f.player, 1, "fear");
          }

          SpellLearnMod.LOGGER.info(
              "Fear death mob={} dead={}",
              ForgeRegistries.ENTITY_TYPES.getKey(mob.getType()),
              dead);
        }
      } else {
        it.remove();
      }
    }
  }

  public static void onProgress(ServerPlayer sender, String action, String target) {
    if (action.equals("set")) {
      String[] parts = target.strip().split("\\s+");
      if (sender.hasPermissions(2)
          && parts.length == 2
          && parts[1].matches("\\d{1,3}")
          && ResourceLocation.tryParse(parts[0]) != null) {
        ResourceLocation type = new ResourceLocation(parts[0]);
        winsTag(sender).putInt(type.toString(), Integer.parseInt(parts[1]));
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.progress.set",
                    "Побед над %s: %s",
                    new Object[] {type.toString(), parts[1]})
                .withStyle(ChatFormatting.GRAY));
        SpellLearnMod.LOGGER.info("Progress set {} wins={}", type, parts[1]);
      } else {
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.progress.set_usage", "Только для оператора.")
                .withStyle(ChatFormatting.RED));
      }
    } else if (action.equals("reset")) {
      ServerPlayer who = sender;
      if (!target.isEmpty()) {
        if (!sender.hasPermissions(2)) {
          sender.sendSystemMessage(
              Component.translatableWithFallback(
                      "spelllearn.progress.no_op", "Сбрасывать чужой счёт может только оператор.")
                  .withStyle(ChatFormatting.RED));
          return;
        }

        who = sender.server.getPlayerList().getPlayerByName(target);
        if (who == null) {
          sender.sendSystemMessage(
              Component.translatableWithFallback(
                      "spelllearn.progress.no_player", "Нет игрока %s", new Object[] {target})
                  .withStyle(ChatFormatting.RED));
          return;
        }
      } else if (!sender.hasPermissions(2)) {
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.progress.no_op_self",
                    "Сбрасывать счёт побед может только оператор.")
                .withStyle(ChatFormatting.RED));
        return;
      }

      LegacyMigration.migratePlayer(who);
      CompoundTag persisted = who.getPersistentData().getCompound("PlayerPersisted");
      persisted.remove("spelllearn_wins");
      who.getPersistentData().put("PlayerPersisted", persisted);
      sender.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.progress.reset",
                  "Счёт побед %s сброшен.",
                  new Object[] {who.getName()})
              .withStyle(ChatFormatting.GRAY));
      SpellLearnMod.LOGGER.info("Progress reset player={}", who.getName().getString());
    } else {
      CompoundTag tag = winsTag(sender);
      int max = (Integer) Config.PROGRESSION_WINS.get();
      if (tag.isEmpty()) {
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.progress.empty", "Пока ты никого не разнёс.")
                .withStyle(ChatFormatting.GRAY));
      } else {
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.progress.title",
                    "Твои победы (мирные боятся после %s, нечисть — после 3, боссы — после 1):",
                    new Object[] {max})
                .withStyle(ChatFormatting.GOLD));

        for (String key : tag.getAllKeys()) {
          EntityType<?> type =
              (EntityType<?>) ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(key));
          Component name =
              (Component) (type == null ? Component.literal(key) : type.getDescription());
          int n = tag.getInt(key);
          int need =
              type == null
                  ? max
                  : maxWins(
                      Tier.forMob(
                              new ResourceLocation(key), type.getCategory() == MobCategory.MONSTER)
                          .level);
          Component state =
              n >= need
                  ? Component.translatableWithFallback("spelllearn.progress.scared", "боятся тебя")
                  : Component.translatableWithFallback(
                      "spelllearn.progress.count", "%s/%s", new Object[] {n, need});
          sender.sendSystemMessage(
              Component.literal("  ")
                  .append(name)
                  .append(": ")
                  .append(state)
                  .withStyle(ChatFormatting.GRAY));
        }
      }
    }
  }

  private static void sendLoyalty(ServerPlayer p, int id, int before) {
    int now = Loyalty.get(p);
    if (now != before) {
      Net.toPlayer(p, new Net.LoyaltyChange(id, before, now));
    }
  }

  private static void taunts(MinecraftServer server, long tick) {
    if (WorldSetup.ielts(server)) {
      return;
    }
    if ((Boolean) Config.LOYALTY_ENABLED.get()) {
      TAUNT_READY.values().removeIf(t -> t < tick);

      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
        if (p.isAlive()
            && !p.isSpectator()
            && !busy(p.getUUID())
            && !TAUNT_READY.containsKey(p.getUUID())
            && HIDDEN_UNTIL.getOrDefault(p.getUUID(), 0L) <= tick) {
          String band = Loyalty.band(Loyalty.get(p));
          if (band.equals("low") || band.equals("bottom")) {
            List<String> pool = Loyalty.pool(band, "taunt", lang(p));
            if (!pool.isEmpty() && RANDOM.nextInt(4) == 0) {
              List<String> altPool = Loyalty.pool(band, "taunt", Layer.other(lang(p)));
              Mob best = null;
              double bestDist = 64.0;

              for (Mob m :
                  p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(8.0))) {
                if (m.isAlive() && !BY_MOB.containsKey(m.getUUID()) && !FEARED.containsKey(m)) {
                  double d = m.distanceToSqr(p);
                  if (d < bestDist && m.hasLineOfSight(p)) {
                    best = m;
                    bestDist = d;
                  }
                }
              }

              if (best != null) {
                TAUNT_READY.put(p.getUUID(), tick + 800L);
                Layer.Two line = pick(pool, altPool);
                String name = playerTitle(p).getString();
                taunt(
                    best,
                    new Layer.Two(Loyalty.fill(line.main(), name), Loyalty.fill(line.alt(), name)),
                    lang(p));
                SpellLearnMod.LOGGER.info(
                    "Mob line band={} key=taunt mob={}",
                    band,
                    ForgeRegistries.ENTITY_TYPES.getKey(best.getType()));
              }
            }
          }
        }
      }
    }
  }

  private static void taunt(Mob mob, Layer.Two line, String lang) {
    ResourceLocation type = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
    Component who = alias(mob, type, Tier.forMob(type, mob instanceof Enemy).level, lang);
    MobSpeech.say(mob, who, Layer.dual(lang, line.main(), line.alt()));
  }

  private static Component alias(Mob mob, ResourceLocation type, int level, String lang) {
    Verses.Section sec = Verses.forMob(type, level, lang);
    if (sec.aliases().isEmpty()) {
      return mob.getName();
    }

    Layer.Two a = pick(sec.aliases(), Verses.forMob(type, level, Layer.other(lang)).aliases());
    return Layer.dual(lang, a.main(), a.alt());
  }

  public static void onLoyalty(ServerPlayer sender, String action, int value, String target) {
    if (action.equals("show")) {
      int l = Loyalty.get(sender);
      sender.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.loyalty.show",
                  "Loyalty: %s (от −100 до 100)",
                  new Object[] {(l > 0 ? "+" : "") + l})
              .withStyle(
                  l > 0
                      ? ChatFormatting.GREEN
                      : (l < 0 ? ChatFormatting.RED : ChatFormatting.GRAY)));
    } else if (!sender.hasPermissions(2)) {
      sender.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.loyalty.no_op", "Менять Loyalty может только оператор.")
              .withStyle(ChatFormatting.RED));
    } else if (action.equals("chance")) {
      Config.LOYALTY_LINE_CHANCE.set(Mth.clamp(value, 0, 100) / 100.0);
      sender.sendSystemMessage(
          Component.translatableWithFallback(
                  "spelllearn.loyalty.chance",
                  "Реплики по Loyalty: %s%%",
                  new Object[] {Mth.clamp(value, 0, 100)})
              .withStyle(ChatFormatting.GRAY));
    } else {
      ServerPlayer who =
          target.isEmpty() ? sender : sender.server.getPlayerList().getPlayerByName(target);
      if (who == null) {
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.progress.no_player", "Нет игрока %s", new Object[] {target})
                .withStyle(ChatFormatting.RED));
      } else {
        int now = Loyalty.set(who, value, "set");
        sender.sendSystemMessage(
            Component.translatableWithFallback(
                    "spelllearn.loyalty.set", "Loyalty %s: %s", new Object[] {who.getName(), now})
                .withStyle(ChatFormatting.GRAY));
      }
    }
  }

  private static void say(ServerPlayer p, BattlePlan plan, Layer.Two line) {
    if (p.level().getEntity(plan.mobEntity()) instanceof Mob mob && !line.main().isBlank()) {
      MobSpeech.say(mob, plan.aliasComponent(), Layer.dual(plan.lang(), line.main(), line.alt()));
    }
  }

  private static Layer.Two pick(List<String> main, List<String> alt) {
    int i = RANDOM.nextInt(main.size());
    return new Layer.Two(main.get(i), alt.isEmpty() ? "" : alt.get(i % alt.size()));
  }

  private static void startScreenExam(
      ServerPlayer player, Mob mob, ResourceLocation type, Tier tier, IeltsSkill skill) {
    startScreenExam(player, mob, type, tier, skill, IeltsBank.targetScore(tier.level), "");
  }

  private static void startScreenExam(
      ServerPlayer player,
      Mob mob,
      ResourceLocation type,
      Tier tier,
      IeltsSkill skill,
      int targetOverride,
      String stagePrefix) {
    int examId = nextId++;
    int targetScore = targetOverride > 0 ? targetOverride : IeltsBank.targetScore(tier.level);
    boolean hadNoAi = mob.isNoAi();
    ground(mob);
    if (!GAUNTLET_MOBS.containsKey(mob.getUUID())) {
      mob.getPersistentData().putBoolean(HAD_NO_AI, hadNoAi);
    }
    mob.setNoAi(true);
    mob.getNavigation().stop();
    mob.setDeltaMovement(Vec3.ZERO);
    face(mob, player);
    forget(player);

    BattleManager.ActiveExam exam =
        new BattleManager.ActiveExam(
            examId, mob, type, tier.level, skill, targetScore, hadNoAi, "en", "", "test");
    ACTIVE_EXAMS.put(
        player.getUUID(), exam, player.server.getTickCount(), IeltsExamTimeouts.forSkill(skill));
    EXAM_MOBS.put(mob.getUUID(), exam);
    IeltsExamBooth.spawn(player, mob, skill.label, targetScore);
    String hdrMob =
        stagePrefix != null && !stagePrefix.isBlank()
            ? mob.getName().getString() + " [" + stagePrefix + "]"
            : mob.getName().getString();
    Net.toPlayer(
        player,
        new Net.IeltsOpenExam(examId, skill.code, mob.getId(), hdrMob, tier.level, targetScore));
    player.sendSystemMessage(
        Component.literal(
                (stagePrefix != null && !stagePrefix.isBlank()
                        ? "[" + stagePrefix + " · "
                        : "[IELTS ")
                    + skill.label
                    + "] Opponent: "
                    + mob.getName().getString()
                    + " · Target Band "
                    + IeltsBank.formatBand(targetScore))
            .withStyle(ChatFormatting.GOLD));
  }

  public static void openPracticeExam(ServerPlayer player, IeltsSkill skill) {
    openPracticeExam(player, skill, "");
  }

  public static void openPracticeExam(
      ServerPlayer player, IeltsSkill skill, String practicePrompt) {
    if (busy(player.getUUID())) {
      player.sendSystemMessage(
          Component.literal("Finish your current battle/exam first!")
              .withStyle(ChatFormatting.RED));
      return;
    }
    if ("de".equals(SpellLearnMod.LEARNING.examMode(player))) {
      startDeutschPracticeExam(player, skill);
      return;
    }
    int examId = nextId++;
    int targetScore = 60;
    String selector = practicePrompt == null ? "" : practicePrompt.strip();
    BattleManager.ActiveExam exam =
        new BattleManager.ActiveExam(
            examId, null, null, 2, skill, targetScore, false, "en", "", "test");
    ACTIVE_EXAMS.put(
        player.getUUID(), exam, player.server.getTickCount(), IeltsExamTimeouts.forSkill(skill));
    String label = selector.isBlank() ? "Practice Mode" : "Debug Writing · " + selector;
    Net.toPlayer(
        player,
        new Net.IeltsOpenExam(
            examId, skill.code, -1, label, 2, targetScore, "en", "", "test", selector));
  }

  public static void onIeltsExamResult(ServerPlayer player, Net.IeltsExamResult res) {
    BattleManager.ActiveExam current = ACTIVE_EXAMS.get(player.getUUID());
    if (current == null || current.examId != res.examId()) {
      SpellLearnMod.LOGGER.info(
          "Ignoring stale IELTS result examId={} currentId={} player={} aborted={}",
          new Object[] {
            res.examId(),
            current == null ? -1 : current.examId,
            player.getName().getString(),
            res.aborted()
          });
      return;
    }
    BattleManager.ActiveExam ex = ACTIVE_EXAMS.remove(player.getUUID());
    if (ex == null) {
      return;
    }
    releaseExamMob(ex);
    IeltsSkill skill = IeltsSkill.byCode(res.skillCode());
    if ("de".equals(ex.program())) {
      if (res.aborted()) {
        releasePlayer(player);
        if (ex.mob != null) {
          applyCancelPenalty(player, ex.mob, ex.tier, false);
        } else {
          player.sendSystemMessage(
              Component.literal("[Deutsch] Übungsprüfung abgebrochen.")
                  .withStyle(ChatFormatting.GRAY));
        }
        return;
      }
      int score = Math.max(0, Math.min(100, res.bandScore()));
      int target = Math.max(40, Math.min(100, res.targetScore()));
      boolean passed = score >= target;
      applyDeutschExamOutcome(player, ex, skill, score, target, passed, res.summary());
      return;
    }
    int band = IeltsBank.roundToHalfBandScore(res.bandScore());
    int target = Math.max(40, Math.min(90, res.targetScore()));
    boolean passed = band >= target;
    BossGauntlet gauntlet = BOSS_GAUNTLETS.get(player.getUUID());
    if (gauntlet != null && ex != null && ex.mob == gauntlet.mob) {
      if (res.aborted()) {
        abortBossGauntlet(player, gauntlet, "Exam cancelled");
        applyCancelPenalty(player, ex.mob, ex.tier, true);
        return;
      }
      recordSkillBand(player, skill, band);
      onGauntletStageComplete(player, gauntlet, skill, band);
      return;
    }
    if (res.aborted()) {
      releasePlayer(player);
      if (ex.mob != null) {
        applyCancelPenalty(player, ex.mob, ex.tier, false);
      } else {
        player.sendSystemMessage(
            Component.literal("[IELTS] Practice exam cancelled.").withStyle(ChatFormatting.GRAY));
      }
      return;
    }
    recordSkillBand(player, skill, band);
    applyExamOutcome(player, ex, skill, band, target, passed, res.summary());
  }

  public static void onIeltsWritingSubmit(ServerPlayer player, Net.IeltsWritingSubmit sub) {
    saveEssay(player, sub);
    String mode = WorldSetup.effectiveJudge(player.server);
    boolean isTask1 =
        sub.taskType() != null
            && sub.taskType().strip().toLowerCase(Locale.ROOT).startsWith("task1");
    if (!WorldSetup.ai(mode)) {
      int words = IeltsGrader.countWords(sub.essayText());
      List<String> warns = IeltsGrader.detectBig6Warnings(sub.essayText());
      int goal = IeltsWritingPacing.forExam(sub.tier(), isTask1, sub.sprintMode()).minWords();
      int est = words >= goal ? 65 : (words >= Math.max(20, goal / 2) ? 55 : 45);
      if (warns.size() >= 3) {
        est = Math.max(40, est - 5);
      }
      int band = IeltsBank.roundToHalfBandScore(est);
      boolean passed = band >= sub.targetScore();
      List<IeltsMistake> mistakes =
          IeltsMistake.detectOfflineWritingMistakes(sub.essayText(), isTask1);
      IeltsMistakeTracker.recordSession(
          player.getUUID().toString(),
          player.getName().getString(),
          "writing",
          sub.taskType(),
          band,
          mistakes);
      String criteria =
          "Offline Estimate (no AI key) · " + words + " words · " + warns.size() + " Big-6 flags";
      String fix = warns.isEmpty() ? "Clean Big-6 check!" : warns.get(0);
      String ru = "ИИ-судья выключен; оценка посчитана по объёму и Big-6.";
      Net.toPlayer(
          player,
          new Net.IeltsWritingVerdict(
              sub.examId(), band, sub.targetScore(), passed, criteria, fix, ru, mistakes));
      return;
    }

    MinecraftServer srv = player.server;
    AiJudge.judgeWriting(
            sub.taskType(),
            sub.promptText(),
            sub.essayText(),
            sub.tier(),
            sub.targetScore(),
            sub.sprintMode(),
            mode)
        .whenComplete(
            (v, err) ->
                srv.execute(
                    () -> {
                      if (!player.isAlive() || player.hasDisconnected()) {
                        return;
                      }
                      if (v == null) {
                        String msg =
                            err != null && err.getCause() != null
                                ? err.getCause().getMessage()
                                : (err != null ? err.getMessage() : "Judge error");
                        Net.toPlayer(
                            player,
                            new Net.IeltsWritingVerdict(
                                sub.examId(),
                                -1,
                                sub.targetScore(),
                                false,
                                "AI timeout (" + msg + "). Essay saved!",
                                "",
                                "ИИ не ответил вовремя — эссе сохранено, жми Retry AI или Grade Offline.",
                                List.of()));
                        return;
                      }
                      IeltsMistakeTracker.recordSession(
                          player.getUUID().toString(),
                          player.getName().getString(),
                          "writing",
                          sub.taskType(),
                          v.bandScore(),
                          v.mistakes());
                      Net.toPlayer(
                          player,
                          new Net.IeltsWritingVerdict(
                              sub.examId(),
                              v.bandScore(),
                              v.targetScore(),
                              v.passed(),
                              v.criteriaLine(),
                              v.fixLine(),
                              v.ruTip(),
                              v.mistakes()));
                    }));
  }

  public static void showMistakeStats(ServerPlayer player) {
    showMistakeStats(player, "");
  }

  public static void showMistakeStats(ServerPlayer requester, String targetName) {
    ServerPlayer target = resolveTargetPlayer(requester, targetName);
    if (target == null) {
      return;
    }
    IeltsMistakeTracker.Snapshot snap =
        IeltsMistakeTracker.reloadAndSnapshot(target.getUUID().toString());
    requester.sendSystemMessage(
        Component.literal(
                "[IELTS Mistakes · "
                    + target.getName().getString()
                    + "] Sessions: "
                    + snap.totalSessions()
                    + " · Total Errors: "
                    + snap.totalMistakes())
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    if (snap.topCategories().isEmpty()) {
      requester.sendSystemMessage(
          Component.literal("   Пока чисто! Сдай хотя бы 1 Writing или Speaking с AI-судьёй.")
              .withStyle(ChatFormatting.GRAY));
      return;
    }
    int shown = Math.min(5, snap.topCategories().size());
    for (int i = 0; i < shown; i++) {
      IeltsMistakeTracker.CategoryStat cs = snap.topCategories().get(i);
      requester.sendSystemMessage(
          Component.literal(
                  String.format(
                      Locale.ROOT,
                      "   #%d %s: %d (W:%d / S:%d · streak:%d)",
                      i + 1,
                      IeltsMistake.labelRu(cs.category()),
                      cs.totalCount(),
                      cs.writingCount(),
                      cs.speakingCount(),
                      cs.cleanStreak()))
              .withStyle(cs.cleanStreak() >= 3 ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
    if (!snap.recommendedDrills().isEmpty()) {
      requester.sendSystemMessage(
          Component.literal("   Focus Drill: " + snap.recommendedDrills().get(0))
              .withStyle(ChatFormatting.AQUA));
    }
  }

  public static void showExamHistory(ServerPlayer requester, String targetName) {
    ServerPlayer target = resolveTargetPlayer(requester, targetName);
    if (target == null) {
      return;
    }
    List<IeltsMistakeTracker.ExamHistoryEntry> rows =
        IeltsMistakeTracker.recentHistory(target.getUUID().toString(), 10);
    requester.sendSystemMessage(
        Component.literal(
                "[IELTS History · "
                    + target.getName().getString()
                    + "] Last "
                    + rows.size()
                    + " exams:")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    if (rows.isEmpty()) {
      requester.sendSystemMessage(
          Component.literal("   No completed IELTS exams recorded yet.")
              .withStyle(ChatFormatting.GRAY));
      return;
    }
    for (IeltsMistakeTracker.ExamHistoryEntry r : rows) {
      String line =
          String.format(
              Locale.ROOT,
              "   [%s] %s vs %s — Band %s/%s (%s)",
              r.timestamp().length() >= 16 ? r.timestamp().substring(5, 16) : r.timestamp(),
              r.skill(),
              r.mobName().isBlank() ? "Practice" : r.mobName(),
              IeltsBank.formatBand(r.bandScore()),
              IeltsBank.formatBand(r.targetScore()),
              r.passed() ? "PASS" : "FAIL");
      requester.sendSystemMessage(
          Component.literal(line)
              .withStyle(r.passed() ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
  }

  public static void showMultiplayerMonitor(ServerPlayer requester) {
    List<ServerPlayer> online = requester.server.getPlayerList().getPlayers();
    IeltsDailyPlan.DayPlan plan = IeltsDailyPlan.today();
    requester.sendSystemMessage(
        Component.literal(
                "[IELTS Multiplayer Monitor] Online: "
                    + online.size()
                    + " · Day "
                    + plan.day()
                    + " ("
                    + plan.isoDate()
                    + ")")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    for (ServerPlayer p : online) {
      UUID id = p.getUUID();
      String status = "Idle";
      ChatFormatting stCol = ChatFormatting.GRAY;
      BossGauntlet g = BOSS_GAUNTLETS.get(id);
      ActiveExam ex = ACTIVE_EXAMS.get(id);
      Battle b = BY_PLAYER.get(id);
      if (g != null) {
        status = "BOSS " + g.label + " (" + (g.stageIndex + 1) + "/" + g.stages.size() + ")";
        stCol = ChatFormatting.LIGHT_PURPLE;
      } else if (ex != null) {
        status =
            "IN EXAM: "
                + ex.skill.label
                + (ex.mob != null ? " vs " + ex.mob.getName().getString() : " (Practice)");
        stCol = ChatFormatting.YELLOW;
      } else if (b != null) {
        status = "SPEAKING vs " + b.mob.getName().getString();
        stCol = ChatFormatting.AQUA;
      }

      Map<IeltsSkill, Integer> bands = PLAYER_BANDS.get(id);
      int overall = IeltsGrader.overallBandScore(bands);
      String bandStr = overall > 0 ? "Band " + IeltsBank.formatBand(overall) : "Band —";
      Map<IeltsSkill, Integer> counts = dailyCounts(p);
      IeltsMistakeTracker.Snapshot snap = IeltsMistakeTracker.reloadAndSnapshot(id.toString());
      String topErr =
          snap.topCategories().isEmpty()
              ? "Clean"
              : IeltsMistake.labelRu(snap.topCategories().get(0).category());

      requester.sendSystemMessage(
          Component.literal("  • " + p.getName().getString() + " ")
              .withStyle(ChatFormatting.WHITE)
              .append(Component.literal("[" + status + "]").withStyle(stCol))
              .append(
                  Component.literal(
                          " · "
                              + bandStr
                              + " · "
                              + IeltsDailyPlan.formatProgress(plan, counts)
                              + " · Top err: "
                              + topErr)
                      .withStyle(ChatFormatting.GRAY)));
    }
  }

  private static ServerPlayer resolveTargetPlayer(ServerPlayer requester, String targetName) {
    if (targetName == null || targetName.isBlank()) {
      return requester;
    }
    ServerPlayer found = requester.server.getPlayerList().getPlayerByName(targetName.strip());
    if (found == null) {
      requester.sendSystemMessage(
          Component.literal("Player not online: " + targetName).withStyle(ChatFormatting.RED));
    }
    return found;
  }

  private static void saveEssay(ServerPlayer player, Net.IeltsWritingSubmit sub) {
    try {
      String safePlayer = player.getName().getString().replaceAll("[^a-zA-Z0-9._-]", "_");
      Path dir = FMLPaths.CONFIGDIR.get().resolve("ielts-essays").resolve(safePlayer);
      Files.createDirectories(dir);
      String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
      String name = "essay_" + stamp + "_" + sub.examId() + ".md";
      int words = IeltsGrader.countWords(sub.essayText());
      List<String> warns = IeltsGrader.detectBig6Warnings(sub.essayText());
      String content =
          "# IELTS Writing Submission ("
              + player.getName().getString()
              + ")\n\n"
              + "- **Task:** "
              + sub.taskType()
              + "\n- **Words:** "
              + words
              + "\n- **Big-6 Flags:** "
              + (warns.isEmpty() ? "None" : String.join(" | ", warns))
              + "\n\n## Prompt\n\n"
              + sub.promptText()
              + "\n\n## Essay\n\n"
              + sub.essayText()
              + "\n";
      Files.writeString(dir.resolve(name), content, StandardCharsets.UTF_8);
      player.sendSystemMessage(
          Component.literal("Saved essay copy: config/ielts-essays/" + safePlayer + "/" + name)
              .withStyle(ChatFormatting.DARK_GRAY));
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Failed saving essay: {}", e.toString());
    }
  }

  private static void applyCancelPenalty(ServerPlayer player, Mob mob, int tier, boolean bossExam) {
    if (player == null || player.hasDisconnected() || player instanceof FakePlayer || mob == null) {
      return;
    }
    IeltsCancelPenalty.Penalty pen = IeltsCancelPenalty.forTier(tier, bossExam);
    player.hurt(BattleDamage.roast(mob, mob.getName(), playerTitle(player)), pen.damage());
    applyForfeitDebuffs(player, mob, tier, bossExam);
    int loss = Math.min(player.totalExperience, pen.xpLoss());
    if (loss > 0) {
      player.giveExperiencePoints(-loss);
    }
    player.sendSystemMessage(
        Component.literal(IeltsCancelPenalty.formatMessage(pen))
            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
    SpellLearnMod.LOGGER.info(
        "IELTS cancel penalty player={} tier={} boss={} dmg={} xpLoss={}",
        new Object[] {player.getName().getString(), tier, bossExam, pen.damage(), loss});
  }

  private static void applyForfeitDebuffs(
      ServerPlayer player, Mob mob, int tier, boolean bossExam) {
    if (player == null || player.hasDisconnected() || player instanceof FakePlayer) {
      return;
    }
    IeltsCancelPenalty.Penalty pen = IeltsCancelPenalty.forTier(tier, bossExam);
    player.addEffect(
        new MobEffectInstance(
            MobEffects.MOVEMENT_SLOWDOWN, pen.slownessTicks(), pen.slownessAmp()));
    player.addEffect(
        new MobEffectInstance(MobEffects.WEAKNESS, pen.weaknessTicks(), pen.weaknessAmp()));
    if (mob != null && mob.isAlive()) {
      mob.setTarget(player);
      if (mob instanceof Creeper creeper) {
        WINNER_CREEPERS.put(creeper.getUUID(), player.server.getTickCount() + 200L);
        creeper.ignite();
      }
    }
  }

  private static void applyDeutschExamOutcome(
      ServerPlayer player,
      BattleManager.ActiveExam ex,
      IeltsSkill skill,
      int scorePercent,
      int targetPercent,
      boolean passed,
      String summary) {
    releasePlayer(player);
    if (ex != null && ex.mob != null && ex.mob.isAlive()) {
      if (passed) {
        ex.mob.hurt(BattleDamage.shame(player, playerTitle(player)), 1000000.0F);
        if (ex.mobType != null) {
          countWin(player, ex.mobType, ex.mob.getName(), ex.tier);
        }
      } else {
        float dmg = Math.max(2.0F, 3.0F * Math.max(1, ex.tier));
        if (!(player instanceof FakePlayer)) {
          player.hurt(BattleDamage.roast(ex.mob, ex.mob.getName(), playerTitle(player)), dmg);
        }
      }
    }
    String skillLabel = deutschSkillLabel(skill);
    String lessonId = ex == null ? "" : ex.lessonId;
    String stage = ex == null ? "" : ex.stage;
    String displayLabel = "lesson".equalsIgnoreCase(stage) ? "Lektion" : skillLabel;
    IeltsMistakeTracker.recordExamHistory(
        player.getUUID().toString(),
        player.getName().getString(),
        displayLabel,
        lessonId == null ? "" : lessonId,
        scorePercent,
        targetPercent,
        passed,
        ex != null && ex.mob != null ? ex.mob.getName().getString() : "Übungsmodus",
        "de");
    SpellLearnMod.LEARNING.onDeutschExamResult(
        player, lessonId, stage, skillLabel, scorePercent, targetPercent, passed, summary);
    player.sendSystemMessage(
        Component.literal(
                "[Deutsch · "
                    + displayLabel
                    + "] "
                    + scorePercent
                    + "% / Ziel "
                    + targetPercent
                    + "% — "
                    + (passed ? "BESTANDEN!" : "NICHT BESTANDEN"))
            .withStyle(passed ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD));
    if (summary != null && !summary.isBlank()) {
      player.sendSystemMessage(Component.literal("   " + summary).withStyle(ChatFormatting.GRAY));
    }
  }

  private static void applyExamOutcome(
      ServerPlayer player,
      BattleManager.ActiveExam ex,
      IeltsSkill skill,
      int band,
      int target,
      boolean passed,
      String summary) {
    releasePlayer(player);
    if (ex != null && ex.mob != null && ex.mob.isAlive()) {
      if (passed) {
        ex.mob.hurt(BattleDamage.shame(player, playerTitle(player)), 1000000.0F);
        if (ex.mobType != null) {
          countWin(player, ex.mobType, ex.mob.getName(), ex.tier);
        }
      } else {
        float dmg = Math.max(2.0F, 3.0F * Math.max(1, ex.tier));
        if (!(player instanceof FakePlayer)) {
          player.hurt(BattleDamage.roast(ex.mob, ex.mob.getName(), playerTitle(player)), dmg);
        }
      }
    }

    int overall = IeltsGrader.overallBandScore(PLAYER_BANDS.get(player.getUUID()));
    IeltsMistakeTracker.recordExamHistory(
        player.getUUID().toString(),
        player.getName().getString(),
        skill.label,
        summary == null ? "" : summary,
        band,
        target,
        passed,
        ex != null && ex.mob != null ? ex.mob.getName().getString() : "Practice");
    String overallStr = overall > 0 ? " · Overall: Band " + IeltsBank.formatBand(overall) : "";
    player.sendSystemMessage(
        Component.literal(
                "[IELTS "
                    + skill.label
                    + "] Band "
                    + IeltsBank.formatBand(band)
                    + " / Target "
                    + IeltsBank.formatBand(target)
                    + (passed ? " — PASS!" : " — FAIL")
                    + overallStr)
            .withStyle(passed ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD));
    if (summary != null && !summary.isBlank()) {
      player.sendSystemMessage(Component.literal("   " + summary).withStyle(ChatFormatting.GRAY));
    }
  }

  private static void recordSkillBand(ServerPlayer player, IeltsSkill skill, int band) {
    if (player == null || skill == null || band <= 0) {
      return;
    }
    PLAYER_BANDS
        .computeIfAbsent(player.getUUID(), k -> new EnumMap<>(IeltsSkill.class))
        .put(skill, band);
    incrementDailyQuest(player, skill);
  }

  private static IeltsSkill pickIeltsSkill(ServerPlayer player, String mobType) {
    String mode = WorldSetup.ieltsSkill(player.server);
    IeltsSkill locked = IeltsSkill.parse(mode);
    if (locked != null) {
      return locked;
    }
    List<IeltsSkill> allowedPool = new ArrayList<>();
    if ("plan".equalsIgnoreCase(mode)) {
      IeltsDailyPlan.DayPlan plan = IeltsDailyPlan.today();
      Map<IeltsSkill, Integer> counts = dailyCounts(player);
      for (IeltsSkill s : IeltsSkill.values()) {
        if (counts.getOrDefault(s, 0) < IeltsDailyPlan.goalFor(plan, s)) {
          allowedPool.add(s);
        }
      }
    }
    String normalizedMob = mobType == null ? "" : mobType.strip().toLowerCase(Locale.ROOT);
    List<IeltsSkill> recentForMob =
        RECENT_MOB_SKILLS
            .computeIfAbsent(player.getUUID(), k -> new HashMap<>())
            .computeIfAbsent(normalizedMob, k -> new ArrayList<>());
    IeltsSkill chosen =
        IeltsSkill.pickVaried(
            mode, allowedPool, LAST_PLAYER_SKILL.get(player.getUUID()), recentForMob, RANDOM);
    LAST_PLAYER_SKILL.put(player.getUUID(), chosen);
    return chosen;
  }

  private static CompoundTag dailyTag(ServerPlayer player) {
    LegacyMigration.migratePlayer(player);
    CompoundTag persisted = player.getPersistentData().getCompound("PlayerPersisted");
    CompoundTag daily = persisted.getCompound("spelllearn_ielts_daily");
    String today = LocalDate.now().toString();
    if (!today.equals(daily.getString("date"))) {
      daily.putString("date", today);
      daily.putInt("s", 0);
      daily.putInt("r", 0);
      daily.putInt("l", 0);
      daily.putInt("w", 0);
      daily.putBoolean("celebrated", false);
    }
    persisted.put("spelllearn_ielts_daily", daily);
    player.getPersistentData().put("PlayerPersisted", persisted);
    return daily;
  }

  private static String dailyKey(IeltsSkill skill) {
    return switch (skill) {
      case SPEAKING -> "s";
      case READING -> "r";
      case LISTENING -> "l";
      case WRITING -> "w";
    };
  }

  private static Map<IeltsSkill, Integer> dailyCounts(ServerPlayer player) {
    CompoundTag daily = dailyTag(player);
    Map<IeltsSkill, Integer> out = new EnumMap<>(IeltsSkill.class);
    out.put(IeltsSkill.SPEAKING, daily.getInt("s"));
    out.put(IeltsSkill.READING, daily.getInt("r"));
    out.put(IeltsSkill.LISTENING, daily.getInt("l"));
    out.put(IeltsSkill.WRITING, daily.getInt("w"));
    return out;
  }

  private static void incrementDailyQuest(ServerPlayer player, IeltsSkill skill) {
    if (player instanceof FakePlayer) {
      return;
    }
    CompoundTag daily = dailyTag(player);
    String key = dailyKey(skill);
    daily.putInt(key, daily.getInt(key) + 1);
    IeltsDailyPlan.DayPlan plan = IeltsDailyPlan.today();
    Map<IeltsSkill, Integer> counts = dailyCounts(player);
    player.sendSystemMessage(
        Component.literal(
                "[Quest Day " + plan.day() + "] " + IeltsDailyPlan.formatProgress(plan, counts))
            .withStyle(ChatFormatting.AQUA));
    if (!daily.getBoolean("celebrated") && IeltsDailyPlan.isComplete(plan, counts)) {
      daily.putBoolean("celebrated", true);
      player.giveExperiencePoints(50);
      player.sendSystemMessage(
          Component.literal("★ DAILY IELTS QUEST COMPLETE! (+50 XP)")
              .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
      if (!plan.siteNote().isBlank()) {
        player.sendSystemMessage(
            Component.literal("   " + plan.siteNote()).withStyle(ChatFormatting.GRAY));
      }
    }
  }

  public static void showDailyPlan(ServerPlayer player) {
    IeltsDailyPlan.DayPlan plan = IeltsDailyPlan.today();
    Map<IeltsSkill, Integer> counts = dailyCounts(player);
    boolean done = IeltsDailyPlan.isComplete(plan, counts);
    long left = IeltsDailyPlan.daysUntilExam(LocalDate.now());
    String mode = WorldSetup.ieltsSkill(player.server).toUpperCase(Locale.ROOT);
    player.sendSystemMessage(
        Component.literal(
                "[IELTS Day "
                    + plan.day()
                    + " · "
                    + plan.isoDate()
                    + " · "
                    + (left > 0 ? left + "d to Dec 29" : (left == 0 ? "EXAM DAY!" : "Done"))
                    + "] "
                    + plan.title())
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    if (!plan.focus().isBlank()) {
      player.sendSystemMessage(
          Component.literal("   Focus: " + plan.focus()).withStyle(ChatFormatting.AQUA));
    }
    player.sendSystemMessage(
        Component.literal(
                "   MC Quest: "
                    + IeltsDailyPlan.formatProgress(plan, counts)
                    + (done ? " ✓ DONE" : " (Mode: " + mode + ")"))
            .withStyle(done ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
    if (!plan.siteNote().isBlank()) {
      player.sendSystemMessage(
          Component.literal("   " + plan.siteNote()).withStyle(ChatFormatting.GRAY));
    }
  }

  private static void startBossGauntlet(
      ServerPlayer player, Mob mob, ResourceLocation type, Tier tier) {
    boolean fullExam = IeltsBossExam.isFullExamBoss(type.toString());
    List<IeltsSkill> stages = IeltsBossExam.stagesFor(type.toString(), tier.level, RANDOM);
    int targetOverall = IeltsBossExam.targetOverallScore(type.toString(), tier.level);
    String label = IeltsBossExam.examLabel(type.toString());
    boolean hadNoAi = mob.isNoAi();
    ground(mob);
    mob.getPersistentData().putBoolean(HAD_NO_AI, hadNoAi);
    mob.setNoAi(true);
    mob.getNavigation().stop();
    mob.setDeltaMovement(Vec3.ZERO);
    face(mob, player);
    forget(player);

    BossGauntlet g =
        new BossGauntlet(mob, type, tier, hadNoAi, fullExam, label, stages, targetOverall);
    BOSS_GAUNTLETS.put(
        player.getUUID(), g, player.server.getTickCount(), IeltsExamTimeouts.GAUNTLET_TICKS);
    GAUNTLET_MOBS.put(mob.getUUID(), g);

    StringBuilder stNames = new StringBuilder();
    for (int i = 0; i < stages.size(); i++) {
      if (i > 0) {
        stNames.append(" -> ");
      }
      stNames.append(stages.get(i).label);
    }
    player.sendSystemMessage(
        Component.literal(
                "★ ["
                    + label
                    + "] "
                    + mob.getName().getString()
                    + " · Target Band "
                    + IeltsBank.formatBand(targetOverall))
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    player.sendSystemMessage(
        Component.literal("   Stages: " + stNames).withStyle(ChatFormatting.AQUA));
    launchGauntletStage(player, g);
  }

  private static void launchGauntletStage(ServerPlayer player, BossGauntlet g) {
    if (player.hasDisconnected() || !player.isAlive() || g.mob == null || !g.mob.isAlive()) {
      abortBossGauntlet(player, g, "Opponent or player unavailable");
      return;
    }
    PLAYER_READY.remove(player.getUUID());
    MOB_READY.remove(g.mob.getUUID());
    BOSS_GAUNTLETS.put(
        player.getUUID(), g, player.server.getTickCount(), IeltsExamTimeouts.GAUNTLET_TICKS);
    g.mob.setNoAi(true);
    g.mob.getNavigation().stop();
    g.mob.setDeltaMovement(Vec3.ZERO);
    face(g.mob, player);
    forget(player);

    IeltsSkill skill = g.stages.get(g.stageIndex);
    String stageTag = "Stage " + (g.stageIndex + 1) + "/" + g.stages.size();
    if (skill == IeltsSkill.SPEAKING) {
      player.sendSystemMessage(
          Component.literal(
                  "["
                      + stageTag
                      + " · Speaking] Answer the Boss! ("
                      + IeltsBank.partLabel(g.tier.level)
                      + ")")
              .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
      startBattleBody(player, g.mob, g.mobType, g.tier, wins(player, g.mobType), "boss_exam", true);
    } else {
      startScreenExam(player, g.mob, g.mobType, g.tier, skill, g.targetOverall, stageTag);
    }
  }

  private static void onGauntletStageComplete(
      ServerPlayer player, BossGauntlet g, IeltsSkill skill, int band) {
    g.stageBands.put(skill, band);
    String stageTag = "Stage " + (g.stageIndex + 1) + "/" + g.stages.size();
    player.sendSystemMessage(
        Component.literal(
                "[" + stageTag + " · " + skill.label + "] Band " + IeltsBank.formatBand(band))
            .withStyle(band >= g.targetOverall ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
    g.stageIndex++;
    if (g.stageIndex < g.stages.size()) {
      PLAYER_READY.remove(player.getUUID());
      MOB_READY.remove(g.mob.getUUID());
      g.mob.setNoAi(true);
      player.server.execute(() -> launchGauntletStage(player, g));
    } else {
      finishBossGauntlet(player, g);
    }
  }

  private static void finishBossGauntlet(ServerPlayer player, BossGauntlet g) {
    BOSS_GAUNTLETS.remove(player.getUUID());
    releaseGauntletMob(g);
    releasePlayer(player);

    int overall = IeltsBossExam.overallBand(g.stageBands);
    boolean passed = overall >= g.targetOverall;
    String breakdown = IeltsBossExam.formatBreakdown(g.stages, g.stageBands);
    player.sendSystemMessage(
        Component.literal(
                "★ ["
                    + g.label
                    + "] OVERALL BAND "
                    + IeltsBank.formatBand(overall)
                    + " / Target "
                    + IeltsBank.formatBand(g.targetOverall)
                    + (passed ? " — PASSED!" : " — FAILED"))
            .withStyle(passed ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD));
    if (!breakdown.isBlank()) {
      player.sendSystemMessage(Component.literal("   " + breakdown).withStyle(ChatFormatting.AQUA));
    }

    if (g.mob != null && g.mob.isAlive()) {
      if (passed) {
        BattleDamage shame = BattleDamage.shame(player, playerTitle(player));
        if (g.mob instanceof EnderDragon dragon) {
          dragon.hurt(dragon.head, shame, 1000000.0F);
        } else {
          g.mob.hurt(shame, 1000000.0F);
        }
        countWin(player, g.mobType, g.mob.getName(), g.tier.level);
        int xp = IeltsBossExam.xpReward(g.fullExam);
        player.giveExperiencePoints(xp);
        player.sendSystemMessage(
            Component.literal("   +" + xp + " XP · Boss defeated!").withStyle(ChatFormatting.GOLD));
      } else if (!(player instanceof FakePlayer)) {
        float dmg = g.fullExam ? 14.0F : 10.0F;
        player.hurt(BattleDamage.roast(g.mob, g.mob.getName(), playerTitle(player)), dmg);
      }
    }
  }

  private static void abortBossGauntlet(ServerPlayer player, BossGauntlet g, String reason) {
    BOSS_GAUNTLETS.remove(player.getUUID());
    releaseGauntletMob(g);
    releasePlayer(player);
    if (!player.hasDisconnected()) {
      player.sendSystemMessage(
          Component.literal("[" + (g != null ? g.label : "Boss Exam") + "] " + reason)
              .withStyle(ChatFormatting.GRAY));
    }
  }

  private static final class BossGauntlet {
    final Mob mob;
    final ResourceLocation mobType;
    final Tier tier;
    final boolean hadNoAi;
    final boolean fullExam;
    final String label;
    final List<IeltsSkill> stages;
    final int targetOverall;
    int stageIndex;
    final Map<IeltsSkill, Integer> stageBands = new EnumMap<>(IeltsSkill.class);

    BossGauntlet(
        Mob mob,
        ResourceLocation mobType,
        Tier tier,
        boolean hadNoAi,
        boolean fullExam,
        String label,
        List<IeltsSkill> stages,
        int targetOverall) {
      this.mob = mob;
      this.mobType = mobType;
      this.tier = tier;
      this.hadNoAi = hadNoAi;
      this.fullExam = fullExam;
      this.label = label;
      this.stages = stages;
      this.targetOverall = targetOverall;
    }
  }

  private record ActiveExam(
      int examId,
      Mob mob,
      ResourceLocation mobType,
      int tier,
      IeltsSkill skill,
      int targetScore,
      boolean hadNoAi,
      String program,
      String lessonId,
      String stage) {}

  private record Battle(
      BattlePlan plan,
      ServerPlayer player,
      Mob mob,
      Tier tier,
      Verses.Section lines,
      Verses.Section altLines,
      boolean hadNoAi,
      long deadline,
      long startTick,
      BeatInfo beat,
      BattleManager.Team team) {}

  private record Content(
      Verses.Section sec, List<List<String>> pool, String verseKey, boolean ordered) {}

  private record Fear(ServerPlayer player, long dieAt, boolean hadNoAi, boolean boss) {}

  private static final class Team {
    ServerPlayer partner;
    ServerPlayer asking;
    long askUntil;
    Float accA;
    Float accB;
    long firstReport;
    ServerJudge.Take takeA;
    ServerJudge.Take takeB;
    long firstTake;
    boolean asked;
    boolean botSent;
    BattlePlan judgePlan;
  }
}
