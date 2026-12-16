package com.spelllearn.mod.audio;

import com.spelllearn.mod.SpellLearnMod;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.DoubleSupplier;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;

public final class BeatPlayer {
  private static final boolean MUTED = Boolean.getBoolean("autotest.testClient");
  private static final double DUMP_SECONDS = 60.0;
  private static int dumps;
  private final short[] pcm;
  private final int channels;
  private final int rate;
  private final DoubleSupplier volume;
  private SourceDataLine line;
  private Thread thread;
  private volatile boolean running;
  private volatile boolean finished;
  private int loopStart;
  private int loopEnd;
  private long trackFrame;
  private int trackFrom;
  private long markFrame = -1L;
  private final ConcurrentLinkedQueue<BeatPlayer.Shot> incoming = new ConcurrentLinkedQueue<>();
  private long startFrame;
  private long lastFrames = -1L;
  private long lastChangeNano;
  private double lastTime;

  private BeatPlayer(short[] pcm, int channels, int rate, DoubleSupplier volume) {
    this.pcm = pcm;
    this.channels = channels;
    this.rate = rate;
    this.volume = volume;
  }

  public static BeatPlayer load(String resource, DoubleSupplier volume) throws IOException {
    byte[] bytes;
    try (InputStream in = BeatPlayer.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IOException("no file " + resource);
      }

      bytes = in.readAllBytes();
    }

