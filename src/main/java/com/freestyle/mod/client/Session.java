package com.freestyle.mod.client;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.audio.BeatPlayer;
import com.freestyle.mod.audio.IeltsTtsPlayer;
import com.freestyle.mod.battle.BattlePlan;
import com.freestyle.mod.battle.BeatInfo;
import com.freestyle.mod.battle.IeltsBank;
import com.freestyle.mod.battle.IeltsFluencyAnalyzer;
import com.freestyle.mod.battle.IeltsMistakeTracker;
import com.freestyle.mod.battle.IeltsSpeakingPacing;
import com.freestyle.mod.battle.Layer;
import com.freestyle.mod.battle.PvpResult;
import com.freestyle.mod.battle.Round;
import com.freestyle.mod.net.Net;
import com.freestyle.mod.server.AiJudge;
import com.freestyle.mod.voice.Mic;
import com.freestyle.mod.voice.Voice;
import com.freestyle.mod.voice.Wav;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.fml.loading.FMLPaths;

public final class Session {
  public static final int CALIBRATE_BEATS = 16;
  private static final long RESULT_NANOS = 4500000000L;
  private static final long RESULT_JUDGE_NANOS = 9000000000L;
  private static final long MIN_SUSPENSE_MS = 3000L;
  private static final long JUDGING_NANOS = 8000000000L;
  private static final long VERDICT_FLIGHT_MS = 900L;
  private static final double SILENCE_SECONDS = 0.5;
  private static final double RAP_AHEAD = 0.2;
  private static Session current;
  public final Session.Mode mode;
  public final BeatInfo beat;
  public final Round round;
  public final int countInBeats;
  public BattlePlan plan;
  public final List<Session.MobLine> mobLines = new ArrayList<>();
  public final double sim;
  private final double joinAt;
  private final long createdNanos = System.nanoTime();
  public Session.Phase phase = Session.Phase.PLAY;
  public boolean won;
  public float finalAccuracy;
  private long phaseSince;
  private int rapLine = -1;
  private int rapSched;
  private int rapNext;
  private int[] rapHits;
  private final RandomSource random = RandomSource.create();
  private SoundInstance lastSyllable;
  public String mobLine = "";
  private String loggedTurn = "";
  private BeatPlayer player;
  private TargetDataLine line;
  private Voice.Recognizer recognizer;
  private Thread micThread;
  private volatile boolean alive;
  private final ConcurrentLinkedQueue<Object> events = new ConcurrentLinkedQueue<>();
  private final ByteArrayOutputStream recording = new ByteArrayOutputStream();
  private boolean recordingSaved;
  private int[] lineStarts;
  private long voicedSamples;
  private int firstVoicedByte = -1;
  private int lastVoicedByte = -1;
  public boolean judging;
  public AiJudge.Verdict verdict;
  public boolean judgeFailed;
  public String judgeError = "";
  public volatile long judgeSince;
  public long verdictAt;
  public float rhythm;
  private volatile double micOffset = 1.0 / 0.0;
  public volatile float level;
  public String lastHeard = "";
  private final List<Double> onsets = new ArrayList<>();
  public final boolean ai;
  public float mobAccuracy;
  volatile long freezeAt;
  private Set<String> seenPartial = new HashSet<>();
  private static final long PVP_RHYTHM_NANOS = 20000000000L;
  private static final long PVP_WAIT_NANOS = 140000000000L;
  private static final long AI_WAIT_NANOS = 100000000000L;
  private static final int PVP_AUDIO_MAX = 640000;
  private static final int AUDIO_MAX = 5760000;
  public List<AiJudge.LineVerdict> rivalHeard = List.of();
  public String rivalTranscript = "";
  private byte[] lastSentPcm;
  boolean awaitingReview;
  private final IeltsTtsPlayer questionTts = new IeltsTtsPlayer();
  private int spokenIeltsRound = -1;
  private volatile int ieltsRound;
  private volatile boolean ieltsPrep = true;
  private volatile boolean ieltsWaitingTts;
  private volatile long ieltsTtsWaitStartNanos;
  private volatile long ieltsPhaseStartNanos;
  private final List<Double> ieltsTurnDurations = new ArrayList<>();
  private boolean ieltsCueSweetPlayed;
  private boolean ieltsCueOverPlayed;

  private Session(
      Session.Mode mode,
      BeatInfo beat,
      Round round,
      int countInBeats,
      BattlePlan plan,
      double sim) {
    this(mode, beat, round, countInBeats, plan, sim, 0.0);
  }

  private Session(
      Session.Mode mode,
      BeatInfo beat,
      Round round,
      int countInBeats,
      BattlePlan plan,
      double sim,
      double joinAt) {
    this.joinAt = joinAt;
    this.mode = mode;
    this.beat = beat;
    this.round = round;
    this.countInBeats = countInBeats;
    this.plan = plan;
    this.sim = sim;
    this.ai = mode == Session.Mode.BATTLE && plan.ai();
    this.mobAccuracy = plan != null ? plan.threshold() : 0.0F;
  }

  public static Session current() {
    return current;
  }

  public static boolean inBattle() {
    return current != null && current.mode == Session.Mode.BATTLE;
  }

  public static void startRound(BeatInfo beat, List<String> targets) throws Exception {
    Round round = new Round(beat, 0.75);
    int countIn = 2 * beat.beatsPerLine();

    for (int i = 0; i < targets.size(); i++) {
      round.add(targets.get(i), countIn + (double) i * beat.beatsPerLine());
    }

    begin(new Session(Session.Mode.TEST, beat, round, countIn, null, -1.0));
  }

  public static void startCalibration(BeatInfo beat) throws Exception {
    begin(new Session(Session.Mode.CALIBRATE, beat, null, 2 * beat.beatsPerLine(), null, -1.0));
  }

  public static void startBattle(BattlePlan plan, BeatInfo beat, double sim, double joinAt)
      throws Exception {
    int bpl = beat.beatsPerLine();
    Round round = new Round(beat, plan.window());
    boolean ielts = IeltsBank.isIelts(plan);
    round.freeOrder = ielts;
    Session s = new Session(Session.Mode.BATTLE, beat, round, plan.countIn(bpl), plan, sim, joinAt);

    for (int r = 0; r < plan.rounds(); r++) {
      List<String> verse = plan.verses().get(r);

      for (int i = 0; i < verse.size(); i++) {
        ResourceLocation voice =
            new ResourceLocation(
                "freestyle",
                "verse." + plan.verseKey() + "." + plan.verseNumbers().get(r) + "." + (i + 1));
        String alt = Layer.at(plan.alt().verses(), r, i, verse.get(i));
        double mobAt = ielts ? plan.mobStart(r, bpl) : plan.mobStart(r, bpl) + (double) i * bpl;
        s.mobLines.add(
            new Session.MobLine(
                verse.get(i),
                mobAt,
                voice,
                plan.isPvp() ? null : MobRap.of(verse.get(i), bpl),
                alt,
                plan.isPvp() ? null : MobRap.of(alt, bpl).cells()));
      }

      List<String> words = plan.words().get(r);

      for (int i = 0; i < words.size(); i++) {
        round.add(words.get(i), plan.playerStart(r, bpl) + (double) i * bpl);
      }
    }

    s.markPartner();
    begin(s);
  }

