<p align="center">
  <img src="docs/assets/hero-banner.png" alt="Luma — A quiet, privacy-first blink and screen-break companion for Windows and Android" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0">
    <img src="https://img.shields.io/badge/Download_Windows-v1.0.0-38BDF8?style=for-the-badge&logo=windows&logoColor=0F172A" alt="Download Luma Windows v1.0.0" />
  </a>
  &nbsp;
  <a href="https://github.com/lovshikvinnu/Luma/releases/tag/android-v1.0.0">
    <img src="https://img.shields.io/badge/Download_Android-v1.0.0_(APK)-2E6B62?style=for-the-badge&logo=android&logoColor=FFFFFF" alt="Download Luma Android v1.0.0 APK" />
  </a>
  &nbsp;
  <a href="docs/USER_MANUAL.md">
    <img src="https://img.shields.io/badge/Read-User_Manual-1E293B?style=for-the-badge" alt="Read User Manual" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0"><img src="https://img.shields.io/badge/Windows-v1.0.0-38BDF8?style=flat-square&labelColor=0F172A" alt="Windows v1.0.0" /></a>
  <a href="https://github.com/lovshikvinnu/Luma/releases/tag/android-v1.0.0"><img src="https://img.shields.io/badge/Android-v1.0.0-2E6B62?style=flat-square&labelColor=0F172A" alt="Android v1.0.0" /></a>
  <img src="https://img.shields.io/badge/tested-Windows_%26_Android-64748B?style=flat-square&labelColor=0F172A" alt="Windows and Android tested" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-PolyForm_Noncommercial_1.0.0-4ADE80?style=flat-square&labelColor=0F172A" alt="PolyForm Noncommercial 1.0.0" /></a>
</p>

<p align="center">
  <strong>Luma</strong> runs quietly on <strong>Windows</strong> and <strong>Android</strong>, detects eye blinks locally through your device camera,<br/>
  and offers calm, non-intrusive reminders when blinking slows down or after 20 minutes of active screen time.
</p>

<p align="center">
  <sub>Personal screen-wellness utility · Not a medical device · No accounts, no cloud, no telemetry, no saved video</sub>
</p>

---

## Showcase

### Windows Desktop Dashboard
Real-time blink count, face-tracked inactivity timer, Eye Aspect Ratio (EAR) telemetry, and clean monitoring controls in a calm dark-slate desktop interface.

<p align="center">
  <img src="docs/assets/dashboard.png" alt="Luma Main Dashboard (Windows)" width="92%" />
</p>

### Silent Floating Reminders (Windows)
Reminders appear without stealing keyboard focus and play no audio alerts or Windows toasts. When both trigger together, they stack cleanly without losing either.

<p align="center">
  <img src="docs/assets/showcase-reminders.png" alt="Luma Blink Reminder and 20-Minute Screen Break Notifications" width="96%" />
</p>

### Preferences & System Tray (Windows)
Customize blink timing live without restarting the webcam. Closing the dashboard hides Luma to the tray while monitoring continues.

<p align="center">
  <img src="docs/assets/settings.png" alt="Luma Preferences Dialog" width="52%" />
  &nbsp;&nbsp;&nbsp;&nbsp;
  <img src="docs/assets/tray-menu.png" alt="Luma System Tray Menu" width="24%" />
</p>

> **Android Companion (`v1.0.0`):** Native Kotlin and Jetpack Compose Material 3 app (`Home` & `Settings` tabs) using CameraX, MediaPipe Face Landmarker, DataStore Preferences, a `camera` Foreground Service, and silent high-priority notifications.

---

## What Luma Does

- **Local camera blink monitoring** — Detects open → closed → open blink transitions using MediaPipe Face Landmarker and Eye Aspect Ratio (EAR) validation strictly in memory (`640×480` single-frame processing with stale-frame dropping).
- **Configurable blink reminders** — Threshold (`15 s` default, `5–120 s` range, `10s–60s` presets) and cooldown (`30 s` default, `10–300 s` range) update live without restarting camera capture; validated blinks dismiss active blink alerts automatically.
- **Independent 20-minute screen-break reminder** — Tracks accumulated active monitoring time separately on a fixed 20-minute cycle with an enable/disable option.
- **Platform-aware background operation:**
  - **Windows:** Quiet system tray monitoring; pauses on stop, Windows lock, and sleep; **Exit Luma** closes cleanly and releases the webcam.
  - **Android:** **Continuous** and **Manual** monitoring modes, **Battery Saver** stop/allow policy, automatic camera release whenever the screen turns off or locks, and silent reminder notifications.
- **Privacy-first local storage** — Zero accounts, zero cloud sync, zero analytics, and zero saved video.

---

## Download & Quick Start

### Luma Windows v1.0.0

Standalone Windows archive — no Python installation required.

1. Download **`Luma-v1.0.0-win64.zip`** from the **[Luma Windows v1.0.0 Release](https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0)**.
2. *(Optional)* Verify SHA-256 in PowerShell:
   ```powershell
   Get-FileHash .\Luma-v1.0.0-win64.zip -Algorithm SHA256
   ```
   Expected SHA-256:
   ```text
   36e983c4824127b373d7410a76b72c59db40af95141b6555a078a2e69ca3455d
   ```
