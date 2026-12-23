package com.mitra.assistant.ai

import com.mitra.assistant.data.AiProviderType
import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.MitraSettings
import com.mitra.assistant.data.SpokenLanguage

data class BrainDecision(
    val detectedLanguage: SpokenLanguage,
    val intent: CommandIntent,
    val providerUsed: AiProviderType,
    val aiReplyOverride: String? = null
)

/**
 * Orchestrates speech understanding:
 * 1. Detect language (English / Telugu / Mixed)
 * 2. Parse deterministically via [LocalIntentParser] (fast, 100% offline, zero leaks)
 * 3. If open-ended and a real AI provider is configured, call [AiProviderClient]
 * 4. Never fabricate fake AI responses when no model is configured.
 */
class AiBrain(
    private val providerClient: AiProviderClient = AiProviderClient()
) {

    fun cancelInFlight() {
        providerClient.cancelActiveRequest()
    }

    suspend fun understand(
        utterance: String,
        settings: MitraSettings,
        apiKey: String
    ): BrainDecision {
        val detectedLang = LanguageDetector.detect(utterance, settings.preferredLanguage)
        val localIntent = LocalIntentParser.parse(utterance)

        if (localIntent !is CommandIntent.AskAiProvider) {
            return BrainDecision(
                detectedLanguage = detectedLang,
                intent = localIntent,
                providerUsed = AiProviderType.LOCAL_RULE_ENGINE
            )
        }

        // Open-ended command: use configured AI provider if available
        if (settings.aiProvider == AiProviderType.LOCAL_RULE_ENGINE) {
            val reply = if (detectedLang == SpokenLanguage.TELUGU) {
                "ఆఫ్‌లైన్ కమాండ్ మోడ్‌లో నేను యాప్‌లు ఓపెన్ చేయడం, వాల్యూమ్, బ్రైట్‌నెస్, స్క్రోల్, సెర్చ్ మరియు అలారం వంటి కమాండ్స్ చేయగలను. సాధారణ ప్రశ్నల కోసం Settings లో AI Provider (Gemini, OpenAI, Claude లేదా Ollama) సెట్ చేయండి."
            } else {
                "In offline command mode I handle phone actions like opening apps, volume, brightness, scrolling, search, time, and alarms. Configure Gemini, OpenAI, Claude, or local Ollama in Settings for open-ended questions."
            }
            return BrainDecision(
                detectedLanguage = detectedLang,
                intent = CommandIntent.ReplyOnly(reply, "No AI model configured"),
                providerUsed = AiProviderType.LOCAL_RULE_ENGINE
            )
        }

        if (settings.aiProvider.requiresApiKey && apiKey.isBlank()) {
            val reply = if (detectedLang == SpokenLanguage.TELUGU) {
                "${settings.aiProvider.displayName} API కీ సెట్ చేయలేదు. దయచేసి Settings లో మీ కీ నమోదు చేయండి."
            } else {
                "${settings.aiProvider.displayName} requires an API key. Please add your key in Settings."
            }
            return BrainDecision(
                detectedLanguage = detectedLang,
                intent = CommandIntent.ReplyOnly(reply, "API key missing"),
                providerUsed = settings.aiProvider
            )
        }

        val result = providerClient.processWithProvider(
            provider = settings.aiProvider,
            model = settings.aiModel,
            endpoint = settings.aiEndpoint,
            apiKey = apiKey,
            userText = utterance,
            languageHint = detectedLang.displayName
        )

        return result.fold(
            onSuccess = { response ->
                BrainDecision(
                    detectedLanguage = detectedLang,
                    intent = response.intent,
                    providerUsed = settings.aiProvider,
                    aiReplyOverride = response.replyText
                )
            },
            onFailure = { error ->
                val msg = error.message ?: "Unable to reach AI provider."
                BrainDecision(
                    detectedLanguage = detectedLang,
                    intent = CommandIntent.ReplyOnly(
                        spokenResponse = if (detectedLang == SpokenLanguage.TELUGU) {
                            "AI ప్రొవైడర్‌తో కనెక్ట్ కాలేదు: $msg"
                        } else {
                            "Could not reach ${settings.aiProvider.displayName}: $msg"
                        },
                        actionNote = "AI provider error"
                    ),
                    providerUsed = settings.aiProvider
                )
            }
        )
    }
}
