package com.spelllearn.mod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.spelllearn.mod.Config;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.BattlePlan;
import com.spelllearn.mod.battle.IeltsBank;
import com.spelllearn.mod.battle.IeltsGrader;
import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsSpeakingPacing;
import com.spelllearn.mod.battle.IeltsWritingPacing;
import com.spelllearn.mod.battle.Round;
import com.spelllearn.mod.battle.Verses;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Authenticator;
import java.net.Authenticator.RequestorType;
import java.net.InetSocketAddress;
import java.net.PasswordAuthentication;
import java.net.Proxy;
import java.net.Proxy.Type;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Builder;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

public final class AiJudge {
  private static final String ENDPOINT =
      "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent";
  static final int FAST_THINKING = 1024;
  private static HttpClient http;
  public static volatile Supplier<AiJudge.Verdict> stub;
  private static final List<String> SILENCE_RU =
      List.of(
          "Тишина в эфире. Моб даже не вспотел — ты пришёл помолчать?",
          "Микрофон есть, рэпера нет. Курица в соседнем дворе читает лучше.",
          "Ты зачитал ровно ничего. Это не баттл, это минута молчания по твоей карьере.");
  private static final List<String> SILENCE_RU_MAT =
      List.of(
          "Тишина в эфире. Моб даже не вспотел — ты, блядь, пришёл помолчать?",
          "Нихуя не зачитал. Это не баттл, это минута молчания по твоей карьере.",
          "Микрофон есть, рэпера нет. Моб разъебал тебя, просто постояв рядом.");
  private static final List<String> SILENCE_EN =
      List.of(
          "Dead air. The mob didn't even break a sweat — did you come here to nap?",
          "Mic on, rapper off. A chicken next door spits better than that.",
          "You rapped exactly nothing. That's not a battle, that's a moment of silence for your career.");
  private static final List<String> SILENCE_EN_MAT =
      List.of(
          "Dead fucking air. The mob didn't even break a sweat.",
          "You said jack shit. That's a moment of silence for your career.",
          "Mic on, rapper off. The mob wrecked you just by standing there.");
  private static final int SILENCE_SCORE = 5;
  private static final int SILENCE_MOB = 50;
  static final String COMMENT_ALT_RU =
      "comment_alt — тот же добивающий панчлайн по-английски, для англоязычного зрителя: не дословный перевод, а такой же смешной и дерзкий панч на живом английском, с тем же смыслом и тем же решением, мат — так же, как в comment, те же запреты на числа и градусы.";
  static final String COMMENT_ALT_EN =
      "comment_alt — the same closing punchline in Russian, for a Russian-speaking viewer: not a word-for-word translation, but an equally funny and cocky punch in natural Russian slang with the same meaning and the same verdict, swearing exactly as in comment, the same bans on numbers and degrees.";

  private AiJudge() {}

