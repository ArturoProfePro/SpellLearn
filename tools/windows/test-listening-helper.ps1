#requires -Version 5.1
<#
.SYNOPSIS
  Live test suite for spelllearn-listening-helper.exe.

.DESCRIPTION
  Exercises the helper against a real audio device and the running Minecraft
  javaw process (render session) and the active capture endpoints (microphone).

  Cases:
    T1  watch: mute javaw render session + capture endpoints, release line,
        restore, state file lifecycle.
    T2  watch: stdin EOF triggers restore.
    T3  kill -9 style crash -> `recover` restores and deletes state; recover
        no-op and invalid-state handling.
    T4  stale state left by a killed run is restored by the next watch start.
    T5  pre-muted states are NOT touched/recorded (true->true) and mixed
        pre-muted / unmuted states are restored to their originals.
    T6  no target process session -> microphone is not touched.
    T7  a target render session that appears during watch is muted, triggers
        microphone suppression, and is pruned from the state when it ends.
    T8  closed stdout pipe never prevents restore (helper still exits 0 and
        removes the state file).

  The current audio state is captured in a baseline snapshot first and is
  restored in a finally block even when a check fails.  Test-only helper
  binaries are compiled into %TEMP%; logs/snapshots go to tools\windows\test-artifacts.

.PARAMETER HelperPath
  Helper exe to test (default: the shipped resource artifact).

.PARAMETER SkipBuild
  Do not rebuild the helper before testing (default: build via
  build-listening-helper.ps1).
#>
[CmdletBinding()]
param(
  [string]$HelperPath,
  [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $scriptDir '..\..'))
if ([string]::IsNullOrWhiteSpace($HelperPath)) {
  $HelperPath = Join-Path $repoRoot 'src\main\resources\assets\spelllearn\platform\windows\spelllearn-listening-helper.exe'
}
$HelperPath = [System.IO.Path]::GetFullPath($HelperPath)

$art = Join-Path $scriptDir 'test-artifacts'
$tempDir = Join-Path $env:TEMP 'spelllearn-listening-tests'
$logFile = Join-Path $art 'test-run.log'
$script:pass = 0
$script:fail = 0
$script:activeHelpers = @()
$script:players = @()

New-Item -ItemType Directory -Force -Path $art | Out-Null
New-Item -ItemType Directory -Force -Path $tempDir | Out-Null
Set-Content -LiteralPath $logFile -Value ("# spelllearn-listening-helper test run " + (Get-Date -Format 'yyyy-MM-dd HH:mm:ss')) -Encoding UTF8

function Say {
  param([string]$Text = '')
  Write-Host $Text
  Add-Content -LiteralPath $logFile -Value $Text -Encoding UTF8
}

function Check {
  param([string]$Name, [bool]$Condition, [string]$Detail = '')
  if ($Condition) {
    $script:pass++
    Say ("PASS " + $Name)
  } else {
    $script:fail++
    Say ("FAIL " + $Name + $(if ($Detail) { " :: " + $Detail } else { "" }))
  }
}

function Get-Lines {
  param([string]$Text)
  if ($null -eq $Text) { return @() }
  return @($Text -split "`r?`n" | Where-Object { $_.Length -gt 0 })
}

function Get-StateText {
  param([string]$Path)
  if (Test-Path -LiteralPath $Path) { return (Get-Content -LiteralPath $Path -Raw) }
  return $null
}

function Get-StateKindCount {
  param([string]$Text, [string]$Kind)
  if ($null -eq $Text) { return -1 }
  return @($Text -split "`r?`n" | Where-Object { $_ -like ($Kind + ' *') }).Count
}

function Get-RenderLines { param([string[]]$Lines) return @($Lines | Where-Object { $_ -like 'RENDER *' }) }
function Get-CaptureLines { param([string[]]$Lines) return @($Lines | Where-Object { $_ -like 'CAPTURE *' }) }

function Get-JavawMutedText {
  param([string[]]$Lines)
  $r = @($Lines | Where-Object { $_ -match '^RENDER pid=\d+ proc=javaw ' })
  if ($r.Count -eq 0) { return 'none' }
  foreach ($line in $r) { if ($line -notmatch ' muted=True ') { return 'False' } }
  return 'True'
}

function Get-PowershellSessionLines {
  param([string[]]$Lines)
  return @($Lines | Where-Object { $_ -match '^RENDER pid=\d+ proc=powershell ' })
}

function Get-CaptureMutes {
  param([string[]]$Lines)
  $caps = @($Lines | Where-Object { $_ -like 'CAPTURE *' })
  $out = @()
  foreach ($c in $caps) { if ($c -match ' muted=(True|False) ') { $out += $Matches[1] } }
  return $out
}

function Get-AudioList {
  $l = @(& $script:tool list)
  return $l
}

function Write-AudioList {
  param([string]$Label, [string[]]$Lines)
  Say ("--- audio " + $Label + " ---")
  foreach ($line in $Lines) { Say $line }
}

function Wait-Until {
  param([scriptblock]$Condition, [int]$TimeoutMs = 8000, [int]$IntervalMs = 120)
  $sw = [System.Diagnostics.Stopwatch]::StartNew()
  while ($sw.ElapsedMilliseconds -lt $TimeoutMs) {
    try { if (& $Condition) { return $true } } catch { }
    Start-Sleep -Milliseconds $IntervalMs
  }
  try { return [bool](& $Condition) } catch { return $false }
}

