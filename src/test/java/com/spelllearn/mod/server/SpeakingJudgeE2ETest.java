package com.spelllearn.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.spelllearn.mod.battle.BattlePlan;
import com.spelllearn.mod.battle.BeatInfo;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.Round;
import com.sun.net.httpserver.HttpServer;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * End-to-end AI Speaking judge tests. The offline test drives the real Groq/AiJudge two-stage
 * pipeline over a 45-second WAV. The live test is opt-in and replays real saved recordings:
 *
 * <pre>
 * SPELLLEARN_E2E_AUDIO=/path/to/recordings_dir_or.wav \
 * SPELLLEARN_E2E_CONFIG=/path/to/spelllearn-client.properties \
 * ./gradlew test --tests '*SpeakingJudgeE2ETest*'
 * </pre>
 */
class SpeakingJudgeE2ETest {

  private String oldAiKey;
  private String oldGroqKey;
  private String oldOpenCodeKey;
  private String oldOpenCodeModel;
  private String oldCustomUrl;
  private String oldCustomKey;
  private String oldCustomModel;
  private String oldCustomAudio;
  private String oldPremiumKey;
  private int oldTimeoutFast;
  private int oldTimeoutAccurate;

  @AfterEach
  void restore() {
    JudgeConfig.aiKey = oldAiKey;
    JudgeConfig.groqKey = oldGroqKey;
    JudgeConfig.opencodeKey = oldOpenCodeKey;
    JudgeConfig.opencodeModel = oldOpenCodeModel;
    JudgeConfig.customUrl = oldCustomUrl;
    JudgeConfig.customKey = oldCustomKey;
    JudgeConfig.customModel = oldCustomModel;
    JudgeConfig.customAudio = oldCustomAudio;
    JudgeConfig.premiumKey = oldPremiumKey;
    JudgeConfig.timeoutFastS = oldTimeoutFast;
    JudgeConfig.timeoutS = oldTimeoutAccurate;
    JudgeConfig.proxy = null;
    JudgeConfig.proxyUser = "";
    JudgeConfig.proxyPass = "";
    AiJudge.reset();
  }

