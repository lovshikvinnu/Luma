# Luma — Real-Time Blink Monitor (Phase 2.1: Background Companion)

Luma is a native Windows desktop application that monitors eye blinks locally using a laptop webcam, counts valid blinks, tracks the time since the last detected blink, and displays a temporary floating reminder notification only when blinking becomes infrequent.

## Privacy & Quiet Defaults

- All webcam frames are processed **100% locally** on your machine.
- Frames are **never saved to disk** or uploaded anywhere.
- No cloud services, telemetry, analytics, SQLite databases, or user accounts.
- **Notification method:** Floating reminder notification (`"Time to blink! Give your eyes a little break."`) shown only when triggered and **dismissed automatically when a real blink is detected** (no auto-dismiss timeout).
- **Permanent floating widget:** Disabled by default (`floating_widget_enabled: false`, `floating_widget_visible: false`), optionally enableable in Preferences.
- **Sound alerts:** Disabled and unavailable.
- **Windows toast notifications:** Disabled (no `QSystemTrayIcon.showMessage` calls).
- **Background monitoring:** Continues while dashboard is minimized, hidden, or closed to tray.

## Architecture

Each responsibility remains isolated in its own testable module:

```text
Luma/
├── config/
│   └── default_config.json        # Default runtime configuration & Phase 2 preferences
├── luma/
│   ├── main.py                    # Entry point: logging, config, QApplication, LumaController
│   ├── app_controller.py          # Owns single MonitoringWorker, tray, widget, dashboard, OS hooks
│   ├── config.py                  # Dataclass schema, JSON loader, validation, atomic save_config()
│   ├── models.py                  # Shared immutable data models and status enums
│   ├── core/
│   │   ├── ear.py                 # 6-point Eye Aspect Ratio (EAR) math
│   │   ├── blink_detector.py      # Open -> closed -> open state machine + temporal validation
│   │   ├── blink_state.py         # Total blink counter and face-tracked elapsed timer
│   │   └── reminder.py            # Threshold, cooldown, live update, and face-loss pausing
│   ├── vision/
│   │   ├── camera.py              # OpenCV webcam capture wrapper (mirroring + safe release)
│   │   └── face_landmarker.py     # MediaPipe Face Landmarker wrapper (Tasks API, VIDEO mode)
│   ├── workers/
│   │   └── monitoring_worker.py   # Single QThread worker (preview toggle + live reminder config)
│   ├── platform/
│   │   └── lifecycle.py           # Windows session lock/unlock & sleep/resume native listener
│   └── ui/
│       ├── main_window.py             # PySide6 dashboard (pure view; emits signals only)
│       ├── reminder_notification.py   # Temporary, non-focus-stealing reminder card (fade in/out)
│       ├── floating_widget.py         # Optional persistent companion widget (disabled by default)
│       ├── tray.py                    # QSystemTrayIcon controller & menu (no toast notifications)
│       ├── settings_dialog.py         # Modal preferences dialog persisted via JSON
│       ├── icon.py                    # Programmatic QPainter eye icon with state accent dot
│       └── styles.py                  # Minimal dark-slate QSS theme
├── models/                            # Local MediaPipe model file (gitignored)
│   └── face_landmarker.task
├── tests/                             # Automated pytest suite
└── requirements.txt
```

**Data & control flow:**
- **Vision pipeline (unchanged from Phase 1):** `CameraCapture` → `FaceLandmarkerAdapter` → `calculate_eye_ears` → `BlinkDetector` → `BlinkStateTracker` → `ReminderEngine`
- **Cross-thread broadcasting:** `MonitoringWorker` emits Qt signals (`QImage`, `MonitoringSnapshot`, `blink_detected`) → `LumaController` → `MainWindow` (when open), `ReminderNotification` (shown on `reminder_triggered`, dismissed automatically on `blink_detected`), optional `FloatingWidget`, and `LumaTrayController` (tooltip/menu state).
- **Single worker & camera guarantee:** Only `LumaController` can start or stop `MonitoringWorker`, and duplicate `start_monitoring()` calls are ignored while a worker is running.
- **CPU-friendly background mode:** When the dashboard is minimized or hidden to tray, preview `QImage` conversion is paused via a thread-safe flag while blink detection continues uninterrupted.
- **Graceful shutdown:** Closing the dashboard hides it to tray (when tray is available and `minimize_to_tray_on_close` is `true`). Explicit **Exit Luma** from the tray stops the worker cleanly and waits for thread exit without calling `QThread.terminate()`.

## Window & System Lifecycle

| Action / Event | Expected Behavior |
| --- | --- |
| Minimize dashboard | Monitoring continues; preview conversion pauses |
| Close dashboard (`×`) | Hides to system tray; monitoring continues |
| Hide floating widget (`×` or tray) | Widget hides; monitoring continues |
| Restore dashboard / click tray icon | Existing monitoring state appears; no new worker created |
| Stop monitoring | Worker stops cleanly and camera releases |
| Windows session lock | Monitoring pauses and camera releases |
| Windows session unlock | Attempts to resume monitoring; reports error if camera unavailable |
| Windows sleep / suspend | Monitoring stops and camera releases |
| Windows resume | Waits briefly (`1.5 s`), then attempts to reopen camera; reports error if unavailable |
| Exit Luma from tray | Stops worker gracefully, releases camera, closes all windows and exits |
| System without tray | Dashboard close exits gracefully so no headless worker is orphaned |

## System Tray Menu

1. **Open Luma**
2. **Show Floating Widget**
3. **Hide Floating Widget**
4. **Start Monitoring** / **Stop Monitoring**
5. **Exit Luma**

Clicking the tray icon reopens and focuses the main dashboard.

