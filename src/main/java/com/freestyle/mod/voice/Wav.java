package com.freestyle.mod.voice;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes raw 16-bit PCM as a canonical little-endian WAV file. */
public final class Wav {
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
}
