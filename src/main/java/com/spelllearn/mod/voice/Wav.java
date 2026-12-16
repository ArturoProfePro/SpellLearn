package com.spelllearn.mod.voice;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/** Writes raw 16-bit PCM as a canonical little-endian WAV file. */
public final class Wav {
  public static final int BYTES_PER_SECOND = 32000;
  private static final int TRIM_PAD_BYTES = 9600;

  private Wav() {}

  public static void write(Path file, byte[] pcm) throws IOException {
    write(file, pcm, 16000, 1, 16);
  }

  public static void write(Path file, byte[] pcm, int sampleRate, int channels, int bits)
      throws IOException {
    int blockAlign = channels * bits / 8;
    int byteRate = sampleRate * blockAlign;
    ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
    header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
    header.putInt(36 + pcm.length);
    header.put("WAVE".getBytes(StandardCharsets.US_ASCII));
    header.put("fmt ".getBytes(StandardCharsets.US_ASCII));
    header.putInt(16);
    header.putShort((short) 1);
    header.putShort((short) channels);
    header.putInt(sampleRate);
    header.putInt(byteRate);
    header.putShort((short) blockAlign);
    header.putShort((short) bits);
    header.put("data".getBytes(StandardCharsets.US_ASCII));
    header.putInt(pcm.length);
    if (file.getParent() != null) {
      Files.createDirectories(file.getParent());
    }
    byte[] head = header.array();
    byte[] out = new byte[head.length + pcm.length];
    System.arraycopy(head, 0, out, 0, head.length);
    System.arraycopy(pcm, 0, out, head.length, pcm.length);
    Files.write(file, out);
  }

  /**
   * Cuts leading and trailing silence from raw 16-bit mono PCM. The caller passes the byte offsets
   * of the first and last VAD-voiced chunk in the same buffer. A small pad keeps breath and word
   * tails, and {@link Trim#fromByte()} lets the caller shift word/line timestamps.
   */
  public static Wav.Trim trimSilence(byte[] pcm, int firstVoicedByte, int lastVoicedByte) {
    if (pcm == null || pcm.length < 2 || firstVoicedByte < 0 || lastVoicedByte <= firstVoicedByte) {
      return new Wav.Trim(pcm, 0);
    }
    int from = Math.max(0, firstVoicedByte - TRIM_PAD_BYTES);
    int to = Math.min(pcm.length, lastVoicedByte + TRIM_PAD_BYTES);
    from -= from & 1;
    to -= to & 1;
    if (to - from < 6400 || (from == 0 && to == pcm.length)) {
      return new Wav.Trim(pcm, 0);
    }
    return new Wav.Trim(Arrays.copyOfRange(pcm, from, to), from);
  }

  /** A trimmed PCM buffer and the byte offset that was cut from its start. */
  public record Trim(byte[] pcm, int fromByte) {}

  /** Peak-normalizes quiet 16-bit signed LE PCM up to 8x (target peak ~18000) without clipping. */
  public static byte[] normalizePcm(byte[] pcm) {
    if (pcm == null || pcm.length < 2) {
      return pcm;
    }
    int maxAbs = 0;
    for (int i = 0; i + 1 < pcm.length; i += 2) {
      int s = (short) ((pcm[i] & 0xFF) | (pcm[i + 1] << 8));
      int abs = s == Short.MIN_VALUE ? 32768 : Math.abs(s);
      if (abs > maxAbs) {
        maxAbs = abs;
      }
    }
    if (maxAbs < 150 || maxAbs >= 16000) {
      return pcm;
    }
    double gain = Math.min(8.0, 18000.0 / maxAbs);
    byte[] out = new byte[pcm.length];
    for (int i = 0; i + 1 < pcm.length; i += 2) {
      int s = (short) ((pcm[i] & 0xFF) | (pcm[i + 1] << 8));
      int scaled = (int) Math.round(s * gain);
      if (scaled > 32767) {
        scaled = 32767;
      } else if (scaled < -32768) {
        scaled = -32768;
      }
      out[i] = (byte) (scaled & 0xFF);
      out[i + 1] = (byte) ((scaled >> 8) & 0xFF);
    }
    if ((pcm.length & 1) == 1) {
      out[pcm.length - 1] = pcm[pcm.length - 1];
    }
    return out;
  }
}
