package com.spelllearn.mod.audio;

import com.spelllearn.mod.SpellLearnMod;
import java.io.InputStream;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

public final class IeltsAudioPlayer {
  private final String audioPath;
  private volatile int positionSec;
  private volatile boolean playing;
  private volatile boolean closed;
  private volatile String error = "";
  private volatile Process ffmpeg;
  private volatile Thread worker;

  public IeltsAudioPlayer(String audioPath, int startTimeSec) {
    this.audioPath = audioPath == null ? "" : audioPath;
    this.positionSec = Math.max(0, startTimeSec);
  }

  public boolean hasAudio() {
    return !this.audioPath.isBlank();
  }

  public boolean isPlaying() {
    return this.playing;
  }

  public int elapsedSeconds() {
    return this.positionSec;
  }

  public String error() {
    return this.error;
  }

  public synchronized void play() {
    if (this.closed || this.audioPath.isBlank() || this.playing) {
      return;
    }
    this.playing = true;
    this.error = "";
    final int startFrom = this.positionSec;
    Thread t = new Thread(() -> this.streamLoop(startFrom), "IELTS-Audio");
    t.setDaemon(true);
    this.worker = t;
    t.start();
  }

  public synchronized void pause() {
    this.playing = false;
    this.killFfmpeg();
  }

  public synchronized void togglePause() {
    if (this.playing) {
      this.pause();
    } else {
      this.play();
    }
  }

  public synchronized void seekRelative(int deltaSec) {
    boolean wasPlaying = this.playing;
    this.pause();
    this.positionSec = Math.max(0, this.positionSec + deltaSec);
    if (wasPlaying) {
      this.play();
    }
  }

  public synchronized void restart(int startTimeSec) {
    this.pause();
    this.positionSec = Math.max(0, startTimeSec);
    this.play();
  }

  public synchronized void close() {
    this.closed = true;
    this.playing = false;
    this.killFfmpeg();
  }

  private void killFfmpeg() {
    Process p = this.ffmpeg;
    this.ffmpeg = null;
    if (p != null) {
      p.destroyForcibly();
    }
  }

  private void streamLoop(int startFrom) {
    SourceDataLine line = null;
    try {
      java.util.List<String> cmd = new java.util.ArrayList<>();
      cmd.add("ffmpeg");
      cmd.add("-v");
      cmd.add("error");
      if (this.audioPath.startsWith("http://") || this.audioPath.startsWith("https://")) {
        cmd.add("-reconnect");
        cmd.add("1");
        cmd.add("-reconnect_streamed");
        cmd.add("1");
        cmd.add("-reconnect_delay_max");
        cmd.add("2");
      }
      cmd.add("-ss");
      cmd.add(String.valueOf(startFrom));
      cmd.add("-i");
      cmd.add(this.audioPath);
      cmd.add("-f");
      cmd.add("s16le");
      cmd.add("-ar");
      cmd.add("44100");
      cmd.add("-ac");
      cmd.add("2");
      cmd.add("pipe:1");
      ProcessBuilder pb = new ProcessBuilder(cmd);
      Process proc = pb.start();
      this.ffmpeg = proc;

      AudioFormat fmt = new AudioFormat(44100.0F, 16, 2, true, false);
      DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
      line = (SourceDataLine) AudioSystem.getLine(info);
      line.open(fmt, 32768);
      line.start();

      byte[] buf = new byte[4096];
      long bytesWritten = 0L;
      final long bytesPerSec = 44100L * 4L;
      try (InputStream in = proc.getInputStream()) {
        int n;
        while (this.playing && !this.closed && (n = in.read(buf)) >= 0) {
          if (n > 0) {
            line.write(buf, 0, n);
            bytesWritten += n;
            this.positionSec = startFrom + (int) (bytesWritten / bytesPerSec);
          }
        }
      }
      if (this.playing && !this.closed) {
        line.drain();
      }
      this.playing = false;
    } catch (Exception e) {
      if (this.playing && !this.closed) {
        this.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        SpellLearnMod.LOGGER.warn("IELTS audio playback failed: {}", e.toString());
      }
      this.playing = false;
    } finally {
      this.killFfmpeg();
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
