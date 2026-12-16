package com.spelllearn.mod.client;

import com.spelllearn.mod.battle.IeltsDailyPlan;
import com.spelllearn.mod.battle.IeltsOfflineBank;
import com.spelllearn.mod.battle.IeltsSkill;
import com.spelllearn.mod.learning.client.DeutschListeningScreen;
import com.spelllearn.mod.learning.client.DeutschReadingScreen;
import com.spelllearn.mod.learning.client.DeutschSpeakingScreen;
import com.spelllearn.mod.learning.client.DeutschWritingScreen;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.DeutschExamBank;
import com.spelllearn.mod.net.Net;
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
  private static final List<String> RECENT_WRITING = new ArrayList<>();
  private static int writingCursor = 0;
  private static boolean writingCursorManuallyMoved = false;

  private ClientIelts() {}

  public static void openExam(Net.IeltsOpenExam pkt) {
    Minecraft mc = Minecraft.getInstance();
    if ("de".equals(pkt.program())) {
      CourseCatalog.Lesson lesson = CourseCatalog.loadDefault().lesson(pkt.lessonId());
      if (lesson == null) {
        if (mc.player != null) {
          mc.player.displayClientMessage(
              Component.literal("[Deutsch] Lektion nicht gefunden: " + pkt.lessonId()), false);
        }
        return;
      }
      DeutschExamBank.Skill deSkill = DeutschExamBank.Skill.byCode(pkt.skillCode());
      switch (deSkill) {
        case READING ->
            mc.setScreen(
                new DeutschReadingScreen(
                    pkt.examId(), pkt.mobEntityId(), pkt.mobName(), pkt.targetScore(), lesson));
        case LISTENING ->
            mc.setScreen(
                new DeutschListeningScreen(
                    pkt.examId(), pkt.mobEntityId(), pkt.mobName(), pkt.targetScore(), lesson));
        case WRITING ->
            mc.setScreen(
                new DeutschWritingScreen(
                    pkt.examId(), pkt.mobEntityId(), pkt.mobName(), pkt.targetScore(), lesson));
        default ->
            mc.setScreen(
                new DeutschSpeakingScreen(
                    pkt.examId(), pkt.mobEntityId(), pkt.mobName(), pkt.targetScore(), lesson));
      }
      return;
    }
    IeltsSkill skill = IeltsSkill.byCode(pkt.skillCode());
    switch (skill) {
      case READING -> {
        if (pkt.mobEntityId() >= 0 && pkt.tier() <= 2 && RNG.nextFloat() < 0.25F) {
          openGrammarDrill(
              pkt.examId(), pkt.mobEntityId(), pkt.mobName(), pkt.tier(), pkt.targetScore());
          return;
        }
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
        if (pkt.mobEntityId() >= 0 && pkt.tier() <= 2 && RNG.nextFloat() < 0.25F) {
          openGrammarDrill(
              pkt.examId(), pkt.mobEntityId(), pkt.mobName(), pkt.tier(), pkt.targetScore());
          return;
        }
        boolean practice = pkt.mobEntityId() < 0;
        String taskFilter = practice ? "" : IeltsOfflineBank.writingTaskForTier(pkt.tier());
        IeltsOfflineBank.WritingExam exam = null;
        int cursor = writingCursor;
        String planId = IeltsDailyPlan.today().writingPromptId();
        int planIdx = IeltsOfflineBank.indexOfWritingId(planId);

        if (practice) {
          if (!writingCursorManuallyMoved && planIdx >= 0) {
            cursor = planIdx;
            writingCursor = planIdx;
          }
          exam = IeltsOfflineBank.pickWriting(cursor);
        } else {
          if (!writingCursorManuallyMoved && planIdx >= 0) {
            IeltsOfflineBank.WritingExam planExam = IeltsOfflineBank.pickWriting(planIdx);
            if (taskFilter.equalsIgnoreCase(planExam.task())
                && !RECENT_WRITING.contains(planExam.id())) {
              exam = planExam;
              RECENT_WRITING.add(planExam.id());
              cursor = planIdx;
            }
          }
          if (exam == null) {
            exam = IeltsOfflineBank.pickWritingForTask(taskFilter, RNG, RECENT_WRITING);
            cursor = IeltsOfflineBank.indexOfWritingId(exam.id());
            if (cursor < 0) {
              cursor = 0;
            }
          }
        }
        mc.setScreen(
            new IeltsWritingScreen(
                pkt.examId(),
                pkt.mobEntityId(),
                pkt.mobName(),
                pkt.tier(),
                pkt.targetScore(),
                exam,
                cursor,
                taskFilter));
      }
      default -> {
        if (mc.player != null) {
          mc.player.displayClientMessage(
              Component.literal("[IELTS] Unsupported screen skill: " + skill.label), false);
        }
      }
    }
  }

  public static void openGrammarDrill(
      int examId, int mobEntityId, String mobName, int tier, int targetScore) {
    Minecraft.getInstance()
        .setScreen(new IeltsGrammarDrillScreen(examId, mobEntityId, mobName, tier, targetScore));
  }

  public static IeltsOfflineBank.WritingExam nextWritingPrompt() {
    return nextWritingPrompt("");
  }

  public static IeltsOfflineBank.WritingExam nextWritingPrompt(String taskFilter) {
    writingCursorManuallyMoved = true;
    writingCursor++;
    if (taskFilter != null && !taskFilter.isBlank()) {
      return IeltsOfflineBank.pickWritingByTaskOffset(taskFilter, writingCursor);
    }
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
