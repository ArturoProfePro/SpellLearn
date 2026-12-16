package com.spelllearn.mod.server;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.BattlePlan;
import com.spelllearn.mod.battle.BeatInfo;
import com.spelllearn.mod.battle.IeltsSkill;
import com.spelllearn.mod.battle.Round;
import com.spelllearn.mod.net.Net;
import com.spelllearn.mod.voice.Wav;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.loading.FMLPaths;

public final class ServerJudge {
  static final float SILENCE_SECONDS = 0.5F;
  private static final int AUDIO_MAX = 5760000;
  private static final Map<UUID, ServerJudge.Upload> UPLOADS = new HashMap<>();

  private ServerJudge() {}

  public static void onAudio(ServerPlayer p, Net.JudgeAudio a) {
    ServerJudge.Upload u = UPLOADS.get(p.getUUID());
    if (u == null || u.id != a.id()) {
      if (a.part() != 0) {
        return;
      }

      u = new ServerJudge.Upload(a.id());
      UPLOADS.put(p.getUUID(), u);
      SpellLearnMod.LOGGER.info(
          "Judge audio from={} parts={} voiced={}s id={}",
          new Object[] {
            p.getName().getString(),
            a.parts(),
            String.format(Locale.ROOT, "%.1f", a.voiced()),
            a.id()
          });
    }

    if (a.part() != u.next) {
      UPLOADS.remove(p.getUUID());
      SpellLearnMod.LOGGER.warn(
          "Judge audio broken from={} part={} expected={} id={}",
          new Object[] {p.getName().getString(), a.part(), u.next, a.id()});
    } else {
      u.next++;
      u.pcm.write(a.data(), 0, Math.max(0, Math.min(a.data().length, AUDIO_MAX - u.pcm.size())));
      if (a.part() >= a.parts() - 1) {
        UPLOADS.remove(p.getUUID());
        float[] starts = new float[a.starts().size()];

        for (int i = 0; i < starts.length; i++) {
          starts[i] = a.starts().get(i);
        }

        byte[] pcm = u.pcm.size() == 0 ? new byte[32000] : u.pcm.toByteArray();
        if (JudgeConfig.saveAudio) {
          saveRecording(p, a.id(), pcm);
        }
        ServerJudge.Take t = new ServerJudge.Take(pcm, starts, a.voiced());
        SpellLearnMod.LOGGER.info(
            "Judge audio received from={} bytes={} id={}",
            new Object[] {p.getName().getString(), pcm.length, a.id()});
        BattleManager.onTake(p, a.id(), t);
      }
    }
  }

  private static void saveRecording(ServerPlayer p, int id, byte[] pcm) {
    String alias = WorldSetup.alias(p);
    if (alias.isBlank()) {
      alias = p.getName().getString();
    }
    String safe = alias.replaceAll("[^\\p{L}\\p{N}._-]", "_");
    if (safe.length() > 32) {
      safe = safe.substring(0, 32);
    }
    String stamp =
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"));
    Path file =
        FMLPaths.CONFIGDIR
            .get()
            .resolve("spelllearn-recordings")
            .resolve("server")
            .resolve("server_" + stamp + "_" + id + "_" + safe + ".wav");
    try {
      Wav.write(file, pcm);
      SpellLearnMod.LOGGER.info(
          "Server recording saved file={} bytes={} player={} id={}",
          new Object[] {file, pcm.length, p.getName().getString(), id});
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Server recording not saved {}: {}", file, e.toString());
    }
  }

  @SubscribeEvent
  public static void onLogout(PlayerLoggedOutEvent e) {
    UPLOADS.remove(e.getEntity().getUUID());
  }

  static Round playerRound(BattlePlan plan, BeatInfo beat) {
    Round round = new Round(beat, plan.window());
    int bpl = beat.beatsPerLine();

    for (int r = 0; r < plan.rounds(); r++) {
      List<String> words = plan.words().get(r);

      for (int i = 0; i < words.size(); i++) {
        round.add(words.get(i), plan.playerStart(r, bpl) + (double) i * bpl);
      }
    }

    return round;
  }