  static synchronized HttpClient http() {
    if (http == null) {
      Builder b = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10L));
      InetSocketAddress px = JudgeConfig.proxy;
      if (px != null) {
        final Proxy via = new Proxy(Type.HTTP, px);
        b.proxy(
            new ProxySelector() {
              @Override
              public List<Proxy> select(URI uri) {
                String h = uri.getHost() == null ? "" : uri.getHost();
                boolean local =
                    h.equalsIgnoreCase("localhost") || h.startsWith("127.") || h.contains("::1");
                return List.of(local ? Proxy.NO_PROXY : via);
              }

              @Override
              public void connectFailed(URI uri, SocketAddress sa, IOException e) {}
            });
        if (!JudgeConfig.proxyUser.isEmpty()) {
          final PasswordAuthentication login =
              new PasswordAuthentication(
                  JudgeConfig.proxyUser, JudgeConfig.proxyPass.toCharArray());
          b.authenticator(
              new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                  return this.getRequestorType() == RequestorType.PROXY ? login : null;
                }
              });
        }
      }

      http = b.build();
    }

    return http;
  }

  static synchronized void reset() {
    http = null;
  }

  public static CompletableFuture<String[]> test(String mode) {
    long t0 = System.nanoTime();
    if (JudgeConfig.groq(mode)) {
      return Groq.test(mode)
          .thenApply(
              t ->
                  new String[] {
                    Groq.model(),
                    t,
                    String.format(Locale.ROOT, "%.1f", (System.nanoTime() - t0) / 1.0E9)
                  });
    }

    JsonObject body = new JsonObject();
    body.add("contents", contents(part("Ответь одним словом: ok"), null));
    return send(body, mode)
        .thenApply(
            a ->
                new String[] {
                  a.model(),
                  text(a.json()),
                  String.format(Locale.ROOT, "%.1f", (System.nanoTime() - t0) / 1.0E9)
                });
  }

  public static CompletableFuture<JsonObject> premiumCheck() {
    HttpRequest req =
        HttpRequest.newBuilder(URI.create(JudgeConfig.premiumUrl + "/check"))
            .timeout(Duration.ofSeconds(15L))
            .header("Authorization", "Bearer " + JudgeConfig.premiumKey)
            .GET()
            .build();
    return http()
        .sendAsync(req, BodyHandlers.ofString(StandardCharsets.UTF_8))
        .thenApply(
            r -> {
              JsonObject json;
              try {
                json = JsonParser.parseString(r.body()).getAsJsonObject();
              } catch (Exception e) {
                json = new JsonObject();
                json.addProperty("ok", false);
                json.addProperty("reason", "upstream");
              }

              json.addProperty("http", r.statusCode());
              return json;
            });
  }

  static CompletableFuture<AiJudge.Verdict> judge(
      BattlePlan plan, Round round, byte[] wav, float[] starts, String alias, String mode) {
    Supplier<AiJudge.Verdict> fake = stub;
    if (fake != null) {
      SpellLearnMod.LOGGER.info("AI judge stub verdict");
      return CompletableFuture.supplyAsync(
          fake, CompletableFuture.delayedExecutor(1500L, TimeUnit.MILLISECONDS));
    } else {
      int lines = round.lines.size();
      boolean ielts = IeltsBank.isIelts(plan);
      float wavSeconds = Math.max(2.0F, (wav.length - 44) / 32000.0F);
      CompletableFuture<AiJudge.Verdict> fut;
      if (JudgeConfig.groq(mode)) {
        SpellLearnMod.LOGGER.info(
            "AI judge request mode={} provider={} whisper={} model={} audio={} bytes",
            new Object[] {mode, Groq.provider(), Groq.whisper(), Groq.model(), wav.length});
        fut =
            Groq.judge(
                    prompt(plan, round, starts, wavSeconds, alias, null),
                    plan.lang(),
                    List.of(new Groq.Take("", wav, Groq.hint(round), false)),
                    schema(ielts),
                    mode)
                .thenApply(s -> parse(s, lines, plan, wavSeconds));
      } else {
        fut =
            CompletableFuture.<JsonObject>supplyAsync(
                    () -> {
                      JsonObject audio = new JsonObject();
                      JsonObject inline = new JsonObject();
                      inline.addProperty("mimeType", "audio/wav");
                      inline.addProperty("data", Base64.getEncoder().encodeToString(wav));
                      audio.add("inlineData", inline);
                      JsonObject body = new JsonObject();
                      body.add(
                          "contents",
                          contents(
                              part(prompt(plan, round, starts, wavSeconds, alias, null)), audio));
                      JsonObject gen = new JsonObject();
                      gen.addProperty("responseMimeType", "application/json");
                      gen.add("responseJsonSchema", schema(ielts));
                      if ("fast".equals(mode)) {
                        JsonObject thinking = new JsonObject();
                        thinking.addProperty("thinkingBudget", 1024);
                        gen.add("thinkingConfig", thinking);
                      }

                      body.add("generationConfig", gen);
                      body.add("safetySettings", safety());
                      SpellLearnMod.LOGGER.info(
                          "AI judge request mode={} model={} audio={} bytes, key set, {} chars",
                          new Object[] {
                            mode, JudgeConfig.model(mode), wav.length, JudgeConfig.aiKey.length()
                          });
                      return body;
                    })
                .thenCompose(b -> send(b, mode))
                .thenApply(a -> parse(text(a.json()), lines, plan, wavSeconds));
      }
      if (ielts) {
        return fut.exceptionally(err -> offlineIeltsSpeakingFallback(plan, wavSeconds, err));
      }
      return fut;
    }
  }

  private static AiJudge.Verdict offlineIeltsSpeakingFallback(
      BattlePlan plan, float wavSeconds, Throwable err) {
    Throwable cause = err != null && err.getCause() != null ? err.getCause() : err;
    String errMsg = cause == null ? "timeout" : String.valueOf(cause.getMessage());
    SpellLearnMod.LOGGER.warn(
        "IELTS Speaking AI failed after retries ({}), using resilient offline pacing fallback",
        errMsg);
    int target = IeltsBank.targetScore(plan.tier());
    IeltsSpeakingPacing.Target paceTarget = IeltsSpeakingPacing.forTier(plan.tier());
    IeltsSpeakingPacing.Zone zone = IeltsSpeakingPacing.zoneOf(paceTarget, wavSeconds);
    int score =
        wavSeconds < 3.0F
            ? 35
            : (zone == IeltsSpeakingPacing.Zone.SWEET_SPOT
                ? target
                : (zone == IeltsSpeakingPacing.Zone.TOO_LONG ? target : Math.max(45, target - 5)));
    score = IeltsBank.roundToHalfBandScore(score);
    String comment =
        String.format(
            Locale.ROOT,
            "[Offline Fallback] AI examiner timed out (%s). Preserved your %.1fs answer using pacing rubric — replay your voice in Review!",
            errMsg,
            wavSeconds);
    String commentRu =
        "ИИ-экзаменатор не ответил вовремя ("
            + errMsg
            + "), поэтому сработал отказоустойчивый оффлайн-зачёт по длительности речи. Прослушай свою запись в ревью!";
    return new AiJudge.Verdict(
        "(Offline fallback — AI unavailable, listen to your saved audio above)",
        score,
        0,
        target,
        comment,
        "",
        List.of(),
        score,
        commentRu,
        List.of());
  }

  static CompletableFuture<AiJudge.Verdict> judgeDuo(
      BattlePlan plan, Round round, byte[] wavA, byte[] wavB, AiJudge.Pair duo, String mode) {
    Supplier<AiJudge.Verdict> fake = stub;
    if (fake != null) {
      SpellLearnMod.LOGGER.info("AI judge stub verdict duo");
      return CompletableFuture.supplyAsync(
          fake, CompletableFuture.delayedExecutor(1500L, TimeUnit.MILLISECONDS));
    } else {
      int lines = round.lines.size();
      if (JudgeConfig.groq(mode)) {
        String hint = Groq.hint(round);
        SpellLearnMod.LOGGER.info(
            "AI judge request duo mode={} provider={} whisper={} model={} audio={}+{} bytes",
            new Object[] {
              mode, Groq.provider(), Groq.whisper(), Groq.model(), wavA.length, wavB.length
            });
        return Groq.judge(
                prompt(plan, round, null, 0.0F, "", duo),
                plan.lang(),
                List.of(
                    new Groq.Take("A (" + duo.a() + ")", wavA, hint, false),
                    new Groq.Take("B (" + duo.b() + ")", wavB, hint, false)),
                schema(),
                mode)
            .thenApply(s -> parse(s, lines));
      } else {
        return CompletableFuture.<JsonObject>supplyAsync(
                () -> {
                  boolean ru = plan.lang().equals("ru");
                  JsonArray parts = new JsonArray();
                  parts.add(
                      part(
                          ru
                              ? prompt(plan, round, null, 0.0F, "", duo)
                              : promptEn(plan, round, null, 0.0F, "", duo)));
                  parts.add(
                      part(ru ? "Запись A (" + duo.a() + "):" : "Recording A (" + duo.a() + "):"));
                  parts.add(audio(wavA));
                  parts.add(
                      part(ru ? "Запись B (" + duo.b() + "):" : "Recording B (" + duo.b() + "):"));
                  parts.add(audio(wavB));
                  JsonObject c = new JsonObject();
                  c.addProperty("role", "user");
                  c.add("parts", parts);
                  JsonArray contents = new JsonArray();
                  contents.add(c);
                  JsonObject body = new JsonObject();
                  body.add("contents", contents);
                  JsonObject gen = new JsonObject();
                  gen.addProperty("responseMimeType", "application/json");
                  gen.add("responseJsonSchema", schema());
                  if ("fast".equals(mode)) {
                    JsonObject thinking = new JsonObject();
                    thinking.addProperty("thinkingBudget", 1024);
                    gen.add("thinkingConfig", thinking);
                  }

                  body.add("generationConfig", gen);
                  body.add("safetySettings", safety());
                  SpellLearnMod.LOGGER.info(
                      "AI judge request duo mode={} model={} audio={}+{} bytes",
                      new Object[] {mode, JudgeConfig.model(mode), wavA.length, wavB.length});
                  return body;
                })
            .thenCompose(b -> send(b, mode))
            .thenApply(a -> parse(text(a.json()), lines));
      }
    }
  }

  static JsonObject audio(byte[] wav) {
    JsonObject inline = new JsonObject();
    inline.addProperty("mimeType", "audio/wav");
    inline.addProperty("data", Base64.getEncoder().encodeToString(wav));
    JsonObject o = new JsonObject();
    o.add("inlineData", inline);
    return o;
  }

  static CompletableFuture<AiJudge.Answer> send(JsonObject body, String mode) {
    String model = JudgeConfig.model(mode);
    long ms = JudgeConfig.timeoutS(mode) * 1000L;
    boolean premium = JudgeConfig.hasPremium();
    String fast = "accurate".equals(mode) ? "accurate" : "fast";
    HttpRequest req =
        HttpRequest.newBuilder(
                URI.create(
                    premium
                        ? JudgeConfig.premiumUrl + "/" + fast
                        : String.format(
                            "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent",
                            model)))
            .timeout(Duration.ofMillis(ms))
            .header(
                premium ? "Authorization" : "x-goog-api-key",
                premium ? "Bearer " + JudgeConfig.premiumKey : JudgeConfig.aiKey.strip())
            .header("Content-Type", "application/json")
            .POST(BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
            .build();
    long t0 = System.nanoTime();
    return http()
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
                  throw new AiJudge.HttpFail(-1, "timeout after " + ms + " ms");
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
                  throw new AiJudge.HttpFail(
                      r.statusCode(), "HTTP " + r.statusCode() + ", not JSON");
                }

                if (r.statusCode() == 200) {
                  SpellLearnMod.LOGGER.info("AI judge ok model={}", model);
                  return new AiJudge.Answer(model, json);
                } else {
                  String msg =
                      json.has("error") && json.getAsJsonObject("error").has("message")
                          ? json.getAsJsonObject("error").get("message").getAsString()
                          : "no message";
                  throw new AiJudge.HttpFail(r.statusCode(), "HTTP " + r.statusCode() + ": " + msg);
                }
              }
            });
  }

  static String text(JsonObject resp) {
    if (resp.has("promptFeedback") && resp.getAsJsonObject("promptFeedback").has("blockReason")) {
      throw new IllegalStateException(
          "blocked: " + resp.getAsJsonObject("promptFeedback").get("blockReason").getAsString());
    }

    JsonArray cands = resp.getAsJsonArray("candidates");
    if (cands != null && !cands.isEmpty()) {
      JsonObject c = cands.get(0).getAsJsonObject();
      StringBuilder sb = new StringBuilder();
      if (c.has("content") && c.getAsJsonObject("content").has("parts")) {
        for (JsonElement p : c.getAsJsonObject("content").getAsJsonArray("parts")) {
          JsonObject po = p.getAsJsonObject();
          if (po.has("text") && (!po.has("thought") || !po.get("thought").getAsBoolean())) {
            sb.append(po.get("text").getAsString());
          }
        }
      }

      if (sb.length() == 0) {
        String reason = c.has("finishReason") ? c.get("finishReason").getAsString() : "empty";
        throw new IllegalStateException("no text: " + reason);
      } else {
        return sb.toString();
      }
    } else {
      throw new IllegalStateException("no candidates");
    }
  }

  static AiJudge.Verdict parse(String text, int lines) {
    return parse(text, lines, null, 20.0F);
  }

  static AiJudge.Verdict parse(String text, int lines, BattlePlan plan) {
    return parse(text, lines, plan, 20.0F);
  }

  static AiJudge.Verdict parse(String text, int lines, BattlePlan plan, float wavSeconds) {
    int a = text.indexOf(123);
    int b = text.lastIndexOf(125);
    if (a >= 0 && b > a) {
      JsonObject o = JsonParser.parseString(text.substring(a, b + 1)).getAsJsonObject();
      boolean ielts = IeltsBank.isIelts(plan);
      int score = Math.max(0, num(o, "score", 50, 100));
      List<AiJudge.LineVerdict> perLine = new ArrayList<>();
      if (o.has("lines") && o.get("lines").isJsonArray()) {
        for (JsonElement el : o.getAsJsonArray("lines")) {
          if (el.isJsonObject() && perLine.size() < lines) {
            JsonObject l = el.getAsJsonObject();
            boolean hit =
                l.has("hit") && l.get("hit").isJsonPrimitive() && l.get("hit").getAsBoolean();
            perLine.add(new AiJudge.LineVerdict(str(l, "said"), hit, num(l, "fit", -1, 100)));
          }
        }
      }

      int hits = num(o, "words_hit", -1, lines);
      if (!perLine.isEmpty()) {
        hits = (int) perLine.stream().filter(AiJudge.LineVerdict::hit).count();
      }

      int mob;
      boolean playerWins;
      if (ielts) {
        score = IeltsBank.roundToHalfBandScore(score);
        mob = IeltsBank.targetScore(plan.tier());
        playerWins = score >= mob;
      } else {
        mob = num(o, "mob_score", 50, 100);
        String winner = str(o, "winner").toLowerCase(Locale.ROOT);
        playerWins = winner.startsWith("p") || !winner.startsWith("m") && score >= mob;
        if (playerWins != score >= mob) {
          int mid = (score + mob) / 2;
          int hi = Math.max(2, Math.min(100, mid + 1));
          score = playerWins ? hi : hi - 2;
          mob = playerWins ? hi - 2 : hi;
        }
      }

      String transcript = str(o, "transcript");
      List<IeltsMistake> mistakes =
          ielts
              ? IeltsMistake.sortAndSpaceTimestamps(
                  parseMistakesArray(o, 6), transcript, wavSeconds)
              : List.of();

      return new AiJudge.Verdict(
          transcript,
          score,
          hits,
          mob,
          plainComment(str(o, "comment")),
          str(o, "best_line"),
          perLine,
          num(o, "coherence", -1, 100),
          plainComment(str(o, "comment_alt")),
          mistakes);
    } else {
      throw new IllegalStateException("answer is not JSON");
    }
  }

  static int num(JsonObject o, String key, int def, int max) {
    if (o.has(key) && o.get(key).isJsonPrimitive()) {
      try {
        return Math.max(0, Math.min(max, Math.round(o.get(key).getAsFloat())));
      } catch (NumberFormatException e) {
        return def;
      }
    } else {
      return def;
    }
  }

  static String plainComment(String c) {
    return c.replaceAll("[+\\-−]?\\d+(?:[.,]\\d+)?\\s*(?:°|%)", "")
        .replaceAll("\\s{2,}", " ")
        .replaceAll("\\s+([,.!?])", "$1")
        .strip();
  }

  static String str(JsonObject o, String key) {
    return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString().strip() : "";
  }

  public static AiJudge.Verdict silence(String lang, int lines, RandomSource random) {
    boolean mat = (Boolean) Config.MAT.get();
    List<String> ru = mat ? SILENCE_RU_MAT : SILENCE_RU;
    List<String> en = mat ? SILENCE_EN_MAT : SILENCE_EN;
    List<AiJudge.LineVerdict> perLine = new ArrayList<>();

    for (int i = 0; i < lines; i++) {
      perLine.add(new AiJudge.LineVerdict("", false, 0));
    }

    int n = random.nextInt(ru.size());
    boolean isRu = lang.equals("ru");
    return new AiJudge.Verdict(
        "", 5, 0, 50, (isRu ? ru : en).get(n), "", perLine, 0, (isRu ? en : ru).get(n));
  }

  static void markup(
      StringBuilder sb,
      BattlePlan plan,
      Round round,
      float[] starts,
      float wavSeconds,
      boolean ru) {
    int bpl = round.beat.beatsPerLine();
    double beatLen = round.beat.beatLength();
    int per = Math.max(1, plan.playerLines());

    for (int i = 0; i < round.lines.size(); i++) {
      Round.Line l = round.lines.get(i);
      sb.append(ru ? "Раунд " : "Round ")
          .append(i / per + 1)
          .append(ru ? ", строка " : ", line ")
          .append(i % per + 1)
          .append(": ");
      float t0 = i < starts.length ? starts[i] : 0.0F / 0.0F;
      if (Float.isNaN(t0)) {
        sb.append(ru ? "время в записи неизвестно" : "time in the recording unknown");
      } else {
        boolean next =
            i + 1 < round.lines.size()
                && (i + 1) % per != 0
                && i + 1 < starts.length
                && !Float.isNaN(starts[i + 1]);
        double t1 = next ? starts[i + 1] : Math.min(wavSeconds, t0 + (bpl + 1) * beatLen);
        double want = t0 + (l.targetBeat - l.startBeat) * beatLen;
        sb.append(
            String.format(
                Locale.ROOT,
                ru
                    ? "около %.1f–%.1f с, слово-цель ждали ближе к %.1f с"
                    : "about %.1f–%.1f s, target word expected near %.1f s",
                t0,
                t1,
                want));
      }

      if (ru) {
        sb.append(", слово-цель «").append(l.word).append("»\n");
      } else {
        sb.append(", target word \"").append(l.word).append("\"\n");
      }
    }
  }

  static void markupDuo(
      StringBuilder sb, BattlePlan plan, Round round, AiJudge.Pair d, boolean ru) {
    int bpl = round.beat.beatsPerLine();
    double beatLen = round.beat.beatLength();
    int per = Math.max(1, plan.playerLines());

    for (int i = 0; i < round.lines.size(); i++) {
      Round.Line l = round.lines.get(i);
      boolean byA = BattlePlan.byFirst(i % per);
      float[] st = byA ? d.startsA() : d.startsB();
      sb.append(ru ? "Раунд " : "Round ")
          .append(i / per + 1)
          .append(ru ? ", строка " : ", line ")
          .append(i % per + 1)
          .append(ru ? ", читает " : ", read by ")
          .append(byA ? d.a() : d.b())
          .append(
              ru
                  ? (byA ? " (запись A): " : " (запись B): ")
                  : (byA ? " (recording A): " : " (recording B): "));
      float t0 = i < st.length ? st[i] : 0.0F / 0.0F;
      if (Float.isNaN(t0)) {
        sb.append(ru ? "время в записи неизвестно" : "time in the recording unknown");
      } else {
        boolean next =
            i + 1 < round.lines.size()
                && (i + 1) % per != 0
                && BattlePlan.byFirst((i + 1) % per) == byA
                && i + 1 < st.length
                && !Float.isNaN(st[i + 1]);
        double t1 =
            next
                ? st[i + 1]
                : Math.min(byA ? d.secondsA() : d.secondsB(), t0 + (bpl + 1) * beatLen);
        double want = t0 + (l.targetBeat - l.startBeat) * beatLen;
        sb.append(
            String.format(
                Locale.ROOT,
                ru
                    ? "около %.1f–%.1f с, слово-цель ждали ближе к %.1f с"
                    : "about %.1f–%.1f s, target word expected near %.1f s",
                t0,
                t1,
                want));
      }

      if (ru) {
        sb.append(", слово-цель «").append(l.word).append("»\n");
      } else {
        sb.append(", target word \"").append(l.word).append("\"\n");
      }
    }
  }

  private static String prompt(
      BattlePlan plan,
      Round round,
      float[] starts,
      float wavSeconds,
      String alias,
      AiJudge.Pair duo) {
    if (IeltsBank.isIelts(plan)) {
      return promptIelts(plan, round, starts, wavSeconds, alias);
    }
    if (!plan.lang().equals("ru")) {
      return promptEn(plan, round, starts, wavSeconds, alias, duo);
    }

    String mob = plan.mobName().getString();
    Verses.Section sec =
        Verses.forMob(new ResourceLocation(plan.mobType()), plan.tier(), plan.lang());
    boolean mat = (Boolean) Config.MAT.get();
    StringBuilder sb = new StringBuilder();
    String player = alias.isEmpty() ? "игрок" : alias;
    String rival = plan.mobAlias().isEmpty() ? mob : plan.mobAlias() + " (" + mob + ")";
    sb.append(
            "Ты — ведущий и судья рэп-баттла в комедийном ролике по Minecraft. Судишь по разъёбу: кто кого ")
        .append("жёстче разнёс. Ты дерзкий, острый на язык, ")
        .append(mat ? "материшься смачно и к месту" : "без мата, но злой")
        .append(
            ", стебёшь, когда есть за что, и так же громко признаёшь, когда разнесли по-настоящему.\n");
    if (duo != null) {
      sb.append("Рэперы ")
          .append(duo.a())
          .append(" и ")
          .append(duo.b())
          .append(" вдвоём баттлятся с мобом ");
    } else {
      sb.append("Рэпер ").append(player).append(" баттлится с мобом ");
    }

    sb.append(rival).append(" (уровень ").append(plan.tier()).append(" из 5).\n");
    sb.append("Характер моба по его репликам: ")
        .append(String.join(" / ", sec.intro()))
        .append(" / ")
        .append(String.join(" / ", sec.win()))
        .append("\n\nКуплеты, которые моб зачитал игроку:\n");

    for (int r = 0; r < plan.rounds(); r++) {
      sb.append("Раунд ").append(r + 1).append(":\n");

      for (String l : plan.verses().get(r)) {
        sb.append("  ").append(l).append('\n');
      }
    }

    sb.append(
            "\nПравило баттла: на экране игроку подсвечивались слова-цели (суфлёр), по одному на строку. Строку игрок ")
        .append(
            "сочиняет сам и вставляет в неё своё слово-цель, обычно в конец (строка — примерно такт из ")
        .append(round.beat.beatsPerLine())
        .append(" долей).\n")
        .append(
            "В аудио только ходы игрока, раунды склеены подряд. Примерная разметка записи — только подсказка, ")
        .append(
            "где искать строку и её слово; паузы, переносы и сдвиги на долю — нормально, за них не штрафуй:\n");
    if (duo == null) {
      markup(sb, plan, round, starts, wavSeconds, true);
    } else {
      markupDuo(sb, plan, round, duo, true);
      sb.append("\nЭто парный баттл: ")
          .append(duo.a())
          .append(" (A) и ")
          .append(duo.b())
          .append(" (B) читают одной командой ")
          .append(
              "против моба. Ход разбит на блоки по 4 строки по очереди: первый блок у A, второй у B и так далее — в разметке ")
          .append(
              "у каждой строки сказано, кто её читает. Аудио — две записи: сначала запись A (только его строки), потом ")
          .append(
              "запись B (только его строки); время в разметке — от начала записи того, кто читает. Суди команду целиком: ")
          .append(
              "«игрок» ниже — это они оба вместе. score — насколько холодно они вдвоём разнесли моба; lines — по всем ")
          .append(
              "строкам разметки по порядку, обоих рэперов; transcript — обе записи с метками «A:» и «B:». Молчание одного ")
          .append("из них — минус всей команде, подхват строк напарника — плюс.\n");
    }

    sb.append(
            "\nАудио — запись ходов игрока (если там тишина или шум — значит, игрок молчал). Оценку выносишь только ты, ")
        .append("по тому, что слышишь.\n")
        .append("Как судить — критерии по убыванию веса:\n")
        .append(
            "1. Строка ведёт к своему слову — главное, примерно треть оценки. Каждая строка по смыслу подводит к своему ")
        .append(
            "слову-цели, и слово — естественное завершение её мысли, а не прилеплено в конце к постороннему тексту. ")
        .append(
            "Пример, слово «корм»: «ты на ферме ешь с ведра свой корм» — логично и в тему; «я иду домой, у меня дела, ")
        .append(
            "корм» — прилеплено, за такую строку почти ноль. Плюс строки связаны с баттлом, с этим мобом, в них есть мысль. ")
        .append(
            "Строки суди вместе, как куплет, а не каждую по отдельности: строка может подхватывать предыдущую — её слово, ")
        .append(
            "образ или мысль («ты же просто ебучий свистун» → «посвисти, сука, я колдун»: «посвисти» отвечает на «свистуна»). ")
        .append(
            "Это не случайные слова, а связка — такая строка и весь куплет холоднее. Связь строк не обязательна, ")
        .append(
            "но если она есть — это плюс. Бессвязный бред — низкая оценка, даже если все слова суфлёра сказаны и всё ровно в бит. ")
        .append("Бормотание, чушь без смысла и тишина — score не выше 15.\n")
        .append(
            "2. Рифмы — около четверти оценки: логичны по смыслу; сложность рифм — многосложные и внутренние рифмы в плюс.\n")
        .append(
            "3. Слова суфлёра — около пятой части: прозвучало ли слово-цель в своей строке, по её смыслу, а не в соседней. ")
        .append(
            "Точно в последнюю долю не обязательно: читать с паузами и разрывами, не как робот, — нормально. ")
        .append("Отсебятина без слов суфлёра — минус.\n")
        .append("4. Панчи и юмор, ответ на куплеты моба: кто кого разнёс жёстче.\n")
        .append("5. Звучание, подача, флоу и уверенность — меньше всего.\n")
        .append(
            "Импровизация — про стиль, стёб и унижение соперника, а не про точность фактов. Звать моба можно как угодно ")
        .append(
            "(«Вась», «братан», любое имя или кличка — это обращение к нему и стёб, а не посторонний человек); ")
        .append(
            "отсылки к погоде, миру вокруг и самой игре — в тему (в этой игре «холод» — похвала). Не придирайся к ")
        .append("логике мелочей — оценивай, насколько стильно, смешно и унизительно для моба.\n")
        .append(
            "Мат — нормальная часть баттла: никогда не снижай за него оценку и не делай замечаний про мат, ")
        .append("сколько бы его ни было. Жёсткие оскорбления моба в рамках баттла — тоже норма.\n")
        .append(
            "mob_score — насколько холодные куплеты моба выше, по тем же критериям и той же шкале, что score игрока: ")
        .append(
            "связь строк, рифмы, панчи, насколько обидно и смешно (оценивай только текст куплетов моба, его характер — для фона).\n")
        .append("Лояльность улицы к игроку (репутация, −100..100): ")
        .append(plan.loyalty())
        .append(
            ". Учитывай слегка как социальный фон (не больше ±5 баллов), главное — сама импровизация.\n")
        .append("Калибровка (пример для курицы, слова-цели пузо, муза, медуза, обуза):\n")
        .append(
            "- «Я иду домой, там пузо / телефон зелёный, муза / сок в стакане, медуза / кот на крыше, обуза» — слова ")
        .append("сказаны, но смысла и связи нет: score 20–35.\n")
        .append(
            "- «Курица, квохчешь, отрастила пузо / твой куплет — мычанье без музы / на сцене дрожишь, как желе-медуза / ")
        .append(
            "для всего курятника ты, курица, обуза» — связно, бьёт по мобу, рифмы по смыслу: score 80–95.\n")
        .append(
            "score — насколько холодная импровизация игрока по этим критериям, от 0 до 100, по той же шкале, что mob_score: ")
        .append("0 — позор, 50 — средне, 100 — уничтожающе.\n")
        .append(
            "winner — кто кого разъебал жёстче: \"player\" (игрок) или \"mob\" (моб), ничьей нет. У победителя оценка выше: ")
        .append(
            "winner player — score больше mob_score, winner mob — mob_score больше score. Числа, winner и comment ")
        .append("не должны спорить: победил моб — не пиши, что игрок вывез, и наоборот.\n")
        .append("Верни JSON: transcript — что сказал игрок, дословно, строки через « / »; ")
        .append(
            "lines — массив по строкам из разметки, в том же порядке и той же длины: said — что игрок сказал в этой строке ")
        .append(
            "дословно (пусто, если молчал), hit — true, если слово-цель этой строки в ней прозвучало, ")
        .append(
            "fit — насколько холодная строка в контексте куплета, от 0 до 100: ведёт ли к своему слову-цели, подхватывает ли ")
        .append("соседние строки, панч (прилеплено и ни с чем не связано — около 0); ")
        .append(
            "coherence — насколько строки игрока связаны между собой и с баттлом, от 0 до 100; mob_score; score; winner; ")
        .append(
            "comment — твой добивающий панчлайн по итогам баттла, не длиннее 20 слов: смешно, дерзко и по делу, ")
        .append(mat ? "с матом, где он в тему, " : "без мата, ")
        .append(
            mat
                ? "облажался игрок — разъеби его насмешкой"
                : "облажался игрок — уничтожь его насмешкой")
        .append(", разнёс моба — хайпани так же жёстко; ")
        .append(
            "без оскорблений по национальности, ориентации и прочего такого. В comment не пиши чисел, процентов, ")
        .append(
            "градусов и слов «COLD», «холодно», «жара», «градус» — цифры и шкалу показывает игра.\n")
        .append(
            "comment_alt — тот же добивающий панчлайн по-английски, для англоязычного зрителя: не дословный перевод, а такой же смешной и дерзкий панч на живом английском, с тем же смыслом и тем же решением, мат — так же, как в comment, те же запреты на числа и градусы.");
    return sb.toString();
  }

  private static String promptEn(
      BattlePlan plan,
      Round round,
      float[] starts,
      float wavSeconds,
      String alias,
      AiJudge.Pair duo) {
    String mob = plan.mobName().getString();
    Verses.Section sec =
        Verses.forMob(new ResourceLocation(plan.mobType()), plan.tier(), plan.lang());
    boolean mat = (Boolean) Config.MAT.get();
    StringBuilder sb = new StringBuilder();
    String player = alias.isEmpty() ? "the player" : alias;
    String rival = plan.mobAlias().isEmpty() ? mob : plan.mobAlias() + " (" + mob + ")";
    String language = languageName(plan.lang());
    String altLanguage = languageName(plan.alt().lang());
    sb.append(
            "You are the host and judge of a rap battle in a comedy Minecraft video. You judge by who got wrecked ")
        .append("harder. You are cocky and sharp-tongued, ")
        .append(mat ? "you swear juicily and on point" : "no swearing, but vicious")
        .append(
            ", you mock when there is something to mock, and you hype just as loud when someone truly got destroyed.\n");
    if (duo != null) {
      sb.append("The rappers ")
          .append(duo.a())
          .append(" and ")
          .append(duo.b())
          .append(" are battling as a duo the mob ");
    } else {
      sb.append("The rapper ").append(player).append(" is battling the mob ");
    }

    sb.append(rival)
        .append(" (level ")
        .append(plan.tier())
        .append(" of 5). The battle is in ")
        .append(language)
        .append(".\n");
    sb.append("The mob's character, from its lines: ")
        .append(String.join(" / ", sec.intro()))
        .append(" / ")
        .append(String.join(" / ", sec.win()))
        .append("\n\nVerses the mob rapped at the player:\n");

    for (int r = 0; r < plan.rounds(); r++) {
      sb.append("Round ").append(r + 1).append(":\n");

      for (String l : plan.verses().get(r)) {
        sb.append("  ").append(l).append('\n');
      }
    }

    sb.append(
            "\nBattle rule: the screen showed the player target words (a prompter), one per line. The player ")
        .append(
            "makes up each line and puts its target word in it, usually at the end (a line is about one bar of ")
        .append(round.beat.beatsPerLine())
        .append(" beats).\n")
        .append(
            "The audio has only the player's turns, rounds glued back to back. The rough timing below is only a hint ")
        .append(
            "where to look for each line and its word; pauses, line breaks and being a beat off are fine, do not penalize them:\n");
    if (duo == null) {
      markup(sb, plan, round, starts != null ? starts : new float[0], wavSeconds, false);
    } else {
      markupDuo(sb, plan, round, duo, false);
      sb.append("\nThis is a duo battle: ")
          .append(duo.a())
          .append(" (A) and ")
          .append(duo.b())
          .append(" (B) rap as one team ")
          .append(
              "against the mob. The turn is split into blocks of 4 lines taking turns: the first block is A's, the second ")
          .append(
              "B's and so on — the timing says who reads each line. The audio is two recordings: first recording A (only ")
          .append(
              "his lines), then recording B (only his lines); times are from the start of the reader's own recording. ")
          .append(
              "Judge the team as a whole: \"the player\" below means both of them together. score — how cold the two of ")
          .append(
              "them wrecked the mob; lines — over all lines of the timing in order, both rappers; transcript — both ")
          .append(
              "recordings labelled \"A:\" and \"B:\". One of them staying silent is a minus for the whole team, picking up ")
          .append("the partner's lines is a plus.\n");
    }

    sb.append(
            "\nThe audio is a recording of the player's turns (if it is silence or noise, the player said nothing). ")
        .append("The verdict is yours alone, by what you hear.\n")
        .append("How to judge — criteria from heaviest to lightest:\n")
        .append(
            "1. Each line leads to its word — the main thing, about a third of the score. Every line builds up to its ")
        .append(
            "target word by meaning, and the word is the natural end of its thought, not glued onto unrelated words. ")
        .append(
            "Example, word \"feed\": \"you peck your feed from a bucket on the farm floor\" makes sense and fits; ")
        .append(
            "\"I'm going home, I'm busy today, feed\" is glued on, such a line gets almost zero. Also the lines connect to ")
        .append(
            "the battle, to this mob, they have a thought. Judge the lines together as a verse, not each one on its own: ")
        .append(
            "a line may pick up the previous one, its word, image or thought (\"you're just a fucking whistler\" -> ")
        .append(
            "\"whistle then, bitch, I'm the wizard\": \"whistle\" answers \"whistler\"). That is not random words but a link, ")
        .append(
            "such a line and the whole verse are colder. Links between lines are not required, but when they are there, ")
        .append("it is a plus. Incoherent nonsense scores low even if every ")
        .append(
            "prompter word was said and it is all on the beat. Mumbling, meaningless gibberish and silence: score at most 15.\n")
        .append(
            "2. Rhymes — about a quarter of the score: they make sense; multisyllabic and internal rhymes are a plus.\n")
        .append(
            "3. Prompter words — about a fifth: did the target word sound in its own line, by its meaning, not in a ")
        .append(
            "neighbouring one. Landing exactly on the last beat is not required: rapping with pauses and breaks, not like ")
        .append("a robot, is fine. Freestyling without the prompter words is a minus.\n")
        .append("4. Punchlines and humor, answering the mob's verses: who roasted whom harder.\n")
        .append("5. Sound, delivery, flow and confidence — the least.\n")
        .append(
            "Rap improvisation is about style, mockery and humiliating the opponent, not about getting facts right. The player ")
        .append(
            "may call the mob anything (\"bro\", \"Steve\", any name or nickname is addressing it and mocking it, not some ")
        .append(
            "other person); references to the weather, the world around and the game itself are on topic (in this game ")
        .append(
            "\"cold\" is praise). Do not nitpick the logic of small details — rate how stylish, funny and humiliating for the mob it is.\n")
        .append(
            "Swearing is a normal part of a rap battle: never lower the score for it and never comment on it, ")
        .append(
            "however much there is. Brutal insults at the mob within the battle are fine too.\n")
        .append(
            "mob_score — how cold the mob's verses above are, by the same criteria and on the same scale as the player's ")
        .append(
            "score: links between lines, rhymes, punchlines, how hurtful and funny (rate only the text of the mob's verses, ")
        .append("its character is background).\n")
        .append("The street's loyalty to the player (reputation, −100..100): ")
        .append(plan.loyalty())
        .append(
            ". Take it lightly as social background (no more than ±5 points), the performance itself matters most.\n")
        .append("Calibration (example for a chicken, target words wings, things, kings, rings):\n")
        .append(
            "- \"I'm walking home, wings / my phone is green, things / juice in a glass, kings / a cat on the roof, rings\" — ")
        .append("the words are said, but there is no meaning or connection: score 20–35.\n")
        .append(
            "- \"Chicken, you cluck but you can't use your wings / your verse is just squawking and feathers and things / ")
        .append(
            "on this stage you're a nugget, I'm the king of kings / you'll be fried in a bucket with onion rings\" — ")
        .append("coherent, hits the mob, rhymes make sense: score 80–95.\n")
        .append(
            "score — how cold the player's performance is by these criteria, 0 to 100, on the same scale as mob_score: ")
        .append("0 — shameful, 50 — average, 100 — devastating.\n")
        .append(
            "winner — who wrecked whom harder: \"player\" or \"mob\", no draws. The winner has the higher number: ")
        .append(
            "winner player — score above mob_score, winner mob — mob_score above score. The numbers, winner and comment ")
        .append(
            "must not contradict each other: if the mob won, do not say the player pulled it off, and vice versa.\n")
        .append(
            "Return JSON: transcript — what the player said, word for word, lines separated by \" / \"; ")
        .append(
            "lines — an array over the lines from the timing above, same order and same length: said — what the player ")
        .append(
            "said in that line word for word (empty if silent), hit — true if that line's target word sounded in it, ")
        .append(
            "fit — how cold the line is within the verse, 0 to 100: does it build up to its target word, does it pick up ")
        .append(
            "the neighbouring lines, is it a punchline (glued on and linked to nothing — about 0); ")
        .append(
            "coherence — how well the player's lines link to each other and to the battle, 0 to 100; ")
        .append(
            "mob_score; score; winner; comment — your savage closing punchline on the battle in ")
        .append(language)
        .append(", at most 20 words, funny, ")
        .append("cocky and to the point, ")
        .append(mat ? "swearing welcome; " : "no swearing; ")
        .append(
            "if the player flopped, roast them, if they destroyed the mob, hype them just as hard; ")
        .append(
            "no insults about nationality, orientation and the like. In comment do not write numbers, percentages, ")
        .append(
            "degrees or the words \"COLD\", \"cold\", \"heat\", \"degree\" — the game shows the numbers and the scale. ")
        .append("Write transcript, said and comment in ")
        .append(language)
        .append(".\n")
        .append("comment_alt — the same closing punchline in ")
        .append(altLanguage)
        .append(
            ", for a viewer of that language: not a word-for-word translation, but an equally funny and cocky punch with the same meaning and the same verdict, swearing exactly as in comment, the same bans on numbers and degrees.");
    return sb.toString();
  }

  static String promptIelts(
      BattlePlan plan, Round round, float[] starts, float wavSeconds, String alias) {
    String mob = plan.mobName().getString();
    String examiner = plan.mobAlias().isEmpty() ? mob : plan.mobAlias();
    String candidate = alias == null || alias.isEmpty() ? "the candidate" : alias;
    int target = IeltsBank.targetScore(plan.tier());
    String targetBand = IeltsBank.formatBand(target);
    String part = IeltsBank.partLabel(plan.tier());

    StringBuilder sb = new StringBuilder();
    sb.append(
            "You are an official, strict yet witty IELTS Speaking Examiner playing the character ")
        .append(examiner)
        .append(" (")
        .append(mob)
        .append(") in Minecraft. Candidate: ")
        .append(candidate)
        .append(".\n")
        .append("Exam task: IELTS Speaking ")
        .append(part)
        .append(" (Target passing score: Band ")
        .append(targetBand)
        .append(").\n")
        .append(
            "IMPORTANT: This is an IELTS Speaking test, NOT a rap battle! DO NOT grade rhyming, "
                + "rap flow, disses, or punchlines. Grade natural, coherent, fluent spoken English "
                + "answering the examiner's question(s).\n\n")
        .append("Examiner question / Cue Card shown to the candidate:\n");

    for (int r = 0; r < plan.rounds(); r++) {
      sb.append("Turn ").append(r + 1).append(": ");
      sb.append(String.join(" ", plan.verses().get(r))).append('\n');
    }

    sb.append(
            "\nThe screen showed target vocabulary words/connectors for each turn. A soft background "
                + "pulse kept pacing, and pauses/natural breathing are fine.\n")
        .append("Total audio duration: ")
        .append(String.format(Locale.ROOT, "%.1f seconds.\n", wavSeconds))
        .append("Rough segment timing & target words:\n");
    markup(sb, plan, round, starts != null ? starts : new float[0], wavSeconds, false);

    sb.append(
            "\nGrade the candidate strictly on the 4 official IELTS Speaking criteria (0.0 to 9.0):\n")
        .append(
            "1. FC (Fluency & Coherence): directly answers the question(s), maintains flow without "
                + "long stalling, uses logical connectors (however, moreover, for instance, as a result). "
                + "Silence, gibberish, or panic profanity (e.g. 'fuck you') severely lowers FC and Register.\n")
        .append(
            "2. LR (Lexical Resource): integrates the target words accurately in meaning and form "
                + "(e.g. 'cope with' is a verb phrase, 'squalor' and 'strife' are nouns, 'entirely' is an adverb). "
                + "Gluing target words into nonsense gets 0 credit.\n")
        .append(
            "3. GRA (Grammatical Range & Accuracy): explicitly detect & penalize these recurring errors: "
                + "(a) overusing 'I would' instead of 'I will' or Present Simple for real plans/facts; "
                + "(b) missing 'be' in passives ('will done', 'would store'); "
                + "(c) modal + 'to' ('couldn't to hire', 'like to don't'); "
                + "(d) missing or wrong articles ('a armadillo', 'in cage'); "
                + "(e) wrong part of speech.\n")
        .append("4. P (Pronunciation): clarity, word stress, intelligibility.\n\n")
        .append("Scoring & JSON rules:\n")
        .append(
            "- score: integer 0..90 equal to round(overall_band * 10) in steps of 5 "
                + "(e.g. 50=Band 5.0, 55=Band 5.5, 60=Band 6.0, 65=Band 6.5, 70=Band 7.0, 75=Band 7.5). "
                + "Silence or incomprehensible mumbling scores at most 20.\n")
        .append("- mob_score: MUST equal exact integer ")
        .append(target)
        .append(" (Band ")
        .append(targetBand)
        .append(").\n")
        .append("- winner: \"player\" if score >= ")
        .append(target)
        .append(", else \"mob\".\n")
        .append("- coherence: overall FC cohesion score 0..100.\n")
        .append(
            "- lines: array matching the timing order above; said = candidate words for that window, "
                + "hit = true if that target word was used meaningfully, fit = 0..100 for natural grammatical integration.\n")
        .append(
            "- comment: <= 22 words in English starting with the 4 criteria: "
                + "\"FC X.X | LR X.X | GRA X.X | P X.X — <short sharp examiner remark>\". "
                + "Never include '%' or degree '°' symbols.\n")
        .append(
            "- best_line: 1 concise actionable Band 7.0 upgrade in English (<= 24 words), e.g. "
                + "\"Fix: 'I would study' -> 'I will study' | Band 7: 'To cope with pressure, I organize my day.'\".\n")
        .append(
            "- comment_alt: 1 short Russian sentence (<= 20 words) summarizing the key error or praise.\n")
        .append(
            "- mistakes: chronological array of 1..5 concrete errors in speech (grammar, lexis, pronunciation/stress). "
                + "For each item include: timestamp_sec (seconds AFTER the faulty phrase finished so playback pauses right after it), "
                + "category (one of PASSIVE_MISSING_BE, SV_AGREEMENT, ARTICLE_A_AN, TENSE_ASPECT, GERUND_INFINITIVE, WORD_CHOICE, PRONUNCIATION, WORD_STRESS, FLUENCY_PAUSE), "
                + "quote (exact phrase candidate said), fix (natural Band 7.0+ English correction), "
                + "reason_ru (concise Russian explanation <= 15 words).\n")
        .append("Return valid JSON matching the schema.");
    return sb.toString();
  }

  static String languageName(String lang) {
    return "ru".equals(lang) ? "Russian" : ("de".equals(lang) ? "German" : "English");
  }

  private static JsonObject schema() {
    return schema(false);
  }

  private static JsonObject schema(boolean ielts) {
    JsonObject props = new JsonObject();
    List<String> keys =
        ielts
            ? List.of(
                "transcript",
                "lines",
                "coherence",
                "mob_score",
                "score",
                "winner",
                "comment",
                "best_line",
                "comment_alt",
                "mistakes")
            : List.of(
                "transcript",
                "lines",
                "coherence",
                "mob_score",
                "score",
                "winner",
                "comment",
                "comment_alt");

    for (String k : keys) {
      if (k.equals("lines")) {
        props.add(k, lineSchema());
      } else if (k.equals("mistakes")) {
        props.add(k, mistakesSchema(true));
      } else if (k.equals("winner")) {
        props.add(k, winnerSchema());
      } else {
        props.add(
            k,
            type(
                !k.equals("transcript") && !k.startsWith("comment") && !k.equals("best_line")
                    ? "integer"
                    : "string"));
      }
    }

    JsonObject s = new JsonObject();
    s.addProperty("type", "object");
    s.add("properties", props);
    JsonArray req = new JsonArray();

    for (String k : keys) {
      req.add(k);
    }

    s.add("required", req);
    return s;
  }

  private static JsonObject winnerSchema() {
    JsonObject w = type("string");
    JsonArray values = new JsonArray();
    values.add("player");
    values.add("mob");
    w.add("enum", values);
    return w;
  }

  static JsonObject lineSchema() {
    JsonObject item = new JsonObject();
    item.addProperty("type", "object");
    JsonObject p = new JsonObject();
    p.add("said", type("string"));
    p.add("hit", type("boolean"));
    p.add("fit", type("integer"));
    item.add("properties", p);
    JsonArray req = new JsonArray();
    req.add("said");
    req.add("hit");
    req.add("fit");
    item.add("required", req);
    JsonObject arr = type("array");
    arr.add("items", item);
    return arr;
  }

  static JsonObject type(String t) {
    JsonObject o = new JsonObject();
    o.addProperty("type", t);
    return o;
  }

  static JsonArray safety() {
    JsonArray arr = new JsonArray();

    for (String c :
        List.of(
            "HARM_CATEGORY_HARASSMENT",
            "HARM_CATEGORY_HATE_SPEECH",
            "HARM_CATEGORY_SEXUALLY_EXPLICIT",
            "HARM_CATEGORY_DANGEROUS_CONTENT")) {
      JsonObject o = new JsonObject();
      o.addProperty("category", c);
      o.addProperty("threshold", "BLOCK_NONE");
      arr.add(o);
    }

    return arr;
  }

  static JsonObject part(String text) {
    JsonObject o = new JsonObject();
    o.addProperty("text", text);
    return o;
  }

  private static JsonArray contents(JsonObject first, JsonObject second) {
    JsonArray parts = new JsonArray();
    parts.add(first);
    if (second != null) {
      parts.add(second);
    }

    JsonObject c = new JsonObject();
    c.addProperty("role", "user");
    c.add("parts", parts);
    JsonArray arr = new JsonArray();
    arr.add(c);
    return arr;
  }

  static byte[] wav(byte[] pcm) {
    ByteArrayOutputStream out = new ByteArrayOutputStream(pcm.length + 44);
    ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
    h.put("RIFF".getBytes(StandardCharsets.US_ASCII))
        .putInt(36 + pcm.length)
        .put("WAVE".getBytes(StandardCharsets.US_ASCII))
        .put("fmt ".getBytes(StandardCharsets.US_ASCII))
        .putInt(16)
        .putShort((short) 1)
        .putShort((short) 1)
        .putInt(16000)
        .putInt(32000)
        .putShort((short) 2)
        .putShort((short) 16)
        .put("data".getBytes(StandardCharsets.US_ASCII))
        .putInt(pcm.length);
    out.writeBytes(h.array());
    out.writeBytes(pcm);
    return out.toByteArray();
  }

  static {
    System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "");
    System.setProperty("jdk.http.auth.proxying.disabledSchemes", "");
  }

  record Answer(String model, JsonObject json) {}

  private static final class HttpFail extends IllegalStateException {
    final int status;

    HttpFail(int status, String msg) {
      super(msg);
      this.status = status;
    }
  }

  public record LineVerdict(String said, boolean hit, int fit) {}

  record Pair(
      String a, String b, float[] startsA, float[] startsB, float secondsA, float secondsB) {}

  public record Verdict(
      String transcript,
      int score,
      int wordsHit,
      int mobScore,
      String comment,
      String bestLine,
      List<AiJudge.LineVerdict> lines,
      int coherence,
      String commentAlt,
      List<IeltsMistake> mistakes) {
    public Verdict(
        String transcript,
        int score,
        int wordsHit,
        int mobScore,
        String comment,
        String bestLine,
        List<AiJudge.LineVerdict> lines,
        int coherence,
        String commentAlt) {
      this(
          transcript,
          score,
          wordsHit,
          mobScore,
          comment,
          bestLine,
          lines,
          coherence,
          commentAlt,
          List.of());
    }

    public boolean playerWon() {
      return this.score >= this.mobScore;
    }

    public void write(FriendlyByteBuf buf) {
      buf.writeUtf(this.transcript);
      buf.writeVarInt(this.score);
      buf.writeVarInt(this.wordsHit);
      buf.writeVarInt(this.mobScore);
      buf.writeUtf(this.comment);
      buf.writeUtf(this.bestLine);
      buf.writeCollection(
          this.lines,
          (b, l) -> {
            b.writeUtf(l.said());
            b.writeBoolean(l.hit());
            b.writeVarInt(l.fit() + 1);
          });
      buf.writeVarInt(this.coherence + 1);
      buf.writeUtf(this.commentAlt);
      List<IeltsMistake> ms = this.mistakes == null ? List.of() : this.mistakes;
      if (ms.size() > 8) {
        ms = ms.subList(0, 8);
      }
      buf.writeCollection(ms, (b, m) -> m.write(b));
    }

    public static AiJudge.Verdict read(FriendlyByteBuf buf) {
      return new AiJudge.Verdict(
          buf.readUtf(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readVarInt(),
          buf.readUtf(),
          buf.readUtf(),
          buf.readList(
              b -> new AiJudge.LineVerdict(b.readUtf(), b.readBoolean(), b.readVarInt() - 1)),
          buf.readVarInt() - 1,
          buf.readUtf(),
          buf.readList(IeltsMistake::read));
    }
  }

  public record WritingVerdict(
      int bandScore,
      int targetScore,
      boolean passed,
      String criteriaLine,
      String fixLine,
      String ruTip,
      List<IeltsMistake> mistakes) {
    public WritingVerdict(
        int bandScore,
        int targetScore,
        boolean passed,
        String criteriaLine,
        String fixLine,
        String ruTip) {
      this(bandScore, targetScore, passed, criteriaLine, fixLine, ruTip, List.of());
    }
  }

  public static CompletableFuture<AiJudge.WritingVerdict> judgeWriting(
      String taskType,
      String promptText,
      String essayText,
      int tier,
      int targetScore,
      boolean sprintMode,
      String mode) {
    String prompt = promptWriting(taskType, promptText, essayText, tier, targetScore, sprintMode);
    boolean isTask1 =
        taskType != null && taskType.strip().toLowerCase(Locale.ROOT).startsWith("task1");
    if (JudgeConfig.groq(mode)) {
      long deadline90s = System.nanoTime() + 90_000_000_000L;
      String plainPrompt =
          prompt
              + "\n\nRespond ONLY with a single raw JSON object (no markdown fences) matching:\n"
              + writingSchema();
      return Groq.ask(Groq.textModel(), new JsonPrimitive(plainPrompt), null, deadline90s)
          .thenApply(s -> parseWriting(s, targetScore, essayText, isTask1));
    }
    JsonObject schema = writingSchema();
    return CompletableFuture.<JsonObject>supplyAsync(
            () -> {
              JsonObject body = new JsonObject();
              body.add("contents", contents(part(prompt), null));
              JsonObject gen = new JsonObject();
              gen.addProperty("responseMimeType", "application/json");
              gen.add("responseJsonSchema", schema);
              if ("fast".equals(mode)) {
                JsonObject thinking = new JsonObject();
                thinking.addProperty("thinkingBudget", 1024);
                gen.add("thinkingConfig", thinking);
              }
              body.add("generationConfig", gen);
              body.add("safetySettings", safety());
              return body;
            })
        .thenCompose(b -> send(b, mode))
        .thenApply(a -> parseWriting(text(a.json()), targetScore, essayText, isTask1));
  }

  static String promptWriting(
      String taskType,
      String promptText,
      String essayText,
      int tier,
      int targetScore,
      boolean sprintMode) {
    int words = IeltsGrader.countWords(essayText);
    String targetBand = IeltsBank.formatBand(targetScore);
    boolean isTask1 =
        taskType != null && taskType.strip().toLowerCase(Locale.ROOT).startsWith("task1");
    IeltsWritingPacing.Rule rule = IeltsWritingPacing.forExam(tier, isTask1, sprintMode);
    String practiceLabel = rule.aiPracticeLabel();
    String lengthRule = rule.aiLengthRule();
    String taCriterion = rule.aiTaskFocus();
    StringBuilder sb = new StringBuilder();
    sb.append("You are a strict official IELTS Writing Examiner.\n")
        .append("Task Type: ")
        .append(taskType)
        .append(" | Practice Mode: ")
        .append(practiceLabel)
        .append(" | Target Band: ")
        .append(targetBand)
        .append(" (tier ")
        .append(tier)
        .append("/5).\n")
        .append("Candidate Word Count: ")
        .append(words)
        .append("\n\nPrompt:\n")
        .append(promptText)
        .append("\n\nCandidate Essay:\n")
        .append(essayText)
        .append("\n\nGrade strictly on IELTS Writing criteria (0.0 to 9.0):\n")
        .append(taCriterion)
        .append(lengthRule)
        .append("2. CC (Coherence & Cohesion): paragraphing, topic sentences, clear linking.\n")
        .append(
            "3. LR (Lexical Resource): topic vocabulary, collocations, spelling ('society', 'business', 'In addition').\n")
        .append(
            "4. GRA (Grammatical Range & Accuracy): explicitly detect missing 'be' in passives ('will done', 'criminals sent'), "
                + "missing '-s' agreement, 'a/an' errors, modal + 'to' ('should to'), 'Its' vs 'It is', lowercase 'i', and repetitive 'I would'.\n\n")
        .append("Return JSON matching schema:\n")
        .append(
            "- band_score: integer 0..90 equal to round(overall_band * 10) in steps of 5 (e.g. 55, 60, 65, 70).\n")
        .append(
            "- criteria_line: <= 22 words: \"TR X.X | CC X.X | LR X.X | GRA X.X — <sharp 1-line summary>\".\n")
        .append(
            "- fix_line: 1 concrete grammar/vocab rewrite from the candidate's own sentence -> Band 7.0+ version (<= 28 words).\n")
        .append(
            "- ru_tip: 1 concise Russian coaching note (<= 20 words) naming the #1 error to fix.\n")
        .append(
            "- mistakes: up to 6 concrete errors found in Candidate Essay. Each item has: "
                + "category (PASSIVE_MISSING_BE, SV_AGREEMENT, ARTICLE_A_AN, SPELLING, TENSE_ASPECT, GERUND_INFINITIVE, WORD_CHOICE, LINKING_COHESION, TASK_ACHIEVEMENT), "
                + "quote (EXACT erroneous substring copied verbatim from Candidate Essay), "
                + "fix (corrected English replacement), reason_ru (short Russian rule <= 15 words).");
    return sb.toString();
  }

  static AiJudge.WritingVerdict parseWriting(String text, int targetScore) {
    return parseWriting(text, targetScore, "", false);
  }

  static AiJudge.WritingVerdict parseWriting(
      String text, int targetScore, String essayText, boolean isTask1) {
    int a = text.indexOf(123);
    int b = text.lastIndexOf(125);
    if (a < 0 || b <= a) {
      throw new IllegalStateException("writing verdict is not JSON");
    }
    JsonObject o = JsonParser.parseString(text.substring(a, b + 1)).getAsJsonObject();
    int rawScore = num(o, "band_score", 55, 100);
    int band = IeltsBank.roundToHalfBandScore(rawScore);
    int target = Math.max(40, Math.min(90, targetScore));
    List<IeltsMistake> parsed = parseMistakesArray(o, 6);
    if (parsed.isEmpty() && essayText != null && !essayText.isBlank()) {
      parsed = IeltsMistake.detectOfflineWritingMistakes(essayText, isTask1);
    }
    return new AiJudge.WritingVerdict(
        band,
        target,
        band >= target,
        plainComment(str(o, "criteria_line")),
        str(o, "fix_line"),
        plainComment(str(o, "ru_tip")),
        List.copyOf(parsed));
  }

  private static List<IeltsMistake> parseMistakesArray(JsonObject o, int cap) {
    List<IeltsMistake> out = new ArrayList<>();
    if (o == null || !o.has("mistakes") || !o.get("mistakes").isJsonArray()) {
      return out;
    }
    for (JsonElement el : o.getAsJsonArray("mistakes")) {
      if (!el.isJsonObject() || out.size() >= cap) {
        continue;
      }
      JsonObject m = el.getAsJsonObject();
      String cat = IeltsMistake.normalizeCategory(str(m, "category"));
      String quote = str(m, "quote");
      String fix = str(m, "fix");
      String reason = strFirst(m, "reason_ru", "reasonRu");
      float ts = flt(m, "timestamp_sec", flt(m, "timestampSec", 0.0F));
      if (!quote.isBlank() || !fix.isBlank() || !reason.isBlank()) {
        out.add(new IeltsMistake(cat, quote, fix, reason, Math.max(0.0F, ts)));
      }
    }
    return out;
  }

  private static String strFirst(JsonObject o, String k1, String k2) {
    String v = str(o, k1);
    return v.isEmpty() ? str(o, k2) : v;
  }

  private static float flt(JsonObject o, String key, float def) {
    if (o.has(key) && o.get(key).isJsonPrimitive()) {
      try {
        float v = o.get(key).getAsFloat();
        return Float.isFinite(v) ? v : def;
      } catch (Exception ignored) {
      }
    }
    return def;
  }

  private static JsonObject mistakesSchema(boolean withTimestamp) {
    JsonObject item = new JsonObject();
    item.addProperty("type", "object");
    JsonObject props = new JsonObject();
    props.add("category", type("string"));
    props.add("quote", type("string"));
    props.add("fix", type("string"));
    props.add("reason_ru", type("string"));
    JsonArray req = new JsonArray();
    if (withTimestamp) {
      props.add("timestamp_sec", type("number"));
      req.add("timestamp_sec");
    }
    req.add("category");
    req.add("quote");
    req.add("fix");
    req.add("reason_ru");
    item.add("properties", props);
    item.add("required", req);
    JsonObject arr = type("array");
    arr.add("items", item);
    return arr;
  }

  private static JsonObject writingSchema() {
    JsonObject props = new JsonObject();
    props.add("band_score", type("integer"));
    props.add("criteria_line", type("string"));
    props.add("fix_line", type("string"));
    props.add("ru_tip", type("string"));
    props.add("mistakes", mistakesSchema(false));
    JsonObject s = new JsonObject();
    s.addProperty("type", "object");
    s.add("properties", props);
    JsonArray req = new JsonArray();
    req.add("band_score");
    req.add("criteria_line");
    req.add("fix_line");
    req.add("ru_tip");
    req.add("mistakes");
    s.add("required", req);
    return s;
  }
}
