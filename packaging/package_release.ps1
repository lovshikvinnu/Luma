# Package the PyInstaller onedir build into a clean Windows release ZIP + SHA-256 checksum.
param(
    [string]$Version = "v1.0.0"
)

$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$DistDir = Join-Path $ProjectRoot "dist"
$BuildAppDir = Join-Path $DistDir "Luma"
$ExePath = Join-Path $BuildAppDir "Luma.exe"

if (-not (Test-Path $ExePath)) {
    throw "Built executable not found at $ExePath. Run packaging\build.ps1 first."
}

$ArchiveName = "Luma-$Version-win64.zip"
$ZipPath = Join-Path $DistDir $ArchiveName
$HashPath = "$ZipPath.sha256"
$StageRoot = Join-Path $DistDir "_release_stage"
$StageAppDir = Join-Path $StageRoot "Luma"

if (Test-Path $StageRoot) { Remove-Item -Recurse -Force $StageRoot }
if (Test-Path $ZipPath) { Remove-Item -Force $ZipPath }
if (Test-Path $HashPath) { Remove-Item -Force $HashPath }

New-Item -ItemType Directory -Force -Path $StageAppDir | Out-Null

# Copy clean PyInstaller distribution excluding any accidental caches/logs/configs
Copy-Item -Path (Join-Path $BuildAppDir "*") -Destination $StageAppDir -Recurse -Force

# Remove any stray Python caches if present
Get-ChildItem -Path $StageAppDir -Recurse -Force -Include "__pycache__",".pytest_cache","*.pyc","*.log" |
    Remove-Item -Recurse -Force -ErrorAction SilentlyContinue

# Include documentation, license, and third-party license notices in the release folder
Copy-Item (Join-Path $ProjectRoot "LICENSE") (Join-Path $StageAppDir "LICENSE") -Force
Copy-Item (Join-Path $ProjectRoot "NOTICE") (Join-Path $StageAppDir "NOTICE") -Force
Copy-Item (Join-Path $ProjectRoot "COMMERCIAL-LICENSE.md") (Join-Path $StageAppDir "COMMERCIAL-LICENSE.md") -Force
Copy-Item (Join-Path $ProjectRoot "THIRD_PARTY_NOTICES.md") (Join-Path $StageAppDir "THIRD_PARTY_NOTICES.md") -Force
Copy-Item (Join-Path $ProjectRoot "docs\USER_MANUAL.md") (Join-Path $StageAppDir "USER_MANUAL.md") -Force

$QuickStart = @"
Luma $Version — Standalone Windows Release
==========================================

Quick Start
1. Extract this entire folder before running (do not launch inside a ZIP preview).
2. Double-click Luma.exe (no terminal window will open).
3. Click "Start Monitoring" in the dashboard.
4. Closing the dashboard hides Luma to the Windows system tray while monitoring continues.
5. To stop monitoring and close Luma completely, right-click the tray icon and choose "Exit Luma".

Settings & Logs
- Stored locally under %LOCALAPPDATA%\Luma\config.json and %LOCALAPPDATA%\Luma\logs\luma.log
- No webcam frames are saved or uploaded.

Documentation & Licensing
- See USER_MANUAL.md in this folder for full usage, troubleshooting, and uninstall instructions.
- Luma is source-available under the PolyForm Noncommercial License 1.0.0 (see LICENSE and NOTICE). Commercial use requires separate permission (see COMMERCIAL-LICENSE.md).
- See THIRD_PARTY_NOTICES.md for bundled library and model asset licenses (PySide6 LGPL-3.0, MediaPipe/OpenCV Apache-2.0, NumPy BSD-3-Clause, Matplotlib PSF-based, etc.).
"@
[System.IO.File]::WriteAllText((Join-Path $StageAppDir "README.txt"), $QuickStart, (New-Object System.Text.UTF8Encoding $false))

Compress-Archive -Path $StageAppDir -DestinationPath $ZipPath -CompressionLevel Optimal
Remove-Item -Recurse -Force $StageRoot

$Hash = (Get-FileHash -Path $ZipPath -Algorithm SHA256).Hash.ToLowerInvariant()
$ChecksumLine = "$Hash  $ArchiveName"
[System.IO.File]::WriteAllText($HashPath, "$ChecksumLine`n", (New-Object System.Text.UTF8Encoding $false))

Write-Host "Release ZIP created: $ZipPath ($((Get-Item $ZipPath).Length) bytes)"
Write-Host "SHA-256: $ChecksumLine"
