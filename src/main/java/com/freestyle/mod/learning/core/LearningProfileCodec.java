package com.freestyle.mod.learning.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/** JSON codec used as a compact value inside the player's persistent NBT. */
public final class LearningProfileCodec {
  private static final Gson GSON = new GsonBuilder().create();

  private LearningProfileCodec() {}

  public static LearningProfile decode(String json) {
    if (json == null || json.isBlank()) {
      return new LearningProfile();
    }
    try {
      LearningProfile profile = GSON.fromJson(json, LearningProfile.class);
      if (profile == null) {
        profile = new LearningProfile();
      }
      profile.ensure();
      return profile;
    } catch (Exception e) {
      return new LearningProfile();
    }
  }

  public static String encode(LearningProfile profile) {
    if (profile == null) {
      return "";
    }
    profile.ensure();
    return GSON.toJson(profile);
  }
}
