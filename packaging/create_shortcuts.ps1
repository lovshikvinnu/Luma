# Create Desktop and Start Menu shortcuts for standalone Luma.exe (never Startup).
$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$ExePath = Join-Path $ProjectRoot "dist\Luma\Luma.exe"
$WorkDir = Join-Path $ProjectRoot "dist\Luma"

if (-not (Test-Path $ExePath)) {
    throw "Packaged executable not found at $ExePath. Run packaging\build.ps1 first."
}

$Shell = New-Object -ComObject WScript.Shell

$DesktopDir = [Environment]::GetFolderPath("Desktop")
$StartMenuProgramsDir = Join-Path ([Environment]::GetFolderPath("StartMenu")) "Programs"
New-Item -ItemType Directory -Force -Path $StartMenuProgramsDir | Out-Null

$Targets = @(
    (Join-Path $DesktopDir "Luma.lnk"),
    (Join-Path $StartMenuProgramsDir "Luma.lnk")
)

foreach ($ShortcutPath in $Targets) {
    $Shortcut = $Shell.CreateShortcut($ShortcutPath)
    $Shortcut.TargetPath = $ExePath
    $Shortcut.WorkingDirectory = $WorkDir
    $Shortcut.IconLocation = "$ExePath,0"
    $Shortcut.Description = "Luma — Real-time blink monitor"
    $Shortcut.Save()
    Write-Host "Created shortcut: $ShortcutPath"
}
