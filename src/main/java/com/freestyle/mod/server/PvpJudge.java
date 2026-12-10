package com.freestyle.mod.server;

import com.freestyle.mod.Config;
import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.BattlePlan;
import com.freestyle.mod.battle.PvpResult;
import com.freestyle.mod.battle.Round;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import net.minecraft.util.RandomSource;

final class PvpJudge {
  private static final int SILENCE = 5;

  private PvpJudge() {}

  static CompletableFuture<PvpResult> judge(
      BattlePlan plan, PvpJudge.Take a, PvpJudge.Take b, RandomSource random, String mode) {
    if (a.silent && b.silent) {
      FreestyleMod.LOGGER.info("AI judge skipped: both silent");
      AiJudge.Verdict s = AiJudge.silence(plan.lang(), 0, random);
      return CompletableFuture.completedFuture(
          guard(
              new PvpResult(
                  silentSide(a),
                  silentSide(b),
                  false,
                  s.comment(),
                  "",
                  s.commentAlt(),
                  plan.lang()),
              a,
              b));
    } else {
      Supplier<AiJudge.Verdict> fake = AiJudge.stub;
      if (fake != null) {
        FreestyleMod.LOGGER.info("AI judge stub verdict pvp");
        return CompletableFuture.supplyAsync(
            () -> {
              AiJudge.Verdict v = fake.get();
              List<PvpResult.Line> lines = new ArrayList<>();

              for (AiJudge.LineVerdict l : v.lines()) {
                lines.add(new PvpResult.Line(l.said(), l.hit(), l.fit()));
              }

              PvpResult.Side me =
                  new PvpResult.Side(v.transcript(), v.score(), v.coherence(), lines);
              PvpResult.Side rival = new PvpResult.Side("", v.mobScore(), -1, List.of());
              boolean iAmA = plan.playerFirst();
              boolean meWon = v.score() > v.mobScore();
              PvpResult r =
                  new PvpResult(
                      iAmA ? me : rival,
                      iAmA ? rival : me,
                      iAmA == meWon,
                      v.comment(),
                      v.bestLine(),
                      v.commentAlt(),
                      plan.lang());
              return guard(r, a, b);
            },
            CompletableFuture.delayedExecutor(1500L, TimeUnit.MILLISECONDS));
      } else if (JudgeConfig.groq(mode)) {
        boolean ru = plan.lang().equals("ru");
        FreestyleMod.LOGGER.info(
            "AI judge request pvp mode={} provider={} whisper={} model={} audio={}+{} bytes",
            new Object[] {
              mode, Groq.provider(), Groq.whisper(), Groq.model(), a.wav.length, b.wav.length
            });
        return Groq.judge(
                prompt(plan, a, b, ru),
                plan.lang(),
                List.of(
                    new Groq.Take("A (" + a.alias + ")", a.wav, Groq.hint(a.round), a.silent),
                    new Groq.Take("B (" + b.alias + ")", b.wav, Groq.hint(b.round), b.silent)),
                schema(),
                mode)
            .thenApply(
                s ->
                    guard(parse(s, a.round.lines.size(), b.round.lines.size(), plan.lang()), a, b));
      } else {
        return CompletableFuture.<JsonObject>supplyAsync(
                () -> {
                  boolean rux = plan.lang().equals("ru");
                  JsonArray parts = new JsonArray();
                  parts.add(AiJudge.part(prompt(plan, a, b, rux)));
                  parts.add(
                      AiJudge.part(
                          rux ? "Запись A (" + a.alias + "):" : "Recording A (" + a.alias + "):"));
                  parts.add(audio(a.wav));
                  parts.add(
                      AiJudge.part(
                          rux ? "Запись B (" + b.alias + "):" : "Recording B (" + b.alias + "):"));
                  parts.add(audio(b.wav));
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
                  body.add("safetySettings", AiJudge.safety());
                  FreestyleMod.LOGGER.info(
                      "AI judge request pvp mode={} model={} audio={}+{} bytes",
                      new Object[] {mode, JudgeConfig.model(mode), a.wav.length, b.wav.length});
                  return body;
                })
            .thenCompose(body -> AiJudge.send(body, mode))
            .thenApply(
                ans ->
                    guard(
                        parse(
                            AiJudge.text(ans.json()),
                            a.round.lines.size(),
                            b.round.lines.size(),
                            plan.lang()),
                        a,
                        b));
      }
    }
  }

