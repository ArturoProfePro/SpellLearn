package com.spelllearn.mod.client.listening.windows;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WindowsDiscordListeningBackendTest {
  private static final byte[] BUNDLED_HELPER = readBundledHelper();

  @TempDir Path tempDir;

  @Test
  void bundledHelperResourceIsPresent() {
    assertTrue(BUNDLED_HELPER.length > 10_000, "bundled helper exe should be embedded");
  }

  @Test
  void windowsDetectionIsCaseInsensitiveAndRejectsOtherSystems() {
    assertTrue(WindowsDiscordListeningBackend.isWindowsOs("Windows 10"));
    assertTrue(WindowsDiscordListeningBackend.isWindowsOs("Windows 11"));
    assertTrue(WindowsDiscordListeningBackend.isWindowsOs("windows"));
    assertFalse(WindowsDiscordListeningBackend.isWindowsOs("Linux"));
    assertFalse(WindowsDiscordListeningBackend.isWindowsOs("Mac OS X"));
    assertFalse(WindowsDiscordListeningBackend.isWindowsOs(""));
    assertFalse(WindowsDiscordListeningBackend.isWindowsOs(null));
  }

  @Test
  void supportedRequiresWindowsHostAndBundledResource() {
    WindowsDiscordListeningBackend supported =
        backend(tempDir.resolve("cfg"), WindowsDiscordListeningBackend.HELPER_RESOURCE, true, null);
    assertTrue(supported.isSupported());
    assertFalse(
        backend(
                tempDir.resolve("cfg2"),
                WindowsDiscordListeningBackend.HELPER_RESOURCE,
                false,
                null)
            .isSupported());
    assertFalse(
        backend(tempDir.resolve("cfg3"), "/assets/spelllearn/missing-helper.exe", true, null)
            .isSupported());
  }

  @Test
  void helperExtractionWritesReusesIdenticalFileAndReplacesChangedBytes() throws IOException {
    Path dir = tempDir.resolve("listening");
    byte[] first = {1, 2, 3, 4};
    Path helper = WindowsDiscordListeningBackend.writeHelper(dir, first);
    assertEquals(dir.resolve(WindowsDiscordListeningBackend.HELPER_NAME), helper);
    assertArrayEquals(first, Files.readAllBytes(helper));

    FileTime old = FileTime.fromMillis(1_000_000L);
    Files.setLastModifiedTime(helper, old);
    assertEquals(helper, WindowsDiscordListeningBackend.writeHelper(dir, first));
    assertEquals(old, Files.getLastModifiedTime(helper), "identical bytes must be reused");

    byte[] second = {9, 8, 7};
    assertEquals(helper, WindowsDiscordListeningBackend.writeHelper(dir, second));
    assertArrayEquals(second, Files.readAllBytes(helper));
    try (Stream<Path> files = Files.list(dir)) {
      assertEquals(List.of(helper), files.toList(), "no temp files may be left behind");
    }
  }

  @Test
  void commandLinesContainHelperStatePollIntervalAndRecoverMode() {
    Path helper = tempDir.resolve("helper.exe");
    Path state = tempDir.resolve("discord.state");
    assertEquals(
        List.of(helper.toString(), "watch", "--state", state.toString(), "--poll-ms", "300"),
        WindowsDiscordListeningBackend.watchCommand(helper, state));
    assertEquals(
        List.of(helper.toString(), "recover", "--state", state.toString()),
        WindowsDiscordListeningBackend.recoverCommand(helper, state));
  }

  @Test
  void startExtractsHelperWaitsForReadyAndStopSendsRelease() throws IOException {
    Path cfg = tempDir.resolve("cfg");
    List<List<String>> commands = new ArrayList<>();
    FakeProcess fake =
        new FakeProcess("READY processes=Discord poll-ms=300\nINFO poll\n", false, 0);
    WindowsDiscordListeningBackend backend =
        backend(
            cfg,
            WindowsDiscordListeningBackend.HELPER_RESOURCE,
            true,
            command -> {
              commands.add(List.copyOf(command));
              return fake;
            });

    backend.start();

    Path dir = cfg.resolve("spelllearn").resolve("listening");
    Path helper = dir.resolve(WindowsDiscordListeningBackend.HELPER_NAME);
    Path state = dir.resolve(WindowsDiscordListeningBackend.STATE_NAME);
    assertEquals(1, commands.size());
    assertEquals(
        List.of(helper.toString(), "watch", "--state", state.toString(), "--poll-ms", "300"),
        commands.get(0));
    assertArrayEquals(BUNDLED_HELPER, Files.readAllBytes(helper));
    assertTrue(Files.isDirectory(state.getParent()));
    assertTrue(fake.isAlive(), "fake helper stays resident until release");

    backend.stop();

    assertEquals("release\n", fake.stdin.toString(StandardCharsets.US_ASCII));
    assertFalse(fake.isAlive(), "stop must wait until the helper exits");
  }

  @Test
  void startClearsStateWhenHelperExitsBeforeReady() throws IOException {
    Path cfg = tempDir.resolve("cfg");
    FakeProcess earlyExit = new FakeProcess("", true, 3);
    WindowsDiscordListeningBackend backend =
        backend(cfg, WindowsDiscordListeningBackend.HELPER_RESOURCE, true, command -> earlyExit);

    backend.start();

    assertEquals("", earlyExit.stdin.toString(StandardCharsets.US_ASCII));
    backend.stop(); // already cleared: must not write release or launch again
    assertEquals("", earlyExit.stdin.toString(StandardCharsets.US_ASCII));
  }

  @Test
  void recoverRunsOnlyWhenStateFileExists() throws IOException {
    Path cfg = tempDir.resolve("cfg");
    Path dir = cfg.resolve("spelllearn").resolve("listening");
    Files.createDirectories(dir);
    Path state = dir.resolve(WindowsDiscordListeningBackend.STATE_NAME);
    Files.writeString(state, "SPELLLEARN-LISTENING-STATE v1\n", StandardCharsets.UTF_8);
    List<List<String>> commands = new ArrayList<>();
    FakeProcess recovered = new FakeProcess("RESTORED render=0 capture=0\n", true, 0);
    WindowsDiscordListeningBackend backend =
        backend(
            cfg,
            WindowsDiscordListeningBackend.HELPER_RESOURCE,
            true,
            command -> {
              commands.add(List.copyOf(command));
              return recovered;
            });

    backend.recover();

    Path helper = dir.resolve(WindowsDiscordListeningBackend.HELPER_NAME);
    assertEquals(1, commands.size());
    assertEquals(
        List.of(helper.toString(), "recover", "--state", state.toString()), commands.get(0));
    assertArrayEquals(BUNDLED_HELPER, Files.readAllBytes(helper));

    Files.delete(state);
    backend.recover();
    assertEquals(1, commands.size(), "recover must be a no-op without a stale state file");
  }

  @Test
  void unsupportedBackendNeverLaunchesHelperOrCreatesDataDir() throws IOException {
    Path cfg = tempDir.resolve("cfg");
    AtomicInteger launches = new AtomicInteger();
    WindowsDiscordListeningBackend backend =
        backend(
            cfg,
            "/assets/spelllearn/missing-helper.exe",
            true,
            command -> {
              launches.incrementAndGet();
              return new FakeProcess("", true, 0);
            });

    assertFalse(backend.isSupported());
    backend.start();
    backend.stop();
    backend.recover();

    assertEquals(0, launches.get());
    assertFalse(Files.exists(cfg.resolve("spelllearn").resolve("listening")));
  }

  @Test
  void stopWithoutStartIsNoOp() {
    WindowsDiscordListeningBackend backend =
        backend(
            tempDir.resolve("cfg"),
            WindowsDiscordListeningBackend.HELPER_RESOURCE,
            true,
            command -> {
              throw new AssertionError("must not launch a helper");
            });
    backend.stop();
  }

  private static WindowsDiscordListeningBackend backend(
      Path configDir,
      String helperResource,
      Boolean supportedOnHost,
      WindowsDiscordListeningBackend.ProcessFactory factory) {
    return new WindowsDiscordListeningBackend(configDir, helperResource, supportedOnHost, factory);
  }

  private static byte[] readBundledHelper() {
    try (InputStream in =
        WindowsDiscordListeningBackend.class.getResourceAsStream(
            WindowsDiscordListeningBackend.HELPER_RESOURCE)) {
      if (in == null) {
        throw new AssertionError("bundled helper resource is missing from test classpath");
      }
      return in.readAllBytes();
    } catch (IOException e) {
      throw new AssertionError(e);
    }
  }

  /** Minimal in-memory Process: READY arrives on stdout; writing "release" makes it exit 0. */
  private static final class FakeProcess extends Process {
    private final ByteArrayInputStream stdout;
    private final ByteArrayOutputStream stdin = new ByteArrayOutputStream();
    private final CountDownLatch exited = new CountDownLatch(1);
    private final int exitCode;
    private final OutputStream stdinView =
        new FilterOutputStream(stdin) {
          @Override
          public void write(int b) throws IOException {
            out.write(b);
            maybeExit();
          }

          @Override
          public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            maybeExit();
          }

          @Override
          public void flush() throws IOException {
            out.flush();
            maybeExit();
          }
        };

    FakeProcess(String stdoutText, boolean alreadyExited, int exitCode) {
      this.stdout = new ByteArrayInputStream(stdoutText.getBytes(StandardCharsets.UTF_8));
      this.exitCode = exitCode;
      if (alreadyExited) {
        this.exited.countDown();
      }
    }

    private void maybeExit() {
      if (stdin.toString(StandardCharsets.US_ASCII).contains("release")) {
        exited.countDown();
      }
    }

    @Override
    public OutputStream getOutputStream() {
      return stdinView;
    }

    @Override
    public InputStream getInputStream() {
      return stdout;
    }

    @Override
    public InputStream getErrorStream() {
      return new ByteArrayInputStream(new byte[0]);
    }

    @Override
    public int waitFor() throws InterruptedException {
      exited.await();
      return exitCode;
    }

    @Override
    public boolean waitFor(long timeout, TimeUnit unit) throws InterruptedException {
      return exited.await(timeout, unit);
    }

    @Override
    public int exitValue() {
      if (exited.getCount() > 0) {
        throw new IllegalThreadStateException("helper still running");
      }
      return exitCode;
    }

    @Override
    public void destroy() {
      exited.countDown();
    }

    @Override
    public boolean isAlive() {
      return exited.getCount() > 0;
    }
  }
}
