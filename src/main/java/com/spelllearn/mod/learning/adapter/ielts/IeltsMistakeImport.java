package com.spelllearn.mod.learning.adapter.ielts;

import com.spelllearn.mod.battle.IeltsMistake;
import com.spelllearn.mod.battle.IeltsMistakeTracker;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Turns IELTS analytics examples into session-aware import deltas.
 *
 * <p>The legacy tracker keeps only a capped recent-example list per category, without session ids.
 * Fingerprinting the immutable example fields and storing fingerprint counts in the learning
 * profile lets us skip examples that were already imported while still picking up repeats and new
 * examples from later sessions.
 */
public final class IeltsMistakeImport {
  private IeltsMistakeImport() {}

  public record Entry(String fingerprint, IeltsMistake mistake) {}

  public static List<Entry> entries(IeltsMistakeTracker.Snapshot snapshot) {
    if (snapshot == null || snapshot.topCategories() == null) {
      return List.of();
    }
    List<Entry> out = new ArrayList<>();
    for (IeltsMistakeTracker.CategoryStat category : snapshot.topCategories()) {
      if (category == null || category.recentExamples() == null) {
        continue;
      }
      String normalizedCategory = IeltsMistake.normalizeCategory(category.category());
      for (IeltsMistakeTracker.Example example : category.recentExamples()) {
        if (example == null) {
          continue;
        }
        String fingerprint = fingerprint(normalizedCategory, example);
        IeltsMistake mistake =
            new IeltsMistake(
                normalizedCategory,
                safe(example.quote()),
                safe(example.fix()),
                safe(example.reasonRu()),
                0.0F);
        out.add(new Entry(fingerprint, mistake));
      }
    }
    return List.copyOf(out);
  }

  public static Map<String, Integer> counts(List<Entry> entries) {
    Map<String, Integer> out = new HashMap<>();
    if (entries == null) {
      return out;
    }
    for (Entry entry : entries) {
      if (entry == null || entry.fingerprint() == null) {
        continue;
      }
      out.merge(entry.fingerprint(), 1, Integer::sum);
    }
    return out;
  }

  public static List<Entry> unseen(List<Entry> current, Map<String, Integer> previousCounts) {
    if (current == null || current.isEmpty()) {
      return List.of();
    }
    Map<String, Integer> remaining = new HashMap<>();
    if (previousCounts != null) {
      for (Map.Entry<String, Integer> e : previousCounts.entrySet()) {
        if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
          remaining.put(e.getKey(), e.getValue());
        }
      }
    }
    List<Entry> out = new ArrayList<>();
    for (Entry entry : current) {
      if (entry == null) {
        continue;
      }
      int left = remaining.getOrDefault(entry.fingerprint(), 0);
      if (left > 0) {
        remaining.put(entry.fingerprint(), left - 1);
      } else {
        out.add(entry);
      }
    }
    return List.copyOf(out);
  }

  /** Lifetime category mistake totals from the tracker snapshot; used to detect capped repeats. */
  public static Map<String, Integer> categoryCounts(IeltsMistakeTracker.Snapshot snapshot) {
    Map<String, Integer> out = new HashMap<>();
    if (snapshot == null || snapshot.topCategories() == null) {
      return out;
    }
    for (IeltsMistakeTracker.CategoryStat category : snapshot.topCategories()) {
      if (category == null) {
        continue;
      }
      String key = IeltsMistake.normalizeCategory(category.category());
      out.merge(key, Math.max(0, category.totalCount()), Integer::sum);
    }
    return out;
  }

  /**
   * Session-aware delta that also catches a repeat after the tracker's 12-example recent list is
   * saturated. Fingerprint counts determine exact new examples; category totals reveal when more
   * mistakes happened in a category than the capped list can show, in which case the newest example
   * of that category is added again so targeted words still get priority.
   */
  public static List<Entry> unseenForSnapshot(
      IeltsMistakeTracker.Snapshot snapshot,
      Map<String, Integer> previousExampleCounts,
      Map<String, Integer> previousCategoryCounts) {
    List<Entry> all = entries(snapshot);
    List<Entry> base = unseen(all, previousExampleCounts);
    if (snapshot == null || snapshot.topCategories() == null || previousCategoryCounts == null) {
      return base;
    }

    Map<String, Integer> unseenPerCategory = new HashMap<>();
    for (Entry entry : base) {
      unseenPerCategory.merge(entry.mistake().category(), 1, Integer::sum);
    }

    List<Entry> out = new ArrayList<>(base);
    for (IeltsMistakeTracker.CategoryStat category : snapshot.topCategories()) {
      if (category == null || category.recentExamples() == null) {
        continue;
      }
      String key = IeltsMistake.normalizeCategory(category.category());
      Integer previousTotal = previousCategoryCounts.get(key);
      if (previousTotal == null || previousTotal < 0) {
        continue;
      }
      int delta = category.totalCount() - previousTotal;
      if (delta <= unseenPerCategory.getOrDefault(key, 0)) {
        continue;
      }
      String categoryFingerprint = null;
      for (Entry entry : all) {
        if (entry.mistake().category().equals(key)) {
          categoryFingerprint = entry.fingerprint();
          break;
        }
      }
      if (categoryFingerprint == null) {
        continue;
      }
      for (Entry entry : all) {
        if (entry.fingerprint().equals(categoryFingerprint)) {
          out.add(entry);
          break;
        }
      }
    }
    return List.copyOf(out);
  }

  public static List<IeltsMistake> mistakes(List<Entry> entries) {
    if (entries == null || entries.isEmpty()) {
      return List.of();
    }
    List<IeltsMistake> out = new ArrayList<>(entries.size());
    for (Entry entry : entries) {
      if (entry != null && entry.mistake() != null) {
        out.add(entry.mistake());
      }
    }
    return List.copyOf(out);
  }

  private static String fingerprint(String category, IeltsMistakeTracker.Example example) {
    String raw =
        category
            + "\u001f"
            + safe(example.isoDate()).strip().toLowerCase(Locale.ROOT)
            + "\u001f"
            + safe(example.skill()).strip().toLowerCase(Locale.ROOT)
            + "\u001f"
            + safe(example.quote()).strip()
            + "\u001f"
            + safe(example.fix()).strip()
            + "\u001f"
            + safe(example.reasonRu()).strip();
    return UUID.nameUUIDFromBytes(raw.getBytes(StandardCharsets.UTF_8)).toString();
  }

  private static String safe(String value) {
    return value == null ? "" : value;
  }
}
