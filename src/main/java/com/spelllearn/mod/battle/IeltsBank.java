package com.spelllearn.mod.battle;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spelllearn.mod.SpellLearnMod;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public final class IeltsBank {
  public static final String VERSE_KEY_PREFIX = "ielts.";
  private static final String RESOURCE = "/assets/spelllearn/ielts/prompts_en.json";
  private static final int RECENT_KEEP = 36;
  private static Map<Integer, List<IeltsBank.Prompt>> byTier;

  private IeltsBank() {}

  public static boolean isIelts(BattlePlan plan) {
    return plan != null && plan.verseKey() != null && plan.verseKey().startsWith(VERSE_KEY_PREFIX);
  }

  public static String verseKey(int tier) {
    return VERSE_KEY_PREFIX + "t" + clampTier(tier);
  }

  public static int targetScore(int tier) {
    return switch (clampTier(tier)) {
      case 1 -> 55;
      case 2 -> 60;
      case 3 -> 65;
      case 4 -> 70;
      default -> 75;
    };
  }

  public static String partLabel(int tier) {
    return switch (clampTier(tier)) {
      case 1 -> "Part 1";
      case 2 -> "Part 1+";
      case 3 -> "Part 2";
      case 4 -> "Part 3";
      default -> "Part 3 Boss";
    };
  }

  public static int roundToHalfBandScore(int raw) {
    int clamped = Math.max(0, Math.min(90, raw));
    return (int) (Math.round(clamped / 5.0) * 5);
  }

  public static String formatBand(int score) {
    int clamped = Math.max(0, Math.min(90, score));
    return String.format(Locale.ROOT, "%.1f", clamped / 10.0);
  }

  public static synchronized List<IeltsBank.Prompt> forTier(int tier) {
    if (byTier == null) {
      byTier = load();
    }
    int t = clampTier(tier);
    List<IeltsBank.Prompt> list = byTier.get(t);
    return list == null ? List.of() : list;
  }

  public static synchronized boolean hasPromptId(String id) {
    if (id == null || id.isBlank()) {
      return false;
    }
    if (byTier == null) {
      byTier = load();
    }
    for (List<IeltsBank.Prompt> prompts : byTier.values()) {
      for (IeltsBank.Prompt prompt : prompts) {
        if (prompt.id().equals(id)) {
          return true;
        }
      }
    }
    return false;
  }

  public static IeltsBank.Prompt pick(int tier, Random rng, List<String> recentIds) {
    return pickForPlan(tier, List.of(), rng, recentIds);
  }

  public static IeltsBank.Prompt pickForPlan(
      int tier, List<String> preferredIds, Random rng, List<String> recentIds) {
    List<IeltsBank.Prompt> pool = forTier(tier);
    if (pool.isEmpty()) {
      throw new IllegalStateException("No IELTS prompts for tier " + tier);
    }

    List<IeltsBank.Prompt> fresh = new ArrayList<>();
    for (IeltsBank.Prompt p : pool) {
      if (recentIds == null || !recentIds.contains(p.id())) {
        fresh.add(p);
      }
    }

    List<IeltsBank.Prompt> baseCandidates = fresh.isEmpty() ? pool : fresh;
    List<IeltsBank.Prompt> preferred = new ArrayList<>();
    if (preferredIds != null && !preferredIds.isEmpty()) {
      for (IeltsBank.Prompt p : baseCandidates) {
        if (preferredIds.contains(p.id())) {
          preferred.add(p);
        }
      }
    }
    List<IeltsBank.Prompt> candidates;
    if (preferred.isEmpty()) {
      candidates = baseCandidates;
    } else {
      List<IeltsBank.Prompt> nonPreferred = new ArrayList<>(baseCandidates);
      nonPreferred.removeAll(preferred);
      // Keep the daily plan as a soft preference, not a hard replay of the same 4 questions.
      candidates =
          preferred.size() <= 1 || nonPreferred.isEmpty() || rng.nextFloat() < 0.25F
              ? preferred
              : nonPreferred;
    }
    IeltsBank.Prompt chosen = candidates.get(rng.nextInt(candidates.size()));
    if (recentIds != null) {
      recentIds.remove(chosen.id());
      recentIds.add(chosen.id());
      while (recentIds.size() > RECENT_KEEP) {
        recentIds.remove(0);
      }
    }
    return chosen;
  }

  private static int clampTier(int tier) {
    return Math.max(1, Math.min(5, tier));
  }

  private static Map<Integer, List<IeltsBank.Prompt>> load() {
    Map<Integer, List<IeltsBank.Prompt>> out = new HashMap<>();
    try (InputStream in = IeltsBank.class.getResourceAsStream(RESOURCE)) {
      if (in == null) {
        SpellLearnMod.LOGGER.error("Missing IELTS prompt bank: {}", RESOURCE);
        return out;
      }
      JsonObject root =
          JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject();
      JsonObject tiers = root.getAsJsonObject("tiers");
      for (Map.Entry<String, JsonElement> entry : tiers.entrySet()) {
        int tier = Integer.parseInt(entry.getKey().strip());
        List<IeltsBank.Prompt> list = new ArrayList<>();
        for (JsonElement el : entry.getValue().getAsJsonArray()) {
          list.add(parsePrompt(tier, el.getAsJsonObject()));
        }
        out.put(tier, List.copyOf(list));
      }
    } catch (Exception e) {
      SpellLearnMod.LOGGER.error("Failed to load IELTS prompt bank {}: {}", RESOURCE, e.toString());
    }
    return out;
  }

  private static IeltsBank.Prompt parsePrompt(int tier, JsonObject o) {
    List<IeltsBank.RoundPrompt> rounds = new ArrayList<>();
    JsonArray arr = o.getAsJsonArray("rounds");
    for (JsonElement el : arr) {
      JsonObject r = el.getAsJsonObject();
      List<String> lines = new ArrayList<>();
      for (JsonElement le : r.getAsJsonArray("lines")) {
        lines.add(le.getAsString());
      }
      List<String> targets = new ArrayList<>();
      for (JsonElement te : r.getAsJsonArray("targets")) {
        targets.add(te.getAsString().strip().toLowerCase(Locale.ROOT));
      }
      rounds.add(new IeltsBank.RoundPrompt(List.copyOf(lines), List.copyOf(targets)));
    }
    return new IeltsBank.Prompt(
        o.get("id").getAsString(),
        tier,
        o.get("topic").getAsString(),
        o.get("examiner").getAsString(),
        o.get("intro").getAsString(),
        o.get("passLine").getAsString(),
        o.get("failLine").getAsString(),
        List.copyOf(rounds));
  }

  public record RoundPrompt(List<String> lines, List<String> targets) {}

  public record Prompt(
      String id,
      int tier,
      String topic,
      String examiner,
      String intro,
      String passLine,
      String failLine,
      List<IeltsBank.RoundPrompt> rounds) {}
}
