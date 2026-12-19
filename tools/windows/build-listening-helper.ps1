#requires -Version 5.1
<#
.SYNOPSIS
  Builds spelllearn-listening-helper.exe with the .NET Framework 4.x csc.exe.

.DESCRIPTION
  Compiles ListeningHelper.cs (C# 5, no external dependencies) into the mod's
  resource tree:

    src\main\resources\assets\spelllearn\platform\windows\spelllearn-listening-helper.exe

  Uses C:\Windows\Microsoft.NET\Framework64\v4.0.30319\csc.exe with
  /platform:x64.  No NuGet, no MSBuild, no extra references beyond System.dll
  and System.Core.dll.

.PARAMETER OutputPath
  Optional alternative output path (defaults to the resource location above).

.EXAMPLE
  powershell -NoProfile -ExecutionPolicy Bypass -File tools\windows\build-listening-helper.ps1
#>
[CmdletBinding()]
param(
  [string]$OutputPath
)

$ErrorActionPreference = 'Stop'
$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$source = Join-Path $scriptDir 'ListeningHelper.cs'
$repoRoot = [System.IO.Path]::GetFullPath((Join-Path $scriptDir '..\..'))

if ([string]::IsNullOrWhiteSpace($OutputPath)) {
  $OutputPath = Join-Path $repoRoot 'src\main\resources\assets\spelllearn\platform\windows\spelllearn-listening-helper.exe'
}
$OutputPath = [System.IO.Path]::GetFullPath($OutputPath)

$csc = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
if (-not (Test-Path -LiteralPath $csc)) { throw "csc.exe not found: $csc" }
if (-not (Test-Path -LiteralPath $source)) { throw "source not found: $source" }

$outDir = Split-Path -Parent $OutputPath
if (-not (Test-Path -LiteralPath $outDir)) {
  New-Item -ItemType Directory -Force -Path $outDir | Out-Null
}

$cscArgs = @(
  '/nologo',
  '/target:exe',
  '/platform:x64',
  '/optimize+',
  '/warn:4',
  '/codepage:65001',
  '/r:System.dll',
  '/r:System.Core.dll',
  "/out:$OutputPath",
  $source
)

Write-Host ("csc:  " + $csc)
Write-Host ("src:  " + $source)
& $csc @cscArgs
if ($LASTEXITCODE -ne 0) { throw "csc.exe failed with exit code $LASTEXITCODE" }
if (-not (Test-Path -LiteralPath $OutputPath)) { throw "build produced no output: $OutputPath" }

$item = Get-Item -LiteralPath $OutputPath
$hash = (Get-FileHash -LiteralPath $OutputPath -Algorithm SHA256).Hash
Write-Host ("out:  " + $OutputPath)
Write-Host ("size: " + $item.Length + " bytes")
Write-Host ("sha256: " + $hash)
