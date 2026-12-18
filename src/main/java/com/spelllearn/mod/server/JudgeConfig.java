package com.spelllearn.mod.server;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.migration.LegacyMigration;
import java.io.Reader;
import java.io.Writer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

public final class JudgeConfig {
  private static final String CLIENT_FILE = "spelllearn-client.properties";
  private static final String SERVER_FILE = "spelllearn-server.properties";
  public static final String OPENCODE_URL = "https://opencode.ai/inference/go/openai/v1";
  static final String opencodeSession = "spelllearn-" + UUID.randomUUID();
  static String aiKey = "";
  static String modelFast = "gemini-3.8-flash";
  static String modelAccurate = "gemini-4-argon";
  static String groqKey = "";
  static String groqModel = groqDefault();
  static String groqWhisper = "whisper-large-v3";
  static String opencodeKey = "";
  static String opencodeModel = "mimo-v2.6-flash";
  static String customUrl = "";
  static String customKey = "";
  static String customModel = "";
  static String customAudio = "chat";
  static String customWhisper = "whisper-1";
  static InetSocketAddress proxy;
  static String proxyUser = "";
  static String proxyPass = "";
  public static final String PREMIUM_URL = "https://app.vkmmods.com:8443/judge";
  static String premiumKey = "";
  static String premiumUrl = "https://app.vkmmods.com:8443/judge";
  static int timeoutFastS = 55;
  static int timeoutS = 75;
  static String serverJudge = "rhythm";
  static boolean saveAudio = false;

  private JudgeConfig() {}

  public static String groqDefault() {
    return String.join("", "open", "ai/gpt-oss-120b");
  }

  static boolean dedicated() {
    return FMLEnvironment.dist.isDedicatedServer();
  }

  static boolean hasKey() {
    return !aiKey.isBlank();
  }

  static boolean hasGroq() {
    return !groqKey.isBlank();
  }

  static boolean hasOpenCode() {
    return !opencodeKey.isBlank();
  }

  static boolean hasCustom() {
    return !customUrl.isBlank() && !customModel.isBlank();
  }

  /** True when the custom chat-completions URL points at the OpenCode inference gateway. */
  static boolean opencode() {
    return customUrl.contains("opencode.ai/inference/");
  }

  public static boolean premiumFast(String key) {
    return key != null && key.startsWith("VKM-FLASH-");
  }

  static boolean hasPremium() {
    return !premiumKey.isBlank();
  }

  public static String premium(String v) {
    return v == null ? "" : v.replaceAll("[^A-Za-z0-9-]", "").toUpperCase(Locale.ROOT);
  }

  static boolean groq(String mode) {
    return !hasPremium()
        && (hasOpenCode() || (!"accurate".equals(mode) && (hasCustom() || hasGroq())));
  }

  static boolean ready(String mode) {
    return hasPremium()
        || ("accurate".equals(mode)
            ? hasKey() || hasOpenCode()
            : hasKey() || hasGroq() || hasOpenCode() || hasCustom());
  }

  static String model(String mode) {
    return hasPremium()
        ? "vkm-" + mode
        : (groq(mode) ? Groq.model() : ("accurate".equals(mode) ? modelAccurate : modelFast));
  }

  public static String url(String v) {
    String s = v == null ? "" : v.strip();
    if (s.isEmpty()) {
      return "";
    }

    if (!s.contains("://")) {
      s = "https://" + s;
    }

    while (s.endsWith("/")) {
      s = s.substring(0, s.length() - 1);
    }

    if (s.endsWith("/chat/completions")) {
      s = s.substring(0, s.length() - "/chat/completions".length());
    }

    return s;
  }

