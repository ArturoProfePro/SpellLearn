package com.freestyle.mod.learning.client;

import com.freestyle.mod.Config;
import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.client.ClientBattle;
import com.freestyle.mod.client.ClientConfig;
import com.freestyle.mod.client.Notices;
import com.freestyle.mod.client.Session;
import com.freestyle.mod.learning.api.LearningPack;
import com.freestyle.mod.learning.api.SpellCatalog;
import com.freestyle.mod.learning.api.WordEntry;
import com.freestyle.mod.learning.content.LearningCatalog;
import com.freestyle.mod.learning.core.WordDifficulty;
import com.freestyle.mod.learning.net.LearningNet;
import com.freestyle.mod.voice.Mic;
import com.freestyle.mod.voice.Voice;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.sound.sampled.TargetDataLine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Client-side cache + voice/hotkey bridge for the additive learning/spell loop. */
public final class LearningClient {
  private static final int GOLD = 0xFFD24A;
  private static final int GREEN = 0x55FF55;
  private static final int RED = 0xFF5555;
  private static final int GREY = 0x9FB0D6;
  private static final LearningCatalog CATALOG = LearningCatalog.loadDefault();
  private static final SpellCatalog SPELLS = new SpellCatalog();

  private static final Map<String, LearningNet.TrackView> TRACKS = new LinkedHashMap<>();
  private static final Map<String, Long> COOLDOWN_UNTIL = new LinkedHashMap<>();
  private static final Map<String, Integer> SPELL_LEVELS = new LinkedHashMap<>();
  private static final Map<String, String> SPELL_BINDINGS = new LinkedHashMap<>();
  private static String activeTrack = "en";
  private static boolean debug;
  private static LearningNet.Feedback lastFeedback;
  private static volatile boolean listening;
  private static volatile Thread voiceThread;
  private static String starterSpell = "";
  private static String equippedSpell = "";
  private static int progressPoints;
  private static String trialTrack = "";
  private static String trialSpell = "";
  private static int trialSuccesses;
  private static int trialRequired;
  private static boolean starterNoticeShown;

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
    activeTrack = sync.activeTrack();
    debug = sync.debug();
    SPELL_LEVELS.clear();
    if (sync.spellLevels() != null) {
      SPELL_LEVELS.putAll(sync.spellLevels());
    }
    starterSpell = sync.starterSpell() == null ? "" : sync.starterSpell();
    equippedSpell = sync.equippedSpell() == null ? "" : sync.equippedSpell();
    if (equippedSpell.isBlank()) {
      equippedSpell = starterSpell;
    }
    SPELL_BINDINGS.clear();
    if (sync.spellBindings() != null) {
      SPELL_BINDINGS.putAll(sync.spellBindings());
    }
    progressPoints = sync.progressPoints();
    trialTrack = sync.trialTrack() == null ? "" : sync.trialTrack();
    trialSpell = sync.trialSpell() == null ? "" : sync.trialSpell();
    trialSuccesses = sync.trialSuccesses();
    trialRequired = sync.trialRequired();
    Minecraft mc = Minecraft.getInstance();
    if (starterSpell.isBlank() && !starterNoticeShown) {
      Notices.add(
          Component.literal(
              "[Learning] Choose your starter spell in /learn skills (Codex → Skills)."),
          GOLD,
          6);
      starterNoticeShown = true;
    }
    if (mc.screen instanceof LearningScreen screen) {
      screen.refresh();
    }
    if (mc.screen instanceof SkillBookScreen screen) {
      screen.refresh();
    }
    if (mc.screen instanceof TheoryScreen screen) {
      screen.refresh();
    }
    if (mc.screen instanceof SpellCastScreen screen) {
      screen.onSync();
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
    debug = false;
    lastFeedback = null;
    listening = false;
    SPELL_LEVELS.clear();
    SPELL_BINDINGS.clear();
    starterSpell = "";
    equippedSpell = "";
    progressPoints = 0;
    trialTrack = "";
    trialSpell = "";
    trialSuccesses = 0;
    trialRequired = 0;
    starterNoticeShown = false;
    Thread activeVoice = voiceThread;
    voiceThread = null;
    if (activeVoice != null) {
      activeVoice.interrupt();
    }
  }

  public static void openScreen() {
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    Minecraft.getInstance().setScreen(new LearningScreen());
  }

  public static void openCastScreen() {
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
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    Minecraft.getInstance().setScreen(new TheoryScreen(activeTrack));
  }

  public static void openMobCodex() {
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    Minecraft.getInstance().setScreen(new MobGradeScreen());
  }

  public static void openSkillBook() {
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    Minecraft.getInstance().setScreen(new SkillBookScreen());
  }

  public static void sendChooseSpell(String spellId) {
    LearningNet.toServer(new LearningNet.ChooseSpell(spellId));
  }