  private static JsonObject audio(byte[] wav) {
    JsonObject inline = new JsonObject();
    inline.addProperty("mimeType", "audio/wav");
    inline.addProperty("data", Base64.getEncoder().encodeToString(wav));
    JsonObject o = new JsonObject();
    o.add("inlineData", inline);
    return o;
  }

  private static PvpResult.Side silentSide(PvpJudge.Take t) {
    List<PvpResult.Line> lines = new ArrayList<>();

    for (int i = 0; i < t.round.lines.size(); i++) {
      lines.add(new PvpResult.Line("", false, 0));
    }

    return new PvpResult.Side("", 5, 0, lines);
  }

  private static PvpResult guard(PvpResult r, PvpJudge.Take a, PvpJudge.Take b) {
    PvpResult.Side sa = a.silent ? silentSide(a) : r.a();
    PvpResult.Side sb = b.silent ? silentSide(b) : r.b();
    boolean aWon = a.silent != b.silent ? b.silent : r.aWon();
    if (a.silent && b.silent) {
      aWon = false;
    }

    int x = sa.score();
    int y = sb.score();
    if (aWon && x <= y || !aWon && y <= x) {
      if (!a.silent && !b.silent) {
        int mid = (x + y) / 2;
        int hi = Math.max(2, Math.min(100, mid + 1));
        x = aWon ? hi : hi - 2;
        y = aWon ? hi - 2 : hi;
      } else if (aWon) {
        x = Math.max(x, y + 2);
      } else {
        y = Math.max(y, x + 2);
      }
    }

    return new PvpResult(
        new PvpResult.Side(sa.transcript(), Math.min(100, x), sa.coherence(), sa.lines()),
        new PvpResult.Side(sb.transcript(), Math.min(100, y), sb.coherence(), sb.lines()),
        aWon,
        r.comment(),
        r.bestLine(),
        r.commentAlt(),
        r.lang());
  }

  private static PvpResult parse(String text, int linesA, int linesB, String lang) {
    int i = text.indexOf(123);
    int j = text.lastIndexOf(125);
    if (i >= 0 && j > i) {
      JsonObject o = JsonParser.parseString(text.substring(i, j + 1)).getAsJsonObject();
      PvpResult.Side a = side(o, "a", linesA);
      PvpResult.Side b = side(o, "b", linesB);
      String w = AiJudge.str(o, "winner").toLowerCase(Locale.ROOT);
      boolean aWon = w.equals("a") || !w.equals("b") && a.score() > b.score();
      return new PvpResult(
          a,
          b,
          aWon,
          AiJudge.plainComment(AiJudge.str(o, "comment")),
          AiJudge.str(o, "best_line"),
          AiJudge.plainComment(AiJudge.str(o, "comment_alt")),
          lang);
    } else {
      throw new IllegalStateException("answer is not JSON");
    }
  }

  private static PvpResult.Side side(JsonObject root, String key, int max) {
    JsonObject o =
        root.has(key) && root.get(key).isJsonObject()
            ? root.getAsJsonObject(key)
            : new JsonObject();
    List<PvpResult.Line> lines = new ArrayList<>();
    if (o.has("lines") && o.get("lines").isJsonArray()) {
      for (JsonElement el : o.getAsJsonArray("lines")) {
        if (el.isJsonObject() && lines.size() < max) {
          JsonObject l = el.getAsJsonObject();
          boolean hit =
              l.has("hit") && l.get("hit").isJsonPrimitive() && l.get("hit").getAsBoolean();
          lines.add(
              new PvpResult.Line(AiJudge.str(l, "said"), hit, AiJudge.num(l, "fit", -1, 100)));
        }
      }
    }

    return new PvpResult.Side(
        AiJudge.str(o, "transcript"),
        AiJudge.num(o, "score", 50, 100),
        AiJudge.num(o, "coherence", -1, 100),
        lines);
  }

