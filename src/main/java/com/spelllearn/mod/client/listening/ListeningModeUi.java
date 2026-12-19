package com.spelllearn.mod.client.listening;

import net.minecraft.network.chat.Component;

/** Small helpers shared by the in-Listening Discord buttons and the settings screen. */
public final class ListeningModeUi {
  private ListeningModeUi() {}

  /** Label for an inline Listening toggle, reflecting the current persisted setting. */
  public static Component toggleLabel() {
    boolean on = ListeningMode.enabled();
    return Component.translatableWithFallback(
        on ? "spelllearn.discord.inline_on" : "spelllearn.discord.inline_off",
        on ? "Discord: ON" : "Discord: OFF");
  }
}