function Start-Watch {
  param(
    [string]$StatePath,
    [string]$Processes = 'javaw',
    [int]$PollMs = 150,
    [string]$HelperExe = $script:helper,
    [int]$Initial = 0
  )
  $psi = New-Object System.Diagnostics.ProcessStartInfo
  $psi.FileName = $HelperExe
  $psi.Arguments = "watch --state `"$StatePath`" --processes $Processes --poll-ms $PollMs"
  $psi.UseShellExecute = $false
  $psi.CreateNoWindow = $true
  $psi.RedirectStandardInput = $true
  $psi.RedirectStandardOutput = $true
  $psi.RedirectStandardError = $true
  $p = [System.Diagnostics.Process]::Start($psi)
  $h = @{
    Process   = $p
    OutTask   = $p.StandardOutput.ReadToEndAsync()
    ErrTask   = $p.StandardError.ReadToEndAsync()
    StatePath = $StatePath
  }
  $script:activeHelpers += $h
  return $h
}

function Send-Release {
  param($H)
  try {
    $H.Process.StandardInput.WriteLine('release')
    $H.Process.StandardInput.Flush()
  } catch {
    Say ("WARN release-write " + $_.Exception.Message)
  }
}

function Complete-Helper {
  param($H, [int]$TimeoutMs = 8000)
  $exited = $H.Process.WaitForExit($TimeoutMs)
  if (-not $exited) {
    try { $H.Process.Kill() } catch { }
    try { $H.Process.WaitForExit(3000) | Out-Null } catch { }
  }
  $code = -999
  if ($exited) { $code = $H.Process.ExitCode }
  $stdout = ''
  $stderr = ''
  try { $stdout = $H.OutTask.Result } catch { }
  try { $stderr = $H.ErrTask.Result } catch { }
  return @{ Exited = $exited; ExitCode = $code; StdOut = $stdout; StdErr = $stderr }
}

function Write-HelperResult {
  param([string]$Label, $Result)
  Say ("--- helper stdout (" + $Label + ") ---")
  foreach ($line in (Get-Lines $Result.StdOut)) { Say $line }
  if ($Result.StdErr -and $Result.StdErr.Trim().Length -gt 0) {
    Say ("--- helper stderr (" + $Label + ") ---")
    foreach ($line in (Get-Lines $Result.StdErr)) { Say $line }
  }
  Say ("--- helper exit (" + $Label + "): exited=" + $Result.Exited + " code=" + $Result.ExitCode + " ---")
}

function Start-Player {
  param([string]$WavPath, [string]$PlayScript, [int]$Seconds = 5)
  $exe = Join-Path $env:WINDIR 'System32\WindowsPowerShell\v1.0\powershell.exe'
  $psi = New-Object System.Diagnostics.ProcessStartInfo
  $psi.FileName = $exe
  $psi.Arguments = "-NoProfile -ExecutionPolicy Bypass -File `"$PlayScript`" `"$WavPath`" $Seconds"
  $psi.UseShellExecute = $false
  $psi.CreateNoWindow = $true
  $p = [System.Diagnostics.Process]::Start($psi)
  $script:players += $p
  return $p
}

function Reset-PlayerAppMute {
  # Windows 10/11 persist per-app mute preferences: if a muted session ends
  # while muted (e.g. the app closes during listening), a fresh session of the
  # same exe starts muted.  Clear that for powershell.exe (used by T7/T9 as a
  # controllable target): start a short silent session, unmute it through the
  # audio API, and let it end.
  Say '--- reset persisted per-app mute for powershell.exe (short silent session + unmute) ---'
  $p = Start-Player -WavPath $wav -PlayScript $playScript -Seconds 2
  $found = Wait-Until { $l = Get-AudioList; ((Get-PowershellSessionLines $l).Count -ge 1) } 4000 80
  if ($found) {
    $l = Get-AudioList
    $line = @(Get-PowershellSessionLines $l)[0]
    if ($line -match '^RENDER pid=(\d+) ') {
      $rpid = [int]$Matches[1]
      $o = @(& $script:tool mute-session $rpid false)
      foreach ($x in $o) { Say ("  " + [string]$x) }
    } else {
      Say '  WARN could not parse powershell session pid'
    }
  } else {
    Say '  WARN reset session did not appear'
  }
  try { $p.WaitForExit(6000) | Out-Null } catch { }
  Start-Sleep -Milliseconds 250
}

# ---------------------------------------------------------------------------
# setup: tool, tone wav/player script, baseline snapshot
# ---------------------------------------------------------------------------

if (-not $SkipBuild) {
  Say "=== build helper ==="
  & powershell.exe -NoProfile -ExecutionPolicy Bypass -File (Join-Path $scriptDir 'build-listening-helper.ps1') | ForEach-Object { Say $_ }
  if ($LASTEXITCODE -ne 0) { throw "helper build failed" }
}
if (-not (Test-Path -LiteralPath $HelperPath)) { throw "helper exe not found: $HelperPath" }
$script:helper = $HelperPath

$csc = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
$script:tool = Join-Path $tempDir 'audio-test-tool.exe'
& $csc /nologo /target:exe /platform:x64 /optimize+ /warn:4 /codepage:65001 /r:System.dll /r:System.Core.dll "/out:$($script:tool)" (Join-Path $scriptDir 'AudioTestTool.cs') | Out-Null
if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $script:tool)) { throw "audio-test-tool build failed" }

# 2 s, 8 kHz mono 16-bit silent wav used to create a render session with a chosen process name
$wav = Join-Path $art 'silence.wav'
$playScript = Join-Path $art 'play-wav.ps1'
$sr = 8000; $sec = 2
$ms = New-Object System.IO.MemoryStream
$bw = New-Object System.IO.BinaryWriter($ms)
$dataLen = $sr * $sec * 2
$bw.Write([Text.Encoding]::ASCII.GetBytes('RIFF')); $bw.Write([int](36 + $dataLen))
$bw.Write([Text.Encoding]::ASCII.GetBytes('WAVE')); $bw.Write([Text.Encoding]::ASCII.GetBytes('fmt '))
$bw.Write([int]16); $bw.Write([int16]1); $bw.Write([int16]1); $bw.Write([int]$sr); $bw.Write([int]($sr * 2)); $bw.Write([int16]2); $bw.Write([int16]16)
$bw.Write([Text.Encoding]::ASCII.GetBytes('data')); $bw.Write([int]$dataLen)
$bw.Write((New-Object byte[] $dataLen))
$bw.Flush()
[IO.File]::WriteAllBytes($wav, $ms.ToArray())
Set-Content -LiteralPath $playScript -Encoding ASCII -Value @'
param([string]$Wav, [int]$Seconds = 4)
$sp = New-Object System.Media.SoundPlayer $Wav
$sp.PlayLooping()
Start-Sleep -Seconds $Seconds
$sp.Stop()
'@

Get-ChildItem -LiteralPath $art -Filter 'state-*.txt' -ErrorAction SilentlyContinue | Remove-Item -Force -ErrorAction SilentlyContinue
$baseline = Join-Path $art 'baseline.snapshot'
& $script:tool snapshot $baseline | Out-Null

$javawPid = 0
$javawProcs = @(Get-Process -Name 'javaw' -ErrorAction SilentlyContinue)
if ($javawProcs.Count -gt 0) { $javawPid = $javawProcs[0].Id }
Say ("=== setup: helper=" + $HelperPath + " javawPid=" + $javawPid + " baseline=" + $baseline + " ===")

