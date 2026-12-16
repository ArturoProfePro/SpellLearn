package com.spelllearn.mod.learning.client;

import com.spelllearn.mod.Config;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.client.ClientBattle;
import com.spelllearn.mod.client.ClientConfig;
import com.spelllearn.mod.client.Notices;
import com.spelllearn.mod.client.Session;
import com.spelllearn.mod.client.SetupScreen;
import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import com.spelllearn.mod.learning.content.CourseCatalog;
import com.spelllearn.mod.learning.content.LearningCatalog;
import com.spelllearn.mod.learning.core.LearnerRace;
import com.spelllearn.mod.learning.core.WordBindings;
import com.spelllearn.mod.learning.core.WordDifficulty;
import com.spelllearn.mod.learning.net.LearningNet;
import com.spelllearn.mod.voice.Mic;
import com.spelllearn.mod.voice.Voice;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Client-side cache + voice/hotkey bridge for the additive learning/spell loop. */
public final class LearningClient {
  private static final int GOLD = 0xFFD24A;
  private static final int GREEN = 0x55FF55;
  private static final int RED = 0xFF5555;
  private static final int GREY = 0x9FB0D6;
  private static final LearningCatalog CATALOG = LearningCatalog.loadDefault();

  private static final Map<String, LearningNet.TrackView> TRACKS = new LinkedHashMap<>();
  private static final Map<String, Long> COOLDOWN_UNTIL = new LinkedHashMap<>();
  private static final Map<String, Integer> SPELL_LEVELS = new LinkedHashMap<>();
  private static final Map<String, String> SPELL_BINDINGS = new LinkedHashMap<>();
  private static final Set<String> COURSE_DONE = new LinkedHashSet<>();
  private static String activeTrack = "en";
  private static String race = "";
  private static boolean debug;
  private static LearningNet.Feedback lastFeedback;
  private static volatile boolean listening;
  private static volatile Thread voiceThread;
  private static int progressPoints;
  private static List<LearningNet.ExamRecord> examHistory = List.of();
  private static List<LearningNet.BestiaryEntry> bestiary = List.of();

  private LearningClient() {}

  public static void onSync(LearningNet.Sync sync) {
    TRACKS.clear();
    COOLDOWN_UNTIL.clear();
    long now = System.currentTimeMillis();
    if (sync.tracks() != null) {
      for (LearningNet.TrackView view : sync.tracks()) {
        TRACKS.put(view.track(), view);
        if (view.cooldownRemainingMs() > 0) {
          COOLDOWN_UNTIL.put(view.track(), now + view.cooldownRemainingMs());
        }
      }
    }
    activeTrack = sync.activeTrack() == null ? "" : sync.activeTrack();
    race = sync.race() == null ? "" : sync.race();
    debug = sync.debug();
    SPELL_LEVELS.clear();
    if (sync.spellLevels() != null) {
      SPELL_LEVELS.putAll(sync.spellLevels());
    }
    SPELL_BINDINGS.clear();
    if (sync.spellBindings() != null) {
      SPELL_BINDINGS.putAll(sync.spellBindings());
    }
    progressPoints = sync.progressPoints();
    COURSE_DONE.clear();
    if (sync.courseDone() != null) {
      COURSE_DONE.addAll(sync.courseDone());
    }
    Minecraft mc = Minecraft.getInstance();
    if (!raceChosen()) {
      if (mc.player != null && !(mc.screen instanceof RaceSelectScreen)) {
        mc.setScreen(new RaceSelectScreen());
      }
    } else if (mc.screen instanceof RaceSelectScreen) {
      mc.setScreen(null);
    }
    if (mc.screen instanceof LearningScreen screen) {
      screen.refresh();
    }
    if (mc.screen instanceof GrimoireScreen screen) {
      screen.refresh();
    }
    if (mc.screen instanceof TheoryScreen screen) {
      screen.refresh();
    }
    if (mc.screen instanceof SpellCastScreen screen) {
      screen.onSync();
    }
    if (mc.screen instanceof CourseScreen screen) {
      screen.refresh();
    }
  }

