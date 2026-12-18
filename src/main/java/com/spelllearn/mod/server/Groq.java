package com.spelllearn.mod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.Round;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpRequest.Builder;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;

final class Groq {
  private static final String GROQ = String.join("", "https://api.groq.com/open", "ai/v1");
  static final String OPENCODE_TEXT_MODEL = "deepseek-v4.1-flash-fast";
  static final String OPENCODE_TEXT_FALLBACK_MODEL = "deepseek-v4.1-flash";
  static final int OPENCODE_TEST_MIN_TIMEOUT_S = 55;
  static final int OPENCODE_AUDIO_MIN_TIMEOUT_S = 150;
  static final int OPENCODE_WRITING_MIN_TIMEOUT_S = 120;
  static final double OPENCODE_TRANSCRIBE_SHARE = 0.7;
  private static final long TIMEOUT_RETRY_EXTRA_NS = 45_000_000_000L;
  private static final double NO_SPEECH = 0.8;

  private Groq() {}

  private static boolean opencode() {
    return JudgeConfig.hasOpenCode() || JudgeConfig.opencode();
  }

  private static boolean own() {
    return opencode() || JudgeConfig.hasCustom();
  }

  private static String base() {
    return JudgeConfig.hasOpenCode()
        ? JudgeConfig.OPENCODE_URL
        : (JudgeConfig.hasCustom() ? JudgeConfig.customUrl : GROQ);
  }

  private static String key() {
    return (JudgeConfig.hasOpenCode()
            ? JudgeConfig.opencodeKey
            : (JudgeConfig.hasCustom() ? JudgeConfig.customKey : JudgeConfig.groqKey))
        .strip();
  }

  static String model() {
    return JudgeConfig.hasOpenCode()
        ? JudgeConfig.opencodeModel
        : (JudgeConfig.hasCustom() ? JudgeConfig.customModel : JudgeConfig.groqModel);
  }

  static String textModel() {
    return opencode() ? OPENCODE_TEXT_MODEL : model();
  }

  static String whisper() {
    return listens() ? "-" : (own() ? JudgeConfig.customWhisper : JudgeConfig.groqWhisper);
  }

  static String provider() {
    return opencode() ? "opencode" : (own() ? "custom" : "groq");
  }

  private static boolean listens() {
    return opencode() || (JudgeConfig.hasCustom() && !"whisper".equals(JudgeConfig.customAudio));
  }

  /**
   * OpenCode Go is an inference gateway with variable queue latency: a real audio->text result was
   * observed taking >33 s and a text-writing verdict ~53 s. Two-stage audio judging therefore gets
   * a 150 s overall budget (60% transcription / rest text) so a slow but successful stage is not
   * replaced by the offline pacing fallback. The Settings "Check" probe and writing keep smaller,
   * still generous budgets.
   */
  static int testTimeoutS(String mode) {
    int sec = JudgeConfig.timeoutS(mode);
    return opencode() ? Math.max(sec, OPENCODE_TEST_MIN_TIMEOUT_S) : sec;
  }

  static int judgeTimeoutS(String mode) {
    int sec = JudgeConfig.timeoutS(mode);
    return opencode() ? Math.max(sec, OPENCODE_AUDIO_MIN_TIMEOUT_S) : sec;
  }

  static int writingTimeoutS() {
    int sec = JudgeConfig.timeoutS("fast");
    return opencode() ? Math.max(sec, OPENCODE_WRITING_MIN_TIMEOUT_S) : sec;
  }

  static long deadline(String mode) {
    return System.nanoTime() + testTimeoutS(mode) * 1000000000L;
  }

  static long judgeDeadline(String mode) {
    return System.nanoTime() + judgeTimeoutS(mode) * 1000000000L;
  }

  static long writingDeadline() {
    return System.nanoTime() + writingTimeoutS() * 1000000000L;
  }

  private static Duration left(long deadline) {
    return Duration.ofMillis(Math.max(3000L, (deadline - System.nanoTime()) / 1000000L));
  }

  static String hint(Round round) {
    StringBuilder sb = new StringBuilder();

    for (Round.Line l : round.lines) {
      if (sb.length() > 300) {
        break;
      }

      if (sb.length() > 0) {
        sb.append(", ");
      }

      sb.append(l.word);
    }

    return sb.toString();
  }