  private void markPartner() {
    int per = Math.max(1, this.plan.playerLines());

    for (int i = 0; i < this.round.lines.size(); i++) {
      this.round.lines.get(i).partner = !this.plan.mine(i % per);
    }
  }

  void duoJoin(BattlePlan.Duo duo, BattlePlan plan) {
    if (this.phase == Session.Phase.PLAY
        && !(this.beatPos() >= this.plan.playerStart(0, this.beat.beatsPerLine()))) {
      this.plan = plan;
      int bpl = this.beat.beatsPerLine();
      this.round.lines.clear();

      for (int r = 0; r < plan.rounds(); r++) {
        List<String> words = plan.words().get(r);

        for (int i = 0; i < words.size(); i++) {
          this.round.add(words.get(i), plan.playerStart(r, bpl) + (double) i * bpl);
        }
      }

      this.markPartner();
      this.lineStarts = null;
      FreestyleMod.LOGGER.info(
          "Duo client join id={} partner=\"{}\" seat={} lang={}",
          new Object[] {this.plan.id(), duo.partner(), duo.seat(), this.plan.lang()});
    }
  }

  public boolean partnerAt(double beatPos) {
    int idx = this.round == null ? -1 : this.round.lineAt(beatPos);
    return idx >= 0 && this.round.lines.get(idx).partner;
  }

  int myLines() {
    int n = 0;

    for (Round.Line l : this.round.lines) {
      if (!l.partner) {
        n++;
      }
    }

    return n;
  }

  private static void begin(Session s) throws Exception {
    stopCurrent(false);

    try {
      s.open();
    } catch (Exception e) {
      s.close();
      throw e;
    }

    current = s;
  }

  public static void stopCurrent(boolean report) {
    Session s = current;
    current = null;
    if (s != null) {
      s.close();
      if (s.mode == Session.Mode.BATTLE) {
        if (report && s.phase == Session.Phase.PLAY) {
          ClientBattle.abort(s.plan.id(), "stop");
        }
      } else if (report) {
        s.report();
      }
    }
  }

  private boolean listening() {
    return this.mode != Session.Mode.BATTLE || this.sim < 0.0;
  }

  private void open() throws Exception {
    Minecraft mc = Minecraft.getInstance();
    mc.getMusicManager().stopPlaying();
    if (this.listening()) {
      if (this.round != null && !this.ai) {
        this.recognizer =
            new Voice.Recognizer(
                this.plan != null ? this.plan.lang() : ClientBattle.lang(),
                this.round.vocabulary());
      }

      try {
        this.line = Mic.open(ClientConfig.mic);
      } catch (Exception e) {
        throw new Session.MicUnavailable(e);
      }
    }

    this.player =
        BeatPlayer.load(
            this.beat.resource(),
            () ->
                mc.options.getSoundSourceVolume(SoundSource.MASTER)
                    * mc.options.getSoundSourceVolume(SoundSource.RECORDS)
                    * this.beatGain());
    double shift = this.beat.trackShift(this.countInBeats);
    this.player.align(shift, this.beat.beatTime(this.countInBeats));
    if (this.joinAt > 0.0) {
      double at = this.joinAt + (System.nanoTime() - this.createdNanos) / 1.0E9;
      this.player.startAt(at);
      FreestyleMod.LOGGER.info("Duo client beat from={}s", String.format(Locale.ROOT, "%.3f", at));
    }

    this.player.loopSections(
        this.beat.lineStart(this.countInBeats),
        4.0 * this.beat.barLength(),
        this.beat.barLength(),
        this.beat.bars() > 0
            ? this.beat.firstBeat() + this.beat.bars() * this.beat.barLength()
            : 1.7976931348623157E308);
    FreestyleMod.LOGGER.info(
        "Countin bpm={} bars={} shift={}s",
        new Object[] {
          String.format(Locale.ROOT, "%.1f", this.beat.bpm()),
          this.countInBeats / this.beat.beatsPerLine(),
          String.format(Locale.ROOT, "%.3f", shift)
        });
    this.alive = true;
    this.ieltsPhaseStartNanos = System.nanoTime();
    this.player.start();
    if (this.line != null) {
      this.line.start();
      this.micThread = new Thread(this::micLoop, "Freestyle-Mic");
      this.micThread.setDaemon(true);
      this.micThread.start();
    }
  }

  private double beatGain() {
    long since = this.judgeSince;
    double g = since == 0L ? 1.0 : Math.max(0.0, 1.0 - (System.nanoTime() - since) / 2.5E8);
    long frozen = this.freezeAt;
    if (frozen != 0L) {
      g = Math.min(g, Math.max(0.0, 1.0 - (System.nanoTime() - frozen) / 4.0E8));
    }
    if (this.plan != null && IeltsBank.isIelts(this.plan)) {
      return 0.0;
    }

    return g;
  }

  boolean cold() {
    return this.mode == Session.Mode.BATTLE
        && this.won
        && this.finalAccuracy >= 0.8998999761581421
        && ClientConfig.coldFx;
  }

  float chill() {
    if (this.mode == Session.Mode.BATTLE
        && ClientConfig.coldFx
        && (!this.plan.ai() || !this.judgeFailed)) {
      if (this.won) {
        return Round.chill(this.finalAccuracy);
      } else {
        return !this.plan.isPvp() && (!this.plan.ai() || this.verdict == null)
            ? -1.0F
            : Round.chill(this.mobAccuracy);
      }
    } else {
      return -1.0F;
    }
  }

  boolean frozen() {
    return !this.won && this.chill() >= 0.0F;
  }

  boolean absoluteZero() {
    return this.cold() && this.finalAccuracy >= 0.9799000190734863;
  }

