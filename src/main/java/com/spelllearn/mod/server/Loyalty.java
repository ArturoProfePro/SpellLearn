package com.spelllearn.mod.server;

import com.spelllearn.mod.Config;
import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.battle.Layer;
import com.spelllearn.mod.migration.LegacyMigration;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;

public final class Loyalty {
  public static final int MIN = -100;
  public static final int MAX = 100;
  private static final String TAG = "spelllearn_loyalty";
  private static final Map<String, Map<String, Map<String, List<String>>>> BY_LANG =
      new HashMap<>();

  private Loyalty() {}

  public static int get(ServerPlayer p) {
    LegacyMigration.migratePlayer(p);
    return p.getPersistentData().getCompound("PlayerPersisted").getInt("spelllearn_loyalty");
  }

  public static int set(ServerPlayer p, int value, String reason) {
    LegacyMigration.migratePlayer(p);
    int old = get(p);
    int now = Mth.clamp(value, -100, 100);
    CompoundTag persisted = p.getPersistentData().getCompound("PlayerPersisted");
    persisted.putInt("spelllearn_loyalty", now);
    p.getPersistentData().put("PlayerPersisted", persisted);
    SpellLearnMod.LOGGER.info(
        "Loyalty player={} {} -> {} reason={}",
        new Object[] {p.getName().getString(), old, now, reason});
    WorldSetup.send(p);
    return now;
  }

  public static int add(ServerPlayer p, int delta, String reason) {
    return !Config.LOYALTY_ENABLED.get() ? get(p) : set(p, get(p) + delta, reason);
  }

  public static int forMargin(int degreesApart, int tier) {
    int diff = Math.abs(degreesApart);
    return Math.max(1, (diff * (3 + tier) + 8) / 16);
  }

  public static float damageFactor(int loyalty) {
    return loyalty < 0 ? 1.0F + -loyalty / 100.0F : 1.0F - loyalty / 250.0F;
  }

  public static String band(int loyalty) {
    if (loyalty >= 40) {
      return "respect";
    } else if (loyalty <= -70) {
      return "bottom";
    } else {
      return loyalty <= -30 ? "low" : "";
    }
  }

  public static Layer.Two line(
      ServerPlayer p, String key, Layer.Two own, String playerName, Random random) {
    if (!(Boolean) Config.LOYALTY_ENABLED.get()) {
      return own;
    } else {
      String band = band(get(p));
      String lang = BattleManager.lang(p);
      List<String> pool = pool(band, key, lang);
      if (!pool.isEmpty() && !(random.nextDouble() >= (Double) Config.LOYALTY_LINE_CHANCE.get())) {
        SpellLearnMod.LOGGER.info(
            "Mob line band={} key={} loyalty={}", new Object[] {band, key, get(p)});
        int i = random.nextInt(pool.size());
        List<String> alt = pool(band, key, Layer.other(lang));
        return new Layer.Two(
            fill(pool.get(i), playerName),
            alt.isEmpty() ? own.alt() : fill(alt.get(i % alt.size()), playerName));
      } else {
        SpellLearnMod.LOGGER.info("Mob line band=normal key={} loyalty={}", key, get(p));
        return own;
      }
    }
  }

  public static String fill(String line, String playerName) {
    return line.replace("%s", playerName);
  }

  public static synchronized List<String> pool(String band, String key, String lang) {
    List<String> own = bands(lang).getOrDefault(band, Map.of()).getOrDefault(key, List.of());
    return own.isEmpty() && !lang.equals("ru")
        ? bands(lang.equals("de") ? "en" : "ru")
            .getOrDefault(band, Map.of())
            .getOrDefault(key, List.of())
        : own;
  }

  private static Map<String, Map<String, List<String>>> bands(String lang) {
    return BY_LANG.computeIfAbsent(
        lang, l -> load("/assets/spelllearn/verses/" + l + "_loyalty.txt"));
  }

  private static Map<String, Map<String, List<String>>> load(String file) {
    Map<String, Map<String, List<String>>> out = new HashMap<>();

    try (InputStream in = Loyalty.class.getResourceAsStream(file)) {
      if (in == null) {
        return out;
      }

      BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
      Map<String, List<String>> cur = null;

      String line;
      while ((line = r.readLine()) != null) {
        String t = line.strip();
        if (!t.isEmpty() && !t.startsWith("#")) {
          if (t.startsWith("@")) {
            cur =
                out.computeIfAbsent(
                    t.substring(1).strip().toLowerCase(Locale.ROOT), k -> new HashMap<>());
          } else {
            int colon = t.indexOf(58);
            if (cur != null && colon > 0) {
              String key = t.substring(0, colon).strip().toLowerCase(Locale.ROOT);
              String text = t.substring(colon + 1).strip();
              if (!text.isEmpty()) {
                cur.computeIfAbsent(key, k -> new ArrayList<>()).add(text);
              }
            }
          }
        }
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("Loyalty lines not read {}: {}", file, e.toString());
    }

    return out;
  }
}