  private static String prompt(BattlePlan plan, PvpJudge.Take a, PvpJudge.Take b, boolean ru) {
    boolean mat = (Boolean) Config.MAT.get();
    int bpl = a.round.beat.beatsPerLine();
    StringBuilder sb = new StringBuilder();
    if (ru) {
      sb.append(
              "Ты — ведущий и судья рэп-баттла двух игроков в комедийном ролике по Minecraft. Судишь по разъёбу: ")
          .append("кто кого жёстче разнёс. Ты дерзкий, острый на язык, ")
          .append(mat ? "материшься смачно и к месту" : "без мата, но злой")
          .append(
              ", стебёшь, когда есть за что, и так же громко признаёшь, когда разнесли по-настоящему.\n")
          .append("Рэпер A — ")
          .append(a.alias)
          .append(", рэпер B — ")
          .append(b.alias)
          .append(". A вызвал B на баттл и читал первым ")
          .append(a.round.lines.size())
          .append(" строк, потом B отвечал ")
          .append(b.round.lines.size())
          .append(" строк.\n")
          .append(
              "Правило: на экране каждому подсвечивались его слова-цели (суфлёр), по одному на строку, у A и B слова разные. ")
          .append(
              "Строку рэпер сочиняет сам и вставляет в неё своё слово-цель, обычно в конец (строка — примерно такт из ")
          .append(bpl)
          .append(
              " долей). Записи идут отдельно: сначала A, потом B. Разметка — только подсказка, где искать строку ")
          .append("и её слово; паузы, переносы и сдвиги на долю — нормально, за них не штрафуй.\n");
      sb.append("\nРазметка записи A:\n");
      AiJudge.markup(sb, plan, a.round, a.starts, a.seconds(), true);
      sb.append("\nРазметка записи B:\n");
      AiJudge.markup(sb, plan, b.round, b.starts, b.seconds(), true);
      if (a.silent) {
        sb.append("\nВ записи A голоса почти нет — A молчал.\n");
      }

      if (b.silent) {
        sb.append("\nВ записи B голоса почти нет — B молчал.\n");
      }

      sb.append("\nКак судить каждого — критерии по убыванию веса:\n")
          .append(
              "1. Строка ведёт к своему слову — главное, примерно треть оценки. Каждая строка по смыслу подводит к своему ")
          .append(
              "слову-цели, и слово — естественное завершение мысли, а не прилеплено в конце к постороннему тексту. ")
          .append(
              "Строки суди вместе, как куплет: строка может подхватывать предыдущую — её слово, образ или мысль, это плюс. ")
          .append(
              "Бессвязный бред — низкая оценка, даже если все слова суфлёра сказаны и всё ровно в бит. ")
          .append("Бормотание, чушь без смысла и тишина — score не выше 15.\n")
          .append(
              "2. Рифмы — около четверти: логичны по смыслу; многосложные и внутренние рифмы в плюс.\n")
          .append(
              "3. Слова суфлёра — около пятой части: прозвучало ли слово-цель в своей строке. Точно в долю не обязательно.\n")
          .append(
              "4. Панчи и юмор по сопернику: кто кого жёстче унизил. Ответ B на куплет A — плюс B, если он смешно ")
          .append("перевернул выпады A; первый удар A — тоже засчитывается.\n")
          .append("5. Звучание, подача, флоу и уверенность — меньше всего.\n")
          .append(
              "Фристайл — про стиль, стёб и унижение соперника, а не про точность фактов. Звать соперника можно как угодно ")
          .append(
              "(клички, «братан», любое имя — это обращение к нему и стёб); отсылки к погоде, миру вокруг и самой игре — в тему ")
          .append("(в этой игре «холод» — похвала). Не придирайся к логике мелочей.\n")
          .append(
              "Мат — нормальная часть баттла: никогда не снижай за него оценку и не делай замечаний про мат. Жёсткие ")
          .append("оскорбления соперника в рамках баттла — тоже норма.\n")
          .append(
              "Калибровка (слова-цели пузо, муза, медуза, обуза): «Я иду домой, там пузо / телефон зелёный, муза / сок в ")
          .append(
              "стакане, медуза / кот на крыше, обуза» — слова сказаны, смысла нет: 20–35. «Ты квохчешь, братан, отрастил ")
          .append(
              "пузо / твой куплет — мычанье без музы / на сцене дрожишь, как желе-медуза / для всей тусовки ты, братан, обуза» — ")
          .append("связно, бьёт по сопернику: 80–95.\n")
          .append(
              "score — насколько холодный фристайл рэпера, от 0 до 100, у A и B одна шкала: 0 — позор, 50 — средне, ")
          .append(
              "100 — уничтожающе. winner — \"a\" или \"b\", ничьей нет; у победителя score выше. Числа, winner и comment ")
          .append("не должны спорить.\n")
          .append(
              "Верни JSON: a и b — по рэперу: transcript — что он сказал дословно, строки через « / »; lines — массив по ")
          .append(
              "строкам его разметки, той же длины: said — что сказал в строке (пусто, если молчал), hit — прозвучало ли ")
          .append(
              "слово-цель строки, fit — насколько строка холодная в куплете 0..100; coherence — связь его строк 0..100; score. ")
          .append(
              "Потом winner и comment — добивающий панчлайн по итогам баттла, не длиннее 20 слов, называй победителя и ")
          .append("проигравшего по псевдонимам, ")
          .append(mat ? "с матом, где он в тему, " : "без мата, ")
          .append(
              "без оскорблений по национальности, ориентации и прочего такого. В comment не пиши чисел, процентов, градусов ")
          .append("и слов «COLD», «холодно», «жара», «градус» — цифры показывает игра.\n")
          .append(
              "comment_alt — тот же добивающий панчлайн по-английски, для англоязычного зрителя: не дословный перевод, а такой же смешной и дерзкий панч на живом английском, с тем же смыслом и тем же решением, мат — так же, как в comment, те же запреты на числа и градусы.");
    } else {
      sb.append(
              "You are the host and judge of a rap battle between two players in a comedy Minecraft video. You judge by ")
          .append("who got wrecked harder. You are cocky and sharp-tongued, ")
          .append(mat ? "you swear juicily and on point" : "no swearing, but vicious")
          .append(
              ", you mock when there is something to mock and hype just as loud when someone truly got destroyed.\n")
          .append("Rapper A is ")
          .append(a.alias)
          .append(", rapper B is ")
          .append(b.alias)
          .append(". A challenged B and rapped first, ")
          .append(a.round.lines.size())
          .append(" lines, then B answered with ")
          .append(b.round.lines.size())
          .append(" lines.\n")
          .append(
              "Rule: the screen showed each rapper his own target words (a prompter), one per line; A and B had different ")
          .append(
              "words. The rapper makes up each line and puts its target word in it, usually at the end (a line is about one ")
          .append("bar of ")
          .append(bpl)
          .append(
              " beats). The recordings come separately: A first, then B. The timing is only a hint ")
          .append(
              "where to look for each line and its word; pauses, breaks and being a beat off are fine.\n");
      sb.append("\nTiming of recording A:\n");
      AiJudge.markup(sb, plan, a.round, a.starts, a.seconds(), false);
      sb.append("\nTiming of recording B:\n");
      AiJudge.markup(sb, plan, b.round, b.starts, b.seconds(), false);
      if (a.silent) {
        sb.append("\nRecording A has almost no voice — A said nothing.\n");
      }

      if (b.silent) {
        sb.append("\nRecording B has almost no voice — B said nothing.\n");
      }

      sb.append("\nHow to judge each rapper — criteria from heaviest to lightest:\n")
          .append(
              "1. Each line leads to its word — about a third of the score: the line builds up to its target word by meaning, ")
          .append(
              "the word is the natural end of the thought, not glued onto unrelated words. Judge the lines together as a verse: ")
          .append(
              "a line picking up the previous one is a plus. Incoherent nonsense scores low even if every prompter word was ")
          .append("said on the beat. Mumbling, gibberish and silence: score at most 15.\n")
          .append(
              "2. Rhymes — about a quarter: they make sense; multisyllabic and internal rhymes are a plus.\n")
          .append(
              "3. Prompter words — about a fifth: did the target word sound in its own line. Exactly on the beat is not required.\n")
          .append(
              "4. Punchlines and humor at the opponent: who humiliated whom harder. B flipping A's disses is a plus for B; ")
          .append("A's first strike counts too.\n")
          .append("5. Sound, delivery, flow and confidence — the least.\n")
          .append(
              "Freestyle is about style, mockery and humiliating the opponent, not about facts. Any nickname for the opponent ")
          .append(
              "is fine; references to the weather, the world and the game itself are on topic (in this game \"cold\" is praise). ")
          .append(
              "Swearing is normal: never lower the score for it and never comment on it. Brutal insults within the battle are fine.\n")
          .append(
              "Calibration (target words wings, things, kings, rings): \"I'm walking home, wings / my phone is green, things / ")
          .append(
              "juice in a glass, kings / a cat on the roof, rings\" — words said, no meaning: 20–35. \"Bro, you cluck but you ")
          .append(
              "can't use your wings / your verse is just squawking and feathers and things / on this stage you're a nugget, I'm ")
          .append(
              "the king of kings / you'll be fried in a bucket with onion rings\" — coherent, hits the opponent: 80–95.\n")
          .append(
              "score — how cold the rapper's freestyle is, 0 to 100, one scale for A and B: 0 shameful, 50 average, ")
          .append(
              "100 devastating. winner — \"a\" or \"b\", no draws; the winner has the higher score. Numbers, winner and comment ")
          .append("must not contradict each other.\n")
          .append(
              "Return JSON: a and b, one per rapper: transcript — what he said word for word, lines separated by \" / \"; ")
          .append(
              "lines — an array over the lines of his timing, same length: said — what he said in the line (empty if silent), ")
          .append(
              "hit — did the line's target word sound, fit — how cold the line is within the verse 0..100; coherence — how ")
          .append(
              "his lines link 0..100; score. Then winner and comment — your savage closing punchline in English, at most 20 ")
          .append("words, name the winner and the loser by their aliases, ")
          .append(mat ? "swearing welcome, " : "no swearing, ")
          .append(
              "no insults about nationality, orientation and the like. In comment do not write numbers, percentages, degrees ")
          .append(
              "or the words \"COLD\", \"cold\", \"heat\", \"degree\" — the game shows the numbers.\n")
          .append(
              "comment_alt — the same closing punchline in Russian, for a Russian-speaking viewer: not a word-for-word translation, but an equally funny and cocky punch in natural Russian slang with the same meaning and the same verdict, swearing exactly as in comment, the same bans on numbers and degrees.");
    }

    String language = AiJudge.languageName(plan.lang());
    String altLanguage = AiJudge.languageName(plan.alt().lang());
    sb.append("\n\nThe battle language is ")
        .append(language)
        .append(". Write transcript, said and comment in ")
        .append(language)
        .append("; comment_alt in ")
        .append(altLanguage)
        .append('.');
    return sb.toString();
  }