  static CompletableFuture<String> judge(
      String prompt, String lang, List<Groq.Take> takes, JsonObject schema, String mode) {
    boolean ru = lang.equals("ru");
    long end = judgeDeadline(mode);
    if (listens()) {
      if (transcribeFirst()) {
        SpellLearnMod.LOGGER.info(
            "AI judge two-stage mode={} transcribe={} text={}",
            new Object[] {mode, model(), textModel()});
        return transcribeAndJudge(prompt, lang, takes, schema, end);
      }

      JsonArray content = new JsonArray();
      content.add(text(prompt));

      for (Groq.Take t : takes) {
        if (!t.label().isEmpty()) {
          content.add(text((ru ? "Запись " : "Recording ") + t.label() + ":"));
        }

        content.add(audio(t.wav()));
      }

      return ask(content, schema, end);
    } else {
      CompletableFuture<String> all = CompletableFuture.completedFuture(prompt + note(ru, true));

      for (Groq.Take t : takes) {
        CompletableFuture<String> heard =
            t.silent() ? CompletableFuture.completedFuture("") : hear(t.wav(), lang, t.hint(), end);
        all = all.thenCombine(heard, (p, said) -> p + block(ru, t.label(), said));
      }

      return all.thenCompose(p -> ask(new JsonPrimitive(p), schema, end));
    }
  }

  /**
   * OpenCode Go has no dedicated transcription endpoint, but its audio models are good at
   * transcription and weak/slow at long structured reasoning. Send the audio to the configured
   * audio model only for a verbatim transcript, then judge the text with the cheaper, faster text
   * model. This keeps the whole request inside the same overall timeout and avoids MiMo reasoning
   * through the full IELTS rubric over a long recording.
   */
  static boolean transcribeFirst() {
    return opencode();
  }

  private static CompletableFuture<String> transcribeAndJudge(
      String prompt, String lang, List<Groq.Take> takes, JsonObject schema, long end) {
    boolean ru = lang.equals("ru");
    long transcribeEnd = stageDeadline(end, OPENCODE_TRANSCRIBE_SHARE);
    CompletableFuture<String> all = CompletableFuture.completedFuture(prompt + note(ru, false));

    for (Groq.Take t : takes) {
      CompletableFuture<String> heard =
          t.silent()
              ? CompletableFuture.completedFuture("")
              : transcribe(t.wav(), lang, t.hint(), transcribeEnd);
      all = all.thenCombine(heard, (p, said) -> p + block(ru, t.label(), said));
    }

    return all.thenCompose(
        p -> {
          SpellLearnMod.LOGGER.info(
              "AI judge text chars={} model={}", new Object[] {p.length(), textModel()});
          // Always leave the fast text judge a real minimum window even when a long
          // recording took most of the transcription budget.
          long textDeadline = Math.max(end, System.nanoTime() + 30_000_000_000L);
          return askText(new JsonPrimitive(p), schema, textDeadline);
        });
  }

  private static long stageDeadline(long end, double share) {
    long now = System.nanoTime();
    long remain = Math.max(0L, end - now);
    return now + (long) (remain * share);
  }

  static CompletableFuture<String> transcribe(byte[] wav, String lang, String hint, long deadline) {
    JsonArray content = new JsonArray();
    content.add(text(transcribePrompt(lang, hint)));
    content.add(audio(wav));
    SpellLearnMod.LOGGER.info(
        "AI judge transcribe model={} audio={} bytes", new Object[] {model(), wav.length});
    return ask(model(), content, null, deadline).thenApply(Groq::cleanTranscript);
  }

  static String transcribePrompt(String lang, String hint) {
    StringBuilder sb = new StringBuilder();
    if ("ru".equals(lang)) {
      sb.append(
          "Ты — распознавание речи. Верни ТОЛЬКО дословную расшифровку аудио на языке записи. "
              + "Не переводи, не оценивай, не добавляй пояснений, заголовков и markdown. "
              + "Сохраняй слова и их порядок. Если речи нет — верни пустую строку.");
    } else {
      sb.append(
          "You are a speech recognizer. Return ONLY a verbatim transcript of the audio in the "
              + "language spoken. Do not translate, judge, explain, add headings or markdown. "
              + "Preserve the words and their order. If there is no speech, return an empty string.");
    }
    if (hint != null && !hint.isBlank()) {
      sb.append("ru".equals(lang) ? "\nВозможные слова: " : "\nPossible words: ").append(hint);
    }
    return sb.toString();
  }

