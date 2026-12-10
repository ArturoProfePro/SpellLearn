package com.freestyle.mod.voice;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WavTest {

  @TempDir Path dir;

  @Test
  void writesCanonicalPcmHeaderAndData() throws Exception {
    byte[] pcm = new byte[] {1, 2, 3, 4, 5, 6};
    Path file = dir.resolve("take.wav");

    Wav.write(file, pcm);

    byte[] bytes = Files.readAllBytes(file);
    ByteBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    assertEquals("RIFF", new String(bytes, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));
    assertEquals(36 + pcm.length, b.getInt(4));
    assertEquals("WAVE", new String(bytes, 8, 4, java.nio.charset.StandardCharsets.US_ASCII));
    assertEquals(1, b.getShort(22));
    assertEquals(16000, b.getInt(24));
    assertEquals(32000, b.getInt(28));
    assertEquals(2, b.getShort(32));
    assertEquals(16, b.getShort(34));
    assertEquals(pcm.length, b.getInt(40));
    assertArrayEquals(pcm, java.util.Arrays.copyOfRange(bytes, 44, bytes.length));
  }
}