try {
  # =========================================================================
  Say ''
  Say '===== T1: watch -> mute javaw render + capture endpoints -> release -> restore ====='
  $state = Join-Path $art 'state-t1.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $before = Get-AudioList
  Write-AudioList 'BEFORE (T1)' $before
  Check 'T1.before.javaw-unmuted' ((Get-JavawMutedText $before) -eq 'False') ((Get-JavawMutedText $before))
  Check 'T1.before.captures-unmuted' (((Get-CaptureMutes $before) -join ',') -eq 'False,False') (((Get-CaptureMutes $before) -join ','))

  $h = Start-Watch -StatePath $state -Processes 'javaw' -PollMs 150
  $ok = Wait-Until { $l = Get-AudioList; ((Get-JavawMutedText $l) -eq 'True') -and (((Get-CaptureMutes $l) -join ',') -eq 'True,True') } 6000
  $during = Get-AudioList
  Write-AudioList 'DURING (T1)' $during
  Check 'T1.during.javaw-muted' ((Get-JavawMutedText $during) -eq 'True') ((Get-JavawMutedText $during))
  Check 'T1.during.captures-muted' (((Get-CaptureMutes $during) -join ',') -eq 'True,True') (((Get-CaptureMutes $during) -join ','))

  $stateD = Get-StateText $state
  Say ("--- state file DURING (T1) exists=" + (Test-Path -LiteralPath $state) + " ---")
  if ($stateD) {
    foreach ($line in (Get-Lines $stateD)) { Say $line }
    Copy-Item -LiteralPath $state -Destination (Join-Path $art 't1-state-during.txt') -Force
  }
  Check 'T1.during.state-header' ($stateD -match '(?m)^SPELLLEARN-LISTENING-STATE v1') ''
  Check 'T1.during.state-render-count-1' ((Get-StateKindCount $stateD 'render') -eq 1) ((Get-StateKindCount $stateD 'render'))
  Check 'T1.during.state-capture-count-2' ((Get-StateKindCount $stateD 'capture') -eq 2) ((Get-StateKindCount $stateD 'capture'))

  Send-Release $h
  $r1 = Complete-Helper $h
  Write-HelperResult 'T1' $r1
  $ol = Get-Lines $r1.StdOut
  Check 'T1.exit-0' ($r1.Exited -and $r1.ExitCode -eq 0) ("exited=" + $r1.Exited + " code=" + $r1.ExitCode)
  Check 'T1.out-ready' (@($ol | Where-Object { $_ -match '^READY processes=javaw ' }).Count -eq 1) ''
  Check 'T1.out-muted-render' (@($ol | Where-Object { $_ -match '^MUTED render pid=\d+ proc=javaw instance=' }).Count -eq 1) ''
  Check 'T1.out-muted-capture' (@($ol | Where-Object { $_ -match '^MUTED capture endpoint=' }).Count -eq 2) ''
  Check 'T1.out-restored' (@($ol | Where-Object { $_ -match '^RESTORED render=1 render-gone=0 capture=2 capture-gone=0' }).Count -eq 1) ''
  Check 'T1.out-no-errors' (@($ol | Where-Object { $_ -match '^ERROR ' }).Count -eq 0) ((@($ol | Where-Object { $_ -match '^ERROR ' }) -join ' | '))
  Check 'T1.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''

  $after = Get-AudioList
  Write-AudioList 'AFTER (T1)' $after
  Check 'T1.after.javaw-unmuted' ((Get-JavawMutedText $after) -eq 'False') ((Get-JavawMutedText $after))
  Check 'T1.after.captures-unmuted' (((Get-CaptureMutes $after) -join ',') -eq 'False,False') (((Get-CaptureMutes $after) -join ','))

  # =========================================================================
  Say ''
  Say '===== T2: stdin EOF triggers restore ====='
  $state = Join-Path $art 'state-t2.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $h = Start-Watch -StatePath $state -Processes 'javaw' -PollMs 150
  $ok = Wait-Until { $l = Get-AudioList; ((Get-JavawMutedText $l) -eq 'True') -and (((Get-CaptureMutes $l) -join ',') -eq 'True,True') } 6000
  $during = Get-AudioList
  Write-AudioList 'DURING (T2, before closing stdin)' $during
  Check 'T2.during.javaw-muted' ((Get-JavawMutedText $during) -eq 'True') ((Get-JavawMutedText $during))
  try { $h.Process.StandardInput.Close() } catch { }
  $r2 = Complete-Helper $h
  Write-HelperResult 'T2' $r2
  $ol = Get-Lines $r2.StdOut
  Check 'T2.exit-0' ($r2.Exited -and $r2.ExitCode -eq 0) ("exited=" + $r2.Exited + " code=" + $r2.ExitCode)
  Check 'T2.out-restored' (@($ol | Where-Object { $_ -match '^RESTORED render=1 render-gone=0 capture=2 capture-gone=0' }).Count -eq 1) ''
  Check 'T2.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER (T2)' $after
  Check 'T2.after.javaw-unmuted' ((Get-JavawMutedText $after) -eq 'False') ((Get-JavawMutedText $after))
  Check 'T2.after.captures-unmuted' (((Get-CaptureMutes $after) -join ',') -eq 'False,False') (((Get-CaptureMutes $after) -join ','))

  # =========================================================================
  Say ''
  Say '===== T3: killed helper leaves state + muted audio; recover restores ====='
  $state = Join-Path $art 'state-t3.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $h = Start-Watch -StatePath $state -Processes 'javaw' -PollMs 150
  $ok = Wait-Until { $l = Get-AudioList; ((Get-JavawMutedText $l) -eq 'True') -and (((Get-CaptureMutes $l) -join ',') -eq 'True,True') } 6000
  $during = Get-AudioList
  Write-AudioList 'DURING (T3, before Kill)' $during
  Check 'T3.before-kill.javaw-muted' ((Get-JavawMutedText $during) -eq 'True') ''
  Check 'T3.before-kill.state-exists' (Test-Path -LiteralPath $state) ''
  try { $h.Process.Kill() } catch { }
  try { $h.Process.WaitForExit(3000) | Out-Null } catch { }
  Start-Sleep -Milliseconds 300
  $killOut = ''
  try { $killOut = $h.OutTask.Result } catch { }
  Say '--- helper stdout (T3, killed) ---'
  foreach ($line in (Get-Lines $killOut)) { Say $line }
  Say ("--- killed: exited=" + $h.Process.HasExited + " stateExists=" + (Test-Path -LiteralPath $state) + " ---")
  $afterKill = Get-AudioList
  Write-AudioList 'AFTER KILL (T3)' $afterKill
  Check 'T3.kill.state-persists' (Test-Path -LiteralPath $state) ''
  Check 'T3.kill.javaw-still-muted' ((Get-JavawMutedText $afterKill) -eq 'True') ((Get-JavawMutedText $afterKill))
  Check 'T3.kill.captures-still-muted' (((Get-CaptureMutes $afterKill) -join ',') -eq 'True,True') (((Get-CaptureMutes $afterKill) -join ','))

  $rec = @(& $HelperPath recover --state $state 2>&1)
  $recCode = $LASTEXITCODE
  Say '--- recover stdout (T3) ---'
  foreach ($line in $rec) { Say ([string]$line) }
  Say ("--- recover exit code: " + $recCode + " stateExists=" + (Test-Path -LiteralPath $state) + " ---")
  Check 'T3.recover.exit-0' ($recCode -eq 0) ("code=" + $recCode)
  Check 'T3.recover.restored-line' (@($rec | Where-Object { [string]$_ -match '^RESTORED render=1 render-gone=0 capture=2 capture-gone=0' }).Count -eq 1) ''
  Check 'T3.recover.state-deleted' (-not (Test-Path -LiteralPath $state)) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER RECOVER (T3)' $after
  Check 'T3.recover.javaw-unmuted' ((Get-JavawMutedText $after) -eq 'False') ((Get-JavawMutedText $after))
  Check 'T3.recover.captures-unmuted' (((Get-CaptureMutes $after) -join ',') -eq 'False,False') (((Get-CaptureMutes $after) -join ','))

  $rec2 = @(& $HelperPath recover --state $state 2>&1)
  $recCode2 = $LASTEXITCODE
  Say '--- recover (already absent) stdout ---'
  foreach ($line in $rec2) { Say ([string]$line) }
  Check 'T3.recover-again.exit-0' ($recCode2 -eq 0) ("code=" + $recCode2)
  Check 'T3.recover-again.nothing-to-do' (@($rec2 | Where-Object { [string]$_ -match '^INFO recover nothing-to-do' }).Count -eq 1) ''

  $badState = Join-Path $art 'state-t3-invalid.txt'
  Set-Content -LiteralPath $badState -Value 'not a state file' -Encoding ASCII
  $rec3 = @(& $HelperPath recover --state $badState 2>&1)
  $recCode3 = $LASTEXITCODE
  Say '--- recover (invalid state) stdout ---'
  foreach ($line in $rec3) { Say ([string]$line) }
  Say ("--- invalid recover exit code: " + $recCode3 + " stateExists=" + (Test-Path -LiteralPath $badState) + " ---")
  Check 'T3.recover-invalid.exit-1' ($recCode3 -eq 1) ("code=" + $recCode3)
  Check 'T3.recover-invalid.error-line' (@($rec3 | Where-Object { [string]$_ -match '^ERROR state-invalid ' }).Count -eq 1) ''
  Check 'T3.recover-invalid.file-kept' (Test-Path -LiteralPath $badState) ''
  Remove-Item -LiteralPath $badState -Force -ErrorAction SilentlyContinue

  Say ''
  Say '===== T3d: recover with already-unmuted capture endpoint (SetMute S_FALSE counts as success) ====='
  $st = Join-Path $art 'state-t3d.txt'
  $cap0Line = @(Get-CaptureLines (Get-AudioList))[0]
  $cap0Endpoint = ''
  if ($cap0Line -match 'endpoint=(\S+)') { $cap0Endpoint = $Matches[1] }
  $cap0B64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($cap0Endpoint))
  [IO.File]::WriteAllText($st, ("SPELLLEARN-LISTENING-STATE v1`ncapture " + $cap0B64 + "`n"), [Text.Encoding]::ASCII)
  Say ("synthetic state (capture endpoint currently unmuted): " + [IO.File]::ReadAllText($st).Trim())
  $rec4 = @(& $HelperPath recover --state $st 2>&1)
  $recCode4 = $LASTEXITCODE
  Say '--- recover (already-unmuted capture) stdout ---'
  foreach ($line in $rec4) { Say ([string]$line) }
  Say ("--- recover exit code: " + $recCode4 + " stateExists=" + (Test-Path -LiteralPath $st) + " ---")
  Check 'T3d.recover-sfalse.exit-0' ($recCode4 -eq 0) ("code=" + $recCode4)
  Check 'T3d.recover-sfalse.restored' (@($rec4 | Where-Object { [string]$_ -match '^RESTORED render=0 render-gone=0 capture=1 capture-gone=0' }).Count -eq 1) ''
  Check 'T3d.recover-sfalse.no-errors' (@($rec4 | Where-Object { [string]$_ -match '^ERROR ' }).Count -eq 0) ''
  Check 'T3d.recover-sfalse.state-deleted' (-not (Test-Path -LiteralPath $st)) ''
  $after3d = Get-AudioList
  Check 'T3d.after.all-unmuted' (((Get-JavawMutedText $after3d) -eq 'False') -and (((Get-CaptureMutes $after3d) -join ',') -eq 'False,False')) ''

  # =========================================================================
  Say ''
  Say '===== T4: stale state from a killed run is restored by the next watch start ====='
  $state = Join-Path $art 'state-t4.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $h = Start-Watch -StatePath $state -Processes 'javaw' -PollMs 150
  $ok = Wait-Until { $l = Get-AudioList; ((Get-JavawMutedText $l) -eq 'True') -and (((Get-CaptureMutes $l) -join ',') -eq 'True,True') } 6000
  $during = Get-AudioList
  Write-AudioList 'DURING first watch (T4)' $during
  Check 'T4.first-watch.suppressed' (((Get-JavawMutedText $during) -eq 'True') -and (((Get-CaptureMutes $during) -join ',') -eq 'True,True')) ''
  try { $h.Process.Kill() } catch { }
  try { $h.Process.WaitForExit(3000) | Out-Null } catch { }
  Start-Sleep -Milliseconds 300
  Say ("--- after kill (T4): stateExists=" + (Test-Path -LiteralPath $state) + " javawMuted=" + (Get-JavawMutedText (Get-AudioList)) + " ---")
  Check 'T4.kill.state-persists' (Test-Path -LiteralPath $state) ''

  $h2 = Start-Watch -StatePath $state -Processes 'javaw' -PollMs 150
  Start-Sleep -Milliseconds 1200
  $during2 = Get-AudioList
  Write-AudioList 'DURING second watch (T4, after stale restore + re-suppress)' $during2
  Check 'T4.second-watch.suppressed' (((Get-JavawMutedText $during2) -eq 'True') -and (((Get-CaptureMutes $during2) -join ',') -eq 'True,True')) ''
  Send-Release $h2
  $r4 = Complete-Helper $h2
  Write-HelperResult 'T4 second watch' $r4
  $ol = Get-Lines $r4.StdOut
  Check 'T4.exit-0' ($r4.Exited -and $r4.ExitCode -eq 0) ("exited=" + $r4.Exited + " code=" + $r4.ExitCode)
  Check 'T4.out-stale-found' (@($ol | Where-Object { $_ -match '^INFO stale-state found render=1 capture=2 ' }).Count -eq 1) ''
  Check 'T4.out-stale-restored' (@($ol | Where-Object { $_ -match '^INFO stale-restored render=1 render-gone=0 capture=2 capture-gone=0 unresolved=0' }).Count -eq 1) ''
  Check 'T4.out-remuted-render' (@($ol | Where-Object { $_ -match '^MUTED render pid=\d+ proc=javaw instance=' }).Count -eq 1) ''
  Check 'T4.out-remuted-capture' (@($ol | Where-Object { $_ -match '^MUTED capture endpoint=' }).Count -eq 2) ''
  Check 'T4.out-restored' (@($ol | Where-Object { $_ -match '^RESTORED render=1 render-gone=0 capture=2 capture-gone=0' }).Count -eq 1) ''
  Check 'T4.out-no-errors' (@($ol | Where-Object { $_ -match '^ERROR ' }).Count -eq 0) ((@($ol | Where-Object { $_ -match '^ERROR ' }) -join ' | '))
  Check 'T4.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER (T4)' $after
  Check 'T4.after.javaw-unmuted' ((Get-JavawMutedText $after) -eq 'False') ((Get-JavawMutedText $after))
  Check 'T4.after.captures-unmuted' (((Get-CaptureMutes $after) -join ',') -eq 'False,False') (((Get-CaptureMutes $after) -join ','))

  # =========================================================================
  Say ''
  Say '===== T5a: pre-muted states are not touched/recorded (mixed true/true + false/false) ====='
  $state = Join-Path $art 'state-t5a.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  & $script:tool mute-session $javawPid true | ForEach-Object { Say ([string]$_) }
  & $script:tool mute-capture 0 true | ForEach-Object { Say ([string]$_) }
  $pre = Get-AudioList
  Write-AudioList 'PRE-MUTED (T5a: javaw=True, capture0=True, capture1=False)' $pre
  Check 'T5a.pre.javaw-muted' ((Get-JavawMutedText $pre) -eq 'True') ((Get-JavawMutedText $pre))
  Check 'T5a.pre.captures-True-False' (((Get-CaptureMutes $pre) -join ',') -eq 'True,False') (((Get-CaptureMutes $pre) -join ','))
  $capsPre = Get-CaptureLines $pre
  $cap1Endpoint = ''
  if ($capsPre.Count -ge 2 -and $capsPre[1] -match 'endpoint=(\S+)') { $cap1Endpoint = $Matches[1] }
  $cap1B64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($cap1Endpoint))

  $h = Start-Watch -StatePath $state -Processes 'javaw' -PollMs 150
  $ok = Wait-Until { $l = Get-AudioList; ((Get-JavawMutedText $l) -eq 'True') -and (((Get-CaptureMutes $l) -join ',') -eq 'True,True') } 6000
  Start-Sleep -Milliseconds 300
  $during = Get-AudioList
  Write-AudioList 'DURING (T5a)' $during
  Check 'T5a.during.javaw-muted' ((Get-JavawMutedText $during) -eq 'True') ''
  Check 'T5a.during.captures-muted' (((Get-CaptureMutes $during) -join ',') -eq 'True,True') (((Get-CaptureMutes $during) -join ','))
  $stateD = Get-StateText $state
  Say '--- state file DURING (T5a) ---'
  if ($stateD) { foreach ($line in (Get-Lines $stateD)) { Say $line } }
  Check 'T5a.during.state-present' ($null -ne $stateD) ''
  Check 'T5a.during.state-no-render-record' ((Get-StateKindCount $stateD 'render') -eq 0) ((Get-StateKindCount $stateD 'render'))
  Check 'T5a.during.state-one-capture-record' ((Get-StateKindCount $stateD 'capture') -eq 1) ((Get-StateKindCount $stateD 'capture'))
  Check 'T5a.during.state-records-only-capture1' (($stateD -match ('(?m)^capture ' + [regex]::Escape($cap1B64) + '\r?$'))) ''
  Send-Release $h
  $r5 = Complete-Helper $h
  Write-HelperResult 'T5a' $r5
  $ol = Get-Lines $r5.StdOut
  Check 'T5a.exit-0' ($r5.Exited -and $r5.ExitCode -eq 0) ("exited=" + $r5.Exited + " code=" + $r5.ExitCode)
  Check 'T5a.out-info-render-already-muted' (@($ol | Where-Object { $_ -match '^INFO render-already-muted ' }).Count -eq 1) ''
  Check 'T5a.out-info-capture-already-muted' (@($ol | Where-Object { $_ -match '^INFO capture-already-muted ' }).Count -eq 1) ''
  Check 'T5a.out-no-muted-render' (@($ol | Where-Object { $_ -match '^MUTED render ' }).Count -eq 0) ''
  Check 'T5a.out-one-muted-capture' (@($ol | Where-Object { $_ -match '^MUTED capture endpoint=' }).Count -eq 1) ''
  Check 'T5a.out-muted-capture-is-capture1' (@($ol | Where-Object { $_ -match ('^MUTED capture endpoint=' + [regex]::Escape($cap1Endpoint) + '\s*$') }).Count -eq 1) ''
  Check 'T5a.out-restored' (@($ol | Where-Object { $_ -match '^RESTORED render=0 render-gone=0 capture=1 capture-gone=0' }).Count -eq 1) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER (T5a: expected javaw=True, captures=True,False)' $after
  Check 'T5a.after.javaw-stays-muted' ((Get-JavawMutedText $after) -eq 'True') ((Get-JavawMutedText $after))
  Check 'T5a.after.captures-True-False' (((Get-CaptureMutes $after) -join ',') -eq 'True,False') (((Get-CaptureMutes $after) -join ','))
  Check 'T5a.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''

  & $script:tool mute-session $javawPid false | ForEach-Object { Say ([string]$_) }
  & $script:tool mute-capture all false | ForEach-Object { Say ([string]$_) }
  $cleaned = Get-AudioList
  Check 'T5a.cleanup-all-unmuted' (((Get-JavawMutedText $cleaned) -eq 'False') -and (((Get-CaptureMutes $cleaned) -join ',') -eq 'False,False')) ''

  # =========================================================================
  Say ''
  Say '===== T5b: everything pre-muted -> nothing recorded, everything stays muted ====='
  $state = Join-Path $art 'state-t5b.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  & $script:tool mute-session $javawPid true | Out-Null
  & $script:tool mute-capture all true | Out-Null
  $pre = Get-AudioList
  Write-AudioList 'PRE-MUTED (T5b: everything True)' $pre
  Check 'T5b.pre.all-muted' (((Get-JavawMutedText $pre) -eq 'True') -and (((Get-CaptureMutes $pre) -join ',') -eq 'True,True')) ''
  $h = Start-Watch -StatePath $state -Processes 'javaw' -PollMs 150
  Start-Sleep -Milliseconds 1200
  $during = Get-AudioList
  Write-AudioList 'DURING (T5b)' $during
  Check 'T5b.during.all-still-muted' (((Get-JavawMutedText $during) -eq 'True') -and (((Get-CaptureMutes $during) -join ',') -eq 'True,True')) ''
  $stateD = Get-StateText $state
  Say '--- state file DURING (T5b) ---'
  if ($stateD) { foreach ($line in (Get-Lines $stateD)) { Say $line } }
  Check 'T5b.during.state-no-records' (((Get-StateKindCount $stateD 'render') -eq 0) -and ((Get-StateKindCount $stateD 'capture') -eq 0)) ''
  Send-Release $h
  $r5b = Complete-Helper $h
  Write-HelperResult 'T5b' $r5b
  $ol = Get-Lines $r5b.StdOut
  Check 'T5b.exit-0' ($r5b.Exited -and $r5b.ExitCode -eq 0) ("exited=" + $r5b.Exited + " code=" + $r5b.ExitCode)
  Check 'T5b.out-info-render-already-muted' (@($ol | Where-Object { $_ -match '^INFO render-already-muted ' }).Count -eq 1) ''
  Check 'T5b.out-info-capture-already-muted' (@($ol | Where-Object { $_ -match '^INFO capture-already-muted ' }).Count -eq 2) ''
  Check 'T5b.out-no-muted' (@($ol | Where-Object { $_ -match '^MUTED ' }).Count -eq 0) ''
  Check 'T5b.out-restored-zero' (@($ol | Where-Object { $_ -match '^RESTORED render=0 render-gone=0 capture=0 capture-gone=0' }).Count -eq 1) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER (T5b: expected everything still True)' $after
  Check 'T5b.after.all-stay-muted' (((Get-JavawMutedText $after) -eq 'True') -and (((Get-CaptureMutes $after) -join ',') -eq 'True,True')) ''
  Check 'T5b.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''
  & $script:tool mute-session $javawPid false | Out-Null
  & $script:tool mute-capture all false | Out-Null
  $cleaned = Get-AudioList
  Check 'T5b.cleanup-all-unmuted' (((Get-JavawMutedText $cleaned) -eq 'False') -and (((Get-CaptureMutes $cleaned) -join ',') -eq 'False,False')) ''

  # =========================================================================
  Say ''
  Say '===== T6: no target-process session -> microphone is not touched ====='
  $state = Join-Path $art 'state-t6.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $h = Start-Watch -StatePath $state -Processes 'NoSuchProcessXYZ123' -PollMs 150
  Start-Sleep -Milliseconds 1200
  $during = Get-AudioList
  Write-AudioList 'DURING (T6)' $during
  Check 'T6.during.javaw-untouched' ((Get-JavawMutedText $during) -eq 'False') ((Get-JavawMutedText $during))
  Check 'T6.during.captures-untouched' (((Get-CaptureMutes $during) -join ',') -eq 'False,False') (((Get-CaptureMutes $during) -join ','))
  $stateD = Get-StateText $state
  Say '--- state file DURING (T6) ---'
  if ($stateD) { foreach ($line in (Get-Lines $stateD)) { Say $line } }
  Check 'T6.during.state-exists-empty' (($null -ne $stateD) -and ((Get-StateKindCount $stateD 'render') -eq 0) -and ((Get-StateKindCount $stateD 'capture') -eq 0)) ''
  Send-Release $h
  $r6 = Complete-Helper $h
  Write-HelperResult 'T6' $r6
  $ol = Get-Lines $r6.StdOut
  Check 'T6.exit-0' ($r6.Exited -and $r6.ExitCode -eq 0) ("exited=" + $r6.Exited + " code=" + $r6.ExitCode)
  Check 'T6.out-no-muted' (@($ol | Where-Object { $_ -match '^MUTED ' }).Count -eq 0) ''
  Check 'T6.out-restored-zero' (@($ol | Where-Object { $_ -match '^RESTORED render=0 render-gone=0 capture=0 capture-gone=0' }).Count -eq 1) ''
  Check 'T6.out-no-errors' (@($ol | Where-Object { $_ -match '^ERROR ' }).Count -eq 0) ''
  Check 'T6.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER (T6)' $after
  Check 'T6.after.all-untouched' (((Get-JavawMutedText $after) -eq 'False') -and (((Get-CaptureMutes $after) -join ',') -eq 'False,False')) ''

  # =========================================================================
  Say ''
  Say '===== T7: target render session appearing/disappearing during watch ====='
  Reset-PlayerAppMute
  $state = Join-Path $art 'state-t7.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $h = Start-Watch -StatePath $state -Processes 'powershell' -PollMs 150
  Start-Sleep -Milliseconds 1200
  $before = Get-AudioList
  Write-AudioList 'BEFORE playback (T7: target=powershell; javaw is NOT a target)' $before
  Check 'T7.no-target.captures-untouched' (((Get-CaptureMutes $before) -join ',') -eq 'False,False') (((Get-CaptureMutes $before) -join ','))
  Check 'T7.no-target.javaw-untouched' ((Get-JavawMutedText $before) -eq 'False') ''
  Check 'T7.no-target.powershell-session-absent' ((Get-PowershellSessionLines $before).Count -eq 0) ''
  $stateD = Get-StateText $state
  Say '--- state file BEFORE playback (T7) ---'
  if ($stateD) { foreach ($line in (Get-Lines $stateD)) { Say $line } }
  Check 'T7.no-target.state-empty' (($null -ne $stateD) -and ((Get-StateKindCount $stateD 'render') -eq 0) -and ((Get-StateKindCount $stateD 'capture') -eq 0)) ''

  $player = Start-Player -WavPath $wav -PlayScript $playScript -Seconds 5
  Say ("--- player started: pid=" + $player.Id + " name=" + $player.ProcessName + " ---")
  $ok = Wait-Until {
    $l = Get-AudioList
    ((Get-PowershellSessionLines $l | Where-Object { $_ -match ' muted=True ' }).Count -ge 1) -and (((Get-CaptureMutes $l) -join ',') -eq 'True,True')
  } 9000
  $during = Get-AudioList
  Write-AudioList 'DURING playback (T7: powershell render session should be muted, captures muted, javaw untouched)' $during
  $psLines = @(Get-PowershellSessionLines $during)
  $psMuted = @($psLines | Where-Object { $_ -match ' muted=True ' })
  Check 'T7.during.player-session-present' ($psLines.Count -ge 1) ''
  Check 'T7.during.player-session-muted' ($psMuted.Count -ge 1) (($psLines -join ' | '))
  Check 'T7.during.captures-muted' (((Get-CaptureMutes $during) -join ',') -eq 'True,True') (((Get-CaptureMutes $during) -join ','))
  Check 'T7.during.javaw-untouched' ((Get-JavawMutedText $during) -eq 'False') ((Get-JavawMutedText $during))
  $stateD = Get-StateText $state
  Say '--- state file DURING playback (T7) ---'
  if ($stateD) { foreach ($line in (Get-Lines $stateD)) { Say $line }; Copy-Item -LiteralPath $state -Destination (Join-Path $art 't7-state-during.txt') -Force }
  Check 'T7.during.state-render-count-1' ((Get-StateKindCount $stateD 'render') -eq 1) ((Get-StateKindCount $stateD 'render'))
  Check 'T7.during.state-capture-count-2' ((Get-StateKindCount $stateD 'capture') -eq 2) ((Get-StateKindCount $stateD 'capture'))

  $pruned = Wait-Until {
    $st = Get-StateText $state
    $l = Get-AudioList
    ($null -ne $st) -and ((Get-StateKindCount $st 'render') -eq 0) -and ((Get-StateKindCount $st 'capture') -eq 2) -and ((Get-PowershellSessionLines $l).Count -eq 0)
  } 12000
  $afterGone = Get-AudioList
  Write-AudioList 'AFTER player session ended (T7: session pruned from state, captures still muted)' $afterGone
  $stateD = Get-StateText $state
  Say '--- state file AFTER player session ended (T7) ---'
  if ($stateD) { foreach ($line in (Get-Lines $stateD)) { Say $line } }
  Check 'T7.gone.player-session-disappeared' ((Get-PowershellSessionLines $afterGone).Count -eq 0) ''
  Check 'T7.gone.state-render-record-pruned' ((Get-StateKindCount $stateD 'render') -eq 0) ((Get-StateKindCount $stateD 'render'))
  Check 'T7.gone.state-capture-records-kept' ((Get-StateKindCount $stateD 'capture') -eq 2) ((Get-StateKindCount $stateD 'capture'))
  Check 'T7.gone.captures-still-muted' (((Get-CaptureMutes $afterGone) -join ',') -eq 'True,True') (((Get-CaptureMutes $afterGone) -join ','))
  Check 'T7.gone.javaw-untouched' ((Get-JavawMutedText $afterGone) -eq 'False') ''

  Send-Release $h
  $r7 = Complete-Helper $h
  Write-HelperResult 'T7' $r7
  $ol = Get-Lines $r7.StdOut
  Check 'T7.exit-0' ($r7.Exited -and $r7.ExitCode -eq 0) ("exited=" + $r7.Exited + " code=" + $r7.ExitCode)
  Check 'T7.out-muted-render-powershell' (@($ol | Where-Object { $_ -match '^MUTED render pid=\d+ proc=powershell instance=' }).Count -eq 1) ''
  Check 'T7.out-render-session-gone' (@($ol | Where-Object { $_ -match '^INFO render-session-gone ' }).Count -eq 1) ''
  Check 'T7.out-muted-capture-2' (@($ol | Where-Object { $_ -match '^MUTED capture endpoint=' }).Count -eq 2) ''
  Check 'T7.out-restored' (@($ol | Where-Object { $_ -match '^RESTORED render=0 render-gone=0 capture=2 capture-gone=0' }).Count -eq 1) ''
  Check 'T7.out-no-errors' (@($ol | Where-Object { $_ -match '^ERROR ' }).Count -eq 0) ((@($ol | Where-Object { $_ -match '^ERROR ' }) -join ' | '))
  Check 'T7.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER (T7)' $after
  Check 'T7.after.javaw-unmuted' ((Get-JavawMutedText $after) -eq 'False') ''
  Check 'T7.after.captures-unmuted' (((Get-CaptureMutes $after) -join ',') -eq 'False,False') (((Get-CaptureMutes $after) -join ','))

  # =========================================================================
  Say ''
  Say '===== T8: closed stdout pipe must not prevent restore ====='
  $state = Join-Path $art 'state-t8.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $t8 = @(& $script:tool closed-stdout-test $HelperPath $state 400)
  foreach ($line in $t8) { Say ([string]$line) }
  $t8line = [string]($t8 -join ' ')
  Check 'T8.suppressed' ($t8line -match 'suppressed=True') $t8line
  Check 'T8.exited-0' ($t8line -match 'exited=True exitCode=0') $t8line
  Check 'T8.state-deleted' ($t8line -match 'stateExists=False') $t8line
  Check 'T8.restored' ($t8line -match 'restored=True') $t8line
  Check 'T8.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''
  $after = Get-AudioList
  Write-AudioList 'AFTER (T8)' $after
  Check 'T8.after.javaw-unmuted' ((Get-JavawMutedText $after) -eq 'False') ((Get-JavawMutedText $after))
  Check 'T8.after.captures-unmuted' (((Get-CaptureMutes $after) -join ',') -eq 'False,False') (((Get-CaptureMutes $after) -join ','))

  # =========================================================================
  Say ''
  Say '===== T9: muted app session ends (Windows persists per-app mute); new session during same watch is adopted and restored ====='
  Reset-PlayerAppMute
  $state = Join-Path $art 'state-t9.txt'
  Remove-Item -LiteralPath $state -Force -ErrorAction SilentlyContinue
  $h = Start-Watch -StatePath $state -Processes 'powershell' -PollMs 150
  Start-Sleep -Milliseconds 900
  $p1 = Start-Player -WavPath $wav -PlayScript $playScript -Seconds 3
  Say ("--- T9 player1 pid=" + $p1.Id + " (killed while its session is muted by the helper) ---")
  $m1 = Wait-Until {
    $l = Get-AudioList
    $st = Get-StateText $state
    ((Get-PowershellSessionLines $l | Where-Object { $_ -match ' muted=True ' }).Count -ge 1) -and ($null -ne $st) -and ((Get-StateKindCount $st 'render') -eq 1)
  } 6000
  $during1 = Get-AudioList
  Write-AudioList 'DURING player1 (T9)' $during1
  Check 'T9.player1.suppressed-and-tracked' ($m1 -and ((Get-PowershellSessionLines $during1 | Where-Object { $_ -match ' muted=True ' }).Count -ge 1)) ''
  Check 'T9.player1.state-render-1' ((Get-StateKindCount (Get-StateText $state) 'render') -eq 1) ''

  try { $p1.Kill() } catch { }
  try { $p1.WaitForExit(3000) | Out-Null } catch { }
  $pruned = Wait-Until {
    $l = Get-AudioList
    $st = Get-StateText $state
    ((Get-PowershellSessionLines $l).Count -eq 0) -and ($null -ne $st) -and ((Get-StateKindCount $st 'render') -eq 0)
  } 6000
  $afterGone = Get-AudioList
  Write-AudioList 'AFTER player1 killed (T9: session pruned, captures still muted)' $afterGone
  Check 'T9.player1.pruned-from-state' ($pruned -and ((Get-StateKindCount (Get-StateText $state) 'render') -eq 0)) ''
  Check 'T9.player1.captures-still-muted' (((Get-CaptureMutes $afterGone) -join ',') -eq 'True,True') (((Get-CaptureMutes $afterGone) -join ','))

  $p2 = Start-Player -WavPath $wav -PlayScript $playScript -Seconds 8
  Say ("--- T9 player2 pid=" + $p2.Id + " (fresh session of same exe; Windows persisted per-app mute -> starts muted) ---")
  $adopted = Wait-Until {
    $l = Get-AudioList
    $st = Get-StateText $state
    ((Get-PowershellSessionLines $l | Where-Object { $_ -match ' muted=True ' }).Count -ge 1) -and ($null -ne $st) -and ((Get-StateKindCount $st 'render') -eq 1)
  } 6000
  $during2 = Get-AudioList
  Write-AudioList 'DURING player2 (T9: adopted and tracked while muted)' $during2
  $st2 = Get-StateText $state
  Say '--- state file DURING player2 (T9) ---'
  if ($st2) { foreach ($line in (Get-Lines $st2)) { Say $line } }
  Check 'T9.player2.suppressed-and-tracked' ($adopted -and ((Get-StateKindCount $st2 'render') -eq 1) -and ((Get-StateKindCount $st2 'capture') -eq 2)) ''
  Check 'T9.player2.javaw-untouched' ((Get-JavawMutedText $during2) -eq 'False') ''

  Send-Release $h
  $r9 = Complete-Helper $h
  Write-HelperResult 'T9' $r9
  $ol = Get-Lines $r9.StdOut
  Check 'T9.exit-0' ($r9.Exited -and $r9.ExitCode -eq 0) ("exited=" + $r9.Exited + " code=" + $r9.ExitCode)
  Check 'T9.out-muted-player1' (@($ol | Where-Object { $_ -match '^MUTED render pid=\d+ proc=powershell instance=' }).Count -eq 1) ''
  Check 'T9.out-session-gone' (@($ol | Where-Object { $_ -match '^INFO render-session-gone ' }).Count -eq 1) ''
  Check 'T9.out-persisted-mute-adopted' (@($ol | Where-Object { $_ -match '^INFO render-persisted-mute-adopted ' }).Count -eq 1) ''
  Check 'T9.out-restored-render-1' (@($ol | Where-Object { $_ -match '^RESTORED render=1 render-gone=0 capture=2 capture-gone=0' }).Count -eq 1) ''
  Check 'T9.out-no-errors' (@($ol | Where-Object { $_ -match '^ERROR ' }).Count -eq 0) ((@($ol | Where-Object { $_ -match '^ERROR ' }) -join ' | '))
  Check 'T9.after.state-deleted' (-not (Test-Path -LiteralPath $state)) ''

  $after9 = Get-AudioList
  Write-AudioList 'AFTER RELEASE (T9; player2 still playing and must be unmuted now)' $after9
  $psAfter = @(Get-PowershellSessionLines $after9)
  Check 'T9.after.player2-present' ($psAfter.Count -ge 1) ''
  Check 'T9.after.player2-unmuted' (($psAfter.Count -ge 1) -and (@($psAfter | Where-Object { $_ -match ' muted=False ' }).Count -eq $psAfter.Count)) ($psAfter -join ' | ')
  Check 'T9.after.captures-unmuted' (((Get-CaptureMutes $after9) -join ',') -eq 'False,False') (((Get-CaptureMutes $after9) -join ','))
  Check 'T9.after.javaw-unmuted' ((Get-JavawMutedText $after9) -eq 'False') ''
  try { if (-not $p2.HasExited) { $p2.Kill(); $p2.WaitForExit(3000) | Out-Null } } catch { }
}
finally {
  Say ''
  Say '===== cleanup ====='
  foreach ($h in $script:activeHelpers) {
    try { if (-not $h.Process.HasExited) { $h.Process.Kill(); $h.Process.WaitForExit(3000) | Out-Null } } catch { }
  }
  foreach ($p in $script:players) {
    try { if (-not $p.HasExited) { $p.Kill(); $p.WaitForExit(3000) | Out-Null } } catch { }
  }
  Start-Sleep -Milliseconds 300
  $restore = @(& $script:tool restore-snapshot $baseline 2>&1)
  foreach ($line in $restore) { Say ([string]$line) }
  Reset-PlayerAppMute
  $finalList = Get-AudioList
  Write-AudioList 'FINAL (baseline restored)' $finalList
  Say ("--- baseline snapshot file ---")
  if (Test-Path -LiteralPath $baseline) { foreach ($line in (Get-Lines (Get-Content -LiteralPath $baseline -Raw))) { Say $line } }
  Check 'CLEANUP.baseline-restored' (((Get-JavawMutedText $finalList) -eq 'False') -and (((Get-CaptureMutes $finalList) -join ',') -eq 'False,False')) ''
}

Say ''
Say ('===== SUMMARY: pass=' + $script:pass + ' fail=' + $script:fail + ' log=' + $logFile + ' =====')
if ($script:fail -gt 0) { exit 1 }
exit 0