    BeatPlayer.Pcm p = decode(bytes, resource);
    return new BeatPlayer(p.data(), p.channels(), p.rate(), volume);
  }

  public static BeatPlayer of(BeatPlayer.Pcm p, DoubleSupplier volume) {
    return new BeatPlayer(p.data(), p.channels(), p.rate(), volume);
  }

  public static BeatPlayer.Pcm decode(String resource) throws IOException {
    try (InputStream in = BeatPlayer.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IOException("no file " + resource);
      } else {
        return decode(in.readAllBytes(), resource);
      }
    }
  }

  public static BeatPlayer.Pcm decode(byte[] bytes, String name) throws IOException {
    ByteBuffer mem = BufferUtils.createByteBuffer(bytes.length);
    mem.put(bytes).flip();
    MemoryStack stack = MemoryStack.stackPush();

    BeatPlayer.Pcm var12;
    try {
      IntBuffer err = stack.mallocInt(1);
      long handle = STBVorbis.stb_vorbis_open_memory(mem, err, null);
      if (handle == 0L) {
        throw new IOException("cannot decode " + name + " (" + err.get(0) + ")");
      }

      try {
        STBVorbisInfo info = STBVorbisInfo.malloc(stack);
        STBVorbis.stb_vorbis_get_info(handle, info);
        int channels = info.channels();
        ShortBuffer out =
            BufferUtils.createShortBuffer(
                STBVorbis.stb_vorbis_stream_length_in_samples(handle) * channels);
        int frames = STBVorbis.stb_vorbis_get_samples_short_interleaved(handle, channels, out);
        short[] pcm = new short[frames * channels];
        out.get(pcm);
        var12 = new BeatPlayer.Pcm(pcm, channels, info.sample_rate());
      } finally {
        STBVorbis.stb_vorbis_close(handle);
      }
    } catch (Throwable var19) {
      if (stack != null) {
        try {
          stack.close();
        } catch (Throwable var17) {
          var19.addSuppressed(var17);
        }
      }

      throw var19;
    }

    if (stack != null) {
      stack.close();
    }

    return var12;
  }

  public double duration() {
    return (double) this.pcm.length / this.channels / this.rate;
  }

  public void loopSections(double from, double section, double barSeconds, double until) {
    double end = Math.min(this.duration(), until);
    int whole = from >= 0.0 ? (int) Math.floor((end - from) / section + 1.0E-6) : 0;
    if (whole >= 1) {
      this.setLoop(from, from + whole * section);
    } else {
      double bar0 = Math.max(0.0, from - Math.floor(from / barSeconds + 1.0E-6) * barSeconds);
      int bars = (int) Math.floor((end - bar0) / barSeconds + 1.0E-6);
      if (bars >= 1) {
        this.setLoop(bar0, bar0 + bars * barSeconds);
      }
    }
  }

  private void setLoop(double from, double to) {
    this.loopStart = (int) Math.round(from * this.rate) * this.channels;
    this.loopEnd = (int) Math.min(this.pcm.length, Math.round(to * this.rate) * this.channels);
    SpellLearnMod.LOGGER.info("Beat loop {}s..{}s", fmt(from), fmt(to));
  }

  public void align(double shift, double mark) {
    this.trackFrom = shift > 0.0 ? (int) Math.round(shift * this.rate) * this.channels : 0;
    this.trackFrame = shift < 0.0 ? Math.round(-shift * this.rate) : 0L;
    this.markFrame = Math.round(mark * this.rate);
  }

  public void startAt(double seconds) {
    this.startFrame = Math.max(0L, Math.round(seconds * this.rate));
  }

  public void schedule(
      float[] mono,
      int srcRate,
      double at,
      double seconds,
      float gain,
      float pitch,
      float settings) {
    double step = (double) srcRate / this.rate * pitch;
    long frames = Math.min((long) (seconds * this.rate), (long) ((mono.length - 1) / step));
    if (frames > 0L) {
      int fadeOut = (int) Math.min(frames / 3L, Math.round(0.03 * this.rate));
      this.incoming.add(
          new BeatPlayer.Shot(
              mono,
              step,
              MUTED ? gain : gain * settings,
              Math.round(at * this.rate),
              frames,
              fadeOut));
    }
  }

  public void start() throws Exception {
    AudioFormat fmt = new AudioFormat(this.rate, 16, this.channels, true, false);
    this.line = AudioSystem.getSourceDataLine(fmt);
    int frameBytes = 2 * this.channels;
    this.line.open(fmt, this.rate / 20 * frameBytes);
    this.running = true;
    this.thread = new Thread(this::pump, "SpellLearn-Beat");
    this.thread.setDaemon(true);
    this.thread.setPriority(10);
    this.line.start();
    this.thread.start();
  }

  private void pump() {
    int chunkFrames = this.rate / 100;
    float[] mix = new float[chunkFrames * this.channels];
    float[] mob = new float[chunkFrames];
    byte[] buf = new byte[chunkFrames * this.channels * 2];
    List<BeatPlayer.Shot> shots = new ArrayList<>();
    int end = this.loopEnd > this.loopStart ? this.loopEnd : this.pcm.length;
    int pos = this.trackFrom;
    long frame = this.startFrame;
    if (this.startFrame > this.trackFrame) {
      pos =
          (int)
              Math.min(
                  2147483647L,
                  this.trackFrom + (this.startFrame - this.trackFrame) * this.channels);
      if (pos >= end && this.loopEnd > this.loopStart) {
        pos = this.loopStart + (pos - this.loopStart) % (this.loopEnd - this.loopStart);
      }
    }

    boolean trackLogged = false;
    RandomAccessFile dump = MUTED ? this.openDump() : null;
    long dumpLeft = (long) (60.0 * this.rate);

    try {
      while (this.running) {
        float gain = MUTED ? 1.0F : (float) this.volume.getAsDouble();
        Arrays.fill(mix, 0.0F);
        Arrays.fill(mob, 0.0F);
        int n = chunkFrames;

        for (int i = 0; i < n; i++) {
          if (frame + i >= this.trackFrame) {
            if (!trackLogged) {
              trackLogged = true;
              SpellLearnMod.LOGGER.info(
                  "Beat start track={}s line={}s",
                  fmt((double) this.trackFrom / this.channels / this.rate),
                  fmt((double) (frame + i) / this.rate));
            }

            if (pos >= end) {
              if (this.loopEnd <= this.loopStart) {
                n = i;
                break;
              }

              pos = this.loopStart;
            }

            if (frame + i == this.markFrame) {
              SpellLearnMod.LOGGER.info(
                  "Beat line1 line={}s track={}s",
                  fmt((double) this.markFrame / this.rate),
                  fmt((double) pos / this.channels / this.rate));
            }

            for (int c = 0; c < this.channels; c++) {
              mix[i * this.channels + c] = this.pcm[pos + c] * gain;
            }

            pos += this.channels;
          }
        }

        this.mixShots(shots, mob, frame, n);

        for (int i = 0; i < n * this.channels; i++) {
          int s = MUTED ? 0 : soft(mix[i] + mob[i / this.channels]);
          buf[i * 2] = (byte) s;
          buf[i * 2 + 1] = (byte) (s >> 8);
        }

        if (dump != null && dumpLeft > 0L) {
          int m = (int) Math.min(n, dumpLeft);
          dumpLeft -= m;
          this.writeDump(dump, mix, mob, m);
        }

        if (n == 0) {
          break;
        }

        this.line.write(buf, 0, n * this.channels * 2);
        frame += n;
        if (n < chunkFrames) {
          break;
        }
      }

      if (this.running) {
        this.line.drain();
      }
    } catch (Exception var21) {
    } finally {
      this.finished = true;
      this.closeDump(dump);
    }
  }

  private void mixShots(List<BeatPlayer.Shot> shots, float[] mob, long frame, int n) {
    BeatPlayer.Shot s;
    while ((s = this.incoming.poll()) != null) {
      if (s.start < frame) {
        s.end = s.end + (frame - s.start);
        s.start = frame;
      }

      for (BeatPlayer.Shot o : shots) {
        if (o.end > s.start) {
          o.cut = Math.min(o.cut, s.start);
        }
      }

      shots.add(s);
    }

    int xfade = Math.max(1, this.rate / 200);

    for (int k = shots.size() - 1; k >= 0; k--) {
      BeatPlayer.Shot sh = shots.get(k);
      long stop = Math.min(sh.end, sh.cut + xfade);
      if (stop <= frame) {
        shots.remove(k);
      } else {
        long from = Math.max(frame, sh.start);
        long to = Math.min(frame + n, stop);

        for (long f = from; f < to; f++) {
          double src = (f - sh.start) * sh.step;
          int i0 = (int) src;
          if (i0 + 1 >= sh.pcm.length) {
            break;
          }

          float v = sh.pcm[i0] + (sh.pcm[i0 + 1] - sh.pcm[i0]) * (float) (src - i0);
          float env = 1.0F;
          if (sh.fadeOut > 0 && sh.end - f < sh.fadeOut) {
            env = (float) (sh.end - f) / sh.fadeOut;
          }

          if (f >= sh.cut) {
            env *= 1.0F - (float) (f - sh.cut) / xfade;
          }

          mob[(int) (f - frame)] = mob[(int) (f - frame)] + v * env * sh.gain * 32767.0F;
        }
      }
    }
  }

  private static int soft(float x) {
    float a = Math.abs(x);
    float knee = 29000.0F;
    if (a > knee) {
      a = knee + (32767.0F - knee) * (float) Math.tanh((a - knee) / (32767.0F - knee));
    }

    return Math.round(Math.copySign(Math.min(a, 32767.0F), x));
  }

  private static String fmt(double v) {
    return String.format(Locale.ROOT, "%.3f", v);
  }

  private RandomAccessFile openDump() {
    try {
      File f = new File("autotest", "beat_mix_" + nextDump() + ".wav");
      f.getParentFile().mkdirs();
      RandomAccessFile raf = new RandomAccessFile(f, "rw");
      raf.setLength(0L);
      raf.write(new byte[44]);
      return raf;
    } catch (IOException e) {
      return null;
    }
  }

  private static synchronized int nextDump() {
    return ++dumps;
  }

  private void writeDump(RandomAccessFile raf, float[] mix, float[] mob, int n) throws IOException {
    byte[] b = new byte[n * 4];

    for (int i = 0; i < n; i++) {
      float beat = 0.0F;

      for (int c = 0; c < this.channels; c++) {
        beat += mix[i * this.channels + c];
      }

      int l = soft(beat / this.channels);
      int r = soft(mob[i]);
      b[i * 4] = (byte) l;
      b[i * 4 + 1] = (byte) (l >> 8);
      b[i * 4 + 2] = (byte) r;
      b[i * 4 + 3] = (byte) (r >> 8);
    }

    raf.write(b);
  }

  private void closeDump(RandomAccessFile raf) {
    if (raf != null) {
      try {
        int data = (int) (raf.length() - 44L);
        ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes())
            .putInt(36 + data)
            .put("WAVE".getBytes())
            .put("fmt ".getBytes())
            .putInt(16)
            .putShort((short) 1)
            .putShort((short) 2)
            .putInt(this.rate)
            .putInt(this.rate * 4)
            .putShort((short) 4)
            .putShort((short) 16)
            .put("data".getBytes())
            .putInt(data);
        raf.seek(0L);
        raf.write(h.array());
        raf.close();
      } catch (IOException var4) {
      }
    }
  }

  public synchronized double timeAt(long nano) {
    if (this.line == null) {
      return -1.0;
    }

    long frames = this.line.getLongFramePosition() + this.startFrame;
    if (frames != this.lastFrames) {
      this.lastFrames = frames;
      this.lastChangeNano = System.nanoTime();
    }

    if (frames == this.startFrame) {
      return (double) this.startFrame / this.rate;
    }

    double extra = Math.min((nano - this.lastChangeNano) / 1.0E9, 0.1);
    this.lastTime = Math.max(this.lastTime, (double) frames / this.rate + extra);
    return this.lastTime;
  }

  public double time() {
    return this.timeAt(System.nanoTime());
  }

  public boolean finished() {
    return this.finished;
  }

  public void stop() {
    this.running = false;
    if (this.line != null) {
      try {
        this.line.stop();
        this.line.flush();
        this.line.close();
      } catch (Exception var2) {
      }
    }
  }

  public record Pcm(short[] data, int channels, int rate) {}

  private static final class Shot {
    final float[] pcm;
    final double step;
    final float gain;
    long start;
    long end;
    long cut = 2305843009213693951L;
    int fadeOut;

    Shot(float[] pcm, double step, float gain, long start, long frames, int fadeOut) {
      this.pcm = pcm;
      this.step = step;
      this.gain = gain;
      this.start = start;
      this.end = start + frames;
      this.fadeOut = fadeOut;
    }
  }
}