  private static JsonObject schema() {
    JsonObject props = new JsonObject();
    props.add("a", sideSchema());
    props.add("b", sideSchema());
    JsonObject w = AiJudge.type("string");
    JsonArray values = new JsonArray();
    values.add("a");
    values.add("b");
    w.add("enum", values);
    props.add("winner", w);
    props.add("comment", AiJudge.type("string"));
    props.add("comment_alt", AiJudge.type("string"));
    JsonObject s = new JsonObject();
    s.addProperty("type", "object");
    s.add("properties", props);
    JsonArray req = new JsonArray();

    for (String k : List.of("a", "b", "winner", "comment", "comment_alt")) {
      req.add(k);
    }

    s.add("required", req);
    return s;
  }

  private static JsonObject sideSchema() {
    JsonObject props = new JsonObject();
    props.add("transcript", AiJudge.type("string"));
    props.add("lines", AiJudge.lineSchema());
    props.add("coherence", AiJudge.type("integer"));
    props.add("score", AiJudge.type("integer"));
    JsonObject s = new JsonObject();
    s.addProperty("type", "object");
    s.add("properties", props);
    JsonArray req = new JsonArray();

    for (String k : List.of("transcript", "lines", "coherence", "score")) {
      req.add(k);
    }

    s.add("required", req);
    return s;
  }

  record Take(String alias, Round round, byte[] wav, float[] starts, boolean silent) {
    float seconds() {
      return (this.wav.length - 44) / 32000.0F;
    }
  }
}
