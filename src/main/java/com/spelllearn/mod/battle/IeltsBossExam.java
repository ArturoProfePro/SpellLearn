package com.spelllearn.mod.battle;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public final class IeltsBossExam {
  private static final String ENDER_DRAGON = "minecraft:ender_dragon";

  private IeltsBossExam() {}

  public static String normalizeMobType(String mobType) {
    if (mobType == null || mobType.isBlank()) {
      return "";
    }
    String clean = mobType.strip().toLowerCase(Locale.ROOT);
    return clean.contains(":") ? clean : "minecraft:" + clean;
  }

  public static boolean isFullExamBoss(String mobType) {
    return ENDER_DRAGON.equals(normalizeMobType(mobType));
  }

  public static boolean isBossExam(String mobType, int tier) {
    return isFullExamBoss(mobType) || tier >= 5;
  }

  public static List<IeltsSkill> stagesFor(String mobType, int tier, Random rng) {
    if (!isBossExam(mobType, tier)) {
      return List.of();
    }
    if (isFullExamBoss(mobType)) {
      return List.of(
          IeltsSkill.LISTENING, IeltsSkill.READING, IeltsSkill.WRITING, IeltsSkill.SPEAKING);
    }
    Random r = rng == null ? new Random() : rng;
    IeltsSkill receptive = r.nextBoolean() ? IeltsSkill.READING : IeltsSkill.LISTENING;
    IeltsSkill productive = r.nextBoolean() ? IeltsSkill.WRITING : IeltsSkill.SPEAKING;
    return List.of(receptive, productive);
  }

  public static int targetOverallScore(String mobType, int tier) {
    return isFullExamBoss(mobType) ? 70 : 65;
  }

  public static String examLabel(String mobType) {
    return isFullExamBoss(mobType) ? "FULL IELTS EXAM (4 Stages)" : "BOSS MINI-EXAM (2 Stages)";
  }

  public static int xpReward(boolean fullExam) {
    return fullExam ? 250 : 100;
  }

  public static int overallBand(Map<IeltsSkill, Integer> stageBands) {
    return IeltsGrader.overallBandScore(stageBands);
  }

  public static String formatBreakdown(
      List<IeltsSkill> stages, Map<IeltsSkill, Integer> stageBands) {
    if (stages == null || stages.isEmpty()) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    for (IeltsSkill s : stages) {
      if (sb.length() > 0) {
        sb.append(" | ");
      }
      int band = stageBands == null ? 0 : stageBands.getOrDefault(s, 0);
      sb.append(s.label).append(' ').append(band > 0 ? IeltsBank.formatBand(band) : "-");
    }
    return sb.toString();
  }
}
