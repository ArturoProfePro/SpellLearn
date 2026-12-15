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
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] Program: " + LearningProgram.describe(profile.programTracks)),
        false);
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
    profile.activeTrack = packet.track();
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
    profile.spellLevels.put(packet.spellId(), SpellProgression.STARTER_LEVEL);
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal(
            "[Learning] Starter spell: "
                + this.spells.displayName(packet.spellId())
                + " (Level 1)"),
        false);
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
    int theoryPoints = this.theoryPoints(profile);
    if (!SpellProgression.canStartTest(currentLevel, theoryPoints)) {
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
        this.feedback(
            player,
            new LearningNet.Feedback(
                profile.activeTrack,
                false,
                "",
                "",
                "Need theory "
                    + SpellProgression.theoryRequired(target)
                    + " (you have "
                    + theoryPoints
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
    WordEntry activator = SpellProgression.firstActivator(pack.words(), packet.spellId());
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
    int target = SpellProgression.nextTargetLevel(currentLevel);
    int required = SpellProgression.trialRequired(target);
    profile.trialTrack = pack.id();
    profile.trialSpell = packet.spellId();
    profile.trialSuccesses = 0;
    profile.trialRequired = required;
    TrackState state = profile.track(pack.id());
    state.day = LocalDate.now().toEpochDay();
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
                + " activator word(s)."),
        false);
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
        Component.literal("[Learning] Debug arena ready: /learn theory | type | voice"), false);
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
    if (!LearningProgram.allows(profile.programTracks, "en")) {
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] English track is not assigned."), false);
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
    List<String> ids = IeltsWordBridge.fromMistakes(mistakes, pack);
    profile.lastIeltsSessions = snapshot.totalSessions();
    profile.ieltsExampleCounts = IeltsMistakeImport.counts(allEntries);
    profile.ieltsCategoryCounts = IeltsMistakeImport.categoryCounts(snapshot);
    if (ids.isEmpty()) {
      this.save(player, profile);
      if (!silent) {
        player.displayClientMessage(
            Component.literal("[Learning] No new IELTS mistakes mapped to English words yet."),
            false);
      }
      this.runExamRewards(player, newSessions, 0);
      return;
    }

    long day = LocalDate.now().toEpochDay();
    TrackState state = profile.track("en");
    for (String id : ids) {
      WordStat stat = state.stat(id);
      stat.wrong++;
      stat.streak = 0;
      stat.nextDay = day;
    }
    state.wordId = "";
    this.save(player, profile);
    this.sync(player);
    player.displayClientMessage(
        Component.literal("[Learning] IELTS mistakes imported: " + ids.size() + " word(s)."),
        false);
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
      if (!state.theoryDone.add(node.id())) {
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
      this.runRewards(
          player,
          Config.REWARD_THEORY_COMMANDS.get(),
          Map.of("track", packet.track(), "node", node.id()));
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
              current.word(),
              current.example(),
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
            ? AnswerNormalizer.matchesSpoken(packet.answer(), current.word())
            : AnswerNormalizer.matches(packet.answer(), current.word());

    if (this.isTrialAttempt(profile, packet.track(), current)) {
      this.handleTrialAttempt(player, profile, pack, state, current, packet, success, day);
      return;
    }

    WordStat stat = state.stat(current.id());
    stat.lastDay = day;
    boolean wasMastered = stat.streak >= 3;
    boolean cast = false;
    String message;

    if (success) {
      LearningRules.applyCorrect(state, stat, day);
      int level = profile.spellLevel(current.spell());
      if (level > 0) {
        cast = this.castAction(player, state, current.spell(), level);
      }
      state.wordId = "";
      if (cast) {
        message =
            "Correct: "
                + current.word()
                + ". +2 charges · "
                + this.spellLabel(current.spell(), level)
                + " cast";
      } else if (level <= 0) {
        message =
            "Correct: "
                + current.word()
                + ". +2 charges · "
                + (profile.starterSpell == null || profile.starterSpell.isBlank()
                    ? "choose a starter spell in /learn skills"
                    : this.spells.displayName(current.spell()) + " locked — open /learn skills");
      } else {
        message = "Correct: " + current.word() + ". +2 charges · action on cooldown";
      }
    } else {
      LearningRules.applyWrong(state, stat, day);
      message = "Not quite. Correct answer: " + current.word();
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
            current.spell()));
    this.sync(player);
    if (success && !wasMastered && stat.streak >= 3) {
      this.runRewards(
          player,
          Config.REWARD_MASTERY_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "word", current.id(),
              "word_text", current.word(),
              "spell", current.spell()));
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
    if (success) {
      profile.trialSuccesses++;
      if (profile.trialSuccesses >= required) {
        profile.spellLevels.put(spell, target);
        profile.clearTrial();
        state.wordId = "";
        passed = true;
        message = "Skill test passed: " + this.spellLabel(spell, target) + "!";
      } else {
        WordEntry next = SpellProgression.nextActivator(pack.words(), spell, current.id());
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
      profile.trialSuccesses = 0;
      message = "Skill test: not quite. Correct answer: " + current.word() + ". Progress reset.";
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
            false,
            current.spell()));
    this.sync(player);
    if (passed) {
      this.runRewards(
          player,
          Config.REWARD_SKILL_TEST_COMMANDS.get(),
          Map.of(
              "track", packet.track(),
              "spell", spell,
              "level", String.valueOf(target)));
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
    WordEntry current = WordPlanner.choose(pack, state, player.getUUID(), day);
    if (current == null) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(), false, "", "", "No words loaded for this track.", 0, false, ""));
      return;
    }
    if (profile.debug) {
      int debugLevel = Math.max(1, profile.spellLevel(current.spell()));
      SpellEffects.cast(player, current.spell(), debugLevel);
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              true,
              "",
              "",
              "Debug cast: " + this.spellLabel(current.spell(), debugLevel),
              state.charges,
              true,
              current.spell()));
      return;
    }
    int level = profile.spellLevel(current.spell());
    if (level <= 0) {
      this.feedback(
          player,
          new LearningNet.Feedback(
              packet.track(),
              false,
              "",
              "",
              "Spell locked. Unlock it in /learn skills.",
              state.charges,
              false,
              current.spell()));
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
              "No charges. Recall the daily word first.",
              0,
              false,
              current.spell()));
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
              current.spell()));
      return;
    }

    int cooldownMs = SpellProgression.cooldownMs(this.spells.cooldownMs(current.spell()), level);
    boolean cast = LearningRules.beginCast(state, now, cooldownMs);
    if (cast) {
      SpellEffects.cast(player, current.spell(), level);
    }
    this.save(player, profile);
    this.feedback(
        player,
        new LearningNet.Feedback(
            packet.track(),
            true,
            "",
            "",
            cast
                ? this.spellLabel(current.spell(), level)
                    + " cast. -1 charge · cooldown "
                    + (cooldownMs / 1000)
                    + "s"
                : "Action is on cooldown.",
            state.charges,
            cast,
            current.spell()));
    this.sync(player);
  }

  private boolean castAction(ServerPlayer player, TrackState state, String spell, int level) {
    long now = System.currentTimeMillis();
    if (state.cooldownUntilMs > now) {
      return false;
    }
    SpellEffects.cast(player, spell, level);
    LearningRules.markCooldown(
        state, now, SpellProgression.cooldownMs(this.spells.cooldownMs(spell), level));
    return true;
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

  private int theoryPoints(LearningProfile profile) {
    int points = 0;
    for (String trackId : this.theory.trackIds()) {
      TrackState state = profile.tracks.get(trackId);
      if (state == null) {
        continue;
      }
      points += TheoryProgress.completedCount(this.theory.forTrack(trackId), state.theoryDone);
    }
    return points;
  }

  private void sync(ServerPlayer player) {
    LearningProfile profile = this.profile(player);
    long day = LocalDate.now().toEpochDay();
    long nowMs = System.currentTimeMillis();
    List<LearningNet.TrackView> views = new ArrayList<>();
    boolean activeFound = false;

    for (LearningPack pack : this.catalog.packs()) {
      if (!LearningProgram.allows(profile.programTracks, pack.id())) {
        continue;
      }
      TrackState state = profile.track(pack.id());
      WordEntry word = WordPlanner.choose(pack, state, player.getUUID(), day);
      if (word == null) {
        continue;
      }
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
              LearningRules.cooldownRemainingMs(state, nowMs)));
      if (pack.id().equals(profile.activeTrack)) {
        activeFound = true;
      }
    }

    if (!activeFound && !views.isEmpty()) {
      profile.activeTrack = views.get(0).track();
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
            this.theoryPoints(profile),
            profile.trialTrack,
            profile.trialSpell,
            profile.trialSuccesses,
            profile.trialRequired));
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
