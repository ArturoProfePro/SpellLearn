package com.spelllearn.mod.client.listening.windows;

import com.spelllearn.mod.SpellLearnMod;
import com.spelllearn.mod.client.listening.ListeningModeBackend;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * Windows implementation: drives the bundled {@code spelllearn-listening-helper.exe}, which uses
 * Core Audio to mute Discord render sessions and microphone endpoints and restores the exact state
 * it found. The helper is a resident process while Listening is active; closing its stdin (for
 * example when the game crashes) makes it restore and exit. A state file additionally covers the
 * case where the helper itself is killed.
 */
public final class WindowsDiscordListeningBackend implements ListeningModeBackend {
  public static final String ID = "windows-discord";
  static final String HELPER_RESOURCE =
      "/assets/spelllearn/platform/windows/spelllearn-listening-helper.exe";
  static final String HELPER_NAME = "spelllearn-listening-helper.exe";
  static final String STATE_NAME = "discord.state";
  private static final long READY_TIMEOUT_MS = 2500L;
  private static final long RELEASE_TIMEOUT_MS = 3000L;

  /** Launches the helper; injectable so process lifecycle logic can be unit-tested. */
  @FunctionalInterface
  interface ProcessFactory {
    Process start(List<String> command) throws IOException;
  }

  private final Path configDir;
  private final String helperResource;
  private final Boolean supportedOnHost;
  private final ProcessFactory processFactory;

  private Process process;
  private OutputStream stdin;
  private Thread pump;

  /** ServiceLoader constructor: uses the real Forge config directory and host OS. */
  public WindowsDiscordListeningBackend() {
    this(FMLPaths.CONFIGDIR.get(), HELPER_RESOURCE, null, null);
  }

  /**
   * Test seam. {@code supportedOnHost == null} checks the host OS; otherwise the supplied value
   * overrides only the OS check (the bundled helper resource must still exist).
   */
  WindowsDiscordListeningBackend(
      Path configDir,
      String helperResource,
      Boolean supportedOnHost,
      ProcessFactory processFactory) {
    this.configDir = configDir;
    this.helperResource = helperResource;
    this.supportedOnHost = supportedOnHost;
    this.processFactory =
        processFactory != null ? processFactory : WindowsDiscordListeningBackend::startProcess;
  }

  @Override
  public String id() {
    return ID;
  }

  @Override
  public boolean isSupported() {
    return isWindowsHost(this.supportedOnHost)
        && WindowsDiscordListeningBackend.class.getResource(this.helperResource) != null;
  }

  private boolean isWindowsHost(Boolean override) {
    return override != null ? override : isWindowsOs(System.getProperty("os.name", ""));
  }

  static boolean isWindowsOs(String osName) {
    return osName != null && osName.toLowerCase(Locale.ROOT).startsWith("windows");
  }

  Path dataDir() {
    return this.configDir.resolve("spelllearn").resolve("listening");
  }

  Path stateFile() {
    return dataDir().resolve(STATE_NAME);
  }

  static List<String> watchCommand(Path helper, Path state) {
    return List.of(helper.toString(), "watch", "--state", state.toString(), "--poll-ms", "300");
  }

  static List<String> recoverCommand(Path helper, Path state) {
    return List.of(helper.toString(), "recover", "--state", state.toString());
  }

  private static Process startProcess(List<String> command) throws IOException {
    ProcessBuilder builder = new ProcessBuilder(command);
    builder.redirectErrorStream(true);
    return builder.start();
  }

