package com.mitra.assistant.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores non-secret preferences in regular SharedPreferences and API keys in
 * EncryptedSharedPreferences backed by Android Keystore.
 *
 * Privacy guarantee: if Android Keystore fails on a broken device ROM, API keys
 * are kept only in memory for the current session rather than silently written
 * in plaintext to disk.
 */
class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val securePrefs: SharedPreferences?
    val isSecureStorageAvailable: Boolean

    // Ephemeral fallback ONLY when hardware/software Keystore cannot initialize
    private val memoryOnlyKeys = mutableMapOf<String, String>()

    init {
        val created = runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                SECURE_PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrNull()
        securePrefs = created
        isSecureStorageAvailable = created != null
    }

    fun loadSettings(): MitraSettings {
        val provider = AiProviderType.fromId(prefs.getString(KEY_AI_PROVIDER, null))
        val langName = prefs.getString(KEY_PREFERRED_LANG, SpokenLanguage.AUTO.name)
        val lang = SpokenLanguage.entries.firstOrNull { it.name == langName } ?: SpokenLanguage.AUTO

        return MitraSettings(
            preferredLanguage = lang,
            wakePhrase = prefs.getString(KEY_WAKE_PHRASE, "Hey Mitra").orEmpty()
                .ifBlank { "Hey Mitra" },
            wakeMode = WakeMode.fromId(prefs.getString(KEY_WAKE_MODE, null)),
            preferOfflineRecognition = prefs.getBoolean(KEY_PREFER_OFFLINE, true),
            continuousListening = prefs.getBoolean(KEY_CONTINUOUS_LISTENING, true),
            speakResponses = prefs.getBoolean(KEY_SPEAK_RESPONSES, true),
            conciseResponses = prefs.getBoolean(KEY_CONCISE_RESPONSES, true),
            ttsSpeechRate = prefs.getFloat(KEY_TTS_RATE, 1.0f).coerceIn(0.6f, 1.8f),
            ttsPitch = prefs.getFloat(KEY_TTS_PITCH, 1.0f).coerceIn(0.7f, 1.5f),
            dryRunMode = prefs.getBoolean(KEY_DRY_RUN, false),
            requireConfirmationForSensitive = prefs.getBoolean(KEY_REQUIRE_CONFIRM, true),
            aiProvider = provider,
            aiModel = prefs.getString(KEY_AI_MODEL, provider.defaultModel).orEmpty()
                .ifBlank { provider.defaultModel },
            aiEndpoint = prefs.getString(KEY_AI_ENDPOINT, provider.defaultEndpoint).orEmpty(),
            vadThresholdDb = prefs.getFloat(KEY_VAD_THRESHOLD, -28f).coerceIn(-55f, -5f),
            selectedEnglishVoice = prefs.getString(KEY_EN_VOICE, "").orEmpty(),
            selectedTeluguVoice = prefs.getString(KEY_TE_VOICE, "").orEmpty()
        )
    }

    fun saveSettings(settings: MitraSettings) {
        prefs.edit()
            .putString(KEY_PREFERRED_LANG, settings.preferredLanguage.name)
            .putString(KEY_WAKE_PHRASE, settings.wakePhrase.trim().ifBlank { "Hey Mitra" })
            .putString(KEY_WAKE_MODE, settings.wakeMode.id)
            .putBoolean(KEY_PREFER_OFFLINE, settings.preferOfflineRecognition)
            .putBoolean(KEY_CONTINUOUS_LISTENING, settings.continuousListening)
            .putBoolean(KEY_SPEAK_RESPONSES, settings.speakResponses)
            .putBoolean(KEY_CONCISE_RESPONSES, settings.conciseResponses)
            .putFloat(KEY_TTS_RATE, settings.ttsSpeechRate.coerceIn(0.6f, 1.8f))
            .putFloat(KEY_TTS_PITCH, settings.ttsPitch.coerceIn(0.7f, 1.5f))
            .putBoolean(KEY_DRY_RUN, settings.dryRunMode)
            .putBoolean(KEY_REQUIRE_CONFIRM, settings.requireConfirmationForSensitive)
            .putString(KEY_AI_PROVIDER, settings.aiProvider.id)
            .putString(KEY_AI_MODEL, settings.aiModel.trim())
            .putString(KEY_AI_ENDPOINT, settings.aiEndpoint.trim())
            .putFloat(KEY_VAD_THRESHOLD, settings.vadThresholdDb.coerceIn(-55f, -5f))
            .putString(KEY_EN_VOICE, settings.selectedEnglishVoice)
            .putString(KEY_TE_VOICE, settings.selectedTeluguVoice)
            .apply()
    }

    fun getApiKey(provider: AiProviderType): String {
        val keyName = apiKeyPrefName(provider)
        val encrypted = securePrefs?.getString(keyName, null)
        return encrypted ?: memoryOnlyKeys[keyName].orEmpty()
    }

    fun saveApiKey(provider: AiProviderType, apiKey: String) {
        val keyName = apiKeyPrefName(provider)
        val trimmed = apiKey.trim()
        if (securePrefs != null) {
            if (trimmed.isEmpty()) {
                securePrefs.edit().remove(keyName).apply()
            } else {
                securePrefs.edit().putString(keyName, trimmed).apply()
            }
        } else {
            if (trimmed.isEmpty()) {
                memoryOnlyKeys.remove(keyName)
            } else {
                memoryOnlyKeys[keyName] = trimmed
            }
        }
    }

    fun hasApiKey(provider: AiProviderType): Boolean = getApiKey(provider).isNotBlank()

    fun clearAllApiKeys() {
        memoryOnlyKeys.clear()
        securePrefs?.edit()?.clear()?.apply()
    }

    private fun apiKeyPrefName(provider: AiProviderType): String = "api_key_${provider.id}"

    companion object {
        private const val PREFS_NAME = "mitra_settings"
        private const val SECURE_PREFS_NAME = "mitra_secure_prefs"

        private const val KEY_PREFERRED_LANG = "preferred_lang"
        private const val KEY_WAKE_PHRASE = "wake_phrase"
        private const val KEY_WAKE_MODE = "wake_mode"
        private const val KEY_PREFER_OFFLINE = "prefer_offline"
        private const val KEY_CONTINUOUS_LISTENING = "continuous_listening"
        private const val KEY_SPEAK_RESPONSES = "speak_responses"
        private const val KEY_CONCISE_RESPONSES = "concise_responses"
        private const val KEY_TTS_RATE = "tts_rate"
        private const val KEY_TTS_PITCH = "tts_pitch"
        private const val KEY_DRY_RUN = "dry_run"
        private const val KEY_REQUIRE_CONFIRM = "require_confirm"
        private const val KEY_AI_PROVIDER = "ai_provider"
        private const val KEY_AI_MODEL = "ai_model"
        private const val KEY_AI_ENDPOINT = "ai_endpoint"
        private const val KEY_VAD_THRESHOLD = "vad_threshold"
        private const val KEY_EN_VOICE = "en_voice"
        private const val KEY_TE_VOICE = "te_voice"
    }
}
