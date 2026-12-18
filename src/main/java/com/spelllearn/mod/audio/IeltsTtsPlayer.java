package com.spelllearn.mod.audio;

import com.mojang.text2speech.Narrator;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsMistake;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

public final class IeltsTtsPlayer {
  private static final int PIPER_RATE = 22050;
  private static final int GOOGLE_RATE = 24000;
  private static final int GOOGLE_CHUNK_LIMIT = 180;
  private static final String GOOGLE_USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
          + "(KHTML, like Gecko) Chrome/124.0 Safari/537.36";
  private static final Object SYNTH_LOCK = new Object();
  private static final Map<String, byte[]> GLOBAL_CACHE = new ConcurrentHashMap<>();
  private static final HttpClient GOOGLE_HTTP =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(5L))
          .followRedirects(HttpClient.Redirect.NORMAL)
          .version(HttpClient.Version.HTTP_1_1)
          .build();

  private volatile boolean stopped;
  private volatile boolean preparing;
  private volatile Process activeProc;
  private volatile SourceDataLine activeLine;
  private volatile Thread activeThread;

  public IeltsTtsPlayer() {}

  public static String buildMistakeRuSpeech(IeltsMistake m) {
    if (m == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    sb.append("Ошибка: ").append(IeltsMistake.labelRu(m.category())).append(". ");
    if (!m.reasonRu().isBlank()) {
      sb.append(m.reasonRu()).append(". ");
    }
    if (!m.fix().isBlank()) {
      sb.append("Правильно сказать:");
    }
    return sb.toString().strip();
  }

  public static Path resolvePiperBin() {
    String home = System.getProperty("user.home", "");
    Path local = home.isBlank() ? null : Path.of(home, ".local", "bin", "piper");
    if (local != null && Files.isExecutable(local)) {
      return local;
    }
    Path usrLocal = Path.of("/usr/local/bin/piper");
    if (Files.isExecutable(usrLocal)) {
      return usrLocal;
    }
    Path usrBin = Path.of("/usr/bin/piper");
    if (Files.isExecutable(usrBin)) {
      return usrBin;
    }
    return null;
  }

  public static Path resolveVoiceModel(String fileName) {
    String home = System.getProperty("user.home", "");
    if (!home.isBlank()) {
      Path p = Path.of(home, ".local", "share", "piper-voices", fileName);
      if (Files.isRegularFile(p)) {
        return p;
      }
    }
    return null;
  }

  /** Finds an executable on PATH (and in common Unix bin dirs as a fallback). */
  static Path findOnPath(String tool) {
    String path = System.getenv("PATH");
    List<String> dirs = new ArrayList<>();
    if (path != null && !path.isBlank()) {
      for (String dir : path.split(File.pathSeparator)) {
        if (!dir.isBlank()) {
          dirs.add(dir);
        }
      }
    }
    dirs.add("/usr/bin");
    dirs.add("/usr/local/bin");
    String home = System.getProperty("user.home", "");
    if (!home.isBlank()) {
      dirs.add(Path.of(home, ".local", "bin").toString());
    }
    boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    List<String> names = windows ? List.of(tool + ".exe", tool) : List.of(tool);
    for (String dir : dirs) {
      for (String name : names) {
        try {
          Path candidate = Path.of(dir, name);
          if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
            return candidate;
          }
        } catch (Exception ignored) {
        }
      }
    }
    return null;
  }

  private enum DecoderKind {
    FFMPEG,
    MPG123
  }

  private record Mp3Decoder(DecoderKind kind, Path binary) {}

  static boolean googleDecoderAvailable() {
    return resolveMp3Decoder() != null;
  }

  private static Mp3Decoder resolveMp3Decoder() {
    Path ffmpeg = findOnPath("ffmpeg");
    if (ffmpeg != null) {
      return new Mp3Decoder(DecoderKind.FFMPEG, ffmpeg);
    }
    Path mpg123 = findOnPath("mpg123");
    if (mpg123 != null) {
      return new Mp3Decoder(DecoderKind.MPG123, mpg123);
    }
    return null;
  }

  public boolean hasLocalTts() {
    return googleDecoderAvailable()
        || resolvePiperBin() != null
        || Files.isExecutable(Path.of("/usr/bin/flite"))
        || isNarratorAvailable();
  }

  private static boolean isNarratorAvailable() {
    try {
      return Narrator.getNarrator().active();
    } catch (Throwable ignored) {
      return false;
    }
  }

  public boolean isPreparing() {
    return this.preparing && !this.stopped;
  }

  /** Pre-synthesizes upcoming IELTS Speaking rounds in the background so Turn 2+ starts in 0ms. */
  public void prefetchEnglishAsync(List<String> texts) {
    if (texts == null || texts.isEmpty() || !googleDecoderAvailable()) {
      return;
    }
    Thread t =
        new Thread(
            () -> {
              for (String raw : texts) {
                if (raw == null || raw.isBlank()) {
                  continue;
                }
                String clean = cleanText(raw);
                if (!clean.isBlank()) {
                  this.synthesizeGoogleRaw("en", "co.uk", clean, true);
                }
              }
            },
            "IELTS-GoogleTTS-Prefetch");
    t.setDaemon(true);
    t.start();
  }

  public synchronized void speakEnglishAsync(String text) {
    this.stop();
    if (text == null || text.isBlank()) {
      return;
    }
    this.stopped = false;
    this.preparing = true;
    String clean = cleanText(text);
    Thread t =
        new Thread(
            () -> {
              try {
                if (!this.stopped) {
                  this.speakText(clean, "en_GB-alan-medium.onnx", "en", "co.uk", true);
                }
              } finally {
                this.preparing = false;
              }
            },
            "IELTS-Examiner-TTS");
    t.setDaemon(true);
    this.activeThread = t;
    t.start();
  }

  public synchronized void speakCorrectionAsync(IeltsMistake mistake, Runnable onDone) {
    this.stop();
    if (mistake == null) {
      if (onDone != null) {
        onDone.run();
      }
      return;
    }
    this.stopped = false;
    Thread t =
        new Thread(
            () -> {
              try {
                String ruText = buildMistakeRuSpeech(mistake);
                if (!ruText.isBlank() && !this.stopped) {
                  this.speakText(ruText, "ru_RU-irina-medium.onnx", "ru", "ru", false);
                }
                if (!this.stopped && !mistake.fix().isBlank()) {
                  try {
                    Thread.sleep(180L);
                  } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                  }
                  if (!this.stopped) {
                    this.speakText(mistake.fix(), "en_GB-alan-medium.onnx", "en", "co.uk", true);
                  }
                }
              } finally {
                if (!this.stopped && onDone != null) {
                  onDone.run();
                }
              }
            },
            "IELTS-TTS");
    t.setDaemon(true);
    this.activeThread = t;
    t.start();
  }

  public synchronized void stop() {
    this.stopped = true;
    this.preparing = false;
    Process p = this.activeProc;
    this.activeProc = null;
    if (p != null) {
      p.destroyForcibly();
    }
    try {
      Narrator n = Narrator.getNarrator();
      if (n.active()) {
        n.clear();
      }
    } catch (Throwable ignored) {
    }
    SourceDataLine line = this.activeLine;
    this.activeLine = null;
    if (line != null) {
      try {
        line.stop();
        line.close();
      } catch (Exception ignored) {
      }
    }
    Thread t = this.activeThread;
    this.activeThread = null;
    if (t != null && t != Thread.currentThread()) {
      t.interrupt();
    }
  }

  private void speakText(
      String text,
      String voiceFile,
      String googleLang,
      String googleTld,
      boolean allowFliteFallback) {
    if (text == null || text.isBlank() || this.stopped) {
      this.preparing = false;
      return;
    }
    // Preferred: Google's natural translate_tts voices (en-GB / ru), cached per sentence.
    if (googleDecoderAvailable()) {
      byte[] pcm = this.synthesizeGoogleRaw(googleLang, googleTld, text, false);
      if (pcm.length > 0 && !this.stopped) {
        this.preparing = false;
        this.playRawPcm(pcm, GOOGLE_RATE);
        return;
      }
    }
    Path piper = resolvePiperBin();
    Path model = resolveVoiceModel(voiceFile);
    if (piper != null && model != null) {
      byte[] pcm = this.synthesizePiperRaw(piper, model, text);
      if (pcm.length > 0 && !this.stopped) {
        this.preparing = false;
        this.playRawPcm(pcm, PIPER_RATE);
        return;
      }
    }
    this.preparing = false;
    if (allowFliteFallback && Files.isExecutable(Path.of("/usr/bin/flite")) && !this.stopped) {
      this.speakFlite(text);
      return;
    }
    if (!this.stopped) {
      speakSystemNarrator(text);
    }
  }

  private static void speakSystemNarrator(String text) {
    try {
      Narrator n = Narrator.getNarrator();
      if (n.active()) {
        n.say(text, true);
      }
    } catch (Throwable ignored) {
    }
  }

  private byte[] synthesizeGoogleRaw(String lang, String tld, String text, boolean isPrefetch) {
    String clean = cleanText(text);
    if (clean.isBlank()) {
      return new byte[0];
    }
    String key = "google:" + lang + ":" + tld + ":" + clean;
    byte[] cached = GLOBAL_CACHE.get(key);
    if (cached != null) {
      return cached;
    }
    synchronized (SYNTH_LOCK) {
      if (!isPrefetch && this.stopped) {
        return new byte[0];
      }
      byte[] recheck = GLOBAL_CACHE.get(key);
      if (recheck != null) {
        return recheck;
      }
      Mp3Decoder decoder = resolveMp3Decoder();
      if (decoder == null) {
        return new byte[0];
      }
      try {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        List<String> chunks = splitGoogleTextChunks(clean);
        for (String chunk : chunks) {
          if (!isPrefetch && this.stopped) {
            return new byte[0];
          }
          byte[] mp3 = fetchGoogleMp3(lang, tld, chunk);
          byte[] pcm = decodeMp3(mp3, decoder, isPrefetch);
          if (pcm.length == 0) {
            SpellLearnMod.LOGGER.warn("Google TTS returned empty audio for lang={}", lang);
            return new byte[0];
          }
          all.write(pcm);
        }
        byte[] pcm = all.toByteArray();
        if (GLOBAL_CACHE.size() > 120) {
          GLOBAL_CACHE.clear();
        }
        GLOBAL_CACHE.put(key, pcm);
        return pcm;
      } catch (Exception e) {
        SpellLearnMod.LOGGER.warn("Google TTS failed ({}): {}", lang, e.toString());
        return new byte[0];
      } finally {
        this.activeProc = null;
      }
    }
  }

  private static String cleanText(String text) {
    if (text == null) {
      return "";
    }
    return text.replace('\t', ' ')
        .replace('\n', ' ')
        .replace('\r', ' ')
        .replaceAll("\\s+", " ")
        .strip();
  }

  static List<String> splitGoogleTextChunks(String text) {
    String clean = cleanText(text);
    if (clean.isBlank()) {
      return List.of();
    }
    if (clean.length() <= GOOGLE_CHUNK_LIMIT) {
      return List.of(clean);
    }
    List<String> out = new ArrayList<>();
    String rest = clean;
    while (rest.length() > GOOGLE_CHUNK_LIMIT) {
      int cut = breakPoint(rest, GOOGLE_CHUNK_LIMIT);
      String part = rest.substring(0, cut).strip();
      if (!part.isBlank()) {
        out.add(part);
      }
      rest = rest.substring(cut).strip();
    }
    if (!rest.isBlank()) {
      out.add(rest);
    }
    return List.copyOf(out);
  }

  private static int breakPoint(String text, int limit) {
    int max = Math.min(limit, text.length());
    for (int i = max; i > 0; i--) {
      char c = text.charAt(i - 1);
      if (".!?;:".indexOf(c) >= 0
          && (i == text.length() || Character.isWhitespace(text.charAt(i)))) {
        return i;
      }
    }
    for (int i = max; i > 0; i--) {
      if (Character.isWhitespace(text.charAt(i - 1))) {
        return i;
      }
    }
    return max;
  }

  static URI googleTtsUri(String lang, String tld, String text) {
    String q = URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    String tl = URLEncoder.encode(lang, StandardCharsets.UTF_8).replace("+", "%20");
    return URI.create(
        "https://translate.google."
            + tld
            + "/translate_tts?ie=UTF-8&client=tw-ob&tl="
            + tl
            + "&q="
            + q
            + "&ttsspeed=1");
  }

  private static byte[] fetchGoogleMp3(String lang, String tld, String chunk) throws Exception {
    HttpRequest req =
        HttpRequest.newBuilder(googleTtsUri(lang, tld, chunk))
            .timeout(Duration.ofSeconds(8L))
            .header("User-Agent", GOOGLE_USER_AGENT)
            .header("Accept", "audio/mpeg,*/*")
            .GET()
            .build();
    HttpResponse<byte[]> resp = GOOGLE_HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
    if (resp.statusCode() != 200) {
      throw new IllegalStateException("HTTP " + resp.statusCode());
    }
    byte[] body = resp.body();
    if (body == null || body.length < 128) {
      throw new IllegalStateException("empty MP3 response");
    }
    return body;
  }

  private byte[] decodeMp3(byte[] mp3, Mp3Decoder decoder, boolean isPrefetch) {
    Process proc = null;
    try {
      ProcessBuilder pb;
      if (decoder.kind() == DecoderKind.FFMPEG) {
        pb =
            new ProcessBuilder(
                decoder.binary().toString(),
                "-hide_banner",
                "-loglevel",
                "error",
                "-f",
                "mp3",
                "-i",
                "pipe:0",
                "-f",
                "s16le",
                "-acodec",
                "pcm_s16le",
                "-ac",
                "1",
                "-ar",
                Integer.toString(GOOGLE_RATE),
                "pipe:1");
      } else {
        pb =
            new ProcessBuilder(
                decoder.binary().toString(),
                "-q",
                "-s",
                "-m",
                "-r",
                Integer.toString(GOOGLE_RATE),
                "-");
      }
      pb.redirectError(ProcessBuilder.Redirect.DISCARD);
      proc = pb.start();
      if (!isPrefetch) {
        this.activeProc = proc;
      }
      final Process started = proc;
      CompletableFuture<byte[]> reader =
          CompletableFuture.supplyAsync(
              () -> {
                try {
                  return started.getInputStream().readAllBytes();
                } catch (IOException e) {
                  return new byte[0];
                }
              });
      try (OutputStream os = proc.getOutputStream()) {
        os.write(mp3);
        os.flush();
      } catch (IOException ignored) {
      }
      byte[] pcm = reader.get(8L, TimeUnit.SECONDS);
      if (!proc.waitFor(8L, TimeUnit.SECONDS)) {
        proc.destroyForcibly();
        return new byte[0];
      }
      return pcm == null ? new byte[0] : pcm;
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Google TTS MP3 decode failed: {}", e.toString());
      return new byte[0];
    } finally {
      if (!isPrefetch && this.activeProc == proc) {
        this.activeProc = null;
      }
      if (proc != null) {
        proc.destroyForcibly();
      }
    }
  }

  private byte[] synthesizePiperRaw(Path piperBin, Path modelPath, String text) {
    String key = modelPath.getFileName() + ":" + text;
    byte[] cached = GLOBAL_CACHE.get(key);
    if (cached != null) {
      return cached;
    }
    Process proc = null;
    try {
      ProcessBuilder pb =
          new ProcessBuilder(piperBin.toString(), "-m", modelPath.toString(), "--output_raw");
      proc = pb.start();
      this.activeProc = proc;
      try (OutputStream os = proc.getOutputStream()) {
        os.write((text + "\n").getBytes(StandardCharsets.UTF_8));
        os.flush();
      }
      byte[] raw = proc.getInputStream().readAllBytes();
      proc.waitFor(8L, TimeUnit.SECONDS);
      if (raw.length > 0) {
        GLOBAL_CACHE.put(key, raw);
      }
      return raw;
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Piper TTS failed ({}): {}", voiceShort(modelPath), e.toString());
      return new byte[0];
    } finally {
      if (this.activeProc == proc) {
        this.activeProc = null;
      }
      if (proc != null) {
        proc.destroyForcibly();
      }
    }
  }

  private static String voiceShort(Path p) {
    return p == null || p.getFileName() == null ? "?" : p.getFileName().toString();
  }

  private void speakFlite(String text) {
    Path tmp = null;
    Process proc = null;
    try {
      tmp = Files.createTempFile("ielts-tts-", ".wav");
      ProcessBuilder pb = new ProcessBuilder("/usr/bin/flite", "-t", text, "-o", tmp.toString());
      proc = pb.start();
      this.activeProc = proc;
      proc.waitFor(8L, TimeUnit.SECONDS);
      if (!this.stopped && Files.isRegularFile(tmp)) {
        byte[] wav = Files.readAllBytes(tmp);
        this.playWavBytes(wav);
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Flite TTS failed: {}", e.toString());
    } finally {
      if (this.activeProc == proc) {
        this.activeProc = null;
      }
      if (proc != null) {
        proc.destroyForcibly();
      }
      if (tmp != null) {
        try {
          Files.deleteIfExists(tmp);
        } catch (IOException ignored) {
        }
      }
    }
  }

  private void playRawPcm(byte[] pcm, int sampleRate) {
    AudioFormat fmt = new AudioFormat(sampleRate, 16, 1, true, false);
    this.streamFormatted(pcm, fmt);
  }

  private void playWavBytes(byte[] wav) {
    try (AudioInputStream ais = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wav))) {
      AudioFormat base = ais.getFormat();
      AudioFormat decoded =
          new AudioFormat(
              AudioFormat.Encoding.PCM_SIGNED,
              base.getSampleRate(),
              16,
              base.getChannels(),
              base.getChannels() * 2,
              base.getSampleRate(),
              false);
      try (AudioInputStream din = AudioSystem.getAudioInputStream(decoded, ais)) {
        byte[] pcm = din.readAllBytes();
        this.streamFormatted(pcm, decoded);
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("TTS WAV playback failed: {}", e.toString());
    }
  }

  private void streamFormatted(byte[] pcm, AudioFormat fmt) {
    if (pcm.length == 0 || this.stopped) {
      return;
    }
    SourceDataLine line = null;
    try {
      DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
      line = (SourceDataLine) AudioSystem.getLine(info);
      line.open(fmt, 16384);
      line.start();
      this.activeLine = line;
      int offset = 0;
      int chunk = 2048;
      while (!this.stopped && offset < pcm.length) {
        int len = Math.min(chunk, pcm.length - offset);
        // keep frame boundary even
        if (len > 2 && (len % fmt.getFrameSize()) != 0) {
          len -= len % fmt.getFrameSize();
        }
        line.write(pcm, offset, len);
        offset += len;
      }
      if (!this.stopped) {
        line.drain();
      }
    } catch (Exception e) {
      if (!this.stopped) {
        SpellLearnMod.LOGGER.warn("TTS audio playback failed: {}", e.toString());
      }
    } finally {
      if (this.activeLine == line) {
        this.activeLine = null;
      }
      if (line != null) {
        try {
          line.stop();
          line.close();
        } catch (Exception ignored) {
        }
      }
    }
  }
}
