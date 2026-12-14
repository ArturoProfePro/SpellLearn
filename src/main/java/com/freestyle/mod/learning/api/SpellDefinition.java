package com.freestyle.mod.learning.api;

import java.util.List;

/** Content-visible spell metadata. Actual effects are server-side handlers. */
public record SpellDefinition(String id, String displayName, int cooldownMs, String description) {
  public SpellDefinition {
    if (cooldownMs < 0) {
      throw new IllegalArgumentException("cooldown must be non-negative");
    }
    description = description == null ? "" : description;
  }

  public static final SpellDefinition DASH =
      new SpellDefinition("dash", "Word Dash", 7_000, "Short forward burst.");
  public static final SpellDefinition HASTE =
      new SpellDefinition("haste", "Haste Rune", 7_000, "Short mining-speed buff.");
  public static final SpellDefinition PROSPECT =
      new SpellDefinition("prospect", "Prospector's Chant", 7_000, "Reveal nearby ores.");

  public static List<SpellDefinition> builtins() {
    return List.of(DASH, HASTE, PROSPECT);
  }
}
