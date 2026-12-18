package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Validates the regenerated Engnovate Reading/Listening banks against all site tests. */
class IeltsEngnovateBankTest {

  @Test
  void readingBankCoversAll480SiteTestsWith40GradableMarksEach() {
    List<IeltsOfflineBank.ReadingExam> bank = IeltsOfflineBank.readingExams();
    assertEquals(1440, bank.size());
    Map<String, List<IeltsOfflineBank.ReadingExam>> tests = new HashMap<>();
    for (IeltsOfflineBank.ReadingExam exam : bank) {
      tests.computeIfAbsent(testSlug(exam.id()), k -> new ArrayList<>()).add(exam);
      assertFalse(exam.paragraphs().isEmpty(), exam.id());
      for (IeltsOfflineBank.ExamQuestion q : exam.questions()) {
        assertGradable(q, exam.id());
      }
    }
    assertEquals(480, tests.size());
    for (Map.Entry<String, List<IeltsOfflineBank.ReadingExam>> entry : tests.entrySet()) {
      List<IeltsOfflineBank.ReadingExam> sections = entry.getValue();
      assertEquals(3, sections.size(), entry.getKey());
      assertEquals(
          Set.of(1, 2, 3),
          Set.copyOf(sections.stream().map(IeltsOfflineBank.ReadingExam::part).toList()),
          entry.getKey());
      assertTestMarksComplete(entry.getKey(), collectReadingQuestions(sections));
    }
  }

  @Test
  void listeningBankCoversAll290SiteTestsAndPreservesTranscripts() {
    List<IeltsOfflineBank.ListeningExam> raw = IeltsOfflineBank.rawListeningExams();
    assertEquals(1160, raw.size());
    Map<String, List<IeltsOfflineBank.ListeningExam>> tests = new HashMap<>();
    Set<String> playableTests = new HashSet<>();
    int playableSections = 0;
    for (IeltsOfflineBank.ListeningExam exam : raw) {
      tests.computeIfAbsent(testSlug(exam.id()), k -> new ArrayList<>()).add(exam);
      assertFalse(exam.transcript().isEmpty(), "Missing transcript: " + exam.id());
      boolean playable = exam.audioPath() != null && exam.audioPath().startsWith("http");
      if (playable) {
        playableSections++;
        playableTests.add(testSlug(exam.id()));
      } else {
        assertTrue(
            exam.audioPath() == null || exam.audioPath().isBlank(),
            "Broken non-HTTP audioPath must be stored blank: " + exam.id());
      }
      for (IeltsOfflineBank.ExamQuestion q : exam.questions()) {
        assertGradable(q, exam.id());
      }
    }
    assertEquals(290, tests.size());
    assertEquals(789, playableSections);
    assertEquals(203, playableTests.size());
    assertEquals(789, IeltsOfflineBank.listeningExams().size());
    for (Map.Entry<String, List<IeltsOfflineBank.ListeningExam>> entry : tests.entrySet()) {
      List<IeltsOfflineBank.ListeningExam> sections = entry.getValue();
      assertEquals(4, sections.size(), entry.getKey());
      assertEquals(
          Set.of(1, 2, 3, 4),
          Set.copyOf(sections.stream().map(IeltsOfflineBank.ListeningExam::part).toList()),
          entry.getKey());
      assertTestMarksComplete(entry.getKey(), collectListeningQuestions(sections));
    }
  }

