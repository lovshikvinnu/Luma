# Development Guide

## Architecture Overview

```text
Luma/
├── config/default_config.json        # Bundled default configuration template
├── luma/
│   ├── main.py                       # CLI args, AppData logging, single-instance guard
│   ├── paths.py                      # Dev vs PyInstaller (_MEIPASS) & %LOCALAPPDATA%\Luma paths
│   ├── config.py                     # Dataclass schema, validation, atomic JSON persistence
│   ├── models.py                     # Shared immutable snapshots and event dataclasses
│   ├── app_controller.py             # Coordinates single worker, UI surfaces, timers, OS hooks
│   ├── core/
│   │   ├── ear.py                    # 6-point Eye Aspect Ratio (EAR) calculation
│   │   ├── blink_detector.py         # Open -> closed -> open temporal blink detector
│   │   ├── blink_state.py            # Session blink count & face-loss-paused timer
│   │   ├── reminder.py               # Independent blink threshold & cooldown engine
│   │   └── screen_break.py           # Independent 20-minute active-monitoring break timer
│   ├── vision/
│   │   ├── camera.py                 # OpenCV webcam capture (640x480@15fps, mirroring, buffer=1)
│   │   └── face_landmarker.py        # MediaPipe FaceLandmarker wrapper (reusable RGB buffer)
│   ├── workers/
│   │   └── monitoring_worker.py      # Single QThread worker with adaptive throttling (13.5 / 4 FPS)
│   ├── platform/
│   │   ├── lifecycle.py              # Windows session lock/unlock & sleep/resume native filter
│   │   └── single_instance.py        # QLocalServer/QLocalSocket single-instance guard
│   └── ui/                           # Pure PySide6 views (zero cv2/mediapipe imports)
├── models/face_landmarker.task       # MediaPipe Face Landmarker model bundle
├── packaging/                        # PyInstaller spec, icon generator, build & shortcut scripts
└── tests/                            # Automated pytest suite
```

## Development Setup

```powershell
py -3.12 -m venv .venv
.venv\Scripts\Activate.ps1
pip install -r requirements.txt
```

## Running Tests

```powershell
.venv\Scripts\python.exe -m pytest -v
```

Most UI and lifecycle tests run with `QT_QPA_PLATFORM=offscreen` and mocked camera/tray interfaces so the suite executes cleanly without requiring a physical desktop session.

## Building the Standalone Windows Release

```powershell
powershell -ExecutionPolicy Bypass -File packaging\build.ps1
```

This generates `packaging\luma.ico` and builds `dist\Luma\Luma.exe` using `packaging\luma.spec`.

To package the release ZIP and SHA-256 checksum, use `packaging\package_release.ps1`.
