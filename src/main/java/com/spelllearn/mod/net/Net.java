package com.spelllearn.mod.net;

import com.spelllearn.mod.battle.BattlePlan;
import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.client.BattlePlates;
import com.spelllearn.mod.client.ClientBattle;
import com.spelllearn.mod.client.ClientIelts;
import com.spelllearn.mod.client.MobBubbles;
import com.spelllearn.mod.client.Notices;
import com.spelllearn.mod.client.Spectator;
import com.spelllearn.mod.server.AiJudge;
import com.spelllearn.mod.server.BattleManager;
import com.spelllearn.mod.server.ServerJudge;
import com.spelllearn.mod.server.WorldSetup;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent.Context;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Net {
  private static final String VERSION = "14";
  public static final int ABORT = 0;
  public static final int WIN = 1;
  public static final int LOSE = 2;
  public static final int NO_CONTEST = 3;
  public static final String NO_CONTEST_REASON = "nocontest";
  private static final SimpleChannel CHANNEL =
      NetworkRegistry.newSimpleChannel(
          new ResourceLocation("spelllearn", "battle"),
          () -> VERSION,
          VERSION::equals,
          VERSION::equals);
  public static final int AUDIO_CHUNK = 30000;

  private Net() {}

  public static void init() {
    CHANNEL
        .messageBuilder(Net.Start.class, 0, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.Start::write)
        .decoder(Net.Start::read)
        .consumerMainThread(Net.Start::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.End.class, 1, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.End::write)
        .decoder(Net.End::read)
        .consumerMainThread(Net.End::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.Report.class, 2, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.Report::write)
        .decoder(Net.Report::read)
        .consumerMainThread(Net.Report::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.SetupChoice.class, 3, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.SetupChoice::write)
        .decoder(Net.SetupChoice::read)
        .consumerMainThread(Net.SetupChoice::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.ProgressCmd.class, 4, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.ProgressCmd::write)
        .decoder(Net.ProgressCmd::read)
        .consumerMainThread(Net.ProgressCmd::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.SetupState.class, 5, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.SetupState::write)
        .decoder(Net.SetupState::read)
        .consumerMainThread(Net.SetupState::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.SetupReset.class, 6, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.SetupReset::write)
        .decoder(Net.SetupReset::read)
        .consumerMainThread(Net.SetupReset::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.LoyaltyChange.class, 20, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.LoyaltyChange::write)
        .decoder(Net.LoyaltyChange::read)
        .consumerMainThread(Net.LoyaltyChange::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.LoyaltyCmd.class, 21, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.LoyaltyCmd::write)
        .decoder(Net.LoyaltyCmd::read)
        .consumerMainThread(Net.LoyaltyCmd::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.MobSay.class, 7, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.MobSay::write)
        .decoder(Net.MobSay::read)
        .consumerMainThread(Net.MobSay::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.Notice.class, 8, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.Notice::write)
        .decoder(Net.Notice::read)
        .consumerMainThread(Net.Notice::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.AiCmd.class, 30, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.AiCmd::write)
        .decoder(Net.AiCmd::read)
        .consumerMainThread(Net.AiCmd::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.JudgeAudio.class, 31, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.JudgeAudio::write)
        .decoder(Net.JudgeAudio::read)
        .consumerMainThread(Net.JudgeAudio::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.JudgeVerdict.class, 32, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.JudgeVerdict::write)
        .decoder(Net.JudgeVerdict::read)
        .consumerMainThread(Net.JudgeVerdict::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.BattlePlate.class, 34, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.BattlePlate::write)
        .decoder(Net.BattlePlate::read)
        .consumerMainThread(Net.BattlePlate::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.DuoAsk.class, 40, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.DuoAsk::write)
        .decoder(Net.DuoAsk::read)
        .consumerMainThread(Net.DuoAsk::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.DuoAnswer.class, 41, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.DuoAnswer::write)
        .decoder(Net.DuoAnswer::read)
        .consumerMainThread(Net.DuoAnswer::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.DuoJoin.class, 42, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.DuoJoin::write)
        .decoder(Net.DuoJoin::read)
        .consumerMainThread(Net.DuoJoin::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.DuoStart.class, 43, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.DuoStart::write)
        .decoder(Net.DuoStart::read)
        .consumerMainThread(Net.DuoStart::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.Spectate.class, 44, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.Spectate::write)
        .decoder(Net.Spectate::read)
        .consumerMainThread(Net.Spectate::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.IeltsOpenExam.class, 50, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.IeltsOpenExam::write)
        .decoder(Net.IeltsOpenExam::read)
        .consumerMainThread(Net.IeltsOpenExam::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.IeltsExamResult.class, 51, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.IeltsExamResult::write)
        .decoder(Net.IeltsExamResult::read)
        .consumerMainThread(Net.IeltsExamResult::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.IeltsWritingSubmit.class, 52, NetworkDirection.PLAY_TO_SERVER)
        .encoder(Net.IeltsWritingSubmit::write)
        .decoder(Net.IeltsWritingSubmit::read)
        .consumerMainThread(Net.IeltsWritingSubmit::handle)
        .add();
    CHANNEL
        .messageBuilder(Net.IeltsWritingVerdict.class, 53, NetworkDirection.PLAY_TO_CLIENT)
        .encoder(Net.IeltsWritingVerdict::write)
        .decoder(Net.IeltsWritingVerdict::read)
        .consumerMainThread(Net.IeltsWritingVerdict::handle)
        .add();
  }

  public static void toPlayer(ServerPlayer player, Object msg) {
    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
  }

  public static void toTracking(Entity entity, Object msg) {
    CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), msg);
  }

  public static void toServer(Object msg) {
    CHANNEL.sendToServer(msg);
  }

  public record AiCmd(String action) {
    void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.action, 16);
    }

    static Net.AiCmd read(FriendlyByteBuf buf) {
      return new Net.AiCmd(buf.readUtf(16));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        ServerJudge.onCommand(sender, this.action);
      }
    }
  }

  public record BattlePlate(
      int id,
      double x,
      double y,
      double z,
      Component vs,
      Component status,
      boolean over,
      float seconds,
      int outcome,
      float mine,
      float rival) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeDouble(this.x);
      buf.writeDouble(this.y);
      buf.writeDouble(this.z);
      buf.writeComponent(this.vs);
      buf.writeComponent(this.status);
      buf.writeBoolean(this.over);
      buf.writeFloat(this.seconds);
      buf.writeByte(this.outcome);
      buf.writeFloat(this.mine);
      buf.writeFloat(this.rival);
    }

    static Net.BattlePlate read(FriendlyByteBuf buf) {
      return new Net.BattlePlate(
          buf.readVarInt(),
          buf.readDouble(),
          buf.readDouble(),
          buf.readDouble(),
          buf.readComponent(),
          buf.readComponent(),
          buf.readBoolean(),
          buf.readFloat(),
          buf.readByte(),
          buf.readFloat(),
          buf.readFloat());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> BattlePlates.update(this));
    }
  }

  public record DuoAnswer(int id, boolean accept) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeBoolean(this.accept);
    }

    static Net.DuoAnswer read(FriendlyByteBuf buf) {
      return new Net.DuoAnswer(buf.readVarInt(), buf.readBoolean());
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        BattleManager.onDuoAnswer(sender, this.id, this.accept);
      }
    }
  }

  public record DuoAsk(int id, Component from, int seconds) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeComponent(this.from);
      buf.writeVarInt(this.seconds);
    }

    static Net.DuoAsk read(FriendlyByteBuf buf) {
      return new Net.DuoAsk(buf.readVarInt(), buf.readComponent(), buf.readVarInt());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT, () -> () -> ClientBattle.duoAsk(this.id, this.from, this.seconds));
    }
  }

  public record DuoJoin(int id, BattlePlan.Duo duo, BattlePlan plan) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeByte(this.duo.seat());
      buf.writeUtf(this.duo.partner());
      buf.writeVarInt(this.duo.partnerEntity());
      this.plan.write(buf);
    }

    static Net.DuoJoin read(FriendlyByteBuf buf) {
      return new Net.DuoJoin(
          buf.readVarInt(),
          new BattlePlan.Duo(buf.readByte(), buf.readUtf(), buf.readVarInt()),
          BattlePlan.read(buf));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT, () -> () -> ClientBattle.duoJoin(this.id, this.duo, this.plan));
    }
  }

  public record DuoStart(BattlePlan plan, float joinAt) {
    void write(FriendlyByteBuf buf) {
      this.plan.write(buf);
      buf.writeFloat(this.joinAt);
    }

    static Net.DuoStart read(FriendlyByteBuf buf) {
      return new Net.DuoStart(BattlePlan.read(buf), buf.readFloat());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT, () -> () -> ClientBattle.start(this.plan, this.joinAt));
    }
  }

  public record End(int id, int outcome, float accuracy, float mob, String mobLine) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeByte(this.outcome);
      buf.writeFloat(this.accuracy);
      buf.writeFloat(this.mob);
      buf.writeUtf(this.mobLine);
    }

    static Net.End read(FriendlyByteBuf buf) {
      return new Net.End(
          buf.readVarInt(), buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readUtf());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT,
          () ->
              () -> ClientBattle.end(this.id, this.outcome, this.accuracy, this.mob, this.mobLine));
    }
  }

  public record JudgeAudio(
      int id, int part, int parts, float voiced, List<Float> starts, byte[] data) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeVarInt(this.part);
      buf.writeVarInt(this.parts);
      buf.writeFloat(this.voiced);
      buf.writeCollection(this.starts, FriendlyByteBuf::writeFloat);
      buf.writeByteArray(this.data);
    }

    static Net.JudgeAudio read(FriendlyByteBuf buf) {
      return new Net.JudgeAudio(
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readFloat(),
          buf.readList(FriendlyByteBuf::readFloat),
          buf.readByteArray(30016));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        ServerJudge.onAudio(sender, this);
      }
    }
  }

  public record JudgeVerdict(int id, AiJudge.Verdict verdict, String error) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeBoolean(this.verdict != null);
      if (this.verdict != null) {
        this.verdict.write(buf);
      } else {
        buf.writeUtf(this.error, 512);
      }
    }

    static Net.JudgeVerdict read(FriendlyByteBuf buf) {
      int id = buf.readVarInt();
      return buf.readBoolean()
          ? new Net.JudgeVerdict(id, AiJudge.Verdict.read(buf), "")
          : new Net.JudgeVerdict(id, null, buf.readUtf(512));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT, () -> () -> ClientBattle.verdict(this.id, this.verdict, this.error));
    }
  }

  public record LoyaltyChange(int id, int from, int to) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeVarInt(this.from);
      buf.writeVarInt(this.to);
    }

    static Net.LoyaltyChange read(FriendlyByteBuf buf) {
      return new Net.LoyaltyChange(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT, () -> () -> ClientBattle.loyalty(this.id, this.from, this.to));
    }
  }

  public record LoyaltyCmd(String action, int value, String target) {
    void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.action, 16);
      buf.writeVarInt(this.value);
      buf.writeUtf(this.target, 32);
    }

    static Net.LoyaltyCmd read(FriendlyByteBuf buf) {
      return new Net.LoyaltyCmd(buf.readUtf(16), buf.readVarInt(), buf.readUtf(32));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        BattleManager.onLoyalty(sender, this.action, this.value, this.target);
      }
    }
  }

  public record MobSay(int entity, double x, double y, double z, Component who, Component text) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entity);
      buf.writeDouble(this.x);
      buf.writeDouble(this.y);
      buf.writeDouble(this.z);
      buf.writeComponent(this.who);
      buf.writeComponent(this.text);
    }

    static Net.MobSay read(FriendlyByteBuf buf) {
      return new Net.MobSay(
          buf.readVarInt(),
          buf.readDouble(),
          buf.readDouble(),
          buf.readDouble(),
          buf.readComponent(),
          buf.readComponent());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT,
          () -> () -> MobBubbles.add(this.entity, this.x, this.y, this.z, this.who, this.text));
    }
  }

  public record Notice(Component text, int color, int seconds) {
    public Notice(Component text, int color) {
      this(text, color, 0);
    }

    void write(FriendlyByteBuf buf) {
      buf.writeComponent(this.text);
      buf.writeInt(this.color);
      buf.writeVarInt(this.seconds);
    }

    static Net.Notice read(FriendlyByteBuf buf) {
      return new Net.Notice(buf.readComponent(), buf.readInt(), buf.readVarInt());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(
          Dist.CLIENT, () -> () -> Notices.add(this.text, this.color, this.seconds));
    }
  }

  public record ProgressCmd(String action, String target) {
    void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.action, 16);
      buf.writeUtf(this.target, 32);
    }

    static Net.ProgressCmd read(FriendlyByteBuf buf) {
      return new Net.ProgressCmd(buf.readUtf(16), buf.readUtf(32));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        BattleManager.onProgress(sender, this.action, this.target);
      }
    }
  }

  public record Report(int id, float accuracy, float mob, String abort) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.id);
      buf.writeFloat(this.accuracy);
      buf.writeFloat(this.mob);
      buf.writeUtf(this.abort, 32);
    }

    static Net.Report read(FriendlyByteBuf buf) {
      return new Net.Report(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readUtf(32));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        BattleManager.onReport(sender, this);
      }
    }
  }

  public record SetupChoice(String alias, String judge) {
    void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.alias, 64);
      buf.writeUtf(this.judge, 16);
    }

    static Net.SetupChoice read(FriendlyByteBuf buf) {
      return new Net.SetupChoice(buf.readUtf(64), buf.readUtf(16));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        WorldSetup.onChoice(sender, this.alias, this.judge);
      }
    }
  }

  public record SetupReset(String target) {
    void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.target, 32);
    }

    static Net.SetupReset read(FriendlyByteBuf buf) {
      return new Net.SetupReset(buf.readUtf(32));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer sender = ctx.get().getSender();
      if (sender != null) {
        WorldSetup.reset(sender, this.target);
      }
    }
  }

  public record SetupState(
      boolean done, String alias, String judge, int loyalty, boolean host, boolean aiReady) {
    void write(FriendlyByteBuf buf) {
      buf.writeBoolean(this.done);
      buf.writeUtf(this.alias, 64);
      buf.writeUtf(this.judge, 16);
      buf.writeVarInt(this.loyalty);
      buf.writeBoolean(this.host);
      buf.writeBoolean(this.aiReady);
    }

    static Net.SetupState read(FriendlyByteBuf buf) {
      return new Net.SetupState(
          buf.readBoolean(),
          buf.readUtf(64),
          buf.readUtf(16),
          buf.readVarInt(),
          buf.readBoolean(),
          buf.readBoolean());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientBattle.setup(this));
    }
  }

  public record Spectate(BattlePlan plan, String reader, float seconds) {
    void write(FriendlyByteBuf buf) {
      this.plan.write(buf);
      buf.writeUtf(this.reader, 64);
      buf.writeFloat(this.seconds);
    }

    static Net.Spectate read(FriendlyByteBuf buf) {
      return new Net.Spectate(BattlePlan.read(buf), buf.readUtf(64), buf.readFloat());
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> Spectator.watch(this));
    }
  }

  public record Start(BattlePlan plan) {
    void write(FriendlyByteBuf buf) {
      this.plan.write(buf);
    }

    static Net.Start read(FriendlyByteBuf buf) {
      return new Net.Start(BattlePlan.read(buf));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientBattle.start(this.plan));
    }
  }

  public record IeltsOpenExam(
      int examId,
      int skillCode,
      int mobEntityId,
      String mobName,
      int tier,
      int targetScore,
      String program,
      String lessonId,
      String stage,
      String practicePrompt) {
    public IeltsOpenExam(
        int examId, int skillCode, int mobEntityId, String mobName, int tier, int targetScore) {
      this(examId, skillCode, mobEntityId, mobName, tier, targetScore, "en", "", "test", "");
    }

    public IeltsOpenExam(
        int examId,
        int skillCode,
        int mobEntityId,
        String mobName,
        int tier,
        int targetScore,
        String program,
        String lessonId) {
      this(
          examId,
          skillCode,
          mobEntityId,
          mobName,
          tier,
          targetScore,
          program,
          lessonId,
          "test",
          "");
    }

    public IeltsOpenExam(
        int examId,
        int skillCode,
        int mobEntityId,
        String mobName,
        int tier,
        int targetScore,
        String program,
        String lessonId,
        String stage) {
      this(
          examId, skillCode, mobEntityId, mobName, tier, targetScore, program, lessonId, stage, "");
    }

    public IeltsOpenExam {
      program = program == null || program.isBlank() ? "en" : program;
      lessonId = lessonId == null ? "" : lessonId;
      stage = stage == null || stage.isBlank() ? "test" : stage;
      practicePrompt = practicePrompt == null ? "" : practicePrompt;
    }

    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.examId);
      buf.writeVarInt(this.skillCode);
      buf.writeVarInt(this.mobEntityId);
      buf.writeUtf(this.mobName, 128);
      buf.writeVarInt(this.tier);
      buf.writeVarInt(this.targetScore);
      buf.writeUtf(this.program, 8);
      buf.writeUtf(this.lessonId, 32);
      buf.writeUtf(this.stage, 16);
      buf.writeUtf(this.practicePrompt, 64);
    }

    static Net.IeltsOpenExam read(FriendlyByteBuf buf) {
      return new Net.IeltsOpenExam(
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readUtf(128),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readUtf(8),
          buf.readUtf(32),
          buf.readUtf(16),
          buf.readUtf(64));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIelts.openExam(this));
    }
  }

  public record IeltsExamResult(
      int examId,
      int mobEntityId,
      int skillCode,
      int bandScore,
      int targetScore,
      boolean aborted,
      String summary) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.examId);
      buf.writeVarInt(this.mobEntityId);
      buf.writeVarInt(this.skillCode);
      buf.writeVarInt(this.bandScore);
      buf.writeVarInt(this.targetScore);
      buf.writeBoolean(this.aborted);
      buf.writeUtf(this.summary, 256);
    }

    static Net.IeltsExamResult read(FriendlyByteBuf buf) {
      return new Net.IeltsExamResult(
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readBoolean(),
          buf.readUtf(256));
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer p = ctx.get().getSender();
      if (p != null) {
        BattleManager.onIeltsExamResult(p, this);
      }
    }
  }

  public record IeltsWritingSubmit(
      int examId,
      int mobEntityId,
      int tier,
      int targetScore,
      String taskType,
      String promptText,
      String essayText,
      boolean sprintMode) {
    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.examId);
      buf.writeVarInt(this.mobEntityId);
      buf.writeVarInt(this.tier);
      buf.writeVarInt(this.targetScore);
      buf.writeUtf(this.taskType, 32);
      buf.writeUtf(this.promptText, 4096);
      buf.writeUtf(this.essayText, 12000);
      buf.writeBoolean(this.sprintMode);
    }

    static Net.IeltsWritingSubmit read(FriendlyByteBuf buf) {
      return new Net.IeltsWritingSubmit(
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readUtf(32),
          buf.readUtf(4096),
          buf.readUtf(12000),
          buf.readBoolean());
    }

    void handle(Supplier<Context> ctx) {
      ServerPlayer p = ctx.get().getSender();
      if (p != null) {
        BattleManager.onIeltsWritingSubmit(p, this);
      }
    }
  }

  public record IeltsWritingVerdict(
      int examId,
      int bandScore,
      int targetScore,
      boolean passed,
      String criteriaLine,
      String fixLine,
      String ruTip,
      List<IeltsMistake> mistakes) {
    public IeltsWritingVerdict(
        int examId,
        int bandScore,
        int targetScore,
        boolean passed,
        String criteriaLine,
        String fixLine,
        String ruTip) {
      this(examId, bandScore, targetScore, passed, criteriaLine, fixLine, ruTip, List.of());
    }

    void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.examId);
      buf.writeVarInt(this.bandScore);
      buf.writeVarInt(this.targetScore);
      buf.writeBoolean(this.passed);
      buf.writeUtf(this.criteriaLine, 512);
      buf.writeUtf(this.fixLine, 512);
      buf.writeUtf(this.ruTip, 512);
      List<IeltsMistake> ms = this.mistakes == null ? List.of() : this.mistakes;
      if (ms.size() > 8) {
        ms = ms.subList(0, 8);
      }
      buf.writeCollection(ms, (b, m) -> m.write(b));
    }

    static Net.IeltsWritingVerdict read(FriendlyByteBuf buf) {
      return new Net.IeltsWritingVerdict(
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readBoolean(),
          buf.readUtf(512),
          buf.readUtf(512),
          buf.readUtf(512),
          buf.readList(IeltsMistake::read));
    }

    void handle(Supplier<Context> ctx) {
      DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientIelts.onWritingVerdict(this));
    }
  }
}
