# AI Providers Configuration Guide — Project Mitra

Project Mitra does **not** use fake hardcoded AI responses. All core Android commands run natively offline via the built-in **Offline Command Engine**. For open-ended questions, complex multi-step requests, or natural bilingual conversation, configure any supported AI provider in **Settings → AI Brain Provider**.

API keys are stored encrypted via **Android Keystore (`EncryptedSharedPreferences`)** and are never logged, transmitted to third parties, or backed up to Google Drive.

## 1. Offline Command Engine (Default — Free, No Key Required)

- Runs 100% locally on your phone with zero network access.
- Supports English, Telugu script, and mixed Tenglish commands:
  - Open apps, adjust volume/mute, adjust brightness
  - Scroll up/down, go back, go home, recents, notifications, screenshot
  - Tap UI elements, enter text into non-password fields
  - Search Google / YouTube, tell time/date, set alarms & timers
  - Emergency stop (`"Stop listening"`, `"ఆపు"`, `"స్టాప్"`)

## 2. Google Gemini (Cloud API Key)

- **Endpoint:** `https://generativelanguage.googleapis.com` (HTTPS enforced)
- **Model:** `gemini-2.0-flash` (or any current Gemini model you prefer)
- **Setup:**
  1. Create an API key in Google AI Studio.
  2. In Mitra **Settings → AI Brain Provider**, select **Google Gemini**.
  3. Paste your API key and tap **Save Provider**.

## 3. OpenAI (Cloud API Key)

- **Endpoint:** `https://api.openai.com/v1` (HTTPS enforced)
- **Model:** `gpt-4o-mini` (or `gpt-4o`, etc.)
- **Setup:** Select **OpenAI**, enter your API key, tap **Save Provider**.

## 4. Anthropic Claude (Cloud API Key)

- **Endpoint:** `https://api.anthropic.com/v1` (HTTPS enforced)
- **Model:** `claude-3-5-haiku-latest` (or another Claude model)
- **Setup:** Select **Anthropic Claude**, enter your API key, tap **Save Provider**.

## 5. Free & Private Local Model — Ollama or LM Studio

Run a local LLM on your laptop/PC on the same Wi-Fi network as your phone:

### Using Ollama
1. Start Ollama listening on your local network:
   ```bash
   OLLAMA_HOST=0.0.0.0:11434 ollama serve
   ollama pull llama3.2
   ```
2. Find your PC's local IP address (e.g., `192.168.1.42`).
3. In Mitra **Settings → AI Brain Provider**, select **Local Model (Ollama / LM Studio)**.
4. Set **Endpoint URL** to `http://192.168.1.42:11434/v1`.
5. Set **Model ID** to `llama3.2` (or your pulled model name).
6. Leave **API Key** empty and tap **Save Provider**.

### Using LM Studio
1. Load your model in LM Studio and start the **Local Server** (default port `1234`).
2. Set **Endpoint URL** in Mitra to `http://<YOUR_PC_IP>:1234/v1`.
3. Set **Model ID** to the exact model identifier shown in LM Studio.

> **Security Note (v1.0.1):** Strict HTTPS is enforced globally in `network_security_config.xml` and `AiProviderClient.kt`. Plain HTTP is allowed **only** for loopback/emulator addresses (`localhost`, `127.0.0.1`, `10.0.2.2`). For a remote Ollama / LM Studio server on your PC, put it behind HTTPS (for example via Tailscale Serve or Caddy with local TLS).
