package com.freestyle.mod.learning.api;

import java.util.LinkedHashMap;
import java.util.Map;

/** Stable spell catalog; content packs refer to ids instead of hard-coded effect classes. */
public final class SpellCatalog {
  private final Map<String, SpellDefinition> spells = new LinkedHashMap<>();

  public SpellCatalog() {
    for (SpellDefinition spell : SpellDefinition.builtins()) {
      this.register(spell);
    }
  }

  public void register(SpellDefinition spell) {
    if (spell == null || spell.id().isBlank()) {
      throw new IllegalArgumentException("spell id is required");
    }
    if (this.spells.putIfAbsent(spell.id(), spell) != null) {
      throw new IllegalArgumentException("duplicate spell: " + spell.id());
    }
  }

  public SpellDefinition get(String id) {
    return this.spells.get(id);
  }

  public String displayName(String id) {
    SpellDefinition spell = this.spells.get(id);
    return spell == null ? "Spell" : spell.displayName();
  }

  public int cooldownMs(String id) {
    SpellDefinition spell = this.spells.get(id);
    return spell == null ? 7_000 : spell.cooldownMs();
  }

  public boolean contains(String id) {
    return this.spells.containsKey(id);
  }
}
