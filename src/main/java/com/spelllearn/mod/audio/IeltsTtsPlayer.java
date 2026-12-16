package com.spelllearn.mod.audio;

import com.mojang.text2speech.Narrator;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsMistake;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

public final class IeltsTtsPlayer {
  private static final int PIPER_RATE = 22050;
  private static final int KOKORO_RATE = 24000;
  private static final String KOKORO_UK_VOICE = "bm_george";
  private static final Object KOKORO_LOCK = new Object();
  private static final Map<String, byte[]> GLOBAL_CACHE = new ConcurrentHashMap<>();
  private static Process kokoroProc;
  private static OutputStream kokoroIn;
  private static DataInputStream kokoroOut;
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

  public static Path resolveKokoroPython() {
    String home = System.getProperty("user.home", "");
    if (!home.isBlank()) {
      Path py = Path.of(home, ".local", "share", "kokoro-tts", "venv", "bin", "python");
      Path script = Path.of(home, ".local", "share", "kokoro-tts", "kokoro_daemon.py");
      Path model = Path.of(home, ".local", "share", "kokoro-tts", "kokoro-v1.0.int8.onnx");
      Path voices = Path.of(home, ".local", "share", "kokoro-tts", "voices-v1.0.bin");
      if (Files.isExecutable(py)
          && Files.isRegularFile(script)
          && Files.isRegularFile(model)
          && Files.isRegularFile(voices)) {
        return py;
      }
    }
    return null;
  }

  public static void warmupAsync() {
    Path py = resolveKokoroPython();
    if (py == null) {
      return;
    }
    Thread t =
        new Thread(
            () -> {
              synchronized (KOKORO_LOCK) {
                ensureKokoroDaemon(py);
              }
            },
            "IELTS-Kokoro-Warmup");
    t.setDaemon(true);
    t.start();
  }

  private static boolean ensureKokoroDaemon(Path kokoroPy) {
    if (kokoroProc != null && kokoroProc.isAlive() && kokoroIn != null && kokoroOut != null) {
      return true;
    }
    shutdownKokoroDaemon();
    try {
      Path script = kokoroPy.getParent().getParent().getParent().resolve("kokoro_daemon.py");
      ProcessBuilder pb = new ProcessBuilder(kokoroPy.toString(), script.toString());
      Process p = pb.start();
      BufferedReader err =
          new BufferedReader(new InputStreamReader(p.getErrorStream(), StandardCharsets.UTF_8));
      String line;
      boolean ready = false;
      while ((line = err.readLine()) != null) {
        if (line.contains("READY")) {
          ready = true;
          break;
        }
      }
      if (!ready || !p.isAlive()) {
        p.destroyForcibly();
        return false;
      }
      Thread drain =
          new Thread(
              () -> {
                try {
                  while (err.readLine() != null) {}
                } catch (IOException ignored) {
                }
              },
              "IELTS-Kokoro-Stderr");
      drain.setDaemon(true);
      drain.start();
      kokoroProc = p;
      kokoroIn = p.getOutputStream();
      kokoroOut = new DataInputStream(p.getInputStream());
      Runtime.getRuntime().addShutdownHook(new Thread(IeltsTtsPlayer::shutdownKokoroDaemon));
      SpellLearnMod.LOGGER.info("Kokoro-82M persistent UK TTS daemon ready");
      return true;
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Failed starting Kokoro-82M daemon: {}", e.toString());
      shutdownKokoroDaemon();
      return false;
    }
  }

  private static void shutdownKokoroDaemon() {
    Process p = kokoroProc;
    kokoroProc = null;
    kokoroIn = null;
    kokoroOut = null;
    if (p != null) {
      p.destroyForcibly();
    }
  }

  public boolean hasLocalTts() {
    return resolveKokoroPython() != null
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
  public void prefetchEnglishAsync(java.util.List<String> texts) {
    if (texts == null || texts.isEmpty()) {
      return;
    }
    Path kokoroPy = resolveKokoroPython();
    if (kokoroPy == null) {
      return;
    }
    Thread t =
        new Thread(
            () -> {
              for (String raw : texts) {
                if (raw == null || raw.isBlank()) {
                  continue;
                }
                String clean = raw.replaceAll("\\s+", " ").strip();
                this.synthesizeKokoroRaw(kokoroPy, KOKORO_UK_VOICE, clean, true);
              }
            },
            "IELTS-Kokoro-Prefetch");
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
    String clean = text.replaceAll("\\s+", " ").strip();
    Thread t =
        new Thread(
            () -> {
              try {
                if (!this.stopped) {
                  this.speakText(clean, "en_GB-alan-medium.onnx", true);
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
                  this.speakText(ruText, "ru_RU-irina-medium.onnx", false);
                }
                if (!this.stopped && !mistake.fix().isBlank()) {
                  try {
                    Thread.sleep(180L);
                  } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                  }
                  if (!this.stopped) {
                    this.speakText(mistake.fix(), "en_GB-alan-medium.onnx", true);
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

  private void speakText(String text, String voiceFile, boolean allowFliteFallback) {
    if (text == null || text.isBlank() || this.stopped) {
      this.preparing = false;
      return;
    }
    // Prefer Kokoro-82M neural UK examiner voice for English prompts/fixes
    if (allowFliteFallback) {
      Path kokoroPy = resolveKokoroPython();
      if (kokoroPy != null) {
        byte[] pcm = this.synthesizeKokoroRaw(kokoroPy, KOKORO_UK_VOICE, text, false);
        if (pcm.length > 0 && !this.stopped) {
          this.preparing = false;
          this.playRawPcm(pcm, KOKORO_RATE);
          return;
        }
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

  private byte[] synthesizeKokoroRaw(Path kokoroPy, String voice, String text, boolean isPrefetch) {
    String clean = text.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').strip();
    String key = "kokoro:" + voice + ":" + clean;
    byte[] cached = GLOBAL_CACHE.get(key);
    if (cached != null) {
      return cached;
    }
    synchronized (KOKORO_LOCK) {
      if (!isPrefetch && this.stopped) {
        return new byte[0];
      }
      byte[] recheck = GLOBAL_CACHE.get(key);
      if (recheck != null) {
        return recheck;
      }
      if (!ensureKokoroDaemon(kokoroPy)) {
        return new byte[0];
      }
      try {
        String req = voice + "\t1.0\t" + clean + "\n";
        kokoroIn.write(req.getBytes(StandardCharsets.UTF_8));
        kokoroIn.flush();
        int len = kokoroOut.readInt();
        if (len <= 0 || len > 16_000_000) {
          return new byte[0];
        }
        byte[] raw = new byte[len];
        kokoroOut.readFully(raw);
        if (GLOBAL_CACHE.size() > 80) {
          GLOBAL_CACHE.clear();
        }
        GLOBAL_CACHE.put(key, raw);
        return raw;
      } catch (Exception e) {
        SpellLearnMod.LOGGER.warn("Kokoro-82M daemon error, resetting: {}", e.toString());
        shutdownKokoroDaemon();
        return new byte[0];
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
