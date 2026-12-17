package com.spelllearn.mod.learning.server;

import com.spelllearn.mod.Config;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsMistakeTracker;
import com.spelllearn.mod.learning.adapter.ielts.IeltsMistakeImport;
import com.spelllearn.mod.learning.adapter.ielts.IeltsWordBridge;
import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.TheoryNode;
import com.spelllearn.mod.learning.api.WordEntry;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.content.TheoryCatalog;
import com.spelllearn.mod.learning.core.AnswerNormalizer;
import com.spelllearn.mod.learning.core.EnglishDomain;
import com.spelllearn.mod.learning.core.GermanDomain;
import com.spelllearn.mod.learning.core.IeltsImportPolicy;
import com.spelllearn.mod.learning.core.LearnerRace;
import com.spelllearn.mod.learning.core.LearningProfile;
import com.spelllearn.mod.learning.core.LearningProfileCodec;
import com.spelllearn.mod.learning.core.LearningProgram;
import com.spelllearn.mod.learning.core.LearningRewards;
import com.spelllearn.mod.learning.core.LearningRules;
import com.spelllearn.mod.learning.core.LearningStats;
import com.spelllearn.mod.learning.core.TheoryProgress;
import com.spelllearn.mod.learning.core.TrackState;
import com.spelllearn.mod.learning.core.WordBindings;
import com.spelllearn.mod.learning.core.WordDifficulty;
import com.spelllearn.mod.learning.core.WordPlanner;
import com.spelllearn.mod.learning.core.WordStat;
import com.spelllearn.mod.learning.net.LearningNet;
import com.spelllearn.mod.migration.LegacyMigration;
import com.spelllearn.mod.server.WorldSetup;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Server-side owner of the additive English/German vocabulary-spell loop.
 *
 * <p>It does not touch BattleManager or the existing IELTS exam flow. Profiles live in the player's
 * persistent data, so this works in singleplayer and on a dedicated server without an external
 * database.
 */
public final class LearningService {
  private static final String TAG = "spelllearn_learning";

  private final LearningCatalog catalog = LearningCatalog.loadDefault();
  private final TheoryCatalog theory = TheoryCatalog.loadDefault();
  private final CourseCatalog course = CourseCatalog.loadDefault();
  private final Map<UUID, LearningProfile> cache = new HashMap<>();
  private final Map<UUID, String> equippedBookSignatures = new HashMap<>();
  private List<BestiaryMob> bestiaryMobs;

  public LearningService() {
    if (catalog.isEmpty()) {
      SpellLearnMod.LOGGER.warn("Learning catalog is empty; English/German spell loop disabled");
    }
  }

  public boolean debugResetRace(ServerPlayer target) {
    if (target == null) {
      return false;
    }
    LearningProfile profile = this.profile(target);
    profile.debugResetRace();
    this.save(target, profile);
    this.sync(target);
    return true;
  }

  public boolean debugSetRace(ServerPlayer target, LearnerRace race) {
    if (target == null || race == null) {
      return false;
    }
    LearningProfile profile = this.profile(target);
    if (!profile.debugSetRace(race)) {
      return false;
    }
    this.save(target, profile);
    this.sync(target);
    WorldSetup.onRaceChosen(target);
    target.displayClientMessage(
        Component.literal(
            "[Learning] Debug race="
                + profile.raceId()
                + " · Mode: "
                + LearningProgram.modeLabel(this.examMode(target))),
        false);
    return true;
  }

  public boolean debugSetDebug(ServerPlayer target, boolean enabled) {
    if (target == null) {
      return false;
    }
    LearningProfile profile = this.profile(target);
    profile.debug = enabled;
    this.save(target, profile);
    this.sync(target);
    target.displayClientMessage(
        Component.literal("[Learning] Debug mode " + (enabled ? "ON" : "OFF")), false);
    return true;
  }

  public boolean debugSetCharges(ServerPlayer target, int charges) {
    if (target == null) {
      return false;
    }
    LearningProfile profile = this.profile(target);
    String active = profile.activeTrack();
    TrackState state = active.isBlank() ? null : profile.track(active);
    if (state == null) {
      return false;
    }
    state.charges = Math.max(0, Math.min(LearningRules.MAX_CHARGES, charges));
    state.cooldownUntilMs = 0L;
    this.save(target, profile);
    this.sync(target);
    return true;
  }

  public boolean debugSetTrack(ServerPlayer target, String track) {
    if (target == null) {
      return false;
    }
    LearningProfile profile = this.profile(target);
    if (profile.chosenRace() != LearnerRace.BOTH || !profile.setActiveTrack(track)) {
      return false;
    }
    this.save(target, profile);
    this.sync(target);
    return true;
  }

  public String debugSummary(ServerPlayer target) {
    LearningProfile profile = this.profile(target);
    String active = profile.activeTrack();
    int charges = active.isBlank() ? 0 : stateCharges(profile, active);
    return "player="
        + target.getName().getString()
        + " race="
        + (profile.raceId().isBlank() ? "none" : profile.raceId())
        + " active="
        + (active.isBlank() ? "none" : active)
        + " debug="
        + profile.debug
        + " charges="
        + charges;
  }

  public void debugRefreshBestiary(ServerPlayer target) {
    this.onBestiaryRequest(target);
  }

