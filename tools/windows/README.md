# SpellLearn Listening Helper (Windows)

`spelllearn-listening-helper.exe` is the Windows helper for the SpellLearn
"Listening" mode.  While a Listening exercise is active it mutes Discord's
render audio sessions and the microphone (all active capture endpoints), and
afterwards restores exactly the states it changed.  It uses Windows Core Audio
(WASAPI) only: no Discord settings/hotkeys, no keyboard hooks, no volume-level
changes, no third-party dependencies.

Shipped artifact:

```
src\main\resources\assets\spelllearn\platform\windows\spelllearn-listening-helper.exe
```

Sources / tooling in this directory:

| File | Purpose |
| --- | --- |
| `ListeningHelper.cs` | Complete helper source (C# 5, .NET Framework 4.x, x64). |
| `build-listening-helper.ps1` | Builds the shipped exe with `csc.exe /platform:x64`. |
| `test-listening-helper.ps1` | Live test suite (mutes/unmutes real audio; restores baseline in `finally`). |
| `AudioTestTool.cs` | Test-only audio state inspector/controller; compiled into `%TEMP%`, never shipped. |
| `test-artifacts/` | Local generated test output (git-ignored): last test log (`test-run.log`), baseline snapshot and state-file samples. |

## Build

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\windows\build-listening-helper.ps1
```

Equivalent manual command:

```bat
C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe /nologo /target:exe /platform:x64 ^
  /optimize+ /warn:4 /codepage:65001 /r:System.dll /r:System.Core.dll ^
  /out:src\main\resources\assets\spelllearn\platform\windows\spelllearn-listening-helper.exe ^
  tools\windows\ListeningHelper.cs
```

No NuGet packages, no MSBuild, no extra references.  The build output is a
single ~36 KB exe.

## CLI

```
spelllearn-listening-helper.exe watch --state <file> [--poll-ms <ms>]
                                      [--processes <name[,name...]>]
spelllearn-listening-helper.exe recover --state <file>
```

Defaults: `--poll-ms 350` (allowed 10..600000), `--processes`
`Discord,DiscordPTB,DiscordCanary,DiscordDevelopment`.  Process names are
compared case-insensitively; a trailing `.exe` is stripped.  `--processes` is
the diagnostic override used by the tests (e.g. `--processes javaw`).

`recover` accepts (and ignores) `--poll-ms`/`--processes` for call-site
symmetry, so a single argument template can be reused.

### `watch`

1. **Stale restore.**  If the state file exists, read it and restore the
   recorded states (un-mute recorded capture endpoints and existing recorded
   render sessions), then start a fresh state file for this run.  A corrupt
   state file is reported (`ERROR stale-state-invalid ... action=delete`) and
   discarded.
2. **Suppress render sessions.**  Enumerate all active render endpoints
   (`IMMDeviceEnumerator::EnumAudioEndpoints(eRender, DEVICE_STATE_ACTIVE)`),
   open `IAudioSessionManager2`, enumerate sessions, and for every session
   owned by a target process:
   * not tracked, not previously seen muted, `GetMute() == false` -> record the
     session id in the state file (write-ahead), then
     `ISimpleAudioVolume::SetMute(true)`; log `MUTED render ...`;
   * already muted before the helper ever touched it -> never touched, never
     recorded (log `INFO render-already-muted ...`); this preserves
     true -> true;
   * tracked -> if something else unmutes it during Listening, it is re-muted
     (log `MUTED render-again ...`);
   * tracked and no longer enumerated -> removed from the state
     (`INFO render-session-gone ...`), unless its endpoint could not be
     enumerated this poll.
3. **Suppress the microphone.**  As soon as at least one target-process render
   session exists, mute every active capture endpoint
   (`EnumAudioEndpoints(eCapture, ...)` -> `IAudioEndpointVolume::SetMute(true)`):
   * endpoints that were unmuted are recorded in the state file first, then
     muted; log `MUTED capture endpoint=...`;
   * endpoints that were already muted are never touched and never recorded
     (`INFO capture-already-muted ...`), preserving true -> true;
   * the capture scan keeps running while Listening (capture endpoints plugged
     in later are muted too; tracked endpoints unmuted externally are
     re-muted);
   * no target session has appeared -> the microphone is not touched at all.
   Once engaged, microphone suppression stays on until release (even if the
   target session ends).
4. **Release.**  Ends when stdin yields a line `release` (case-insensitive,
   trimmed) or stdin reaches EOF (parent/Java/game closed the pipe or died),
   or on Ctrl+C:
   * recorded render sessions still present -> `SetMute(false)`;
   * recorded capture endpoints still present -> `SetMute(false)`;
   * sessions/endpoints that are gone need no restore (counted as `gone`);
   * state file deleted; `RESTORED ...` printed; exit code 0.
   If some existing object could not be un-muted (HRESULT failure), the
   unresolved record(s) are kept in the state file, `ERROR restore-incomplete
   ...` is printed and the exit code is 1 so `recover` can retry.

### `recover`

* State file absent: `INFO recover nothing-to-do ...`, exit 0.
* State file present: restore recorded render sessions and capture endpoints
  (un-mute), delete the state file, print `RESTORED ...`, exit 0.
* Records that cannot be restored/verified stay in the state file (rewritten
  with only those records), `ERROR restore-incomplete ...`, exit 1.
* Invalid/corrupt state file: `ERROR state-invalid ...`, file left untouched,
  exit 1.

This is the recovery path after the helper process was killed/crashed, or
after the game/Java died without closing stdin cleanly.

## stdout protocol

ASCII lines (`\r\n`), one event per line, first token:

```
READY processes=<list> poll-ms=<n> state=<path>
MUTED render pid=<pid> proc=<name> instance=<session instance id>
MUTED render-again pid=<pid> proc=<name> instance=<session instance id>
MUTED capture endpoint=<endpoint id>
MUTED capture-again endpoint=<endpoint id>
INFO stale-state found render=<n> capture=<n> path=<path>
INFO stale-restored render=<n> render-gone=<n> capture=<n> capture-gone=<n> unresolved=<n>
INFO render-already-muted pid=<pid> proc=<name> instance=<...>
INFO capture-already-muted endpoint=<...>
INFO render-persisted-mute-adopted pid=<pid> proc=<name> exe=<name> instance=<...>
INFO discord-session-present count=<n> action=mute-capture
INFO render-session-gone pid=<pid> proc=<name> instance=<...>
INFO release render=<n> capture=<n>
INFO recover found render=<n> capture=<n> state=<path>
INFO recover nothing-to-do state=<path>
RESTORED render=<restored> render-gone=<gone> capture=<restored> capture-gone=<gone>
ERROR <detail...>
```

State-transition events are logged once; polling does not spam.  Repeated
polling errors are logged once per key (`ErrorOnce`).  stdout is written
through a writer that swallows broken-pipe/closed-handle errors and disables
further output, so a closed stdout never prevents restoration
(verified by T8).

Usage errors go to stderr; exit code 2.

Exit codes:

| Code | Meaning |
| --- | --- |
| 0 | Done: restored / nothing to recover / no-op. |
| 1 | Restore incomplete (unresolved records kept in the state file), state file could not be written/deleted, invalid state on `recover`, or fatal error. |
| 2 | Usage / argument error. |

## State file

UTF-8/ASCII text, deterministic, atomically written:

```
SPELLLEARN-LISTENING-STATE v1
render <base64(UTF-8 session instance identifier)>
capture <base64(UTF-8 capture endpoint id)>
```

Only the identifiers needed to find the same object again are stored, and
only for objects the helper itself muted.  Rendering sessions are keyed by
the WASAPI session instance identifier (unique per session and stable while it
exists, e.g. `{endpoint-id}|\Device\...\Discord.exe%b{...}|1%b<pid>`); capture
endpoints are keyed by their `IMMDevice` id.

Atomic write: `FileStream` to `<state>.tmp-<pid>-<tick>`, `Flush(true)`
(fsync), then `File.Replace` over the destination (fallback: delete + move).
A crash leaves either the old or the new complete file.

Write-ahead ordering: new session ids / capture endpoint ids are written to
the state file **before** the corresponding `SetMute(true)` call.  A crash
between the write and the mute therefore only makes `recover` un-mute
something that is already unmuted (no-op), never the opposite.

Lifecycle:

* `watch` start: stale state restored; a fresh state file (header, plus any
  unresolved stale records) is written immediately, so the state file exists
  for the whole watch run.
* On each change (new mute, vanished session, failed mute) the state file is
  rewritten atomically.
* Release / `recover`: state file deleted once restore is complete.
* Crash / kill: state file remains with exactly the tracked objects;
  `recover` (or the next `watch` start, which performs the same stale
  restore) un-mutes them.

## Process identification (two independent paths)

A render session is considered "target" when the owning PID's process name, or
the executable base name embedded in the session instance identifier, matches
one of `--processes` (case-insensitive).  The PID is obtained through
`IAudioSessionControl2::GetProcessId`; `AUDCLNT_S_NO_SINGLE_PROCESS`
(`0x0889000D`, e.g. the system-sounds session) means "no single owner" and is
not treated as an error.

Why both paths: when the helper runs inside restricted environments (the DSH
agent sandbox in this session starts exes located in the workspace with a
process view limited to 10 processes; `Process.GetProcessById(3616)` fails and
`javaw` is invisible), the instance identifier still contains
`\Device\HarddiskVolume3\...\javaw.exe` / `...\powershell.exe`, which is
enough to identify the owning application.  Under a normal user launch the
process-name lookup also succeeds.  System-sounds sessions (`...|#%b...`)
have no executable path and are ignored.

## DSH test-environment notes

* The helper exe in `src\main\resources\...\platform\windows\` is launched by
  the tests from the workspace.  In this environment that makes it run with
  the restricted process view and with writes outside the workspace denied
  (a state path in `%TEMP%` failed with `UnauthorizedAccessException`), which
  is why the tests keep `--state` inside `tools\windows\test-artifacts\`.
  This is a harness artifact, not a helper requirement; a normal game launch
  can pass any writable user path.
* The test tool and the helper were also verified from a `%TEMP%` copy
  (unrestricted process view): same results, identification via process name
  works there too.
* `--state` paths inside the workspace work for both restricted and
  unrestricted launches.

## Tests

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File tools\windows\test-listening-helper.ps1
```

The script builds the helper (pass `-SkipBuild` to skip), builds
`AudioTestTool.cs` into `%TEMP%\spelllearn-listening-tests\audio-test-tool.exe`,
snapshots the current audio state (`test-artifacts\baseline.snapshot`), runs
the live cases below (`--processes javaw` unless noted), and restores the
baseline snapshot in `finally`, printing the final audio list.  Full output is
written to `test-artifacts\test-run.log`.

Cases:

| Case | What is verified |
| --- | --- |
| T1 | `watch --processes javaw`: before all unmuted -> during javaw render session muted + both capture endpoints muted -> state file has 1 render + 2 capture records -> `release` -> exit 0, `RESTORED render=1 ... capture=2`, state file deleted, all unmuted again. |
| T2 | stdin EOF (close stdin) restores and exits 0. |
| T3 | `Kill()` of a running watch leaves audio muted and the state file present; `recover --state` exits 0, restores both, deletes the state file; second `recover` is a no-op exit 0; corrupt state gives exit 1, `ERROR state-invalid`, file kept. |
| T3d | `recover` on a state file whose capture endpoint is already unmuted: `IAudioEndpointVolume::SetMute(false)` returns `S_FALSE` (1), which is treated as success; exit 0 and state deleted. |
| T4 | After a killed watch, the next `watch` start restores the stale state first (`INFO stale-state found`, `INFO stale-restored`), re-suppresses, and restores normally on release. |
| T5a | Pre-muted javaw session + capture endpoint 0, unmuted capture endpoint 1: helper records only capture 1, leaves javaw and capture 0 untouched; after release javaw/capture 0 are still muted (true -> true), capture 1 is unmuted (false -> false), state had exactly one `capture` record. |
| T5b | Everything pre-muted: nothing recorded, no `MUTED` events, all stay muted after release. |
| T6 | `--processes NoSuchProcessXYZ123`: microphone and javaw untouched, state file empty, `RESTORED render=0 ... capture=0`. |
| T7 | Target render session appearing during watch (silent `SoundPlayer` session owned by `powershell.exe`, target `--processes powershell`): no target initially -> mic untouched; session appears -> muted, mic muted; session ends -> pruned from state (`INFO render-session-gone`, render record gone, capture records kept, mic still muted); release restores capture endpoints, javaw never touched. |
| T8 | Closed stdout pipe (`audio-test-tool closed-stdout-test`): helper was suppressed, parent closes its stdout read end, sends release -> helper still exits 0, restores audio and deletes the state file. |
| T9 | Windows per-app mute persistence: after the helper muted a `powershell.exe` session and that process is killed, a new session of the same exe starts muted (persisted). During the same watch the helper adopts it (`INFO render-persisted-mute-adopted`), records it, and release unmutes it (`RESTORED render=1`), clearing the persisted preference. |

Last local run: **143 checks passed, 0 failed** (generated `test-artifacts\test-run.log`, git-ignored).
The `finally` block restored the baseline: javaw render session
`muted=False`, both capture endpoints `muted=False`, no state files left, no
helper/player processes left.

The tests use a silent 2-second 8 kHz WAV for the `powershell.exe` sessions,
so they make no audible noise.  `Reset-PlayerAppMute` in the test script
clears any persisted per-app mute for `powershell.exe` via a short silent
session + `SetMute(false)` before T7/T9 and in the cleanup (test-only).

## Known limitations

1. **Windows per-app mute persistence (Windows 10/11).**  Windows stores
   per-app mute preferences per executable
   (`HKCU\Software\Microsoft\Internet Explorer\LowRegistry\Audio\PolicyConfig\PropertyStore`).
   When a tracked session ends *while it is muted* (the app closes/crashes
   during Listening), the next session started by that exe begins muted.
   * If a new session of that same exe appears while the same `watch` is
     still running, it is adopted and un-muted at release (T9).
   * If the app is relaunched only after the helper exited (or the helper was
     killed and the app's session ended before `recover`/the next `watch`
     start), the persisted per-app mute can remain; the user may need to
     un-mute the app in the Windows Volume Mixer.  The helper does not write
     the undocumented registry policy store to clear it.  (For Discord this
     only matters if Discord fully exits/restarts during Listening; for
     `javaw` only if Minecraft exits/crashes while its session is muted.)
2. **Identification of own/other sessions.**  Target matching uses the process
   name and the exe base name from the session instance identifier.  Sessions
   without an executable path (packaged/UWP apps, some virtual audio apps) can
   only be matched by process name when the process list is visible.  Renamed
   clients (e.g. Discord forks) need `--processes` extended.
3. **Pre-muted state is intentionally never touched** (true -> true), even if
   the user un-mutes that object manually during Listening; only objects the
   helper itself muted are tracked and restored.
4. **Concurrent `watch` runs on the same state path are not locked.**  Run one
   watch per state file; `recover` is meant for after the helper exited/died.
5. **stdin must stay open with the parent.**  Closing stdin is a release
   signal by design, so `watch` launched with a closed/invalid stdin restores
   stale state and exits immediately.  The Java side must keep the child's
   stdin pipe open and write `release\n` (or close it) when Listening ends.
6. **Polling latency.**  New sessions/capture endpoints are noticed on the
   next poll (default 350 ms); short notification sounds that end within one
   poll interval may not be observed.
7. **Restore failure policy.**  If `SetMute(false)` fails for an object that
   still exists, the record stays in the state file and exit code is 1;
   `recover` retries.  Objects that disappeared are dropped as "gone".
8. **Windows only** (.NET Framework 4.x x64; `csc.exe` from
   `Framework64\v4.0.30319`).  No ARM64 build; ARM64 Windows can run the x64
   helper under emulation.
9. **No endpoint/role filtering beyond "active".**  All active render
   endpoints are scanned for target sessions, and all active capture
   endpoints are muted while the microphone is engaged (per requirement).
10. **Helper crash/termination** (`Kill`, process crash) does not restore
    immediately; the state file remains and `recover` (or the next `watch`
    start) restores.  Graceful Ctrl+C is handled and restores.

## Manual/quick usage

```powershell
# start watch with stdin kept open; read stdout lines READY/MUTED/...
$psi = New-Object System.Diagnostics.ProcessStartInfo
$psi.FileName = '...\spelllearn-listening-helper.exe'
$psi.Arguments = 'watch --state C:\path\state.txt --processes javaw --poll-ms 150'
$psi.UseShellExecute = $false
$psi.RedirectStandardInput = $true
$psi.RedirectStandardOutput = $true
$p = [System.Diagnostics.Process]::Start($psi)

# ... later: end listening
$p.StandardInput.WriteLine('release'); $p.StandardInput.Flush()
$p.WaitForExit()
```

Crash recovery:

```powershell
...\spelllearn-listening-helper.exe recover --state C:\path\state.txt
```

## Verified environment

Windows 10 Pro 19045, .NET Framework 4.8.9037 `csc.exe`, x64, one Minecraft
`javaw.exe` render session (pid 3616) and two active capture endpoints; no
Discord session was active during testing (Discord processes running, not in
a call), so Discord-identification was exercised through `--processes javaw`
and `--processes powershell` (silent render session) with the same code path.
The `IAudioSessionManager2`/`IAudioSessionControl2`/`ISimpleAudioVolume`/
`IAudioEndpointVolume` vtable orders match `AudioProbe.cs` (and mingw
`endpointvolume.h`); `[PreserveSig]` is used to inspect HRESULTs directly.
