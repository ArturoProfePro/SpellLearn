package com.freestyle.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GroqTest {

  private String oldUrl;
  private String oldModel;
  private String oldAudio;
  private String oldOpenCodeKey;
  private String oldOpenCodeModel;

  @BeforeEach
  void remember() {
    oldUrl = JudgeConfig.customUrl;
    oldModel = JudgeConfig.customModel;
    oldAudio = JudgeConfig.customAudio;
    oldOpenCodeKey = JudgeConfig.opencodeKey;
    oldOpenCodeModel = JudgeConfig.opencodeModel;
  }

  @AfterEach
  void restore() {
    JudgeConfig.customUrl = oldUrl;
    JudgeConfig.customModel = oldModel;
    JudgeConfig.customAudio = oldAudio;
    JudgeConfig.opencodeKey = oldOpenCodeKey;
    JudgeConfig.opencodeModel = oldOpenCodeModel;
  }

  @Test
  void openCodeAlwaysUsesChatAudioPath() {
    JudgeConfig.customUrl = JudgeConfig.OPENCODE_URL;
    JudgeConfig.customModel = "mimo-v2.6-flash";
    JudgeConfig.customAudio = "whisper";

    assertEquals("opencode", Groq.provider());
    assertEquals("-", Groq.whisper());
  }

  @Test
  void dedicatedOpenCodeKeyUsesOpenCodeDefaults() {
    JudgeConfig.customUrl = "";
    JudgeConfig.opencodeKey = "oc_sk_test";
    JudgeConfig.opencodeModel = "mimo-v2.6-pro";

    assertEquals("opencode", Groq.provider());
    assertEquals("mimo-v2.6-pro", Groq.model());
    assertEquals("deepseek-v4.1-flash", Groq.textModel());
    assertEquals("-", Groq.whisper());
  }
}
