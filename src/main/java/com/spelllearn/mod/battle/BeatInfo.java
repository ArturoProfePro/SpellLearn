package com.spelllearn.mod.battle;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spelllearn.mod.SpellLearnMod;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public record BeatInfo(
    String id,
    String title,
    String resource,
    double bpm,
    double firstBeat,
    int beatsPerLine,
    int bars,
    int tier,
    double start) {
  private static final String DIR = "/assets/spelllearn/beats/";
  private static final BeatInfo M90 =
      new BeatInfo(
          "m90", "m90", "/assets/spelllearn/beats/metronome_90.ogg", 90.0, 0.0, 4, 0, 0, 0.0 / 0.0);
  private static final BeatInfo M140 =
      new BeatInfo(
          "m140",
          "m140",
          "/assets/spelllearn/beats/metronome_140.ogg",
          140.0,
          0.0,
          4,
          0,
          0,
          0.0 / 0.0);
  public static final BeatInfo IELTS_P1 =
      new BeatInfo(
          "ielts_p1",
          "IELTS Calm 30",
          "/assets/spelllearn/beats/metronome_90.ogg",
          30.0,
          0.0,
          4,
          0,
          0,
          Double.NaN);
  public static final BeatInfo IELTS_P2 =
      new BeatInfo(
          "ielts_p2",
          "IELTS Calm 24",
          "/assets/spelllearn/beats/metronome_90.ogg",
          24.0,
          0.0,
          4,
          0,
          0,
          Double.NaN);
  public static final int TRIM_BARS = 2;
  public static final int SECTION_BARS = 4;
  private static List<BeatInfo> all;

  public double beatLength() {
    return 60.0 / this.bpm;
  }

  public double barLength() {
    return this.beatLength() * this.beatsPerLine;
  }

  public double beatTime(double beat) {
    return this.firstBeat + beat * this.beatLength();
  }

  public double beatAt(double time) {
    return (time - this.firstBeat) / this.beatLength();
  }

  public double lineStart(int countIn) {
    return !Double.isNaN(this.start)
        ? this.start
        : this.beatTime(countIn + (this.bars > 0 ? 2 * this.beatsPerLine : 0));
  }

  public double trackShift(int countIn) {
    return this.lineStart(countIn) - this.beatTime(countIn);
  }

  public static synchronized List<BeatInfo> all() {
    if (all == null) {
      all = load();
    }

    return all;
  }

  public static BeatInfo find(String id) {
    for (BeatInfo b : all()) {
      if (b.id.equals(id)) {
        return b;
      }
    }

    return null;
  }

  public static boolean hasTier(int tier) {
    for (BeatInfo b : all()) {
      if (b.tier == tier) {
        return true;
      }
    }

    return false;
  }

  public static BeatInfo forTier(int tier, String last, Random random) {
    List<BeatInfo> pool = new ArrayList<>();

    for (BeatInfo b : all()) {
      if (b.tier == tier) {
        pool.add(b);
      }
    }

    if (pool.size() > 1) {
      pool.removeIf(bx -> bx.id.equals(last));
    }

    if (!pool.isEmpty()) {
      return pool.get(random.nextInt(pool.size()));
    } else {
      return tier >= 4 ? M140 : M90;
    }
  }

  private static List<BeatInfo> load() {
    List<BeatInfo> out = new ArrayList<>(List.of(M90, M140, IELTS_P1, IELTS_P2));

    try (InputStream in =
        BeatInfo.class.getResourceAsStream("/assets/spelllearn/beats/beats.json")) {
      if (in == null) {
        return out;
      }

      JsonObject root =
          JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject();

      for (JsonElement e : root.getAsJsonArray("beats")) {
        JsonObject o = e.getAsJsonObject();
        String id = o.get("id").getAsString();
        String resource = "/assets/spelllearn/beats/" + o.get("file").getAsString();
        if (BeatInfo.class.getResource(resource) == null) {
          SpellLearnMod.LOGGER.warn("Beat {} skipped: no {}", id, resource);
        } else {
          out.add(
              new BeatInfo(
                  id,
                  o.has("title") ? o.get("title").getAsString() : id,
                  resource,
                  o.get("bpm").getAsDouble(),
                  o.has("firstBeat") ? o.get("firstBeat").getAsDouble() : 0.0,
                  o.has("beatsPerLine") ? o.get("beatsPerLine").getAsInt() : 4,
                  o.has("bars") ? o.get("bars").getAsInt() : 0,
                  o.has("tier") ? o.get("tier").getAsInt() : 0,
                  o.has("start") ? o.get("start").getAsDouble() : 0.0 / 0.0));
        }
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.warn("beats.json not read: {}", e.toString());
    }

    return out;
  }
}
