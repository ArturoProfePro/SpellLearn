package com.spelllearn.mod.learning.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spelllearn.mod.learning.api.LearningPack;
import com.spelllearn.mod.learning.api.WordEntry;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads the bundled English and German packs. No Minecraft classes are used here. */
public final class LearningCatalog {
  private static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn-Learning");
  private static final String RESOURCE = "/assets/spelllearn/learning/packs.json";

  private final Map<String, LearningPack> tracks;

  private LearningCatalog(Map<String, LearningPack> tracks) {
    // Keep JSON track order stable for Codex, sync and program fallbacks.
    this.tracks = Collections.unmodifiableMap(new LinkedHashMap<>(tracks));
  }

  public static LearningCatalog loadDefault() {
    Map<String, LearningPack> out = new LinkedHashMap<>();
    try (InputStream in = LearningCatalog.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        LOGGER.warn("Learning catalog is missing: {}", RESOURCE);
        return new LearningCatalog(out);
      }
      JsonObject root =
          JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject();
      for (JsonElement el : root.getAsJsonArray("tracks")) {
        if (!el.isJsonObject()) {
          continue;
        }
        JsonObject track = el.getAsJsonObject();
        String id = track.get("id").getAsString();
        String title = track.has("title") ? track.get("title").getAsString() : id;
        String language = track.has("language") ? track.get("language").getAsString() : id;
        List<WordEntry> words = new ArrayList<>();
        for (JsonElement we : track.getAsJsonArray("words")) {
          if (!we.isJsonObject()) {
            continue;
          }
          JsonObject w = we.getAsJsonObject();
          List<String> categories = new ArrayList<>();
          if (w.has("errorCategories") && w.get("errorCategories").isJsonArray()) {
            for (JsonElement category : w.getAsJsonArray("errorCategories")) {
              if (category.isJsonPrimitive()) {
                String normalized =
                    category
                        .getAsString()
                        .strip()
                        .toUpperCase(Locale.ROOT)
                        .replace(' ', '_')
                        .replace('-', '_');
                if (!normalized.isEmpty() && !categories.contains(normalized)) {
                  categories.add(normalized);
                }
              }
            }
          }
          List<String> accepted = new ArrayList<>();
          if (w.has("accept") && w.get("accept").isJsonArray()) {
            for (JsonElement alt : w.getAsJsonArray("accept")) {
              if (alt.isJsonPrimitive()) {
                String value = alt.getAsString().strip();
                if (!value.isEmpty() && !accepted.contains(value)) {
                  accepted.add(value);
                }
              }
            }
          }
          words.add(
              new WordEntry(
                  w.get("id").getAsString(),
                  w.get("word").getAsString(),
                  w.get("prompt").getAsString(),
                  w.has("example") ? w.get("example").getAsString() : "",
                  w.has("spell") ? w.get("spell").getAsString() : "dash",
                  categories,
                  accepted));
        }
        out.put(id, new LearningPack(id, title, language, words));
      }
    } catch (Exception e) {
      LOGGER.warn("Failed loading learning catalog {}: {}", RESOURCE, e.toString());
    }
    return new LearningCatalog(out);
  }

  public LearningPack pack(String track) {
    return this.tracks.get(track);
  }

  public Iterable<LearningPack> packs() {
    return this.tracks.values();
  }

  public boolean isEmpty() {
    return this.tracks.isEmpty();
  }
}