  static String cleanTranscript(String s) {
    String t = s == null ? "" : s.strip();
    if (t.startsWith("```") && t.endsWith("```") && t.length() >= 6) {
      t = t.substring(3, t.length() - 3).strip();
      int nl = t.indexOf('\n');
      if (nl >= 0 && !t.substring(0, nl).contains(" ")) {
        t = t.substring(nl + 1).strip();
      }
    }
    t = t.replaceFirst("(?i)^(transcript|transcription|расшифровка|текст|text)\\s*[:\\-—]\\s*", "");
    return t.strip();
  }

  static CompletableFuture<String> test(String mode) {
    String q = "Ответь одним словом: ok";
    if (!listens()) {
      return ask(new JsonPrimitive(q), null, deadline(mode));
    }

    JsonArray content = new JsonArray();
    content.add(text(q));
    content.add(audio(silence(500)));
    return ask(content, null, deadline(mode));
  }

  private static JsonObject text(String s) {
    JsonObject o = new JsonObject();
    o.addProperty("type", "text");
    o.addProperty("text", s);
    return o;
  }

  private static JsonObject audio(byte[] wav) {
    JsonObject in = new JsonObject();
    in.addProperty("data", Base64.getEncoder().encodeToString(wav));
    in.addProperty("format", "wav");
    JsonObject o = new JsonObject();
    o.addProperty("type", "input_audio");
    o.add("input_audio", in);
    return o;
  }

