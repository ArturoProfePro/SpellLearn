package com.spelllearn.mod.learning.content;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spelllearn.mod.learning.api.TheoryNode;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Loads the optional theory/quest-book side of a pack. */
public final class TheoryCatalog {
  private static final Logger LOGGER = LoggerFactory.getLogger("SpellLearn-Learning");
  private static final String RESOURCE = "/assets/spelllearn/learning/theory.json";

  private final Map<String, List<TheoryNode>> byTrack;

  private TheoryCatalog(Map<String, List<TheoryNode>> byTrack) {
    this.byTrack = Map.copyOf(byTrack);
  }

  public static TheoryCatalog loadDefault() {
    Map<String, List<TheoryNode>> out = new LinkedHashMap<>();
    try (InputStream in = TheoryCatalog.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        return new TheoryCatalog(out);
      }
      JsonObject root =
          JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject();
      for (JsonElement el : root.getAsJsonArray("tracks")) {
        if (!el.isJsonObject()) {
          continue;
        }
        JsonObject track = el.getAsJsonObject();
        String trackId = track.get("id").getAsString();
        List<TheoryNode> nodes = new ArrayList<>();
        for (JsonElement ne : track.getAsJsonArray("nodes")) {
          if (!ne.isJsonObject()) {
            continue;
          }
          JsonObject node = ne.getAsJsonObject();
          List<String> paragraphs = strings(node, "paragraphs");
          List<String> examples = strings(node, "examples");
          List<String> prerequisites = strings(node, "prerequisites");
          String practiceWordId =
              node.has("practiceWordId") && node.get("practiceWordId").isJsonPrimitive()
                  ? node.get("practiceWordId").getAsString()
                  : "";
          nodes.add(
              new TheoryNode(
                  node.get("id").getAsString(),
                  trackId,
                  node.get("title").getAsString(),
                  node.has("summary") ? node.get("summary").getAsString() : "",
                  paragraphs,
                  examples,
                  prerequisites,
                  practiceWordId));
        }
        out.put(trackId, List.copyOf(nodes));
      }
    } catch (Exception e) {
      LOGGER.warn("Failed loading theory catalog {}: {}", RESOURCE, e.toString());
    }
    return new TheoryCatalog(out);
  }

  private static List<String> strings(JsonObject object, String key) {
    List<String> out = new ArrayList<>();
    if (object.has(key) && object.get(key).isJsonArray()) {
      for (JsonElement element : object.getAsJsonArray(key)) {
        if (element.isJsonPrimitive()) {
          out.add(element.getAsString());
        }
      }
    }
    return List.copyOf(out);
  }

  public List<TheoryNode> forTrack(String track) {
    return this.byTrack.getOrDefault(track, List.of());
  }

  public java.util.Set<String> trackIds() {
    return this.byTrack.keySet();
  }

  public TheoryNode find(String track, String nodeId) {
    for (TheoryNode node : this.forTrack(track)) {
      if (node.id().equals(nodeId)) {
        return node;
      }
    }
    return null;
  }

  public boolean isEmpty() {
    return this.byTrack.values().stream().allMatch(List::isEmpty);
  }
}
