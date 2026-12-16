package com.spelllearn.mod.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RoundTest {

  private static BeatInfo beat() {
    return new BeatInfo("test", "Test", "test.ogg", 120.0, 0.0, 4, 1, 1, Double.NaN);
  }

  @Test
  void beatMathUsesBpm() {
    BeatInfo beat = beat();
    assertEquals(0.5, beat.beatLength(), 1e-9);
    assertEquals(2.0, beat.barLength(), 1e-9);
    assertEquals(1.5, beat.beatTime(3), 1e-9);
    assertEquals(3.0, beat.beatAt(1.5), 1e-9);
  }

  @Test
  void lineLookupUsesCurrentBeat() {
    Round round = new Round(beat(), 0.75);
    round.add("one", 0.0);
    round.add("two", 4.0);

    assertEquals(0, round.lineAt(0.0));
    assertEquals(0, round.lineAt(3.9));
    assertEquals(1, round.lineAt(5.0));
    assertEquals(-1, round.lineAt(8.0));
    assertEquals(List.of("one", "two"), round.vocabulary());
  }

  @Test
  void perfectWordScoresAndIsRecordedOnce() {
    Round round = new Round(beat(), 0.75);
    Round.Line line = round.add("One!", 0.0);

    Round.Line graded = round.onWord("one", 1.5);

    assertNotNull(graded);
    assertEquals(Round.Grade.PERFECT, graded.grade);
    assertEquals(0.0, graded.errorMs, 1e-6);
    assertEquals(List.of("one"), line.heard);
    assertEquals(1.0, round.accuracy(), 1e-9);
    assertEquals(300, round.score());
    assertTrue(round.done());
  }

  @Test
  void lateWordOutsideWindowMisses() {
    Round round = new Round(beat(), 0.75);
    Round.Line line = round.add("one", 0.0);

    assertNull(round.onWord("one", 5.0));
    assertEquals(Round.Grade.NONE, line.grade);
  }

  @Test
  void expiryMarksUnfinishedLineAsMiss() {
    Round round = new Round(beat(), 0.75);
    Round.Line line = round.add("one", 0.0);

    round.expire(3.2);

    assertEquals(Round.Grade.MISS, line.grade);
    assertTrue(round.done());
    assertEquals(0.0, round.accuracy(), 1e-9);
  }

  @Test
  void voiceCapLowersGradeWhenMostlySilent() {
    Round.Line line = roundLine();
    line.grade = Round.Grade.PERFECT;
    line.frames = 10;
    line.voiced = 0;

    Round.capByVoice(line);

    assertEquals(Round.Grade.OK, line.grade);
  }

  @Test
  void temperatureScoreMatchesGrades() {
    assertEquals(30, Round.degrees(0.0));
    assertEquals(-60, Round.degrees(1.0));
    assertEquals(-1.0, Round.chill(0.0), 1e-9);
    assertEquals(1.5625, Round.chill(1.0), 1e-9);
  }

  @Test
  void randomRoundsHaveRequestedShape() {
    List<List<String>> rounds =
        RhymeBank.forRounds(
            "ru", 1, 0, 3, 4, false, true, new Random(42), new java.util.ArrayList<>());

    assertEquals(3, rounds.size());
    for (List<String> round : rounds) {
      assertEquals(4, round.size());
      assertFalse(round.get(0).isBlank());
    }
  }

  private static Round.Line roundLine() {
    Round round = new Round(beat(), 0.75);
    return round.add("one", 0.0);
  }
}
