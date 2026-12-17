package com.spelllearn.mod.learning.net;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.learning.client.LearningClient;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Small independent channel for the additive learning/spell system. */
public final class LearningNet {
  private static final String VERSION = "8";
  private static final SimpleChannel CHANNEL =
      NetworkRegistry.newSimpleChannel(
          new ResourceLocation("spelllearn", "learning"),
          () -> VERSION,
          VERSION::equals,
          VERSION::equals);

  private LearningNet() {}

  public static void init() {
    CHANNEL
        .messageBuilder(Sync.class, 0, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Sync::write)
        .decoder(Sync::read)
        .consumerMainThread(Sync::handle)
        .add();
    CHANNEL
        .messageBuilder(Feedback.class, 1, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Feedback::write)
        .decoder(Feedback::read)
        .consumerMainThread(Feedback::handle)
        .add();
    CHANNEL
        .messageBuilder(Attempt.class, 2, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Attempt::write)
        .decoder(Attempt::read)
        .consumerMainThread(Attempt::handle)
        .add();
    CHANNEL
        .messageBuilder(Cast.class, 3, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Cast::write)
        .decoder(Cast::read)
        .consumerMainThread(Cast::handle)
        .add();
    CHANNEL
        .messageBuilder(SetTrack.class, 4, NetworkDirection.PLAY_TO_SERVER)
        .encoder(SetTrack::write)
        .decoder(SetTrack::read)
        .consumerMainThread(SetTrack::handle)
        .add();
    CHANNEL
        .messageBuilder(SetDebug.class, 5, NetworkDirection.PLAY_TO_SERVER)
        .encoder(SetDebug::write)
        .decoder(SetDebug::read)
        .consumerMainThread(SetDebug::handle)
        .add();
    CHANNEL
        .messageBuilder(Arena.class, 6, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Arena::write)
        .decoder(Arena::read)
        .consumerMainThread(Arena::handle)
        .add();
    CHANNEL
        .messageBuilder(SyncIelts.class, 7, NetworkDirection.PLAY_TO_SERVER)
        .encoder(SyncIelts::write)
        .decoder(SyncIelts::read)
        .consumerMainThread(SyncIelts::handle)
        .add();
    CHANNEL
        .messageBuilder(Stats.class, 8, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Stats::write)
        .decoder(Stats::read)
        .consumerMainThread(Stats::handle)
        .add();
    CHANNEL
        .messageBuilder(Reset.class, 9, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Reset::write)
        .decoder(Reset::read)
        .consumerMainThread(Reset::handle)
        .add();
    CHANNEL
        .messageBuilder(TheoryProgress.class, 10, NetworkDirection.PLAY_TO_SERVER)
        .encoder(TheoryProgress::write)
        .decoder(TheoryProgress::read)
        .consumerMainThread(TheoryProgress::handle)
        .add();
    CHANNEL
        .messageBuilder(SetProgram.class, 11, NetworkDirection.PLAY_TO_SERVER)
        .encoder(SetProgram::write)
        .decoder(SetProgram::read)
        .consumerMainThread(SetProgram::handle)
        .add();
    CHANNEL
        .messageBuilder(Practice.class, 12, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Practice::write)
        .decoder(Practice::read)
        .consumerMainThread(Practice::handle)
        .add();
    CHANNEL
        .messageBuilder(VoiceCast.class, 17, NetworkDirection.PLAY_TO_SERVER)
        .encoder(VoiceCast::write)
        .decoder(VoiceCast::read)
        .consumerMainThread(VoiceCast::handle)
        .add();
    CHANNEL
        .messageBuilder(CourseProgress.class, 18, NetworkDirection.PLAY_TO_SERVER)
        .encoder(CourseProgress::write)
        .decoder(CourseProgress::read)
        .consumerMainThread(CourseProgress::handle)
        .add();
    CHANNEL
        .messageBuilder(ExamHistoryRequest.class, 19, NetworkDirection.PLAY_TO_SERVER)
        .encoder(ExamHistoryRequest::write)
        .decoder(ExamHistoryRequest::read)
        .consumerMainThread(ExamHistoryRequest::handle)
        .add();
    CHANNEL
        .messageBuilder(ExamHistoryResponse.class, 20, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(ExamHistoryResponse::write)
        .decoder(ExamHistoryResponse::read)
        .consumerMainThread(ExamHistoryResponse::handle)
        .add();
    CHANNEL
        .messageBuilder(ChooseRace.class, 21, NetworkDirection.PLAY_TO_SERVER)
        .encoder(ChooseRace::write)
        .decoder(ChooseRace::read)
        .consumerMainThread(ChooseRace::handle)
        .add();
    CHANNEL
        .messageBuilder(BestiaryRequest.class, 22, NetworkDirection.PLAY_TO_SERVER)
        .encoder(BestiaryRequest::write)
        .decoder(BestiaryRequest::read)
        .consumerMainThread(BestiaryRequest::handle)
        .add();
    CHANNEL
        .messageBuilder(BestiaryResponse.class, 23, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(BestiaryResponse::write)
        .decoder(BestiaryResponse::read)
        .consumerMainThread(BestiaryResponse::handle)
        .add();
    CHANNEL
        .messageBuilder(SyncRequest.class, 24, NetworkDirection.PLAY_TO_SERVER)
        .encoder(SyncRequest::write)
        .decoder(SyncRequest::read)
        .consumerMainThread(SyncRequest::handle)
        .add();
  }

  public static void sendExamHistory(ServerPlayer player, ExamHistoryResponse msg) {
    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
  }

  public static void sendBestiary(ServerPlayer player, BestiaryResponse msg) {
    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
  }

  public static void sendSync(ServerPlayer player, Sync msg) {
    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
  }

  public static void sendFeedback(ServerPlayer player, Feedback msg) {
    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
  }

  public static void toServer(Object msg) {
    CHANNEL.sendToServer(msg);
  }

  public record TrackView(
      String track,
      String title,
      String language,
      String wordId,
      String prompt,
      String spell,
      int charges,
      List<String> theoryDone,
      long cooldownRemainingMs,
      int totalWords,
      int mastered,
      int due,
      int dailyCorrect,
      int dailyGoal,
      int dayStreak,
      int packWords,
      int batch,
      int batchCount) {
    public TrackView {
      theoryDone = theoryDone == null ? List.of() : List.copyOf(theoryDone);
      cooldownRemainingMs = Math.max(0L, cooldownRemainingMs);
      totalWords = Math.max(0, totalWords);
      mastered = Math.max(0, mastered);
      due = Math.max(0, due);
      dailyCorrect = Math.max(0, dailyCorrect);
      dailyGoal = Math.max(0, dailyGoal);
      dayStreak = Math.max(0, dayStreak);
      packWords = Math.max(0, packWords);
      batch = Math.max(0, batch);
      batchCount = Math.max(0, batchCount);
    }

    public TrackView(
        String track,
        String title,
        String language,
        String wordId,
        String prompt,
        String spell,
        int charges,
        List<String> theoryDone,
        long cooldownRemainingMs,
        int totalWords,
        int mastered,
        int due,
        int dailyCorrect,
        int dailyGoal,
        int dayStreak) {
      this(
          track,
          title,
          language,
          wordId,
          prompt,
          spell,
          charges,
          theoryDone,
          cooldownRemainingMs,
          totalWords,
          mastered,
          due,
          dailyCorrect,
          dailyGoal,
          dayStreak,
          totalWords,
          totalWords > 0 ? 1 : 0,
          totalWords > 0 ? 1 : 0);
    }

    public TrackView(
        String track,
        String title,
        String language,
        String wordId,
        String prompt,
        String spell,
        int charges,
        List<String> theoryDone,
        long cooldownRemainingMs,
        int totalWords,
        int mastered,
        int due) {
      this(
          track,
          title,
          language,
          wordId,
          prompt,
          spell,
          charges,
          theoryDone,
          cooldownRemainingMs,
          totalWords,
          mastered,
          due,
          0,
          0,
          0);
    }

    public TrackView(
        String track,
        String title,
        String language,
        String wordId,
        String prompt,
        String spell,
        int charges,
        List<String> theoryDone,
        long cooldownRemainingMs) {
      this(
          track,
          title,
          language,
          wordId,
          prompt,
          spell,
          charges,
          theoryDone,
          cooldownRemainingMs,
          0,
          0,
          0,
          0,
          0,
          0);
    }

    public TrackView(
        String track,
        String title,
        String language,
        String wordId,
        String prompt,
        String spell,
        int charges,
        List<String> theoryDone) {
      this(track, title, language, wordId, prompt, spell, charges, theoryDone, 0L);
    }

    public TrackView(
        String track,
        String title,
        String language,
        String wordId,
        String prompt,
        String spell,
        int charges) {
      this(track, title, language, wordId, prompt, spell, charges, List.of());
    }

    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
      buf.writeUtf(this.title, 64);
      buf.writeUtf(this.language, 8);
      buf.writeUtf(this.wordId, 32);
      buf.writeUtf(this.prompt, 128);
      buf.writeUtf(this.spell, 16);
      buf.writeVarInt(this.charges);
      buf.writeCollection(this.theoryDone, FriendlyByteBuf::writeUtf);
      buf.writeLong(this.cooldownRemainingMs);
      buf.writeVarInt(this.totalWords);
      buf.writeVarInt(this.mastered);
      buf.writeVarInt(this.due);
      buf.writeVarInt(this.dailyCorrect);
      buf.writeVarInt(this.dailyGoal);
      buf.writeVarInt(this.dayStreak);
      buf.writeVarInt(this.packWords);
      buf.writeVarInt(this.batch);
      buf.writeVarInt(this.batchCount);
    }

    public static TrackView read(FriendlyByteBuf buf) {
      return new TrackView(
          buf.readUtf(8),
          buf.readUtf(64),
          buf.readUtf(8),
          buf.readUtf(32),
          buf.readUtf(128),
          buf.readUtf(16),
          buf.readVarInt(),
          buf.readList(b -> b.readUtf(64)),
          buf.readLong(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt());
    }
  }

  public record Sync(
      List<TrackView> tracks,
      String activeTrack,
      String race,
      boolean debug,
      java.util.Map<String, Integer> spellLevels,
      java.util.Map<String, String> spellBindings,
      int progressPoints,
      java.util.Set<String> courseDone) {
    public Sync {
      activeTrack = activeTrack == null ? "" : activeTrack;
      race = race == null ? "" : race;
      spellLevels = spellLevels == null ? java.util.Map.of() : java.util.Map.copyOf(spellLevels);
      spellBindings =
          spellBindings == null ? java.util.Map.of() : java.util.Map.copyOf(spellBindings);
      courseDone = courseDone == null ? java.util.Set.of() : java.util.Set.copyOf(courseDone);
    }

    public Sync(
        List<TrackView> tracks,
        String activeTrack,
        String race,
        boolean debug,
        java.util.Map<String, Integer> spellLevels,
        java.util.Map<String, String> spellBindings,
        int progressPoints) {
      this(
          tracks,
          activeTrack,
          race,
          debug,
          spellLevels,
          spellBindings,
          progressPoints,
          java.util.Set.of());
    }

    public Sync(
        List<TrackView> tracks,
        String activeTrack,
        boolean debug,
        java.util.Map<String, Integer> spellLevels,
        java.util.Map<String, String> spellBindings,
        int progressPoints,
        java.util.Set<String> courseDone) {
      this(tracks, activeTrack, "", debug, spellLevels, spellBindings, progressPoints, courseDone);
    }

    public Sync(
        List<TrackView> tracks,
        String activeTrack,
        boolean debug,
        java.util.Map<String, Integer> spellLevels,
        java.util.Map<String, String> spellBindings,
        int progressPoints) {
      this(
          tracks,
          activeTrack,
          "",
          debug,
          spellLevels,
          spellBindings,
          progressPoints,
          java.util.Set.of());
    }

    public Sync(List<TrackView> tracks, String activeTrack, boolean debug) {
      this(
          tracks,
          activeTrack,
          "",
          debug,
          java.util.Map.of(),
          java.util.Map.of(),
          0,
          java.util.Set.of());
    }

    public void write(FriendlyByteBuf buf) {
      buf.writeCollection(this.tracks, (b, t) -> t.write(b));
      buf.writeUtf(this.activeTrack, 8);
      buf.writeUtf(this.race, 8);
      buf.writeBoolean(this.debug);
      buf.writeVarInt(this.spellLevels.size());
      for (var entry : this.spellLevels.entrySet()) {
        buf.writeUtf(entry.getKey(), 64);
        buf.writeVarInt(entry.getValue());
      }
      buf.writeVarInt(this.spellBindings.size());
      for (var entry : this.spellBindings.entrySet()) {
        buf.writeUtf(entry.getKey(), 64);
        buf.writeUtf(entry.getValue(), 32);
      }
      buf.writeVarInt(this.progressPoints);
      buf.writeVarInt(this.courseDone.size());
      for (String lessonId : this.courseDone) {
        buf.writeUtf(lessonId, 32);
      }
    }

    public static Sync read(FriendlyByteBuf buf) {
      List<TrackView> tracks = buf.readList(TrackView::read);
      String active = buf.readUtf(8);
      String race = buf.readUtf(8);
      boolean debug = buf.readBoolean();
      int levelsSize = buf.readVarInt();
      java.util.Map<String, Integer> levels = new java.util.LinkedHashMap<>();
      for (int i = 0; i < levelsSize; i++) {
        levels.put(buf.readUtf(64), buf.readVarInt());
      }
      int bindingsSize = buf.readVarInt();
      java.util.Map<String, String> bindings = new java.util.LinkedHashMap<>();
      for (int i = 0; i < bindingsSize; i++) {
        bindings.put(buf.readUtf(64), buf.readUtf(32));
      }
      int progress = buf.readVarInt();
      int courseSize = buf.readVarInt();
      java.util.Set<String> course = new java.util.LinkedHashSet<>();
      for (int i = 0; i < courseSize; i++) {
        course.add(buf.readUtf(32));
      }
      return new Sync(tracks, active, race, debug, levels, bindings, progress, course);
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> LearningClient.onSync(this));
    }
  }

  public record ChooseRace(String race) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.race == null ? "" : this.race, 16);
    }

    public static ChooseRace read(FriendlyByteBuf buf) {
      return new ChooseRace(buf.readUtf(16));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onChooseRace(sender, this);
      }
    }
  }

  public record Feedback(
      String track,
      boolean success,
      String expected,
      String example,
      String message,
      int charges,
      boolean cast,
      String spell) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
      buf.writeBoolean(this.success);
      buf.writeUtf(this.expected, 64);
      buf.writeUtf(this.example, 192);
      buf.writeUtf(this.message, 192);
      buf.writeVarInt(this.charges);
      buf.writeBoolean(this.cast);
      buf.writeUtf(this.spell, 16);
    }

    public static Feedback read(FriendlyByteBuf buf) {
      return new Feedback(
          buf.readUtf(8),
          buf.readBoolean(),
          buf.readUtf(64),
          buf.readUtf(192),
          buf.readUtf(192),
          buf.readVarInt(),
          buf.readBoolean(),
          buf.readUtf(16));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> LearningClient.onFeedback(this));
    }
  }

  public record Attempt(String track, String wordId, String answer, int source) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
      buf.writeUtf(this.wordId, 32);
      buf.writeUtf(this.answer == null ? "" : this.answer, 64);
      buf.writeVarInt(this.source);
    }

    public static Attempt read(FriendlyByteBuf buf) {
      return new Attempt(buf.readUtf(8), buf.readUtf(32), buf.readUtf(64), buf.readVarInt());
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onAttempt(sender, this);
      }
    }
  }

  public record Cast(String track) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
    }

    public static Cast read(FriendlyByteBuf buf) {
      return new Cast(buf.readUtf(8));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onCast(sender, this);
      }
    }
  }

  /** Voice-only spell activation: the player says one of the bound spell words. */
  public record VoiceCast(String track, String answer) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
      buf.writeUtf(this.answer == null ? "" : this.answer, 64);
    }

    public static VoiceCast read(FriendlyByteBuf buf) {
      return new VoiceCast(buf.readUtf(8), buf.readUtf(64));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onVoiceCast(sender, this);
      }
    }
  }

  public record SetTrack(String track) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
    }

    public static SetTrack read(FriendlyByteBuf buf) {
      return new SetTrack(buf.readUtf(8));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onSetTrack(sender, this);
      }
    }
  }

  public record SetDebug(boolean enabled) {
    public void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.enabled);
    }

    public static SetDebug read(FriendlyByteBuf buf) {
      return new SetDebug(buf.readBoolean());
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onSetDebug(sender, this);
      }
    }
  }

  public record Arena() {
    public void write(FriendlyByteBuf buf) {}

    public static Arena read(FriendlyByteBuf buf) {
      return new Arena();
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onArena(sender);
      }
    }
  }

  public record SyncIelts() {
    public void write(FriendlyByteBuf buf) {}

    public static SyncIelts read(FriendlyByteBuf buf) {
      return new SyncIelts();
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onSyncIelts(sender);
      }
    }
  }

  public record Stats() {
    public void write(FriendlyByteBuf buf) {}

    public static Stats read(FriendlyByteBuf buf) {
      return new Stats();
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onStats(sender);
      }
    }
  }

  public record Reset() {
    public void write(FriendlyByteBuf buf) {}

    public static Reset read(FriendlyByteBuf buf) {
      return new Reset();
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onReset(sender);
      }
    }
  }

  public record TheoryProgress(String track, String nodeId, boolean completed) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
      buf.writeUtf(this.nodeId, 64);
      buf.writeBoolean(this.completed);
    }

    public static TheoryProgress read(FriendlyByteBuf buf) {
      return new TheoryProgress(buf.readUtf(8), buf.readUtf(64), buf.readBoolean());
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onTheoryProgress(sender, this);
      }
    }
  }

  public record SetProgram(String program) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.program == null ? "" : this.program, 16);
    }

    public static SetProgram read(FriendlyByteBuf buf) {
      return new SetProgram(buf.readUtf(16));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onSetProgram(sender, this);
      }
    }
  }

  public record Practice(String track, String wordId) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.track, 8);
      buf.writeUtf(this.wordId == null ? "" : this.wordId, 32);
    }

    public static Practice read(FriendlyByteBuf buf) {
      return new Practice(buf.readUtf(8), buf.readUtf(32));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onPractice(sender, this);
      }
    }
  }

  public record CourseProgress(String lessonId, boolean completed) {
    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.lessonId == null ? "" : this.lessonId, 32);
      buf.writeBoolean(this.completed);
    }

    public static CourseProgress read(FriendlyByteBuf buf) {
      return new CourseProgress(buf.readUtf(32), buf.readBoolean());
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onCourseProgress(sender, this);
      }
    }
  }

  /** One completed exam result: IELTS band or Deutsch percent, never a rap-battle score. */
  public record ExamRecord(
      String timestamp,
      String player,
      String program,
      String skill,
      String topic,
      int score,
      int target,
      boolean passed,
      String mobName) {
    public ExamRecord {
      timestamp = clip(timestamp, 19);
      player = clip(player, 64);
      program = clip(program == null || program.isBlank() ? "en" : program, 8);
      skill = clip(skill, 32);
      topic = clip(topic, 200);
      mobName = clip(mobName, 64);
    }

    private static String clip(String value, int max) {
      if (value == null) {
        return "";
      }
      String clean = value.strip();
      return clean.length() <= max ? clean : clean.substring(0, max);
    }

    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.timestamp, 32);
      buf.writeUtf(this.player, 64);
      buf.writeUtf(this.program, 8);
      buf.writeUtf(this.skill, 32);
      buf.writeUtf(this.topic, 200);
      buf.writeVarInt(this.score);
      buf.writeVarInt(this.target);
      buf.writeBoolean(this.passed);
      buf.writeUtf(this.mobName, 64);
    }

    public static ExamRecord read(FriendlyByteBuf buf) {
      return new ExamRecord(
          buf.readUtf(32),
          buf.readUtf(64),
          buf.readUtf(8),
          buf.readUtf(32),
          buf.readUtf(200),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readBoolean(),
          buf.readUtf(64));
    }
  }

  public record ExamHistoryRequest() {
    public void write(FriendlyByteBuf buf) {}

    public static ExamHistoryRequest read(FriendlyByteBuf buf) {
      return new ExamHistoryRequest();
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onExamHistory(sender);
      }
    }
  }

  public record ExamHistoryResponse(List<ExamRecord> records) {
    public ExamHistoryResponse {
      records = records == null ? List.of() : List.copyOf(records);
    }

    public void write(FriendlyByteBuf buf) {
      buf.writeCollection(this.records, (b, r) -> r.write(b));
    }

    public static ExamHistoryResponse read(FriendlyByteBuf buf) {
      return new ExamHistoryResponse(buf.readList(ExamRecord::read));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> LearningClient.onExamHistory(this));
    }
  }

  public record BestiaryEntry(String mobId, int tier, int wins, int required, boolean hostile) {
    public BestiaryEntry {
      mobId = mobId == null ? "" : mobId;
      tier = Math.max(1, Math.min(5, tier));
      wins = Math.max(0, wins);
      required = Math.max(1, required);
    }

    public int remaining() {
      return Math.max(0, this.required - this.wins);
    }

    public boolean mastered() {
      return this.wins >= this.required;
    }

    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.mobId, 128);
      buf.writeVarInt(this.tier);
      buf.writeVarInt(this.wins);
      buf.writeVarInt(this.required);
      buf.writeBoolean(this.hostile);
    }

    public static BestiaryEntry read(FriendlyByteBuf buf) {
      return new BestiaryEntry(
          buf.readUtf(128),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readBoolean());
    }
  }

  public record SyncRequest() {
    public void write(FriendlyByteBuf buf) {}

    public static SyncRequest read(FriendlyByteBuf buf) {
      return new SyncRequest();
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onSyncRequest(sender);
      }
    }
  }

  public record BestiaryRequest() {
    public void write(FriendlyByteBuf buf) {}

    public static BestiaryRequest read(FriendlyByteBuf buf) {
      return new BestiaryRequest();
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        SpellLearnMod.LEARNING.onBestiaryRequest(sender);
      }
    }
  }

  public record BestiaryResponse(List<BestiaryEntry> entries) {
    public BestiaryResponse {
      entries = entries == null ? List.of() : List.copyOf(entries);
    }

    public void write(FriendlyByteBuf buf) {
      buf.writeCollection(this.entries, (b, e) -> e.write(b));
    }

    public static BestiaryResponse read(FriendlyByteBuf buf) {
      return new BestiaryResponse(buf.readList(BestiaryEntry::read));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> LearningClient.onBestiary(this));
    }
  }
}
