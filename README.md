<p align="center">
  <img src="docs/assets/hero-banner.png" alt="Luma — A quiet, privacy-first blink and screen-break companion for Windows" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0">
    <img src="https://img.shields.io/badge/Download_Luma-v1.0.0_(Windows)-38BDF8?style=for-the-badge&logo=windows&logoColor=0F172A" alt="Download Luma v1.0.0 for Windows" />
  </a>
  &nbsp;
  <a href="docs/USER_MANUAL.md">
    <img src="https://img.shields.io/badge/Read-User_Manual-1E293B?style=for-the-badge" alt="Read User Manual" />
  </a>
</p>

<p align="center">
  <a href="https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0"><img src="https://img.shields.io/badge/version-v1.0.0-38BDF8?style=flat-square&labelColor=0F172A" alt="Version v1.0.0" /></a>
  <img src="https://img.shields.io/badge/platform-Windows_11_tested-64748B?style=flat-square&labelColor=0F172A" alt="Windows 11 tested" />
  <img src="https://img.shields.io/badge/python-3.12-A78BFA?style=flat-square&labelColor=0F172A" alt="Python 3.12" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-PolyForm_Noncommercial_1.0.0-4ADE80?style=flat-square&labelColor=0F172A" alt="PolyForm Noncommercial 1.0.0" /></a>
</p>

<p align="center">
  <strong>Luma</strong> runs quietly in your Windows system tray, detects eye blinks locally through your webcam,<br/>
  and offers calm, non-intrusive reminders when blinking slows down or after 20 minutes of active screen time.
</p>

<p align="center">
  <sub>Personal screen-wellness utility · Not a medical device · No accounts, no cloud, no saved webcam footage</sub>
</p>

---

## Showcase

### Live Dashboard
Real-time blink count, face-tracked inactivity timer, Eye Aspect Ratio (EAR) telemetry, and clean monitoring controls in a calm dark-slate interface.

<p align="center">
  <img src="docs/assets/dashboard.png" alt="Luma Main Dashboard" width="92%" />
</p>

### Silent Floating Reminders
Reminders appear without stealing keyboard focus and play no audio alerts or Windows toasts. When both trigger together, they stack cleanly without losing either.

<p align="center">
  <img src="docs/assets/showcase-reminders.png" alt="Luma Blink Reminder and 20-Minute Screen Break Notifications" width="96%" />
</p>

### Preferences & System Tray
Customize blink timing live without restarting the webcam. Closing the dashboard hides Luma to the tray while monitoring continues.

<p align="center">
  <img src="docs/assets/settings.png" alt="Luma Preferences Dialog" width="52%" />
  &nbsp;&nbsp;&nbsp;&nbsp;
  <img src="docs/assets/tray-menu.png" alt="Luma System Tray Menu" width="24%" />
</p>

---

## What Luma Does

- 👁️ **Local webcam blink monitoring** — Detects open → closed → open blink transitions using MediaPipe Face Landmarker and Eye Aspect Ratio (EAR) validation directly on your CPU.
- ⏱️ **Intelligent blink reminders** — Configurable inactivity threshold (`15 s` default, `5–120 s`, presets `10s–60s`) and cooldown (`30 s` default, `10–300 s`). Cards stay visible without stealing focus and dismiss automatically when you blink.
- 🚶 **Independent 20-minute screen-break reminders** — Tracks accumulated active monitoring time separately (pausing when monitoring stops, Windows locks, or your PC sleeps) and gently reminds you to look away and walk.
- 📥 **Background system tray operation** — Minimizing or closing the dashboard keeps monitoring active silently. Right-click the tray icon to reopen, toggle monitoring, or choose **Exit Luma** to stop and release the webcam.
- 🔒 **Privacy-first local processing** — Frames are processed strictly in memory and discarded immediately. Preferences and logs stay solely under `%LOCALAPPDATA%\Luma`.
- ⚡ **Lightweight, power-optimized pipeline** — Captures at `640×480 @ 15 FPS`, throttles active inference to `~13.5 FPS`, drops stale frames instead of queuing, and scales down to `~4 FPS` when no face is detected.