  @SubscribeEvent
  public void onLogin(PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof ServerPlayer player) {
      this.sync(player);
      this.importIeltsMistakes(player, true);
    }
  }

  @SubscribeEvent
  public void onPlayerTick(PlayerTickEvent event) {
    if (event.phase != Phase.END || !(event.player instanceof ServerPlayer player)) {
      return;
    }
    if (player.tickCount % 5 != 0) {
      return;
    }
    String signature = IronSpellsBridge.equippedSignature(player);
    String previous = this.equippedBookSignatures.put(player.getUUID(), signature);
    if (previous != null && !previous.equals(signature)) {
      this.sync(player);
    }
  }

  public void onSyncRequest(ServerPlayer player) {
    if (player != null) {
      this.sync(player);
    }
  }

  @SubscribeEvent
  public void onLogout(PlayerLoggedOutEvent event) {
    if (event.getEntity() instanceof ServerPlayer player) {
      this.equippedBookSignatures.remove(player.getUUID());
      LearningProfile profile = this.cache.remove(player.getUUID());
      if (profile != null) {
        this.persist(player, profile);
      }
    }
  }

  @SubscribeEvent
  public void onServerTick(ServerTickEvent event) {
    if (event.phase != Phase.END || event.getServer() == null) {
      return;
    }
    // Once a minute, import new IELTS sessions and roll daily words over without requiring a relog.
    if (event.getServer().getTickCount() % 1200 != 0) {
      return;
    }
    long today = LocalDate.now().toEpochDay();
    for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
      this.importIeltsMistakes(player, true);
      LearningProfile profile = this.profile(player);
      if (this.hasStaleDailyWord(profile, today)) {
        this.sync(player);
      }
    }
  }

  private boolean hasStaleDailyWord(LearningProfile profile, long today) {
    for (LearningPack pack : this.catalog.packs()) {
      if (!profile.allowsTrack(pack.id())) {
        continue;
      }
      TrackState state = profile.track(pack.id());
      if (state != null && LearningRules.needsDailyRefresh(state, today)) {
        return true;
      }
    }
    return false;
  }

  @SubscribeEvent
  public void onStopping(ServerStoppingEvent event) {
    if (event.getServer() != null) {
      for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
        LearningProfile profile = this.cache.get(player.getUUID());
        if (profile != null) {
          this.persist(player, profile);
        }
      }
    }
    this.cache.clear();
  }

  public boolean raceChosen(ServerPlayer player) {
    return this.profile(player).raceChosen();
  }

  public LearnerRace race(ServerPlayer player) {
    return this.profile(player).chosenRace();
  }

  public void onChooseRace(ServerPlayer player, LearningNet.ChooseRace packet) {
    LearningProfile profile = this.profile(player);
    Optional<LearnerRace> parsed = LearnerRace.parse(packet.race());
    if (parsed.isEmpty()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack(), false, "", "", "Unknown race.", 0, false, ""));
      return;
    }
    if (!profile.chooseRace(parsed.get())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack(),
              false,
              "",
              "",
              "Race is already chosen and locked permanently.",
              0,
              false,
              ""));
      return;
    }
    this.save(player, profile);
    this.sync(player);
    WorldSetup.onRaceChosen(player);
    player.displayClientMessage(
        Component.literal(
            "[Learning] Race locked: "
                + parsed.get().id()
                + " · Mode: "
                + LearningProgram.modeLabel(this.examMode(player))),
        false);
    SpellLearnMod.LOGGER.info(
        "Race chosen player={} race={} mode={}",
        new Object[] {player.getName().getString(), profile.raceId(), this.examMode(player)});
  }

  /** Selected program/mode for this player: {@code en} (IELTS) or {@code de} (Deutsch B1→B2). */
  public String examMode(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    LearnerRace race = profile.chosenRace();
    return race == null ? "none" : race.examMode(profile.activeTrack());
  }

  /**
   * Deterministic next task in the ordered German curriculum: the first taught-but-not-passed
   * lesson needs its test, otherwise the first untaught lesson is presented, otherwise a review
   * test over learned lessons is picked.
   */
  public DeutschExamBank.NextTask nextDeutschTask(ServerPlayer player, int tier) {
    LearningProfile profile = this.profile(player);
    GermanDomain german = profile.german();
    if (german == null) {
      return new DeutschExamBank.NextTask("", DeutschExamBank.STAGE_TEST, false);
    }
    long seed =
        player.getUUID().getLeastSignificantBits()
            ^ ((long) player.server.getTickCount() << 21)
            ^ (long) tier * 0x9E3779B97F4A7C15L
            ^ (long) german.courseHash();
    return DeutschExamBank.nextTask(this.course, german.taught(), german.courseDone(), seed);
  }

  /** Chosen German lesson for the next exam in the player's selected tier. */
  public String chooseDeutschLesson(ServerPlayer player, int tier) {
    return this.nextDeutschTask(player, tier).lessonId();
  }

  /** Called by the German exam mode when a player finishes a Deutsch lesson exam. */
  public void onDeutschExamResult(
      ServerPlayer player,
      String lessonId,
      String skillLabel,
      int scorePercent,
      int targetPercent,
      boolean passed,
      String summary) {
    this.onDeutschExamResult(
        player,
        lessonId,
        DeutschExamBank.STAGE_TEST,
        skillLabel,
        scorePercent,
        targetPercent,
        passed,
        summary);
  }

  /** German result with an explicit stage: {@code lesson} teaches, {@code test} marks passed. */
  public void onDeutschExamResult(
      ServerPlayer player,
      String lessonId,
      String stage,
      String skillLabel,
      int scorePercent,
      int targetPercent,
      boolean passed,
      String summary) {
    if (player == null) {
      return;
    }
    LearningProfile profile = this.profile(player);
    GermanDomain german = profile.german();
    if (german == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              "de",
              false,
              "",
              "",
              "Your race does not study German B1→B2.",
              stateCharges(profile, "de"),
              false,
              ""));
      return;
    }
    String normalizedStage =
        DeutschExamBank.STAGE_LESSON.equalsIgnoreCase(stage)
            ? DeutschExamBank.STAGE_LESSON
            : DeutschExamBank.STAGE_TEST;
    SpellLearnMod.LOGGER.info(
        "Deutsch exam player={} lesson={} stage={} skill={} score={} target={} passed={} summary={}",
        new Object[] {
          player.getName().getString(),
          lessonId,
          normalizedStage,
          skillLabel,
          scorePercent,
          targetPercent,
          passed,
          summary == null ? "" : summary
        });
    if (!passed) {
      return;
    }
    boolean lessonStage = DeutschExamBank.STAGE_LESSON.equals(normalizedStage);
    if (lessonId == null || lessonId.isBlank()) {
      return;
    }
    boolean firstLesson = false;
    boolean firstExam = false;
    if (lessonStage) {
      if (german.markTaught(lessonId)) {
        firstLesson = profile.grantReward("course:de:" + lessonId);
      }
    } else {
      if (!german.learned().contains(lessonId)) {
        SpellLearnMod.LOGGER.warn(
            "Rejected Deutsch test result for unlearned lesson={} player={}",
            lessonId,
            player.getName().getString());
        return;
      }
      if (german.completeLesson(lessonId)) {
        firstLesson = profile.grantReward("course:de:" + lessonId);
      }
      firstExam = profile.grantReward("exam:de:" + lessonId);
    }
    this.save(player, profile);
    this.sync(player);
    if (firstLesson) {
      this.runRewards(
          player, Config.REWARD_THEORY_COMMANDS.get(), Map.of("track", "de", "node", lessonId));
    }
    if (firstExam) {
      this.runRewards(
          player,
          Config.REWARD_EXAM_COMMANDS.get(),
          Map.of(
              "track", "de",
              "sessions", "1",
              "exam_points", "2",
              "mistakes", "0"));
    }
  }

  public void onSetProgram(ServerPlayer player, LearningNet.SetProgram packet) {
    LearningProfile profile = this.profile(player);
    String msg =
        profile.raceChosen()
            ? "Race is locked: the learning program cannot be changed."
            : "Choose your race first.";
    this.feedback(
        player, new LearningNet.Feedback(profile.activeTrack(), false, "", "", msg, 0, false, ""));
  }

  public void onSetTrack(ServerPlayer player, LearningNet.SetTrack packet) {
    LearningProfile profile = this.profile(player);
    if (this.catalog.pack(packet.track()) == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown learning track.", 0, false, ""));
      return;
    }
    if (!profile.raceChosen()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Choose your race first.", 0, false, ""));
      return;
    }
    if (!profile.allowsTrack(packet.track())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Your race cannot study this track.",
              stateCharges(profile, profile.activeTrack()),
              false,
              ""));
      return;
    }
    if (profile.chosenRace() == LearnerRace.BOTH) {
      profile.setActiveTrack(packet.track());
    } else if (!packet.track().equals(profile.activeTrack())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Your race is bound to "
                  + profile.activeTrack().toUpperCase(java.util.Locale.ROOT)
                  + ".",
              stateCharges(profile, profile.activeTrack()),
              false,
              ""));
      return;
    }
    this.save(player, profile);
    this.sync(player);
  }

  public void onPractice(ServerPlayer player, LearningNet.Practice packet) {
    LearningProfile profile = this.profile(player);
    LearningPack pack = this.catalog.pack(packet.track());
    if (pack == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown learning track.", 0, false, ""));
      return;
    }
    if (!profile.allowsTrack(packet.track())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              profile.raceChosen()
                  ? "Your race cannot study this track."
                  : "Choose your race first.",
              0,
              false,
              ""));
      return;
    }
    WordEntry word = pack.word(packet.wordId());
    if (word == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown guided practice word.", 0, false, ""));
      return;
    }
    TrackState state = profile.track(packet.track());
    state.day = LocalDate.now().toEpochDay();
    state.wordId = word.id();
    profile.setActiveTrack(packet.track());
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] Guided practice: " + word.prompt()), false);
  }

  public void onSetDebug(ServerPlayer player, LearningNet.SetDebug packet) {
    if (packet.enabled() && !canUseDebug(player)) {
      player.displayClientMessage(
          Component.literal("[Learning] Debug mode requires operator permissions."), false);
      return;
    }
    LearningProfile profile = this.profile(player);
    profile.debug = packet.enabled();
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] Debug mode " + (profile.debug ? "ON" : "OFF")), false);
  }

  public void onArena(ServerPlayer player) {
    if (!canUseDebug(player)) {
      player.displayClientMessage(
          Component.literal("[Learning] Arena setup requires operator permissions."), false);
      return;
    }
    LearningProfile profile = this.profile(player);
    profile.debug = true;
    this.save(player, profile);

    ServerLevel level = player.serverLevel();
    BlockPos center = player.blockPosition();
    int floorY = center.getY() - 1;
    for (int dx = -6; dx <= 6; dx++) {
      for (int dz = -6; dz <= 6; dz++) {
        level.setBlockAndUpdate(
            new BlockPos(center.getX() + dx, floorY, center.getZ() + dz),
            Blocks.SMOOTH_QUARTZ.defaultBlockState());
        for (int dy = 0; dy <= 4; dy++) {
          level.setBlockAndUpdate(
              new BlockPos(center.getX() + dx, floorY + 1 + dy, center.getZ() + dz),
              Blocks.AIR.defaultBlockState());
        }
      }
    }
    for (int dx : new int[] {-5, 5}) {
      for (int dz : new int[] {-5, 5}) {
        level.setBlockAndUpdate(
            new BlockPos(center.getX() + dx, floorY + 1, center.getZ() + dz),
            Blocks.SEA_LANTERN.defaultBlockState());
      }
    }
    BlockPos lectern = new BlockPos(center.getX(), floorY + 1, center.getZ() + 3);
    level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
    level.setBlockAndUpdate(lectern.north(), Blocks.BOOKSHELF.defaultBlockState());
    player.teleportTo(center.getX() + 0.5, floorY + 1, center.getZ() + 0.5);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] Debug arena ready: use the K Codex"), false);
  }

  public void onSyncIelts(ServerPlayer player) {
    this.importIeltsMistakes(player, false);
  }

  private void importIeltsMistakes(ServerPlayer player, boolean silent) {
    LearningPack pack = this.catalog.pack("en");
    if (pack == null) {
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] English pack is missing."), false);
      }
      return;
    }

    LearningProfile profile = this.profile(player);
    EnglishDomain english = profile.english();
    if (english == null || !"en".equals(this.examMode(player))) {
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] English IELTS is not part of your race."), false);
      }
      return;
    }
    IeltsMistakeTracker.Snapshot snapshot =
        IeltsMistakeTracker.reloadAndSnapshot(player.getUUID().toString());
    if (!IeltsImportPolicy.shouldImport(snapshot.totalSessions(), english.lastIeltsSessions())) {
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] No new IELTS sessions to import."), false);
      }
      return;
    }
    int newSessions = snapshot.totalSessions() - Math.max(0, english.lastIeltsSessions());

    List<IeltsMistakeImport.Entry> allEntries = IeltsMistakeImport.entries(snapshot);
    List<IeltsMistake> mistakes =
        IeltsMistakeImport.mistakes(
            IeltsMistakeImport.unseenForSnapshot(
                snapshot, english.ieltsExampleCounts(), english.ieltsCategoryCounts()));
    TrackState state = english.track();
    Map<String, Integer> streaks = new HashMap<>();
    state.words.forEach((id, stat) -> streaks.put(id, stat == null ? 0 : stat.streak));
    List<String> ids = IeltsWordBridge.fromMistakes(mistakes, pack, streaks);
    english.updateIelts(
        snapshot.totalSessions(),
        Math.max(0, newSessions),
        IeltsMistakeImport.counts(allEntries),
        IeltsMistakeImport.categoryCounts(snapshot));
    long day = LocalDate.now().toEpochDay();
    if (ids.isEmpty()) {
      String report = "";
      if (newSessions > 0) {
        report = this.rotateSpellWordsReport(profile, pack, state, player, day, 97L + newSessions);
      }
      this.save(player, profile);
      if (newSessions > 0) {
        this.sync(player);
      }
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] No new IELTS mistakes mapped to English words yet."),
            false);
      }
      if (!report.isBlank()) {
        player.displayClientMessage(Component.literal("[Learning] " + report), false);
      }
      this.runExamRewards(player, newSessions, 0);
      return;
    }

    for (String id : ids) {
      WordStat stat = state.stat(id);
      stat.wrong++;
      stat.lastWrongDay = day;
      if (stat.streak < 3) {
        stat.streak = 0;
        stat.lastStreakDay = Long.MIN_VALUE;
      }
      stat.nextDay = day;
    }
    state.wordId = "";
    String report =
        this.rotateSpellWordsReport(profile, pack, state, player, day, 97L + newSessions);
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] IELTS mistakes imported: " + ids.size() + " word(s)."),
        false);
    if (!report.isBlank()) {
      player.displayClientMessage(Component.literal("[Learning] " + report), false);
    }
    this.runExamRewards(player, newSessions, ids.size());
  }

  public void onReset(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    profile.resetProgress();
    EnglishDomain english = profile.english();
    if (english != null) {
      // Do not immediately re-import mistakes that existed before the reset.
      IeltsMistakeTracker.Snapshot snapshot =
          IeltsMistakeTracker.reloadAndSnapshot(player.getUUID().toString());
      english.updateIelts(
          snapshot.totalSessions(),
          0,
          IeltsMistakeImport.counts(IeltsMistakeImport.entries(snapshot)),
          IeltsMistakeImport.categoryCounts(snapshot));
    }
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] Learning progress reset for your race."), false);
  }

  public void onExamHistory(ServerPlayer player) {
    if (player == null) {
      return;
    }
    List<LearningNet.ExamRecord> records = new ArrayList<>();
    for (IeltsMistakeTracker.ExamHistoryEntry e :
        IeltsMistakeTracker.recentHistory(player.getUUID().toString(), 60)) {
      records.add(
          new LearningNet.ExamRecord(
              e.timestamp(),
              e.player(),
              e.program(),
              e.skill(),
              e.topic(),
              e.bandScore(),
              e.targetScore(),
              e.passed(),
              e.mobName()));
    }
    LearningNet.sendExamHistory(player, new LearningNet.ExamHistoryResponse(records));
  }

  public void onBestiaryRequest(ServerPlayer player) {
    if (player == null) {
      return;
    }
    List<LearningNet.BestiaryEntry> entries = new ArrayList<>();
    for (BestiaryMob mob : this.bestiaryMobs(player)) {
      int wins = BestiaryProgress.wins(player, mob.id());
      entries.add(
          new LearningNet.BestiaryEntry(
              mob.id().toString(), mob.tier(), wins, mob.required(), mob.hostile()));
    }
    LearningNet.sendBestiary(player, new LearningNet.BestiaryResponse(entries));
  }

  private List<BestiaryMob> bestiaryMobs(ServerPlayer player) {
    if (this.bestiaryMobs != null) {
      return this.bestiaryMobs;
    }
    List<BestiaryMob> list = new ArrayList<>();
    ServerLevel level = player.server.overworld();
    for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
      if (type == null) {
        continue;
      }
      net.minecraft.resources.ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(type);
      if (id == null) {
        continue;
      }
      // EntityType#getBaseClass() returns Entity.class for all modern entity types. Build a
      // throwaway server-side instance to distinguish real Mob types (including villagers,
      // golems and modded mobs in MISC category) from projectiles, items and vehicles.
      boolean isMob;
      try {
        Entity created = type.create(level);
        isMob = created instanceof Mob;
      } catch (Throwable ignored) {
        isMob = false;
      }
      if (!isMob) {
        continue;
      }
      boolean hostile = type.getCategory() == MobCategory.MONSTER;
      int tier = BestiaryProgress.tier(id, hostile);
      int required = BestiaryProgress.required(id, hostile);
      list.add(new BestiaryMob(id, tier, required, hostile));
    }
    list.sort(java.util.Comparator.comparing(mob -> mob.id().toString()));
    this.bestiaryMobs = List.copyOf(list);
    return this.bestiaryMobs;
  }

  private record BestiaryMob(
      net.minecraft.resources.ResourceLocation id, int tier, int required, boolean hostile) {}

  public void onStats(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    String active = profile.activeTrack();
    LearningPack pack = active.isBlank() ? null : this.catalog.pack(active);
    if (pack == null || profile.track(active) == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              active,
              false,
              "",
              "",
              profile.raceChosen() ? "No active learning track." : "Choose your race first.",
              0,
              false,
              ""));
      return;
    }
    long day = LocalDate.now().toEpochDay();
    long now = System.currentTimeMillis();
    TrackState state = profile.track(active);
    String beforeChoice = state.day + ":" + state.wordId;
    WordEntry current = WordPlanner.choose(pack, state, player.getUUID(), day);
    boolean choiceChanged = !beforeChoice.equals(state.day + ":" + state.wordId);
    if (choiceChanged) {
      this.save(player, profile);
    }
    LearningStats stats = LearningStats.of(pack, state, day);
    long cooldownSec = (LearningRules.cooldownRemainingMs(state, now) + 999L) / 1000L;
    List<TheoryNode> theoryNodes = this.theory.forTrack(pack.id());
    String theorySummary =
        theoryNodes.isEmpty()
            ? ""
            : " · theory "
                + TheoryProgress.completedCount(theoryNodes, state.theoryDone)
                + "/"
                + theoryNodes.size();
    String message =
        pack.id().toUpperCase(java.util.Locale.ROOT)
            + " · "
            + stats.compact()
            + " · charges "
            + state.charges
            + " · today "
            + LearningRules.dailyCorrect(state, day)
            + "/"
            + LearningRules.dailyGoal(pack.id())
            + (state.dayStreak > 0 ? " · streak " + state.dayStreak : "")
            + (cooldownSec > 0 ? " · cooldown " + cooldownSec + "s" : "")
            + theorySummary
            + (current == null ? "" : " · current: " + current.prompt());
    this.feedback(
        player,
        new LearningNet.Feedback(
            active,
            true,
            "",
            "",
            message,
            state.charges,
            false,
            current == null ? "" : current.spell()));
    if (choiceChanged) {
      this.sync(player);
    }
  }

  public void onTheoryProgress(ServerPlayer player, LearningNet.TheoryProgress packet) {
    LearningProfile profile = this.profile(player);
    TheoryNode node = this.theory.find(packet.track(), packet.nodeId());
    if (node == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown theory node.", 0, false, ""));
      return;
    }
    if (!profile.allowsTrack(packet.track())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Track is not assigned to this player.",
              stateCharges(profile, packet.track()),
              false,
              ""));
      return;
    }
    TrackState state = profile.track(packet.track());
    if (packet.completed()) {
      List<String> missing = TheoryProgress.missingPrerequisites(node, state.theoryDone);
      if (!missing.isEmpty()) {
        List<String> titles = new ArrayList<>();
        for (String id : missing) {
          TheoryNode prerequisite = this.theory.find(packet.track(), id);
          titles.add(prerequisite == null ? id : prerequisite.title());
        }
        this.feedback(
            player,
            new LearningNet.Feedback(
                packet.track(),
                false,
                "",
                "",
                "Theory locked. Finish first: " + String.join(", ", titles),
                state.charges,
                false,
                ""));
        return;
      }
      if (state.theoryDone.contains(node.id())) {
        this.feedback(
            player,
            new LearningNet.Feedback(
                packet.track(),
                true,
                "",
                "",
                "Theory already completed: " + node.title(),
                state.charges,
                false,
                ""));
        return;
      }
      String practiceId = node.practiceWordId();
      if (practiceId != null && !practiceId.isBlank()) {
        WordStat practiceStat = state.words.get(practiceId);
        if (practiceStat == null || practiceStat.correct <= 0) {
          LearningPack pack = this.catalog.pack(packet.track());
          WordEntry word = pack == null ? null : pack.word(practiceId);
          String prompt = word == null ? practiceId : word.prompt();
          this.feedback(
              player,
              new LearningNet.Feedback(
                  packet.track(),
                  false,
                  "",
                  "",
                  "Practice the guided word first: press P in Theory Book and recall \""
                      + prompt
                      + "\".",
                  state.charges,
                  false,
                  ""));
          return;
        }
      }
      state.theoryDone.add(node.id());
      state.theoryRewarded.add(node.id());
      boolean firstTheoryReward = profile.grantReward("theory:" + packet.track() + ":" + node.id());
      this.save(player, profile);
      this.sync(player);
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              true,
              "",
              "",
              "Theory completed: " + node.title(),
              state.charges,
              false,
              ""));
      if (firstTheoryReward) {
        this.runRewards(
            player,
            Config.REWARD_THEORY_COMMANDS.get(),
            Map.of("track", packet.track(), "node", node.id()));
      }
      return;
    }

    if (!TheoryProgress.removeWithDependents(
        this.theory.forTrack(packet.track()), state.theoryDone, node.id())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              true,
              "",
              "",
              "Theory is not marked done: " + node.title(),
              state.charges,
              false,
              ""));
      return;
    }
    this.save(player, profile);
    this.sync(player);
    this.feedback(
        player,
        new LearningNet.Feedback(
            packet.track(),
            true,
            "",
            "",
            "Theory reopened: " + node.title(),
            state.charges,
            false,
            ""));
  }

  public void onCourseProgress(ServerPlayer player, LearningNet.CourseProgress packet) {
    LearningProfile profile = this.profile(player);
    CourseCatalog.Lesson lesson = this.course.lesson(packet.lessonId());
    if (lesson == null) {
      this.feedback(
          player,
          new LearningNet.Feedback("de", false, "", "", "Unknown course lesson.", 0, false, ""));
      return;
    }
    GermanDomain german = profile.german();
    if (german == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              "de",
              false,
              "",
              "",
              "Your race does not study German B1→B2.",
              stateCharges(profile, "de"),
              false,
              ""));
      return;
    }
    if (packet.completed()) {
      if (!german.markTaught(lesson.id())) {
        this.feedback(
            player,
            new LearningNet.Feedback(
                "de",
                true,
                "",
                "",
                "Lesson already learned: " + lesson.title(),
                stateCharges(profile, "de"),
                false,
                ""));
        return;
      }
      boolean first = profile.grantReward("course:de:" + lesson.id());
      this.save(player, profile);
      this.sync(player);
      this.feedback(
          player,
          new LearningNet.Feedback(
              "de",
              true,
              "",
              "",
              "Lesson learned: " + lesson.title(),
              stateCharges(profile, "de"),
              false,
              ""));
      if (first) {
        this.runRewards(
            player,
            Config.REWARD_THEORY_COMMANDS.get(),
            Map.of("track", "de", "node", lesson.id()));
      }
      return;
    }
    if (!german.forgetLesson(lesson.id())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              "de",
              true,
              "",
              "",
              "Lesson is not marked learned: " + lesson.title(),
              stateCharges(profile, "de"),
              false,
              ""));
      return;
    }
    this.save(player, profile);
    this.sync(player);
    this.feedback(
        player,
        new LearningNet.Feedback(
            "de",
            true,
            "",
            "",
            "Lesson reset: " + lesson.title(),
            stateCharges(profile, "de"),
            false,
            ""));
  }

  public void onAttempt(ServerPlayer player, LearningNet.Attempt packet) {
    LearningProfile profile = this.profile(player);
    LearningPack pack = this.catalog.pack(packet.track());
    if (pack == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown learning track.", 0, false, ""));
      return;
    }
    if (!profile.allowsTrack(packet.track())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Track is not assigned to this player.",
              0,
              false,
              ""));
      return;
    }

    long day = LocalDate.now().toEpochDay();
    TrackState state = profile.track(packet.track());
    ensureSpellBindings(profile, pack, state, player, day);
    WordEntry current = WordPlanner.choose(pack, state, player.getUUID(), day);
    if (current == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "No words loaded for this track.", 0, false, ""));
      return;
    }
    if (!current.id().equals(packet.wordId())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "This word changed. Try the new prompt.",
              state.charges,
              false,
              current.spell()));
      this.sync(player);
      return;
    }

    // Source 1 = voice/STT: spelling differences such as dropped umlauts must not fail recall.
    boolean success =
        packet.source() == 1
            ? AnswerNormalizer.matchesAnySpoken(packet.answer(), current.word(), current.accept())
            : AnswerNormalizer.matchesAny(packet.answer(), current.word(), current.accept());

    WordStat stat = state.stat(current.id());
    stat.lastDay = day;
    boolean wasMastered = stat.streak >= 3;
    boolean firstCorrect = false;
    boolean firstMastery = false;
    boolean goalMet = false;
    boolean cast = false;
    boolean masteredNow = false;
    boolean batchUnlocked = false;
    int unlockedWords = 0;
    int unlockedBatch = 0;
    int totalBatches = WordPlanner.batchCount(pack);
    String grimoireReport = "";
    String message;
    String responseSpell = WordBindings.boundSpellForWord(state.spellBindings, current.id());
    if (responseSpell.isBlank()) {
      responseSpell = current.spell();
    }

    if (success) {
      int activeBefore = WordPlanner.availableWords(pack, state).size();
      boolean firstCorrectToday = stat.lastCorrectDay != day;
      LearningRules.applyCorrect(state, stat, day);
      firstCorrect = profile.grantReward("recall:" + packet.track());
      int activeAfter = WordPlanner.availableWords(pack, state).size();
      batchUnlocked = activeAfter > activeBefore;
      unlockedWords = activeAfter;
      unlockedBatch = WordPlanner.currentBatch(pack, state);
      boolean nowMastered = stat.streak >= 3;
      masteredNow = !wasMastered && nowMastered;
      String masterySuffix = "";
      if (masteredNow) {
        boolean firstMasteryFlag = !stat.masteryRewarded;
        stat.masteryRewarded = true;
        firstMastery = profile.grantReward("mastery:" + packet.track() + ":" + current.id());
        masterySuffix = firstMasteryFlag ? " · Mastered ★" : " · Mastered again";
      }
      if (batchUnlocked) {
        masterySuffix +=
            " · Batch "
                + unlockedBatch
                + "/"
                + totalBatches
                + " unlocked ("
                + unlockedWords
                + " words)";
      }
      if (firstCorrectToday && LearningRules.recordDailyCorrect(state, packet.track(), day)) {
        state.charges = LearningRules.MAX_CHARGES;
        masterySuffix += " · Daily goal! Streak " + state.dayStreak;
        goalMet = profile.grantReward("goal:" + packet.track() + ":" + day);
      }
      state.wordId = "";
      WordEntry next =
          WordPlanner.chooseExcluding(pack, state, player.getUUID(), day, current.id());
      if (next != null) {
        state.day = day;
        state.wordId = next.id();
      }
      message = "Correct: " + current.word() + ". +2 charges" + masterySuffix;
    } else {
      LearningRules.applyWrong(state, stat, day);
      state.wordId = "";
      WordEntry next =
          WordPlanner.chooseExcluding(pack, state, player.getUUID(), day, current.id());
      if (next != null) {
        state.day = day;
        state.wordId = next.id();
      }
      message = "Not quite. Correct answer: " + current.word();
    }
    if (!success || masteredNow) {
      long salt = 41L + stat.wrong * 3L + stat.correct;
      grimoireReport = this.rotateSpellWordsReport(profile, pack, state, player, day, salt);
    }

    this.save(player, profile);
    this.feedback(
        player,
        new LearningNet.Feedback(
            packet.track(),
            success,
            current.word(),
            current.example(),
            message,
            state.charges,
            cast,
            responseSpell));
    this.sync(player);
    if (batchUnlocked) {
      player.displayClientMessage(
          Component.literal(
              "[Learning] Dictionary updated: batch "
                  + unlockedBatch
                  + "/"
                  + totalBatches
                  + " unlocked ("
                  + unlockedWords
                  + " active words)."),
          false);
    }
    if (!grimoireReport.isBlank()) {
      player.displayClientMessage(
          Component.literal("[Learning] Grimoire updated from your mistakes and progress."), false);
    }
    if (firstCorrect) {
      this.runRewards(
          player,
          Config.REWARD_FIRST_CORRECT_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "word", current.id(),
              "word_text", current.word(),
              "spell", responseSpell));
    }
    if (firstMastery) {
      this.runRewards(
          player,
          Config.REWARD_MASTERY_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "word", current.id(),
              "word_text", current.word(),
              "spell", responseSpell));
    }
    if (goalMet) {
      this.runRewards(
          player,
          Config.REWARD_DAILY_GOAL_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "streak", String.valueOf(state.dayStreak),
              "daily_goal", String.valueOf(LearningRules.dailyGoal(packet.track()))));
    }
  }

  public void onVoiceCast(ServerPlayer player, LearningNet.VoiceCast packet) {
    LearningProfile profile = this.profile(player);
    LearningPack pack = this.catalog.pack(packet.track());
    if (pack == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown learning track.", 0, false, ""));
      return;
    }
    if (!profile.allowsTrack(packet.track())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Track is not assigned to this player.",
              0,
              false,
              ""));
      return;
    }
    long day = LocalDate.now().toEpochDay();
    TrackState state = profile.track(packet.track());
    Optional<IronSpellsBridge.BookSnapshot> bookOpt = IronSpellsBridge.equippedBook(player);
    if (bookOpt.isEmpty()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Equip an Iron's spellbook (Curios G or hold it) to cast its spells by voice.",
              state.charges,
              false,
              ""));
      return;
    }
    IronSpellsBridge.BookSnapshot book = bookOpt.get();
    ensureSpellBindings(pack, state, book.spellIds(), player.getUUID(), day);
    String answer = packet.answer() == null ? "" : packet.answer().strip();
    String matchedSpell = "";
    WordEntry matchedWord = null;
    if (state.spellBindings != null) {
      for (String spellId : book.spellIds()) {
        String wordId = state.spellBindings.get(spellId);
        if (wordId == null || wordId.isBlank()) {
          continue;
        }
        WordEntry word = pack.word(wordId);
        if (word != null && AnswerNormalizer.matchesAnySpoken(answer, word.word(), word.accept())) {
          matchedSpell = spellId;
          matchedWord = word;
          break;
        }
      }
    }
    if (matchedSpell.isBlank() || matchedWord == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "No bound spell word recognized. Open the Grimoire (K → L) to check your spellbook words.",
              state.charges,
              false,
              ""));
      return;
    }
    int level = book.levelOf(matchedSpell);
    if (level <= 0) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "This spell is no longer in your equipped Iron's spellbook.",
              state.charges,
              false,
              matchedSpell));
      return;
    }
    if (state.charges <= 0) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "No charges. Recall words with V or P to recharge.",
              0,
              false,
              matchedSpell));
      return;
    }
    int difficulty = WordDifficulty.of(matchedWord);
    IronSpellsBridge.CastOutcome outcome = IronSpellsBridge.cast(player, book, matchedSpell, level);
    if (outcome != IronSpellsBridge.CastOutcome.SUCCESS) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              castFailureMessage(outcome),
              state.charges,
              false,
              matchedSpell));
      return;
    }
    if (!profile.debug) {
      LearningRules.spendCharge(state);
      state.cooldownUntilMs = 0L;
    }
    boolean firstCast = profile.grantReward("spellcast:" + packet.track() + ":" + matchedSpell);
    this.save(player, profile);
    String castMessage =
        (profile.debug ? "Debug cast: " : "Cast: ")
            + this.spellLabel(matchedSpell, level)
            + " ["
            + WordDifficulty.label(difficulty)
            + "] via Iron's spellbook"
            + (profile.debug ? "" : " · -1 charge");
    this.feedback(
        player,
        new LearningNet.Feedback(
            packet.track(), true, "", "", castMessage, state.charges, true, matchedSpell));
    this.sync(player);
    if (firstCast) {
      this.runRewards(
          player,
          Config.REWARD_SPELL_CAST_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "spell", matchedSpell,
              "level", String.valueOf(level),
              "word", matchedWord.id(),
              "word_text", matchedWord.word()));
    }
  }

  public void onCast(ServerPlayer player, LearningNet.Cast packet) {
    LearningProfile profile = this.profile(player);
    LearningPack pack = this.catalog.pack(packet.track());
    if (pack == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown learning track.", 0, false, ""));
      return;
    }
    if (!profile.allowsTrack(packet.track())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Track is not assigned to this player.",
              0,
              false,
              ""));
      return;
    }
    TrackState state = profile.track(packet.track());
    Optional<IronSpellsBridge.BookSnapshot> bookOpt = IronSpellsBridge.equippedBook(player);
    if (bookOpt.isEmpty()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Equip an Iron's spellbook (Curios G or hold it) to cast its spells by voice.",
              state.charges,
              false,
              ""));
      return;
    }
    if (!profile.debug) {
      this.save(player, profile);
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Spells are voice-only: press R and say the word bound to your spellbook.",
              state.charges,
              false,
              ""));
      return;
    }
    IronSpellsBridge.BookSnapshot book = bookOpt.get();
    ensureSpellBindings(
        pack, state, book.spellIds(), player.getUUID(), LocalDate.now().toEpochDay());
    String spell = "";
    for (String spellId : book.spellIds()) {
      String wordId = state.spellBindings == null ? null : state.spellBindings.get(spellId);
      if (wordId != null && !wordId.isBlank()) {
        spell = spellId;
        break;
      }
    }
    if (spell.isBlank()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "No bound spell words in the equipped spellbook.",
              state.charges,
              false,
              ""));
      return;
    }
    int debugLevel = Math.max(1, book.levelOf(spell));
    IronSpellsBridge.CastOutcome outcome = IronSpellsBridge.cast(player, book, spell, debugLevel);
    if (outcome != IronSpellsBridge.CastOutcome.SUCCESS) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              castFailureMessage(outcome),
              state.charges,
              false,
              spell));
      return;
    }
    this.save(player, profile);
    this.feedback(
        player,
        new LearningNet.Feedback(
            packet.track(),
            true,
            "",
            "",
            "Debug cast: " + this.spellLabel(spell, debugLevel) + " via Iron's spellbook",
            state.charges,
            true,
            spell));
  }

  private static String castFailureMessage(IronSpellsBridge.CastOutcome outcome) {
    return switch (outcome) {
      case NOT_CASTING -> "Already casting another spell.";
      case UNKNOWN_SPELL -> "Unknown Iron's spell in the equipped spellbook.";
      case UNAVAILABLE -> "Iron's Spells is not installed.";
      default -> "Iron's spell could not be cast (mana, cooldown or conditions).";
    };
  }

  private String spellLabel(String spellId, int level) {
    return WordBindings.prettyName(spellId) + " Lv" + Math.max(1, level);
  }

  private void runExamRewards(ServerPlayer player, int sessions, int mistakes) {
    if (sessions <= 0) {
      return;
    }
    this.runRewards(
        player,
        Config.REWARD_EXAM_COMMANDS.get(),
        Map.of(
            "track", "en",
            "sessions", String.valueOf(sessions),
            "exam_points", String.valueOf(Math.max(0, sessions) * 2),
            "mistakes", String.valueOf(mistakes)));
  }

  private void runRewards(
      ServerPlayer player, List<? extends String> templates, Map<String, String> extras) {
    if (templates == null || templates.isEmpty()) {
      return;
    }
    Map<String, String> values = new HashMap<>();
    values.put(LearningRewards.PLACEHOLDER_PLAYER, player.getGameProfile().getName());
    values.put(LearningRewards.PLACEHOLDER_UUID, player.getUUID().toString());
    values.putAll(extras);
    List<String> commands = LearningRewards.expand(templates, values);
    for (String command : commands) {
      try {
        CommandSourceStack source =
            player.createCommandSourceStack().withPermission(4).withSuppressedOutput();
        player.server.getCommands().performPrefixedCommand(source, command);
        SpellLearnMod.LOGGER.info(
            "Learning reward command for {}: {}", player.getGameProfile().getName(), command);
      } catch (RuntimeException e) {
        SpellLearnMod.LOGGER.warn(
            "Learning reward command failed for {}: {}",
            player.getGameProfile().getName(),
            command,
            e);
      }
    }
  }

  private List<String> equippedSpellIds(ServerPlayer player) {
    return IronSpellsBridge.equippedBook(player)
        .map(IronSpellsBridge.BookSnapshot::spellIds)
        .orElse(List.of());
  }

  private Map<String, Integer> equippedSpellLevels(ServerPlayer player) {
    Map<String, Integer> out = new LinkedHashMap<>();
    IronSpellsBridge.equippedBook(player)
        .ifPresent(
            book -> {
              for (IronSpellsBridge.BookSpell spell : book.spells()) {
                out.put(spell.id(), spell.level());
              }
            });
    return out;
  }

  private void ensureSpellBindings(
      LearningProfile profile, LearningPack pack, TrackState state, ServerPlayer player, long day) {
    this.ensureSpellBindings(pack, state, this.equippedSpellIds(player), player.getUUID(), day);
  }

  private void ensureSpellBindings(
      LearningPack pack, TrackState state, List<String> spellIds, UUID player, long day) {
    if (pack == null || state == null) {
      return;
    }
    if (state.spellBindings == null) {
      state.spellBindings = new HashMap<>();
    }
    Set<String> active = new HashSet<>(spellIds == null ? List.of() : spellIds);
    boolean valid = state.spellBindings.size() == active.size();
    if (valid) {
      for (String spellId : active) {
        String wordId = state.spellBindings.get(spellId);
        if (wordId == null || wordId.isBlank() || pack.word(wordId) == null) {
          valid = false;
          break;
        }
      }
    }
    if (!valid) {
      Map<String, String> chosen =
          WordBindings.chooseBindings(
              pack,
              state,
              spellIds == null ? List.of() : spellIds,
              state.spellBindings,
              bindingSeed(player, pack.id(), day, 0L));
      state.spellBindings.clear();
      state.spellBindings.putAll(chosen);
    }
  }

  private void rotateSpellWords(
      LearningProfile profile,
      LearningPack pack,
      TrackState state,
      ServerPlayer player,
      long day,
      long salt) {
    if (pack == null || state == null) {
      return;
    }
    if (state.spellBindings == null) {
      state.spellBindings = new HashMap<>();
    }
    List<String> spellIds = this.equippedSpellIds(player);
    Map<String, String> chosen =
        WordBindings.chooseBindings(
            pack,
            state,
            spellIds,
            state.spellBindings,
            bindingSeed(player.getUUID(), pack.id(), day, salt));
    state.spellBindings.clear();
    state.spellBindings.putAll(chosen);
  }

  private String rotateSpellWordsReport(
      LearningProfile profile,
      LearningPack pack,
      TrackState state,
      ServerPlayer player,
      long day,
      long salt) {
    if (pack == null || state == null) {
      return "";
    }
    Map<String, String> before =
        state.spellBindings == null ? Map.of() : new HashMap<>(state.spellBindings);
    List<String> spellIds = this.equippedSpellIds(player);
    this.rotateSpellWords(profile, pack, state, player, day, salt);
    return this.bindingChangeReport(pack, spellIds, before, state.spellBindings);
  }

  private String bindingChangeReport(
      LearningPack pack,
      List<String> spellIds,
      Map<String, String> before,
      Map<String, String> after) {
    if (pack == null || after == null || spellIds == null) {
      return "";
    }
    List<String> changes = new ArrayList<>();
    for (String spellId : spellIds) {
      String oldId = before == null ? null : before.get(spellId);
      String newId = after.get(spellId);
      if (newId == null || newId.isBlank() || newId.equals(oldId)) {
        continue;
      }
      WordEntry oldWord = oldId == null || oldId.isBlank() ? null : pack.word(oldId);
      WordEntry newWord = pack.word(newId);
      String oldLabel = oldWord == null ? "—" : oldWord.word();
      String newLabel = newWord == null ? newId : newWord.word();
      int difficulty =
          newWord == null ? WordDifficulty.targetForSpell(spellId) : WordDifficulty.of(newWord);
      changes.add(
          WordBindings.prettyName(spellId)
              + ": "
              + oldLabel
              + " → "
              + newLabel
              + " ["
              + WordDifficulty.label(difficulty)
              + "]");
    }
    return changes.isEmpty() ? "" : "Spell words changed: " + String.join("; ", changes);
  }

  private static long bindingSeed(UUID player, String trackId, long day, long salt) {
    return player.getLeastSignificantBits()
        ^ ((long) trackId.hashCode() << 32)
        ^ day
        ^ (salt * 0x9E3779B97F4A7C15L);
  }

  private int spellDifficulty(LearningPack pack, TrackState state, String spellId) {
    WordEntry word = WordBindings.boundWord(pack, state, spellId);
    return word == null ? WordDifficulty.targetForSpell(spellId) : WordDifficulty.of(word);
  }

  private int progressPoints(LearningProfile profile, String trackId) {
    LearningPack pack = this.catalog.pack(trackId);
    if (pack == null) {
      return 0;
    }
    TrackState state = profile.track(trackId);
    long day = LocalDate.now().toEpochDay();
    int mastered = LearningStats.of(pack, state, day).mastered();
    if ("de".equals(trackId)) {
      GermanDomain german = profile.german();
      int lessons = german == null ? 0 : german.learnedCount();
      return lessons + mastered / 4;
    }
    List<TheoryNode> nodes = this.theory.forTrack(trackId);
    if (nodes.isEmpty()) {
      EnglishDomain english = profile.english();
      int ielts = english == null ? 0 : Math.max(0, english.ieltsSessionsEarned());
      return mastered / 3 + ielts;
    }
    return TheoryProgress.completedCount(nodes, state.theoryDone) + mastered / 4;
  }

  private void sync(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    long day = LocalDate.now().toEpochDay();
    long nowMs = System.currentTimeMillis();
    Optional<IronSpellsBridge.BookSnapshot> bookOpt = IronSpellsBridge.equippedBook(player);
    this.equippedBookSignatures.put(
        player.getUUID(), bookOpt.map(IronSpellsBridge::signature).orElse(""));
    List<String> spellIds = bookOpt.map(IronSpellsBridge.BookSnapshot::spellIds).orElse(List.of());
    Map<String, Integer> spellLevels = new LinkedHashMap<>();
    bookOpt.ifPresent(
        book -> {
          for (IronSpellsBridge.BookSpell spell : book.spells()) {
            spellLevels.put(spell.id(), spell.level());
          }
        });
    List<LearningNet.TrackView> views = new ArrayList<>();

    for (LearningPack pack : this.catalog.packs()) {
      if (!profile.allowsTrack(pack.id())) {
        continue;
      }
      TrackState state = profile.track(pack.id());
      if (state == null) {
        continue;
      }
      ensureSpellBindings(pack, state, spellIds, player.getUUID(), day);
      WordEntry word = WordPlanner.choose(pack, state, player.getUUID(), day);
      if (word == null) {
        continue;
      }
      LearningStats stats = LearningStats.of(pack, state, day);
      views.add(
          new LearningNet.TrackView(
              pack.id(),
              pack.title(),
              pack.language(),
              word.id(),
              word.prompt(),
              word.spell(),
              state.charges,
              List.copyOf(state.theoryDone),
              LearningRules.cooldownRemainingMs(state, nowMs),
              stats.total(),
              stats.mastered(),
              stats.due(),
              LearningRules.dailyCorrect(state, day),
              LearningRules.dailyGoal(pack.id()),
              state.dayStreak,
              pack.words().size(),
              WordPlanner.currentBatch(pack, state),
              WordPlanner.batchCount(pack)));
    }

    String active = profile.activeTrack();
    Map<String, String> activeBindings = Map.of();
    TrackState activeState = active.isBlank() ? null : profile.track(active);
    if (activeState != null && activeState.spellBindings != null) {
      activeBindings = Map.copyOf(activeState.spellBindings);
    }
    // The client course UI shows every learned lesson (taught or passed).
    Set<String> courseDone = profile.german() == null ? Set.of() : profile.german().learned();
    this.save(player, profile);
    LearningNet.sendSync(
        player,
        new LearningNet.Sync(
            List.copyOf(views),
            active,
            profile.raceId(),
            profile.debug,
            spellLevels,
            activeBindings,
            active.isBlank() ? 0 : this.progressPoints(profile, active),
            courseDone));
  }

  private void feedback(ServerPlayer player, LearningNet.Feedback feedback) {
    LearningNet.sendFeedback(player, feedback);
  }

  private static int stateCharges(LearningProfile profile, String track) {
    TrackState state = profile.track(track);
    return state == null ? 0 : state.charges;
  }

  private List<String> knownTracks() {
    List<String> out = new ArrayList<>();
    for (LearningPack pack : this.catalog.packs()) {
      out.add(pack.id());
    }
    return out;
  }

  private static boolean canUseDebug(ServerPlayer player) {
    return player.hasPermissions(2) || !player.server.isDedicatedServer();
  }

  private LearningProfile profile(ServerPlayer player) {
    return this.cache.computeIfAbsent(
        player.getUUID(),
        ignored -> {
          LegacyMigration.migratePlayer(player);
          CompoundTag persisted = player.getPersistentData().getCompound("PlayerPersisted");
          return LearningProfileCodec.decode(persisted.getString(TAG));
        });
  }

  private void save(ServerPlayer player, LearningProfile profile) {
    this.cache.put(player.getUUID(), profile);
    this.persist(player, profile);
  }

  private void persist(ServerPlayer player, LearningProfile profile) {
    CompoundTag persisted = player.getPersistentData().getCompound("PlayerPersisted");
    persisted.putString(TAG, LearningProfileCodec.encode(profile));
    player.getPersistentData().put("PlayerPersisted", persisted);
  }
}
