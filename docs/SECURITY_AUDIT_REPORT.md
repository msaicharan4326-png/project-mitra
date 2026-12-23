# Project Mitra — Security Audit & Play Protect Investigation Report

**Date:** 2026-12-23  
**App:** Project Mitra (`com.mitra.assistant`)  
**Hardened Version:** `1.0.1` (`versionCode 2`, `targetSdk 35` / Android 15)  
**Trigger:** Google Play Protect displayed:  
> *"App blocked to protect your device. This app can request access to sensitive data."*

---

## 1. Root Cause Analysis — Why Play Protect Flagged v1.0.0

Google Play Protect (especially **Enhanced Fraud Protection**, active in India and other regions on Android 14–15+) automatically scans sideloaded APKs installed from browsers, chat apps, or file managers. Two categories triggered this warning:

### A. Real issues we found and FIXED in `v1.0.1`
1. **Debug build & debug signing certificate (`CN=Android Debug`):**  
   `v1.0.0` was distributed as `app-debug.apk` with `android:debuggable="true"` and signed with Android's default debug keystore. It also merged two extra exported debug/test activities (`androidx.activity.ComponentActivity` and `androidx.compose.ui.tooling.PreviewActivity`, both `exported="true"`).
2. **Unused & privileged permissions:**  
   - `WAKE_LOCK` — unused anywhere in code → **removed**.
   - `ACCESS_NETWORK_STATE` — unused anywhere in code → **removed**.
   - `WRITE_SETTINGS` — privileged special permission flagged alongside Accessibility → **removed** (brightness commands now safely open Android Display Settings instead).
3. **Global cleartext HTTP enabled:**  
   `network_security_config.xml` had `<base-config cleartextTrafficPermitted="true">`. Static scanners flag this heavily → **fixed** to `<base-config cleartextTrafficPermitted="false">` (strict HTTPS everywhere; plain HTTP permitted only on loopback `localhost`, `127.0.0.1`, `10.0.2.2`). `AiProviderClient.kt` now enforces the same rule in code.
4. **Over-broad exported intent-filter (`ACTION_START_MITRA`):**  
   Because `MainActivity` is `exported="true"`, a third-party app could send `com.mitra.assistant.ACTION_START_MITRA` to launch Mitra and trigger microphone listening → **removed** from both `AndroidManifest.xml` and `MainActivity.kt` (only `ACTION_STOP_MITRA` remains exported).
5. **Over-broad Accessibility Service config:**  
   `accessibility_service_config.xml` requested `typeWindowContentChanged`, `flagRetrieveInteractiveWindows`, and `flagIncludeNotImportantViews`, even though `onAccessibilityEvent()` is intentionally empty → **tightened** to `typeWindowStateChanged` and `flagDefault|flagReportViewIds`, with `android:isAccessibilityTool="false"`.

### B. Inherent platform factor (transparent disclosure)
Even with **every** code/manifest issue fixed and a properly signed release APK, **Google Play Protect may still warn on sideloaded APKs that declare `BIND_ACCESSIBILITY_SERVICE`**.  
This is because Android banking trojans abuse Accessibility Services, so Play Protect applies extra friction to *any* unknown/sideloaded APK requesting Accessibility outside Google Play. We do **not** attempt to disguise permissions, spoof `isAccessibilityTool`, or bypass Play Protect.

---

## 2. Complete Permission Audit (`v1.0.1` Release Manifest)