  private void micLoop() {
    int chunk = 320;
    byte[] buf = new byte[320];
    byte[] voskBuf = new byte[3200];
    int voskFill = 0;
    long samples = 0L;
    double noise = 300.0;
    int quiet = 0;

    while (this.alive) {
      int n = this.line.read(buf, 0, 320);
      if (n > 0) {
        long nano = System.nanoTime();
        double chunkStart = (float) samples / 16000.0F;
        samples += n / 2;
        double mt = this.player.timeAt(nano);
        if (mt > 0.05) {
          double cand = mt - (float) samples / 16000.0F;
          if (cand < this.micOffset) {
            this.micOffset = cand;
          }
        }

        double sum = 0.0;

        for (int i = 0; i + 1 < n; i += 2) {
          int s = (short) (buf[i] & 0xFF | buf[i + 1] << 8);
          sum += (double) s * s;
        }

        double rms = Math.sqrt(sum / (n / 2.0));
        noise = rms < noise ? rms : noise * 1.003 + 0.5;
        boolean voiced = rms > Math.max(noise * 2.5, 120.0);
        this.level = (float) Math.min(1.0, rms / 2500.0);
        this.events.add(new Session.VoiceEvent(chunkStart, voiced));
        boolean ieltsMode = IeltsBank.isIelts(this.plan);
        boolean shouldRecord =
            (this.ai || ClientConfig.saveAudio)
                && (ieltsMode
                    ? (this.phase == Session.Phase.PLAY && !this.ieltsPrep)
                    : (this.inPlayerTurn(mt) && this.records(mt)));
        if (shouldRecord) {
          synchronized (this.recording) {
            if (this.lineStarts == null) {
              this.lineStarts = new int[this.round.lines.size()];
              Arrays.fill(this.lineStarts, -1);
            }

            if (ieltsMode) {
              int per = Math.max(1, this.plan.playerLines());
              int li = this.ieltsRound * per;
              if (li >= 0 && li < this.lineStarts.length && this.lineStarts[li] < 0) {
                this.lineStarts[li] = this.recording.size();
              }
            } else {
              int li = this.round.lineAt(this.beat.beatAt(mt));
              if (li >= 0 && !this.round.lines.get(li).partner && this.lineStarts[li] < 0) {
                this.lineStarts[li] = this.recording.size();
              }
            }

            int at = this.recording.size();
            this.recording.write(buf, 0, n);
            if (voiced) {
              this.voicedSamples += n / 2;
              if (this.firstVoicedByte < 0) {
                this.firstVoicedByte = at;
              }
              this.lastVoicedByte = at + n;
            }
          }
        }

        if (voiced) {
          if (quiet >= 8) {
            this.events.add(new Session.OnsetEvent(chunkStart));
          }

          quiet = 0;
        } else {
          quiet++;
        }

        if (this.recognizer != null) {
          System.arraycopy(buf, 0, voskBuf, voskFill, n);
          voskFill += n;
          if (voskFill + 320 > voskBuf.length) {
            this.seenPartial =
                this.acceptWords(this.recognizer.feed(voskBuf, voskFill), this.seenPartial);
            voskFill = 0;
          }
        }
      }
    }

    if (this.recognizer != null) {
      if (voskFill > 0) {
        this.recognizer.feed(voskBuf, voskFill);
      }

      for (Voice.Word w : this.recognizer.flush()) {
        this.events.add(new Session.WordEvent(w.text(), w.start(), false));
      }

      this.recognizer.close();
    }
  }

  private Set<String> acceptWords(List<Voice.Word> words, Set<String> prev) {
    Set<String> now = new HashSet<>();

    for (Voice.Word w : words) {
      if (!w.partial()) {
        this.events.add(new Session.WordEvent(w.text(), w.start(), false));
      } else {
        String key = w.text() + "@" + Math.round(w.start() * 10.0);
        now.add(key);
        if (prev.contains(key)) {
          this.events.add(new Session.WordEvent(w.text(), w.start(), true));
        }
      }
    }

    return now;
  }

  public static void tickCurrent() {
    Session s = current;
    if (s != null) {
      s.tick();
    }
  }

  private double toMusic(double streamTime) {
    return streamTime + this.micOffset - ClientConfig.latencyMs / 1000.0;
  }

  private void tick() {
    this.drain();
    double time = this.player.time();
    double beatPos = this.beat.beatAt(time);
    switch (this.mode) {
      case CALIBRATE:
        if (beatPos > this.countInBeats + 16 + 2 || this.player.finished()) {
          stopCurrent(true);
        }
        break;
      case TEST:
        this.round.expire(time);
        if (beatPos > this.round.endBeat()) {
          stopCurrent(true);
        }
        break;
      case BATTLE:
        this.tickBattle(time, beatPos);
    }
  }

  private void tickBattle(double time, double beatPos) {
    long now = System.nanoTime();
    long judgingLimit =
        this.awaitingReview ? 600_000_000_000L : (this.judging ? 100000000000L : 8000000000L);
    if (this.plan.isPvp()) {
      judgingLimit = !this.ai ? 20000000000L : 140000000000L;
    } else if (this.plan.isDuo() && !this.ai) {
      judgingLimit = 20000000000L;
    }

    if (this.phase == Session.Phase.JUDGING && now - this.phaseSince > judgingLimit) {
      if (this.judging) {
        this.onVerdict(this.plan.id(), null, new IllegalStateException("no answer in time"));
      } else {
        stopCurrent(false);
      }
    } else if (this.phase == Session.Phase.RESULT && now - this.phaseSince > this.resultNanos()) {
      stopCurrent(false);
    } else if (this.phase == Session.Phase.PLAY) {
      if (IeltsBank.isIelts(this.plan)) {
        this.tickIeltsSpeaking(now);
        return;
      }
      this.logTurn(beatPos);
      if (!this.ai) {
        if (this.sim >= 0.0) {
          this.simulate(beatPos);
        } else {
          this.round.expire(time);
        }
      }

      int bpl = this.beat.beatsPerLine();
      double end = this.plan.endBeat(bpl);
      boolean over =
          this.ai
              ? beatPos >= end + 1.0
              : beatPos >= end && (this.round.done() || beatPos > end + 2.0 * bpl);
      if (over) {
        this.phase = Session.Phase.JUDGING;
        this.phaseSince = now;
        if (this.ai && this.plan.isPvp()) {
          FreestyleMod.LOGGER.info("Battle client done pvp judge={}", this.plan.judgeMode());
          this.askJudge();
        } else if (this.ai) {
          FreestyleMod.LOGGER.info("Battle client done judge={}", this.plan.judgeMode());
          this.askJudge();
        } else {
          this.round.missRemaining();
          this.finalAccuracy = (float) this.round.accuracy();
          this.rhythm = this.finalAccuracy;
          FreestyleMod.LOGGER.info(
              "Battle client done accuracy={}",
              String.format(Locale.ROOT, "%.2f", this.finalAccuracy));
          ClientBattle.report(this.plan.id(), this.finalAccuracy, this.mobAccuracy);
        }
      }
    }
  }

