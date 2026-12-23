<p align="center">
  <img src="docs/assets/luma-logo.png" alt="Luma Logo" width="88" />
</p>

<h1 align="center">Luma</h1>

<p align="center">
  <strong>A quiet, privacy-first Windows blink and screen-break companion.</strong><br/>
  v1.0.0 · Native Windows Desktop Application (Windows 11 tested)
</p>

---

**Luma** is a lightweight native Windows desktop application that monitors eye blinks locally using your webcam and reminds you gently when you haven't blinked for a while—or when you've spent 20 active minutes at your screen. Everything runs 100% locally with no accounts, no cloud services, no telemetry, and no saved webcam footage.

> **Note:** Luma is a personal screen-wellness utility, not a medical device, and makes no medical claims.

## Features

- **Local webcam blink detection:** Uses MediaPipe Face Landmarker and Eye Aspect Ratio (EAR) open → closed → open transitions on your device.
- **Real-time blink monitoring:** Tracks live blink count, face-tracked time since the last blink, and current EAR telemetry in the dashboard.
- **Configurable blink inactivity reminders:** Defaults to `15 s` without a blink (`5–120 s`, presets `10s–60s`) and a `30 s` cooldown (`10–300 s`), updated live without restarting the webcam.
- **Blink-triggered dismissal:** Blink reminder cards stay visible without stealing keyboard focus and dismiss automatically as soon as you blink naturally.
- **Independent 20-minute screen-break reminder:** Tracks active monitoring time separately (pausing on stop, Windows lock, and sleep) and reminds you every 20 minutes to look away and take a short walk.
- **Quiet background system tray operation:** Closing the dashboard hides Luma to the Windows system tray while monitoring continues; **Exit Luma** shuts down cleanly and releases the webcam.
- **Power-optimized CV pipeline:** Captures at `640×480 @ 15 FPS`, throttles active inference to `~13.5 FPS`, drops stale frames without queuing, and scales back to `~4 FPS` when no face is detected.
- **Privacy-first local storage:** Stores preferences and logs strictly under `%LOCALAPPDATA%\Luma` with zero network uploads.

## Screenshots

### Main Dashboard & Preferences

| Dashboard | Preferences |
| :---: | :---: |
| ![Luma Main Dashboard](docs/assets/dashboard.png) | ![Luma Preferences Dialog](docs/assets/settings.png) |

### Silent Floating Notifications & System Tray

| Blink Reminder (dismisses on blink) | 20-Minute Screen Break | System Tray Menu |
| :---: | :---: | :---: |
| ![Luma Blink Reminder](docs/assets/blink-reminder.png) | ![Luma Screen Break Reminder](docs/assets/screen-break.png) | ![Luma System Tray Menu](docs/assets/tray-menu.png) |

## Installation

### Windows Release (Recommended — No Python Required)

1. Download the latest **`Luma-v1.0.0-win64.zip`** from the [Releases](https://github.com/lovshikvinnu/Luma/releases) page.
2. Extract the ZIP archive to a folder of your choice (for example, `C:\Apps\Luma`).
3. Double-click **`Luma.exe`** inside the extracted folder (no terminal window will open).
4. Use the **Windows system tray icon** to reopen the dashboard, start/stop monitoring, or click **Exit Luma** when you want to close Luma completely and release the webcam.

*(See [Installation Guide](docs/INSTALLATION.md) for optional Desktop/Start Menu shortcut creation and SHA-256 verification.)*

### From Source (Developers)

Requires **Python 3.12** on Windows:

```powershell
git clone https://github.com/lovshikvinnu/Luma.git
cd Luma
py -3.12 -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
.venv\Scripts\python.exe -m luma.main
```

## Documentation

- [User Manual](docs/USER_MANUAL.md) — First-time setup, reminders, system tray, settings, and uninstalling
- [Installation Guide](docs/INSTALLATION.md) — Standalone ZIP setup, shortcuts, and developer build instructions
- [Troubleshooting](docs/TROUBLESHOOTING.md) — Webcam, MediaPipe model, tray, and configuration fixes
- [Privacy Policy](docs/PRIVACY.md) — Local processing guarantees and `%LOCALAPPDATA%\Luma` storage details
- [Development Guide](docs/DEVELOPMENT.md) — Architecture, testing, and PyInstaller packaging
- [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Code of Conduct](CODE_OF_CONDUCT.md) · [Changelog](CHANGELOG.md) · [Third-Party Notices](THIRD_PARTY_NOTICES.md)

## License

Luma is **source-available** under the **[PolyForm Noncommercial License 1.0.0](LICENSE)** (copyright © 2026 Lovshik Vinnu; see [`NOTICE`](NOTICE)).

- **Permitted:** Personal and other noncommercial use, modification, and redistribution of original or modified versions under the license terms.
- **Restricted:** Commercial use is **not** permitted without separate written permission from the copyright holder (see [`COMMERCIAL-LICENSE.md`](COMMERCIAL-LICENSE.md)).
- **Note:** PolyForm Noncommercial 1.0.0 is a source-available license, not an OSI-approved open-source license.

Third-party libraries and model assets bundled with Luma remain under their own respective licenses—see [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
