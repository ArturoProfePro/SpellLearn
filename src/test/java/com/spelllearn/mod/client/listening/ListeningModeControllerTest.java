package com.spelllearn.mod.client.listening;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class ListeningModeControllerTest {
  private static final org.slf4j.Logger LOG =
      LoggerFactory.getLogger(ListeningModeControllerTest.class);

  @Test
  void startsOnceForSharedOwnersAndStopsAfterLastOwner() {
    FakeBackend backend = new FakeBackend("fake", true);
    ListeningModeController controller = new ListeningModeController(backend, () -> true, LOG);
    Object first = new Object();
    Object second = new Object();

    controller.begin(first);
    controller.begin(first);
    controller.begin(second);
    assertEquals(1, backend.starts);
    assertEquals(0, backend.stops);

    controller.end(first);
    assertEquals(0, backend.stops);
    controller.end(second);
    assertEquals(1, backend.stops);
    controller.end(second);
    assertEquals(1, backend.stops);
  }

  @Test
  void disabledSettingDoesNotStartOrStopTheBackend() {
    FakeBackend backend = new FakeBackend("fake", true);
    AtomicBoolean enabled = new AtomicBoolean(false);
    ListeningModeController controller = new ListeningModeController(backend, enabled::get, LOG);
    Object owner = new Object();

    controller.begin(owner);
    controller.end(owner);
    assertEquals(0, backend.starts);
    assertEquals(0, backend.stops);
  }

  @Test
  void switchingTheSettingOffWhileListeningStillRestoresOnEnd() {
    FakeBackend backend = new FakeBackend("fake", true);
    AtomicBoolean enabled = new AtomicBoolean(true);
    ListeningModeController controller = new ListeningModeController(backend, enabled::get, LOG);
    Object owner = new Object();

    controller.begin(owner);
    enabled.set(false);
    controller.end(owner);
    assertEquals(1, backend.starts);
    assertEquals(1, backend.stops);
  }

  @Test
  void liveRefreshTracksTheSettingWhileAListeningScreenRemainsOpen() {
    FakeBackend backend = new FakeBackend("fake", true);
    AtomicBoolean enabled = new AtomicBoolean(false);
    ListeningModeController controller = new ListeningModeController(backend, enabled::get, LOG);
    Object owner = new Object();

    controller.begin(owner);
    assertEquals(0, backend.starts);

    enabled.set(true);
    controller.refresh();
    assertEquals(1, backend.starts);
    assertEquals(0, backend.stops);

    enabled.set(false);
    controller.refresh();
    assertEquals(1, backend.stops);

    enabled.set(true);
    controller.refresh();
    assertEquals(2, backend.starts);

    controller.end(owner);
    assertEquals(2, backend.stops);
  }

  @Test
  void refreshWithoutAnOpenScreenDoesNotStartTheBackend() {
    FakeBackend backend = new FakeBackend("fake", true);
    ListeningModeController controller = new ListeningModeController(backend, () -> true, LOG);

    controller.refresh();
    assertEquals(0, backend.starts);
    assertEquals(0, backend.stops);
  }

  @Test
  void unsupportedBackendIsReportedAndNeverStarted() {
    FakeBackend backend = new FakeBackend("none", false);
    ListeningModeController controller = new ListeningModeController(backend, () -> true, LOG);

    assertFalse(controller.available());
    assertEquals("none", controller.backendName());
    controller.begin(new Object());
    assertEquals(0, backend.starts);
  }

  @Test
  void nullOwnerAndRepeatedEndAreIgnored() {
    FakeBackend backend = new FakeBackend("fake", true);
    ListeningModeController controller = new ListeningModeController(backend, () -> true, LOG);

    controller.begin(null);
    controller.end(null);
    controller.end(new Object());
    assertEquals(0, backend.starts);
    assertEquals(0, backend.stops);
  }

  @Test
  void startFailureIsContainedAndDoesNotLeaveTheControllerStarted() {
    FakeBackend backend = new FakeBackend("fake", true);
    backend.startFailure = new IllegalStateException("boom");
    ListeningModeController controller = new ListeningModeController(backend, () -> true, LOG);
    Object owner = new Object();

    controller.begin(owner);
    assertEquals(1, backend.starts);
    controller.end(owner);
    assertEquals(0, backend.stops);
    controller.begin(new Object());
    assertEquals(2, backend.starts);
  }

  @Test
  void recoverRunsEvenWhenTheFeatureIsDisabled() {
    FakeBackend backend = new FakeBackend("fake", true);
    ListeningModeController controller = new ListeningModeController(backend, () -> false, LOG);

    controller.recover();
    assertEquals(1, backend.recovers);
  }

  @Test
  void shutdownStopsAnActiveBackendAndClearsOwners() {
    FakeBackend backend = new FakeBackend("fake", true);
    ListeningModeController controller = new ListeningModeController(backend, () -> true, LOG);
    controller.begin(new Object());
    controller.shutdown();
    assertEquals(1, backend.stops);

    Object next = new Object();
    controller.begin(next);
    assertEquals(2, backend.starts);
  }

  @Test
  void firstSupportedBackendWins() {
    FakeBackend linux = new FakeBackend("linux-discord", false);
    FakeBackend windows = new FakeBackend("windows-discord", true);
    FakeBackend other = new FakeBackend("other", true);

    assertSame(windows, ListeningMode.selectBackend(List.of(linux, windows, other)));
    assertNull(ListeningMode.selectBackend(List.of(linux)));
    assertNull(ListeningMode.selectBackend(List.of()));
    assertNull(ListeningMode.selectBackend(null));
  }

  @Test
  void backendNameComesFromTheSelectedBackendWhenSupported() {
    FakeBackend backend = new FakeBackend("windows-discord", true);
    ListeningModeController controller = new ListeningModeController(backend, () -> true, LOG);

    assertTrue(controller.available());
    assertEquals("windows-discord", controller.backendName());
  }

  private static final class FakeBackend implements ListeningModeBackend {
    private final String id;
    private final boolean supported;
    private int starts;
    private int stops;
    private int recovers;
    private RuntimeException startFailure;

    FakeBackend(String id, boolean supported) {
      this.id = id;
      this.supported = supported;
    }

    @Override
    public String id() {
      return this.id;
    }

    @Override
    public boolean isSupported() {
      return this.supported;
    }

    @Override
    public void start() {
      this.starts++;
      if (this.startFailure != null) {
        throw this.startFailure;
      }
    }

    @Override
    public void stop() {
      this.stops++;
    }

    @Override
    public void recover() {
      this.recovers++;
    }
  }
}