  private void tickIeltsSpeaking(long now) {
    IeltsSpeakingPacing.Target target = this.ieltsPacingTarget();
    double elapsed = Math.max(0.0, (now - this.ieltsPhaseStartNanos) / 1.0E9);
    if (this.ieltsPrep) {
      int r = this.ieltsRound;
      if (r != this.spokenIeltsRound && r < this.plan.verses().size()) {
        this.spokenIeltsRound = r;
        String spoken = String.join(" ", this.plan.verses().get(r)).strip();
        if (!spoken.isEmpty()) {
          this.ieltsWaitingTts = true;
          this.ieltsTtsWaitStartNanos = now;
          this.questionTts.speakEnglishAsync(spoken);
        }
        // Pre-synthesize upcoming rounds in the background so Turn 2+ starts instantly (0ms)
        if (r == 0 && this.plan.verses().size() > 1) {
          List<String> upcoming = new ArrayList<>();
          for (int i = 1; i < this.plan.verses().size(); i++) {
            String nextLine = String.join(" ", this.plan.verses().get(i)).strip();
            if (!nextLine.isEmpty()) {
              upcoming.add(nextLine);
            }
          }
          this.questionTts.prefetchEnglishAsync(upcoming);
        }
      }
      if (this.ieltsWaitingTts) {
        double waitSec = Math.max(0.0, (now - this.ieltsTtsWaitStartNanos) / 1.0E9);
        if (this.questionTts.isPreparing() && waitSec < 10.0) {
          // Hold PREPARE countdown until TTS finishes synthesizing and begins speaking
          this.ieltsPhaseStartNanos = now;
          return;
        }
        this.ieltsWaitingTts = false;
        this.ieltsPhaseStartNanos = now;
        return;
      }
      if (elapsed >= target.prepSec()) {
        this.startIeltsSpeakPhase(now);
      }
      return;
    }

    if (!this.ieltsCueSweetPlayed && elapsed >= target.minSec()) {
      this.ieltsCueSweetPlayed = true;
      playCue(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35F, 1.35F);
    }
    if (!this.ieltsCueOverPlayed && elapsed >= target.maxSec()) {
      this.ieltsCueOverPlayed = true;
      playCue(SoundEvents.NOTE_BLOCK_BELL.value(), 0.45F, 0.72F);
    }
    if (elapsed >= target.hardMaxSec()) {
      this.finishIeltsSpeakingTurn(now);
    }
  }

  private void startIeltsSpeakPhase(long now) {
    this.questionTts.stop();
    this.ieltsWaitingTts = false;
    this.ieltsPrep = false;
    this.ieltsPhaseStartNanos = now;
    this.ieltsCueSweetPlayed = false;
    this.ieltsCueOverPlayed = false;
    playCue(SoundEvents.UI_BUTTON_CLICK.value(), 0.3F, 1.25F);
  }

  private void finishIeltsSpeakingTurn(long now) {
    double spokenSec = Math.max(0.1, (now - this.ieltsPhaseStartNanos) / 1.0E9);
    this.ieltsTurnDurations.add(spokenSec);
    int totalRounds = Math.max(1, this.plan.rounds());
    if (this.ieltsRound + 1 < totalRounds) {
      this.ieltsRound++;
      this.ieltsPrep = true;
      this.ieltsPhaseStartNanos = now;
      this.ieltsCueSweetPlayed = false;
      this.ieltsCueOverPlayed = false;
      playCue(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, 1.05F);
      return;
    }

    playCue(SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, 1.4F);
    this.phase = Session.Phase.JUDGING;
    this.phaseSince = now;
    if (this.ai) {
      FreestyleMod.LOGGER.info(
          "IELTS Speaking manual finish rounds={} durations={}s judge={}",
          totalRounds,
          this.ieltsTurnDurations,
          this.plan.judgeMode());
      this.askJudge();
    } else {
      this.round.missRemaining();
      this.finalAccuracy = (float) this.round.accuracy();
      this.rhythm = this.finalAccuracy;
      ClientBattle.report(this.plan.id(), this.finalAccuracy, this.mobAccuracy);
    }
  }

  public static void onIeltsDoneKey() {
    Session s = current;
    if (s == null || s.phase != Session.Phase.PLAY || !IeltsBank.isIelts(s.plan)) {
      return;
    }
    long now = System.nanoTime();
    if (s.ieltsPrep) {
      s.startIeltsSpeakPhase(now);
      return;
    }
    if (s.ieltsPhaseElapsedSec() >= 1.5) {
      s.finishIeltsSpeakingTurn(now);
    }
  }

  int ieltsRoundIndex() {
    return this.ieltsRound;
  }

  boolean ieltsInPrep() {
    return this.ieltsPrep;
  }

  boolean ieltsIsPreparingTts() {
    return this.ieltsPrep && this.ieltsWaitingTts;
  }

  double ieltsPhaseElapsedSec() {
    if (this.ieltsPhaseStartNanos == 0L) {
      return 0.0;
    }
    return Math.max(0.0, (System.nanoTime() - this.ieltsPhaseStartNanos) / 1.0E9);
  }

  IeltsSpeakingPacing.Target ieltsPacingTarget() {
    int tier = this.plan != null ? this.plan.tier() : 1;
    return IeltsSpeakingPacing.forTier(tier);
  }

  IeltsSpeakingPacing.TimingSummary ieltsTimingSummary() {
    int tier = this.plan != null ? this.plan.tier() : 1;
    return IeltsSpeakingPacing.summarize(tier, this.ieltsTurnDurations);
  }

