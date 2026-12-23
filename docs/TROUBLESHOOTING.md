# Troubleshooting

## Webcam Unavailable or Occupied by Another App

**Symptoms:** Status reads `Error` and `Camera: Unavailable`, or Luma cannot open your camera after sleep/unlock.

- Close other apps that use the camera (Teams, Zoom, Discord, OBS, Windows Camera).
- Check **Windows Settings → Privacy & security → Camera** and confirm **Let desktop apps access your camera** is **On**.
- If you have multiple cameras, open `%LOCALAPPDATA%\Luma\config.json` and try changing `"device_index": 0` to `1` or changing `"backend": "auto"` to `"msmf"` or `"dshow"`.

## MediaPipe Model Initialization Failure

**Symptoms:** Error message mentioning `face_landmarker.task` not found or failed to initialize.

- If using the standalone ZIP, verify that `_internal\models\face_landmarker.task` exists next to `Luma.exe` (re-extract the full ZIP if `_internal\` was left behind).
- If running from source, ensure `models\face_landmarker.task` exists in the repository root.

## Application Fails to Launch

- Check the log file at `%LOCALAPPDATA%\Luma\logs\luma.log` for the exact error.
- Make sure you extracted the entire ZIP archive before running `Luma.exe` (do not run it directly inside Windows' compressed folder preview).
- If Windows SmartScreen prompts for an unsigned executable from the internet, click **More info** and verify the SHA-256 checksum matches the release before choosing to run it.
- If a previous crash left a stale instance running, open **Task Manager** and end any lingering `Luma.exe` process before launching again.

## System Tray Icon Missing or Unavailable

- Click the `^` (**Show hidden icons**) arrow near the bottom-right Windows clock—Windows often places new tray icons in the overflow area by default.
- If your environment does not support a system tray, closing the dashboard exits Luma cleanly rather than leaving it hidden.

## Missing Runtime Dependencies (Running from Source)

- Verify you are using **Python 3.12** inside `.venv` (`python --version`).
- Reinstall dependencies cleanly:
  ```powershell
  .venv\Scripts\python.exe -m pip install -r requirements.txt
  ```

## Configuration Problems

If `%LOCALAPPDATA%\Luma\config.json` was edited manually and fails validation:

1. Completely exit Luma via tray → **Exit Luma**.
2. Inspect `%LOCALAPPDATA%\Luma\logs\luma.log` for the validation error, or rename/delete `%LOCALAPPDATA%\Luma\config.json`.
3. Relaunch Luma to regenerate a clean `config.json` with valid defaults.

## Completely Exiting and Restarting Luma

1. Right-click the **Luma** icon in the Windows system tray.
2. Click **Exit Luma** (remember: clicking `×` on the dashboard hides Luma to the tray rather than exiting).
3. Wait 1–2 seconds for the webcam indicator light to turn off, then launch `Luma.exe` again.
