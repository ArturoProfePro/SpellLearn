package com.spelllearn.mod.voice;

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

  @Test
  void trimSilenceKeepsSmallPadAndReturnsStartOffset() {
    byte[] pcm = new byte[Wav.BYTES_PER_SECOND];
    int firstVoiced = Wav.BYTES_PER_SECOND * 4 / 10;
    int lastVoiced = Wav.BYTES_PER_SECOND * 6 / 10;

    Wav.Trim trim = Wav.trimSilence(pcm, firstVoiced, lastVoiced);

    assertEquals(firstVoiced - 9600, trim.fromByte());
    assertEquals(lastVoiced + 9600 - trim.fromByte(), trim.pcm().length);
  }

  @Test
  void trimSilenceLeavesUnvoicedOrTinyTakesAlone() {
    byte[] pcm = new byte[4000];

    assertArrayEquals(pcm, Wav.trimSilence(pcm, -1, -1).pcm());
    assertArrayEquals(pcm, Wav.trimSilence(pcm, 100, 200).pcm());
  }

  @Test
  void normalizePcmBoostsQuietSpeechAndIgnoresNearSilence() {
    byte[] quiet = new byte[4];
    ByteBuffer.wrap(quiet)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putShort((short) 2000)
        .putShort((short) -1000);
    byte[] boosted = Wav.normalizePcm(quiet);
    ByteBuffer bb = ByteBuffer.wrap(boosted).order(ByteOrder.LITTLE_ENDIAN);
    assertEquals(16000, bb.getShort(0));
    assertEquals(-8000, bb.getShort(2));

    byte[] silence = new byte[4];
    ByteBuffer.wrap(silence)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putShort((short) 50)
        .putShort((short) -40);
    assertArrayEquals(silence, Wav.normalizePcm(silence));
  }
}
