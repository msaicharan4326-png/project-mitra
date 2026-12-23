package com.mitra.assistant.data

import java.util.UUID

/**
 * High-level runtime status of the Project Mitra assistant engine.
 */
enum class AssistantPhase {
    OFF,
    STARTING,
    WAKE_WORD_LISTENING,
    COMMAND_LISTENING,
    PROCESSING,
    AWAITING_CONFIRMATION,
    SPEAKING,
    ERROR
}

enum class SpokenLanguage(val code: String, val displayName: String, val nativeName: String) {
    AUTO("auto", "Auto (EN + TE)", "Auto"),
    ENGLISH("en-IN", "English", "English"),
    TELUGU("te-IN", "Telugu", "తెలుగు"),
    MIXED("en-IN", "Mixed (EN + TE)", "EN + తెలుగు")
}

enum class AiProviderType(
    val id: String,
    val displayName: String,
    val requiresApiKey: Boolean,
    val defaultModel: String,
    val defaultEndpoint: String,
    val description: String
) {
    LOCAL_RULE_ENGINE(
        id = "local_rules",
        displayName = "Offline Command Engine (Free)",
        requiresApiKey = false,
        defaultModel = "on-device-bilingual-v1",
        defaultEndpoint = "",
        description = "100% offline English, Telugu & Tenglish command parser. Zero data leaves your phone."
    ),
    GEMINI(
        id = "gemini",
        displayName = "Google Gemini",
        requiresApiKey = true,
        defaultModel = "gemini-2.0-flash",
        defaultEndpoint = "https://generativelanguage.googleapis.com",
        description = "Cloud AI using your personal Gemini API key (stored encrypted in Android Keystore)."
    ),
    OPENAI(
        id = "openai",
        displayName = "OpenAI",
        requiresApiKey = true,
        defaultModel = "gpt-4o-mini",
        defaultEndpoint = "https://api.openai.com/v1",
        description = "Cloud AI using your personal OpenAI API key."
    ),
    CLAUDE(
        id = "claude",
        displayName = "Anthropic Claude",
        requiresApiKey = true,
        defaultModel = "claude-3-5-haiku-latest",
        defaultEndpoint = "https://api.anthropic.com/v1",
        description = "Cloud AI using your personal Anthropic API key."
    ),
    OLLAMA_LOCAL(
        id = "ollama",
        displayName = "Local Model (Ollama / LM Studio)",
        requiresApiKey = false,
        defaultModel = "llama3.2",
        defaultEndpoint = "http://192.168.1.100:11434/v1",
        description = "OpenAI-compatible local server on your Wi-Fi or PC. Private and free."
    );

    companion object {
        fun fromId(id: String?): AiProviderType =
            entries.firstOrNull { it.id == id } ?: LOCAL_RULE_ENGINE
    }
}

enum class WakeMode(val id: String, val displayName: String, val description: String) {
    SPEECH_OFFLINE(
        id = "speech_offline",
        displayName = "Offline Speech Wake-Word",
        description = "Uses Android on-device SpeechRecognizer (preferred offline) to listen for 'Hey Mitra'."
    ),
    ENERGY_VAD(
        id = "energy_vad",
        displayName = "Local Energy Gate + Speech",
        description = "Uses local AudioRecord amplitude/VAD check first before activating speech recognition."
    );

    companion object {
        fun fromId(id: String?): WakeMode =
            entries.firstOrNull { it.id == id } ?: SPEECH_OFFLINE
    }
}

