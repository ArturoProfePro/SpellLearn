package com.spelllearn.mod.client;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.migration.LegacyMigration;
import com.spelllearn.mod.server.JudgeConfig;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import net.minecraftforge.fml.loading.FMLPaths;

public final class ClientConfig {
  private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("spelllearn-client.properties");
  public static int latencyMs = 0;
  public static String mic = "";
  public static boolean fancyHud = true;
  public static boolean coldFx = true;
  public static boolean saveAudio = false;
  public static boolean discordListeningMode = true;
  public static String blindTimer = "off";
  public static String aiKey = "";
  static final String MODEL_FAST = "gemini-3.8-flash";
  static final String MODEL_ACCURATE = "gemini-4-argon";
  public static String aiModelFast = "gemini-3.8-flash";
  public static String aiModelAccurate = "gemini-4-argon";
  public static String groqKey = "";
  public static String groqModel = JudgeConfig.groqDefault();
  public static String opencodeKey = "";
  public static String opencodeModel = "mimo-v2.6-flash";
  public static String customUrl = "";
  public static String customKey = "";
  public static String customModel = "";
  public static String proxy = "";
  public static String premiumKey = "";
  public static double aiWeight = 0.6;
  public static int aiTimeoutFastS = 55;
  public static int aiTimeoutS = 75;

  private ClientConfig() {}

  public static void load() {
    LegacyMigration.migrateClientConfig(FMLPaths.CONFIGDIR.get(), FILE);
    if (!Files.exists(FILE)) {
      save();
    } else {
      Properties p = read();
      if (p != null) {
        latencyMs = (int) Math.round(num(p, "latency_ms", latencyMs));
        mic = p.getProperty("mic", mic);
        fancyHud = bool(p, "fancyHud", fancyHud);
        coldFx = bool(p, "coldFx", coldFx);
        saveAudio = bool(p, "save_audio", saveAudio);
        discordListeningMode = bool(p, "discord_listening_mode", discordListeningMode);
        blindTimer = normalizeBlindTimer(p.getProperty("blind_timer", blindTimer));
        aiKey = p.getProperty("ai_key", aiKey).trim();
        groqKey = p.getProperty("groq_key", groqKey).trim();
        aiModelFast = p.getProperty("ai_model_fast", aiModelFast).trim();
        if (aiModelFast.isEmpty()) {
          aiModelFast = "gemini-3.8-flash";
        }

        aiModelAccurate = p.getProperty("ai_model_accurate", aiModelAccurate).trim();
        if (aiModelAccurate.isEmpty()) {
          aiModelAccurate = "gemini-4-argon";
        }

        groqModel = p.getProperty("groq_model", groqModel).trim();
        if (groqModel.isEmpty()) {
          groqModel = JudgeConfig.groqDefault();
        }

        opencodeKey = p.getProperty("opencode_key", opencodeKey).trim();
        opencodeModel = p.getProperty("opencode_model", opencodeModel).trim();
        if (opencodeModel.isEmpty()) {
          opencodeModel = "mimo-v2.6-flash";
        }

        customUrl = p.getProperty("custom_url", customUrl).trim();
        customKey = p.getProperty("custom_key", customKey).trim();
        customModel = p.getProperty("custom_model", customModel).trim();
        proxy = p.getProperty("proxy", proxy).trim();
        premiumKey = JudgeConfig.premium(p.getProperty("premium_key", premiumKey));
        aiWeight = Math.max(0.0, Math.min(1.0, num(p, "ai_weight", aiWeight)));
        aiTimeoutFastS =
            (int)
                Math.max(
                    5L, Math.min(120L, Math.round(num(p, "ai_timeout_fast_s", aiTimeoutFastS))));
        aiTimeoutS =
            (int) Math.max(5L, Math.min(120L, Math.round(num(p, "ai_timeout_s", aiTimeoutS))));
        boolean old = p.containsKey("ai_model") || !p.containsKey("ai_model_fast");
        if (old) {
          SpellLearnMod.LOGGER.info(
              "Client config: judge models fast={} accurate={}", aiModelFast, aiModelAccurate);
        }

        if (p.containsKey("alias")
            || p.containsKey("ai_on")
            || old
            || !p.containsKey("groq_key")
            || !p.containsKey("proxy")) {
          save();
        }
      }
    }
  }

  public static String normalizeBlindTimer(String raw) {
    if (raw == null) {
      return "off";
    }
    String s = raw.strip().toLowerCase(Locale.ROOT);
    return switch (s) {
      case "on", "true", "all" -> "on";
      case "auto", "boss", "hard" -> "auto";
      default -> "off";
    };
  }

  public static boolean isBlindTimerActive(int tier) {
    return "on".equals(blindTimer) || ("auto".equals(blindTimer) && tier >= 3);
  }

  public static boolean hasCustom() {
    return !customUrl.isBlank() && !customModel.isBlank();
  }

