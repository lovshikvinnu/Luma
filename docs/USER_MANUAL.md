# Luma User Manual

Welcome to **Luma**, a quiet screen-wellness companion that monitors blinking locally using your camera and reminds you gently when you haven't blinked for a while or after 20 minutes of active screen time.

> This manual covers **Luma Windows v1.0.0** desktop usage. For **Luma Android v1.0.0**, see the [README Android Quick Start](../README.md#luma-android-v100-direct-apk) and [`android/docs/ANDROID_PLATFORM_RESTRICTIONS.md`](../android/docs/ANDROID_PLATFORM_RESTRICTIONS.md).
>
> **Disclaimer:** Luma is a personal screen-wellness utility. It is not a medical device and does not diagnose, treat, or prevent eye conditions.

---

## 1. Getting Started

### Downloading and Extracting Luma

1. Download **`Luma-v1.0.0-win64.zip`** from the **[Luma Windows v1.0.0 Release](https://github.com/lovshikvinnu/Luma/releases/tag/v1.0.0)**.
2. Right-click the ZIP file and select **Extract All...** to place the `Luma` folder somewhere permanent (such as `C:\Apps\Luma` or `Documents\Luma`).
   - Do **not** run `Luma.exe` directly from inside the unextracted ZIP preview.

### Launching `Luma.exe`

1. Open the extracted `Luma` folder and double-click **`Luma.exe`**.
   - If Windows displays a **"Windows protected your PC"** SmartScreen warning because `Luma.exe` is currently unsigned, see **[Windows SmartScreen Warning](INSTALLATION.md#windows-smartscreen-warning)** for step-by-step launch instructions.
2. On first launch:
   - Luma opens its main dashboard in the **Idle** state (monitoring is not started automatically unless you enable it in **Preferences**).
   - Luma creates a personal settings folder at `%LOCALAPPDATA%\Luma` containing `config.json` and `logs\luma.log`.
   - An eye icon appears in your **Windows system tray** (near the clock in the taskbar; check the `^` overflow arrow if hidden).
3. Launching `Luma.exe` a second time while Luma is already running will not open a duplicate instance—it simply brings the existing dashboard forward.

### Webcam Permission and Availability

- Make sure Windows **Camera access** is allowed for desktop apps in **Windows Settings → Privacy & security → Camera**.
- Ensure no other application (such as a video call or Windows Camera) is exclusively holding your webcam.

### Understanding the Dashboard

- **Status badge (top right):** Shows `Idle`, `Starting...`, `Monitoring`, `Face Not Detected`, `Stopping...`, or `Error`.
- **Webcam preview (left):** Mirrored live preview with subtle green dots over detected eye landmarks. Below it sits the camera status indicator (`Camera: Disconnected`, `Connecting...`, `Active`, or `Unavailable`).
- **Total Blinks:** Valid blinks counted during the current monitoring session.
- **Time Since Last Blink:** Active, face-tracked seconds elapsed since your most recent blink. Pauses automatically when your face is not detected.
- **Eye Aspect Ratio (EAR) (Debug):** Live openness ratio (`L` / `R` and average) compared against the blink threshold (`0.21` by default).
- **Controls (bottom):** **Preferences**, **Start Monitoring**, and **Stop Monitoring**.

---

## 2. Using Luma

### Starting and Stopping Monitoring

- Click **Start Monitoring** in the dashboard (or right-click the system tray icon → **Start Monitoring**).
- Your webcam turns on and Luma begins tracking blinks locally.
- Click **Stop Monitoring** at any time to stop tracking and immediately release your webcam.

### How Blink Counts & Inactivity Work

- Luma detects a blink only when your eyes complete a natural **open → closed → open** transition within normal blink timing (`0.05 s` to `0.50 s`). Brief glitches or prolonged eye closures are ignored.
- Each valid blink increments **Total Blinks** and resets **Time Since Last Blink** back to `0.0 s`.
- If you look away or step out of camera view, **Time Since Last Blink pauses** until your face returns, preventing overdue reminders while you are away.

### How Blink Reminders Work & How They Dismiss

- When **Time Since Last Blink** reaches your configured inactivity threshold (`15.0 s` by default), a compact amber notification card appears in the bottom-right corner:
  > **Time to blink! Give your eyes a little break.**
- The notification **never steals keyboard focus**, **plays no sound**, and **never triggers a Windows toast notification**.
- **Automatic blink dismissal:** The card remains visible until Luma detects a real, complete blink—once you blink naturally, it fades out automatically.
- You can also click `×` on the card to dismiss it manually without stopping monitoring.
- Repeated reminders respect the configured **Reminder cooldown** (`30.0 s` by default).

### How the 20-Minute Screen-Break Reminder Works

- Independently of blink reminders, Luma tracks how long monitoring has been actively running.
- After **20 minutes** of accumulated active monitoring, a blue-accented break card appears:
  > **Time for a break!**
  > *You've been at your screen for 20 minutes. Look away, get up, and take a short walk. Your eyes and body deserve a little break.*
- The 20-minute timer **pauses automatically** when you stop monitoring, lock Windows (`Win+L`), or put your PC to sleep, and resumes when monitoring resumes.
- Blinking does **not** dismiss the screen-break reminder—click `×` on the card when you are ready to dismiss it.
- Each trigger resets the 20-minute interval for the next cycle.

### When Both Reminders Appear Together

- If a blink reminder and a 20-minute screen-break reminder are active at the same time, Luma stacks the screen-break card neatly above the blink reminder card so neither overlaps or hides the other.
- Blinking dismisses only the blink reminder card; the screen-break card stays visible until you dismiss it with `×`.

---

## 3. System Tray & Window Lifecycle

Understanding the difference between **closing the dashboard** and **exiting Luma** is important:

| Action | What Happens | Webcam State |
| --- | --- | --- |
| **Minimize dashboard (`_`)** | Dashboard minimizes; monitoring continues quietly in the background | Active |
| **Close dashboard (`×`)** | Dashboard **hides to the system tray** (default); monitoring continues | Active |
| **Click tray icon** | Reopens and focuses the main dashboard showing live stats | Active |
| **Tray → Stop Monitoring** | Stops monitoring without closing Luma | **Released** |
| **Tray → Exit Luma** | **Completely shuts down Luma**, stops monitoring, and closes all windows | **Released** |

- **Tray menu items:** `Open Luma`, `Show Floating Widget`, `Hide Floating Widget`, `Start Monitoring` / `Stop Monitoring`, and `Exit Luma`.
- **Windows lock & sleep:** When Windows locks (`Win+L`) or enters sleep, Luma pauses monitoring and releases your webcam immediately. After you unlock or wake your PC, Luma waits briefly for camera drivers to settle and attempts to resume monitoring (or reports `Camera: Unavailable` if the camera cannot be reopened).
- **Systems without a system tray:** If tray support is unavailable, closing the dashboard exits Luma completely so no background process is left behind.

---

## 4. Settings

Click **Preferences** in the dashboard to configure Luma. Changes are saved immediately to `%LOCALAPPDATA%\Luma\config.json` and take effect live without restarting your webcam.

### Blink Reminder Settings

- **Time without blinking before reminder:** `5.0` to `120.0` seconds (default: **`15.0 s`**). Includes quick preset buttons for `10s`, `15s`, `20s`, `30s`, `45s`, and `60s`, or type any custom value.
- **Reminder cooldown:** `10.0` to `300.0` seconds (default: **`30.0 s`**). Minimum interval between consecutive blink reminder alerts.
- **Notification method:** Floating reminder notification (dismisses on blink).

### General Preferences

- **Show temporary floating reminder notification:** Enabled by default (`true`).
- **Enable 20-minute screen-break reminder:** Enabled by default (`true`).
- **Enable permanent floating widget (optional):** Disabled by default (`false`). Optional compact always-on-top status widget.
- **Start monitoring automatically on launch:** Disabled by default (`false`).
- **Minimize to system tray when closing dashboard:** Enabled by default (`true`).
- **Sound alerts:** Disabled and unavailable.

---

## 5. Privacy

- **100% local processing:** Webcam frames are analyzed in memory on your CPU and discarded immediately.
- **No recordings or uploads:** Luma never saves photos/videos to disk and makes no network requests.
- **No accounts or analytics:** No sign-in, telemetry, or tracking databases exist.
- **Where data is stored:** Only your JSON preferences (`%LOCALAPPDATA%\Luma\config.json`) and local diagnostic logs (`%LOCALAPPDATA%\Luma\logs\luma.log`) are written on your PC.
- **OS camera control:** Windows manages hardware camera permissions and displays the system camera indicator whenever monitoring is active.

---

## 6. Troubleshooting

See the full [Troubleshooting Guide](TROUBLESHOOTING.md) for step-by-step fixes covering:
- Webcam unavailable or occupied by another app
- MediaPipe model initialization errors
- Launching or tray issues
- Resetting corrupted configuration files

---

## 7. Uninstalling Luma

1. Right-click the Luma icon in the system tray and choose **Exit Luma** (verify the webcam light is off).
2. Delete any Desktop or Start Menu shortcuts you created (`Luma.lnk`).
3. Delete the extracted Luma application folder (where `Luma.exe` lives).
4. *(Optional)* Delete `%LOCALAPPDATA%\Luma` (`C:\Users\<YourName>\AppData\Local\Luma`) if you also want to remove your saved preferences and log files.