  public static String[] proxy(String v) {
    String s = v == null ? "" : v.strip();
    if (s.isEmpty()) {
      return null;
    }

    int scheme = s.indexOf("://");
    if (scheme >= 0) {
      if (!s.regionMatches(true, 0, "http", 0, 4)) {
        return null;
      }

      s = s.substring(scheme + 3);
    }

    while (s.endsWith("/")) {
      s = s.substring(0, s.length() - 1);
    }

    String user = "";
    String pass = "";
    int at = s.lastIndexOf(64);
    if (at >= 0) {
      String cred = s.substring(0, at);
      int c = cred.indexOf(58);
      user = c < 0 ? cred : cred.substring(0, c);
      pass = c < 0 ? "" : cred.substring(c + 1);
      s = s.substring(at + 1);
    }

    String[] part = s.split(":", -1);
    if (at < 0 && part.length == 4) {
      user = part[2];
      pass = part[3];
    } else if (part.length != 2) {
      return null;
    }

    if (part[0].isBlank()) {
      return null;
    }

    try {
      int port = Integer.parseInt(part[1].strip());
      return port >= 1 && port <= 65535
          ? new String[] {part[0].strip(), Integer.toString(port), user, pass}
          : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  static int timeoutS(String mode) {
    return "accurate".equals(mode) ? Math.max(60, timeoutS) : Math.max(45, timeoutFastS);
  }

  public static void load() {
    boolean server = dedicated();
    Path configDir = FMLPaths.CONFIGDIR.get();
    Path file = configDir.resolve(server ? SERVER_FILE : CLIENT_FILE);
    if (server) {
      LegacyMigration.migrateServerConfig(configDir, file);
    } else {
      LegacyMigration.migrateClientConfig(configDir, file);
    }
    Properties p = new Properties();
    if (Files.exists(file)) {
      try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
        p.load(r);
      } catch (Exception e) {
        SpellLearnMod.LOGGER.warn("Judge config unreadable: {}", file.getFileName());
      }
    } else if (server) {
      writeDefaults(file);
    }

    aiKey = p.getProperty("ai_key", "").trim();
    modelFast = or(p.getProperty("ai_model_fast"), "gemini-3.8-flash");
    modelAccurate = or(p.getProperty("ai_model_accurate"), "gemini-4-argon");
    timeoutFastS = seconds(p.getProperty("ai_timeout_fast_s"), 55);
    timeoutS = seconds(p.getProperty("ai_timeout_s"), 75);
    saveAudio = bool(p.getProperty("save_audio"), saveAudio);
    serverJudge = WorldSetup.mode(p.getProperty("judge", "rhythm").trim());
    groqKey = p.getProperty("groq_key", "").trim();
    groqModel = or(p.getProperty("groq_model"), groqDefault());
    groqWhisper = or(p.getProperty("groq_whisper"), "whisper-large-v3");
    opencodeKey = p.getProperty("opencode_key", "").trim();
    opencodeModel = or(p.getProperty("opencode_model"), "mimo-v2.6-flash");
    customUrl = url(p.getProperty("custom_url"));
    customKey = p.getProperty("custom_key", "").trim();
    customModel = p.getProperty("custom_model", "").trim();
    customAudio =
        "whisper".equalsIgnoreCase(p.getProperty("custom_audio", "").trim()) ? "whisper" : "chat";
    customWhisper = or(p.getProperty("custom_whisper"), "whisper-1");
    String px = p.getProperty("proxy", "").trim();
    String[] via = proxy(px);
    proxy =
        via == null ? null : InetSocketAddress.createUnresolved(via[0], Integer.parseInt(via[1]));
    proxyUser = via == null ? "" : via[2];
    proxyPass = via == null ? "" : via[3];
    if (proxy == null && !px.isEmpty()) {
      SpellLearnMod.LOGGER.warn("Judge config: proxy is not host:port of an HTTP proxy, ignored");
    }

    premiumKey = premium(p.getProperty("premium_key"));
    String pu = url(p.getProperty("premium_url"));
    premiumUrl = pu.isEmpty() ? "https://app.vkmmods.com:8443/judge" : pu;
    AiJudge.reset();
    SpellLearnMod.LOGGER.info(
        "Judge config file={} key={} fast={} accurate={} groq={}{} opencode={}{} custom={}{} proxy={} premium={}{} save_audio={}",
        new Object[] {
          file.getFileName(),
          hasKey() ? "set" : "none",
          modelFast,
          modelAccurate,
          hasGroq() ? "set" : "none",
          hasGroq() ? " groq_model=" + groqModel + " whisper=" + groqWhisper : "",
          hasOpenCode() ? "set" : "none",
          hasOpenCode() ? " opencode_model=" + opencodeModel : "",
          hasCustom() ? "set" : "none",
          hasCustom() ? " custom_model=" + customModel + " audio=" + customAudio : "",
          proxy != null ? "set" : "none",
          hasPremium() ? "set" : "none",
          server ? " judge=" + serverJudge : "",
          saveAudio
        });
  }

  private static String or(String v, String def) {
    return v != null && !v.isBlank() ? v.trim() : def;
  }

  private static boolean bool(String v, boolean def) {
    if (v == null) {
      return def;
    }

    String s = v.trim().toLowerCase(Locale.ROOT);
    return s.equals("true") ? true : (s.equals("false") ? false : def);
  }

  private static int seconds(String v, int def) {
    if (v == null) {
      return def;
    }

    try {
      return (int)
          Math.max(
              5L,
              Math.min(
                  120L, Math.round(Double.parseDouble(v.trim().replace((char) 44, (char) 46)))));
    } catch (NumberFormatException e) {
      return def;
    }
  }

  private static void writeDefaults(Path file) {
    Properties p = new Properties();
    p.setProperty("judge", "rhythm");
    p.setProperty("ai_key", "");
    p.setProperty("ai_model_fast", modelFast);
    p.setProperty("ai_model_accurate", modelAccurate);
    p.setProperty("ai_timeout_fast_s", Integer.toString(timeoutFastS));
    p.setProperty("ai_timeout_s", Integer.toString(timeoutS));
    p.setProperty("groq_key", "");
    p.setProperty("groq_model", groqModel);
    p.setProperty("groq_whisper", groqWhisper);
    p.setProperty("opencode_key", "");
    p.setProperty("opencode_model", opencodeModel);
    p.setProperty("custom_url", "");
    p.setProperty("custom_key", "");
    p.setProperty("custom_model", "");
    p.setProperty("custom_audio", "chat");
    p.setProperty("proxy", "");
    p.setProperty("premium_key", "");
    p.setProperty("save_audio", "false");

    try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
      p.store(
          w,
          "SpellLearn server\njudge - judge of this server: fast | accurate | rhythm (players choose their race and exams)\nai_key - Gemini API key (aistudio.google.com/apikey); without any key the AI judge works as rhythm\ngroq_key - free Groq API key (console.groq.com/keys): when set, the FAST judge goes through Groq\n  (groq_whisper transcribes, groq_model judges the text); the accurate judge is Gemini only\nopencode_key - OpenCode Go API key (oc_sk_...): when set, audio is transcribed with opencode_model\n  (default mimo-v2.6-flash) and judged as text with deepseek-v4.1-flash-fast (fallback: deepseek-v4.1-flash)\ncustom_url / custom_key / custom_model - your own chat-completions API (OpenRouter: https://openrouter.ai/api/v1):\n  when url and model are set, the FAST judge goes there instead of Groq and Gemini\n  OpenCode Go: set opencode_key (oc_sk_...) instead; opencode_model defaults to mimo-v2.6-flash\n  custom_audio=chat - the recording is sent inside the chat message (the model must accept audio);\n  custom_audio=whisper - it is transcribed first at custom_url/audio/transcriptions (model custom_whisper)\nproxy - HTTP proxy for all judge requests: host:port or login:password@host:port (SOCKS is not supported)\npremium_key - premium key from the mod author (VKM-...): both judges then go through the VKM server,\n  no other keys, custom API or VPN are needed\nsave_audio - save every player's received turn to config/spelllearn-recordings/server (WAV)\nai_model_fast / ai_model_accurate - Gemini models; ai_timeout_fast_s / ai_timeout_s - their timeouts (accurate default 60 s)\nRestart the server after editing");
    } catch (Exception var7) {
    }
  }
}
