package com.spelllearn.mod.audio;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.IeltsMistake;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;

public final class IeltsSpeechPlayback {
  private static final int RATE = 16000;
  private static final int BYTES_PER_SEC = RATE * 2;
  private static final int CHUNK_BYTES = 640; // 20 ms at 16kHz 16-bit mono
  private final byte[] pcm;
  private final List<IeltsMistake> mistakes;
  private final Set<Integer> triggered = Collections.synchronizedSet(new HashSet<>());
  private final IeltsTtsPlayer tts = new IeltsTtsPlayer();
  private volatile boolean autoPause = true;
  private volatile boolean playing;
  private volatile boolean closed;
  private volatile boolean manuallyPaused;
  private volatile boolean ttsSpeaking;
  private volatile int byteOffset;
  private volatile int activeMistakeIndex = -1;
  private volatile Thread worker;

  public IeltsSpeechPlayback(byte[] pcm, List<IeltsMistake> mistakes) {
    this.pcm = pcm == null ? new byte[0] : pcm;
    this.mistakes = mistakes == null ? List.of() : List.copyOf(mistakes);
  }

  public boolean hasAudio() {
    return this.pcm.length > 640;
  }

  public float durationSec() {
    return (float) this.pcm.length / (float) BYTES_PER_SEC;
  }

  public float currentSec() {
    return (float) this.byteOffset / (float) BYTES_PER_SEC;
  }

  public boolean isPlaying() {
    return this.playing;
  }

  public boolean isTtsSpeaking() {
    return this.ttsSpeaking;
  }

  public boolean isAutoPause() {
    return this.autoPause;
  }

  public void setAutoPause(boolean enabled) {
    this.autoPause = enabled;
  }

  public int activeMistakeIndex() {
    return this.activeMistakeIndex;
  }

  public synchronized void play() {
    if (this.closed || this.playing || !this.hasAudio()) {
      return;
    }
    this.manuallyPaused = false;
    if (this.ttsSpeaking) {
      this.tts.stop();
      this.ttsSpeaking = false;
    }
    if (this.byteOffset >= this.pcm.length - 4) {
      this.byteOffset = 0;
      this.triggered.clear();
    }
    this.playing = true;
    Thread t = new Thread(this::streamLoop, "IELTS-ReviewAudio");
    t.setDaemon(true);
    this.worker = t;
    t.start();
  }

  public synchronized void pause() {
    this.manuallyPaused = true;
    this.playing = false;
    this.ttsSpeaking = false;
    this.tts.stop();
  }

  public synchronized void togglePause() {
    if (this.playing || this.ttsSpeaking) {
      this.pause();
    } else {
      this.play();
    }
  }

  public synchronized void restart() {
    this.pause();
    this.byteOffset = 0;
    this.triggered.clear();
    this.activeMistakeIndex = -1;
    this.play();
  }

  public synchronized void seekToSec(float sec) {
    boolean shouldResume = this.playing || this.ttsSpeaking;
    this.playing = false;
    this.ttsSpeaking = false;
    this.tts.stop();
    int target = Math.round(Math.max(0.0F, sec) * BYTES_PER_SEC);
    target = Math.max(0, Math.min(Math.max(0, this.pcm.length - 2), target));
    if ((target & 1) != 0) {
      target--;
    }
    this.byteOffset = target;
    this.triggered.clear();
    float cur = this.currentSec();
    for (int i = 0; i < this.mistakes.size(); i++) {
      if (this.mistakes.get(i).timestampSec() <= cur + 0.05F) {
        this.triggered.add(i);
      }
    }
    if (shouldResume && !this.closed) {
      this.play();
    }
  }

  public synchronized void jumpToMistake(int idx) {
    if (idx < 0 || idx >= this.mistakes.size()) {
      return;
    }
    this.activeMistakeIndex = idx;
    float ts = this.mistakes.get(idx).timestampSec();
    float leadIn = Math.max(0.0F, ts - 2.0F);
    this.playing = false;
    this.ttsSpeaking = false;
    this.tts.stop();
    int target = Math.round(leadIn * BYTES_PER_SEC);
    target = Math.max(0, Math.min(Math.max(0, this.pcm.length - 2), target));
    if ((target & 1) != 0) {
      target--;
    }
    this.byteOffset = target;
    this.triggered.clear();
    for (int i = 0; i < idx; i++) {
      this.triggered.add(i);
    }
    this.play();
  }

  public synchronized void speakMistakeNow(int idx) {
    if (idx < 0 || idx >= this.mistakes.size() || this.closed) {
      return;
    }
    this.playing = false;
    this.manuallyPaused = false;
    this.activeMistakeIndex = idx;
    this.ttsSpeaking = true;
    this.tts.speakCorrectionAsync(
        this.mistakes.get(idx),
        () -> {
          this.ttsSpeaking = false;
        });
  }

  public synchronized void close() {
    this.closed = true;
    this.playing = false;
    this.ttsSpeaking = false;
    this.tts.stop();
    Thread w = this.worker;
    this.worker = null;
    if (w != null && w != Thread.currentThread()) {
      w.interrupt();
    }
  }

  private void streamLoop() {
    SourceDataLine line = null;
    try {
      AudioFormat fmt = new AudioFormat((float) RATE, 16, 1, true, false);
      DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
      line = (SourceDataLine) AudioSystem.getLine(info);
      line.open(fmt, 8192);
      line.start();

      while (this.playing && !this.closed && this.byteOffset < this.pcm.length) {
        if (this.autoPause && !this.mistakes.isEmpty()) {
          float cur = this.currentSec();
          int hitIdx = -1;
          for (int i = 0; i < this.mistakes.size(); i++) {
            if (!this.triggered.contains(i) && cur >= this.mistakes.get(i).timestampSec()) {
              hitIdx = i;
              break;
            }
          }
          if (hitIdx >= 0) {
            this.triggered.add(hitIdx);
            this.activeMistakeIndex = hitIdx;
            this.playing = false;
            line.drain();
            this.ttsSpeaking = true;
            this.tts.speakCorrectionAsync(
                this.mistakes.get(hitIdx),
                () -> {
                  this.ttsSpeaking = false;
                  if (!this.closed && !this.manuallyPaused) {
                    this.play();
                  }
                });
            return;
          }
        }

        int len = Math.min(CHUNK_BYTES, this.pcm.length - this.byteOffset);
        if ((len & 1) != 0) {
          len--;
        }
        if (len <= 0) {
          break;
        }
        line.write(this.pcm, this.byteOffset, len);
        this.byteOffset += len;
      }

      if (this.playing && !this.closed) {
        line.drain();
      }
      this.playing = false;
    } catch (Exception e) {
      if (this.playing && !this.closed) {
        SpellLearnMod.LOGGER.warn("Speaking review playback error: {}", e.toString());
      }
      this.playing = false;
    } finally {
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
