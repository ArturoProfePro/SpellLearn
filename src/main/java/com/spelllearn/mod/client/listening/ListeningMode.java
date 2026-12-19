package com.spelllearn.mod.client.listening;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.client.ClientConfig;
import java.util.ServiceLoader;
import org.slf4j.Logger;

/**
 * Public entry point for the Listening-mode integration.
 *
 * <p>Screens call {@link #begin(Object)} when they open and {@link #end(Object)} when they close.
 * The controller reference-counts owners, obeys {@link ClientConfig#discordListeningMode}, selects
 * a platform backend through {@link ServiceLoader}, and restores state on shutdown. The default
 * Windows backend is registered in {@code META-INF/services}; a Linux implementation can be added
 * the same way (see {@code docs/LISTENING_MODE.md}).
 */
public final class ListeningMode {
  private static final ListeningModeController CONTROLLER = createController();

  static {
    Runtime.getRuntime()
        .addShutdownHook(new Thread(ListeningMode::shutdown, "SpellLearn-ListeningMode-Shutdown"));
  }

  private ListeningMode() {}

  /** Enter Listening mode for one screen. Repeated calls for the same owner are ignored. */
  public static void begin(Object owner) {
    CONTROLLER.begin(owner);
  }

  /** Leave Listening mode for one screen; the integration stops when the last owner leaves. */
  public static void end(Object owner) {
    CONTROLLER.end(owner);
  }

  /** Whether the feature is enabled in settings. */
  public static boolean enabled() {
    return ClientConfig.discordListeningMode;
  }

  /**
   * Enable or disable the feature. The change is persisted and applied immediately to any open
   * Listening screen: disabling restores Discord and the microphone while the screen stays open;
   * enabling starts suppression again.
   */
  public static void setEnabled(boolean enabled) {
    if (ClientConfig.discordListeningMode == enabled) {
      return;
    }
    ClientConfig.discordListeningMode = enabled;
    ClientConfig.save();
    SpellLearnMod.LOGGER.info("Discord Listening mode: {}", enabled ? "on" : "off");
    CONTROLLER.refresh();
  }

  /** Flip the setting, persist it, apply it now, and return the new value. */
  public static boolean toggle() {
    setEnabled(!enabled());
    return enabled();
  }

  /** Restore state left by an earlier crash. Safe to call at client startup. */
  public static void recover() {
    CONTROLLER.recover();
  }

  /** Whether a platform implementation is available on this OS. */
  public static boolean available() {
    return CONTROLLER.available();
  }

  /** Identifier of the active backend, or {@code none} when no implementation is available. */
  public static String backendName() {
    return CONTROLLER.backendName();
  }

  private static void shutdown() {
    CONTROLLER.shutdown();
  }

  private static ListeningModeController createController() {
    Logger log = SpellLearnMod.LOGGER;
    ListeningModeBackend selected = null;
    try {
      ServiceLoader<ListeningModeBackend> loader =
          ServiceLoader.load(ListeningModeBackend.class, ListeningMode.class.getClassLoader());
      selected = selectBackend(loader);
    } catch (Throwable t) {
      log.warn("Could not load Listening mode backends: {}", t.toString());
    }
    if (selected != null) {
      log.info("Listening mode backend: {}", selected.id());
    } else {
      log.info("Listening mode: no platform backend available");
    }
    return new ListeningModeController(
        selected == null ? new UnsupportedBackend() : selected,
        () -> ClientConfig.discordListeningMode,
        log);
  }

  /** First supported backend wins; package-private for unit tests. */
  static ListeningModeBackend selectBackend(Iterable<ListeningModeBackend> candidates) {
    if (candidates == null) {
      return null;
    }
    for (ListeningModeBackend candidate : candidates) {
      if (candidate != null && candidate.isSupported()) {
        return candidate;
      }
    }
    return null;
  }

  /** Placeholder for platforms without an implementation, e.g. Linux until one is added. */
  private static final class UnsupportedBackend implements ListeningModeBackend {
    @Override
    public String id() {
      return "none";
    }

    @Override
    public boolean isSupported() {
      return false;
    }

    @Override
    public void start() {}

    @Override
    public void stop() {}
  }
}
