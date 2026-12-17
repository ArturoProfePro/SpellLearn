package com.spelllearn.mod.voice;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.jna.Platform;
import com.sun.jna.Pointer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Voice {
  private static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn-Voice");
  public static final float RATE = 16000.0F;
  private static final Map<String, String> MODELS =
      Map.of(
          "ru", "vosk-model-small-ru-0.22",
          "en", "vosk-model-small-en-us-0.15",
          "de", "vosk-model-small-de-0.15");
  private static final Map<String, Pointer> READY = new ConcurrentHashMap<>();
  private static final Map<String, String> ERRORS = new ConcurrentHashMap<>();
  private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();

  private Voice() {}

  public static boolean ready(String lang) {
    return READY.containsKey(lang);
  }

  public static String error(String lang) {
    return ERRORS.get(lang);
  }

  public static boolean loading(String lang) {
    return LOADING.contains(lang);
  }

  public static synchronized void loadAsync(Path gameDir, String lang) {
    String name = MODELS.getOrDefault(lang, MODELS.get("en"));
    if (!READY.containsKey(lang) && !LOADING.contains(lang)) {
      LOADING.add(lang);
      ERRORS.remove(lang);
      Thread t =
          new Thread(
              () -> {
                try {
                  Path base = gameDir.toAbsolutePath().normalize().resolve("spelllearn-voice");
                  VoskBundle.loadNatives(base);
                  Path dir = VoskBundle.extractModel(base, name);
                  Pointer m = LibVosk.vosk_model_new(encodePath(dir.toAbsolutePath().toString()));
                  if (m == null) {
                    throw new IllegalStateException("speech model failed to load: " + dir);
                  }

                  READY.put(lang, m);
                  LOGGER.info("Speech model ready lang={} model={}", lang, name);
                } catch (Throwable e) {
                  ERRORS.put(lang, e.getMessage() == null ? e.toString() : e.getMessage());
                  LOGGER.error("Speech init failed lang={}", lang, e);
                } finally {
                  LOADING.remove(lang);
                }
              },
              "SpellLearn-VoiceInit-" + lang);
      t.setDaemon(true);
      t.start();
    }
  }

  private static byte[] encodePath(String path) {
    Charset cs = StandardCharsets.UTF_8;
    if (Platform.isWindows()) {
      try {
        String jnu = System.getProperty("sun.jnu.encoding");
        if (jnu != null) {
          cs = Charset.forName(jnu);
        }
      } catch (Exception var4) {
      }
    }

    byte[] raw = path.getBytes(cs);
    byte[] out = new byte[raw.length + 1];
    System.arraycopy(raw, 0, out, 0, raw.length);
    return out;
  }

  /**
   * Vosk model vocabularies are lowercase; grammar tokens with capital letters (for example German
   * nouns such as "Apfel") are silently ignored by the native recognizer. Normalize and dedupe them
   * before passing the grammar.
   */
  public static List<String> normalizeGrammar(Collection<String> words) {
    if (words == null || words.isEmpty()) {
      return List.of();
    }
    Set<String> out = new LinkedHashSet<>();
    for (String word : words) {
      if (word == null) {
        continue;
      }
      String normalized = word.strip().toLowerCase(Locale.ROOT);
      if (!normalized.isBlank()) {
        out.add(normalized);
      }
    }
    return List.copyOf(out);
  }

  /** Average recognition confidence for a candidate answer (0 if nothing was heard). */
  public static float averageConfidence(List<Word> words) {
    if (words == null || words.isEmpty()) {
      return 0.0F;
    }
    float sum = 0.0F;
    int count = 0;
    for (Word word : words) {
      if (word == null || word.text() == null || word.text().isBlank()) {
        continue;
      }
      sum += Math.max(0.0F, Math.min(1.0F, word.conf()));
      count++;
    }
    return count == 0 ? 0.0F : sum / count;
  }

  /** Joins all recognized tokens (including multi-word phrases) back into one answer string. */
  public static String joinWords(List<Word> words) {
    if (words == null || words.isEmpty()) {
      return "";
    }
    List<String> finals = new ArrayList<>();
    List<String> all = new ArrayList<>();
    for (Word word : words) {
      if (word == null || word.text() == null) {
        continue;
      }
      String text = word.text().strip();
      if (text.isEmpty()) {
        continue;
      }
      all.add(text);
      if (!word.partial()) {
        finals.add(text);
      }
    }
    List<String> chosen = finals.isEmpty() ? all : finals;
    return String.join(" ", chosen).strip();
  }

  public static final class Recognizer implements AutoCloseable {
    private final Pointer rec;

    /** Unconstrained recognizer for free spoken answers (not limited to a phrase grammar). */
    public Recognizer(String lang) {
      Pointer model = Voice.READY.get(lang);
      if (model == null) {
        throw new IllegalStateException("speech model is not ready: " + lang);
      }
      this.rec = LibVosk.vosk_recognizer_new(model, 16000.0F);
      if (this.rec == null) {
        throw new IllegalStateException("recognizer was not created");
      }
      LibVosk.vosk_recognizer_set_words(this.rec, 1);
      LibVosk.vosk_recognizer_set_partial_words(this.rec, 1);
    }

    public Recognizer(String lang, Collection<String> words) {
      Pointer model = Voice.READY.get(lang);
      if (model == null) {
        throw new IllegalStateException("speech model is not ready: " + lang);
      }

      JsonArray grammar = new JsonArray();

      for (String w : normalizeGrammar(words)) {
        grammar.add(w);
      }

      grammar.add("[unk]");
      this.rec = LibVosk.vosk_recognizer_new_grm(model, 16000.0F, LibVosk.cstr(grammar.toString()));
      if (this.rec == null) {
        throw new IllegalStateException("recognizer was not created");
      }

      LibVosk.vosk_recognizer_set_words(this.rec, 1);
      LibVosk.vosk_recognizer_set_partial_words(this.rec, 1);
    }

    public List<Voice.Word> feed(byte[] data, int len) {
      return LibVosk.vosk_recognizer_accept_waveform(this.rec, data, len) != 0
          ? parse(LibVosk.utf8(LibVosk.vosk_recognizer_result(this.rec)), "result", false)
          : parse(
              LibVosk.utf8(LibVosk.vosk_recognizer_partial_result(this.rec)),
              "partial_result",
              true);
    }

    public List<Voice.Word> flush() {
      return parse(LibVosk.utf8(LibVosk.vosk_recognizer_final_result(this.rec)), "result", false);
    }

    @Override
    public void close() {
      LibVosk.vosk_recognizer_free(this.rec);
    }

    private static List<Voice.Word> parse(String json, String key, boolean partial) {
      List<Voice.Word> out = new ArrayList<>();

      try {
        JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
        if (!obj.has(key) || !obj.get(key).isJsonArray()) {
          return out;
        }

        for (JsonElement e : obj.getAsJsonArray(key)) {
          JsonObject w = e.getAsJsonObject();
          String text = w.get("word").getAsString();
          if (!text.equals("[unk]")) {
            out.add(
                new Voice.Word(
                    text,
                    w.get("start").getAsDouble(),
                    w.get("end").getAsDouble(),
                    w.has("conf") ? w.get("conf").getAsFloat() : 1.0F,
                    partial));
          }
        }
      } catch (Exception var9) {
      }

      return out;
    }
  }

  public record Word(String text, double start, double end, float conf, boolean partial) {}
}