  public static void onCommand(ServerPlayer p, String action) {
    if (action.startsWith("exam ")) {
      IeltsSkill sk = IeltsSkill.parse(action.substring(5).strip());
      boolean deutsch = "de".equals(com.spelllearn.mod.SpellLearnMod.LEARNING.examMode(p));
      if (sk != null && (sk != IeltsSkill.SPEAKING || deutsch)) {
        BattleManager.openPracticeExam(p, sk);
      } else {
        p.sendSystemMessage(
            Component.literal("Practice exams open from the K Codex.")
                .withStyle(ChatFormatting.YELLOW));
      }
    } else if (action.equals("plan")) {
      BattleManager.showDailyPlan(p);
    } else if (action.equals("mistakes") || action.startsWith("mistakes ")) {
      String target = action.length() > 8 ? action.substring(8).strip() : "";
      BattleManager.showMistakeStats(p, target);
    } else if (action.equals("history") || action.startsWith("history ")) {
      String target = action.length() > 7 ? action.substring(7).strip() : "";
      BattleManager.showExamHistory(p, target);
    } else if (action.equals("monitor")) {
      BattleManager.showMultiplayerMonitor(p);
    } else if (action.equals("reset") || action.equals("unstick")) {
      BattleManager.resetPlayer(p);
    } else if (action.startsWith("ielts")) {
      WorldSetup.ielts(p, action.substring(5).strip());
    } else if (action.startsWith("words")) {
      WorldSetup.words(p, action.substring(5).strip());
    } else if (action.equals("test")) {
      test(p);
    } else {
      WorldSetup.status(p);
    }
  }

  private static void test(ServerPlayer p) {
    if (!JudgeConfig.ready("fast")) {
      p.sendSystemMessage(
          Component.translatableWithFallback("spelllearn.ai.key_none", "не задан — судья выключен")
              .withStyle(ChatFormatting.YELLOW));
    } else {
      p.sendSystemMessage(
          Component.translatableWithFallback("spelllearn.ai.testing", "Спрашиваю судью...")
              .withStyle(ChatFormatting.GRAY));
      test(
          p,
          "fast",
          () -> {
            if (JudgeConfig.ready("accurate")) {
              test(p, "accurate", () -> {});
            } else {
              p.sendSystemMessage(
                  Component.translatableWithFallback(
                          "spelllearn.setup.no_gemini",
                          "Точный судья работает только с ключом Gemini (ai_key). С ключом Groq — быстрый судья.")
                      .withStyle(ChatFormatting.YELLOW));
            }
          });
    }
  }

  private static void test(ServerPlayer p, String mode, Runnable next) {
    AiJudge.test(mode)
        .whenComplete(
            (answer, err) ->
                p.server.execute(
                    () -> {
                      Component name = WorldSetup.judgeName(mode);
                      if (err == null) {
                        SpellLearnMod.LOGGER.info(
                            "AI test ok mode={} model={} {}s: {}",
                            new Object[] {mode, answer[0], answer[2], answer[1].strip()});
                        p.sendSystemMessage(
                            Component.translatableWithFallback(
                                    "spelllearn.ai.ok_mode",
                                    "%s (%s) на связи, ответ за %s с: %s",
                                    new Object[] {name, answer[0], answer[2], answer[1].strip()})
                                .withStyle(ChatFormatting.GREEN));
                      } else {
                        Throwable cause = err.getCause() != null ? err.getCause() : err;
                        String msg = cause.getClass().getSimpleName() + ": " + cause.getMessage();
                        SpellLearnMod.LOGGER.warn("AI test failed mode={}: {}", mode, msg);
                        p.sendSystemMessage(
                            Component.translatableWithFallback(
                                    "spelllearn.ai.fail_mode",
                                    "%s недоступен: %s",
                                    new Object[] {name, msg})
                                .withStyle(ChatFormatting.RED));
                      }

                      next.run();
                    }));
  }

  record Take(byte[] pcm, float[] starts, float voiced) {
    byte[] wav() {
      return AiJudge.wav(this.pcm);
    }

    boolean silent() {
      return this.voiced < SILENCE_SECONDS;
    }
  }

  private static final class Upload {
    final int id;
    final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
    int next;

    Upload(int id) {
      this.id = id;
    }
  }
}
