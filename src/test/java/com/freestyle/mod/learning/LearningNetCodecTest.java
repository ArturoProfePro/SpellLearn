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
            "de",
            "Deutsch",
            "de",
            "de-01",
            "яблоко",
            "haste",
            4,
            java.util.List.of("de-artikel", "de-faelle"),
            2_500L,
            20,
            5,
            3,
            4,
            8,
            2);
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
    assertEquals(java.util.List.of("de-artikel", "de-faelle"), decoded.theoryDone());
    assertEquals(2_500L, decoded.cooldownRemainingMs());
    assertEquals(20, decoded.totalWords());
    assertEquals(5, decoded.mastered());
    assertEquals(3, decoded.due());
    assertEquals(4, decoded.dailyCorrect());
    assertEquals(8, decoded.dailyGoal());
    assertEquals(2, decoded.dayStreak());
  }

  @Test
  void syncAndClientToServerPacketsRoundTrip() {
    LearningNet.TrackView en =
        new LearningNet.TrackView(
            "en", "English", "en", "en-01", "окружающая среда", "prospect", 4);
    LearningNet.TrackView de =
        new LearningNet.TrackView("de", "Deutsch", "de", "de-01", "яблоко", "haste", 2);
    LearningNet.Sync sync =
        new LearningNet.Sync(
            java.util.List.of(en, de),
            "de",
            true,
            java.util.Map.of("haste", 2),
            "haste",
            "prospect",
            5,
            "de",
            "prospect",
            1,
            3,
            java.util.Map.of("dash", "de-09", "haste", "de-01", "prospect", "de-02"));
    FriendlyByteBuf syncBuf = new FriendlyByteBuf(Unpooled.buffer());
    sync.write(syncBuf);
    LearningNet.Sync decodedSync = LearningNet.Sync.read(syncBuf);
    assertEquals("de", decodedSync.activeTrack());
    assertEquals(2, decodedSync.tracks().size());
    assertEquals("en-01", decodedSync.tracks().get(0).wordId());
    assertEquals(true, decodedSync.debug());
    assertEquals(2, decodedSync.spellLevels().get("haste"));
    assertEquals("haste", decodedSync.starterSpell());
    assertEquals("prospect", decodedSync.equippedSpell());
    assertEquals(5, decodedSync.progressPoints());
    assertEquals("de", decodedSync.trialTrack());
    assertEquals("prospect", decodedSync.trialSpell());
    assertEquals(1, decodedSync.trialSuccesses());
    assertEquals(3, decodedSync.trialRequired());
    assertEquals("de-09", decodedSync.spellBindings().get("dash"));
    assertEquals("de-01", decodedSync.spellBindings().get("haste"));
    assertEquals("de-02", decodedSync.spellBindings().get("prospect"));

    LearningNet.Attempt attempt = new LearningNet.Attempt("en", "en-01", "environment", 1);
    FriendlyByteBuf attemptBuf = new FriendlyByteBuf(Unpooled.buffer());
    attempt.write(attemptBuf);
    LearningNet.Attempt decodedAttempt = LearningNet.Attempt.read(attemptBuf);
    assertEquals("en", decodedAttempt.track());
    assertEquals("environment", decodedAttempt.answer());
    assertEquals(1, decodedAttempt.source());

    LearningNet.Cast cast = new LearningNet.Cast("de");
    FriendlyByteBuf castBuf = new FriendlyByteBuf(Unpooled.buffer());
    cast.write(castBuf);
    assertEquals("de", LearningNet.Cast.read(castBuf).track());

    LearningNet.SetTrack setTrack = new LearningNet.SetTrack("en");
    FriendlyByteBuf setTrackBuf = new FriendlyByteBuf(Unpooled.buffer());
    setTrack.write(setTrackBuf);
    assertEquals("en", LearningNet.SetTrack.read(setTrackBuf).track());

    LearningNet.SetDebug setDebug = new LearningNet.SetDebug(true);
    FriendlyByteBuf debugBuf = new FriendlyByteBuf(Unpooled.buffer());
    setDebug.write(debugBuf);
    assertEquals(true, LearningNet.SetDebug.read(debugBuf).enabled());

    LearningNet.Arena arena = new LearningNet.Arena();
    FriendlyByteBuf arenaBuf = new FriendlyByteBuf(Unpooled.buffer());
    arena.write(arenaBuf);
    assertEquals(true, LearningNet.Arena.read(arenaBuf) != null);

    LearningNet.SyncIelts syncIelts = new LearningNet.SyncIelts();
    FriendlyByteBuf syncIeltsBuf = new FriendlyByteBuf(Unpooled.buffer());
    syncIelts.write(syncIeltsBuf);
    assertEquals(true, LearningNet.SyncIelts.read(syncIeltsBuf) != null);

    LearningNet.Reset reset = new LearningNet.Reset();
    FriendlyByteBuf resetBuf = new FriendlyByteBuf(Unpooled.buffer());
    reset.write(resetBuf);
    assertEquals(true, LearningNet.Reset.read(resetBuf) != null);

    LearningNet.TheoryProgress theory = new LearningNet.TheoryProgress("de", "de-artikel", true);
    FriendlyByteBuf theoryBuf = new FriendlyByteBuf(Unpooled.buffer());
    theory.write(theoryBuf);
    LearningNet.TheoryProgress decodedTheory = LearningNet.TheoryProgress.read(theoryBuf);
    assertEquals("de", decodedTheory.track());
    assertEquals("de-artikel", decodedTheory.nodeId());
    assertEquals(true, decodedTheory.completed());

    LearningNet.SetProgram program = new LearningNet.SetProgram("both");
    FriendlyByteBuf programBuf = new FriendlyByteBuf(Unpooled.buffer());
    program.write(programBuf);
    assertEquals("both", LearningNet.SetProgram.read(programBuf).program());

    LearningNet.Practice practice = new LearningNet.Practice("de", "de-07");
    FriendlyByteBuf practiceBuf = new FriendlyByteBuf(Unpooled.buffer());
    practice.write(practiceBuf);
    LearningNet.Practice decodedPractice = LearningNet.Practice.read(practiceBuf);
    assertEquals("de", decodedPractice.track());
    assertEquals("de-07", decodedPractice.wordId());

    LearningNet.ChooseSpell choose = new LearningNet.ChooseSpell("prospect");
    FriendlyByteBuf chooseBuf = new FriendlyByteBuf(Unpooled.buffer());
    choose.write(chooseBuf);
    assertEquals("prospect", LearningNet.ChooseSpell.read(chooseBuf).spellId());

    LearningNet.StartSkillTest test = new LearningNet.StartSkillTest("dash");
    FriendlyByteBuf testBuf = new FriendlyByteBuf(Unpooled.buffer());
    test.write(testBuf);
    assertEquals("dash", LearningNet.StartSkillTest.read(testBuf).spellId());

    LearningNet.CancelSkillTest cancelTest = new LearningNet.CancelSkillTest();
    FriendlyByteBuf cancelTestBuf = new FriendlyByteBuf(Unpooled.buffer());
    cancelTest.write(cancelTestBuf);
    assertEquals(true, LearningNet.CancelSkillTest.read(cancelTestBuf) != null);

    LearningNet.EquipSpell equip = new LearningNet.EquipSpell("haste");
    FriendlyByteBuf equipBuf = new FriendlyByteBuf(Unpooled.buffer());
    equip.write(equipBuf);
    assertEquals("haste", LearningNet.EquipSpell.read(equipBuf).spellId());
  }

  @Test
  void syncCourseDoneAndCourseProgressRoundTrip() {
    LearningNet.TrackView en =
        new LearningNet.TrackView(
            "en", "English", "en", "en-01", "окружающая среда", "prospect", 4);
    LearningNet.Sync sync =
        new LearningNet.Sync(
            java.util.List.of(en),
            "en",
            false,
            java.util.Map.of("dash", 1),
            "dash",
            "dash",
            3,
            "",
            "",
            0,
            0,
            java.util.Map.of("dash", "en-05"),
            java.util.Set.of("de-b1-01", "de-b2-09"));
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    sync.write(buf);
    LearningNet.Sync decoded = LearningNet.Sync.read(buf);
    assertEquals(java.util.Set.of("de-b1-01", "de-b2-09"), decoded.courseDone());
    assertEquals("en-05", decoded.spellBindings().get("dash"));

    LearningNet.CourseProgress progress = new LearningNet.CourseProgress("de-b1-01", true);
    FriendlyByteBuf progressBuf = new FriendlyByteBuf(Unpooled.buffer());
    progress.write(progressBuf);
    LearningNet.CourseProgress decodedProgress = LearningNet.CourseProgress.read(progressBuf);
    assertEquals("de-b1-01", decodedProgress.lessonId());
    assertEquals(true, decodedProgress.completed());
  }

  @Test
  void voiceCastRoundTripsThroughMinecraftBuffer() {
    LearningNet.VoiceCast msg = new LearningNet.VoiceCast("en", "environment");
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    msg.write(buf);
    LearningNet.VoiceCast decoded = LearningNet.VoiceCast.read(buf);
    assertEquals("en", decoded.track());
    assertEquals("environment", decoded.answer());
  }

  @Test
  void examHistoryRoundTripsThroughMinecraftBuffer() {
    LearningNet.ExamRecord de =
        new LearningNet.ExamRecord(
            "2026-12-15 10:20:30", "Artur", "de", "Lesen", "de-b1-01", 80, 60, true, "Hexe");
    LearningNet.ExamRecord en =
        new LearningNet.ExamRecord(
            "2026-12-15 10:25:00", "Artur", "en", "Reading", "Passage 1", 65, 60, true, "Zombie");
    LearningNet.ExamHistoryResponse response =
        new LearningNet.ExamHistoryResponse(java.util.List.of(de, en));
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    response.write(buf);
    LearningNet.ExamHistoryResponse decoded = LearningNet.ExamHistoryResponse.read(buf);
    assertEquals(2, decoded.records().size());
    assertEquals("de", decoded.records().get(0).program());
    assertEquals("Lesen", decoded.records().get(0).skill());
    assertEquals(80, decoded.records().get(0).score());
    assertEquals("en", decoded.records().get(1).program());
    assertEquals(65, decoded.records().get(1).score());

    LearningNet.ExamHistoryRequest request = new LearningNet.ExamHistoryRequest();
    FriendlyByteBuf requestBuf = new FriendlyByteBuf(Unpooled.buffer());
    request.write(requestBuf);
    assertEquals(true, LearningNet.ExamHistoryRequest.read(requestBuf) != null);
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
