package com.freestyle.mod.client;

import com.freestyle.mod.FreestyleMod;
import com.freestyle.mod.battle.Layer;
import com.freestyle.mod.battle.Round;
import com.freestyle.mod.server.AiJudge;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.loading.FMLPaths;

public final class BattleLog {
  public static final int KEEP = 30;
  private static final String FILE = "freestyle_battles.json";
  private static final Path DIR = FMLPaths.CONFIGDIR.get().resolve("freestyle-battles");
  private static final Gson GSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
  private static Path loadedFile;
  private static List<BattleLog.Entry> entries = new ArrayList<>();

  private BattleLog() {}

  static Path file() {
    Minecraft mc = Minecraft.getInstance();
    if (mc.getSingleplayerServer() != null) {
      return mc.getSingleplayerServer()
          .getWorldPath(LevelResource.ROOT)
          .toAbsolutePath()
          .normalize()
          .resolve("freestyle_battles.json");
    }

    ServerData server = mc.getCurrentServer();
    String key = server == null ? "unknown" : "mp_" + server.ip;
    return DIR.resolve(key.replaceAll("[^\\p{L}\\p{N}._-]", "_") + ".json");
  }

  static synchronized void forget() {
    loadedFile = null;
    entries = new ArrayList<>();
  }

  static synchronized List<BattleLog.Entry> entries() {
    load();
    List<BattleLog.Entry> out = new ArrayList<>(entries);
    Collections.reverse(out);
    return out;
  }

