package com.spelllearn.mod.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class NetExamCodecTest {
  @Test
  void ieltsOpenExamCarriesProgramAndLessonId() {
    Net.IeltsOpenExam msg = new Net.IeltsOpenExam(7, 1, 42, "Schaf", 2, 60, "de", "de-b1-01");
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
  }

  @Test
  void oldConstructorDefaultsToEnglishProgram() {
    Net.IeltsOpenExam msg = new Net.IeltsOpenExam(3, 2, -1, "Practice", 1, 55);
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    msg.write(buf);
    Net.IeltsOpenExam decoded = Net.IeltsOpenExam.read(buf);
    assertEquals("en", decoded.program());
    assertEquals("", decoded.lessonId());
    assertEquals("", decoded.practicePrompt());
  }

  @Test
  void ieltsOpenExamCarriesPracticePromptSelector() {
    Net.IeltsOpenExam msg =
        new Net.IeltsOpenExam(9, 3, -1, "Debug Writing · task1", 2, 60, "en", "", "task1");
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    msg.write(buf);
    Net.IeltsOpenExam decoded = Net.IeltsOpenExam.read(buf);
    assertEquals(9, decoded.examId());
    assertEquals(3, decoded.skillCode());
    assertEquals("en", decoded.program());
    assertEquals("task1", decoded.practicePrompt());
  }
}
