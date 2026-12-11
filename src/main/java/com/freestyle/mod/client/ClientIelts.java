package com.freestyle.mod.client;

import com.freestyle.mod.battle.IeltsDailyPlan;
import com.freestyle.mod.battle.IeltsOfflineBank;
import com.freestyle.mod.battle.IeltsSkill;
import com.freestyle.mod.net.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class ClientIelts {
  private static final Random RNG = new Random();
  private static final List<String> RECENT_READING = new ArrayList<>();
  private static final List<String> RECENT_LISTENING = new ArrayList<>();
  private static int writingCursor = 0;
  private static boolean writingCursorManuallyMoved = false;

  private ClientIelts() {}

  public static void openExam(Net.IeltsOpenExam pkt) {
    Minecraft mc = Minecraft.getInstance();
    IeltsSkill skill = IeltsSkill.byCode(pkt.skillCode());
    switch (skill) {
      case READING -> {
        IeltsOfflineBank.ReadingExam exam = IeltsOfflineBank.pickReading(RNG, RECENT_READING);
        mc.setScreen(
            new IeltsReadingScreen(
                pkt.examId(),
                pkt.mobEntityId(),
                pkt.mobName(),
                pkt.tier(),
                pkt.targetScore(),
                exam));
      }
      case LISTENING -> {
        IeltsOfflineBank.ListeningExam exam = IeltsOfflineBank.pickListening(RNG, RECENT_LISTENING);
        mc.setScreen(
            new IeltsListeningScreen(
                pkt.examId(),
                pkt.mobEntityId(),
                pkt.mobName(),
                pkt.tier(),
                pkt.targetScore(),
                exam));
      }
      case WRITING -> {
        IeltsOfflineBank.WritingExam exam;
        int cursor = writingCursor;
        if (!writingCursorManuallyMoved) {
          int planIdx = IeltsOfflineBank.indexOfWritingId(IeltsDailyPlan.today().writingPromptId());
          if (planIdx >= 0) {
            cursor = planIdx;
            writingCursor = planIdx;
          }
        }
        exam = IeltsOfflineBank.pickWriting(cursor);
        mc.setScreen(
            new IeltsWritingScreen(
                pkt.examId(),
                pkt.mobEntityId(),
                pkt.mobName(),
                pkt.tier(),
                pkt.targetScore(),
                exam,
                cursor));
      }
      default -> {
        if (mc.player != null) {
          mc.player.displayClientMessage(
              Component.literal("[IELTS] Unsupported screen skill: " + skill.label), false);
        }
      }
    }
  }

  public static IeltsOfflineBank.WritingExam nextWritingPrompt() {
    writingCursorManuallyMoved = true;
    writingCursor++;
    return IeltsOfflineBank.pickWriting(writingCursor);
  }

  public static IeltsOfflineBank.ReadingExam nextReadingExam() {
    return IeltsOfflineBank.pickReading(RNG, RECENT_READING);
  }

  public static IeltsOfflineBank.ListeningExam nextListeningExam() {
    return IeltsOfflineBank.pickListening(RNG, RECENT_LISTENING);
  }

  public static void onWritingVerdict(Net.IeltsWritingVerdict v) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.screen instanceof IeltsWritingScreen ws && ws.examId() == v.examId()) {
      ws.applyVerdict(v);
      return;
    }
    if (mc.player != null) {
      mc.player.displayClientMessage(
          Component.literal("[IELTS Writing] " + v.criteriaLine())
              .withStyle(v.passed() ? ChatFormatting.GREEN : ChatFormatting.YELLOW),
          false);
      if (!v.fixLine().isBlank()) {
        mc.player.displayClientMessage(
            Component.literal("Fix: " + v.fixLine()).withStyle(ChatFormatting.AQUA), false);
      }
    }
  }
}
