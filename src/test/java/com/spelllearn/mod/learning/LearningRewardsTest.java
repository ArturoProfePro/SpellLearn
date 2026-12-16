package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.spelllearn.mod.learning.core.LearningRewards;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LearningRewardsTest {
  @Test
  void expandsKnownPlaceholders() {
    List<String> commands =
        LearningRewards.expand(
            List.of("puffish_skills points add {player} {track} 1"),
            Map.of("player", "Dev", "track", "en"));
    assertEquals(List.of("puffish_skills points add Dev en 1"), commands);
  }

  @Test
  void splitsEmbeddedLinesAndSkipsCommentsAndBlanks() {
    List<String> commands =
        LearningRewards.expand(
            List.of(
                "# comment about rewards\n"
                    + "say {player} mastered {word_text}\n"
                    + "\n"
                    + "  puffish_skills points add {player} {track} 1  ",
                "   ",
                "scoreboard players add {player} learning 1"),
            Map.of("player", "Artur", "track", "de", "word_text", "Straße"));
    assertEquals(
        List.of(
            "say Artur mastered Straße",
            "puffish_skills points add Artur de 1",
            "scoreboard players add Artur learning 1"),
        commands);
  }

  @Test
  void leavesUnknownTokensAndHandlesSpecialCharacters() {
    assertEquals(
        "say $1 {missing} слово",
        LearningRewards.substitute(
            "say {player} {missing} {word}", Map.of("player", "$1", "word", "слово")));
  }

  @Test
  void emptyOrNullInputProducesNoCommands() {
    assertTrue(LearningRewards.expand(null, Map.of()).isEmpty());
    assertTrue(LearningRewards.expand(List.of(), Map.of()).isEmpty());
    assertTrue(LearningRewards.expand(List.of("", "  \n# only comment"), Map.of()).isEmpty());
  }

  @Test
  void supportsExamContextPlaceholders() {
    Map<String, String> values = new HashMap<>();
    values.put("player", "Dev");
    values.put("track", "en");
    values.put("sessions", "2");
    values.put("exam_points", "4");
    values.put("mistakes", "5");
    values.put("streak", "3");
    values.put("daily_goal", "8");
    assertEquals(
        List.of(
            "puffish_skills points add Dev en 4",
            "ftbquests change_progress Dev complete 1",
            "say Dev streak 3 / 8"),
        LearningRewards.expand(
            List.of(
                "puffish_skills points add {player} {track} {exam_points}\n"
                    + "ftbquests change_progress {player} complete 1",
                "say {player} streak {streak} / {daily_goal}"),
            values));
  }
}
