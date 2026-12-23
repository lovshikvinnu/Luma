# Privacy Policy

Luma is designed to run completely locally on your device—both on **Windows** (`Luma Windows v1.0.0`) and **Android** (`Luma Android v1.0.0`).

## What Luma Does With Your Camera

- **Local in-memory processing only:** Camera frames are read into memory, analyzed locally using MediaPipe Face Landmarker to extract 2D eye landmark coordinates, and immediately discarded.
- **No recordings:** Luma never saves screenshots, images, or video files from your camera.
- **No network transmission:** Luma does not connect to any cloud service, API, analytics server, or update endpoint. On Android, `INTERNET` and `ACCESS_NETWORK_STATE` permissions are explicitly removed from the manifest.
- **No accounts:** Luma requires no registration, login, or personal profile.

## Local Data Stored by Luma

- **Windows:** Stores only `config.json` (your saved preferences) and rotating diagnostic `logs\luma.log` (startup, camera status, errors; no images or personal data) under `%LOCALAPPDATA%\Luma`.
- **Android:** Stores your local monitoring and reminder preferences in private DataStore Preferences (`luma_settings`). Release builds disable diagnostic logging.

All local data stays on your device and can be cleared or deleted at any time.

## Camera & Notification Permissions

- **Windows:** Manages webcam access in **Windows Settings → Privacy & security → Camera**.
- **Android:** Manages `CAMERA` and `POST_NOTIFICATIONS` runtime permissions in Android system **App Settings**. Monitoring stops immediately if camera permission is revoked or when the screen turns off.

## Disclaimer

Luma is a personal screen-wellness utility, not a medical device. It makes no medical claims and does not diagnose, treat, or prevent any medical or ocular condition.
