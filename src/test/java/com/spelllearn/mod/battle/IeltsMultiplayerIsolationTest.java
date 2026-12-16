package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IeltsMultiplayerIsolationTest {

  @Test
  void concurrentMultiPlayerWritesStayStrictlyIsolatedAndLossless(@TempDir Path tempDir)
      throws Exception {
    IeltsMistakeTracker.setDirectoryForTests(tempDir);
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      int players = 6;
      int sessionsPerPlayer = 12;
      List<Callable<Void>> tasks = new ArrayList<>();
      for (int p = 0; p < players; p++) {
        final int idx = p;
        final String uuid = "player-uuid-" + idx;
        final String name = "Player_" + idx;
        tasks.add(
            () -> {
              for (int s = 0; s < sessionsPerPlayer; s++) {
                IeltsMistakeTracker.recordSession(
                    uuid,
                    name,
                    s % 2 == 0 ? "writing" : "speaking",
                    "Topic " + s,
                    60 + (idx % 3) * 5,
                    List.of(
                        new IeltsMistake(
                            idx % 2 == 0 ? "PASSIVE_MISSING_BE" : "ARTICLE_A_AN",
                            "bad " + idx + "_" + s,
                            "good " + idx + "_" + s,
                            "Rule " + idx,
                            (float) s)));
                IeltsMistakeTracker.recordExamHistory(
                    uuid,
                    name,
                    s % 2 == 0 ? "Writing" : "Speaking",
                    "Topic " + s,
                    65,
                    60,
                    true,
                    "Zombie_" + idx);
              }
              return null;
            });
      }

      List<Future<Void>> futures = pool.invokeAll(tasks);
      for (Future<Void> f : futures) {
        f.get();
      }

      for (int p = 0; p < players; p++) {
        String uuid = "player-uuid-" + p;
        IeltsMistakeTracker.Snapshot snap = IeltsMistakeTracker.reloadAndSnapshot(uuid);
        assertEquals(sessionsPerPlayer, snap.totalSessions(), "Lost sessions for " + uuid);
        assertEquals(sessionsPerPlayer, snap.totalMistakes(), "Lost mistakes for " + uuid);
        assertEquals(1, snap.topCategories().size(), "Cross-player category leak for " + uuid);
        assertEquals(
            p % 2 == 0 ? "PASSIVE_MISSING_BE" : "ARTICLE_A_AN",
            snap.topCategories().get(0).category());

        List<IeltsMistakeTracker.ExamHistoryEntry> hist =
            IeltsMistakeTracker.recentHistory(uuid, 50);
        assertEquals(sessionsPerPlayer, hist.size(), "Lost history entries for " + uuid);
        for (IeltsMistakeTracker.ExamHistoryEntry h : hist) {
          assertEquals("Player_" + p, h.player());
          assertEquals("Zombie_" + p, h.mobName());
        }
      }
    } finally {
      pool.shutdownNow();
      IeltsMistakeTracker.setDirectoryForTests(null);
    }
  }

  @Test
  void maliciousPlayerKeysCannotTraverseOutsideAnalyticsDirectory(@TempDir Path tempDir)
      throws Exception {
    IeltsMistakeTracker.setDirectoryForTests(tempDir);
    try {
      String evilKey = "../../etc/passwd";
      String safe = IeltsMistakeTracker.safeKey(evilKey);
      assertFalse(safe.contains(".."), "safeKey must not contain '..': " + safe);
      assertFalse(safe.contains("/"), "safeKey must not contain '/': " + safe);
      assertFalse(safe.contains("\\"), "safeKey must not contain '\\': " + safe);

      IeltsMistakeTracker.recordSession(evilKey, "Hacker", "writing", "T1", 60, List.of());
      IeltsMistakeTracker.recordExamHistory(
          evilKey, "Hacker", "Reading", "P1", 65, 60, true, "Skeleton");

      Path playersDir = tempDir.resolve("players").toAbsolutePath().normalize();
      assertTrue(Files.isDirectory(playersDir));
      try (var stream = Files.list(playersDir)) {
        List<Path> created = stream.toList();
        assertFalse(created.isEmpty());
        for (Path p : created) {
          assertTrue(p.toAbsolutePath().normalize().startsWith(playersDir));
        }
      }
    } finally {
      IeltsMistakeTracker.setDirectoryForTests(null);
    }
  }

  @Test
  void corruptedAnalyticsAndMalformedHistoryLinesRecoverGracefully(@TempDir Path tempDir)
      throws Exception {
    IeltsMistakeTracker.setDirectoryForTests(tempDir);
    try {
      Path playersDir = tempDir.resolve("players");
      Files.createDirectories(playersDir);
      Files.writeString(
          playersDir.resolve("corrupt-user.json"), "{not valid json!!!", StandardCharsets.UTF_8);
      Files.writeString(
          playersDir.resolve("corrupt-user_history.jsonl"),
          "not-json\n"
              + "{\"timestamp\":\"2026-12-14 20:00:00\",\"player\":\"Artur\",\"skill\":\"Reading\",\"topic\":\"P1\",\"band\":70,\"target\":60,\"passed\":true,\"mob\":\"Zombie\"}\n"
              + "{broken\n",
          StandardCharsets.UTF_8);

      IeltsMistakeTracker.Snapshot snap = IeltsMistakeTracker.reloadAndSnapshot("corrupt-user");
      assertEquals(0, snap.totalSessions());
      assertEquals(0, snap.totalMistakes());

      List<IeltsMistakeTracker.ExamHistoryEntry> hist =
          IeltsMistakeTracker.recentHistory("corrupt-user", 10);
      assertEquals(1, hist.size());
      assertEquals("Reading", hist.get(0).skill());
      assertEquals(70, hist.get(0).bandScore());
    } finally {
      IeltsMistakeTracker.setDirectoryForTests(null);
    }
  }

  @Test
  void separatePlayersHaveIndependentSkillRotationsAndBossScores() {
    List<IeltsSkill> arturRecent = new ArrayList<>();
    List<IeltsSkill> friendRecent = new ArrayList<>();
    Random rngA = new Random(11L);
    Random rngB = new Random(22L);

    IeltsSkill a1 = IeltsSkill.pickVaried("all", List.of(), null, arturRecent, rngA);
    IeltsSkill a2 = IeltsSkill.pickVaried("all", List.of(), a1, arturRecent, rngA);
    IeltsSkill b1 = IeltsSkill.pickVaried("all", List.of(), null, friendRecent, rngB);

    assertFalse(a1 == a2, "Same player farming same mob should rotate skills");
    assertEquals(2, arturRecent.size());
    assertEquals(1, friendRecent.size());
    assertNotNull(b1);

    Map<IeltsSkill, Integer> arturBands = new EnumMap<>(IeltsSkill.class);
    arturBands.put(IeltsSkill.LISTENING, 70);
    arturBands.put(IeltsSkill.READING, 65);
    arturBands.put(IeltsSkill.WRITING, 60);
    arturBands.put(IeltsSkill.SPEAKING, 65);

    Map<IeltsSkill, Integer> friendBands = new EnumMap<>(IeltsSkill.class);
    friendBands.put(IeltsSkill.LISTENING, 55);
    friendBands.put(IeltsSkill.READING, 50);

    assertEquals(65, IeltsBossExam.overallBand(arturBands));
    assertEquals(55, IeltsBossExam.overallBand(friendBands));
  }
}