  public static void onFeedback(LearningNet.Feedback feedback) {
    lastFeedback = feedback;
    int color = feedback.success() ? GREEN : RED;
    Notices.add(Component.literal("[Learning] " + feedback.message()), color, 4);
    Minecraft mc = Minecraft.getInstance();
    if (mc.screen instanceof SpellCastScreen screen && screen.track().equals(feedback.track())) {
      screen.onFeedback(feedback);
    } else if (feedback.example() != null && !feedback.example().isBlank()) {
      Notices.add(Component.literal("Example: " + feedback.example().strip()), GREY, 4);
    }
  }

  public static void logout() {
    TRACKS.clear();
    COOLDOWN_UNTIL.clear();
    activeTrack = "en";
    race = "";
    debug = false;
    lastFeedback = null;
    listening = false;
    SPELL_LEVELS.clear();
    SPELL_BINDINGS.clear();
    progressPoints = 0;
    COURSE_DONE.clear();
    examHistory = List.of();
    bestiary = List.of();
    Thread activeVoice = voiceThread;
    voiceThread = null;
    if (activeVoice != null) {
      activeVoice.interrupt();
    }
  }

  /** Keeps the onboarding race screen open until the player locks a race. */
  public static void tick() {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player == null) {
      return;
    }
    if (!raceChosen()
        && !(mc.screen instanceof RaceSelectScreen)
        && (mc.screen == null || mc.screen instanceof SetupScreen)) {
      mc.setScreen(new RaceSelectScreen());
    }
  }

  public static String raceId() {
    return race;
  }

  public static boolean raceChosen() {
    return LearnerRace.parse(race).isPresent();
  }

  public static boolean raceAllows(String track) {
    return LearnerRace.parse(race).map(r -> r.allowsTrack(track)).orElse(false);
  }

  public static String raceLabel() {
    return switch (race) {
      case "en" -> "EN";
      case "de" -> "DE";
      case "both" -> "BOTH";
      default -> "CHOOSE";
    };
  }

  public static void sendChooseRace(String raceId) {
    LearningNet.toServer(new LearningNet.ChooseRace(raceId));
  }

  public static void notifyRaceLocked() {
    if (raceChosen()) {
      Notices.add(
          Component.literal(
              "[Learning] Race is permanent: " + raceLabel() + " · program is locked."),
          GOLD,
          5);
    } else {
      openRaceChoice();
    }
  }

  private static void openRaceChoice() {
    Minecraft mc = Minecraft.getInstance();
    if (!(mc.screen instanceof RaceSelectScreen)) {
      mc.setScreen(new RaceSelectScreen());
    }
  }

  private static boolean requireRace() {
    if (raceChosen()) {
      return true;
    }
    openRaceChoice();
    return false;
  }

  public static void openScreen() {
    if (!requireRace()) {
      return;
    }
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    requestSync();
    Minecraft.getInstance().setScreen(new LearningScreen());
  }

  public static void requestSync() {
    LearningNet.toServer(new LearningNet.SyncRequest());
  }

  public static void openCastScreen() {
    if (!requireRace()) {
      return;
    }
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    LearningNet.TrackView view = activeView();
    if (view == null) {
      openScreen();
      Notices.add(Component.literal("[Learning] No track synced yet."), GOLD, 4);
      return;
    }
    Minecraft.getInstance().setScreen(new SpellCastScreen(view));
  }

  public static void openTheory() {
    if (!requireRace()) {
      return;
    }
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    if ("de".equals(activeTrack)) {
      // The Deutsch B1→B2 program is the German track's integrated theory/book, not a side tab.
      Minecraft.getInstance().setScreen(new CourseScreen());
      return;
    }
    Minecraft.getInstance().setScreen(new TheoryScreen(activeTrack));
  }

  /** Selected program mode on the client: en = IELTS, de = German B1→B2. */
  public static String examMode() {
    LearnerRace chosen = LearnerRace.parse(race).orElse(null);
    return chosen == null ? "none" : chosen.examMode(activeTrack);
  }

  public static void openMobCodex() {
    if (!requireRace()) {
      return;
    }
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    LearningNet.toServer(new LearningNet.BestiaryRequest());
    Minecraft.getInstance().setScreen(new MobGradeScreen());
  }

  public static void requestBestiary() {
    LearningNet.toServer(new LearningNet.BestiaryRequest());
  }

  public static void onBestiary(LearningNet.BestiaryResponse response) {
    bestiary = response.entries();
    Minecraft mc = Minecraft.getInstance();
    if (mc.screen instanceof MobGradeScreen screen) {
      screen.refresh();
    }
  }

  public static List<LearningNet.BestiaryEntry> bestiary() {
    return bestiary;
  }

  public static void openGrimoire() {
    if (!requireRace()) {
      return;
    }
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    requestSync();
    Minecraft.getInstance().setScreen(new GrimoireScreen());
  }

  public static void openCourse() {
    if (!requireRace()) {
      return;
    }
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    Minecraft.getInstance().setScreen(new CourseScreen());
  }

  public static CourseCatalog.Lesson firstUnfinishedCourseLesson() {
    CourseCatalog catalog = CourseCatalog.loadDefault();
    for (CourseCatalog.Lesson lesson : catalog.lessons()) {
      if (!COURSE_DONE.contains(lesson.id())) {
        return lesson;
      }
    }
    return catalog.lessons().isEmpty() ? null : catalog.lessons().get(0);
  }

  public static void openCourseListening() {
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    CourseCatalog.Lesson lesson = firstUnfinishedCourseLesson();
    if (lesson == null) {
      openCourse();
      return;
    }
    Minecraft.getInstance().setScreen(new CourseListeningScreen(lesson));
  }

  public static void openCourseSpeaking() {
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    CourseCatalog.Lesson lesson = firstUnfinishedCourseLesson();
    if (lesson == null) {
      openCourse();
      return;
    }
    Minecraft.getInstance().setScreen(new CourseSpeakingScreen(lesson));
  }

  public static void sendCourseProgress(String lessonId, boolean completed) {
    LearningNet.toServer(new LearningNet.CourseProgress(lessonId, completed));
  }

  public static boolean courseLessonDone(String lessonId) {
    return lessonId != null && COURSE_DONE.contains(lessonId);
  }

  public static Set<String> courseDone() {
    return Set.copyOf(COURSE_DONE);
  }

  private static boolean blockedByBattle() {
    return Session.inBattle() || ClientBattle.locked();
  }

  public static void sendAttempt(String track, String wordId, String answer, int source) {
    LearningNet.toServer(new LearningNet.Attempt(track, wordId, answer, source));
  }

  public static void quickCast() {
    if (!requireRace()) {
      return;
    }
    if (Session.inBattle() || ClientBattle.locked()) {
      Notices.add(Component.literal("[Learning] Spells are disabled during a battle."), GREY, 3);
      return;
    }
    if (debug) {
      LearningNet.TrackView view = activeView();
      if (view == null) {
        openScreen();
        return;
      }
      LearningNet.toServer(new LearningNet.Cast(view.track()));
      return;
    }
    startSpellVoiceCast();
  }

  public static void sendVoiceCast(String track, String answer) {
    LearningNet.toServer(new LearningNet.VoiceCast(track, answer));
  }

  /** R: listen for one of the active track's bound spell words and cast it voice-only. */
  public static void startSpellVoiceCast() {
    Minecraft mc = Minecraft.getInstance();
    if (Session.inBattle() || ClientBattle.locked()) {
      Notices.add(Component.literal("[Learning] Spells are disabled during a battle."), GREY, 3);
      return;
    }
    LearningNet.TrackView view = activeView();
    if (view == null) {
      openScreen();
      return;
    }
    LearningPack pack = CATALOG.pack(view.track());
    if (pack == null) {
      Notices.add(Component.literal("[Learning] No words loaded for this track."), RED, 4);
      return;
    }
    Map<String, String> bindings = spellBindings();
    List<String> grammar = new ArrayList<>();
    for (String spellId : bindings.keySet()) {
      if (spellLevel(spellId) <= 0) {
        continue;
      }
      String wordId = bindings.get(spellId);
      WordEntry word = wordEntry(view.track(), wordId);
      if (word == null) {
        continue;
      }
      grammar.add(word.word());
      grammar.addAll(word.accept());
    }
    if (grammar.isEmpty()) {
      Notices.add(
          Component.literal(
              "[Learning] Equip an Iron's spellbook (Curios G) to bind its spells to your voice. The Grimoire (L) shows the words."),
          GOLD,
          4);
      return;
    }
    if (!ensureVoiceReady(mc, pack.language())) {
      return;
    }
    // Deliberately do not reveal bound spellbook words on R: active recall lives in the Grimoire.
    actionBar("Listening...");
    startListening(pack.language(), grammar, result -> sendVoiceCast(view.track(), result));
  }

  private static void actionBar(String text) {
    Minecraft mc = Minecraft.getInstance();
    if (mc.player != null) {
      mc.player.displayClientMessage(Component.literal(text), true);
    }
  }

  private static boolean ensureVoiceReady(Minecraft mc, String lang) {
    if (listening) {
      Notices.add(Component.literal("[Learning] Already listening..."), GOLD, 3);
      return false;
    }
    if (Voice.ready(lang)) {
      return true;
    }
    if (!Voice.loading(lang)) {
      Voice.loadAsync(mc.gameDirectory.toPath(), lang);
    }
    Notices.add(
        Component.literal(
            Voice.loading(lang)
                ? "[Learning] Loading speech model for " + lang + "... try again in a moment."
                : "[Learning] Speech model failed: " + String.valueOf(Voice.error(lang))),
        Voice.loading(lang) ? GOLD : RED,
        4);
    return false;
  }

  private interface VoiceHandler {
    void onResult(String result);
  }

  private static void startListening(String lang, List<String> grammar, VoiceHandler handler) {
    Minecraft mc = Minecraft.getInstance();
    listening = true;
    Thread thread =
        new Thread(
            () -> {
              TargetDataLine line = null;
              Voice.Recognizer recognizer = null;
              try {
                line = Mic.open(ClientConfig.mic);
                line.start();
                recognizer = new Voice.Recognizer(lang, grammar);
                byte[] buffer = new byte[640];
                List<Voice.Word> last = List.of();
                long until = System.currentTimeMillis() + 3_500L;
                long quietUntil = -1L;
                boolean finalHeard = false;
                while (System.currentTimeMillis() < until) {
                  if (quietUntil > 0 && System.currentTimeMillis() >= quietUntil) {
                    break;
                  }
                  int available = line.available();
                  if (available <= 0) {
                    Thread.sleep(20L);
                    continue;
                  }
                  int read = line.read(buffer, 0, Math.min(buffer.length, available));
                  if (read <= 0) {
                    continue;
                  }
                  List<Voice.Word> got = recognizer.feed(buffer, read);
                  if (got != null && !got.isEmpty()) {
                    last = got;
                    for (Voice.Word word : got) {
                      if (!word.partial()) {
                        finalHeard = true;
                        // Wait briefly for possible continuation of a multi-word phrase.
                        quietUntil = System.currentTimeMillis() + 450L;
                        break;
                      }
                    }
                  }
                }
                if (!finalHeard) {
                  List<Voice.Word> finalWords = recognizer.flush();
                  if (finalWords != null && !finalWords.isEmpty()) {
                    last = finalWords;
                  }
                }
                String result = Voice.joinWords(last);
                float confidence = Voice.averageConfidence(last);
                mc.execute(
                    () -> {
                      if (mc.player == null || mc.getConnection() == null) {
                        return;
                      }
                      if (result.isBlank()) {
                        actionBar("[Learning] I did not hear a word.");
                      } else if (confidence < 0.65F) {
                        actionBar("[Learning] I did not quite catch that. Try again clearly.");
                      } else {
                        handler.onResult(result);
                      }
                    });
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              } catch (Exception e) {
                SpellLearnMod.LOGGER.warn("Voice learning failed: {}", e.toString());
                mc.execute(
                    () -> {
                      if (mc.player != null && mc.getConnection() != null) {
                        Notices.add(
                            Component.literal("[Learning] Voice failed: " + e.getMessage()),
                            RED,
                            5);
                      }
                    });
              } finally {
                if (voiceThread == Thread.currentThread()) {
                  voiceThread = null;
                  listening = false;
                }
                if (recognizer != null) {
                  recognizer.close();
                }
                if (line != null) {
                  try {
                    line.stop();
                    line.close();
                  } catch (Exception ignored) {
                  }
                }
              }
            },
            "Learning-Voice");
    voiceThread = thread;
    thread.setDaemon(true);
    thread.start();
  }

  public static void startVoice() {
    if (!requireRace()) {
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    if (Session.inBattle() || ClientBattle.locked()) {
      Notices.add(
          Component.literal("[Learning] Voice recall is disabled during a battle."), GREY, 3);
      return;
    }
    LearningNet.TrackView view = activeView();
    if (view == null) {
      openScreen();
      return;
    }
    LearningPack pack = CATALOG.pack(view.track());
    if (pack == null || pack.words().isEmpty()) {
      Notices.add(Component.literal("[Learning] No words loaded for this track."), RED, 4);
      return;
    }
    if (!ensureVoiceReady(mc, pack.language())) {
      return;
    }
    List<String> grammar = new ArrayList<>();
    for (var word : pack.words()) {
      grammar.add(word.word());
      grammar.addAll(word.accept());
    }
    actionBar("Say " + pack.language().toUpperCase(java.util.Locale.ROOT) + ": " + view.prompt());
    startListening(
        pack.language(), grammar, result -> sendAttempt(view.track(), view.wordId(), result, 1));
  }

  public static void sendSetTrack(String track) {
    LearningNet.toServer(new LearningNet.SetTrack(track));
  }

  public static void startGuidedPractice(String track, String wordId) {
    if (!requireRace()) {
      return;
    }
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    if (wordId == null || wordId.isBlank()) {
      openCastScreen();
      return;
    }
    LearningNet.TrackView view = view(track);
    if (view == null) {
      openScreen();
      Notices.add(Component.literal("[Learning] No track synced yet."), GOLD, 4);
      return;
    }
    LearningNet.toServer(new LearningNet.Practice(track, wordId));
    Minecraft.getInstance().setScreen(new SpellCastScreen(view));
  }

  public static String wordPrompt(String track, String wordId) {
    if (track == null || wordId == null || wordId.isBlank()) {
      return "";
    }
    LearningPack pack = CATALOG.pack(track);
    if (pack == null) {
      return "";
    }
    var word = pack.word(wordId);
    return word == null ? "" : word.prompt();
  }

  public static List<String> wordCategories(String track, String wordId) {
    if (track == null || wordId == null || wordId.isBlank()) {
      return List.of();
    }
    LearningPack pack = CATALOG.pack(track);
    if (pack == null) {
      return List.of();
    }
    var word = pack.word(wordId);
    return word == null ? List.of() : word.errorCategories();
  }

  public static void sendSetDebug(boolean enabled) {
    LearningNet.toServer(new LearningNet.SetDebug(enabled));
  }

  public static void sendArena() {
    LearningNet.toServer(new LearningNet.Arena());
  }

  public static void syncIeltsMistakes() {
    LearningNet.toServer(new LearningNet.SyncIelts());
  }

  public static void requestStats() {
    LearningNet.toServer(new LearningNet.Stats());
  }

  public static void requestExamHistory() {
    LearningNet.toServer(new LearningNet.ExamHistoryRequest());
  }

  public static void onExamHistory(LearningNet.ExamHistoryResponse response) {
    examHistory = response.records();
    Minecraft mc = Minecraft.getInstance();
    if (mc.screen instanceof com.spelllearn.mod.client.ExamHistoryScreen screen) {
      screen.refresh();
    }
  }

  public static List<LearningNet.ExamRecord> examHistory() {
    return examHistory;
  }

  public static void showHelp() {
    Notices.add(
        Component.literal(
            "[Learning] K codex · V voice recall · R Iron spell voice-cast · L Grimoire · J exam history · H AI settings"),
        GOLD,
        8);
  }

  public static void showProgram() {
    List<LearningNet.TrackView> views = views();
    String program =
        views.size() >= 2 ? "both" : (views.size() == 1 ? views.get(0).track() : "both");
    Notices.add(
        Component.literal(
            "[Learning] Program: "
                + program
                + " — en = IELTS, de = Deutsch B1→B2 mode; press G in the Codex to switch."),
        GOLD,
        5);
  }

  public static void resetProgress() {
    LearningNet.toServer(new LearningNet.Reset());
  }

  public static void resetConfirmHint() {
    Notices.add(
        Component.literal(
            "[Learning] Reset erases words, spells and theory. Click Reset in the Codex again to confirm."),
        GOLD,
        8);
  }

  public static void sendTheoryProgress(String track, String nodeId, boolean completed) {
    LearningNet.toServer(new LearningNet.TheoryProgress(track, nodeId, completed));
  }

  public static LearningNet.TrackView activeView() {
    return TRACKS.get(activeTrack);
  }

  public static LearningNet.TrackView view(String track) {
    return TRACKS.get(track);
  }

  public static List<LearningNet.TrackView> views() {
    return List.copyOf(TRACKS.values());
  }

  public static String activeTrack() {
    return activeTrack;
  }

  public static boolean isDebug() {
    return debug;
  }

  public static int progressPoints() {
    return progressPoints;
  }

  public static String examCountdown() {
    try {
      String raw = Config.IELTS_EXAM_DATE.get();
      if (raw == null || raw.isBlank()) {
        return "";
      }
      long days = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(raw.strip()));
      if (days < 0 || days > 3650) {
        return "";
      }
      return days == 0 ? "EXAM DAY" : "D-" + days;
    } catch (Throwable ignored) {
      return "";
    }
  }

  /** Voice-word bindings for the active track: Iron spell id -> bound word id. */
  public static Map<String, String> spellBindings() {
    return Map.copyOf(SPELL_BINDINGS);
  }

  public static String boundSpellForWord(String track, String wordId) {
    if (track == null || wordId == null || !track.equals(activeTrack)) {
      return "";
    }
    return WordBindings.boundSpellForWord(SPELL_BINDINGS, wordId);
  }

  public static WordEntry boundWord(String track, String spellId) {
    if (track == null || spellId == null || !track.equals(activeTrack)) {
      return null;
    }
    String wordId = SPELL_BINDINGS.get(spellId);
    if (wordId == null || wordId.isBlank()) {
      return null;
    }
    LearningPack pack = CATALOG.pack(track);
    return pack == null ? null : pack.word(wordId);
  }

  public static WordEntry wordEntry(String track, String wordId) {
    if (track == null || wordId == null) {
      return null;
    }
    LearningPack pack = CATALOG.pack(track);
    return pack == null ? null : pack.word(wordId);
  }

  public static int boundDifficulty(WordEntry word, String spellId) {
    return word == null ? WordDifficulty.targetForSpell(spellId) : WordDifficulty.of(word);
  }

  public static int spellLevel(String spellId) {
    return spellId == null ? 0 : SPELL_LEVELS.getOrDefault(spellId, 0);
  }

  public static String spellName(String spell) {
    if (spell == null || spell.isBlank()) {
      return "Spell";
    }
    String key = "spell.irons_spellbooks." + spell;
    String translated = Component.translatable(key).getString();
    return translated.equals(key) ? WordBindings.prettyName(spell) : translated;
  }

  public static String spellDescription(String spell) {
    if (spell == null || spell.isBlank()) {
      return "";
    }
    String key = "spell.irons_spellbooks." + spell + ".guide";
    String translated = Component.translatable(key).getString();
    return translated.equals(key) ? "" : translated;
  }

  public static Map<String, Integer> equippedSpellLevels() {
    return Map.copyOf(SPELL_LEVELS);
  }

  public static List<String> equippedSpellIds() {
    return List.copyOf(SPELL_LEVELS.keySet());
  }

  public static long cooldownRemainingMs(String track) {
    Long until = COOLDOWN_UNTIL.get(track);
    return until == null ? 0L : Math.max(0L, until - System.currentTimeMillis());
  }

  public static boolean listening() {
    return listening;
  }

  public static LearningNet.Feedback lastFeedback() {
    return lastFeedback;
  }
}
