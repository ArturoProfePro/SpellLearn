package com.spelllearn.mod.client.listening;

/**
 * Platform-specific backend for "Listening mode" integrations.
 *
 * <p>The mod calls {@link #start()} when a Listening screen (IELTS Listening, Deutsch Hören or the
 * German listening trainer) is opened and {@link #stop()} when it is closed. The default Windows
 * implementation mutes Discord's render sessions and the capture endpoints, then restores the state
 * it found. Other operating systems can provide their own implementation without touching the
 * screens or {@link ListeningMode}: implement this interface, return {@code true} from {@link
 * #isSupported()} only on the matching OS, and register the class in {@code
 * META-INF/services/com.spelllearn.mod.client.listening.ListeningModeBackend}. The first supported
 * backend wins; when none is available the feature is a safe no-op and the UI reports it as
 * unavailable.
 */
public interface ListeningModeBackend {
  /** Stable identifier shown in logs and in the settings screen, e.g. {@code windows-discord}. */
  String id();

  /** Whether this backend can run on the current platform and installation. */
  boolean isSupported();

  /**
   * Enter listening mode. Called when the first Listening screen opens; implementations must be
   * idempotent and must not throw for ordinary failures. Start must preserve the state needed by
   * {@link #stop()}.
   */
  void start();

  /**
   * Leave listening mode. Called when the last Listening screen closes and from the JVM shutdown
   * hook. Implementations should restore everything they changed and be idempotent.
   */
  void stop();

  /**
   * Restore state left behind by a previous crash or forced termination. Called once during client
   * startup. The default is a no-op.
   */
  default void recover() {}
}
