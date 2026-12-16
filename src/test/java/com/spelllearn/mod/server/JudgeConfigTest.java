package com.spelllearn.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JudgeConfigTest {

  private String oldUrl;
  private String oldOpenCodeKey;
  private String oldOpenCodeModel;

  @BeforeEach
  void remember() {
    oldUrl = JudgeConfig.customUrl;
    oldOpenCodeKey = JudgeConfig.opencodeKey;
    oldOpenCodeModel = JudgeConfig.opencodeModel;
  }

  @AfterEach
  void restore() {
    JudgeConfig.customUrl = oldUrl;
    JudgeConfig.opencodeKey = oldOpenCodeKey;
    JudgeConfig.opencodeModel = oldOpenCodeModel;
  }

  @Test
  void detectsOpenCodeInferenceGateway() {
    JudgeConfig.customUrl = JudgeConfig.OPENCODE_URL;

    assertTrue(JudgeConfig.opencode());
    assertEquals("https://opencode.ai/inference/go/openai/v1", JudgeConfig.OPENCODE_URL);
  }

  @Test
  void doesNotTreatOtherApisAsOpenCode() {
    JudgeConfig.customUrl = "https://api.groq.com/openai/v1";

    assertFalse(JudgeConfig.opencode());
  }

  @Test
  void openCodeKeyEnablesFastAndAccurateJudges() {
    JudgeConfig.opencodeKey = "oc_sk_test";
    JudgeConfig.opencodeModel = "mimo-v2.6-flash";

    assertTrue(JudgeConfig.ready("fast"));
    assertTrue(JudgeConfig.ready("accurate"));
    assertTrue(JudgeConfig.groq("fast"));
    assertTrue(JudgeConfig.groq("accurate"));
    assertEquals("mimo-v2.6-flash", JudgeConfig.model("fast"));
    assertEquals("mimo-v2.6-flash", JudgeConfig.model("accurate"));
  }
}
