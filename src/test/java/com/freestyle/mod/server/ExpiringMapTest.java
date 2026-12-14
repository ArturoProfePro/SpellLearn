package com.freestyle.mod.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ExpiringMapTest {

  @Test
  void putGetContainsAndRemove() {
    ExpiringMap<String, String> map = new ExpiringMap<>();

    map.put("a", "A", 100L, 10L);

    assertEquals("A", map.get("a"));
    assertTrue(map.contains("a"));
    assertEquals(1, map.size());
    assertEquals("A", map.remove("a"));
    assertNull(map.remove("a"));
    assertFalse(map.contains("a"));
    assertEquals(0, map.size());
  }

  @Test
  void valueExpiresExactlyAtDeadline() {
    ExpiringMap<String, String> map = new ExpiringMap<>();
    map.put("a", "A", 100L, 10L);

    assertTrue(map.removeExpired(109L).isEmpty());
    assertEquals("A", map.get("a"));

    List<ExpiringMap.Expired<String, String>> expired = map.removeExpired(110L);
    assertEquals(1, expired.size());
    assertEquals("a", expired.get(0).key());
    assertEquals("A", expired.get(0).value());
    assertFalse(map.contains("a"));
    assertTrue(map.removeExpired(110L).isEmpty());
  }

  @Test
  void removeExpiredReturnsOnlyDueEntries() {
    ExpiringMap<String, String> map = new ExpiringMap<>();
    map.put("short", "S", 0L, 5L);
    map.put("long", "L", 0L, 20L);

    List<ExpiringMap.Expired<String, String>> expired = map.removeExpired(5L);

    assertEquals(1, expired.size());
    assertEquals("short", expired.get(0).key());
    assertTrue(map.contains("long"));
    assertEquals(1, map.size());
  }

  @Test
  void putRefreshesDeadline() {
    ExpiringMap<String, String> map = new ExpiringMap<>();
    map.put("a", "old", 0L, 5L);
    map.put("a", "new", 4L, 5L);

    assertTrue(map.removeExpired(8L).isEmpty());
    assertEquals("new", map.get("a"));
    assertEquals(1, map.removeExpired(9L).size());
  }

  @Test
  void nonPositiveTtlRemovesEntry() {
    ExpiringMap<String, String> map = new ExpiringMap<>();
    map.put("a", "A", 0L, 5L);

    map.put("a", "A", 1L, 0L);
    assertFalse(map.contains("a"));

    map.put("b", "B", 1L, 5L);
    map.put("b", "B", 1L, -1L);
    assertFalse(map.contains("b"));
  }

  @Test
  void valuesAreSnapshotAndClearDropsAll() {
    ExpiringMap<String, String> map = new ExpiringMap<>();
    map.put("a", "A", 0L, 10L);
    map.put("b", "B", 0L, 10L);

    List<String> values = map.values();
    values.clear();

    assertEquals(2, map.size());
    assertEquals("A", map.get("a"));
    assertEquals("B", map.get("b"));

    map.clear();
    assertEquals(0, map.size());
    assertTrue(map.values().isEmpty());
  }
}