  private static byte[] silence(int ms) {
    int n = 16 * ms * 2;
    ByteBuffer b = ByteBuffer.allocate(44 + n).order(ByteOrder.LITTLE_ENDIAN);
    b.put("RIFF".getBytes(StandardCharsets.US_ASCII))
        .putInt(36 + n)
        .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII))
        .putInt(16)
        .putShort((short) 1)
        .putShort((short) 1)
        .putInt(16000)
        .putInt(32000)
        .putShort((short) 2)
        .putShort((short) 16)
        .put("data".getBytes(StandardCharsets.US_ASCII))
        .putInt(n);
    return b.array();
  }

  private static Builder request(String path, long deadline) {
    Builder b = HttpRequest.newBuilder(URI.create(base() + path)).timeout(left(deadline));
    if (!key().isEmpty()) {
      b.header("Authorization", "Bearer " + key());
    }
    if (opencode()) {
      b.header("x-opencode-session", JudgeConfig.opencodeSession);
    }

    return b;
  }

  static CompletableFuture<String> hear(byte[] wav, String lang, String hint, long deadline) {
    String model = whisper();
    String boundary = "----spelllearn" + Long.toHexString(System.nanoTime());
    ByteArrayOutputStream out = new ByteArrayOutputStream(wav.length + 1024);
    field(out, boundary, "model", model);
    field(out, boundary, "language", lang);
    field(out, boundary, "response_format", "verbose_json");
    field(out, boundary, "temperature", "0");
    if (!hint.isBlank()) {
      field(out, boundary, "prompt", hint);
    }

    out.writeBytes(
        ("--"
                + boundary
                + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"take.wav\"\r\nContent-Type: audio/wav\r\n\r\n")
            .getBytes(StandardCharsets.UTF_8));
    out.writeBytes(wav);
    out.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

    HttpRequest req;
    try {
      req =
          request("/audio/transcriptions", deadline)
              .header("Content-Type", "multipart/form-data; boundary=" + boundary)
              .POST(BodyPublishers.ofByteArray(out.toByteArray()))
              .build();
    } catch (IllegalArgumentException e) {
      return CompletableFuture.failedFuture(new IllegalStateException("bad address: " + base()));
    }

    return call(req, model).thenApply(Groq::transcript);
  }

  private static void field(ByteArrayOutputStream out, String boundary, String name, String value) {
    out.writeBytes(
        ("--"
                + boundary
                + "\r\nContent-Disposition: form-data; name=\""
                + name
                + "\"\r\n\r\n"
                + value
                + "\r\n")
            .getBytes(StandardCharsets.UTF_8));
  }

  private static String transcript(JsonObject json) {
    StringBuilder sb = new StringBuilder();
    if (json.has("segments") && json.get("segments").isJsonArray()) {
      for (JsonElement el : json.getAsJsonArray("segments")) {
        if (el.isJsonObject()) {
          JsonObject s = el.getAsJsonObject();
          String text = AiJudge.str(s, "text");
          if (!text.isEmpty() && !(dbl(s, "no_speech_prob", 0.0) > 0.8)) {
            sb.append(
                    String.format(
                        Locale.ROOT, "[%.1f–%.1f] ", dbl(s, "start", 0.0), dbl(s, "end", 0.0)))
                .append(text)
                .append('\n');
          }
        }
      }
    } else {
      sb.append(AiJudge.str(json, "text"));
    }

    String t = sb.toString().strip();
    SpellLearnMod.LOGGER.info("Groq transcript chars={}", t.length());
    return t;
  }

  private static double dbl(JsonObject o, String key, double def) {
    try {
      return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsDouble() : def;
    } catch (NumberFormatException e) {
      return def;
    }
  }

  static CompletableFuture<String> ask(JsonElement content, JsonObject schema, long deadline) {
    return ask(model(), content, schema, deadline);
  }

  static CompletableFuture<String> ask(
      String model, JsonElement content, JsonObject schema, long deadline) {
    CompletableFuture<String> first = chatWithTransientRetry(model, content, schema, deadline);
    return own() && schema != null
        ? first
            .<CompletableFuture<? super String>>handle(
                (t, err) -> {
                  if (err == null) {
                    return CompletableFuture.completedFuture(t);
                  }

                  Throwable c = err.getCause() != null ? err.getCause() : err;
                  if (c instanceof Groq.Fail f
                      && (f.status == 400 || f.status == 404 || f.status == 422)) {
                    SpellLearnMod.LOGGER.info(
                        "AI judge custom: HTTP {} with json_schema, retry without it", f.status);
                    String tail =
                        "\n\nReply with a single JSON object that matches this JSON Schema, no text around it:\n"
                            + schema;
                    JsonElement plain;
                    if (content.isJsonArray()) {
                      JsonArray parts = content.getAsJsonArray().deepCopy();
                      parts.add(text(tail));
                      plain = parts;
                    } else {
                      plain = new JsonPrimitive(content.getAsString() + tail);
                    }

                    return chatWithTransientRetry(model, plain, null, deadline);
                  } else {
                    return CompletableFuture.failedFuture(c);
                  }
                })
            .thenCompose(f -> (CompletionStage<String>) f)
        : first;
  }

  /**
   * Text judging uses the low-latency DeepSeek variant first and falls back to the regular model
   * only if the fast endpoint is unavailable or fails after its retry.
   */
  static CompletableFuture<String> askText(JsonElement content, JsonObject schema, long deadline) {
    String primary = textModel();
    CompletableFuture<String> first = ask(primary, content, schema, deadline);
    if (!opencode() || primary.equals(OPENCODE_TEXT_FALLBACK_MODEL)) {
      return first;
    }
    return first
        .<CompletableFuture<? super String>>handle(
            (t, err) -> {
              if (err == null) {
                return CompletableFuture.completedFuture(t);
              }
              Throwable cause = unwrap(err);
              if (!fallbackAllowed(cause)) {
                return CompletableFuture.failedFuture(err);
              }
              long fallbackDeadline = Math.max(deadline, System.nanoTime() + 60_000_000_000L);
              SpellLearnMod.LOGGER.warn(
                  "AI judge text model {} failed ({}), falling back to {}",
                  primary,
                  cause.getMessage(),
                  OPENCODE_TEXT_FALLBACK_MODEL);
              return ask(OPENCODE_TEXT_FALLBACK_MODEL, content, schema, fallbackDeadline);
            })
        .thenCompose(f -> (CompletionStage<String>) f);
  }

  private static boolean fallbackAllowed(Throwable cause) {
    return !(cause instanceof Groq.Fail f && (f.status == 401 || f.status == 403));
  }

  private static CompletableFuture<String> chatWithTransientRetry(
      String model, JsonElement content, JsonObject schema, long deadline) {
    return chat(model, content, schema, deadline)
        .<CompletableFuture<? super String>>handle(
            (res, err) -> {
              if (err == null) {
                return CompletableFuture.completedFuture(res);
              }
              Throwable c = unwrap(err);
              if (!isTransientFailure(c)) {
                return CompletableFuture.failedFuture(err);
              }
              long retryDeadline = Math.max(deadline, System.nanoTime() + TIMEOUT_RETRY_EXTRA_NS);
              SpellLearnMod.LOGGER.warn(
                  "AI judge transient error on {} ({}), retrying once...", model, c.getMessage());
              return CompletableFuture.supplyAsync(
                      () -> Boolean.TRUE,
                      CompletableFuture.delayedExecutor(600L, TimeUnit.MILLISECONDS))
                  .thenCompose(ignored -> chat(model, content, schema, retryDeadline));
            })
        .thenCompose(f -> (CompletionStage<String>) f);
  }

  private static Throwable unwrap(Throwable err) {
    Throwable c = err;
    while (c != null
        && (c instanceof java.util.concurrent.CompletionException
            || c instanceof java.util.concurrent.ExecutionException)
        && c.getCause() != null
        && c.getCause() != c) {
      c = c.getCause();
    }
    return c == null ? err : c;
  }

  static boolean isTransientFailure(Throwable err) {
    Throwable c = unwrap(err);
    return c instanceof HttpTimeoutException
        || (c instanceof Groq.Fail f && (f.status <= 0 || f.status == 429 || f.status >= 500));
  }

  private static CompletableFuture<String> chat(
      String model, JsonElement content, JsonObject schema, long deadline) {
    JsonObject msg = new JsonObject();
    msg.addProperty("role", "user");
    msg.add("content", content);
    JsonArray messages = new JsonArray();
    messages.add(msg);
    JsonObject body = new JsonObject();
    body.addProperty("model", model);
    body.add("messages", messages);
    if (schema != null) {
      JsonObject js = new JsonObject();
      js.addProperty("name", "verdict");
      js.addProperty("strict", true);
      js.add("schema", strict(schema.deepCopy()));
      JsonObject format = new JsonObject();
      format.addProperty("type", "json_schema");
      format.add("json_schema", js);
      body.add("response_format", format);
    }

    HttpRequest req;
    try {
      req =
          request("/chat/completions", deadline)
              .header("Content-Type", "application/json")
              .POST(BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
              .build();
    } catch (IllegalArgumentException e) {
      return CompletableFuture.failedFuture(new IllegalStateException("bad address: " + base()));
    }

    return call(req, model).thenApply(Groq::completionText);
  }

  /**
   * Extracts assistant text from a chat-completions response. Some OpenCode Go upstreams return the
   * answer in {@code reasoning_content} or {@code reasoning} with {@code content: null}; treat
   * those as the text instead of failing the whole check/transcription.
   */
  static String completionText(JsonObject json) {
    JsonArray choices =
        json != null && json.has("choices") && json.get("choices").isJsonArray()
            ? json.getAsJsonArray("choices")
            : null;
    if (choices == null || choices.isEmpty()) {
      throw new IllegalStateException("no choices");
    }
    JsonObject choice = choices.get(0).getAsJsonObject();
    JsonObject message =
        choice.has("message") && choice.get("message").isJsonObject()
            ? choice.getAsJsonObject("message")
            : new JsonObject();
    String text = AiJudge.str(message, "content");
    if (text.isEmpty()) {
      text = AiJudge.str(message, "reasoning_content");
    }
    if (text.isEmpty()) {
      text = AiJudge.str(message, "reasoning");
    }
    if (text.isEmpty()) {
      throw new IllegalStateException("no text: " + AiJudge.str(choice, "finish_reason"));
    }
    return text;
  }

  private static JsonObject strict(JsonObject s) {
    if (s.has("properties") && s.get("properties").isJsonObject()) {
      s.addProperty("additionalProperties", false);

      for (String k : s.getAsJsonObject("properties").keySet()) {
        strict(s.getAsJsonObject("properties").getAsJsonObject(k));
      }
    }

    if (s.has("items") && s.get("items").isJsonObject()) {
      strict(s.getAsJsonObject("items"));
    }

    return s;
  }

  private static CompletableFuture<JsonObject> call(HttpRequest req, String model) {
    long t0 = System.nanoTime();
    return AiJudge.http()
        .sendAsync(req, BodyHandlers.ofString(StandardCharsets.UTF_8))
        .handle(
            (r, err) -> {
              String took = String.format(Locale.ROOT, "%.1f", (System.nanoTime() - t0) / 1.0E9);
              if (err != null) {
                Throwable cause = err.getCause() != null ? err.getCause() : err;
                boolean timeout = cause instanceof HttpTimeoutException;
                SpellLearnMod.LOGGER.info(
                    "AI judge try model={} -> {} {}s",
                    new Object[] {
                      model, timeout ? "timeout" : cause.getClass().getSimpleName(), took
                    });
                if (timeout) {
                  throw new Groq.Fail(-1, "timeout after " + took + " s");
                } else {
                  throw new IllegalStateException(
                      cause.getClass().getSimpleName() + ": " + cause.getMessage());
                }
              } else {
                SpellLearnMod.LOGGER.info(
                    "AI judge try model={} -> HTTP {} {}s",
                    new Object[] {model, r.statusCode(), took});

                JsonObject json;
                try {
                  json = JsonParser.parseString(r.body()).getAsJsonObject();
                } catch (Exception e) {
                  throw new Groq.Fail(r.statusCode(), "HTTP " + r.statusCode() + ", not JSON");
                }

                if (r.statusCode() == 200) {
                  SpellLearnMod.LOGGER.info("AI judge ok model={}", model);
                  return json;
                } else {
                  String msg =
                      json.has("error") && json.get("error").isJsonObject()
                          ? AiJudge.str(json.getAsJsonObject("error"), "message")
                          : "";
                  throw new Groq.Fail(
                      r.statusCode(),
                      "HTTP " + r.statusCode() + ": " + (msg.isEmpty() ? "no message" : msg));
                }
              }
            });
  }

  static String note(boolean ru, boolean timed) {
    if (timed) {
      return ru
          ? "\n\nВАЖНО: аудио у тебя нет. Ниже — расшифровка записи автоматическим распознаванием речи, в квадратных скобках — секунды записи. Всё, что выше сказано про «аудио» и «слышишь», относится к этой расшифровке. Распознавание ошибается, особенно на рэпе: если в строке стоит слово, похожее по звучанию на её слово-цель, считай, что слово-цель прозвучало, и в said пиши строку с исправленным словом. Раскладывай текст по строкам по секундам из разметки. Звучание и подачу (критерий 5) оценить нельзя — не учитывай их. Пустая расшифровка — рэпер молчал.\n"
          : "\n\nIMPORTANT: you have no audio. Below is a transcript of the recording made by automatic speech recognition, with recording seconds in square brackets. Everything above about \"audio\" and \"hear\" refers to this transcript. Recognition makes mistakes, especially on rap: if a line has a word that sounds like its target word, count the target word as said and write the line with the corrected word in said. Split the text into lines by the seconds of the timing. Sound and delivery (criterion 5) cannot be judged — ignore them. An empty transcript means the rapper said nothing.\n";
    }
    return ru
        ? "\n\nВАЖНО: аудио у тебя нет. Ниже — дословная расшифровка записи. Таймкодов слов нет; используй ориентировочные тайминги сегментов выше, чтобы разложить реплики и ошибки. Распознавание ошибается: если в строке стоит слово, похожее по звучанию на её слово-цель, считай, что слово-цель прозвучало, и в said пиши строку с исправленным словом. Звучание и подачу (критерий 5) оценить нельзя — не учитывай их. Пустая расшифровка — кандидат молчал.\n"
        : "\n\nIMPORTANT: you have no audio. Below is a verbatim transcript of the recording. It has no word timestamps; use the rough segment timing above to place lines and mistakes. Recognition makes mistakes: if a line has a word that sounds like its target word, count the target word as said and write the line with the corrected word in said. Sound and delivery (criterion 5) cannot be judged — ignore them. An empty transcript means the candidate said nothing.\n";
  }

  private static String block(boolean ru, String label, String text) {
    String head =
        label.isEmpty()
            ? (ru ? "Расшифровка записи" : "Transcript of the recording")
            : (ru ? "Расшифровка записи " : "Transcript of recording ") + label;
    return "\n"
        + head
        + ":\n"
        + (text.isBlank() ? (ru ? "(пусто — голоса нет)" : "(empty — no voice)") : text)
        + "\n";
  }

  private static final class Fail extends IllegalStateException {
    final int status;

    Fail(int status, String msg) {
      super(msg);
      this.status = status;
    }
  }

  record Take(String label, byte[] wav, String hint, boolean silent) {}
}
