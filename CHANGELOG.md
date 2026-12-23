# Changelog

All notable changes to Luma are documented in this file.

## [Android 1.0.0] — 2026-12-24 (`android-v1.0.0`)

### Added
- **Native Android companion (`Luma-Android-v1.0.0.apk`):** Built with Kotlin, Jetpack Compose Material 3 (`Home` & `Settings` tabs), CameraX, MediaPipe Face Landmarker, and DataStore Preferences (`minSdk = 26`, `targetSdk = 36`, `versionCode = 2`, `versionName = "1.0.0"`).
- **Privacy & offline guarantees:** Strictly local in-memory frame processing with `INTERNET` and `ACCESS_NETWORK_STATE` permissions removed from the manifest and no video recording or uploads.
- **Background camera Foreground Service:** Uses a properly declared `camera` foreground service with ongoing status notification and explicit Stop action, releasing the camera immediately on screen-off, lock, user Stop, or permission loss.
- **Monitoring & Battery Saver policies:** Supports **Continuous** and **Manual** monitoring modes, persisted explicit-Stop behaviour across process recreation, and user-selectable **Battery Saver** stop/allow policies.
- **Configurable blink & screen-break reminders:** Live-configurable blink inactivity threshold (`5–120 s`, `15 s` default, `10s–60s` presets) and cooldown (`10–300 s`, `30 s` default), plus an independent enable/disable 20-minute screen-break reminder using silent high-priority notifications (`luma_blink_reminders_v2`, `luma_screen_break_reminders_v2`).
- **Branding & adaptive icons:** Minimalist Material 3 calm sage-teal UI with adaptive and monochrome Android 13+ launcher icons.

---

## [Windows 1.0.0] — 2026-12-22 (`v1.0.0`)

### Added
- **Standalone Windows executable (`Luma.exe`):** Packaged via PyInstaller (`--onedir`, `--windowed`) with bundled Python 3.12, PySide6, OpenCV, MediaPipe, and `face_landmarker.task`.
- **Per-user AppData storage:** Writable config (`%LOCALAPPDATA%\Luma\config.json`) and rotating logs (`%LOCALAPPDATA%\Luma\logs\luma.log`) with first-run migration from bundled defaults.
- **Single-instance protection:** Local `QLocalServer` guard focuses the existing dashboard on duplicate launch instead of opening a second webcam session.
- **Background companion & system tray:** Minimizing or closing the dashboard hides Luma to the Windows system tray while monitoring continues; **Exit Luma** shuts down cleanly and releases the webcam.
- **Blink-triggered reminder dismissal:** Non-focus-stealing floating blink reminder card (`"Time to blink! Give your eyes a little break."`) remains visible until a complete validated blink is detected (no sound, no Windows toast, no auto-dismiss timer).
- **Configurable blink reminder timing:** Preferences dialog with **Blink Reminder Settings** (`5–120 s` inactivity threshold, `15 s` default, quick presets `10s–60s`; `10–300 s` cooldown, `30 s` default) applied live without restarting the webcam.
- **Independent 20-minute screen-break reminder:** Recurring active-monitoring break timer (pauses on stop, Windows session lock, and sleep) with manual-dismiss floating card stacked cleanly above blink reminders.
- **Windows lifecycle integration:** Pauses monitoring and releases the webcam on Windows session lock (`Win+L`) and sleep, resuming cleanly on unlock/wake.

### Changed
- **Power & CPU optimization pass:** Lowered default capture to `640×480 @ 15 FPS`, added deadline-paced inference throttling (`13.5 FPS` active, `4.0 FPS` when no face is detected), stale-frame dropping, reusable RGB buffer, `Format_BGR888` QImage conversion, and tray icon caching.
