package com.spelllearn.mod.battle;

/**
 * Combat-paced Writing rules so normal mobs take 45s-3m micro-drills while elites & bosses require
 * full IELTS paragraphs/essays. Keeps Minecraft gameplay snappy while targeting Band 7.0 skills.
 */
public final class IeltsWritingPacing {
  public record Rule(
      String modeLabel,
      int minWords,
      int submitMinWords,
      String missionTitle,
      String instruction,
      String aiPracticeLabel,
      String aiLengthRule,
      String aiTaskFocus) {}

  private IeltsWritingPacing() {}

  public static Rule forExam(int tier, boolean isTask1, boolean sprintMode) {
    int clamped = Math.max(1, Math.min(5, tier));
    if (isTask1) {
      if (!sprintMode) {
        return new Rule(
            "T1 Full (>=150w)",
            150,
            25,
            "Full Task 1 Report (150+ words)",
            "Write Intro + Overview + 2 data paragraphs with exact figures & comparisons.",
            "Full Academic Task 1 Report (>=150 words)",
            "Under 140 words must penalize TA.\n",
            "1. TA (Task Achievement): clear Overview + accurate numbers/steps from DATA + comparisons ('while/whereas/surpassing'); flag 'firstly/secondly/moreover'. ");
      }
      return switch (clamped) {
        case 1 ->
            new Rule(
                "T1 Overview (>=30w)",
                30,
                10,
                "Quick Overview Drill (30+ words · ~45s)",
                "Write ONLY 2 sentences: paraphrase the chart title + give an Overview of the 2 main trends.",
                "Task 1 Quick Overview Drill (>=30 words ok — 2-3 sentences ONLY)",
                "Do NOT penalize short word count if >=30 words; this is a targeted Paraphrase + Overview drill.\n",
                "1. TA (Task Achievement): accurate paraphrase of the visual + clear Overview capturing the 2 main trends/features WITHOUT listing every detail. ");
        case 2 ->
            new Rule(
                "T1 Micro (>=50w)",
                50,
                12,
                "Micro-Comparison Drill (50+ words · ~90s)",
                "Write a 1-sentence Overview + 1 key comparison using exact numbers/stages from the chart.",
                "Task 1 Micro-Comparison Drill (>=50 words ok)",
                "Do NOT penalize short word count if >=50 words; this is a targeted Overview + 1 Comparison drill.\n",
                "1. TA (Task Achievement): clear Overview + at least 1 accurate comparison with exact figures/stages from DATA. ");
        default ->
            new Rule(
                "T1 Sprint (>=75w)",
                75,
                15,
                "Task 1 Mini-Report (75+ words · ~2.5m)",
                "Write Intro + Overview + 2 key comparisons with accurate data.",
                "Task 1 Overview + Key Trend Sprint (>=75 words ok)",
                "Do NOT penalize short word count if >=75 words.\n",
                "1. TA (Task Achievement): clear Overview + accurate numbers/steps from DATA + comparisons ('while/whereas/surpassing'); flag 'firstly/secondly/moreover'. ");
      };
    }

    // Task 2
    if (!sprintMode || clamped >= 5) {
      return new Rule(
          "T2 Full (>=250w)",
          250,
          30,
          "Full Task 2 Essay (250+ words)",
          "4 paragraphs: Intro (both views + opinion) -> BP1 + example -> BP2 + example -> Conclusion.",
          "Full Task 2 Essay (>=250 words)",
          "Under 230 words must penalize TR.\n",
          "1. TR (Task Response): covers all parts of prompt + clear opinion + concrete examples. ");
    }
    return new Rule(
        "T2 Paragraph (>=90w)",
        90,
        15,
        "Task 2 Paragraph Sprint (90+ words · ~3m)",
        "Write a clear Thesis (1-2 sentences) + 1 developed Body Paragraph with a 'For instance...' example.",
        "Timed Thesis + 1 Body Paragraph Sprint (>=90 words ok)",
        "Do NOT penalize short word count if >=90 words; this is a targeted Thesis + 1 Body Paragraph drill.\n",
        "1. TR (Task Response): clear thesis position + 1 well-developed argument supported by a concrete example. ");
  }
}
