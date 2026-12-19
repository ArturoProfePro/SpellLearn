package com.spelllearn.mod.client.listening;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;

/**
 * Reference-counted bridge between Listening screens and a platform backend. Kept separate from the
 * static facade so the ownership rules and the settings toggle can be unit-tested without touching
 * the operating system.
 */
final class ListeningModeController {
  private final ListeningModeBackend backend;
  private final BooleanSupplier enabled;
  private final Logger log;
  private final Set<Object> owners = Collections.newSetFromMap(new IdentityHashMap<>());
  private boolean started;

  ListeningModeController(ListeningModeBackend backend, BooleanSupplier enabled, Logger log) {
    this.backend = backend;
    this.enabled = enabled;
    this.log = log;
  }

  synchronized void begin(Object owner) {
    if (owner == null || !this.owners.add(owner)) {
      return;
    }
    refreshLocked();
  }

  synchronized void end(Object owner) {
    if (owner == null || !this.owners.remove(owner)) {
      return;
    }
    refreshLocked();
  }

  /**
   * Apply a settings change immediately. Called when the user flips the setting or the in-Listening
   * button: an active screen starts or stops the backend without reopening the screen.
   */
  synchronized void refresh() {
    refreshLocked();
  }

  private void refreshLocked() {
    boolean want =
        !this.owners.isEmpty() && this.enabled.getAsBoolean() && this.backend.isSupported();
    if (want && !this.started) {
      this.started = true;
      try {
        this.backend.start();
      } catch (Throwable t) {
        this.started = false;
        this.log.warn(
            "Listening mode backend '{}' failed to start: {}", this.backend.id(), t.toString());
      }
    } else if (!want && this.started) {
      this.started = false;
      this.stopBackend();
    }
  }

  synchronized void recover() {
    if (!this.backend.isSupported()) {
      return;
    }
    try {
      this.backend.recover();
    } catch (Throwable t) {
      this.log.warn("Listening mode recovery failed: {}", t.toString());
    }
  }

  /** Blocking stop used by the JVM shutdown hook. */
  synchronized void shutdown() {
    this.owners.clear();
    if (!this.started) {
      return;
    }
    this.started = false;
    this.stopBackend();
  }

  synchronized boolean available() {
    return this.backend.isSupported();
  }

  synchronized String backendName() {
    return this.backend.isSupported() ? this.backend.id() : "none";
  }

  private void stopBackend() {
    try {
      this.backend.stop();
    } catch (Throwable t) {
      this.log.warn(
          "Listening mode backend '{}' failed to stop: {}", this.backend.id(), t.toString());
    }
  }
}
