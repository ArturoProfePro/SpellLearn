package com.spelllearn.mod.learning.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** JSON codec used as a compact value inside the player's persistent NBT. */
public final class LearningProfileCodec {
  private static final Gson GSON = new GsonBuilder().create();

  private LearningProfileCodec() {}

  public static LearningProfile decode(String json) {
    if (json == null || json.isBlank()) {
      return new LearningProfile();
    }
    try {
      JsonObject root = JsonParser.parseString(json).getAsJsonObject();
      LearningProfile profile;
      if (root.has("english") || root.has("german") || root.has("race")) {
        profile = GSON.fromJson(root, LearningProfile.class);
        if (profile == null) {
          profile = new LearningProfile();
        }
      } else {
        profile = migrateLegacy(root);
      }
      profile.ensure();
      return profile;
    } catch (Exception e) {
      return new LearningProfile();
    }
  }

  /** Old v1 flat layout: preserve both domains, but require a fresh race choice on first login. */
  private static LearningProfile migrateLegacy(JsonObject root) {
    LearningProfile profile = new LearningProfile();
    profile.version = LearningProfile.VERSION;
    profile.rawRace("");
    profile.debug = bool(root, "debug");
    profile.rawRewards(readSet(root.get("rewardLedger")));

    JsonObject tracks =
        root.has("tracks") && root.get("tracks").isJsonObject()
            ? root.getAsJsonObject("tracks")
            : new JsonObject();

    EnglishDomain english = new EnglishDomain();
    english.legacy(
        readTrack(tracks, "en"),
        intValue(root, "lastIeltsSessions"),
        Math.max(0, intValue(root, "ieltsSessionsEarned")),
        readIntMap(root.get("ieltsExampleCounts")),
        readIntMap(root.get("ieltsCategoryCounts")));
    profile.rawEnglish(english);

    GermanDomain german = new GermanDomain();
    german.legacy(
        readTrack(tracks, "de"), readSet(root.get("courseDone")), readSet(root.get("taught")));
    profile.rawGerman(german);
    return profile;
  }

  private static TrackState readTrack(JsonObject tracks, String id) {
    if (tracks != null && tracks.has(id) && tracks.get(id).isJsonObject()) {
      TrackState state = GSON.fromJson(tracks.get(id), TrackState.class);
      if (state != null) {
        return state;
      }
    }
    return new TrackState();
  }

  private static boolean bool(JsonObject root, String key) {
    return root.has(key) && root.get(key).isJsonPrimitive() && root.get(key).getAsBoolean();
  }

  private static int intValue(JsonObject root, String key) {
    return root.has(key) && root.get(key).isJsonPrimitive() ? root.get(key).getAsInt() : 0;
  }

  private static Set<String> readSet(JsonElement element) {
    if (element == null || !element.isJsonArray()) {
      return new HashSet<>();
    }
    Set<String> out = new HashSet<>();
    for (JsonElement e : element.getAsJsonArray()) {
      if (e != null && e.isJsonPrimitive()) {
        out.add(e.getAsString());
      }
    }
    return out;
  }

  private static Map<String, Integer> readIntMap(JsonElement element) {
    if (element == null || !element.isJsonObject()) {
      return new HashMap<>();
    }
    Map<String, Integer> out =
        GSON.fromJson(element, new TypeToken<Map<String, Integer>>() {}.getType());
    return out == null ? new HashMap<>() : new HashMap<>(out);
  }

  public static String encode(LearningProfile profile) {
    if (profile == null) {
      return "";
    }
    profile.ensure();
    return GSON.toJson(profile);
  }
}