---

## Download & Quick Start

Luma is distributed as a standalone Windows archive—no Python installation or terminal required.

1. Download **`Luma-v1.0.0-win64.zip`** from the **[v1.0.0 GitHub Release](https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0)**.
2. *(Optional)* Verify the SHA-256 checksum in PowerShell:
   ```powershell
   Get-FileHash .\Luma-v1.0.0-win64.zip -Algorithm SHA256
   ```
   Expected SHA-256:
   ```text
   36e983c4824127b373d7410a76b72c59db40af95141b6555a078a2e69ca3455d
   ```
3. Extract the entire ZIP folder to a permanent location (for example, `C:\Apps\Luma`).
4. Double-click **`Luma.exe`** and click **Start Monitoring**.

> Closing the dashboard hides Luma to the **Windows system tray**. To shut down completely and release the webcam, right-click the tray icon and select **Exit Luma**.

See the **[User Manual](docs/USER_MANUAL.md)** for full setup, troubleshooting, and uninstall steps, or **[Installation Guide](docs/INSTALLATION.md)** for optional Desktop/Start Menu shortcuts.

---

## Privacy by Design

Everything inside Luma is designed to remain strictly on your Windows machine.

| Guarantee | Detail |
| --- | --- |
| 🚫 **No webcam recordings** | Frames are analyzed in memory and discarded immediately—never saved as images or video. |
| ☁️ **No cloud uploads** | Zero network calls for monitoring, detection, reminders, or configuration. |
| 👤 **No accounts** | Works immediately after extraction with no sign-in or registration. |
| 📊 **No telemetry** | No analytics, crash uploads, or usage tracking of any kind. |
| 📁 **Local storage only** | Saves only `config.json` and diagnostic `logs\luma.log` under `%LOCALAPPDATA%\Luma`. |

Read the complete **[Privacy Policy](docs/PRIVACY.md)** for Windows camera-permission details.

---

## Run from Source

Requires **Python 3.12** on Windows:

```powershell
git clone https://github.com/lovshikvinnu/Luma.git
cd Luma
py -3.12 -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
.venv\Scripts\python.exe -m luma.main
```

Run the automated test suite:

```powershell
.venv\Scripts\python.exe -m pytest -v
```

---

## Documentation

| Guide | What it covers |
| --- | --- |
| **[User Manual](docs/USER_MANUAL.md)** | First launch, blink & screen-break reminders, system tray, settings, uninstalling |
| **[Installation Guide](docs/INSTALLATION.md)** | Standalone ZIP setup, checksum verification, shortcuts, source build |
| **[Troubleshooting](docs/TROUBLESHOOTING.md)** | Camera conflicts, MediaPipe initialization, tray issues, resetting config |
| **[Privacy Policy](docs/PRIVACY.md)** | Local processing guarantees and `%LOCALAPPDATA%\Luma` storage |
| **[Development Guide](docs/DEVELOPMENT.md)** | Architecture, testing, and PyInstaller packaging |

Additional project docs: [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Code of Conduct](CODE_OF_CONDUCT.md) · [Changelog](CHANGELOG.md) · [Third-Party Notices](THIRD_PARTY_NOTICES.md)

---

## License

Luma is **source-available** under the **[PolyForm Noncommercial License 1.0.0](LICENSE)** (Copyright © 2026 Lovshik Vinnu; see [`NOTICE`](NOTICE)).

- **Permitted:** Personal and other noncommercial use, modification, and redistribution under the license terms.
- **Restricted:** Commercial use is **not** permitted without separate written permission from the copyright holder (see [`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md)).
- **Important:** PolyForm Noncommercial 1.0.0 is a source-available license, not an OSI-approved open-source license.

Third-party libraries and model assets bundled with Luma remain governed by their own respective licenses—see **[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)**.