  public static void startSkillTest(String spellId) {
    if (blockedByBattle()) {
      Notices.add(Component.literal("[Learning] Finish the current battle/exam first."), GOLD, 4);
      return;
    }
    LearningNet.TrackView view = activeView();
    if (view == null) {
      openScreen();
      return;
    }
    LearningNet.toServer(new LearningNet.StartSkillTest(spellId));
    Minecraft.getInstance().setScreen(new SpellCastScreen(view));
  }

  public static void cancelSkillTest() {
    LearningNet.toServer(new LearningNet.CancelSkillTest());
  }

  public static void sendEquipSpell(String spellId) {
    LearningNet.toServer(new LearningNet.EquipSpell(spellId));
  }

  private static boolean blockedByBattle() {
    return Session.inBattle() || ClientBattle.locked();
  }

  public static void sendAttempt(String track, String wordId, String answer, int source) {
    LearningNet.toServer(new LearningNet.Attempt(track, wordId, answer, source));
  }

  public static void quickCast() {
    if (Session.inBattle() || ClientBattle.locked()) {
      Notices.add(Component.literal("[Learning] Spells are disabled during a battle."), GREY, 3);
      return;
    }
    if (!debug) {
      Notices.add(
          Component.literal(
              "[Learning] Spells are voice-only: press V and say the bound word. Opening Spell Book."),
          GOLD,
          5);
      openSkillBook();
      return;
    }
    LearningNet.TrackView view = activeView();
    if (view == null) {
      openScreen();
      return;
    }
    LearningNet.toServer(new LearningNet.Cast(view.track()));
  }

