# Project Mitra — Android JARVIS AI Assistant

**Project Mitra** is a native Kotlin + Jetpack Compose Android personal voice assistant inspired by the Freefall desktop assistant workflow and the JARVIS concept, redesigned specifically for modern Android smartphones (Android 8.0 through Android 15+).

## Key Features

- **Bilingual Voice Control (English + Telugu + Mixed Tenglish)**
  - Natural English commands (`"Open YouTube"`, `"Increase volume"`, `"Scroll down"`, `"Go back"`, `"Search Google for artificial intelligence"`)
  - Natural Telugu & mixed commands (`"YouTube ఓపెన్ చెయ్"`, `"Volume పెంచు"`, `"Brightness తగ్గించు"`, `"కిందికి స్క్రోల్ చెయ్"`, `"వెనక్కి వెళ్ళు"`, `"Google లో AI గురించి సెర్చ్ చెయ్"`)
- **Explicit ON/OFF Listening & Emergency Stop**
  - Prominent central **ON/OFF** button inside the animated circular visualizer
  - Android 14/15-compliant `microphone` Foreground Service with a persistent notification and instant **STOP** action button
  - Quick Settings Tile (`Mitra AI`) & app icon shortcuts (`Start Mitra` / `Stop Mitra`)
  - Voice emergency stop phrases (`"Stop listening"`, `"Emergency stop"`, `"ఆపు"`, `"స్టాప్"`)
- **Offline-First Wake-Word & Command Engine**
  - Wake phrase: **`Hey Mitra`** (English, Telugu script, Tenglish, or customizable)
  - Supports **Offline Speech Wake-Word** (`SpeechRecognizer` with `createOnDeviceSpeechRecognizer` on Android 12+ and `EXTRA_PREFER_OFFLINE`) and **Local Energy Gate (VAD)** via `AudioRecord` RMS amplitude analysis
  - Deterministic offline bilingual intent parser handles device actions instantaneously with **zero data leaving your phone**
- **Permitted Android Screen Control (Accessibility Service)**
  - Scroll up/down (native action with smooth gesture fallback)
  - Tap accessible UI elements by text/content description
  - Enter text into non-password input fields
  - Navigate back, home, recents, notifications, and system screenshots (Android 9+, respects `FLAG_SECURE`)
- **Configurable AI Brain (No Fake Responses)**
  - **Offline Command Engine** (default, free, 100% private)
  - **Google Gemini**, **OpenAI**, **Anthropic Claude** (API keys encrypted via Android Keystore `EncryptedSharedPreferences`)
  - **Local Ollama / LM Studio** (OpenAI-compatible LAN server, free and private)
- **Privacy & Safety First (Inspired by Freefall "Stay in Control")**
  - **Dry-Run Mode**: previews exact actions without clicking, typing, or changing system state
  - **Confirmation Gate**: always asks before sending messages, calling, deleting content, or tapping sensitive buttons (`Send`, `Delete`, `Pay`, `Buy`, `Transfer`)
  - **Hard Security Blocks**: never bypasses lock screens, enters passwords/PIN/OTP, or executes payments/UPI transfers
  - Cloud backups disabled (`android:allowBackup="false"`) and strict HTTPS enforced for all cloud AI providers

## Documentation

- [Installation Instructions](docs/INSTALLATION.md)
- [Permission Setup Guide](docs/PERMISSIONS_GUIDE.md)
- [AI Providers Configuration](docs/AI_PROVIDERS_SETUP.md)
- [Troubleshooting Guide](docs/TROUBLESHOOTING.md)

## Project Structure

- `app/src/main/java/com/mitra/assistant/data/` — Models, `SettingsRepository` (Keystore encryption), `ConversationRepository`, `RuntimeState`
- `app/src/main/java/com/mitra/assistant/voice/` — `MitraForegroundService`, `MitraVoiceEngine`, `EnergyVadMonitor`, `WakeWordMatcher`, `MitraTtsManager`
- `app/src/main/java/com/mitra/assistant/ai/` — `LanguageDetector`, `LocalIntentParser`, `ActionSafetyPolicy`, `AiProviderClient`, `AiBrain`
- `app/src/main/java/com/mitra/assistant/accessibility/` — `MitraAccessibilityService`, `ScreenSecurityGuard`, `ActionExecutor`
- `app/src/main/java/com/mitra/assistant/shortcuts/` — `MitraTileService` (Quick Settings Tile)
- `app/src/main/java/com/mitra/assistant/ui/` — Dark JARVIS Compose theme, animated circular visualizer, waveform, Home, Settings, Permissions screens
- `app/src/test/java/com/mitra/assistant/` — Unit tests for wake word, language detection, bilingual intent parsing, safety policy, and AI response parsing

## Build From Source

```bash
./gradlew testDebugUnitTest assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`
