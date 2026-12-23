# Installation Guide — Project Mitra

## Requirements

- Android smartphone running **Android 8.0 (API 26)** or newer (recommended: **Android 13–15+** for on-device speech recognition and modern foreground service indicators).
- USB cable (for `adb install`) or direct APK transfer.

## Option A: Install via `adb` (Recommended)

1. Enable **Developer options** and **USB debugging** on your Android phone.
2. Connect the phone to your computer and run:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Launch **Project Mitra** from your app drawer.

## Option B: Install Directly on Phone

1. Copy `app-debug.apk` to your Android phone's **Downloads** folder.
2. Tap the APK file in your Files app.
3. If prompted, allow **Install unknown apps** for your Files app.
4. Tap **Install**, then open **Project Mitra**.

> **Note (Android 13–15 Restricted Settings):** Because this APK is sideloaded rather than installed from Google Play, Android may gray out the **Accessibility Service** toggle initially. See [PERMISSIONS_GUIDE.md](PERMISSIONS_GUIDE.md) for the exact 30-second unlock step (`App info → ⋮ → Allow restricted settings`).

## Optional: Add the Quick Settings Tile

1. Swipe down twice from the top of your screen to open Quick Settings.
2. Tap the **Edit (pencil)** icon.
3. Drag **Mitra AI** into your active tiles for one-tap ON/OFF control anywhere on your phone.

## Recommended First Run

1. Open the **Shield (Permissions)** icon at the top right and grant Microphone, Notifications, and Accessibility.
2. Start with **Dry-Run Mode** enabled (tap the `LIVE ACT` pill at the top to switch to `DRY-RUN`) to safely preview how Mitra understands your English and Telugu commands before letting it control your screen.
3. Say **"Hey Mitra"** or tap **Speak Now**, or type commands into the bottom bar (typed commands work even while the microphone is OFF).
