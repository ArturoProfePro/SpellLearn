package com.spelllearn.mod.battle;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Analyzes IELTS Speaking fluency from captured PCM audio (16kHz 16-bit mono) and the AI
 * transcript: Words Per Minute (WPM), long mid-speech pauses (>= 1.8s), and verbal fillers.
 */
public final class IeltsFluencyAnalyzer {
  public static final int SAMPLE_RATE = 16000;
  public static final double LONG_PAUSE_THRESHOLD_SEC = 1.8;
  private static final int WINDOW_SAMPLES = SAMPLE_RATE / 20; // 50ms windows
  private static final double WINDOW_SEC = 0.05;
  private static final Pattern WORD_PAT = Pattern.compile("[A-Za-z0-9'’-]+");
  private static final Pattern FILLER_PAT =
      Pattern.compile(
          "\\b(um+|uh+|er+|erm+|hmm+|you\\s+know|i\\s+mean|sort\\s+of|kind\\s+of|basically|actually)\\b",
          Pattern.CASE_INSENSITIVE);

  public enum PaceBand {
    SLOW,
    NATURAL,
    FAST
  }

  public record Metrics(
      int wordCount,
      double spokenSec,
      int wpm,
      PaceBand paceBand,
      int longPauses,
      double longestPauseSec,
      int fillers) {
    public int colorRgb() {
      if (this.wordCount == 0) {
        return 0xFF9FB0D6;
      }
      if (this.paceBand == PaceBand.NATURAL && this.longPauses <= 1 && this.fillers <= 3) {
        return 0x55FF55;
      }
      if (this.longPauses >= 3 || this.fillers >= 7 || this.wpm < 80 || this.wpm > 185) {
        return 0xFF5555;
      }
      return 0xFFCC44;
    }

    public String compactLabel() {
      if (this.wordCount == 0) {
        return "Fluency: no transcript";
      }
      String paceIcon =
          switch (this.paceBand) {
            case NATURAL -> "✓";
            case SLOW -> "(slow)";
            case FAST -> "(fast)";
          };
      return String.format(
          Locale.ROOT,
          "Fluency: %d WPM %s · %d long pause%s · %d filler%s",
          this.wpm,
          paceIcon,
          this.longPauses,
          this.longPauses == 1 ? "" : "s",
          this.fillers,
          this.fillers == 1 ? "" : "s");
    }

    public String advice() {
      if (this.wordCount == 0) {
        return "Speak clearly into the microphone so fluency metrics can be calculated.";
      }
      if (this.longPauses >= 2) {
        return String.format(
            Locale.ROOT,
            "Detected %d pauses >= 1.8s (max %.1fs). Use thinking bridges like 'That is a good question...' instead of silence.",
            this.longPauses,
            this.longestPauseSec);
      }
      if (this.fillers >= 4) {
        return "Too many fillers ("
            + this.fillers
            + "). Pause briefly instead of saying 'um/uh/basically'.";
      }
      if (this.paceBand == PaceBand.SLOW) {
        return "Speaking rate is slow ("
            + this.wpm
            + " WPM; aim for 105-155). Practice linking clauses smoothly.";
      }
      if (this.paceBand == PaceBand.FAST) {
        return "Speaking rate is very fast ("
            + this.wpm
            + " WPM). Slow down slightly for clearer pronunciation & stress.";
      }
      return "Natural IELTS speaking pace (target 105-155 WPM) with clean flow.";
    }
  }

  private IeltsFluencyAnalyzer() {}

  public static Metrics analyze(byte[] pcm, String transcript, double spokenSec) {
    int words = countWords(transcript);
    int fillers = countFillers(transcript);
    double effectiveSec =
        spokenSec > 0.5
            ? spokenSec
            : (pcm != null && pcm.length > 0 ? pcm.length / (double) (SAMPLE_RATE * 2) : 0.0);
    int wpm =
        (words > 0 && effectiveSec > 0.5) ? (int) Math.round(words / (effectiveSec / 60.0)) : 0;
    PaceBand band = wpm < 95 ? PaceBand.SLOW : (wpm <= 165 ? PaceBand.NATURAL : PaceBand.FAST);

    PauseStats pauses = detectMidSpeechPauses(pcm);
    return new Metrics(
        words, effectiveSec, wpm, band, pauses.longPauses(), pauses.longestPauseSec(), fillers);
  }

  static int countWords(String transcript) {
    if (transcript == null || transcript.isBlank()) {
      return 0;
    }
    Matcher m = WORD_PAT.matcher(transcript);
    int count = 0;
    while (m.find()) {
      count++;
    }
    return count;
  }

  static int countFillers(String transcript) {
    if (transcript == null || transcript.isBlank()) {
      return 0;
    }
    Matcher m = FILLER_PAT.matcher(transcript);
    int count = 0;
    while (m.find()) {
      count++;
    }
    return count;
  }

  private record PauseStats(int longPauses, double longestPauseSec) {}

  static PauseStats detectMidSpeechPauses(byte[] pcm) {
    if (pcm == null || pcm.length < WINDOW_SAMPLES * 2 * 4) {
      return new PauseStats(0, 0.0);
    }
    int totalSamples = pcm.length / 2;
    int windows = totalSamples / WINDOW_SAMPLES;
    double[] rms = new double[windows];
    double peakRms = 0.0;

    for (int w = 0; w < windows; w++) {
      int startSample = w * WINDOW_SAMPLES;
      double sumSq = 0.0;
      for (int i = 0; i < WINDOW_SAMPLES; i++) {
        int byteIdx = (startSample + i) * 2;
        int sample = (short) ((pcm[byteIdx] & 0xFF) | (pcm[byteIdx + 1] << 8));
        sumSq += (double) sample * sample;
      }
      rms[w] = Math.sqrt(sumSq / WINDOW_SAMPLES);
      if (rms[w] > peakRms) {
        peakRms = rms[w];
      }
    }

    if (peakRms < 180.0) {
      return new PauseStats(0, 0.0);
    }
    double voiceThresh = Math.max(150.0, peakRms * 0.08);

    int firstVoiced = -1;
    int lastVoiced = -1;
    for (int w = 0; w < windows; w++) {
      if (rms[w] >= voiceThresh) {
        if (firstVoiced < 0) {
          firstVoiced = w;
        }
        lastVoiced = w;
      }
    }
    if (firstVoiced < 0 || lastVoiced <= firstVoiced) {
      return new PauseStats(0, 0.0);
    }

    int longPauses = 0;
    double longest = 0.0;
    int silentRun = 0;
    for (int w = firstVoiced; w <= lastVoiced; w++) {
      if (rms[w] < voiceThresh) {
        silentRun++;
      } else {
        if (silentRun > 0) {
          double dur = silentRun * WINDOW_SEC;
          if (dur > longest) {
            longest = dur;
          }
          if (dur >= LONG_PAUSE_THRESHOLD_SEC) {
            longPauses++;
          }
          silentRun = 0;
        }
      }
    }
    return new PauseStats(longPauses, longest);
  }
}
