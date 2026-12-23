package com.mitra.assistant.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.mitra.assistant.accessibility.MitraAccessibilityService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared in-process reactive state bus connecting MainActivity,
 * MitraForegroundService, MitraAccessibilityService, and MitraTileService.
 */
object RuntimeState {

    private val _uiState = MutableStateFlow(MitraUiState())
    val uiState: StateFlow<MitraUiState> = _uiState.asStateFlow()

    @Volatile
    private var settingsRepo: SettingsRepository? = null

    @Volatile
    private var conversationRepo: ConversationRepository? = null

    fun init(context: Context) {
        if (settingsRepo == null) {
            settingsRepo = SettingsRepository(context.applicationContext)
        }
        if (conversationRepo == null) {
            conversationRepo = ConversationRepository(context.applicationContext)
        }
        val repo = settingsRepo!!
        val settings = repo.loadSettings()
        val history = conversationRepo?.load().orEmpty()
        _uiState.update {
            it.copy(
                settings = settings,
                history = history,
                activeProviderHasKey = repo.hasApiKey(settings.aiProvider),
                secureStorageAvailable = repo.isSecureStorageAvailable
            )
        }
        refreshPermissions(context)
    }

    fun getSettingsRepo(context: Context): SettingsRepository {
        if (settingsRepo == null) {
            init(context)
        }
        return settingsRepo!!
    }

    fun refreshPermissions(context: Context) {
        val appContext = context.applicationContext
        val mic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val accessibility = MitraAccessibilityService.isEnabled(appContext)
        val writeSettings = Settings.System.canWrite(appContext)
        val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryIgnored = pm?.isIgnoringBatteryOptimizations(appContext.packageName) ?: false
        val onDeviceRecognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext) }
                .getOrDefault(false)
        } else {
            false
        }

        _uiState.update {
            it.copy(
                permissions = PermissionSnapshot(
                    microphoneGranted = mic,
                    notificationsGranted = notif,
                    accessibilityEnabled = accessibility,
                    writeSettingsGranted = writeSettings,
                    batteryOptimizationIgnored = batteryIgnored,
                    onDeviceRecognizerAvailable = onDeviceRecognizer
                )
            )
        }
    }

    fun updateSettings(newSettings: MitraSettings) {
        val repo = settingsRepo
        repo?.saveSettings(newSettings)
        _uiState.update {
            it.copy(
                settings = newSettings,
                activeProviderHasKey = repo?.hasApiKey(newSettings.aiProvider) ?: false
            )
        }
    }

    fun saveApiKey(provider: AiProviderType, apiKey: String) {
        val repo = settingsRepo ?: return
        repo.saveApiKey(provider, apiKey)
        _uiState.update {
            it.copy(activeProviderHasKey = repo.hasApiKey(it.settings.aiProvider))
        }
    }

    fun getApiKey(provider: AiProviderType): String =
        settingsRepo?.getApiKey(provider).orEmpty()

    fun clearAllApiKeys() {
        settingsRepo?.clearAllApiKeys()
        _uiState.update { it.copy(activeProviderHasKey = false) }
    }

    fun setPhase(
        phase: AssistantPhase,
        statusText: String,
        micActive: Boolean = _uiState.value.micActive,
        isRunning: Boolean = phase != AssistantPhase.OFF && phase != AssistantPhase.ERROR,
        error: String? = null
    ) {
        _uiState.update {
            it.copy(
                isRunning = isRunning,
                phase = phase,
                micActive = micActive,
                statusText = statusText,
                lastError = error,
                audioLevel = if (micActive) it.audioLevel else 0f
            )
        }
    }

    fun setAudioLevel(normalizedLevel: Float) {
        _uiState.update {
            it.copy(audioLevel = normalizedLevel.coerceIn(0f, 1f))
        }
    }

    fun setPartialTranscript(text: String) {
        _uiState.update { it.copy(partialTranscript = text) }
    }

    fun setDetectedLanguage(language: SpokenLanguage) {
        _uiState.update { it.copy(detectedLanguage = language) }
    }

    fun setPendingConfirmation(confirmation: PendingConfirmation?) {
        _uiState.update {
            it.copy(
                pendingConfirmation = confirmation,
                phase = if (confirmation != null) {
                    AssistantPhase.AWAITING_CONFIRMATION
                } else {
                    it.phase
                },
                statusText = if (confirmation != null) {
                    "Confirmation required"
                } else {
                    it.statusText
                }
            )
        }
    }

    fun addHistory(entry: ConversationEntry) {
        _uiState.update { current ->
            val updated = (current.history + entry).takeLast(ConversationRepository.MAX_ENTRIES)
            conversationRepo?.save(updated)
            current.copy(history = updated)
        }
    }

    fun clearHistory() {
        conversationRepo?.clear()
        _uiState.update { it.copy(history = emptyList()) }
    }
}
