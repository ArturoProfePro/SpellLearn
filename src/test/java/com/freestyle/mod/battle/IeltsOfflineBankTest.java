package com.freestyle.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class IeltsOfflineBankTest {

  @Test
  void fallbackReadingListeningAndWritingBanksLoadCleanly() {
    List<IeltsOfflineBank.ReadingExam> reading = IeltsOfflineBank.readingExams();
    assertTrue(reading.size() >= 6, "Expected >=6 fallback reading exams");
    for (IeltsOfflineBank.ReadingExam r : reading) {
      assertFalse(r.title().isBlank());
      assertFalse(r.paragraphs().isEmpty());
      assertTrue(r.questions().size() >= 5, "Reading exam needs >=5 questions: " + r.id());
      for (IeltsOfflineBank.ExamQuestion q : r.questions()) {
        assertFalse(q.prompt().isBlank());
        assertFalse(q.answer().isBlank());
      }
    }

    List<IeltsOfflineBank.ListeningExam> listening = IeltsOfflineBank.listeningExams();
    assertTrue(listening.size() >= 6, "Expected >=6 fallback listening exams");
    for (IeltsOfflineBank.ListeningExam l : listening) {
      assertFalse(l.title().isBlank());
      assertTrue(l.questions().size() >= 5, "Listening exam needs >=5 questions: " + l.id());
    }

    List<IeltsOfflineBank.WritingExam> writing = IeltsOfflineBank.writingExams();
    assertTrue(writing.size() >= 10, "Expected >=10 writing prompts");
    assertTrue(
        writing.get(0).prompt().contains("rehabilitation"),
        "Prompt #1 should be Ms. Maria's Prison vs Rehabilitation HW");
  }

  @Test
  void mobRoutingMapsToAllFourSkillsAndRespectsLocks() {
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.forMob("minecraft:cow", "all"));
    assertEquals(IeltsSkill.READING, IeltsSkill.forMob("minecraft:villager", "all"));
    assertEquals(IeltsSkill.LISTENING, IeltsSkill.forMob("minecraft:skeleton", "all"));
    assertEquals(IeltsSkill.WRITING, IeltsSkill.forMob("minecraft:creeper", "all"));

    assertEquals(IeltsSkill.WRITING, IeltsSkill.forMob("minecraft:cow", "writing"));
    assertEquals(IeltsSkill.READING, IeltsSkill.forMob("minecraft:cow", "reading"));
    assertEquals(IeltsSkill.LISTENING, IeltsSkill.forMob("minecraft:cow", "listening"));
    assertEquals(IeltsSkill.SPEAKING, IeltsSkill.forMob("minecraft:creeper", "speaking"));
  }
}