  public static void startVoice() {
    Minecraft mc = Minecraft.getInstance();
    if (Session.inBattle() || ClientBattle.locked()) {
      Notices.add(
          Component.literal("[Learning] Voice spells are disabled during a battle."), GREY, 3);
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
    if (listening) {
      Notices.add(Component.literal("[Learning] Already listening..."), GOLD, 3);
      return;
    }

    String lang = pack.language();
    if (!Voice.ready(lang)) {
      // Retry a failed load on the next request instead of staying broken until restart.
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
      return;
    }

    List<String> grammar = new ArrayList<>();
    for (var word : pack.words()) {
      grammar.add(word.word());
      grammar.addAll(word.accept());
    }

    listening = true;
    Notices.add(Component.literal("[Learning] Say the word for: " + view.prompt()), GOLD, 4);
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
                        Notices.add(
                            Component.literal("[Learning] I did not hear a word."), GOLD, 4);
                      } else if (confidence < 0.65F) {
                        Notices.add(
                            Component.literal(
                                "[Learning] I did not quite catch that. Try again clearly."),
                            GOLD,
                            4);
                      } else {
                        sendAttempt(view.track(), view.wordId(), result, 1);
                      }
                    });
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              } catch (Exception e) {
                FreestyleMod.LOGGER.warn("Voice learning failed: {}", e.toString());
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

  public static void sendSetTrack(String track) {
    LearningNet.toServer(new LearningNet.SetTrack(track));
  }

  public static void sendSetProgram(String program) {
    LearningNet.toServer(new LearningNet.SetProgram(program));
  }

  public static void startGuidedPractice(String track, String wordId) {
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

  public static void showHelp() {
    Notices.add(
        Component.literal(
            "[Learning] V voice cast · R spell book · K codex · screens: Type recall / Spells / Theory / Mobs"),
        GOLD,
        8);
    Notices.add(
        Component.literal(
            "[Learning] /learn en|de|program|type|voice|skills|theory|stats|sync|mobs|reset"),
        GREY,
        8);
  }

  public static void showProgram() {
    List<LearningNet.TrackView> views = views();
    String program =
        views.size() >= 2 ? "both" : (views.size() == 1 ? views.get(0).track() : "both");
    Notices.add(
        Component.literal(
            "[Learning] Program: " + program + " — use /learn program en|de|both or Codex button"),
        GOLD,
        5);
  }

  public static void resetProgress() {
    LearningNet.toServer(new LearningNet.Reset());
  }

  public static void resetConfirmHint() {
    Notices.add(
        Component.literal(
            "[Learning] Reset erases words, spells and theory. Type /learn reset confirm to continue."),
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

  public static int spellLevel(String spellId) {
    return spellId == null ? 0 : SPELL_LEVELS.getOrDefault(spellId, 0);
  }

  public static String starterSpell() {
    return starterSpell;
  }

  public static String equippedSpell() {
    return equippedSpell == null || equippedSpell.isBlank() ? starterSpell : equippedSpell;
  }

  /** Voice-word bindings for the active track: spell id -> bound word id. */
  public static Map<String, String> spellBindings() {
    return Map.copyOf(SPELL_BINDINGS);
  }

  public static String boundSpellForWord(String track, String wordId) {
    if (track == null || wordId == null || !track.equals(activeTrack)) {
      return "";
    }
    for (Map.Entry<String, String> entry : SPELL_BINDINGS.entrySet()) {
      if (wordId.equals(entry.getValue())) {
        return entry.getKey();
      }
    }
    return "";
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

  public static String shortSpellName(String spell) {
    if (spell == null) {
      return "Spell";
    }
    return switch (spell) {
      case "dash" -> "Dash";
      case "haste" -> "Haste";
      case "prospect" -> "Prospect";
      default -> spellName(spell);
    };
  }

  public static String trialSpell() {
    return trialSpell;
  }

  public static String trialTrack() {
    return trialTrack;
  }

  public static int trialSuccesses() {
    return trialSuccesses;
  }

  public static int trialRequired() {
    return trialRequired;
  }

  public static boolean isTrialActive() {
    return trialSpell != null && !trialSpell.isBlank();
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

  public static String spellName(String spell) {
    return SPELLS.displayName(spell);
  }

  public static void renderHud(GuiGraphics g, int width, int height) {
    if (ClientBattle.locked() || Session.inBattle() || effectiveScreen()) {
      return;
    }
    LearningNet.TrackView view = activeView();
    if (view == null) {
      return;
    }
    Minecraft mc = Minecraft.getInstance();
    int x = 6;
    int y = 6;
    int w = 270;
    boolean trialHere = isTrialActive() && trialTrack.equals(view.track());
    boolean listen = listening();
    int h = 50 + (trialHere ? 12 : 0) + (listen ? 12 : 0);
    g.fill(x, y, x + w, y + h, 0xC8101624);
    g.renderOutline(x, y, w, h, 0xFF345078);
    String countdown = "en".equals(view.track()) ? examCountdown() : "";
    String head =
        (countdown.isBlank() ? "LEARN" : countdown)
            + (debug ? " [DEBUG]" : "")
            + " · "
            + view.track().toUpperCase(java.util.Locale.ROOT)
            + " · "
            + view.charges()
            + " charges"
            + (view.dailyGoal() > 0
                ? " · today " + view.dailyCorrect() + "/" + view.dailyGoal()
                : "")
            + (view.dayStreak() > 0 ? " · streak " + view.dayStreak() : "");
    g.drawString(mc.font, clip(mc, head, w - 10), x + 5, y + 5, GOLD, false);
    String prompt = "Word: " + view.prompt();
    g.drawString(mc.font, clip(mc, prompt, w - 10), x + 5, y + 18, 0xFFE6EAFF, false);
    long cooldown = debug ? 0L : cooldownRemainingMs(view.track());
    String bound = boundSpellForWord(view.track(), view.wordId());
    String hint;
    int hintColor = cooldown > 0 ? GOLD : GREY;
    if (starterSpell.isBlank()) {
      hint = "Choose starter: /learn skills";
    } else if (debug) {
      hint = "[R] debug cast · [V] voice · [K] codex";
    } else if (!bound.isBlank()) {
      WordEntry boundWord = wordEntry(view.track(), view.wordId());
      int boundLevel = spellLevel(bound);
      int difficulty = boundDifficulty(boundWord, bound);
      String state =
          boundLevel <= 0
              ? "locked"
              : (cooldown > 0 ? "CD " + ((cooldown + 999L) / 1000L) + "s" : "ready");
      hint =
          "[V] "
              + shortSpellName(bound)
              + (boundLevel > 0 ? " Lv" + boundLevel : "")
              + " ["
              + WordDifficulty.label(difficulty)
              + "] "
              + state;
      if (boundLevel > 0 && cooldown <= 0) {
        hintColor = GREY;
      }
    } else {
      hint = "[V] voice recall · [K] spells";
    }
    g.drawString(mc.font, clip(mc, hint, w - 10), x + 5, y + 32, hintColor, false);
    int extraY = y + 43;
    if (trialHere) {
      String trial =
          "SKILL TEST "
              + trialSuccesses
              + "/"
              + trialRequired
              + " · "
              + spellName(trialSpell)
              + " · cancel in Skills";
      g.drawString(mc.font, clip(mc, trial, w - 10), x + 5, extraY, GOLD, false);
      extraY += 12;
    }
    if (listen) {
      g.drawString(mc.font, "LISTENING...", x + 5, extraY, GREEN, false);
    }
  }

  private static boolean effectiveScreen() {
    return Minecraft.getInstance().screen != null;
  }

  private static String clip(Minecraft mc, String text, int maxWidth) {
    if (mc.font.width(text) <= maxWidth) {
      return text;
    }
    String suffix = "...";
    int end = text.length();
    while (end > 1 && mc.font.width(text.substring(0, end) + suffix) > maxWidth) {
      end--;
    }
    return text.substring(0, end) + suffix;
  }
}
