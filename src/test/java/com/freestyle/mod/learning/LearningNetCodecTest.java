package com.freestyle.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.freestyle.mod.learning.net.LearningNet;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

class LearningNetCodecTest {
  @Test
  void trackViewRoundTripsThroughMinecraftBuffer() {
    LearningNet.TrackView view =
        new LearningNet.TrackView(
            "en", "English", "en", "en-01", "окружающая среда", "prospect", 4);
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    view.write(buf);
    LearningNet.TrackView decoded = LearningNet.TrackView.read(buf);

    assertEquals(view.track(), decoded.track());
    assertEquals(view.title(), decoded.title());
    assertEquals(view.language(), decoded.language());
    assertEquals(view.wordId(), decoded.wordId());
    assertEquals(view.prompt(), decoded.prompt());
    assertEquals(view.spell(), decoded.spell());
    assertEquals(view.charges(), decoded.charges());
  }

  @Test
  void feedbackRoundTripsThroughMinecraftBuffer() {
    LearningNet.Feedback feedback =
        new LearningNet.Feedback(
            "de", true, "Apfel", "Der Apfel ist rot.", "Correct", 5, true, "haste");
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    feedback.write(buf);
    LearningNet.Feedback decoded = LearningNet.Feedback.read(buf);

    assertEquals(feedback.track(), decoded.track());
    assertEquals(feedback.success(), decoded.success());
    assertEquals(feedback.expected(), decoded.expected());
    assertEquals(feedback.example(), decoded.example());
    assertEquals(feedback.charges(), decoded.charges());
    assertEquals(feedback.cast(), decoded.cast());
    assertEquals(feedback.spell(), decoded.spell());
  }
}
