package com.freestyle.mod.learning.server;

import com.freestyle.mod.Config;
import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.IeltsMistake;
import com.freestyle.mod.battle.IeltsMistakeTracker;
import com.freestyle.mod.learning.adapter.ielts.IeltsMistakeImport;
import com.freestyle.mod.learning.adapter.ielts.IeltsWordBridge;
import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.SpellCatalog;
import com.freestyle.mod.learning.api.TheoryNode;
import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.content.CourseCatalog;
import com.freestyle.mod.learning.content.DeutschExamBank;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.content.TheoryCatalog;
import com.freestyle.mod.learning.core.AnswerNormalizer;
import com.freestyle.mod.learning.core.IeltsImportPolicy;
import com.freestyle.mod.learning.core.LearningProfile;
import com.freestyle.mod.learning.core.LearningProfileCodec;
import com.freestyle.mod.learning.core.LearningProgram;
import com.freestyle.mod.learning.core.LearningRewards;
import com.freestyle.mod.learning.core.LearningRules;
import com.freestyle.mod.learning.core.LearningStats;
import com.freestyle.mod.learning.core.SpellProgression;
import com.freestyle.mod.learning.core.TheoryProgress;
import com.freestyle.mod.learning.core.TrackState;
import com.freestyle.mod.learning.core.WordDifficulty;
import com.freestyle.mod.learning.core.WordPlanner;
import com.freestyle.mod.learning.core.WordStat;
import com.freestyle.mod.learning.net.LearningNet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Server-side owner of the additive English/German vocabulary-spell loop.
 *
 * <p>It does not touch BattleManager or the existing IELTS exam flow. Profiles live in the player's
 * persistent data, so this works in singleplayer and on a dedicated server without an external
 * database.
 */
public final class LearningService {
  private static final String TAG = "freestyle_learning";

  private final LearningCatalog catalog = LearningCatalog.loadDefault();
  private final TheoryCatalog theory = TheoryCatalog.loadDefault();
  private final CourseCatalog course = CourseCatalog.loadDefault();
  private final SpellCatalog spells = new SpellCatalog();
  private final Map<UUID, LearningProfile> cache = new HashMap<>();

  public LearningService() {
    if (catalog.isEmpty()) {
      FreestyleMod.LOGGER.warn("Learning catalog is empty; English/German spell loop disabled");
    }
  }

