package com.spelllearn.mod.server;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Small tick-based registry for transient server state (exams, boss gauntlets). It keeps the
 * cleanup logic pure and testable: callers put a value with a TTL, then call {@link #removeExpired}
 * from the server tick and handle the returned entries.
 */
final class ExpiringMap<K, V> {
  private final Map<K, ExpiringMap.Slot<V>> entries = new HashMap<>();

  void put(K key, V value, long now, long ttlTicks) {
    if (ttlTicks <= 0L) {
      this.entries.remove(key);
      return;
    }
    this.entries.put(key, new ExpiringMap.Slot<>(value, now + ttlTicks));
  }

  V get(K key) {
    ExpiringMap.Slot<V> slot = this.entries.get(key);
    return slot == null ? null : slot.value;
  }

  boolean contains(K key) {
    return this.entries.containsKey(key);
  }

  V remove(K key) {
    ExpiringMap.Slot<V> slot = this.entries.remove(key);
    return slot == null ? null : slot.value;
  }

  List<ExpiringMap.Expired<K, V>> removeExpired(long now) {
    if (this.entries.isEmpty()) {
      return List.of();
    }
    List<ExpiringMap.Expired<K, V>> out = new ArrayList<>();
    Iterator<Map.Entry<K, ExpiringMap.Slot<V>>> it = this.entries.entrySet().iterator();

    while (it.hasNext()) {
      Map.Entry<K, ExpiringMap.Slot<V>> entry = it.next();
      ExpiringMap.Slot<V> slot = entry.getValue();
      if (now >= slot.expiresAt) {
        it.remove();
        out.add(new ExpiringMap.Expired<>(entry.getKey(), slot.value));
      }
    }

    return out;
  }

  List<V> values() {
    List<V> out = new ArrayList<>(this.entries.size());
    for (ExpiringMap.Slot<V> slot : this.entries.values()) {
      out.add(slot.value);
    }
    return out;
  }

  int size() {
    return this.entries.size();
  }

  void clear() {
    this.entries.clear();
  }

  record Expired<K, V>(K key, V value) {}

  private record Slot<V>(V value, long expiresAt) {}
}
