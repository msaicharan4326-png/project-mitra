# Permission Setup Guide — Project Mitra

Inspired by the Freefall 3-permission guided setup, Project Mitra includes a built-in **Permissions & Setup** screen (tap the **Shield** icon in the top-right corner of the app).

Every permission has a clear, specific purpose:

## 1. Microphone (`RECORD_AUDIO`) — Required for Voice

- **Why:** Needed only when you explicitly turn Mitra **ON** to hear `"Hey Mitra"` and your voice commands.
- **Privacy:** Mitra never records audio files to disk and never uploads raw audio to external servers. When OFF, the microphone is completely released.
- **How to enable:** Tap **Grant Mic** in Mitra → select **While using the app**.

## 2. Notifications (`POST_NOTIFICATIONS`) — Required on Android 13+

- **Why:** Displays the persistent foreground service indicator while the microphone is active, complete with a one-tap **STOP** button.
- **How to enable:** Tap **Allow Notifications** in Mitra → **Allow**.

## 3. Accessibility Service (`Mitra Screen Control`) — Recommended

- **Why:** Enables voice screen actions: scrolling up/down, tapping visible UI buttons, navigating back/home/recents, entering text in non-password fields, and taking system screenshots (Android 9+).
- **Safety:** Mitra automatically blocks interaction with lock screens, password/PIN/OTP fields, and banking/UPI apps, and asks for your explicit on-screen confirmation before sensitive taps (`Send`, `Delete`, `Pay`, `Buy`, `Transfer`).
- **How to enable:**
  1. Tap **Open Accessibility** in Mitra.
  2. Find **Downloaded apps → Mitra Screen Control**.
  3. **If Android shows "Restricted setting":**
     - Open **Android Settings → Apps → Project Mitra**.
     - Tap the **three dots (⋮)** in the top-right corner.
     - Tap **Allow restricted settings** and verify with your fingerprint/PIN.
     - Return to **Accessibility → Mitra Screen Control** and toggle it **ON**.

## 4. Screen Brightness (No Special Permission Needed)

- **Privacy upgrade in v1.0.1:** Project Mitra **does not** request the privileged `WRITE_SETTINGS` permission. When you ask to change brightness, Mitra opens Android's native **Display Settings** screen so you can adjust the slider directly.

## 5. Battery Optimization Exemption — Optional

- **Why:** Prevents Android OEM battery savers (Xiaomi MIUI/HyperOS, Samsung One UI, OnePlus OxygenOS, Vivo, Oppo) from stopping the listening foreground service in the background.
- **How to enable:** Tap **Battery Settings** under Step 5 → switch Project Mitra to **Unrestricted / Don't optimize**.

## 6. Offline English & Telugu Speech Packs (Strongly Recommended)

For 100% offline wake-word and voice recognition:
- On Android 12–15+: **Settings → System → Languages → On-device speech recognition** (or **Google App → Settings → Voice → Offline speech recognition**) → download **English (India)** and **Telugu (India)**.
- For natural Telugu TTS voice output: **Settings → System → Languages → Text-to-speech output → Google Speech Services → Install voice data → Telugu (India)**.