  @Override
  public synchronized void start() {
    if (!this.isSupported()) {
      return;
    }
    if (this.process != null && this.process.isAlive()) {
      return;
    }
    try {
      Path helper = ensureHelper();
      if (helper == null) {
        SpellLearnMod.LOGGER.warn("Listening mode: bundled Windows helper is missing");
        return;
      }
      Path state = stateFile();
      Files.createDirectories(state.getParent());
      Process p = this.processFactory.start(watchCommand(helper, state));
      this.process = p;
      this.stdin = p.getOutputStream();
      CountDownLatch ready = new CountDownLatch(1);
      Thread reader = new Thread(() -> pump(p, ready), "SpellLearn-ListeningMode-Helper");
      reader.setDaemon(true);
      reader.start();
      this.pump = reader;
      if (!ready.await(READY_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
        SpellLearnMod.LOGGER.warn(
            "Listening mode: helper did not report READY within {} ms, continuing",
            READY_TIMEOUT_MS);
      }
      if (!p.isAlive()) {
        SpellLearnMod.LOGGER.warn(
            "Listening mode: helper exited early with code {}", p.exitValue());
        closeQuietly(this.stdin);
        this.stdin = null;
        this.process = null;
        this.pump = null;
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      stopInternal();
    } catch (Throwable t) {
      SpellLearnMod.LOGGER.warn(
          "Listening mode: could not start Windows backend: {}", t.toString());
      stopInternal();
    }
  }

  @Override
  public synchronized void stop() {
    stopInternal();
  }

  @Override
  public synchronized void recover() {
    if (!this.isSupported()) {
      return;
    }
    Path state = stateFile();
    if (!Files.isRegularFile(state)) {
      return;
    }
    try {
      Path helper = ensureHelper();
      if (helper == null) {
        return;
      }
      Process p = this.processFactory.start(recoverCommand(helper, state));
      boolean finished = p.waitFor(RELEASE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
      if (!finished) {
        SpellLearnMod.LOGGER.warn("Listening mode: recover helper timed out, stopping it");
        p.destroy();
        if (!p.waitFor(1, TimeUnit.SECONDS)) {
          p.destroyForcibly();
        }
      }
      String output = readSmall(p.getInputStream());
      int exit = finished ? p.exitValue() : -1;
      if (exit == 0) {
        SpellLearnMod.LOGGER.info("Listening mode: restored state from an earlier run");
      } else {
        SpellLearnMod.LOGGER.warn(
            "Listening mode: recovery helper exited with code {} output={}", exit, output.trim());
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } catch (Throwable t) {
      SpellLearnMod.LOGGER.warn("Listening mode: recovery failed: {}", t.toString());
    }
  }

  private void stopInternal() {
    Process p = this.process;
    OutputStream out = this.stdin;
    Thread reader = this.pump;
    this.process = null;
    this.stdin = null;
    this.pump = null;
    if (p == null) {
      return;
    }
    try {
      if (out != null && p.isAlive()) {
        out.write("release\n".getBytes(StandardCharsets.US_ASCII));
        out.flush();
      }
    } catch (IOException ignored) {
      // The helper may already be gone; waitFor below settles the final state.
    }
    try {
      if (!p.waitFor(RELEASE_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
        SpellLearnMod.LOGGER.warn(
            "Listening mode: helper did not release within {} ms, stopping it", RELEASE_TIMEOUT_MS);
        p.destroy();
        if (!p.waitFor(1, TimeUnit.SECONDS)) {
          p.destroyForcibly();
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      p.destroyForcibly();
    }
    closeQuietly(out);
    if (reader != null) {
      try {
        reader.join(700L);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    closeQuietly(p.getInputStream());
    closeQuietly(p.getErrorStream());
  }

  private static void pump(Process process, CountDownLatch ready) {
    try (BufferedReader reader =
        new BufferedReader(
            new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
      String line;
      while ((line = reader.readLine()) != null) {
        if (line.isBlank()) {
          continue;
        }
        if (line.startsWith("READY")) {
          ready.countDown();
        }
        SpellLearnMod.LOGGER.info("Listening mode: {}", line);
      }
    } catch (IOException ignored) {
      // Process ended; the lifecycle methods inspect exit status and state.
    } finally {
      ready.countDown();
    }
  }

  private static String readSmall(InputStream in) {
    try {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      return "";
    } finally {
      closeQuietly(in);
    }
  }

  private Path ensureHelper() throws IOException {
    try (InputStream in =
        WindowsDiscordListeningBackend.class.getResourceAsStream(this.helperResource)) {
      if (in == null) {
        return null;
      }
      return writeHelper(dataDir(), in.readAllBytes());
    }
  }

  /**
   * Materialize the bundled helper bytes into {@code dir/HELPER_NAME}, reusing an identical
   * existing file and replacing any stale/tampered copy atomically.
   */
  static Path writeHelper(Path dir, byte[] bytes) throws IOException {
    Path target = dir.resolve(HELPER_NAME);
    Files.createDirectories(dir);
    if (Files.isRegularFile(target) && Files.size(target) == bytes.length) {
      if (Arrays.equals(Files.readAllBytes(target), bytes)) {
        return target;
      }
    }
    Path temp = Files.createTempFile(dir, "listening-helper-", ".tmp");
    try {
      Files.write(temp, bytes);
      try {
        Files.move(
            temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException e) {
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
      }
    } finally {
      Files.deleteIfExists(temp);
    }
    return target;
  }

  private static void closeQuietly(AutoCloseable closeable) {
    if (closeable == null) {
      return;
    }
    try {
      closeable.close();
    } catch (Exception ignored) {
      // Best effort only.
    }
  }
}