enum class SafetyLevel {
    SAFE,
    REQUIRES_CONFIRMATION,
    BLOCKED
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

data class ConversationEntry(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val language: SpokenLanguage = SpokenLanguage.ENGLISH,
    val timestampMs: Long = System.currentTimeMillis(),
    val actionSummary: String? = null,
    val isDryRun: Boolean = false,
    val isError: Boolean = false
)

/**
 * Structured representation of an executable Android or conversational command.
 */
sealed class CommandIntent {
    data class OpenApp(val appName: String) : CommandIntent()
    data class AdjustVolume(val direction: Direction, val steps: Int = 2) : CommandIntent()
    data class SetMute(val muted: Boolean) : CommandIntent()
    data class AdjustBrightness(val direction: Direction, val delta: Int = 35) : CommandIntent()
    data class Scroll(val direction: ScrollDirection) : CommandIntent()
    data object NavigateBack : CommandIntent()
    data object NavigateHome : CommandIntent()
    data object OpenRecents : CommandIntent()
    data object OpenNotifications : CommandIntent()
    data object TakeScreenshot : CommandIntent()
    data class TapElement(val targetText: String) : CommandIntent()
    data class EnterText(val text: String, val targetHint: String? = null) : CommandIntent()
    data class SearchWeb(val query: String, val engine: SearchEngine = SearchEngine.GOOGLE) : CommandIntent()
    data class TellTime(val includeDate: Boolean = false) : CommandIntent()
    data class SetAlarm(val hour: Int, val minute: Int, val label: String? = null) : CommandIntent()
    data class SetTimer(val seconds: Int, val label: String? = null) : CommandIntent()
    data class SendMessage(val appName: String?, val recipient: String?, val body: String) : CommandIntent()
    data class MakeCall(val target: String) : CommandIntent()
    data class DeleteAction(val description: String) : CommandIntent()
    data class PaymentAction(val description: String) : CommandIntent()
    data object StopListening : CommandIntent()
    data class ReplyOnly(val spokenResponse: String, val actionNote: String? = null) : CommandIntent()
    data class Unclear(val reason: String, val originalText: String) : CommandIntent()
    data class AskAiProvider(val prompt: String) : CommandIntent()
}

enum class Direction { UP, DOWN }
enum class ScrollDirection { UP, DOWN }
enum class SearchEngine { GOOGLE, YOUTUBE }

data class PendingConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val actionLabel: String,
    val intent: CommandIntent,
    val language: SpokenLanguage,
    val rawUtterance: String
)

data class ActionExecutionResult(
    val success: Boolean,
    val spokenMessage: String,
    val uiSummary: String,
    val isDryRun: Boolean = false,
    val needsPermission: String? = null
)

data class MitraSettings(
    val preferredLanguage: SpokenLanguage = SpokenLanguage.AUTO,
    val wakePhrase: String = "Hey Mitra",
    val wakeMode: WakeMode = WakeMode.SPEECH_OFFLINE,
    val preferOfflineRecognition: Boolean = true,
    val continuousListening: Boolean = true,
    val speakResponses: Boolean = true,
    val conciseResponses: Boolean = true,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val dryRunMode: Boolean = false,
    val requireConfirmationForSensitive: Boolean = true,
    val aiProvider: AiProviderType = AiProviderType.LOCAL_RULE_ENGINE,
    val aiModel: String = AiProviderType.LOCAL_RULE_ENGINE.defaultModel,
    val aiEndpoint: String = AiProviderType.LOCAL_RULE_ENGINE.defaultEndpoint,
    val vadThresholdDb: Float = -28f,
    val selectedEnglishVoice: String = "",
    val selectedTeluguVoice: String = ""
)

data class PermissionSnapshot(
    val microphoneGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val writeSettingsGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val onDeviceRecognizerAvailable: Boolean = false
)

data class MitraUiState(
    val isRunning: Boolean = false,
    val phase: AssistantPhase = AssistantPhase.OFF,
    val micActive: Boolean = false,
    val audioLevel: Float = 0f,
    val detectedLanguage: SpokenLanguage = SpokenLanguage.ENGLISH,
    val partialTranscript: String = "",
    val statusText: String = "Mitra is OFF",
    val lastError: String? = null,
    val pendingConfirmation: PendingConfirmation? = null,
    val history: List<ConversationEntry> = emptyList(),
    val settings: MitraSettings = MitraSettings(),
    val permissions: PermissionSnapshot = PermissionSnapshot(),
    val activeProviderHasKey: Boolean = false,
    val secureStorageAvailable: Boolean = true
)
