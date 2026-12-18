package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class IeltsDynamicBankTest {

  @Test
  void massiveOfflineBanksAndSpeakingBankLoadedWithR2Audio() {
    List<IeltsOfflineBank.ReadingExam> reading = IeltsOfflineBank.readingExams();
    assertTrue(reading.size() >= 1440, "Expected >=1440 Reading sections, got " + reading.size());

    List<IeltsOfflineBank.ListeningExam> listening = IeltsOfflineBank.listeningExams();
    assertTrue(
        listening.size() >= 789,
        "Expected >=789 playable Listening sections, got " + listening.size());
    assertTrue(IeltsOfflineBank.rawListeningExams().size() >= 1160);
    long withHttpAudio =
        listening.stream()
            .filter(l -> l.audioPath() != null && l.audioPath().startsWith("http"))
            .count();
    assertTrue(
        withHttpAudio >= 789,
        "Expected >=789 Listening sections with HTTPS audio, got " + withHttpAudio);
    assertTrue(listening.stream().allMatch(l -> !l.transcript().isEmpty()));

    int speakingTotal = 0;
    for (int t = 1; t <= 5; t++) {
      List<IeltsBank.Prompt> prompts = IeltsBank.forTier(t);
      assertTrue(prompts.size() >= 35, "Expected >=35 Speaking prompts for tier " + t);
      speakingTotal += prompts.size();
    }
    assertTrue(speakingTotal >= 180, "Expected >=180 Speaking prompts total");
  }

  @Test
  void consecutivePicksAvoidRepeatsAcrossThirtyEncounters() {
    Random rng = new Random(2026L);

    List<String> recentReading = new ArrayList<>();
    Set<String> seenReading = new HashSet<>();
    for (int i = 0; i < 30; i++) {
      IeltsOfflineBank.ReadingExam ex = IeltsOfflineBank.pickReading(rng, recentReading);
      assertTrue(ex.questions().size() >= 5 && ex.questions().size() <= 6);
      assertTrue(seenReading.add(ex.id()), "Reading repeated on pick #" + i + ": " + ex.id());
    }
    assertEquals(30, seenReading.size());

    List<String> recentListening = new ArrayList<>();
    Set<String> seenListening = new HashSet<>();
    for (int i = 0; i < 30; i++) {
      IeltsOfflineBank.ListeningExam ex = IeltsOfflineBank.pickListening(rng, recentListening);
      assertTrue(ex.questions().size() >= 5 && ex.questions().size() <= 8);
      assertTrue(seenListening.add(ex.id()), "Listening repeated on pick #" + i + ": " + ex.id());
    }
    assertEquals(30, seenListening.size());

    List<String> recentSpeaking = new ArrayList<>();
    Set<String> seenSpeaking = new HashSet<>();
    for (int i = 0; i < 30; i++) {
      IeltsBank.Prompt sp = IeltsBank.pick(1, rng, recentSpeaking);
      assertTrue(seenSpeaking.add(sp.id()), "Speaking repeated on pick #" + i + ": " + sp.id());
    }
    assertEquals(30, seenSpeaking.size());
  }

  @Test
  void dynamicReadingSlicingPreservesContiguousQuestionOrder() {
    List<IeltsOfflineBank.ExamQuestion> qs = new ArrayList<>();
    for (int i = 1; i <= 11; i++) {
      qs.add(
          new IeltsOfflineBank.ExamQuestion(
              i, "text", "Prompt " + i, List.of(), "ans" + i, "ev", "exp"));
    }
    IeltsOfflineBank.ReadingExam full =
        new IeltsOfflineBank.ReadingExam(
            "test-slice", "Test Title", 1, "Passage", List.of("Paragraph text"), "Instr", qs);

    Set<Integer> firstNumbers = new HashSet<>();
    Random rng = new Random(77L);
    for (int i = 0; i < 25; i++) {
      IeltsOfflineBank.ReadingExam sliced = IeltsOfflineBank.sliceReading(full, rng);
      assertEquals(6, sliced.questions().size());
      int startNum = sliced.questions().get(0).number();
      firstNumbers.add(startNum);
      for (int j = 0; j < 6; j++) {
        assertEquals(startNum + j, sliced.questions().get(j).number());
      }
    }
    assertTrue(firstNumbers.size() >= 3, "Expected dynamic question windows across draws");
    assertFalse(IeltsOfflineBank.listeningExams().isEmpty());
  }
}
