# Build standalone Windows Luma distribution in dist\Luma\
$ErrorActionPreference = "Stop"

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$PythonExe = Join-Path $ProjectRoot ".venv\Scripts\python.exe"

if (-not (Test-Path $PythonExe)) {
    throw "Virtual environment Python not found at $PythonExe"
}

Push-Location $ProjectRoot
try {
    & $PythonExe "packaging\generate_icon.py"
    if ($LASTEXITCODE -ne 0) { throw "Icon generation failed." }

    & $PythonExe -m PyInstaller --noconfirm --clean "packaging\luma.spec"
    if ($LASTEXITCODE -ne 0) { throw "PyInstaller build failed." }

    $ExePath = Join-Path $ProjectRoot "dist\Luma\Luma.exe"
    if (-not (Test-Path $ExePath)) { throw "Expected executable missing at $ExePath" }

    Write-Host "Build complete: $ExePath"
} finally {
    Pop-Location
}
