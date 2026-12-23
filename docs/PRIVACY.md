# Privacy Policy

Luma is designed to run completely on your local Windows computer.

## What Luma Does With Your Webcam

- **Local CPU processing only:** Camera frames are read into memory, analyzed locally by OpenCV and MediaPipe Face Landmarker to extract 2D eye landmark coordinates, and immediately discarded.
- **No recordings:** Luma never saves screenshots, images, or video files from your webcam.
- **No network transmission:** Luma does not connect to any cloud service, API, analytics server, or update endpoint.
- **No accounts:** Luma requires no registration, login, or personal profile.

## Local Files Created by Luma

Luma stores only two types of local files in `%LOCALAPPDATA%\Luma`:

1. **`config.json`** — Your saved application preferences (thresholds, cooldowns, tray/notification toggles).
2. **`logs\luma.log`** — Local rotating diagnostic logs (startup, camera status, errors; no images or personal data).

Both files remain strictly on your device and can be deleted at any time.

## Windows Camera Permissions

Windows manages access to your webcam hardware. You can review or revoke desktop app camera access at any time in **Windows Settings → Privacy & security → Camera**.

## Disclaimer

Luma is a personal screen-wellness utility, not a medical device. It makes no medical claims and does not diagnose, treat, or prevent any medical or ocular condition.