  @Test
  void siteFixturesPreserveTablesHeadingsMapsMultiGroupsAndTranscripts() {
    IeltsOfflineBank.ReadingExam r =
        readingSection("achieve-ielts-practice-tests-academic-reading-test-1-p1-s1");
    assertTrue(r.paragraphs().stream().anyMatch(p -> p.contains("Trans Fatty Acids")));
    IeltsOfflineBank.ExamQuestion r1 = question(r.questions(), 1);
    assertEquals("Trans fatty acids are found in all types of meat.", r1.prompt());
    assertEquals(List.of("TRUE", "FALSE", "NOT GIVEN"), r1.options());
    assertEquals("FALSE", r1.answer());
    assertTrue(r1.instructions().contains("Questions 1-7"));
    IeltsOfflineBank.ExamQuestion r8 = question(r.questions(), 8);
    assertTrue(r8.prompt().contains("[____]"));
    assertFalse(r8.prompt().contains("Choose NO MORE"));
    assertTrue(r8.prompt().startsWith("Scientists at Oxford University"));

    IeltsOfflineBank.ReadingExam headings =
        readingSection("cambridge-ielts-10-general-training-reading-test-2-p1-s1");
    IeltsOfflineBank.ExamQuestion h8 = question(headings.questions(), 8);
    assertEquals("Section A", h8.prompt());
    assertTrue(h8.options().contains("i: Departure procedures"));
    assertTrue(h8.instructions().contains("List of Headings"));

    IeltsOfflineBank.ExamQuestion multi =
        question(
            readingSection("achieve-ielts-practice-tests-academic-reading-test-2-p1-s1")
                .questions(),
            1);
    assertEquals("multi", multi.kind());
    assertEquals(List.of(1, 2, 3), multi.numbers());
    assertEquals("C / F / G", multi.answer());
    assertTrue(multi.evidence().contains("Q3:"));
    assertTrue(multi.explanation().contains("Q3:"));

    IeltsOfflineBank.ListeningExam l =
        listeningSection("achieve-ielts-practice-tests-academic-listening-test-1-p1-s1");
    assertTrue(l.audioPath().startsWith("https://"));
    assertTrue(l.transcript().stream().anyMatch(p -> p.contains("climbing wall")));
    IeltsOfflineBank.ExamQuestion t1 = question(l.questions(), 1);
    assertEquals(
        "Table: University Clubs: Extra activities | Monday: discussions | Tuesday: [____] | Wednesday: [Q2]",
        t1.prompt());
    IeltsOfflineBank.ExamQuestion t2 = question(l.questions(), 2);
    assertTrue(t2.prompt().contains("Tuesday: [Q1]"));
    assertTrue(t2.prompt().contains("Wednesday: [____]"));

    IeltsOfflineBank.ExamQuestion plan =
        question(
            listeningSection("achieve-ielts-practice-tests-academic-listening-test-2-p2-s2")
                .questions(),
            13);
    assertEquals("Label 13 on the plan", plan.prompt());
    assertTrue(plan.options().contains("A: Arts section"));

    IeltsOfflineBank.ExamQuestion map =
        question(
            listeningSection("barrons-ielts-practice-exams-academic-listening-test-3-p2-s2")
                .questions(),
            13);
    assertEquals("text", map.kind());
    assertEquals("Label 13 on the map", map.prompt());
    assertEquals("Hill Park", map.answer());
  }

  private static void assertGradable(IeltsOfflineBank.ExamQuestion q, String examId) {
    String where = examId + " Q" + q.number();
    assertFalse(q.prompt().isBlank(), where);
    assertFalse(q.answer().isBlank(), where);
    assertFalse(q.instructions().isBlank(), where);
    assertTrue(q.instructions().contains("Question"), where);
    assertFalse(q.numbers().isEmpty(), where);
    assertEquals(q.number(), q.numbers().get(0), where);
    if ("text".equals(q.kind())) {
      assertEquals(1, q.marks(), where);
      String candidate = textCandidate(q.answer());
      assertNotNull(candidate, "No gradable text answer for " + where + ": " + q.answer());
      assertEquals(
          1,
          IeltsGrader.scoreQuestion(q.kind(), candidate, q.answer(), q.marks()),
          where + " answer=" + q.answer() + " candidate=" + candidate);
      return;
    }
    assertTrue("radio".equals(q.kind()) || "multi".equals(q.kind()), where + " kind=" + q.kind());
    assertTrue(q.options().size() >= 2, where);
    if ("radio".equals(q.kind())) {
      assertEquals(1, q.marks(), where);
      String selected = findMatchingOption(q.options(), q.answer());
      assertNotNull(selected, "No option matches answer for " + where + ": " + q.answer());
      assertEquals(1, IeltsGrader.scoreQuestion(q.kind(), selected, q.answer(), q.marks()), where);
    } else {
      List<String> expected = splitAlternatives(q.answer());
      assertEquals(q.numbers().size(), expected.size(), where + " answer=" + q.answer());
      List<String> selected = new ArrayList<>();
      for (String alt : expected) {
        String match = findMatchingOption(q.options(), alt);
        assertNotNull(match, "No checkbox option for " + where + " alt=" + alt);
        if (!selected.contains(match)) {
          selected.add(match);
        }
      }
      assertEquals(q.marks(), selected.size(), where);
      assertEquals(
          q.marks(),
          IeltsGrader.scoreQuestion(q.kind(), String.join("\n", selected), q.answer(), q.marks()),
          where);
      if (selected.size() > 1) {
        String partial = String.join("\n", selected.subList(0, selected.size() - 1));
        assertEquals(
            q.marks() - 1,
            IeltsGrader.scoreQuestion(q.kind(), partial, q.answer(), q.marks()),
            where);
      }
    }
  }