  private static void load() {
    Path file = file();
    if (!file.equals(loadedFile)) {
      loadedFile = file;
      entries = new ArrayList<>();
      if (Files.exists(file)) {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
          List<BattleLog.Entry> read =
              (List<BattleLog.Entry>)
                  GSON.fromJson(r, (new TypeToken<List<BattleLog.Entry>>() {}).getType());
          if (read != null) {
            entries = new ArrayList<>(read);
          }
        } catch (Exception e) {
          FreestyleMod.LOGGER.warn("Battle log unreadable {}: {}", file, e.toString());
        }
      }
    }
  }

  static synchronized void record(Session s) {
    if (s.plan != null && s.round != null) {
      load();
      BattleLog.Entry e = new BattleLog.Entry();
      e.time = System.currentTimeMillis();
      e.id = s.plan.id();
      e.player = ShowHud.alias();
      e.mobType = s.plan.mobType();
      e.mobName = s.plan.mobName().getString();
      e.mobAlias = s.plan.mobAlias();
      e.tier = s.plan.tier();
      e.stage = s.plan.stage();
      e.challenge = s.plan.challenge();
      e.challengeMax = s.plan.challengeMax();
      e.beat = s.beat.id();
      e.beatTitle = s.beat.title();
      e.won = s.won;
      e.ai = s.ai;
      e.mobAccuracy = s.mobAccuracy;
      boolean changed = ClientBattle.loyaltyId == s.plan.id();
      e.loyaltyFrom = changed ? ClientBattle.loyaltyFrom : s.plan.loyalty();
      e.loyaltyTo = changed ? ClientBattle.loyaltyTo : s.plan.loyalty();
      e.rhythm = s.rhythm;
      e.total = s.finalAccuracy;
      e.threshold = s.plan.threshold();
      e.weight = (float) ClientConfig.aiWeight;
      e.intro = s.plan.intro();
      e.mobReply = s.mobLine;
      e.verses = new ArrayList<>(s.plan.verses());
      e.altLang = s.plan.alt().lang();
      e.mobAliasAlt = s.plan.alt().mobAlias();
      e.versesAlt = new ArrayList<>(s.plan.alt().verses());
      e.partner = s.plan.duo().partner();
      int per = Math.max(1, s.plan.playerLines());
      List<AiJudge.LineVerdict> judged = s.verdict == null ? List.of() : s.verdict.lines();

      for (int i = 0; i < s.round.lines.size(); i++) {
        Round.Line l = s.round.lines.get(i);
        BattleLog.Line line = new BattleLog.Line();
        line.word = l.word;
        line.wordAlt = Layer.at(s.plan.alt().words(), i / per, i % per, "");
        line.grade = l.grade.name();
        line.heard = new ArrayList<>(l.heard);
        if (l.partner) {
          line.by = s.plan.duo().partner();
        }

        if (i < judged.size()) {
          line.said = judged.get(i).said();
          line.hit = judged.get(i).hit() ? 1 : 0;
          line.fit = judged.get(i).fit();
        }

        e.lines.add(line);
      }

      if (s.verdict != null) {
        e.judge = "ok";
        e.score = s.verdict.score();
        e.wordsHit = s.verdict.wordsHit();
        e.mobRoast = s.verdict.mobScore();
        e.coherence = s.verdict.coherence();
        e.transcript = s.verdict.transcript();
        e.comment = s.verdict.comment();
        e.commentAlt = s.verdict.commentAlt();
        e.bestLine = s.verdict.bestLine();
      } else if (s.judgeFailed) {
        e.judge = "failed";
        e.judgeError = s.judgeError;
      }

      if (s.plan.isPvp()) {
        e.pvp = true;
        e.loyaltyFrom = null;
        e.loyaltyTo = null;
        List<String> words = s.plan.verses().get(0);

        for (int i = 0; i < words.size(); i++) {
          BattleLog.Line line = new BattleLog.Line();
          line.word = words.get(i);
          line.wordAlt = Layer.at(s.plan.alt().verses(), 0, i, "");
          if (i < s.rivalHeard.size()) {
            line.said = s.rivalHeard.get(i).said();
            line.hit = s.rivalHeard.get(i).hit() ? 1 : 0;
            line.fit = s.rivalHeard.get(i).fit();
          }

          e.rivalLines.add(line);
        }
      }

      entries.add(e);

      while (entries.size() > 30) {
        entries.remove(0);
      }

      if (save()) {
        FreestyleMod.LOGGER.info(
            "Battle log saved file={} entries={} judge={} player={}",
            new Object[] {
              loadedFile.getParent().getFileName() + "/" + loadedFile.getFileName(),
              entries.size(),
              e.judge,
              e.player
            });
      }
    }
  }

  static synchronized void loyalty(int id, int from, int to) {
    load();
    if (!entries.isEmpty()) {
      BattleLog.Entry e = entries.get(entries.size() - 1);
      if (e.id == id) {
        e.loyaltyFrom = from;
        e.loyaltyTo = to;
        if (save()) {
          FreestyleMod.LOGGER.info(
              "Battle log loyalty id={} {} -> {}", new Object[] {id, from, to});
        }
      }
    }
  }

  private static boolean save() {
    Path file = loadedFile;

    try {
      Files.createDirectories(file.getParent());

      try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
        GSON.toJson(entries, w);
      }

      return true;
    } catch (Exception ex) {
      FreestyleMod.LOGGER.warn("Battle log not saved {}: {}", file, ex.toString());
      return false;
    }
  }

  public static final class Entry {
    public long time;
    public int id = -1;
    public String player = "";
    public String mobType = "";
    public String mobName = "";
    public String mobAlias = "";
    public int tier;
    public int stage;
    public int challenge;
    public int challengeMax;
    public String beat = "";
    public String beatTitle = "";
    public boolean won;
    public boolean ai;
    public float rhythm;
    public float total;
    public float threshold;
    public float mobAccuracy = -1.0F;
    public Integer loyaltyFrom;
    public Integer loyaltyTo;
    public String judge = "none";
    public String judgeError = "";
    public int score = -1;
    public int wordsHit = -1;
    public int mobRoast = -1;
    public int coherence = -1;
    public float weight;
    public String transcript = "";
    public String comment = "";
    public String bestLine = "";
    public String intro = "";
    public String mobReply = "";
    public List<BattleLog.Line> lines = new ArrayList<>();
    public List<List<String>> verses = new ArrayList<>();
    public boolean pvp;
    public List<BattleLog.Line> rivalLines = new ArrayList<>();
    public String altLang = "";
    public String mobAliasAlt = "";
    public String commentAlt = "";
    public List<List<String>> versesAlt = new ArrayList<>();
    public String partner = "";
  }

  public static final class Line {
    public String word = "";
    public String wordAlt = "";
    public String grade = "NONE";
    public List<String> heard = new ArrayList<>();
    public String said = "";
    public int hit = -1;
    public int fit = -1;
    public String by = "";
  }
}