## Setup (Windows, Python 3.12)

### 1. Create and activate a virtual environment

Using `uv`:

```powershell
uv venv --python 3.12 .venv
.venv\Scripts\Activate.ps1
uv pip install -r requirements.txt
```

Or using standard Python 3.12:

```powershell
py -3.12 -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

### 2. Download the MediaPipe Face Landmarker model

```powershell
New-Item -ItemType Directory -Force -Path models | Out-Null
Invoke-WebRequest `
  -Uri "https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task" `
  -OutFile "models\face_landmarker.task"
```

## Running Luma

```powershell
.venv\Scripts\python.exe -m luma.main
```

Optional CLI flags:

```powershell
.venv\Scripts\python.exe -m luma.main --config config\default_config.json --log-level DEBUG
```

## Configuration & User Preferences

Edit [config/default_config.json](config/default_config.json) or click **Preferences** in the dashboard. Changes persist atomically to the active JSON file.

| Section | Key | Default | Description |
| --- | --- | --- | --- |
| `camera` | `device_index` | `0` | Default webcam index |
| `camera` | `width` / `height` / `fps` | `1280` / `720` / `30` | Requested capture format |
| `camera` | `mirror` | `true` | Horizontally flip preview |
| `camera` | `backend` | `"auto"` | `"auto"` (DirectShow fallback on Windows), `"dshow"`, `"msmf"`, or `"default"` |
| `face_detection` | `model_path` | `"models/face_landmarker.task"` | Local MediaPipe `.task` model path |
| `blink_detection` | `ear_threshold` | `0.21` | EAR below this value marks eyes as closed |
| `blink_detection` | `ear_hysteresis` | `0.02` | Reopen offset (`0.21 + 0.02 = 0.23`) |
| `blink_detection` | `min_blink_duration_s` | `0.05` | Minimum valid closure duration (seconds) |
| `blink_detection` | `max_blink_duration_s` | `0.50` | Maximum valid closure duration (seconds) |
| `blink_detection` | `min_consecutive_closed_frames` | `2` | Minimum consecutive closed frames |
| `reminder` | `threshold_seconds` | `15.0` | Tracked seconds without a blink before reminding (UI range `5–120 s`; presets `10, 15, 20, 30, 45, 60 s`) |
| `reminder` | `cooldown_seconds` | `30.0` | Minimum seconds between reminders (UI range `10–300 s`) |
| `ui` | `preview_width` / `preview_height` | `640` / `360` | Minimum webcam preview dimensions |
| `ui` | `draw_eye_landmarks` | `true` | Draw eye landmark dots on the preview |
| `preferences` | `notification_method` | `"reminder_notification"` | `"reminder_notification"` (default) or `"floating_widget"` |
| `preferences` | `reminder_notification_enabled` | `true` | Show temporary floating card when reminder triggers |
| `preferences` | `floating_widget_enabled` | `false` | Optional permanent floating widget (disabled by default) |
| `preferences` | `floating_widget_visible` | `false` | Optional permanent widget visibility |
| `preferences` | `floating_widget_x` / `floating_widget_y` | `null` | Saved screen position after dragging |
| `preferences` | `start_monitoring_on_launch` | `false` | Auto-start monitoring on launch (default OFF) |
| `preferences` | `minimize_to_tray_on_close` | `true` | Hide dashboard to tray on close (default ON) |
| `preferences` | `sound_alerts_enabled` | `false` | Disabled and unavailable in Phase 2 |
| `preferences` | `windows_toast_enabled` | `false` | Disabled in Phase 2 |
| `preferences` | `background_monitoring_enabled` | `true` | Keep monitoring running in background |

## Automated Tests

```powershell
.venv\Scripts\python.exe -m pytest -v
```

Latest automated suite passes across EAR math, blink detection, blink state/face-loss pausing, reminder engine, JSON config & legacy-field backward compatibility, tray initialization/availability/menu, blink-dismissed floating reminder notification (stays visible until a real blink, no focus stealing, cooldown, stale-event guard, manual dismiss without stopping monitoring), optional floating widget, and controller lifecycle.

## Manual Windows Testing Procedure

Automated tests mock OS power events and tray icons where headless execution cannot test live Windows UI. Perform this checklist on Windows 10/11 with a physical webcam:

1. **Launch & defaults:** Run `.venv\Scripts\python.exe -m luma.main`. Confirm dashboard opens in `Idle` state (auto-start OFF), neither the permanent floating widget nor the reminder notification is visible, and the Luma icon appears in the Windows system tray.
2. **Silent background monitoring:** Click **Start Monitoring** and close the dashboard (`×`) to hide it to the tray. Confirm monitoring continues quietly with **no** persistent floating overlay on screen.
3. **Trigger & blink-dismiss reminder notification:** Stare comfortably without blinking for 15+ seconds (or your configured threshold) while typing in another window (e.g. Notepad). Confirm the compact Luma notification card fades in smoothly with `"Time to blink! Give your eyes a little break."`, **does not steal keyboard focus**, plays **no sound**, triggers **no Windows toast**, and **stays visible** until you perform a complete natural blink (after which it fades out immediately).
4. **Eye closure / face loss check:** While the notification is visible, keep eyes shut briefly without reopening or look away from the camera; verify the notification remains visible until a full blink completes.
5. **Manual dismiss & cooldown:** When a reminder appears, click `×` to dismiss early. Confirm monitoring keeps running in the tray and no repeat notification appears within the configured cooldown.
6. **Tray & dashboard controls:** Click the tray icon to reopen the dashboard showing live blink stats, test **Preferences** (`Blink Reminder Settings` threshold/cooldown), and test **Exit Luma** from the tray to confirm full shutdown and webcam release.
