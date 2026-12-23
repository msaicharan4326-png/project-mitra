# Project Mitra v1.0.1 — Final Play Protect & APK Binary Security Report

**Inspection Date:** 2026-12-23  
**Inspected Binary:** `ProjectMitra-v1.0.1-release.apk` (`1,972,959` bytes)  
**SHA-256 (verified identical in upload and build output):**  
`73a35b7be8ac5dd019a04b1302a131ba8a2299cc7317c9e1de01db277b493460`  
**Package:** `com.mitra.assistant` | `versionCode 2` | `versionName 1.0.1` | `compileSdk 35` | `targetSdk 35` (Android 15)  
**Tools Used:** `aapt2` (build-tools 35.0.0), `apksigner` (build-tools 35.0.0), `dexdump`, `unzip`, Python DEX string/URL extraction, and source-code cross-audit.

> **Important Scope Statement:** Static and binary inspection found **no malware, spyware, hidden uploaders, or covert recording** in this APK. However, this report **does not** claim runtime safety on a physical Android device or guaranteed Google Play Protect clearance — live runtime testing on real hardware and Play review were not performed in this Linux VM.

---

## 1. Why Google Play Protect Flags `ProjectMitra-v1.0.1-release.apk`

Even after removing debug signing, unused permissions, and cleartext HTTP, Play Protect can still display *"App blocked to protect your device. This app can request access to sensitive data"* because of **three legitimate platform triggers** acting together:

1. **Sideloading + `BIND_ACCESSIBILITY_SERVICE` (Primary Trigger, especially in India):**  
   Google Play Protect's **Enhanced Fraud Protection** (actively enforced in India on Android 14–15+) automatically blocks APKs installed from browsers, messaging apps, or file managers when they request high-risk capabilities — specifically `BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, `READ_SMS`, or `RECEIVE_SMS`. This happens **regardless** of benign code because banking trojans abuse Accessibility.
2. **Self-signed / unknown developer certificate (`CN=Project Mitra`):**  
   The APK is signed with a newly generated self-signed 4096-bit RSA key with zero Play reputation or SourceStamp (`Verified for SourceStamp: false`).
3. **High-sensitivity permission combination:**  
   `BIND_ACCESSIBILITY_SERVICE` + `RECORD_AUDIO` + `FOREGROUND_SERVICE_MICROPHONE` + `INTERNET` in an unverified sideloaded APK matches generic heuristic risk profiles.

Changing the app name, package name, or certificate will **not** legitimately resolve Enhanced Fraud Protection and should never be done to evade Play Protect.

---

## 2. Accessibility Service Configuration & Implementation Audit

Decoded directly from compiled APK resource `res/-N.xml` (`xml/accessibility_service_config`) and `AndroidManifest.xml`:

| Field | Compiled Value | Assessment |
|---|---|---|
| `android:permission` | `android.permission.BIND_ACCESSIBILITY_SERVICE` | Correct — only Android system can bind. |
| `accessibilityEventTypes` | `0x00000020` (`typeWindowStateChanged`) | Minimal — does **not** stream `typeWindowContentChanged`. |
| `accessibilityFeedbackType` | `0x00000010` (`feedbackGeneric`) | Standard. |
| `accessibilityFlags` | `0x00000011` (`flagDefault \| flagReportViewIds`) | Minimal — no `flagIncludeNotImportantViews` or `flagRetrieveInteractiveWindows`. |
| `canRetrieveWindowContent` | `true` | Required for tap/type/scroll actions on user command. |
| `canPerformGestures` | `true` | Used solely for scroll swipe fallback (`dispatchGesture`). |
| `isAccessibilityTool` | `false` | Accurate and transparent (does not spoof disability-tool status). |
| `notificationTimeout` | `250` ms | Reasonable throttling. |

### Exact Behavior in Code (`MitraAccessibilityService.kt` + `ScreenSecurityGuard.kt`)
- `onAccessibilityEvent(event)` (`MitraAccessibilityService.kt:41-43`) is **completely empty** — no background event capture, logging, or monitoring.
- `rootInActiveWindow` is read in only three on-command methods: `scroll()` (line 101), `tapElementByText()` (line 149), and `enterText()` (line 184).
- **Verified protections:**
  - `tapElementByText()` checks `isDeviceLocked()`, `isProtectedPackage()`, and `hasProtectedScreenText()`.
  - `enterText()` checks `isDeviceLocked()`, `isProtectedPackage()`, and `isPasswordNode()` (`node.isPassword` plus hint/desc/viewId checks).
  - `scroll()` checks `isDeviceLocked()` and `isProtectedPackage()`.
- **Minor real findings (defense-in-depth improvements for v1.0.2):**
  1. `enterText()` does **not** call `hasProtectedScreenText()` (if an unrecognized app used a custom non-password field on an OTP/PIN screen, that extra screen-level check would add protection).
  2. `scroll()` does **not** call `hasProtectedScreenText()`.
  3. `ActionSafetyPolicy.evaluate()` lets the user toggle `requireConfirmationForSensitive` off for `SendMessage` and `MakeCall` (though `PaymentAction` is always `BLOCKED` and `DeleteAction` always requires confirmation).

