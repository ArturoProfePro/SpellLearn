package com.spelllearn.mod.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class NetExamCodecTest {
  @Test
  void ieltsOpenExamCarriesProgramLessonIdAndStage() {
    Net.IeltsOpenExam msg =
        new Net.IeltsOpenExam(7, 1, 42, "Schaf", 2, 60, "de", "de-b1-01", "lesson");
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    msg.write(buf);
    Net.IeltsOpenExam decoded = Net.IeltsOpenExam.read(buf);
    assertEquals(7, decoded.examId());
    assertEquals(1, decoded.skillCode());
    assertEquals(42, decoded.mobEntityId());
    assertEquals("Schaf", decoded.mobName());
    assertEquals(2, decoded.tier());
    assertEquals(60, decoded.targetScore());
    assertEquals("de", decoded.program());
    assertEquals("de-b1-01", decoded.lessonId());
    assertEquals("lesson", decoded.stage());
    assertEquals("", decoded.practicePrompt());
  }

  @Test
  void oldConstructorsDefaultToEnglishProgramAndTestStage() {
    Net.IeltsOpenExam msg = new Net.IeltsOpenExam(3, 2, -1, "Practice", 1, 55);
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    msg.write(buf);
    Net.IeltsOpenExam decoded = Net.IeltsOpenExam.read(buf);
    assertEquals("en", decoded.program());
    assertEquals("", decoded.lessonId());
    assertEquals("test", decoded.stage());
    assertEquals("", decoded.practicePrompt());

    Net.IeltsOpenExam germanLegacy =
        new Net.IeltsOpenExam(8, 1, 42, "Schaf", 2, 60, "de", "de-b1-01");
    FriendlyByteBuf legacyBuf = new FriendlyByteBuf(Unpooled.buffer());
    germanLegacy.write(legacyBuf);
    Net.IeltsOpenExam decodedLegacy = Net.IeltsOpenExam.read(legacyBuf);
    assertEquals("de", decodedLegacy.program());
    assertEquals("de-b1-01", decodedLegacy.lessonId());
    assertEquals("test", decodedLegacy.stage());
    assertEquals("", decodedLegacy.practicePrompt());
  }

  @Test
  void ieltsOpenExamCarriesPracticePromptSelector() {
    Net.IeltsOpenExam msg =
        new Net.IeltsOpenExam(9, 3, -1, "Debug Writing · task1", 2, 60, "en", "", "test", "task1");
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    msg.write(buf);
    Net.IeltsOpenExam decoded = Net.IeltsOpenExam.read(buf);
    assertEquals(9, decoded.examId());
    assertEquals(3, decoded.skillCode());
    assertEquals("en", decoded.program());
    assertEquals("test", decoded.stage());
    assertEquals("task1", decoded.practicePrompt());
  }
}