  @SubscribeEvent
  public void onLogin(PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof ServerPlayer player) {
      this.sync(player);
      this.importIeltsMistakes(player, true);
    }
  }

  @SubscribeEvent
  public void onLogout(PlayerLoggedOutEvent event) {
    if (event.getEntity() instanceof ServerPlayer player) {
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
      if (!LearningProgram.allows(profile.programTracks, pack.id())) {
        continue;
      }
      TrackState state = profile.tracks.get(pack.id());
      if (LearningRules.needsDailyRefresh(state, today)) {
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

  /** Selected program/mode for this player: {@code en} (IELTS) or {@code de} (Deutsch B1→B2). */
  public String examMode(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    return LearningProgram.examMode(profile.programTracks, profile.activeTrack);
  }

  /** Chosen German lesson for the next exam in the player's selected tier. */
  public String chooseDeutschLesson(ServerPlayer player, int tier) {
    LearningProfile profile = this.profile(player);
    long seed =
        player.getUUID().getLeastSignificantBits()
            ^ ((long) player.server.getTickCount() << 21)
            ^ (long) tier * 0x9E3779B97F4A7C15L
            ^ (long) (profile.courseDone == null ? 0 : profile.courseDone.hashCode());
    return DeutschExamBank.pickLessonId(this.course, profile.courseDone, tier, seed);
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
    if (player == null) {
      return;
    }
    LearningProfile profile = this.profile(player);
    FreestyleMod.LOGGER.info(
        "Deutsch exam player={} lesson={} skill={} score={} target={} passed={} summary={}",
        new Object[] {
          player.getName().getString(),
          lessonId,
          skillLabel,
          scorePercent,
          targetPercent,
          passed,
          summary == null ? "" : summary
        });
    if (!passed) {
      return;
    }
    boolean firstLesson = false;
    boolean firstExam = false;
    if (lessonId != null && !lessonId.isBlank()) {
      if (profile.courseDone.add(lessonId)) {
        firstLesson = profile.rewardLedger.add("course:de:" + lessonId);
      }
      firstExam = profile.rewardLedger.add("exam:de:" + lessonId);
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
    Optional<Set<String>> parsed = LearningProgram.parse(packet.program(), this.knownTracks());
    if (parsed.isEmpty()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack,
              false,
              "",
              "",
              "Unknown learning program. Use en, de or both.",
              0,
              false,
              ""));
      return;
    }
    profile.programTracks = new HashSet<>(parsed.get());
    profile.activeTrack =
        LearningProgram.resolveActive(
            profile.programTracks, profile.activeTrack, this.knownTracks());
    boolean cancelledTrial =
        profile.trialSpell != null
            && !profile.trialSpell.isBlank()
            && (!LearningProgram.allows(profile.programTracks, profile.trialTrack)
                || !profile.activeTrack.equals(profile.trialTrack));
    if (cancelledTrial) {
      TrackState trialState = profile.tracks.get(profile.trialTrack);
      if (trialState != null) {
        trialState.wordId = "";
      }
      profile.clearTrial();
    }
    this.save(player, profile);
    this.sync(player);
    String programMessage =
        "[Learning] Program: "
            + LearningProgram.describe(profile.programTracks)
            + " · Mode: "
            + LearningProgram.modeLabel(
                LearningProgram.examMode(profile.programTracks, profile.activeTrack));
    if (cancelledTrial) {
      programMessage += " · active skill test cancelled";
    }
    player.displayClientMessage(Component.literal(programMessage), false);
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
    if (!LearningProgram.allows(profile.programTracks, packet.track())) {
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
    boolean cancelledTrial =
        profile.trialSpell != null
            && !profile.trialSpell.isBlank()
            && !packet.track().equals(profile.trialTrack);
    if (cancelledTrial) {
      profile.clearTrial();
    }
    profile.activeTrack = packet.track();
    this.save(player, profile);
    this.sync(player);
    if (cancelledTrial) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              true,
              "",
              "",
              "Track changed — active skill test cancelled.",
              stateCharges(profile, packet.track()),
              false,
              ""));
    }
  }

  public void onPractice(ServerPlayer player, LearningNet.Practice packet) {
    LearningProfile profile = this.profile(player);
    if (profile.trialSpell != null && !profile.trialSpell.isBlank()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack,
              false,
              "",
              "",
              "Skill test in progress. Finish it or cancel it in the Grimoire (K → L).",
              stateCharges(profile, profile.activeTrack),
              false,
              profile.trialSpell));
      return;
    }
    LearningPack pack = this.catalog.pack(packet.track());
    if (pack == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "Unknown learning track.", 0, false, ""));
      return;
    }
    if (!LearningProgram.allows(profile.programTracks, packet.track())) {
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
    profile.activeTrack = packet.track();
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] Guided practice: " + word.prompt()), false);
  }

  public void onChooseSpell(ServerPlayer player, LearningNet.ChooseSpell packet) {
    LearningProfile profile = this.profile(player);
    if (!this.spells.contains(packet.spellId())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack, false, "", "", "Unknown spell.", 0, false, ""));
      return;
    }
    if (profile.starterSpell != null && !profile.starterSpell.isBlank()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack,
              false,
              "",
              "",
              "Starter spell is already chosen: " + this.spells.displayName(profile.starterSpell),
              0,
              false,
              ""));
      return;
    }
    profile.starterSpell = packet.spellId();
    profile.equippedSpell = packet.spellId();
    profile.spellLevels.put(packet.spellId(), SpellProgression.STARTER_LEVEL);
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal(
            "[Learning] Starter spell: "
                + this.spells.displayName(packet.spellId())
                + " (Level 1). Its voice word is bound in the Grimoire (K → L)."),
        false);
  }

  public void onEquipSpell(ServerPlayer player, LearningNet.EquipSpell packet) {
    LearningProfile profile = this.profile(player);
    if (!this.spells.contains(packet.spellId())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack, false, "", "", "Unknown spell.", 0, false, ""));
      return;
    }
    if (profile.spellLevel(packet.spellId()) <= 0) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack,
              false,
              "",
              "",
              "Spell is locked. Unlock it first in the Grimoire (K → L).",
              stateCharges(profile, profile.activeTrack),
              false,
              packet.spellId()));
      return;
    }
    profile.equippedSpell = packet.spellId();
    this.save(player, profile);
    this.sync(player);
    this.feedback(
        player,
        new LearningNet.Feedback(
            profile.activeTrack,
            true,
            "",
            "",
            "Equipped: " + this.spells.displayName(packet.spellId()),
            stateCharges(profile, profile.activeTrack),
            false,
            packet.spellId()));
  }

  public void onStartSkillTest(ServerPlayer player, LearningNet.StartSkillTest packet) {
    LearningProfile profile = this.profile(player);
    if (!this.spells.contains(packet.spellId())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack, false, "", "", "Unknown spell.", 0, false, ""));
      return;
    }
    if (profile.starterSpell == null || profile.starterSpell.isBlank()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack, false, "", "", "Choose a starter spell first.", 0, false, ""));
      return;
    }
    int currentLevel = profile.spellLevel(packet.spellId());
    int unlockedSpells = unlockedSpells(profile);
    int progressPoints = this.progressPoints(profile, profile.activeTrack);
    if (!SpellProgression.canStartTest(currentLevel, unlockedSpells, progressPoints)) {
      int target = SpellProgression.nextTargetLevel(currentLevel);
      if (currentLevel >= SpellProgression.MAX_LEVEL) {
        this.feedback(
            player,
            new LearningNet.Feedback(
                profile.activeTrack,
                false,
                "",
                "",
                "Spell is already at max level.",
                0,
                false,
                packet.spellId()));
      } else {
        int required = SpellProgression.progressRequired(currentLevel, unlockedSpells);
        this.feedback(
            player,
            new LearningNet.Feedback(
                profile.activeTrack,
                false,
                "",
                "",
                "Need progress "
                    + required
                    + " (you have "
                    + progressPoints
                    + ") for "
                    + SpellProgression.rankName(target)
                    + ".",
                0,
                false,
                packet.spellId()));
      }
      return;
    }
    LearningPack pack = this.catalog.pack(profile.activeTrack);
    if (pack == null || !LearningProgram.allows(profile.programTracks, pack.id())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack,
              false,
              "",
              "",
              "No active learning track for the skill test.",
              0,
              false,
              packet.spellId()));
      return;
    }
    int target = SpellProgression.nextTargetLevel(currentLevel);
    long day = LocalDate.now().toEpochDay();
    if (profile.trialSpell != null
        && !profile.trialSpell.isBlank()
        && profile.trialSpell.equals(packet.spellId())
        && pack.id().equals(profile.trialTrack)) {
      TrackState trialState = profile.track(pack.id());
      keepTrialWordAlive(profile, pack, trialState, pack.id(), day);
      this.save(player, profile);
      this.sync(player);
      player.displayClientMessage(
          Component.literal(
              "[Learning] Skill test already in progress: "
                  + profile.trialSuccesses
                  + "/"
                  + profile.trialRequired
                  + ". Finish it or cancel in the Grimoire (K → L)."),
          false);
      return;
    }
    int required = SpellProgression.trialRequired(target);
    TrackState state = profile.track(pack.id());
    ensureSpellBindings(profile, pack, state, player.getUUID(), day);
    List<WordEntry> seen = SpellProgression.seenActivators(pack.words(), packet.spellId(), state);
    if (seen.size() < required) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              pack.id(),
              false,
              "",
              "",
              "Learn at least "
                  + required
                  + " words tagged "
                  + this.spells.displayName(packet.spellId())
                  + " first (seen "
                  + seen.size()
                  + "/"
                  + required
                  + ").",
              0,
              false,
              packet.spellId()));
      return;
    }
    long seed =
        player.getUUID().getLeastSignificantBits()
            ^ day
            ^ ((long) packet.spellId().hashCode() << 32)
            ^ (long) target * 0x9E3779B97F4A7C15L;
    WordEntry activator = SpellProgression.firstActivator(seen, packet.spellId(), seed);
    if (activator == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              pack.id(),
              false,
              "",
              "",
              "No activator words for this spell in the active pack.",
              0,
              false,
              packet.spellId()));
      return;
    }
    profile.trialTrack = pack.id();
    profile.trialSpell = packet.spellId();
    profile.trialSuccesses = 0;
    profile.trialRequired = required;
    state.day = day;
    state.wordId = activator.id();
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal(
            "[Learning] Skill test: "
                + this.spells.displayName(packet.spellId())
                + " "
                + SpellProgression.rankName(target)
                + " — recall "
                + required
                + " activator word(s). Cancel in the Grimoire (K → L)."),
        false);
  }

  public void onCancelSkillTest(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    if (profile.trialSpell == null || profile.trialSpell.isBlank()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack, false, "", "", "No active skill test.", 0, false, ""));
      return;
    }
    String spell = profile.trialSpell;
    String track = profile.trialTrack;
    profile.clearTrial();
    TrackState state = profile.tracks.get(track);
    String rotationReport = "";
    if (state != null) {
      state.wordId = "";
      LearningPack pack = this.catalog.pack(track);
      if (pack != null) {
        rotationReport =
            this.rotateSpellWordsReport(
                profile, pack, state, player.getUUID(), LocalDate.now().toEpochDay(), 71L);
      }
    }
    this.save(player, profile);
    this.sync(player);
    this.feedback(
        player,
        new LearningNet.Feedback(
            track,
            true,
            "",
            "",
            "Skill test cancelled: " + this.spells.displayName(spell) + ".",
            stateCharges(profile, track),
            false,
            spell));
    if (!rotationReport.isBlank()) {
      player.displayClientMessage(Component.literal("[Learning] " + rotationReport), false);
    }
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
    if (!LearningProgram.allows(profile.programTracks, "en")
        || !"en".equals(LearningProgram.examMode(profile.programTracks, profile.activeTrack))) {
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] English IELTS is not part of the current program."),
            false);
      }
      return;
    }
    IeltsMistakeTracker.Snapshot snapshot =
        IeltsMistakeTracker.reloadAndSnapshot(player.getUUID().toString());
    if (!IeltsImportPolicy.shouldImport(snapshot.totalSessions(), profile.lastIeltsSessions)) {
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] No new IELTS sessions to import."), false);
      }
      return;
    }
    int newSessions = snapshot.totalSessions() - Math.max(0, profile.lastIeltsSessions);

    List<IeltsMistakeImport.Entry> allEntries = IeltsMistakeImport.entries(snapshot);
    List<IeltsMistake> mistakes =
        IeltsMistakeImport.mistakes(
            IeltsMistakeImport.unseenForSnapshot(
                snapshot, profile.ieltsExampleCounts, profile.ieltsCategoryCounts));
    TrackState state = profile.track("en");
    Map<String, Integer> streaks = new HashMap<>();
    state.words.forEach((id, stat) -> streaks.put(id, stat == null ? 0 : stat.streak));
    List<String> ids = IeltsWordBridge.fromMistakes(mistakes, pack, streaks);
    profile.lastIeltsSessions = snapshot.totalSessions();
    profile.ieltsSessionsEarned += Math.max(0, newSessions);
    profile.ieltsExampleCounts = IeltsMistakeImport.counts(allEntries);
    profile.ieltsCategoryCounts = IeltsMistakeImport.categoryCounts(snapshot);
    long day = LocalDate.now().toEpochDay();
    if (ids.isEmpty()) {
      String report = "";
      if (newSessions > 0) {
        report =
            this.rotateSpellWordsReport(
                profile, pack, state, player.getUUID(), day, 97L + newSessions);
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
        this.rotateSpellWordsReport(profile, pack, state, player.getUUID(), day, 97L + newSessions);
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
    // Do not immediately re-import mistakes that existed before the reset.
    IeltsMistakeTracker.Snapshot snapshot =
        IeltsMistakeTracker.reloadAndSnapshot(player.getUUID().toString());
    profile.lastIeltsSessions = snapshot.totalSessions();
    profile.ieltsExampleCounts = IeltsMistakeImport.counts(IeltsMistakeImport.entries(snapshot));
    profile.ieltsCategoryCounts = IeltsMistakeImport.categoryCounts(snapshot);
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] Learning progress reset for all tracks."), false);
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

  public void onStats(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    LearningPack pack = this.catalog.pack(profile.activeTrack);
    if (pack == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              profile.activeTrack, false, "", "", "No active learning track.", 0, false, ""));
      return;
    }
    long day = LocalDate.now().toEpochDay();
    long now = System.currentTimeMillis();
    TrackState state = profile.track(profile.activeTrack);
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
            profile.activeTrack,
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
    if (!LearningProgram.allows(profile.programTracks, packet.track())) {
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
      boolean firstTheoryReward =
          profile.rewardLedger.add("theory:" + packet.track() + ":" + node.id());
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
    if (!LearningProgram.allows(profile.programTracks, "de")) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              "de",
              false,
              "",
              "",
              "Track is not assigned to this player.",
              stateCharges(profile, "de"),
              false,
              ""));
      return;
    }
    if (packet.completed()) {
      if (!profile.courseDone.add(lesson.id())) {
        this.feedback(
            player,
            new LearningNet.Feedback(
                "de",
                true,
                "",
                "",
                "Lesson already completed: " + lesson.title(),
                stateCharges(profile, "de"),
                false,
                ""));
        return;
      }
      boolean first = profile.rewardLedger.add("course:de:" + lesson.id());
      this.save(player, profile);
      this.sync(player);
      this.feedback(
          player,
          new LearningNet.Feedback(
              "de",
              true,
              "",
              "",
              "Lesson completed: " + lesson.title(),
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
    if (!profile.courseDone.remove(lesson.id())) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              "de",
              true,
              "",
              "",
              "Lesson is not marked done: " + lesson.title(),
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
            "Lesson reopened: " + lesson.title(),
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
    if (!LearningProgram.allows(profile.programTracks, packet.track())) {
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
    ensureSpellBindings(profile, pack, state, player.getUUID(), day);
    keepTrialWordAlive(profile, pack, state, packet.track(), day);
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

    if (this.isTrialAttempt(profile, packet.track(), current)) {
      this.handleTrialAttempt(player, profile, pack, state, current, packet, success, day);
      return;
    }

    WordStat stat = state.stat(current.id());
    stat.lastDay = day;
    boolean wasMastered = stat.streak >= 3;
    boolean firstCorrect = false;
    boolean firstMastery = false;
    boolean goalMet = false;
    boolean cast = false;
    boolean masteredNow = false;
    String grimoireReport = "";
    String message;
    String responseSpell = current.spell();

    if (success) {
      boolean firstCorrectToday = stat.lastCorrectDay != day;
      LearningRules.applyCorrect(state, stat, day);
      firstCorrect = profile.rewardLedger.add("recall:" + packet.track());
      boolean nowMastered = stat.streak >= 3;
      masteredNow = !wasMastered && nowMastered;
      String masterySuffix = "";
      if (masteredNow) {
        boolean firstMasteryFlag = !stat.masteryRewarded;
        stat.masteryRewarded = true;
        firstMastery = profile.rewardLedger.add("mastery:" + packet.track() + ":" + current.id());
        masterySuffix = firstMasteryFlag ? " · Mastered ★" : " · Mastered again";
      }
      if (firstCorrectToday && LearningRules.recordDailyCorrect(state, packet.track(), day)) {
        state.charges = LearningRules.MAX_CHARGES;
        masterySuffix += " · Daily goal! Streak " + state.dayStreak;
        goalMet = profile.rewardLedger.add("goal:" + packet.track() + ":" + day);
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
      grimoireReport =
          this.rotateSpellWordsReport(profile, pack, state, player.getUUID(), day, salt);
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
              "spell", current.spell()));
    }
    if (firstMastery) {
      this.runRewards(
          player,
          Config.REWARD_MASTERY_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "word", current.id(),
              "word_text", current.word(),
              "spell", current.spell()));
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

  private boolean isTrialAttempt(LearningProfile profile, String track, WordEntry current) {
    return profile.trialSpell != null
        && !profile.trialSpell.isBlank()
        && track.equals(profile.trialTrack)
        && profile.trialSpell.equals(current.spell());
  }

  private void handleTrialAttempt(
      ServerPlayer player,
      LearningProfile profile,
      LearningPack pack,
      TrackState state,
      WordEntry current,
      LearningNet.Attempt packet,
      boolean success,
      long day) {
    String spell = profile.trialSpell;
    int target = SpellProgression.nextTargetLevel(profile.spellLevel(spell));
    int required =
        profile.trialRequired > 0 ? profile.trialRequired : SpellProgression.trialRequired(target);
    String message;
    boolean passed = false;
    WordStat stat = state.stat(current.id());
    if (success) {
      LearningRules.recordEvidenceCorrect(stat, day);
      profile.trialSuccesses++;
      if (profile.trialSuccesses >= required) {
        profile.spellLevels.put(spell, target);
        profile.clearTrial();
        state.wordId = "";
        passed = true;
        message = "Skill test passed: " + this.spellLabel(spell, target) + "!";
      } else {
        WordEntry next = nextTrialActivator(pack, state, spell, current.id());
        if (next != null) {
          state.day = day;
          state.wordId = next.id();
        }
        message =
            "Skill test "
                + profile.trialSuccesses
                + "/"
                + required
                + ": correct. Next activator word.";
      }
    } else {
      LearningRules.recordEvidenceWrong(stat, day);
      profile.trialSuccesses = 0;
      WordEntry next = nextTrialActivator(pack, state, spell, current.id());
      if (next != null) {
        state.day = day;
        state.wordId = next.id();
      }
      message =
          "Skill test: not quite. Correct answer: "
              + current.word()
              + ". Progress reset. Next activator word.";
    }
    String rotationReport = "";
    if (passed) {
      rotationReport =
          this.rotateSpellWordsReport(profile, pack, state, player.getUUID(), day, 13L + target);
      message += " Spell words rotated.";
    }
    boolean firstSkillReward = passed && profile.rewardLedger.add("skill:" + spell + ":" + target);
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
            false,
            current.spell()));
    this.sync(player);
    if (!rotationReport.isBlank()) {
      player.displayClientMessage(Component.literal("[Learning] " + rotationReport), false);
    }
    if (firstSkillReward) {
      this.runRewards(
          player,
          Config.REWARD_SKILL_TEST_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "spell", spell,
              "level", String.valueOf(target)));
    }
  }

  private WordEntry nextTrialActivator(
      LearningPack pack, TrackState state, String spell, String currentId) {
    List<WordEntry> pool = SpellProgression.seenActivators(pack.words(), spell, state);
    if (pool.isEmpty()) {
      pool = SpellProgression.activators(pack.words(), spell);
    }
    return SpellProgression.nextActivator(pool, spell, currentId);
  }

  private void keepTrialWordAlive(
      LearningProfile profile, LearningPack pack, TrackState state, String track, long day) {
    if (profile.trialSpell == null
        || profile.trialSpell.isBlank()
        || !track.equals(profile.trialTrack)) {
      return;
    }
    SpellProgression.keepTrialWord(state, pack.words(), profile.trialSpell, day);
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
    if (!LearningProgram.allows(profile.programTracks, packet.track())) {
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
    ensureSpellBindings(profile, pack, state, player.getUUID(), day);
    String answer = packet.answer() == null ? "" : packet.answer().strip();
    String matchedSpell = "";
    WordEntry matchedWord = null;
    if (state.spellBindings != null) {
      for (String spellId : SpellProgression.SPELL_IDS) {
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
              "No bound spell word recognized. Open the Grimoire to check bound words.",
              state.charges,
              false,
              ""));
      return;
    }
    int level = profile.spellLevel(matchedSpell);
    if (level <= 0) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              this.spells.displayName(matchedSpell)
                  + " is locked. Unlock it in the Grimoire (K → L).",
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
              "No charges. Recall words to recharge.",
              0,
              false,
              matchedSpell));
      return;
    }
    long now = System.currentTimeMillis();
    if (state.cooldownUntilMs > now) {
      long remainingSec = (state.cooldownUntilMs - now + 999L) / 1000L;
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Spell is on cooldown (" + remainingSec + "s).",
              state.charges,
              false,
              matchedSpell));
      return;
    }
    int difficulty = WordDifficulty.of(matchedWord);
    int cooldownMs = SpellProgression.cooldownMs(this.spells.cooldownMs(matchedSpell), level);
    boolean cast;
    String castMessage;
    if (profile.debug) {
      SpellEffects.cast(player, matchedSpell, level, difficulty);
      cast = true;
      castMessage =
          "Debug cast: "
              + this.spellLabel(matchedSpell, level)
              + " ["
              + WordDifficulty.label(difficulty)
              + "]";
    } else {
      cast = LearningRules.beginCast(state, now, cooldownMs);
      if (cast) {
        SpellEffects.cast(player, matchedSpell, level, difficulty);
      }
      castMessage =
          cast
              ? this.spellLabel(matchedSpell, level)
                  + " ["
                  + WordDifficulty.label(difficulty)
                  + "] cast. -1 charge · cooldown "
                  + (cooldownMs / 1000)
                  + "s"
              : "Action is on cooldown.";
    }
    this.save(player, profile);
    this.feedback(
        player,
        new LearningNet.Feedback(
            packet.track(), true, "", "", castMessage, state.charges, cast, matchedSpell));
    this.sync(player);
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
    if (!LearningProgram.allows(profile.programTracks, packet.track())) {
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
    ensureSpellBindings(profile, pack, state, player.getUUID(), LocalDate.now().toEpochDay());
    if (!profile.debug) {
      this.save(player, profile);
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Spells are voice-only: press R and say the bound spell word.",
              state.charges,
              false,
              ""));
      return;
    }
    String spell = resolveEquippedSpell(profile);
    if (spell.isBlank()) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Choose a starter spell in the Grimoire first.",
              state.charges,
              false,
              ""));
      return;
    }
    int debugLevel = Math.max(1, profile.spellLevel(spell));
    int debugDifficulty = spellDifficulty(pack, state, spell);
    SpellEffects.cast(player, spell, debugLevel, debugDifficulty);
    this.save(player, profile);
    this.feedback(
        player,
        new LearningNet.Feedback(
            packet.track(),
            true,
            "",
            "",
            "Debug cast: "
                + this.spellLabel(spell, debugLevel)
                + " ["
                + WordDifficulty.label(debugDifficulty)
                + "]",
            state.charges,
            true,
            spell));
  }

  private String spellLabel(String spellId, int level) {
    return this.spells.displayName(spellId) + " Lv" + SpellProgression.clampLevel(level);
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
        FreestyleMod.LOGGER.info(
            "Learning reward command for {}: {}", player.getGameProfile().getName(), command);
      } catch (RuntimeException e) {
        FreestyleMod.LOGGER.warn(
            "Learning reward command failed for {}: {}",
            player.getGameProfile().getName(),
            command,
            e);
      }
    }
  }

  private void ensureSpellBindings(
      LearningProfile profile, LearningPack pack, TrackState state, UUID player, long day) {
    if (pack == null || state == null) {
      return;
    }
    if (state.spellBindings == null) {
      state.spellBindings = new HashMap<>();
    }
    boolean valid = true;
    for (String spellId : SpellProgression.SPELL_IDS) {
      String wordId = state.spellBindings.get(spellId);
      WordEntry word = wordId == null || wordId.isBlank() ? null : pack.word(wordId);
      if (word == null || !spellId.equals(word.spell())) {
        valid = false;
        break;
      }
    }
    if (!valid) {
      Map<String, String> chosen =
          SpellProgression.chooseBindings(
              pack, state, state.spellBindings, bindingSeed(player, pack.id(), day, 0L));
      state.spellBindings.clear();
      state.spellBindings.putAll(chosen);
    }
  }

  private void rotateSpellWords(
      LearningProfile profile,
      LearningPack pack,
      TrackState state,
      UUID player,
      long day,
      long salt) {
    if (pack == null || state == null) {
      return;
    }
    if (state.spellBindings == null) {
      state.spellBindings = new HashMap<>();
    }
    Map<String, String> chosen =
        SpellProgression.chooseBindings(
            pack, state, state.spellBindings, bindingSeed(player, pack.id(), day, salt));
    state.spellBindings.clear();
    state.spellBindings.putAll(chosen);
  }

  private String rotateSpellWordsReport(
      LearningProfile profile,
      LearningPack pack,
      TrackState state,
      UUID player,
      long day,
      long salt) {
    if (pack == null || state == null) {
      return "";
    }
    Map<String, String> before =
        state.spellBindings == null ? Map.of() : new HashMap<>(state.spellBindings);
    this.rotateSpellWords(profile, pack, state, player, day, salt);
    return this.bindingChangeReport(pack, before, state.spellBindings);
  }

  private String bindingChangeReport(
      LearningPack pack, Map<String, String> before, Map<String, String> after) {
    if (pack == null || after == null) {
      return "";
    }
    List<String> changes = new ArrayList<>();
    for (String spellId : SpellProgression.SPELL_IDS) {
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
          this.spells.displayName(spellId)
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
    WordEntry word = SpellProgression.boundWord(pack, state, spellId);
    return word == null ? WordDifficulty.targetForSpell(spellId) : WordDifficulty.of(word);
  }

  private String resolveEquippedSpell(LearningProfile profile) {
    if (profile.equippedSpell != null
        && !profile.equippedSpell.isBlank()
        && profile.spellLevel(profile.equippedSpell) > 0) {
      return profile.equippedSpell;
    }
    if (profile.starterSpell != null
        && !profile.starterSpell.isBlank()
        && profile.spellLevel(profile.starterSpell) > 0) {
      return profile.starterSpell;
    }
    for (Map.Entry<String, Integer> entry : profile.spellLevels.entrySet()) {
      if (entry.getValue() != null && entry.getValue() > 0) {
        return entry.getKey();
      }
    }
    return "";
  }

  private int unlockedSpells(LearningProfile profile) {
    int count = 0;
    for (Integer level : profile.spellLevels.values()) {
      if (level != null && level > 0) {
        count++;
      }
    }
    if (count == 0 && profile.starterSpell != null && !profile.starterSpell.isBlank()) {
      count = 1;
    }
    return count;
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
      int lessons = profile.courseDone == null ? 0 : profile.courseDone.size();
      return lessons + mastered / 4;
    }
    List<TheoryNode> nodes = this.theory.forTrack(trackId);
    if (nodes.isEmpty()) {
      int ielts = "en".equals(trackId) ? Math.max(0, profile.ieltsSessionsEarned) : 0;
      return mastered / 3 + ielts;
    }
    return TheoryProgress.completedCount(nodes, state.theoryDone) + mastered / 4;
  }

  private void sync(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    long day = LocalDate.now().toEpochDay();
    long nowMs = System.currentTimeMillis();
    if (profile.trialSpell != null
        && !profile.trialSpell.isBlank()
        && (!LearningProgram.allows(profile.programTracks, profile.trialTrack)
            || this.catalog.pack(profile.trialTrack) == null)) {
      profile.clearTrial();
    }
    List<LearningNet.TrackView> views = new ArrayList<>();
    boolean activeFound = false;

    for (LearningPack pack : this.catalog.packs()) {
      if (!LearningProgram.allows(profile.programTracks, pack.id())) {
        continue;
      }
      TrackState state = profile.track(pack.id());
      ensureSpellBindings(profile, pack, state, player.getUUID(), day);
      keepTrialWordAlive(profile, pack, state, pack.id(), day);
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
              state.dayStreak));
      if (pack.id().equals(profile.activeTrack)) {
        activeFound = true;
      }
    }

    if (!activeFound && !views.isEmpty()) {
      profile.activeTrack = views.get(0).track();
    }
    Map<String, String> activeBindings = Map.of();
    LearningPack activePack = this.catalog.pack(profile.activeTrack);
    if (activePack != null) {
      TrackState activeState = profile.track(profile.activeTrack);
      ensureSpellBindings(profile, activePack, activeState, player.getUUID(), day);
      if (activeState.spellBindings != null) {
        activeBindings = Map.copyOf(activeState.spellBindings);
      }
    }
    this.save(player, profile);
    LearningNet.sendSync(
        player,
        new LearningNet.Sync(
            List.copyOf(views),
            profile.activeTrack,
            profile.debug,
            profile.spellLevels,
            profile.starterSpell,
            resolveEquippedSpell(profile),
            this.progressPoints(profile, profile.activeTrack),
            profile.trialTrack,
            profile.trialSpell,
            profile.trialSuccesses,
            profile.trialRequired,
            activeBindings,
            profile.courseDone));
  }

  private void feedback(ServerPlayer player, LearningNet.Feedback feedback) {
    LearningNet.sendFeedback(player, feedback);
  }

  private static int stateCharges(LearningProfile profile, String track) {
    TrackState state = profile.tracks.get(track);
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