  public static boolean judgeReady(String mode) {
    if (!premiumKey.isBlank()) {
      return true;
    } else {
      return "accurate".equals(mode)
          ? !aiKey.isBlank() || !opencodeKey.isBlank()
          : !aiKey.isBlank() || !groqKey.isBlank() || !opencodeKey.isBlank() || hasCustom();
    }
  }

  private static Properties read() {
    if (!Files.exists(FILE)) {
      return null;
    }

    Properties p = new Properties();

    try (Reader r = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
      p.load(r);
      return p;
    } catch (Exception e) {
      return null;
    }
  }

  private static double num(Properties p, String key, double def) {
    String v = p.getProperty(key);
    if (v == null) {
      return def;
    }

    try {
      return Double.parseDouble(v.trim().replace(',', '.'));
    } catch (NumberFormatException e) {
      return def;
    }
  }

  private static boolean bool(Properties p, String key, boolean def) {
    String v = p.getProperty(key);
    if (v == null) {
      return def;
    }

    v = v.trim().toLowerCase(Locale.ROOT);
    return v.equals("true") ? true : (v.equals("false") ? false : def);
  }

  public static void save() {
    Properties p = read();
    if (p == null) {
      p = new Properties();
    }

    p.remove("alias");
    p.remove("ai_on");
    p.remove("ai_model");
    p.setProperty("latency_ms", Integer.toString(latencyMs));
    p.setProperty("mic", mic);
    p.setProperty("fancyHud", Boolean.toString(fancyHud));
    p.setProperty("coldFx", Boolean.toString(coldFx));
    p.setProperty("save_audio", Boolean.toString(saveAudio));
    p.setProperty("discord_listening_mode", Boolean.toString(discordListeningMode));
    p.setProperty("blind_timer", normalizeBlindTimer(blindTimer));
    p.setProperty("ai_key", aiKey);
    p.setProperty("groq_key", groqKey);
    p.setProperty("groq_model", groqModel);
    p.setProperty("opencode_key", opencodeKey);
    p.setProperty("opencode_model", opencodeModel);
    p.setProperty("custom_url", customUrl);
    p.setProperty("custom_key", customKey);
    p.setProperty("custom_model", customModel);
    p.putIfAbsent("custom_audio", "chat");
    p.setProperty("proxy", proxy);
    p.setProperty("premium_key", premiumKey);
    p.setProperty("ai_model_fast", aiModelFast);
    p.setProperty("ai_model_accurate", aiModelAccurate);
    p.setProperty("ai_weight", Double.toString(aiWeight));
    p.setProperty("ai_timeout_fast_s", Integer.toString(aiTimeoutFastS));
    p.setProperty("ai_timeout_s", Integer.toString(aiTimeoutS));

    try (Writer w = Files.newBufferedWriter(FILE, StandardCharsets.UTF_8)) {
      p.store(
          w,
          "SpellLearn\nai_key - Gemini API key (aistudio.google.com/apikey), needed for the AI examiner\ngroq_key - free Groq API key (console.groq.com/keys): when set, the FAST examiner goes through Groq;\n  the accurate examiner is Gemini only. Optional: groq_model, groq_whisper\nopencode_key - OpenCode Go API key (oc_sk_...): when set, OpenCode Go audio is first transcribed with\n  opencode_model (default mimo-v2.6-flash), then judged as text with deepseek-v4.1-flash-fast (fallback: deepseek-v4.1-flash). No URL needed.\nai_weight - share of the AI score in the result, 0..1\nai_model_fast / ai_model_accurate - Gemini models of the fast and accurate examiner; ai_timeout_fast_s / ai_timeout_s - their timeouts (accurate default 60 s)\ncustom_url / custom_key / custom_model - your own chat-completions API (OpenRouter: https://openrouter.ai/api/v1):\n  when url and model are set, the FAST examiner goes there instead of Groq and Gemini\n  OpenCode Go: set opencode_key (oc_sk_...) instead; opencode_model defaults to mimo-v2.6-flash\n  custom_audio=chat - the recording is sent inside the chat message (the model must accept audio);\n  custom_audio=whisper - it is transcribed first at custom_url/audio/transcriptions (model custom_whisper)\nproxy - HTTP proxy for all examiner requests: host:port (e.g. 127.0.0.1:10809) or login:password@host:port; SOCKS is not supported\npremium_key - premium key from the mod author (VKM-...): both examiners then go through the VKM server, no other keys needed\nsave_audio - save your recorded turn as WAV in config/spelllearn-recordings for review/debugging\ndiscord_listening_mode - true/false, default true: during IELTS Listening (English) and Deutsch Hören exams Discord audio and the microphone are muted, then restored to their previous state (a microphone that was off stays off); change it in AI Settings → Discord\nKeys, custom API and proxy can be edited in the game: AI Settings button in the main menu, pause menu, world creation screen, K Codex (H) or Mods → SpellLearn → Config\nCandidate name and examiner mode are chosen once per world on the start screen, not here");
    } catch (Exception var6) {
    }
  }
}