3. Extract the ZIP folder to a permanent directory (for example, `C:\Apps\Luma`) and double-click **`Luma.exe`**.
4. Right-click the **Windows system tray icon** and choose **Exit Luma** when you want to stop monitoring completely and release the webcam.

> **Troubleshooting — Windows SmartScreen:** Because `Luma.exe` is currently unsigned (distributed without a trusted code-signing certificate), Windows may show a **"Windows protected your PC"** warning on first launch. This does not mean the file is unsafe. See **[Windows SmartScreen Warning](docs/INSTALLATION.md#windows-smartscreen-warning)** for step-by-step instructions to verify the release and click **More info → Run anyway**.

*(See [User Manual](docs/USER_MANUAL.md) and [Installation Guide](docs/INSTALLATION.md) for Windows setup and shortcuts.)*

### Luma Android v1.0.0 (Direct APK)

Distributed directly as a signed APK on GitHub Releases (not distributed via Google Play Store). Supports Android 8.0+ (`minSdk = 26`, `targetSdk = 36`).

1. Download **`Luma-Android-v1.0.0.apk`** from the **[Luma Android v1.0.0 Release](https://github.com/lovshikvinnu/Luma/releases/tag/android-v1.0.0)**.
2. *(Optional)* Verify checksum and signing certificate fingerprint:
   - **APK SHA-256:** `757277664AFDFA47B59B1A15E6483E16E9B5796B270414DBD8D85F8E6E8BB12A`
   - **Signing Cert SHA-256:** `40:DE:D3:76:97:C4:4E:F6:F1:43:15:2A:98:81:11:BE:55:F5:BC:02:CA:7A:0D:4C:5D:FD:02:60:6F:C9:F0:F9`
3. Open the APK on your phone, allow **Install unknown apps** if prompted, and grant **Camera** and **Notifications** permissions on launch.
4. Choose your preferred monitoring mode, Battery Saver rule, and reminder settings under **Settings**.

**Android Platform Notes:**
- Tested across different Android versions and confirmed working on supported devices (Android 8.0+ / API 26–36); background behaviour and battery policies can vary by OS version and manufacturer.
- Camera capture always stops immediately when the screen turns off or locks. On Android 12+, unlocking while another app is foregrounded in Continuous mode posts a tap-to-resume notification rather than starting a camera foreground service in the background. See [`android/docs/ANDROID_PLATFORM_RESTRICTIONS.md`](android/docs/ANDROID_PLATFORM_RESTRICTIONS.md).

---

## Privacy by Design

Everything inside Luma stays strictly on your device.

| Guarantee | Windows | Android |
| --- | --- | --- |
| **No camera recordings** | Frames analyzed in memory and discarded immediately | Frames analyzed in memory and discarded immediately |
| **No cloud or telemetry** | Zero network calls for monitoring, detection, or config | `INTERNET` and `ACCESS_NETWORK_STATE` permissions removed |
| **No accounts** | Works offline immediately after extraction | Works offline immediately after install |
| **Local storage only** | `config.json` and logs under `%LOCALAPPDATA%\Luma` | Preferences saved locally in DataStore (`luma_settings`) |

Read **[Privacy Policy](docs/PRIVACY.md)** for full Windows privacy details.

---

## Run from Source

### Windows (Python 3.12)

```powershell
git clone https://github.com/lovshikvinnu/Luma.git
cd Luma
py -3.12 -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
.venv\Scripts\python.exe -m luma.main
```

Run Windows tests:

```powershell
.venv\Scripts\python.exe -m pytest -v
```

### Android (Kotlin / Gradle / Android Studio)

Shared face-landmarker asset: `models/face_landmarker.task` at repository root.

```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

Signed release builds (`.\gradlew.bat assembleRelease`) load signing credentials from an untracked local `android/keystore.properties` file.

---

## Documentation

| Guide | What it covers |
| --- | --- |
| **[User Manual](docs/USER_MANUAL.md)** | Windows first launch, blink & screen-break reminders, tray, settings, uninstalling |
| **[Installation Guide](docs/INSTALLATION.md)** | Windows ZIP setup, checksum verification, shortcuts, source build |
| **[Troubleshooting](docs/TROUBLESHOOTING.md)** | Webcam conflicts, MediaPipe initialization, tray issues, resetting config |
| **[Privacy Policy](docs/PRIVACY.md)** | Local processing guarantees and `%LOCALAPPDATA%\Luma` storage |
| **[Development Guide](docs/DEVELOPMENT.md)** | Architecture, testing, and PyInstaller packaging |
| **[Android Platform Restrictions](android/docs/ANDROID_PLATFORM_RESTRICTIONS.md)** | Android FGS camera rules, screen-off shutdown, Battery Saver, OEM notes |

Additional project docs: [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Code of Conduct](CODE_OF_CONDUCT.md) · [Changelog](CHANGELOG.md) · [Third-Party Notices](THIRD_PARTY_NOTICES.md)

---

## License

Luma is **source-available** under the **[PolyForm Noncommercial License 1.0.0](LICENSE)** (Copyright © 2026 Lovshik Vinnu; see [`NOTICE`](NOTICE)).

- **Permitted:** Personal and other noncommercial use, modification, and redistribution under the license terms.
- **Restricted:** Commercial use is **not** permitted without separate written permission from the copyright holder (see [`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md)).
- **Important:** PolyForm Noncommercial 1.0.0 is a source-available license, not an OSI-approved open-source license.
