# Luma v1.0.0 — Quiet Blink & Screen-Break Companion for Windows

Luma v1.0.0 is a lightweight, 100% local Windows desktop application that monitors blinking via your webcam and gently reminds you when blinking becomes infrequent or after 20 minutes of active screen time.

> Luma is a personal screen-wellness utility, not a medical device.

## Highlights

- **Standalone Windows executable (`Luma.exe`):** No Python installation or terminal window required.
- **Local webcam blink detection:** MediaPipe Face Landmarker + Eye Aspect Ratio (EAR) validation running locally on your CPU.
- **Blink-triggered reminder dismissal:** Non-focus-stealing floating blink reminder card (`15 s` inactivity threshold, `30 s` cooldown defaults; customizable `5–120 s` / `10–300 s`) that dismisses automatically when you blink.
- **Independent 20-minute screen-break reminder:** Recurring break reminder that counts active monitoring time, pauses when stopped/locked/sleeping, and stacks cleanly alongside blink reminders.
- **Background system tray operation:** Closing the dashboard hides Luma to the tray; **Exit Luma** shuts down cleanly and releases your webcam.
- **Power-optimized pipeline:** `640×480 @ 15 FPS` capture, `13.5 FPS` active inference, `4.0 FPS` adaptive no-face rate, and stale-frame dropping.
- **Privacy-first:** Zero recordings, zero uploads, zero accounts, zero telemetry. Settings and logs reside solely under `%LOCALAPPDATA%\Luma`.

## Installation

1. Download **`Luma-v1.0.0-win64.zip`** below.
2. Verify the SHA-256 checksum (optional):
   ```powershell
   Get-FileHash .\Luma-v1.0.0-win64.zip -Algorithm SHA256
   ```
3. Extract the entire ZIP archive to a permanent folder (e.g., `C:\Apps\Luma`).
4. Double-click **`Luma.exe`**.

## System Requirements

- **OS:** Windows 11 (64-bit) tested *(Windows 10 64-bit expected compatible, not independently verified on physical Windows 10 hardware in this release)*
- **Hardware:** Built-in or USB webcam
- **Permissions:** Desktop app camera access enabled in Windows Privacy settings

## Known Limitations

- Designed for single-face tracking (`num_faces=1`).
- Fixed global EAR threshold (`0.21` default, editable in `config.json`); steep head angles, heavy glare on glasses, or dim lighting may pause face tracking temporarily.
- Standalone `Luma.exe` is currently unsigned (Windows SmartScreen may display a standard unknown-publisher prompt on first launch).
- Framing or overlay behavior over exclusive fullscreen DirectX/Vulkan games is restricted by Windows DWM.

## License

Luma is **source-available** under the **PolyForm Noncommercial License 1.0.0** (`LICENSE`). Personal and noncommercial use, modification, and redistribution are permitted under the license terms. Commercial use requires separate permission (`COMMERCIAL-LICENSE.md`). Bundled third-party components and model assets remain under their own respective licenses (`THIRD_PARTY_NOTICES.md`).

## Asset Checksum (SHA-256)

```text
36e983c4824127b373d7410a76b72c59db40af95141b6555a078a2e69ca3455d  Luma-v1.0.0-win64.zip
```
