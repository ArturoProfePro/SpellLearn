package com.spelllearn.mod.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class IeltsTtsPlayerTest {
  @Test
  void splitsLongTextIntoGoogleSizedChunksWithoutLosingWords() {
    String shortText = "What is your favourite meal of the day?";
    assertEquals(List.of(shortText), IeltsTtsPlayer.splitGoogleTextChunks(shortText));

    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < 12; i++) {
      sb.append("This is sentence number ")
          .append(i)
          .append(" about city transport and education. ");
    }
    String longText = sb.toString().strip();
    List<String> chunks = IeltsTtsPlayer.splitGoogleTextChunks(longText);
    assertTrue(chunks.size() > 1);
    for (String chunk : chunks) {
      assertFalse(chunk.isBlank());
      assertTrue(chunk.length() <= 180, "chunk too long: " + chunk.length());
    }
    assertEquals(longText, String.join(" ", chunks));
    assertTrue(IeltsTtsPlayer.splitGoogleTextChunks(null).isEmpty());
    assertTrue(IeltsTtsPlayer.splitGoogleTextChunks("   ").isEmpty());
  }

  @Test
  void buildsGoogleTranslateTtsUrisForExaminerVoices() {
    URI en = IeltsTtsPlayer.googleTtsUri("en", "co.uk", "Hello examiner!");
    assertEquals("https", en.getScheme());
    assertEquals("translate.google.co.uk", en.getHost());
    assertEquals("/translate_tts", en.getPath());
    String query = en.getRawQuery();
    assertTrue(query.contains("client=tw-ob"));
    assertTrue(query.contains("tl=en"));
    assertTrue(query.contains("q=Hello%20examiner%21"));

    URI ru = IeltsTtsPlayer.googleTtsUri("ru", "ru", "Правильно сказать");
    assertEquals("translate.google.ru", ru.getHost());
    String decoded = URLDecoder.decode(ru.getRawQuery(), StandardCharsets.UTF_8);
    assertTrue(decoded.contains("tl=ru"));
    assertTrue(decoded.contains("q=Правильно сказать"));
  }
}
