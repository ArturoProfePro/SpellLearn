package com.spelllearn.mod.learning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Verifies the generated unified Path-of-Exile-like Pufferfish tree is valid and connected. */
class RpgTreeConfigTest {
  private static final Path SKILLS_DIR = Path.of("micro-pack/overrides/config/puffish_skills");
  private static final Path TREE_DIR = SKILLS_DIR.resolve("categories/spelllearn");

  private static final Set<String> ALLOWED_ATTRIBUTES =
      Set.of(
          "generic.max_health",
          "generic.movement_speed",
          "generic.armor",
          "generic.armor_toughness",
          "generic.attack_damage",
          "generic.attack_speed",
          "generic.luck",
          "puffish_attributes:sprinting_speed",
          "puffish_attributes:mining_speed",
          "puffish_attributes:ranged_damage",
          "puffish_attributes:melee_damage",
          "puffish_attributes:healing",
          "puffish_attributes:resistance",
          "puffish_attributes:jump",
          "puffish_attributes:natural_regeneration",
          "puffish_attributes:experience",
          "irons_spellbooks:max_mana",
          "irons_spellbooks:mana_regen",
          "irons_spellbooks:cooldown_reduction",
          "irons_spellbooks:cast_time_reduction",
          "irons_spellbooks:spell_power",
          "irons_spellbooks:spell_resist",
          "irons_spellbooks:fire_spell_power",
          "irons_spellbooks:ice_spell_power",
          "irons_spellbooks:lightning_spell_power",
          "irons_spellbooks:holy_spell_power",
          "irons_spellbooks:nature_spell_power",
          "irons_spellbooks:blood_spell_power",
          "irons_spellbooks:ender_spell_power",
          "irons_spellbooks:evocation_spell_power",
          "irons_spellbooks:eldritch_spell_power",
          "irons_spellbooks:fire_magic_resist",
          "irons_spellbooks:ice_magic_resist",
          "irons_spellbooks:lightning_magic_resist",
          "irons_spellbooks:holy_magic_resist",
          "irons_spellbooks:nature_magic_resist",
          "irons_spellbooks:blood_magic_resist",
          "irons_spellbooks:ender_magic_resist",
          "irons_spellbooks:evocation_magic_resist",
          "irons_spellbooks:eldritch_magic_resist");

  private static JsonObject json(Path file) throws Exception {
    return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
  }

  @Test
  void oneUnifiedCategoryReplacesOldTreesAndTracksSpellCastingXp() throws Exception {
    JsonObject config = json(SKILLS_DIR.resolve("config.json"));
    JsonArray categories = config.getAsJsonArray("categories");
    assertEquals(1, categories.size());
    assertEquals("spelllearn", categories.get(0).getAsString());
    assertFalse(Files.exists(SKILLS_DIR.resolve("categories/en")));
    assertFalse(Files.exists(SKILLS_DIR.resolve("categories/de")));

    JsonObject experience = json(TREE_DIR.resolve("experience.json"));
    String raw = experience.toString();
    assertTrue(raw.contains("pufferfish_unofficial_additions:spell_casting"));
    assertTrue(experience.getAsJsonObject("experience_per_level").isJsonObject());
  }

  @Test
  void treeIsLargeConnectedAndUsesValidAttributes() throws Exception {
    JsonObject skills = json(TREE_DIR.resolve("skills.json"));
    JsonObject definitions = json(TREE_DIR.resolve("definitions.json"));
    JsonObject connections = json(TREE_DIR.resolve("connections.json"));
    assertTrue(skills.size() >= 150, "expected a large PoE-like tree, got " + skills.size());

    List<String> roots = new ArrayList<>();
    for (Map.Entry<String, JsonElement> e : skills.entrySet()) {
      JsonObject node = e.getValue().getAsJsonObject();
      assertTrue(node.has("definition"), e.getKey());
      String defId = node.get("definition").getAsString();
      assertTrue(definitions.has(defId), "missing definition " + defId + " for " + e.getKey());
      if (node.has("root") && node.get("root").getAsBoolean()) {
        roots.add(e.getKey());
      }
    }
    assertEquals(List.of("hub"), roots, "exactly one central root keeps the tree readable");

    for (Map.Entry<String, JsonElement> e : definitions.entrySet()) {
      JsonObject def = e.getValue().getAsJsonObject();
      assertTrue(def.has("title") && !def.get("title").getAsString().isBlank(), e.getKey());
      assertTrue(def.has("cost") && def.get("cost").getAsInt() >= 0, e.getKey());
      assertTrue(def.has("rewards") && def.getAsJsonArray("rewards").size() > 0, e.getKey());
      for (JsonElement reward : def.getAsJsonArray("rewards")) {
        JsonObject r = reward.getAsJsonObject();
        assertEquals("puffish_skills:attribute", r.get("type").getAsString());
        String attribute = r.getAsJsonObject("data").get("attribute").getAsString();
        assertTrue(ALLOWED_ATTRIBUTES.contains(attribute), "unknown attribute " + attribute);
        String operation = r.getAsJsonObject("data").get("operation").getAsString();
        assertTrue(
            Set.of("addition", "multiply_base", "multiply_total").contains(operation),
            "unknown operation " + operation);
      }
    }

    Map<String, Set<String>> graph = new HashMap<>();
    for (String id : skills.keySet()) {
      graph.put(id, new HashSet<>());
    }
    Set<String> edgesSeen = new HashSet<>();
    JsonArray edges = connections.getAsJsonObject("normal").getAsJsonArray("bidirectional");
    for (JsonElement element : edges) {
      JsonArray pair = element.getAsJsonArray();
      String a = pair.get(0).getAsString();
      String b = pair.get(1).getAsString();
      assertTrue(graph.containsKey(a), "bad edge endpoint " + a);
      assertTrue(graph.containsKey(b), "bad edge endpoint " + b);
      assertFalse(a.equals(b), "self edge " + a);
      String key = a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
      assertTrue(edgesSeen.add(key), "duplicate edge " + key);
      graph.get(a).add(b);
      graph.get(b).add(a);
    }

    Set<String> reachable = new HashSet<>();
    Deque<String> queue = new ArrayDeque<>();
    queue.add("hub");
    reachable.add("hub");
    while (!queue.isEmpty()) {
      String at = queue.removeFirst();
      for (String next : graph.get(at)) {
        if (reachable.add(next)) {
          queue.addLast(next);
        }
      }
    }
    assertEquals(skills.size(), reachable.size(), "every node must be reachable from hub");
  }
}
