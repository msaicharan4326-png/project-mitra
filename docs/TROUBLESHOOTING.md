# Troubleshooting Guide — Project Mitra

## 1. Accessibility Toggle Is Grayed Out ("Restricted setting")

Android 13–15 restricts Accessibility for sideloaded APKs by default.
- Go to **Android Settings → Apps → Project Mitra → ⋮ (top right) → Allow restricted settings**.
- Return to **Settings → Accessibility → Mitra Screen Control** and turn it ON.

## 2. "Hey Mitra" Wake Word Doesn't Trigger Consistently

- **Download Offline Speech Packs:** Open **Google App → Settings → Voice → Offline speech recognition** and download **English (India)** and **Telugu (India)**.
- **Check Preferred Language:** Switch between **EN + TE (Auto)**, **English**, and **తెలుగు** by tapping the language pill on the main screen.
- **Try Energy VAD Mode:** In **Settings → Language & Wake Word**, switch to **Local Energy Gate + Speech** and adjust the dB threshold slider (`-35 dB` for quiet rooms, `-22 dB` for noisy environments).
- **Use Speak Now / Quick Settings Tile:** Tap **Speak Now** on the home screen to bypass the wake phrase for immediate command input.

## 3. Telugu Speech Output Sounds Robotic or Falls Back to English

- Open **Android Settings → System → Languages → Text-to-speech output**.
- Ensure **Speech Recognition and Synthesis from Google** is selected.
- Tap the gear icon → **Install voice data → Telugu (India)** and download the voice pack.
- Return to Mitra **Settings → Voice Response (TTS)** and tap **Test తెలుగు**.

## 4. Mitra Stops Listening After Turning Off the Screen

Modern Android devices aggressively kill background services on battery saver profiles.
- Set Project Mitra's battery usage to **Unrestricted**:
  - **Samsung:** Settings → Apps → Project Mitra → Battery → **Unrestricted**
  - **Xiaomi / HyperOS:** Settings → Apps → Manage apps → Project Mitra → Battery saver → **No restrictions** + enable **Autostart**
  - **OnePlus / Oppo / Realme:** Settings → Apps → Project Mitra → Battery usage → **Allow background activity**
- Note: On Android 14/15+, if you revoke microphone permission or manually force-stop the app, Android immediately terminates the foreground service as a privacy safeguard.

## 5. Brightness Command Says "Permission Required"

- Open **Mitra → Shield (Permissions) → Step 4: Modify System Settings** and enable **Allow modify system settings**.

## 6. Screenshot or Tap Fails on Banking / Payment / Login Apps

- **This is intentional.** For your security, `ScreenSecurityGuard` and Android's `FLAG_SECURE` automatically block automated tapping, typing, or screenshots on lock screens, password/PIN/OTP fields, and banking/UPI apps.

## 7. Local Ollama / LM Studio Connection Fails

- Verify both phone and PC are on the same Wi-Fi network (and guest/AP isolation is off).
- Test `http://<YOUR_PC_IP>:11434/api/tags` in your phone's browser first.
- Ensure your PC firewall allows inbound TCP traffic on port `11434` (Ollama) or `1234` (LM Studio).
- Ensure `OLLAMA_HOST=0.0.0.0:11434` is set when starting Ollama (by default Ollama only binds to `127.0.0.1`).

## 8. Microphone Busy / Audio Recognition Beep Loop

- Other apps holding the microphone (calls, voice recorders, another wake-word assistant) prevent Android's `SpeechRecognizer` from capturing audio. Close the conflicting app or tap **STOP** in Mitra's persistent notification, then turn Mitra back **ON**.

## 9. Important Note on Automated vs. Real-Device Verification

Because this project was built in a remote Linux build environment without a physical Android phone attached, the following require **real-device testing** after installation:
- Live microphone hardware capture (`SpeechRecognizer` / `AudioRecord` RMS)
- On-device Telugu & English speech pack accuracy and TTS playback
- `AccessibilityService` gestures/clicks on third-party apps
- OEM-specific battery optimization behavior on Android 15+
