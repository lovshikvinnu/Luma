# Installation Guide

Luma has two platform releases on GitHub: **Luma Windows v1.0.0** (`v1.0.0`) and **Luma Android v1.0.0** (`android-v1.0.0`).

## Windows: Standalone Release (Recommended)

1. Download **`Luma-v1.0.0-win64.zip`** from the [Luma Windows v1.0.0 Release](https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0).
2. *(Optional)* Verify the ZIP integrity against the published `.sha256` checksum:
   ```powershell
   Get-FileHash .\Luma-v1.0.0-win64.zip -Algorithm SHA256
   ```
3. Extract the entire ZIP archive to a permanent folder (e.g. `C:\Apps\Luma`).
   - Keep `Luma.exe` and the `_internal\` folder together in the same directory.
4. Double-click **`Luma.exe`** to launch Luma without a terminal window.

### Windows SmartScreen Warning

Luma is currently distributed **without a trusted Windows code-signing certificate** (the executable is unsigned). When launching an unsigned app for the first time, Windows may display a **"Windows protected your PC"** Microsoft Defender SmartScreen warning because Windows does not yet recognize its publisher reputation.

A SmartScreen warning does **not** automatically mean an application is malicious. Exact prompts and wording can vary depending on your Windows version and system settings.

To launch Luma safely:

1. Download Luma exclusively from the official **[GitHub Releases](https://github.com/lovshikvinnu/Luma/releases)** page (and optionally verify the `.sha256` checksum shown above).
2. Extract the downloaded ZIP archive to a folder on your PC.
3. Open the extracted **`Luma`** folder and double-click **`Luma.exe`**.
4. If Windows displays a SmartScreen warning:
   - Click **More info**.
   - Verify that you are launching **`Luma.exe`** from the official Luma release.
   - Click **Run anyway** if you trust the download.
5. If Windows subsequently displays a **User Account Control** prompt, verify the application name before approving it.

### Optional Desktop & Start Menu Shortcuts

If you extracted Luma to a folder and want shortcuts, right-click `Luma.exe` → **Send to → Desktop (create shortcut)**, or pin it to Start. If building from this repository, run:

```powershell
powershell -ExecutionPolicy Bypass -File packaging\create_shortcuts.ps1
```

*(Luma does not add itself to Windows Startup automatically.)*

---

## Android: Direct APK Release (`Luma Android v1.0.0`)

Luma Android is distributed directly as a signed APK on GitHub Releases (not via Google Play Store). Supports Android 8.0+ (`minSdk = 26`, `targetSdk = 36`).

1. Download **`Luma-Android-v1.0.0.apk`** from the [Luma Android v1.0.0 Release](https://github.com/lovshikvinnu/Luma/releases/tag/android-v1.0.0).
2. *(Optional)* Verify checksum and signing certificate fingerprint:
   - **APK SHA-256:** `757277664AFDFA47B59B1A15E6483E16E9B5796B270414DBD8D85F8E6E8BB12A`
   - **Signing Cert SHA-256:** `40:DE:D3:76:97:C4:4E:F6:F1:43:15:2A:98:81:11:BE:55:F5:BC:02:CA:7A:0D:4C:5D:FD:02:60:6F:C9:F0:F9`
3. Open the APK on your Android device and allow **Install unknown apps** if prompted.
4. Grant **Camera** and **Notifications** permissions when launching Luma.

---

## Running Windows From Source (Python 3.12)

### Prerequisites

- Windows 10 or Windows 11 (64-bit) — tested on Windows 11
- Python **3.12** (64-bit)
- A working webcam

### Setup

```powershell
git clone https://github.com/lovshikvinnu/Luma.git
cd Luma
py -3.12 -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

Confirm the MediaPipe model file exists at `models\face_landmarker.task` (included in this repository; ~3.76 MB). If you ever need to re-download it manually:

```powershell
New-Item -ItemType Directory -Force -Path models | Out-Null
Invoke-WebRequest `
  -Uri "https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task" `
  -OutFile "models\face_landmarker.task"
```

### Launch

```powershell
.venv\Scripts\python.exe -m luma.main
```

Optional flags:

```powershell
.venv\Scripts\python.exe -m luma.main --config path\to\custom_config.json --log-level DEBUG
```

---

## First-Run Configuration Migration

On launch, Luma loads writable preferences from `%LOCALAPPDATA%\Luma\config.json`. If that file does not exist yet, Luma seeds it from the bundled `config\default_config.json` without modifying the application folder.

---

## Building Android From Source

- **Requirements:** Android Studio / JDK 17, Android SDK (`compileSdk = 37`, `targetSdk = 36`), and shared `models/face_landmarker.task` at repository root.

```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

Release builds (`.\gradlew.bat assembleRelease`) expect an untracked local `android/keystore.properties` file.