  @Test
  void longAudioThroughTwoStageJudgeProducesGradableVerdict() throws Exception {
    remember();
    JudgeConfig.aiKey = "";
    JudgeConfig.groqKey = "";
    JudgeConfig.opencodeKey = "";
    JudgeConfig.premiumKey = "";
    JudgeConfig.customKey = "test-key";
    JudgeConfig.customModel = "mimo-test";
    JudgeConfig.customAudio = "chat";

    AtomicInteger requests = new AtomicInteger();
    List<String> received = new ArrayList<>();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/opencode.ai/inference",
        exchange -> {
          String body =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          int call = requests.incrementAndGet();
          received.add(body);
          String out =
              call == 1
                  ? chatResponse(
                      "I would like to talk about the public library in my city. "
                          + "I usually go there at the weekend because it is quiet, and I can borrow books for free.")
                  : chatResponse(
                      """
                      {
                        "transcript": "I would like to talk about the public library in my city. I usually go there at the weekend because it is quiet, and I can borrow books for free.",
                        "lines": [
                          {"said": "I would like to talk about the public library", "hit": true, "fit": 88},
                          {"said": "I usually go there at the weekend", "hit": true, "fit": 84},
                          {"said": "because it is quiet, and I can borrow books for free", "hit": true, "fit": 86}
                        ],
                        "coherence": 82,
                        "mob_score": 60,
                        "score": 70,
                        "winner": "player",
                        "comment": "FC 7.0 | LR 7.0 | GRA 6.5 | P 7.0 — Clear, natural answer.",
                        "best_line": "Band 7: I visit the local library at weekends to borrow books and study in peace.",
                        "comment_alt": "Хороший связный ответ, но можно добавить больше деталей о месте.",
                        "mistakes": [
                          {
                            "timestamp_sec": 14,
                            "category": "ARTICLE_A_AN",
                            "quote": "in library",
                            "fix": "in the library",
                            "reason_ru": "Нужен определённый артикль the."
                          }
                        ]
                      }
                      """);
          byte[] bytes = out.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, bytes.length);
          exchange.getResponseBody().write(bytes);
          exchange.close();
        });
    server.start();
    try {
      JudgeConfig.customUrl =
          "http://127.0.0.1:" + server.getAddress().getPort() + "/opencode.ai/inference/";
      AiJudge.reset();
      BattlePlan plan = ieltsPlan();
      Round round = ieltsRound(plan);
      byte[] wav = longWav(45);

      AiJudge.Verdict verdict =
          AiJudge.judge(plan, round, wav, starts(round), "ArturoPro", "fast")
              .get(20, TimeUnit.SECONDS);

      assertNotNull(verdict);
      assertFalse(
          verdict.comment().contains("Offline Fallback"), "Judge fell back offline: " + verdict);
      assertEquals(70, verdict.score());
      assertEquals(60, verdict.mobScore());
      assertTrue(verdict.playerWon());
      assertEquals(1, verdict.mistakes().size());
      assertEquals("ARTICLE_A_AN", verdict.mistakes().get(0).category());
      assertTrue(verdict.transcript().contains("public library"));
      assertEquals(2, requests.get());
      assertTrue(received.get(0).contains("\"model\":\"mimo-test\""));
      assertTrue(received.get(0).contains("\"type\":\"input_audio\""));
      assertTrue(received.get(0).length() > 1_000_000, "long WAV must be sent intact");
      assertTrue(received.get(1).contains("\"model\":\"deepseek-v4.1-flash-fast\""));
      assertTrue(received.get(1).contains("public library"));
    } finally {
      server.stop(0);
    }
  }

  /** Opt-in live E2E: set SPELLLEARN_E2E_AUDIO to a WAV file or directory of saved recordings. */
  @Test
  void liveSavedRecordingsThroughOpenCodeGo() throws Exception {
    remember();
    String audio = System.getenv("SPELLLEARN_E2E_AUDIO");
    assumeTrue(audio != null && !audio.isBlank(), "Set SPELLLEARN_E2E_AUDIO to a WAV/directory");
    String key = System.getenv("SPELLLEARN_E2E_KEY");
    if (key == null) {
      key = "";
    }
    String config = System.getenv("SPELLLEARN_E2E_CONFIG");
    String opencodeModel = "mimo-v2.6-flash";
    if (key.isBlank() && config != null && !config.isBlank()) {
      Properties p = new Properties();
      try (InputStream in = Files.newInputStream(Path.of(config))) {
        p.load(in);
      }
      key = p.getProperty("opencode_key", "").trim();
      opencodeModel = p.getProperty("opencode_model", opencodeModel).trim();
    }
    assumeTrue(!key.isBlank(), "Set SPELLLEARN_E2E_KEY or SPELLLEARN_E2E_CONFIG with opencode_key");

    JudgeConfig.aiKey = "";
    JudgeConfig.groqKey = "";
    JudgeConfig.opencodeKey = key;
    JudgeConfig.opencodeModel = opencodeModel;
    JudgeConfig.customUrl = "";
    JudgeConfig.customKey = "";
    JudgeConfig.customModel = "";
    JudgeConfig.premiumKey = "";
    JudgeConfig.proxy = null;
    JudgeConfig.proxyUser = "";
    JudgeConfig.proxyPass = "";
    JudgeConfig.timeoutFastS = 55;
    JudgeConfig.timeoutS = 60;
    AiJudge.reset();

    List<Path> files = new ArrayList<>();
    Path input = Path.of(audio);
    if (Files.isDirectory(input)) {
      try (Stream<Path> walk = Files.walk(input, 2)) {
        walk.filter(Files::isRegularFile)
            .filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".wav"))
            .sorted(Comparator.comparing(Path::toString))
            .forEach(files::add);
      }
    } else {
      files.add(input);
    }
    assumeTrue(!files.isEmpty(), "No WAV recordings found in " + audio);

    BattlePlan plan = ieltsPlan();
    Round round = ieltsRound(plan);
    for (Path file : files) {
      byte[] wav = Files.readAllBytes(file);
      assertTrue(wav.length > 44, "Empty WAV: " + file);
      long t0 = System.nanoTime();
      AiJudge.Verdict verdict =
          AiJudge.judge(plan, round, wav, starts(round), "ArturoPro", "fast")
              .get(240, TimeUnit.SECONDS);
      long millis = (System.nanoTime() - t0) / 1_000_000L;
      assertNotNull(verdict);
      assertFalse(
          verdict.comment().contains("Offline Fallback"),
          "Live judge fell back offline for "
              + file
              + " after "
              + millis
              + " ms: "
              + verdict.comment());
      assertFalse(verdict.transcript().isBlank(), "Empty transcript for " + file);
      assertTrue(verdict.score() > 0 && verdict.score() <= 90, "Invalid score for " + file);
      assertTrue(verdict.mobScore() == 60, "Invalid target for " + file);
      System.out.println(
          "SPEAKING_E2E "
              + file.getFileName()
              + " ms="
              + millis
              + " score="
              + verdict.score()
              + " comment="
              + verdict.comment());
    }
  }

  private void remember() {
    oldAiKey = JudgeConfig.aiKey;
    oldGroqKey = JudgeConfig.groqKey;
    oldOpenCodeKey = JudgeConfig.opencodeKey;
    oldOpenCodeModel = JudgeConfig.opencodeModel;
    oldCustomUrl = JudgeConfig.customUrl;
    oldCustomKey = JudgeConfig.customKey;
    oldCustomModel = JudgeConfig.customModel;
    oldCustomAudio = JudgeConfig.customAudio;
    oldPremiumKey = JudgeConfig.premiumKey;
    oldTimeoutFast = JudgeConfig.timeoutFastS;
    oldTimeoutAccurate = JudgeConfig.timeoutS;
  }

  private static BattlePlan ieltsPlan() {
    List<String> lines =
        List.of(
            "Describe a place you like to visit.",
            "You should say where it is, when you go there,",
            "what you do there, and explain why you like it.");
    List<String> words = List.of("library", "borrow", "weekend", "quiet", "local");
    return new BattlePlan(
        1,
        10,
        "minecraft:zombie",
        Component.literal("Zombie"),
        "Examiner [Part 1+]",
        "en",
        "Part 1+ begins.",
        2,
        1,
        3,
        0,
        "test",
        0.85F,
        0.60F,
        IeltsBank.verseKey(2),
        List.of(1),
        List.of(lines),
        List.of(words),
        0,
        "en",
        BattlePlan.JUDGE_FAST,
        BattlePlan.Alt.NONE,
        BattlePlan.Duo.NONE);
  }

  private static Round ieltsRound(BattlePlan plan) {
    BeatInfo beat = new BeatInfo("test", "Test", "test.ogg", 120.0, 0.0, 4, 1, 1, Double.NaN);
    Round round = new Round(beat, 0.85F);
    for (int i = 0; i < plan.words().get(0).size(); i++) {
      round.add(plan.words().get(0).get(i), 8.0 + i * 4.0);
    }
    return round;
  }

  private static float[] starts(Round round) {
    float[] starts = new float[round.lines.size()];
    for (int i = 0; i < starts.length; i++) {
      starts[i] = i * 4.0F;
    }
    return starts;
  }

  private static byte[] longWav(int seconds) {
    int samples = 16000 * seconds;
    byte[] pcm = new byte[samples * 2];
    ByteBuffer b = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
    for (int i = 0; i < samples; i++) {
      double envelope = 0.35 + 0.25 * Math.sin(i * 0.0007) + 0.15 * Math.sin(i * 0.0031);
      short s = (short) (Math.sin(i * 0.11) * 5000.0 * envelope);
      b.putShort(s);
    }
    return AiJudge.wav(pcm);
  }

  private static String chatResponse(String content) {
    JsonObject message = new JsonObject();
    message.addProperty("content", content);
    JsonObject choice = new JsonObject();
    choice.add("message", message);
    JsonArray choices = new JsonArray();
    choices.add(choice);
    JsonObject out = new JsonObject();
    out.add("choices", choices);
    return out.toString();
  }
}