---

## 3. Screen Content Collection / Transmission Check

- **Evidence:** Zero network calls exist inside `accessibility/` (`MitraAccessibilityService.kt`, `ScreenSecurityGuard.kt`, `ActionExecutor.kt`).
- `ConversationRepository.kt` writes only user/assistant command text (bounded to 80 items) to internal app-private `filesDir/mitra_history.json`.
- Decoded `backup_rules.xml` (`res/Qq.xml`) and `data_extraction_rules.xml` (`res/4j.xml`) confirm `sharedpref` and `file` domains are excluded from cloud backup, and `mitra_secure_prefs.xml` is excluded from device transfer (`android:allowBackup="false"` in `AndroidManifest.xml`).
- **Conclusion:** No screen content is collected in the background, cached to disk, or transmitted over the network.

---

## 4. Microphone Recording & Explicit Activation Audit

- **All entry points to `MitraForegroundService.start()` / `triggerDirectCommand()`:**
  - `MainActivity.kt:43` — only inside permission callback immediately after user tapped ON / Speak Now (`startAfterMicGrant = true`).
  - `MainActivity.kt:73` — user tapping **Speak Now** button in UI.
  - `MainActivity.kt:184` — user tapping central **ON** button in UI.
  - `MitraTileService.kt:25` — user explicitly tapping the system Quick Settings tile (`BIND_QUICK_SETTINGS_TILE`).
- `MitraForegroundService` is **`android:exported="false"`** with `foregroundServiceType="0x00000080"` (`microphone`).
- `ACTION_START_MITRA` is **absent** from the compiled `AndroidManifest.xml` (only `ACTION_STOP_MITRA` is exported).
- `EnergyVadMonitor.kt:64` (`AudioRecord.startRecording()`) reads PCM frames strictly in memory to compute RMS dB for local voice-activity gating — zero audio files written or uploaded.
- **Two honest real caveats found:**
  1. **`START_STICKY` null-intent restart (`MitraForegroundService.kt:97`):** `onStartCommand` handles `ACTION_START, null ->` and returns `START_STICKY`. If Android kills and restarts the service process with a `null` intent while Mitra was ON, the code attempts to restart listening (Android 14/15 generally restricts background mic FGS restarts, and switching `null` to `stopSelf()` + `START_NOT_STICKY` would make explicit-only activation airtight).
  2. **System `SpeechRecognizer` cloud fallback (`MitraVoiceEngine.kt`):** If a device does not support `createOnDeviceSpeechRecognizer` (or lacks offline English/Telugu packs), Android falls back to the system's configured `RecognitionService` (e.g., Google Speech Services), which may process speech in the cloud under the OS provider's policy.

---

## 5. Every Network Request, URL & AI API Integration

Extracted directly from compiled `classes.dex` (15 total unique URLs; filtered to app/runtime endpoints below):

| URL in `classes.dex` | Purpose | Transport Rule |
|---|---|---|
| `https://generativelanguage.googleapis.com` | Google Gemini API (only if user selects Gemini + enters key) | HTTPS enforced |
| `https://api.openai.com/v1` | OpenAI API (only if user selects OpenAI + enters key) | HTTPS enforced |
| `https://api.anthropic.com/v1` | Anthropic Claude API (only if user selects Claude + enters key) | HTTPS enforced |
| `http://127.0.0.1:11434/v1` | Default local Ollama/LM Studio endpoint | Loopback only |
| `http://localhost`, `http://127.0.0.1`, `http://10.0.2.2` | Allowed loopback HTTP prefixes in `AiProviderClient.kt` & `network_security_config.xml` | Loopback only |
| `https://www.google.com/search?q=` | Browser search fallback (`ACTION_VIEW`) | HTTPS |
| `https://www.youtube.com/results?search_query=` | YouTube search (`ACTION_VIEW`) | HTTPS |
| `https://cloud.google.com/kms/...`, `https://youtrack.jetbrains.com/...` | Library strings (Google Tink / Kotlin stdlib), never called | Unused |

Decoded `res/8G.xml` (`network_security_config`) confirms:
- `<base-config cleartextTrafficPermitted="false">` (system CAs only)
- `<domain-config cleartextTrafficPermitted="true">` restricted strictly to `localhost`, `127.0.0.1`, `10.0.2.2` (`includeSubdomains=false`).

No analytics, telemetry, ads, crash reporting, or background network calls were found.

---

## 6. Permissions & Bundled Library Audit (Binary Evidence)

### Manifest Permissions (`aapt2 dump badging`)
- `android.permission.RECORD_AUDIO` — required for voice input.
- `android.permission.FOREGROUND_SERVICE` + `android.permission.FOREGROUND_SERVICE_MICROPHONE` — required for Android 14/15+ mic indicator.
- `android.permission.POST_NOTIFICATIONS` — required for persistent listening notification + STOP button.
- `android.permission.INTERNET` — used only when user configures an AI provider.
- `com.android.alarm.permission.SET_ALARM` — delegates alarms/timers visibly to Clock app.
- `com.mitra.assistant.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` — auto-merged `signature`-level AndroidX guard.