| Permission | Status | Purpose | Risk / User Control |
|---|---|---|---|
| `RECORD_AUDIO` | **Kept** | Voice wake-word & command capture | Runtime permission; activated **only** when user taps ON or Quick Settings tile. Never records files to disk or uploads audio. |
| `FOREGROUND_SERVICE` | **Kept** | Keeps active listening alive reliably | Required by Android for foreground microphone services. |
| `FOREGROUND_SERVICE_MICROPHONE` | **Kept** | Android 14/15+ typed foreground service | Shows persistent OS mic indicator + notification with **STOP** button. |
| `POST_NOTIFICATIONS` | **Kept** | Displays persistent listening notification | Runtime permission (Android 13+). Transparently shows when mic is live. |
| `INTERNET` | **Kept** | Calls user-configured AI providers over HTTPS | Unused in default Offline Command Engine mode. Zero analytics/ads/telemetry. |
| `com.android.alarm.permission.SET_ALARM` | **Kept** | Delegates alarm/timer creation to Clock app | Always launches Clock UI (`EXTRA_SKIP_UI = false`) for user visibility. |
| `com.mitra.assistant.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | **Auto-merged** (`signature`) | AndroidX internal non-exported receiver guard | Standard Jetpack protection (`signature` level, private to app). |
| `WAKE_LOCK` | **REMOVED** | Was unused | Removed for least privilege. |
| `ACCESS_NETWORK_STATE` | **REMOVED** | Was unused | Removed for least privilege. |
| `WRITE_SETTINGS` | **REMOVED** | Special privileged permission | Removed; brightness commands open Android Display Settings instead. |

**Permissions NOT requested:** `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `READ_CONTACTS`, `READ_CALL_LOG`, `CALL_PHONE`, `ACCESS_FINE_LOCATION`, `CAMERA`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`, `BIND_NOTIFICATION_LISTENER_SERVICE`.

---

## 3. Code & Network Audit Findings

Static scan across all files under `app/src/main`:
- **No** `MediaRecorder`, `MediaProjection`, `SmsManager`, `ContactsContract`, `LocationManager`, `TelephonyManager`, `Camera`, `WebView`, `Runtime.exec`, `ProcessBuilder`, `DexClassLoader`, reflection (`Class.forName`), device IDs (`ANDROID_ID` / IMEI), or `Log.*` calls.
- **Audio handling:** `EnergyVadMonitor.kt` uses `AudioRecord` strictly in memory to compute RMS dB for local voice activity detection. Audio frames are immediately discarded; zero audio files are written or transmitted.
- **Network requests:** Only `AiProviderClient.kt` (OkHttp 4.12.0) performs network calls, and **only** when the user explicitly selects a non-local AI provider (Gemini, OpenAI, Claude, or custom HTTPS endpoint). Strict HTTPS enforced everywhere except loopback (`localhost`, `127.0.0.1`, `10.0.2.2`).
- **Storage & Backup:** `android:allowBackup="false"` and `data_extraction_rules.xml` exclude local files and preferences from cloud backup/transfer. API keys are encrypted via Android Keystore `MasterKey` (`AES256_GCM`) + `EncryptedSharedPreferences`.

---

## 4. Third-Party Dependency Audit (`releaseRuntimeClasspath`)

All 15 direct dependencies are official first-party libraries from JetBrains, Google AndroidX, and Square:
- `org.jetbrains.kotlin:kotlin-stdlib:2.0.21`
- `androidx.compose:compose-bom:2024.10.01` (`ui`, `ui-graphics`, `ui-tooling-preview`, `material3`, `material-icons-extended`)
- `androidx.core:core-ktx:1.13.1`
- `androidx.lifecycle:lifecycle-{runtime-ktx,runtime-compose,viewmodel-compose}:2.8.6`
- `androidx.activity:activity-compose:1.9.3`
- `androidx.navigation:navigation-compose:2.8.3`
- `org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0`
- `androidx.security:security-crypto:1.1.0-alpha06`
- `com.squareup.okhttp3:okhttp:4.12.0`

Zero ad SDKs, analytics SDKs, crash-reporting trackers, or obscure third-party AARs.

---

## 5. Microphone Activation Verification

- `MitraForegroundService` (`android:exported="false"`) can **only** start listening from:
  1. The user explicitly tapping the central **ON** button or **Speak Now** inside `MainActivity`, OR
  2. The user explicitly tapping the **Mitra AI** Quick Settings tile in the Android notification shade (`BIND_QUICK_SETTINGS_TILE`).
- External apps **cannot** trigger listening via intents (`ACTION_START_MITRA` removed).
- Submitting typed commands works even while the microphone is **OFF** and does not start the foreground microphone service.
- Stopping immediately cancels `SpeechRecognizer`, `EnergyVadMonitor`, `TextToSpeech`, and any in-flight OkHttp request.

---

## 6. Accessibility Service Scope & Exact Access

`MitraAccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`, `isAccessibilityTool="false"`) is **disabled by default** and must be manually turned on by the user in Android Settings.

**What it can access when enabled:**
- `typeWindowStateChanged` events only (does not stream `typeWindowContentChanged`).
- `rootInActiveWindow` text/content descriptions/view IDs **only at the moment the user executes a screen command** (tap, scroll, type, back, home, recents, notifications, screenshot).
- Gesture dispatch (`dispatchGesture`) strictly for scroll fallback.

**Enforced safety limits (`ScreenSecurityGuard` + `ActionSafetyPolicy`):**
- Refuses to interact when the device is locked (`KeyguardManager.isKeyguardLocked`).
- Blocks interaction with password, PIN, OTP, and CVV fields (`node.isPassword` + hint/desc/viewId checks).
- Blocks interaction on banking/UPI/authenticator/password-manager apps (by package name and screen text hints).
- Requires explicit on-screen user confirmation before sending messages, calling, deleting, or tapping sensitive labels (`Send`, `Delete`, `Pay`, `Buy`, `Transfer`, etc.).
- Never logs or transmits screen content off-device.

---

## 7. Release Signing & Build Configuration

- `isDebuggable = false` (confirmed absent in merged release manifest)
- `isMinifyEnabled = true` & `isShrinkResources = true` (R8 shrinking enabled; Tink/Crypto/OkHttp keep rules added in `app/proguard-rules.pro`)
- Signed with a dedicated **4096-bit RSA release keystore** (`PKCS12`, **APK Signature Scheme v2 + v3** verified) loaded strictly from environment variables / gitignored `keystore.properties` (never committed to source control).
- No debug/test exported activities (`PreviewActivity`, `ComponentActivity`) in the merged release manifest.
- **Verified Release Artifact (`v1.0.1`):**
  - File: `ProjectMitra-v1.0.1-release.apk` (**1,972,959 bytes / 1.9 MB**, shrunk from 18 MB debug APK)
  - APK SHA-256: `73a35b7be8ac5dd019a04b1302a131ba8a2299cc7317c9e1de01db277b493460`
  - Signer DN: `CN=Project Mitra, OU=Android Assistant, O=Project Mitra, L=Hyderabad, ST=Telangana, C=IN`
  - Signer Certificate SHA-256: `648e43d23dc033c9d709266226aaae7eba0e2ff992a9b63b273cf8f80e5c36ee`
  - Unit tests: **23/23 passed** (`0` failures, `0` errors, `0` skipped)
  - Release Lint (`lintVitalRelease`): **passed**
- **Note on keystore custody:** For future updates under the same package name on Google Play or user phones, back up your own permanent release keystore safely (never commit `.jks` or passwords to git).

---

## 8. Important Honesty & Real-Device Testing Note

- **Static audit, unit tests, manifest hardening, R8 compilation, and release signature verification** were completed in this build environment.
- **Real-device testing** (installing the signed release APK on a physical Android 15+ phone, checking Google Play Protect behavior, live microphone capture, Telugu/English speech packs, and Accessibility screen actions) could not be performed inside the remote Linux VM.
- **Never disable Google Play Protect.** If you want zero sideload friction for end users long-term, distribute Project Mitra through **Google Play** (where Play verifies the developer identity and Accessibility declaration).
