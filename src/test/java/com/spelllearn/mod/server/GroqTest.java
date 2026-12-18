package com.spelllearn.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GroqTest {

  private String oldUrl;
  private String oldModel;
  private String oldAudio;
  private String oldKey;
  private String oldOpenCodeKey;
  private String oldOpenCodeModel;

  @BeforeEach
  void remember() {
    oldUrl = JudgeConfig.customUrl;
    oldModel = JudgeConfig.customModel;
    oldAudio = JudgeConfig.customAudio;
    oldKey = JudgeConfig.customKey;
    oldOpenCodeKey = JudgeConfig.opencodeKey;
    oldOpenCodeModel = JudgeConfig.opencodeModel;
  }

  @AfterEach
  void restore() {
    JudgeConfig.customUrl = oldUrl;
    JudgeConfig.customModel = oldModel;
    JudgeConfig.customAudio = oldAudio;
    JudgeConfig.customKey = oldKey;
    JudgeConfig.opencodeKey = oldOpenCodeKey;
    JudgeConfig.opencodeModel = oldOpenCodeModel;
  }

  @Test
  void openCodeAlwaysUsesChatAudioPath() {
    JudgeConfig.customUrl = JudgeConfig.OPENCODE_URL;
    JudgeConfig.customModel = "mimo-v2.6-flash";
    JudgeConfig.customAudio = "whisper";

    assertEquals("opencode", Groq.provider());
    assertEquals("-", Groq.whisper());
  }

  @Test
  void dedicatedOpenCodeKeyUsesOpenCodeDefaults() {
    JudgeConfig.customUrl = "";
    JudgeConfig.opencodeKey = "oc_sk_test";
    JudgeConfig.opencodeModel = "mimo-v2.6-pro";

    assertEquals("opencode", Groq.provider());
    assertEquals("mimo-v2.6-pro", Groq.model());
    assertEquals("deepseek-v4.1-flash-fast", Groq.textModel());
    assertEquals("-", Groq.whisper());
  }

  @Test
  void openCodeAudioGoesThroughTranscriptionThenTextJudge() {
    JudgeConfig.opencodeKey = "oc_sk_test";

    assertTrue(Groq.transcribeFirst());
    assertEquals("mimo-v2.6-flash", Groq.model());
    assertEquals("deepseek-v4.1-flash-fast", Groq.textModel());
  }

  @Test
  void plainGroqKeepsSingleStageAudioJudge() {
    JudgeConfig.opencodeKey = "";

    assertFalse(Groq.transcribeFirst());
  }

  @Test
  void transcriptionPromptIsVerbatimAndUsesTargetWords() {
    String prompt = Groq.transcribePrompt("en", "degree, career");

    assertTrue(prompt.contains("ONLY a verbatim transcript"));
    assertTrue(prompt.contains("Possible words: degree, career"));
    assertFalse(prompt.contains("JSON"));
  }

  @Test
  void transcriptCleanupRemovesFenceAndLabel() {
    assertEquals(
        "I studied hard.", Groq.cleanTranscript("```text\nTranscript: I studied hard.\n```"));
    assertEquals("", Groq.cleanTranscript(null));
  }

  @Test
  void openCodeTwoStageTranscribesThenJudgesText() throws Exception {
    List<String> bodies = Collections.synchronizedList(new ArrayList<>());
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/opencode.ai/inference",
        exchange -> {
          String body =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          bodies.add(body);
          String answer = bodies.size() == 1 ? "I studied hard." : "{\"score\":50}";
          byte[] out = chatResponse(answer).getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, out.length);
          exchange.getResponseBody().write(out);
          exchange.close();
        });
    server.start();
    try {
      JudgeConfig.customUrl =
          "http://127.0.0.1:" + server.getAddress().getPort() + "/opencode.ai/inference/";
      JudgeConfig.customModel = "mimo-test";
      JudgeConfig.customKey = "test-key";
      JudgeConfig.opencodeKey = "";
      JsonObject schema = new JsonObject();
      schema.addProperty("type", "object");

      String verdict =
          Groq.judge(
                  "Judge this answer.",
                  "en",
                  List.of(new Groq.Take("", new byte[100], "word", false)),
                  schema,
                  "fast")
              .get(10, TimeUnit.SECONDS);

      assertEquals("{\"score\":50}", verdict);
      assertEquals(2, bodies.size());
      String transcribe = bodies.get(0);
      assertTrue(transcribe.contains("\"model\":\"mimo-test\""));
      assertTrue(transcribe.contains("\"type\":\"input_audio\""));
      assertFalse(transcribe.contains("\"response_format\""));
      String judge = bodies.get(1);
      assertTrue(judge.contains("\"model\":\"deepseek-v4.1-flash-fast\""));
      assertTrue(judge.contains("I studied hard."));
      assertTrue(judge.contains("\"response_format\""));
    } finally {
      server.stop(0);
    }
  }

  @Test
  void timeoutIsRetriedOnceAndSucceeds() throws Exception {
    AtomicInteger requests = new AtomicInteger();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(
        Executors.newCachedThreadPool(
            r -> {
              Thread t = new Thread(r, "groq-timeout-test");
              t.setDaemon(true);
              return t;
            }));
    server.createContext(
        "/chat/completions",
        exchange -> {
          int call = requests.incrementAndGet();
          if (call == 1) {
            try {
              Thread.sleep(4200L);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            }
            try {
              exchange.sendResponseHeaders(200, -1);
            } catch (Exception ignored) {
            }
            exchange.close();
            return;
          }
          byte[] out = chatResponse("ok").getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(200, out.length);
          exchange.getResponseBody().write(out);
          exchange.close();
        });
    server.start();
    try {
      JudgeConfig.customUrl = "http://127.0.0.1:" + server.getAddress().getPort();
      JudgeConfig.customModel = "test-model";
      JudgeConfig.customKey = "test-key";
      JudgeConfig.customAudio = "chat";
      JudgeConfig.opencodeKey = "";
      long deadline = System.nanoTime() + 300_000_000L;
      String answer =
          Groq.ask("test-model", new com.google.gson.JsonPrimitive("hello"), null, deadline)
              .get(12, TimeUnit.SECONDS);
      assertEquals("ok", answer);
      assertEquals(2, requests.get(), "a timed-out request must be retried once");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void nonTransientHttpErrorIsNotRetried() throws Exception {
    AtomicInteger requests = new AtomicInteger();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/chat/completions",
        exchange -> {
          requests.incrementAndGet();
          byte[] out = "{\"error\":{\"message\":\"bad request\"}}".getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(400, out.length);
          exchange.getResponseBody().write(out);
          exchange.close();
        });
    server.start();
    try {
      JudgeConfig.customUrl = "http://127.0.0.1:" + server.getAddress().getPort();
      JudgeConfig.customModel = "test-model";
      JudgeConfig.customKey = "test-key";
      JudgeConfig.customAudio = "chat";
      JudgeConfig.opencodeKey = "";
      long deadline = System.nanoTime() + 5_000_000_000L;
      ExecutionException err =
          org.junit.jupiter.api.Assertions.assertThrows(
              ExecutionException.class,
              () ->
                  Groq.ask("test-model", new com.google.gson.JsonPrimitive("hello"), null, deadline)
                      .get(6, TimeUnit.SECONDS));
      assertTrue(String.valueOf(err.getCause().getMessage()).contains("HTTP 400"));
      assertEquals(1, requests.get(), "a 4xx response must not be retried");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void openCodeBudgetsCoverSlowTranscriptionAndWriting() {
    JudgeConfig.opencodeKey = "oc_sk_test";
    JudgeConfig.opencodeModel = "mimo-v2.6-flash";

    assertTrue(Groq.judgeTimeoutS("fast") >= 150);
    assertTrue(Groq.judgeTimeoutS("accurate") >= 150);
    assertTrue(Groq.writingTimeoutS() >= 120);
    assertTrue(Groq.testTimeoutS("fast") >= 55);
    assertTrue(Groq.isTransientFailure(new HttpTimeoutException("timeout")));
  }

  @Test
  void completionTextFallsBackToReasoningFieldsFromOpenCode() {
    JsonObject normal = responseObject("ok", null, null);
    assertEquals("ok", Groq.completionText(normal));

    JsonObject reasoningContent = responseObject(null, "ok", null);
    assertEquals("ok", Groq.completionText(reasoningContent));

    JsonObject reasoning = responseObject(null, null, "ok");
    assertEquals("ok", Groq.completionText(reasoning));

    JsonObject empty = responseObject(null, null, null);
    IllegalStateException err =
        assertThrows(IllegalStateException.class, () -> Groq.completionText(empty));
    assertTrue(err.getMessage().startsWith("no text"));
  }

  @Test
  void longRecordingGetsMoreTranscriptionBudgetAndFastTextFallback() throws Exception {
    JudgeConfig.opencodeKey = "oc_sk_test";
    JudgeConfig.opencodeModel = "mimo-v2.6-flash";

    assertTrue(Groq.OPENCODE_TRANSCRIBE_SHARE >= 0.7);
    assertTrue(Groq.OPENCODE_TEXT_MODEL.endsWith("-fast"));
    assertEquals("deepseek-v4.1-flash", Groq.OPENCODE_TEXT_FALLBACK_MODEL);
    assertTrue(Groq.judgeTimeoutS("fast") >= 150);
  }

  @Test
  void fastTextJudgeFallsBackWhenFastEndpointIsUnavailable() throws Exception {
    AtomicInteger fastCalls = new AtomicInteger();
    AtomicInteger fallbackCalls = new AtomicInteger();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/opencode.ai/inference",
        exchange -> {
          String body =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          if (body.contains("\"model\":\"deepseek-v4.1-flash-fast\"")) {
            fastCalls.incrementAndGet();
            byte[] out =
                "{\"error\":{\"message\":\"model unavailable\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(404, out.length);
            exchange.getResponseBody().write(out);
          } else if (body.contains("\"model\":\"deepseek-v4.1-flash\"")) {
            fallbackCalls.incrementAndGet();
            byte[] out = chatResponse("{\"score\":65}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, out.length);
            exchange.getResponseBody().write(out);
          } else {
            byte[] out = "unexpected model".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(400, out.length);
            exchange.getResponseBody().write(out);
          }
          exchange.close();
        });
    server.start();
    try {
      JudgeConfig.customUrl =
          "http://127.0.0.1:" + server.getAddress().getPort() + "/opencode.ai/inference/";
      JudgeConfig.customModel = "mimo-test";
      JudgeConfig.customKey = "test-key";
      JudgeConfig.customAudio = "chat";
      JudgeConfig.opencodeKey = "";
      JsonObject schema = new JsonObject();
      schema.addProperty("type", "object");

      String answer =
          Groq.askText(
                  new com.google.gson.JsonPrimitive("judge this"),
                  schema,
                  System.nanoTime() + 120_000_000_000L)
              .get(15, TimeUnit.SECONDS);

      assertEquals("{\"score\":65}", answer);
      assertTrue(fastCalls.get() >= 1, "fast model should be tried first");
      assertEquals(1, fallbackCalls.get(), "regular model should be used once as fallback");
    } finally {
      server.stop(0);
    }
  }

  private static JsonObject responseObject(
      String content, String reasoningContent, String reasoning) {
    JsonObject message = new JsonObject();
    message.addProperty("role", "assistant");
    if (content != null) {
      message.addProperty("content", content);
    } else {
      message.add("content", com.google.gson.JsonNull.INSTANCE);
    }
    if (reasoningContent != null) {
      message.addProperty("reasoning_content", reasoningContent);
    }
    if (reasoning != null) {
      message.addProperty("reasoning", reasoning);
    }
    JsonObject choice = new JsonObject();
    choice.addProperty("finish_reason", "stop");
    choice.add("message", message);
    JsonArray choices = new JsonArray();
    choices.add(choice);
    JsonObject out = new JsonObject();
    out.add("choices", choices);
    return out;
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
