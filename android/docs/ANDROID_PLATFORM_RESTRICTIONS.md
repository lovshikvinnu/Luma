# Android Platform Restrictions — Luma Android

This document tracks the Android OS constraints that govern Luma's camera foreground service, screen-off shutdown, Battery Saver handling, and background monitoring.

## 1. Camera Foreground Service (Android 14 / API 34+)
- Background camera monitoring must run inside a foreground service declared with `android:foregroundServiceType="camera"` and the `FOREGROUND_SERVICE_CAMERA` permission (plus runtime `CAMERA` permission and `POST_NOTIFICATIONS` on Android 13+).
- Starting a `camera` foreground service from the background is restricted by Android 14+. Attempting to auto-start it while Luma is not in the foreground (for example, on `ACTION_SCREEN_ON` / `ACTION_USER_PRESENT` after screen-off in **Continuous mode**) may be blocked by the OS (`ForegroundServiceStartNotAllowedException` / `SecurityException`).
- Luma will **not** bypass these restrictions. Actual auto-resume behavior must be verified on a physical device in M2/M3 and surfaced clearly to the user if blocked.

## 2. Screen-Off & Locked State
- Luma must never attempt camera access while the screen is off or locked.
- `ACTION_SCREEN_ON` fires while the lock screen is still visible. `ScreenStateController` therefore requires both `PowerManager.isInteractive == true` and `!KeyguardManager.isKeyguardLocked`.
- `ACTION_SCREEN_OFF` always stops monitoring and overrides the Battery Saver policy.

## 3. Battery Saver & OEM Power Management
- `PowerStateController` listens to `PowerManager.ACTION_POWER_SAVE_MODE_CHANGED` (no polling or wake locks).
- Selecting **Allow monitoring during Battery Saver** only prevents Luma itself from stopping; Android or OEM battery managers (Samsung, Xiaomi, OnePlus, etc.) may still throttle or terminate background services.

## 4. Camera Permission Revocation
- If the user revokes `CAMERA` permission in system settings, monitoring must stop immediately and explain the issue via UI/notification without repeatedly prompting.

## 5. Target SDK & Compatibility Notes (API 36 / Compile 37)
- M1 is configured with `minSdk = 26`, `compileSdk = 37`, and `targetSdk = 36`.
- Android 15 (API 35) and Android 16 (API 36) enforce edge-to-edge display by default; `LumaScreen` applies `safeDrawingPadding()` so content never overlaps status/navigation bars or display cutouts.
- Android 15+ restricts starting `camera` foreground services from `BOOT_COMPLETED` and tightens background FGS eligibility. M2/M3 will declare `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_CAMERA` + `CAMERA` + `POST_NOTIFICATIONS` (API 33+) and verify foreground-service behavior on a physical device.
