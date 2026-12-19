# Listening mode: Discord / microphone control

While a Listening screen is open, SpellLearn can silence Discord's audio output and mute the
microphone, then restore the state it found when the screen closes. The feature is on by default and
can be toggled in **AI Settings → Discord** or directly on each Listening screen with the inline
`Discord: ON/OFF` button; its config key is `discord_listening_mode=true|false` in
`config/spelllearn-client.properties`.

Covered screens:

- English IELTS Listening (`com.spelllearn.mod.client.IeltsListeningScreen`);
- German Hören exam (`com.spelllearn.mod.learning.client.DeutschListeningScreen`);
- German Hören trainer (`com.spelllearn.mod.learning.client.CourseListeningScreen`).

The integration is active for the whole Listening screen, not only while the audio is playing, so
pausing the audio does not let Discord notifications or voice chat leak through. Closing the screen
(or submitting and then closing it) restores Discord and the microphone.

## Architecture

```
Listening screens ──begin(this)/end(this)──▶ ListeningMode (facade, reference-counted)
                                              │
                                              ├─ BooleanSupplier: ClientConfig.discordListeningMode
                                              └─ ServiceLoader<ListeningModeBackend>
                                                     ├─ WindowsDiscordListeningBackend  (bundled)
                                                     └─ your OS backend                 (add separately)
```

Relevant Java files:

- `client/listening/ListeningMode.java` — public facade (`begin`, `end`, `recover`, `available`,
  `backendName`) and the JVM shutdown hook.
- `client/listening/ListeningModeController.java` — reference counting and the settings toggle;
  unit-tested without touching audio.
- `client/listening/ListeningModeBackend.java` — platform SPI. Screens never talk to a platform
  directly.
- `client/listening/windows/WindowsDiscordListeningBackend.java` — Windows process/state handling
  for the bundled helper.
- `ClientEvents.setup` calls `ListeningMode.recover()` once at client startup, which lets a backend
  restore state left by a previous crash.

`META-INF/services/com.spelllearn.mod.client.listening.ListeningModeBackend` registers
`WindowsDiscordListeningBackend`. On Linux that class reports `isSupported() == false`; until a
Linux backend is registered, the feature is a safe no-op and the settings screen reports that no
implementation is connected.

## Windows implementation

The backend extracts the bundled helper
`assets/spelllearn/platform/windows/spelllearn-listening-helper.exe` to
`config/spelllearn/listening/spelllearn-listening-helper.exe` and starts it as a resident process:

```
spelllearn-listening-helper.exe watch --state <config>/spelllearn/listening/discord.state --poll-ms 300
```

The helper:

1. restores any stale state file from an earlier crash, then starts watching;
2. finds **Discord** render sessions (`Discord`, `DiscordPTB`, `DiscordCanary`, `DiscordDevelopment`
   processes) with Core Audio (`IAudioSessionManager2` / `ISimpleAudioVolume`), records their
   previous mute value, and mutes only sessions that were not already muted;
3. when at least one Discord render session exists, mutes all active capture endpoints through
   `IAudioEndpointVolume`, again only those that were not already muted. This is what makes the
   microphone stop transmitting while Discord is in a call; Discord's own mute/deafen flags are
   never changed;
4. keeps polling, so Discord sessions created while Listening is active (for example joining a call
   mid-exam) are also muted;
5. on `release` on stdin, or when stdin closes because the game died, restores only what it changed
   and deletes the state file.

`spelllearn-listening-helper.exe recover --state <file>` performs step 5 once for a stale file and
is called from client startup when the state file exists. The Java backend also closes the helper
from the JVM shutdown hook. The helper is a small first-party .NET Framework 4.x program; its source
and build script live in `tools/windows/` (`ListeningHelper.cs`,
`build-listening-helper.ps1`). It has no third-party dependencies.

Important: muting a capture endpoint is system-wide for the duration of Listening (Windows has no
per-application capture mute API); the helper records which endpoints were actually changed and
restores them. If Discord is not running or has no render session (not in a call), the helper does
not touch the microphone. Discord's own mute state is never written, so if the mic was muted in
Discord before Listening, it remains muted afterwards; if the OS microphone was already muted, it
stays muted.

