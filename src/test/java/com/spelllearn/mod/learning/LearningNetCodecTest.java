package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.spelllearn.mod.learning.net.LearningNet;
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
            2,
            160,
            1,
            8);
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
    assertEquals(160, decoded.packWords());
    assertEquals(1, decoded.batch());
    assertEquals(8, decoded.batchCount());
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
            "both",
            true,
            java.util.Map.of("haste", 2, "fireball", 3),
            java.util.Map.of("burning_dash", "de-09", "haste", "de-01", "fireball", "de-02"),
            5);
    FriendlyByteBuf syncBuf = new FriendlyByteBuf(Unpooled.buffer());
    sync.write(syncBuf);
    LearningNet.Sync decodedSync = LearningNet.Sync.read(syncBuf);
    assertEquals("de", decodedSync.activeTrack());
    assertEquals("both", decodedSync.race());
    assertEquals(2, decodedSync.tracks().size());
    assertEquals("en-01", decodedSync.tracks().get(0).wordId());
    assertEquals(true, decodedSync.debug());
    assertEquals(2, decodedSync.spellLevels().get("haste"));
    assertEquals(3, decodedSync.spellLevels().get("fireball"));
    assertEquals(5, decodedSync.progressPoints());
    assertEquals("de-09", decodedSync.spellBindings().get("burning_dash"));
    assertEquals("de-01", decodedSync.spellBindings().get("haste"));
    assertEquals("de-02", decodedSync.spellBindings().get("fireball"));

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

    LearningNet.BestiaryEntry bestiaryEntry =
        new LearningNet.BestiaryEntry("minecraft:zombie", 2, 1, 3, true);
    assertEquals(2, bestiaryEntry.remaining());
    assertEquals(false, bestiaryEntry.mastered());
    assertEquals(0, new LearningNet.BestiaryEntry("x:boss", 5, 9, 1, true).remaining());
    LearningNet.BestiaryResponse bestiary =
        new LearningNet.BestiaryResponse(
            java.util.List.of(
                bestiaryEntry, new LearningNet.BestiaryEntry("mod:frog", 1, 5, 5, false)));
    FriendlyByteBuf bestiaryBuf = new FriendlyByteBuf(Unpooled.buffer());
    bestiary.write(bestiaryBuf);
    LearningNet.BestiaryResponse decodedBestiary = LearningNet.BestiaryResponse.read(bestiaryBuf);
    assertEquals(2, decodedBestiary.entries().size());
    assertEquals("minecraft:zombie", decodedBestiary.entries().get(0).mobId());
    assertEquals(2, decodedBestiary.entries().get(0).tier());
    assertEquals(1, decodedBestiary.entries().get(0).wins());
    assertEquals(3, decodedBestiary.entries().get(0).required());
    assertEquals(true, decodedBestiary.entries().get(0).hostile());
    assertEquals(2, decodedBestiary.entries().get(0).remaining());
    assertEquals(true, decodedBestiary.entries().get(1).mastered());
    LearningNet.BestiaryRequest bestiaryRequest = new LearningNet.BestiaryRequest();
    FriendlyByteBuf bestiaryRequestBuf = new FriendlyByteBuf(Unpooled.buffer());
    bestiaryRequest.write(bestiaryRequestBuf);
    assertEquals(true, LearningNet.BestiaryRequest.read(bestiaryRequestBuf) != null);

    LearningNet.ChooseRace chooseRace = new LearningNet.ChooseRace("en");
    FriendlyByteBuf chooseRaceBuf = new FriendlyByteBuf(Unpooled.buffer());
    chooseRace.write(chooseRaceBuf);
    assertEquals("en", LearningNet.ChooseRace.read(chooseRaceBuf).race());

    LearningNet.SetDebug setDebug = new LearningNet.SetDebug(true);
    FriendlyByteBuf debugBuf = new FriendlyByteBuf(Unpooled.buffer());
    setDebug.write(debugBuf);
    assertEquals(true, LearningNet.SetDebug.read(debugBuf).enabled());

    LearningNet.Arena arena = new LearningNet.Arena();
    FriendlyByteBuf arenaBuf = new FriendlyByteBuf(Unpooled.buffer());
    arena.write(arenaBuf);
    assertEquals(true, LearningNet.Arena.read(arenaBuf) != null);

    LearningNet.SyncRequest syncRequest = new LearningNet.SyncRequest();
    FriendlyByteBuf syncRequestBuf = new FriendlyByteBuf(Unpooled.buffer());
    syncRequest.write(syncRequestBuf);
    assertEquals(true, LearningNet.SyncRequest.read(syncRequestBuf) != null);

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
            java.util.Map.of("burning_dash", 1),
            java.util.Map.of("burning_dash", "en-05"),
            3,
            java.util.Set.of("de-b1-01", "de-b2-09"));
    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
    sync.write(buf);
    LearningNet.Sync decoded = LearningNet.Sync.read(buf);
    assertEquals(java.util.Set.of("de-b1-01", "de-b2-09"), decoded.courseDone());
    assertEquals("en-05", decoded.spellBindings().get("burning_dash"));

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