**Confirmed absent from manifest:** `WRITE_SETTINGS`, `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `READ_CONTACTS`, `READ_CALL_LOG`, `CALL_PHONE`, `ACCESS_FINE_LOCATION`, `CAMERA`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `REQUEST_INSTALL_PACKAGES`, `BIND_NOTIFICATION_LISTENER_SERVICE`.

### False-Positive DEX Strings Investigated & Explained
- `WRITE_SETTINGS`, `WAKE_LOCK` in `classes.dex` → **only** inside UI disclosure text (`"Mitra does NOT request WRITE_SETTINGS, WAKE_LOCK, ..."`) and Telugu Display Settings prompt.
- `amplitude` in `classes.dex` → **only** inside the description string of `ENERGY_VAD` mode (`"AudioRecord amplitude/VAD check"`), **not** Amplitude Analytics.
- `getDeviceId` in `classes.dex` (`dexdump -d`) → **only two calls**, both `android/view/MotionEvent;.getDeviceId:()I` (standard Compose touch/input handling), **not** `TelephonyManager.getDeviceId()` (IMEI).
- Zero references to `TelephonyManager`, `MediaRecorder`, `SmsManager`, `ContactsContract`, `LocationManager`, `MediaProjection`, `Runtime;->exec`, `ProcessBuilder`, `DexClassLoader`, `admob`, `firebase`, `mixpanel`, `sentry`, or `facebook`.

### Bundled Libraries & Minor Cleanup Notes
- Native libraries: **only** `libandroidx.graphics.path.so` (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) from Jetpack Compose Graphics.
- All `META-INF/*.version` entries are official `androidx.*` and `kotlinx_coroutines_*` libraries.
- **Minor unused/alpha dependency findings (no security malice):**
  1. `androidx.compose.ui:ui-tooling-preview:1.7.5` is packaged in release even though no runtime preview UI is used — can be changed to `debugImplementation` in a future cleanup.
  2. `androidx.security:security-crypto:1.1.0-alpha06` is an alpha (and now upstream-deprecated) Jetpack artifact; migrating to direct Android Keystore + Tink or Encrypted DataStore is recommended long-term.
  3. `androidx.profileinstaller.ProfileInstallReceiver` is auto-merged as `exported="true"` with `android:permission="android.permission.DUMP"` (standard Jetpack receiver; blocked for regular third-party apps).

---

## 7. APK Signature Integrity & Configuration (`apksigner`)

- **Verification:** `Verifies` (valid, untampered archive)
- **APK Signature Scheme v1 (JAR):** `false`
- **APK Signature Scheme v2:** `true`
- **APK Signature Scheme v3:** `true`
- **Number of signers:** `1`
- **Certificate DN:** `CN=Project Mitra, OU=Android Assistant, O=Project Mitra, L=Hyderabad, ST=Telangana, C=IN`
- **Key:** RSA **4096-bit**
- **Certificate SHA-256:** `648e43d23dc033c9d709266226aaae7eba0e2ff992a9b63b273cf8f80e5c36ee`
- **Public Key SHA-256:** `fb2cf30de78a1e684aa0a5b993a41023df702f2bde6b01006e4173530756a5ae`
- **SourceStamp:** `false` (expected for self-signed non-Play APKs)
- **Debuggable flag:** **Absent** (`false`)
- **R8 Minification:** Enabled (`R8 8.5.35`, `min_api: 26`)

---

## 8. Legitimate Distribution & Verification Options (Without Disabling Play Protect)

Do **not** disable Google Play Protect, rename the package to evade detection, or spoof `isAccessibilityTool`. Use these legitimate channels:

1. **Google Play Internal / Closed Testing (Recommended for testing with real users):**
   - Publish via Google Play Console with **Play App Signing** (adds trusted signing + SourceStamp).
   - Submit the official **Accessibility API declaration** explaining Project Mitra's user-triggered voice control clearly (note: Play enforces strict policy review on Accessibility apps; non-disability assistants must qualify under permitted use cases and disclose prominently).
2. **Developer Appeal / False-Positive Submission:**
   - If you distribute legitimately outside Play, submit the exact signed APK and source/privacy policy link via Google Play Protect's official **App Appeal / Security Review** form so Play Protect can inspect and classify the signed binary by SHA-256/certificate.
3. **Android Developer Verification / Consistent Release Key:**
   - Keep one permanent, securely backed-up release keystore across versions (never commit `.jks` or passwords to GitHub) so reputation builds cleanly over time.
4. **Optional "Lite" Build Variant (Zero Accessibility Warning):**
   - Offer a separate build flavor **without** `BIND_ACCESSIBILITY_SERVICE` (still handles voice commands, app launching, volume, Google/YouTube search, time, alarms, timers, and AI chat via Android intents) for users who prefer not to sideload Accessibility apps.
5. **Direct Local Developer Testing (`adb install`):**
   - Installing your own locally built APK via USB debugging (`adb install`) bypasses browser/chat-app sideload Enhanced Fraud Protection triggers without disabling Play Protect globally.