  private static void playCue(SoundEvent sound, float volume, float pitch) {
    Minecraft mc = Minecraft.getInstance();
    if (mc != null && mc.getSoundManager() != null && sound != null) {
      mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
  }

  private boolean inPlayerTurn(double musicTime) {
    double b = this.beat.beatAt(musicTime);
    int bpl = this.beat.beatsPerLine();

    for (int r = 0; r < this.plan.rounds(); r++) {
      double from = this.plan.playerStart(r, bpl);
      if (b >= from && b < from + this.plan.playerLines() * bpl + 1.0) {
        return true;
      }
    }

    return false;
  }

  private boolean records(double musicTime) {
    double b = this.beat.beatAt(musicTime);
    int li = this.round.lineAt(b);
    if (li >= 0 && !this.round.lines.get(li).partner) {
      return true;
    }

    int prev = this.round.lineAt(b - 1.0);
    return prev >= 0 && !this.round.lines.get(prev).partner;
  }

  private void askJudge() {
    Session.Take t = this.take();
    this.judging = true;
    this.judgeSince = System.nanoTime();
    if (!IeltsBank.isIelts(this.plan)) {
      JudgeFx.start(this);
    }
    int id = this.plan.id();
    FreestyleMod.LOGGER.info("AI judge thinking id={}", id);
    List<Float> starts = new ArrayList<>();

    for (float f : t.starts) {
      starts.add(f);
    }

    int parts = Math.max(1, (t.pcm.length + 30000 - 1) / 30000);

    for (int i = 0; i < parts; i++) {
      int from = i * 30000;
      byte[] chunk = Arrays.copyOfRange(t.pcm, from, Math.min(t.pcm.length, from + 30000));
      Net.toServer(new Net.JudgeAudio(id, i, parts, (float) t.voiced, starts, chunk));
    }

    FreestyleMod.LOGGER.info(
        "{} sent bytes={} parts={} voiced={}s id={}",
        new Object[] {
          this.plan.isPvp() ? "PvP audio" : "Judge audio",
          t.pcm.length,
          parts,
          String.format(Locale.ROOT, "%.1f", t.voiced),
          id
        });
  }

  void serverVerdict(AiJudge.Verdict v, String error) {
    int id = this.plan.id();
    long wait = Math.max(0L, 3000L - (System.nanoTime() - this.judgeSince) / 1000000L);
    Minecraft mc = Minecraft.getInstance();
    Throwable err = v == null ? new IllegalStateException(error) : null;
    CompletableFuture.delayedExecutor(wait, TimeUnit.MILLISECONDS)
        .execute(() -> mc.execute(() -> this.onVerdict(id, v, err)));
  }

  private void onVerdict(int id, AiJudge.Verdict v, Throwable err) {
    if (current == this && this.phase == Session.Phase.JUDGING && this.judging) {
      this.judging = false;
      this.verdictAt = System.nanoTime();
      this.phaseSince = this.verdictAt;
      if (!IeltsBank.isIelts(this.plan)) {
        JudgeFx.verdict();
      }
      if (v != null) {
        this.verdict = v;
        this.finalAccuracy = v.score() / 100.0F;
        this.mobAccuracy = v.mobScore() / 100.0F;
        this.won = v.playerWon();
        if (IeltsBank.isIelts(this.plan)) {
          sendIeltsChatVerdict(v);
        }
        FreestyleMod.LOGGER.info(
            "AI judge score={} words_hit={} mob_score={} player={} mob={} coherence={} comment=\"{}\"",
            new Object[] {
              v.score(),
              v.wordsHit(),
              v.mobScore(),
              String.format(Locale.ROOT, "%.2f", this.finalAccuracy),
              String.format(Locale.ROOT, "%.2f", this.mobAccuracy),
              v.coherence(),
              v.comment()
            });
        float player = this.finalAccuracy;
        float rival = this.mobAccuracy;
        Minecraft mc = Minecraft.getInstance();
        if (IeltsBank.isIelts(this.plan)) {
          this.awaitingReview = true;
          byte[] reviewPcm = this.lastSentPcm == null ? new byte[0] : this.lastSentPcm;
          String mobName = this.plan.mobName().getString();
          String partLabel = IeltsBank.partLabel(this.plan.tier());
          String topic = this.plan.mobAlias().isEmpty() ? partLabel : this.plan.mobAlias();
          if (mc.getSingleplayerServer() == null && mc.player != null) {
            IeltsMistakeTracker.recordSession(
                mc.player.getUUID().toString(),
                mc.player.getName().getString(),
                "speaking",
                topic,
                v.score(),
                v.mistakes() == null ? List.of() : v.mistakes());
          }
          IeltsSpeakingPacing.TimingSummary timing = this.ieltsTimingSummary();
          IeltsFluencyAnalyzer.Metrics fluency =
              IeltsFluencyAnalyzer.analyze(reviewPcm, v.transcript(), timing.totalSec());
          mc.execute(
              () ->
                  mc.setScreen(
                      new IeltsSpeakingReviewScreen(
                          id,
                          mobName,
                          partLabel,
                          topic,
                          v,
                          reviewPcm,
                          timing,
                          fluency,
                          () -> {
                            this.awaitingReview = false;
                            this.phaseSince = System.nanoTime();
                            FreestyleMod.LOGGER.info(
                                "IELTS review closed, sending report id={}", id);
                            ClientBattle.report(id, player, rival);
                          })));
        } else {
          CompletableFuture.delayedExecutor(900L, TimeUnit.MILLISECONDS)
              .execute(
                  () ->
                      mc.execute(
                          () -> {
                            if (current == this
                                && this.phase == Session.Phase.JUDGING
                                && this.verdict == v) {
                              ClientBattle.report(id, player, rival);
                            }
                          }));
        }
      } else {
        Throwable cause = err != null && err.getCause() != null ? err.getCause() : err;
        FreestyleMod.LOGGER.warn("AI judge failed: {}", cause == null ? "?" : cause.getMessage());
        this.judgeFailed = true;
        this.judgeError = cause != null && cause.getMessage() != null ? cause.getMessage() : "";
        ClientBattle.noContest(id);
      }
    } else {
      FreestyleMod.LOGGER.info("AI judge late verdict ignored id={}", id);
    }
  }

  private void sendIeltsChatVerdict(AiJudge.Verdict v) {
    String part = IeltsBank.partLabel(this.plan.tier());
    String myBand = IeltsBank.formatBand(v.score());
    String targetBand = IeltsBank.formatBand(v.mobScore());
    say(
        Component.literal(
                "[IELTS "
                    + part
                    + "] Band "
                    + myBand
                    + " / Target "
                    + targetBand
                    + " — "
                    + (v.playerWon() ? "PASS!" : "FAIL"))
            .withStyle(
                v.playerWon() ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD));
    if (!v.comment().isEmpty()) {
      say(Component.literal(v.comment()).withStyle(ChatFormatting.WHITE));
    }
    if (!v.bestLine().isEmpty()) {
      say(Component.literal("Band 7.0 Fix: " + v.bestLine()).withStyle(ChatFormatting.AQUA));
    }
    if (!v.commentAlt().isEmpty()) {
      say(Component.literal("RU: " + v.commentAlt()).withStyle(ChatFormatting.GRAY));
    }
    IeltsSpeakingPacing.TimingSummary timing = this.ieltsTimingSummary();
    if (timing.turns() > 0) {
      ChatFormatting col =
          switch (timing.zone()) {
            case SWEET_SPOT -> ChatFormatting.GREEN;
            case TOO_SHORT -> ChatFormatting.YELLOW;
            case TOO_LONG -> ChatFormatting.RED;
          };
      say(Component.literal(timing.compactLabel() + " — " + timing.advice()).withStyle(col));
    }
    IeltsFluencyAnalyzer.Metrics fluency =
        IeltsFluencyAnalyzer.analyze(this.lastSentPcm, v.transcript(), timing.totalSec());
    if (fluency.wordCount() > 0) {
      say(Component.literal(fluency.compactLabel()).withStyle(ChatFormatting.AQUA));
    }
  }

  void forfeit() {
    this.finalAccuracy = 0.0F;
    this.rhythm = 0.0F;
    this.judging = false;
    this.verdict = null;
    JudgeFx.stop();
    this.phase = Session.Phase.JUDGING;
    this.phaseSince = System.nanoTime();
  }

  public void showResult(boolean won, float accuracy, float mobAccuracy, String mobLine) {
    this.saveRecording();
    this.mobLine = mobLine;
    this.won = won;
    this.finalAccuracy = accuracy;
    this.mobAccuracy = mobAccuracy;
    this.phase = Session.Phase.RESULT;
    this.phaseSince = System.nanoTime();
    BattleFx.result(this);
    BattleLog.record(this);
  }

  void finishIelts(int outcome, float accuracy, float mobAccuracy, String mobLine) {
    this.saveRecording();
    this.mobLine = mobLine == null ? "" : mobLine;
    this.won = outcome == 1;
    this.finalAccuracy = accuracy;
    this.mobAccuracy = mobAccuracy;
    this.judgeFailed = outcome == 3;
    BattleLog.record(this);
    if (outcome == 3) {
      Notices.add(
          Component.literal("[IELTS] Examiner did not respond — exam cancelled."), 16766554);
    }
    stopCurrent(false);
  }

  private void saveRecording() {
    if (!ClientConfig.saveAudio || this.recordingSaved) {
      return;
    }

    byte[] pcm;
    synchronized (this.recording) {
      pcm = this.recording.toByteArray();
    }
    if (pcm.length < 2) {
      return;
    }

    this.recordingSaved = true;
    String mode =
        this.plan == null
            ? "unknown"
            : (this.plan.isPvp() ? "pvp" : (this.plan.isDuo() ? "duo" : "mob"));
    String alias = ShowHud.alias();
    if (alias.isBlank()) {
      alias = Minecraft.getInstance().getUser().getName();
    }
    String safe = alias.replaceAll("[^\\p{L}\\p{N}._-]", "_");
    if (safe.length() > 32) {
      safe = safe.substring(0, 32);
    }
    String stamp =
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"));
    int id = this.plan == null ? 0 : this.plan.id();
    Path file =
        FMLPaths.CONFIGDIR
            .get()
            .resolve("freestyle-recordings")
            .resolve(stamp + "_" + mode + "_" + id + "_" + safe + ".wav");
    try {
      Wav.write(file, Wav.normalizePcm(pcm));
      FreestyleMod.LOGGER.info(
          "Recording saved file={} bytes={} mode={} id={}",
          new Object[] {file, pcm.length, mode, id});
    } catch (Exception e) {
      FreestyleMod.LOGGER.warn("Recording not saved {}: {}", file, e.toString());
    }
  }

  private Session.Take take() {
    this.saveRecording();
    float[] starts = new float[this.round.lines.size()];
    Arrays.fill(starts, 0.0F / 0.0F);
    byte[] pcm;
    long voicedNow;
    int firstVoice;
    int lastVoice;
    synchronized (this.recording) {
      pcm = this.recording.toByteArray();
      voicedNow = this.voicedSamples;
      firstVoice = this.firstVoicedByte;
      lastVoice = this.lastVoicedByte;

      for (int i = 0; this.lineStarts != null && i < starts.length; i++) {
        if (this.lineStarts[i] >= 0) {
          starts[i] = this.lineStarts[i] / 32000.0F;
        }
      }
    }

    if (pcm.length == 0) {
      pcm = new byte[32000];
    }

    Wav.Trim trimmed = Wav.trimSilence(pcm, firstVoice, lastVoice);
    pcm = trimmed.pcm();
    if (trimmed.fromByte() > 0) {
      float shift = trimmed.fromByte() / (float) Wav.BYTES_PER_SECOND;
      float maxSec = pcm.length / (float) Wav.BYTES_PER_SECOND;
      for (int i = 0; i < starts.length; i++) {
        if (Float.isFinite(starts[i])) {
          starts[i] = Math.max(0.0F, Math.min(maxSec, starts[i] - shift));
        }
      }
    }

    int max = this.plan.isPvp() ? PVP_AUDIO_MAX : AUDIO_MAX;
    if (pcm.length > max) {
      pcm = Arrays.copyOf(pcm, max);
    }
    pcm = Wav.normalizePcm(pcm);
    this.lastSentPcm = pcm;

    double voiced =
        this.sim >= 0.0
            ? this.sim * this.myLines() * this.beat.barLength()
            : (float) voicedNow / 16000.0F;
    return new Session.Take(pcm, starts, voiced);
  }

  public void showPvp(boolean won, float mine, float rival, PvpResult r) {
    if (current == this && this.phase != Session.Phase.RESULT) {
      this.saveRecording();
      long wait = this.judging ? 3000L - (System.nanoTime() - this.judgeSince) / 1000000L : 0L;
      if (r != null && wait > 0L) {
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture.delayedExecutor(wait, TimeUnit.MILLISECONDS)
            .execute(
                () ->
                    mc.execute(
                        () -> {
                          if (this.judging) {
                            this.showPvp(won, mine, rival, r);
                          }
                        }));
      } else if (r == null) {
        if (this.judging) {
          this.judging = false;
          JudgeFx.stop();
        }

        this.showResult(won, mine, rival, "");
      } else {
        boolean iAmA = this.plan.playerFirst();
        PvpResult.Side me = r.mine(iAmA);
        PvpResult.Side them = r.rival(iAmA);
        List<AiJudge.LineVerdict> lines = new ArrayList<>();

        for (PvpResult.Line l : me.lines()) {
          lines.add(new AiJudge.LineVerdict(l.said(), l.hit(), l.fit()));
        }

        List<AiJudge.LineVerdict> heard = new ArrayList<>();

        for (PvpResult.Line l : them.lines()) {
          heard.add(new AiJudge.LineVerdict(l.said(), l.hit(), l.fit()));
        }

        this.rivalHeard = heard;
        this.rivalTranscript = them.transcript();
        this.judging = false;
        if (this.phase == Session.Phase.PLAY) {
          this.phase = Session.Phase.JUDGING;
        }

        this.verdictAt = System.nanoTime();
        this.phaseSince = this.verdictAt;
        JudgeFx.verdict();
        AiJudge.Verdict v =
            new AiJudge.Verdict(
                me.transcript(),
                me.score(),
                me.hits(),
                them.score(),
                r.commentFor(this.plan.lang()),
                r.bestLine(),
                lines,
                me.coherence(),
                r.commentOther(this.plan.lang()));
        this.verdict = v;
        this.finalAccuracy = mine;
        this.mobAccuracy = rival;
        this.won = won;
        FreestyleMod.LOGGER.info(
            "PvP verdict mine={} rival={} won={}",
            new Object[] {
              String.format(Locale.ROOT, "%.2f", mine),
              String.format(Locale.ROOT, "%.2f", rival),
              won
            });
        Minecraft mc = Minecraft.getInstance();
        CompletableFuture.delayedExecutor(900L, TimeUnit.MILLISECONDS)
            .execute(
                () ->
                    mc.execute(
                        () -> {
                          if (current == this
                              && this.phase == Session.Phase.JUDGING
                              && this.verdict == v) {
                            this.showResult(won, mine, rival, "");
                          }
                        }));
      }
    }
  }

  public void showNoContest(String error) {
    this.saveRecording();
    this.judgeFailed = true;
    if (this.judgeError.isEmpty() && error != null) {
      this.judgeError = error;
    }

    if (this.judging) {
      this.judging = false;
      this.verdictAt = System.nanoTime();
      if (this.plan == null || !IeltsBank.isIelts(this.plan)) {
        JudgeFx.verdict();
      }
    }

    this.mobLine = "";
    this.won = false;
    this.phase = Session.Phase.RESULT;
    this.phaseSince = System.nanoTime();
    BattleLog.record(this);
  }

  long resultNanos() {
    return this.verdict == null && !this.judgeFailed ? 4500000000L : 9000000000L;
  }

  public float phaseAge() {
    return (float) (System.nanoTime() - this.phaseSince) / 1.0E9F;
  }

  public Session.Turn turnAt(double beatPos) {
    if (this.plan == null) {
      return Session.Turn.END;
    }

    int bpl = this.beat.beatsPerLine();
    if (beatPos < this.countInBeats) {
      return Session.Turn.COUNT_IN;
    }

    if (beatPos >= this.plan.endBeat(bpl)) {
      return Session.Turn.END;
    }

    int r = this.roundAt(beatPos);
    double from = this.plan.playerStart(r, bpl);
    return beatPos >= from && beatPos < from + this.plan.playerLines() * bpl
        ? Session.Turn.PLAYER
        : Session.Turn.MOB;
  }

  public int roundAt(double beatPos) {
    int r = 0;

    while (r + 1 < this.plan.rounds()
        && beatPos >= this.plan.roundStart(r + 1, this.beat.beatsPerLine())) {
      r++;
    }

    return r;
  }

  public int mobLineAt(double beatPos) {
    for (int i = this.mobLines.size() - 1; i >= 0; i--) {
      Session.MobLine l = this.mobLines.get(i);
      if (beatPos >= l.startBeat) {
        return beatPos < l.startBeat + this.beat.beatsPerLine() ? i : -1;
      }
    }

    return -1;
  }

  private void logTurn(double beatPos) {
    Session.Turn t = this.turnAt(beatPos);

    String name =
        switch (t) {
          case MOB -> "mob round=" + (this.roundAt(beatPos) + 1);
          case PLAYER ->
              (this.partnerAt(beatPos) ? "partner" : "player")
                  + " round="
                  + (this.roundAt(beatPos) + 1);
          default -> "";
        };
    if (!name.equals(this.loggedTurn)) {
      this.loggedTurn = name;
      if (!name.isEmpty()) {
        FreestyleMod.LOGGER.info("Battle turn {} id={}", name, this.plan.id());
      }
    }
  }

  public static void frameCurrent() {
    Session s = current;
    if (s != null
        && s.mode == Session.Mode.BATTLE
        && s.phase == Session.Phase.PLAY
        && !s.plan.isPvp()
        && !IeltsBank.isIelts(s.plan)) {
      s.rap(s.beatPos());
    }
  }

  private void rap(double beatPos) {
    if (this.rapHits == null) {
      this.rapHits = new int[this.mobLines.size()];
    }

    int idx = this.mobLineAt(beatPos);
    if (idx != this.rapLine) {
      if (this.rapLine >= 0) {
        FreestyleMod.LOGGER.info(
            "Mob rap line={} hits={}", this.rapLine + 1, this.rapHits[this.rapLine]);
      }

      this.rapLine = idx;
      if (idx >= 0 && voiced(this.mobLines.get(idx))) {
        this.voiceOver(SoundEvent.createVariableRangeEvent(this.mobLines.get(idx).voice));
        this.rapHits[idx]++;
      }
    }

    double ahead = beatPos + 0.2 / this.beat.beatLength();

    while (this.rapSched < this.mobLines.size()) {
      Session.MobLine l = this.mobLines.get(this.rapSched);
      float[] at = l.rap.at();
      if (this.rapNext < at.length && !voiced(l)) {
        double b = l.startBeat + at[this.rapNext];
        if (b > ahead) {
          break;
        }

        if (beatPos - b < 0.25) {
          this.syllable(this.rapSched, this.rapNext);
        }

        this.rapNext++;
      } else {
        this.rapSched++;
        this.rapNext = 0;
      }
    }
  }

  private static boolean voiced(Session.MobLine l) {
    return Minecraft.getInstance().getSoundManager().getSoundEvent(l.voice) != null;
  }

  private void voiceOver(SoundEvent sound) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.level != null) {
      if (mc.level.getEntity(this.plan.mobEntity()) instanceof Mob mob && !mob.isSilent()) {
        if (this.lastSyllable != null) {
          mc.getSoundManager().stop(this.lastSyllable);
        }

        this.lastSyllable =
            new SimpleSoundInstance(
                sound,
                mob.getSoundSource(),
                1.0F,
                1.0F,
                RandomSource.create(),
                mob.getX(),
                mob.getEyeY(),
                mob.getZ());
        mc.getSoundManager().play(this.lastSyllable);
      }
    }
  }

  private void syllable(int line, int i) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.level != null) {
      if (mc.level.getEntity(this.plan.mobEntity()) instanceof Mob mob && !mob.isSilent()) {
        MobRap.Clip clip = MobRap.clip(MobRap.sound(mob), this.random);
        if (clip == null) {
          clip = MobRap.clip((SoundEvent) SoundEvents.NOTE_BLOCK_BIT.value(), this.random);
        }

        if (clip != null) {
          Session.MobLine l = this.mobLines.get(line);
          float[] at = l.rap.at();
          double next =
              i + 1 < at.length ? at[i + 1] : Math.max(this.beat.beatsPerLine(), at[i] + 0.5);
          float dist = mc.player == null ? 0.0F : mc.player.distanceTo(mob);
          float gain =
              Math.min(1.0F, l.rap.volume()[i] * clip.volume())
                  * Mth.clamp(1.0F - dist / 16.0F, 0.35F, 1.0F);
          float settings =
              mc.options.getSoundSourceVolume(SoundSource.MASTER)
                  * mc.options.getSoundSourceVolume(mob.getSoundSource());
          float pitch = Mth.clamp(l.rap.pitch()[i] * clip.pitch(), 0.5F, 2.0F);
          this.player.schedule(
              clip.pcm(),
              clip.rate(),
              this.beat.beatTime(l.startBeat + at[i]),
              (next - at[i]) * this.beat.beatLength(),
              gain,
              pitch,
              settings);
          this.rapHits[line]++;
        }
      }
    }
  }

  private void simulate(double beatPos) {
    double sum = 0.0;
    int done = 0;

    for (Round.Line l : this.round.lines) {
      if (!l.partner) {
        if (l.grade == Round.Grade.NONE) {
          if (beatPos < l.targetBeat) {
            break;
          }

          double want = this.sim * (done + 1);
          Round.Grade best = Round.Grade.MISS;

          for (Round.Grade g :
              List.of(Round.Grade.PERFECT, Round.Grade.GOOD, Round.Grade.OK, Round.Grade.MISS)) {
            if (Math.abs(sum + g.value - want) < Math.abs(sum + best.value - want) - 1.0E-9) {
              best = g;
            }
          }

          l.grade = best;
          l.frames = 100;
          l.voiced = (int) Math.round(100.0 * this.sim);
          Round.capByVoice(l);
          best = l.grade;

          l.errorMs =
              switch (best) {
                case PERFECT -> 0.0;
                case GOOD -> 150.0;
                case OK -> 300.0;
                default -> 0.0 / 0.0;
              };
        }

        sum += l.grade.value;
        done++;
      }
    }
  }

  private void drain() {
    if (!Double.isInfinite(this.micOffset)) {
      Object e;
      while ((e = this.events.poll()) != null) {
        if (e instanceof Session.WordEvent w) {
          this.lastHeard = w.word();
          if (this.round != null) {
            this.round.onWord(w.word(), this.toMusic(w.streamTime()));
          }
        } else if (e instanceof Session.VoiceEvent v) {
          if (this.round != null && !this.ai) {
            this.round.onVoice(this.toMusic(v.streamTime()), v.voiced());
          }
        } else if (e instanceof Session.OnsetEvent o) {
          this.onsets.add(this.toMusic(o.streamTime()));
        }
      }
    }
  }

  public double beatPos() {
    return this.beat.beatAt(this.player.time());
  }

  public boolean micActive() {
    return this.line != null;
  }

  private void close() {
    this.alive = false;
    this.questionTts.stop();
    if (this.micThread != null) {
      try {
        this.micThread.join(1500L);
      } catch (InterruptedException var2) {
      }
    }

    if (this.line != null) {
      this.line.stop();
      this.line.close();
    }

    if (this.player != null) {
      this.player.stop();
    }

    if (this.micThread != null) {
      this.drain();
    } else if (this.recognizer != null) {
      this.recognizer.close();
    }
  }

  private void report() {
    if (this.mode == Session.Mode.CALIBRATE) {
      this.reportCalibration();
    } else {
      this.reportRound();
    }
  }

  static void say(Component text) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player != null) {
      mc.player.displayClientMessage(text, false);
    }
  }

  private static String ms(double v) {
    return String.format(Locale.ROOT, "%+.0f", v);
  }

  static MutableComponent gradeName(Round.Grade grade) {
    return switch (grade) {
      case PERFECT ->
          Component.translatableWithFallback("freestyle.grade.perfect", "COLD")
              .withStyle(ChatFormatting.AQUA);
      case GOOD ->
          Component.translatableWithFallback("freestyle.grade.good", "ХОЛОДНО")
              .withStyle(ChatFormatting.BLUE);
      case OK ->
          Component.translatableWithFallback("freestyle.grade.ok", "ПРОХЛАДНО")
              .withStyle(ChatFormatting.DARK_AQUA);
      default ->
          Component.translatableWithFallback("freestyle.grade.miss", "МИМО")
              .withStyle(ChatFormatting.RED);
    };
  }

  private void reportRound() {
    say(
        Component.translatableWithFallback(
                "freestyle.report.title",
                "Раунд окончен. Очки: %s (%s)",
                new Object[] {this.round.score(), this.beat.id()})
            .withStyle(ChatFormatting.GOLD));
    int hits = 0;
    double errSum = 0.0;

    for (int i = 0; i < this.round.lines.size(); i++) {
      Round.Line l = this.round.lines.get(i);
      MutableComponent row =
          Component.literal(i + 1 + ". ")
              .withStyle(ChatFormatting.GRAY)
              .append(Component.literal(l.word + " ").withStyle(ChatFormatting.WHITE))
              .append(gradeName(l.grade));
      if (!Double.isNaN(l.errorMs)) {
        hits++;
        errSum += l.errorMs;
        row.append(
            Component.literal(" ")
                .append(
                    Component.translatableWithFallback(
                        "freestyle.report.ms", "%s мс", new Object[] {ms(l.errorMs)}))
                .withStyle(ChatFormatting.GRAY));
      }

      row.append(
          Component.literal(" ")
              .append(
                  Component.translatableWithFallback(
                      "freestyle.report.voice",
                      "голос %s%%",
                      new Object[] {Math.round(l.fill() * 100.0F)}))
              .withStyle(ChatFormatting.DARK_GRAY));
      if (!l.heard.isEmpty()) {
        row.append(
            Component.literal(" ")
                .append(
                    Component.translatableWithFallback(
                        "freestyle.report.heard",
                        "слышал: %s",
                        new Object[] {String.join(" ", l.heard)}))
                .withStyle(ChatFormatting.DARK_GRAY));
      }

      say(row);
    }

    say(
        Component.translatableWithFallback(
                "freestyle.report.hits",
                "Попаданий: %s/%s",
                new Object[] {hits, this.round.lines.size()})
            .withStyle(ChatFormatting.GRAY));
    if (hits >= 3) {
      say(
          Component.translatableWithFallback(
                  "freestyle.report.mean",
                  "Средняя ошибка: %s мс (плюс = поздно). Если всегда в одну сторону — /fri calibrate",
                  new Object[] {ms(errSum / hits)})
              .withStyle(ChatFormatting.GRAY));
    }
  }

  private void reportCalibration() {
    List<Double> errs = new ArrayList<>();

    for (double t : this.onsets) {
      double b = this.beat.beatAt(t);
      if (!(b < this.countInBeats - 0.5) && !(b > this.countInBeats + 16 - 0.5)) {
        errs.add((b - Math.rint(b)) * this.beat.beatLength() * 1000.0);
      }
    }

    if (errs.size() < 6) {
      say(
          Component.translatableWithFallback(
                  "freestyle.calibrate.failed",
                  "Калибровка не вышла: услышал только %s ударов из %s. Говори «та» громче и чётко на каждый щелчок.",
                  new Object[] {errs.size(), 16})
              .withStyle(ChatFormatting.RED));
    } else {
      Collections.sort(errs);
      double median = errs.get(errs.size() / 2);
      double spread = errs.get(errs.size() * 3 / 4) - errs.get(errs.size() / 4);
      ClientConfig.latencyMs = ClientConfig.latencyMs + (int) Math.round(median);
      ClientConfig.save();
      say(
          Component.translatableWithFallback(
                  "freestyle.calibrate.done",
                  "Калибровка готова. Ударов: %s, сдвиг %s мс, разброс %s мс. Задержка теперь %s мс.",
                  new Object[] {
                    errs.size(), ms(median), Math.round(spread), ClientConfig.latencyMs
                  })
              .withStyle(ChatFormatting.GREEN));
      if (spread > 120.0) {
        say(
            Component.translatableWithFallback(
                    "freestyle.calibrate.spread", "Разброс большой — лучше повторить калибровку.")
                .withStyle(ChatFormatting.YELLOW));
      }
    }
  }

  public static final class MicUnavailable extends Exception {
    MicUnavailable(Throwable cause) {
      super(cause.getMessage() == null ? cause.toString() : cause.getMessage(), cause);
    }
  }

  public record MobLine(
      String text,
      double startBeat,
      ResourceLocation voice,
      MobRap.Pattern rap,
      String altText,
      String[] altCells) {
    public String text(boolean alt) {
      return alt ? this.altText : this.text;
    }

    String[] cells(boolean alt) {
      if (this.rap == null) {
        return null;
      } else {
        return alt && this.altCells != null ? this.altCells : this.rap.cells();
      }
    }
  }

  public enum Mode {
    TEST,
    CALIBRATE,
    BATTLE;
  }

  private record OnsetEvent(double streamTime) {}

  public enum Phase {
    PLAY,
    JUDGING,
    RESULT;
  }

  private record Take(byte[] pcm, float[] starts, double voiced) {}

  public enum Turn {
    COUNT_IN,
    MOB,
    PLAYER,
    END;
  }

  private record VoiceEvent(double streamTime, boolean voiced) {}

  private record WordEvent(String word, double streamTime, boolean partial) {}
}