## Adding a Linux (or other OS) backend

No screen or controller changes are necessary.

1. Implement `com.spelllearn.mod.client.listening.ListeningModeBackend` in its own class, for
   example `com.spelllearn.mod.client.listening.linux.LinuxDiscordListeningBackend`:
   - `id()` — stable id such as `linux-discord`;
   - `isSupported()` — `true` only on Linux (and only when your required tools are available);
   - `start()` — mute Discord's output and, if Discord is in a call, the microphone, saving the
     previous state (for example via PipeWire `wpctl`/`pactl`, PulseAudio, or your own helper);
   - `stop()` — restore exactly what was saved, including the case where the microphone was
     already muted; be idempotent;
   - `recover()` — optional; restore a state left by a crash.
2. Add the fully-qualified class name to
   `src/main/resources/META-INF/services/com.spelllearn.mod.client.listening.ListeningModeBackend`
   (one class per line). `ServiceLoader` discovers all entries; the first backend whose
   `isSupported()` returns `true` wins, so the Windows backend is simply skipped on Linux.
   A separate mod jar can also provide its own `META-INF/services` file in the same way.
3. Build the mod. `ListeningMode.available()` will report true on Linux and the settings screen
   will show your backend id. Unit-test your backend outside JUnit if it calls OS tools; the
   controller tests use a fake backend and run everywhere.

Keep the same state-preservation contract as the Windows backend: only mute what was not muted,
record previous state durably (so a crash can be recovered), and restore it on normal close, JVM
shutdown, and next startup. `ListeningMode.begin/end` are reference-counted, so overlapping
Listening screens start once and stop after the last one closes.

## Settings

- Toggle: **AI Settings → Discord** (`DiscordListeningScreen`) and the inline `Discord: ON/OFF`
  button on every Listening screen (`IeltsListeningScreen`, `DeutschListeningScreen`,
  `CourseListeningScreen`). Both share `ListeningMode.toggle()`, save immediately to
  `config/spelllearn-client.properties` as `discord_listening_mode`, and apply the change at once:
  turning it off while a Listening screen is open restores Discord and the microphone immediately;
  turning it on starts suppression again without reopening the screen.
- Default: `true`. On platforms without a supported backend the setting is harmless.
- The controller always tracks open Listening screens, even while the setting is off, so a live
  toggle can start suppression mid-screen. If the setting is off when the last screen closes, no
  backend is started; if it is already running, the controller stops it (restoring state) when the
  setting is turned off or when the last owner leaves.
- First launch extracts the helper and creates `config/spelllearn/listening/`; the state file
  `discord.state` exists only while Listening is active (or after an unclean crash).

## Verification

- `ListeningModeControllerTest` covers reference counting, the toggle, unsupported backends,
  start failure containment, recovery and shutdown.
- `WindowsDiscordListeningBackendTest` covers Windows/helper-resource detection, helper
  extraction/reuse/replacement, command lines, the start → READY → release lifecycle with a fake
  helper process, early helper exit, recovery gating on the state file, and unsupported-host
  no-ops.
- Live GUI-scale-4 screenshots for AI Settings and all three Listening screens, plus the live
  toggle/release observations, are recorded in
  [`docs/screenshots/listening-mode/`](screenshots/listening-mode/) and
  [`docs/LISTENING_MODE_VERIFICATION.txt`](LISTENING_MODE_VERIFICATION.txt).
- The Windows helper can be tested without Discord by matching another audio process:
  `spelllearn-listening-helper.exe watch --state <tmp> --processes javaw` mutes that process's
  render session and the capture endpoints; `release` (or closing stdin) restores both. Use the
  launcher's "AI Settings → Discord" screen for a live UI check at GUI scale 4.
- Live Discord testing requires the desktop app to be in a voice call so that it owns a render
  session; while the Listening screen is open its output should be silent and the mic should not
  transmit, then both should return to their previous state after closing it.