  private static String textCandidate(String official) {
    for (String alt : splitAlternatives(official)) {
      String candidate = alt.replaceAll("\\([^)]*\\)", " ").replaceAll("\\s+", " ").strip();
      if (!candidate.isEmpty() && IeltsGrader.matchesAnswer(candidate, official)) {
        return candidate;
      }
      if (alt.contains("(")) {
        String withParens = alt.replace("(", "").replace(")", "").replaceAll("\\s+", " ").strip();
        if (!withParens.isEmpty() && IeltsGrader.matchesAnswer(withParens, official)) {
          return withParens;
        }
      }
    }
    return null;
  }

  private static String findMatchingOption(List<String> options, String answer) {
    for (String opt : options) {
      if (IeltsGrader.matchesChoice(opt, answer)) {
        return opt;
      }
    }
    return null;
  }

  private static List<String> splitAlternatives(String answer) {
    List<String> out = new ArrayList<>();
    for (String raw : answer.split("\\s*/\\s*|\\s+OR\\s+")) {
      String s = raw.strip();
      if (!s.isEmpty()) {
        out.add(s);
      }
    }
    return out;
  }

  private static void assertTestMarksComplete(
      String slug, List<IeltsOfflineBank.ExamQuestion> questions) {
    Set<Integer> numbers = new HashSet<>();
    int marks = 0;
    for (IeltsOfflineBank.ExamQuestion q : questions) {
      marks += q.marks();
      numbers.addAll(q.numbers());
    }
    assertEquals(40, marks, slug);
    assertEquals(40, numbers.size(), slug);
    for (int i = 1; i <= 40; i++) {
      assertTrue(numbers.contains(i), slug + " missing Q" + i);
    }
  }

  private static List<IeltsOfflineBank.ExamQuestion> collectReadingQuestions(
      List<IeltsOfflineBank.ReadingExam> sections) {
    List<IeltsOfflineBank.ExamQuestion> out = new ArrayList<>();
    sections.forEach(s -> out.addAll(s.questions()));
    return out;
  }

  private static List<IeltsOfflineBank.ExamQuestion> collectListeningQuestions(
      List<IeltsOfflineBank.ListeningExam> sections) {
    List<IeltsOfflineBank.ExamQuestion> out = new ArrayList<>();
    sections.forEach(s -> out.addAll(s.questions()));
    return out;
  }

  private static String testSlug(String id) {
    return id.replaceFirst("-p\\d+-s\\d+$", "");
  }

  private static IeltsOfflineBank.ReadingExam readingSection(String id) {
    return IeltsOfflineBank.readingExams().stream()
        .filter(e -> e.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private static IeltsOfflineBank.ListeningExam listeningSection(String id) {
    return IeltsOfflineBank.rawListeningExams().stream()
        .filter(e -> e.id().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private static IeltsOfflineBank.ExamQuestion question(
      List<IeltsOfflineBank.ExamQuestion> questions, int number) {
    return questions.stream().filter(q -> q.number() == number).findFirst().orElseThrow();
  }
}
