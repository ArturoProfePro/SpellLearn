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
  public static final SpellDefinition HEAL =
      new SpellDefinition("heal", "Mending Word", 15_000, "Restore health instantly.");
  public static final SpellDefinition SHIELD =
      new SpellDefinition(
          "shield", "Aegis Syllable", 18_000, "Gain absorption and brief resistance.");
  public static final SpellDefinition FIREBALL =
      new SpellDefinition("fireball", "Ember Verb", 10_000, "Launch ember bolts at your foes.");
  public static final SpellDefinition FROST =
      new SpellDefinition("frost", "Frost Lexeme", 12_000, "Freeze and slow nearby mobs.");
  public static final SpellDefinition LEAP =
      new SpellDefinition("leap", "Skyward Noun", 8_000, "Spring skyward with slow falling.");
  public static final SpellDefinition LIGHTNING =
      new SpellDefinition(
          "lightning", "Thunder Clause", 16_000, "Call a thunder strike on your target.");
  public static final SpellDefinition VEIL =
      new SpellDefinition("veil", "Veil Phrase", 20_000, "Turn invisible for a short time.");
  public static final SpellDefinition LUMEN =
      new SpellDefinition("lumen", "Lumen Idiom", 20_000, "Grant night vision.");
  public static final SpellDefinition STRENGTH =
      new SpellDefinition("strength", "Power Prefix", 18_000, "Boost melee damage for a while.");
  public static final SpellDefinition TIDE =
      new SpellDefinition("tide", "Tide Sentence", 18_000, "Breathe underwater and swim faster.");

  public static List<SpellDefinition> builtins() {
    return List.of(
        DASH, HASTE, PROSPECT, HEAL, SHIELD, FIREBALL, FROST, LEAP, LIGHTNING, VEIL, LUMEN,
        STRENGTH, TIDE);
  }
}
