package com.mitra.assistant.voice

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mitra.assistant.MainActivity
import com.mitra.assistant.R
import com.mitra.assistant.accessibility.ActionExecutor
import com.mitra.assistant.ai.ActionSafetyPolicy
import com.mitra.assistant.ai.AiBrain
import com.mitra.assistant.data.AssistantPhase
import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.ConversationEntry
import com.mitra.assistant.data.MessageRole
import com.mitra.assistant.data.PendingConfirmation
import com.mitra.assistant.data.RuntimeState
import com.mitra.assistant.data.SafetyLevel
import com.mitra.assistant.data.SpokenLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android 14/15-compliant microphone Foreground Service for Project Mitra.
 * Shows a persistent, transparent notification with an immediate STOP button
 * whenever listening is active.
 */
class MitraForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var ttsManager: MitraTtsManager
    private lateinit var voiceEngine: MitraVoiceEngine
    private lateinit var actionExecutor: ActionExecutor
    private val aiBrain = AiBrain()

    private var isStartedForeground = false

    override fun onCreate() {
        super.onCreate()
        RuntimeState.init(this)
        ensureNotificationChannel()
        ttsManager = MitraTtsManager(this)
        actionExecutor = ActionExecutor(this)
        voiceEngine = MitraVoiceEngine(
            context = this,
            scope = serviceScope,
            onCommandRecognized = { text -> handleUserCommand(text) },
            onEmergencyStopVoice = { emergencyStop() },
            onPhaseChanged = { phase, status, micActive ->
                RuntimeState.setPhase(phase, status, micActive = micActive)
                updateNotification(status)
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                emergencyStop()
                return START_NOT_STICKY
            }
            ACTION_DIRECT_COMMAND -> {
                if (ensureForegroundWithMicCheck()) {
                    voiceEngine.triggerDirectCommand()
                }
                return START_STICKY
            }
            ACTION_SUBMIT_TEXT -> {
                val text = intent.getStringExtra(EXTRA_TEXT_COMMAND).orEmpty().trim()
                if (text.isNotEmpty()) {
                    handleUserCommand(text)
                }
                return START_STICKY
            }
            ACTION_CONFIRM -> {
                val approved = intent.getBooleanExtra(EXTRA_APPROVED, false)
                handleConfirmationDecision(approved)
                return START_STICKY
            }
            ACTION_UPDATE_SETTINGS -> {
                voiceEngine.updateSettings(RuntimeState.uiState.value.settings)
                return START_STICKY
            }
            ACTION_START, null -> {
                if (ensureForegroundWithMicCheck()) {
                    val settings = RuntimeState.uiState.value.settings
                    voiceEngine.start(settings)
                }
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun ensureForegroundWithMicCheck(): Boolean {
        val micGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!micGranted) {
            RuntimeState.setPhase(
                AssistantPhase.ERROR,
                "Microphone permission required to start listening.",
                micActive = false,
                isRunning = false,
                error = "Grant Microphone permission in Permissions setup."
            )
            stopSelf()
            return false
        }

        if (!isStartedForeground) {
            val notification = buildNotification(getString(R.string.notification_title_listening))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isStartedForeground = true
        }
        return true
    }

    private fun handleUserCommand(rawUtterance: String) {
        val text = rawUtterance.trim()
        if (text.isEmpty()) {
            voiceEngine.resumeAfterTts()
            return
        }

        val settings = RuntimeState.uiState.value.settings
        val apiKey = RuntimeState.getApiKey(settings.aiProvider)

        RuntimeState.setPhase(AssistantPhase.PROCESSING, "Thinking…", micActive = false)
        updateNotification(getString(R.string.notification_title_processing))
        voiceEngine.pauseForTts()

        serviceScope.launch {
            val decision = aiBrain.understand(text, settings, apiKey)
            val lang = decision.detectedLanguage
            RuntimeState.setDetectedLanguage(lang)
            RuntimeState.addHistory(
                ConversationEntry(
                    role = MessageRole.USER,
                    text = text,
                    language = lang
                )
            )

            // Handle immediate stop command
            if (decision.intent is CommandIntent.StopListening) {
                val msg = if (lang == SpokenLanguage.TELUGU) "సరే, ఆపుతున్నాను." else "Stopping Mitra now."
                RuntimeState.addHistory(
                    ConversationEntry(
                        role = MessageRole.ASSISTANT,
                        text = msg,
                        language = lang,
                        actionSummary = "Emergency stop"
                    )
                )
                ttsManager.speak(msg, lang, settings) {
                    emergencyStop()
                }
                return@launch
            }

            // Safety gate check
            val safety = ActionSafetyPolicy.evaluate(
                decision.intent,
                requireConfirmation = settings.requireConfirmationForSensitive
            )
            when (safety) {
                SafetyLevel.REQUIRES_CONFIRMATION -> {
                    val (title, description) = ActionSafetyPolicy.confirmationSummary(decision.intent)
                    val pending = PendingConfirmation(
                        title = title,
                        description = description,
                        actionLabel = "Confirm",
                        intent = decision.intent,
                        language = lang,
                        rawUtterance = text
                    )
                    RuntimeState.setPendingConfirmation(pending)
                    updateNotification("Confirmation required before executing action")
                    val prompt = if (lang == SpokenLanguage.TELUGU) {
                        "ఇది సున్నితమైన చర్య. దయచేసి స్క్రీన్‌పై Confirm లేదా Cancel నొక్కండి."
                    } else {
                        "Please confirm this sensitive action on screen before I proceed."
                    }
                    ttsManager.speak(prompt, lang, settings) {
                        // Wait for user confirmation tap; do NOT execute automatically
                    }
                }
                SafetyLevel.BLOCKED -> {
                    val result = actionExecutor.execute(
                        intent = decision.intent,
                        language = lang,
                        dryRun = false
                    )
                    finishAndResume(result.spokenMessage, result.uiSummary, lang, isDryRun = false, isError = true)
                }
                SafetyLevel.SAFE -> {
                    val result = actionExecutor.execute(
                        intent = decision.intent,
                        language = lang,
                        dryRun = settings.dryRunMode,
                        aiReplyOverride = decision.aiReplyOverride
                    )
                    finishAndResume(
                        spoken = result.spokenMessage,
                        summary = result.uiSummary,
                        lang = lang,
                        isDryRun = result.isDryRun,
                        isError = !result.success
                    )
                }
            }
        }
    }

    private fun handleConfirmationDecision(approved: Boolean) {
        val pending = RuntimeState.uiState.value.pendingConfirmation ?: return
        RuntimeState.setPendingConfirmation(null)
        val settings = RuntimeState.uiState.value.settings

        if (!approved) {
            val cancelMsg = if (pending.language == SpokenLanguage.TELUGU) {
                "రద్దు చేశాను."
            } else {
                "Cancelled. No action was taken."
            }
            finishAndResume(cancelMsg, "Cancelled by user", pending.language, isDryRun = false, isError = false)
            return
        }

        val result = actionExecutor.execute(
            intent = pending.intent,
            language = pending.language,
            dryRun = settings.dryRunMode
        )
        finishAndResume(
            spoken = result.spokenMessage,
            summary = result.uiSummary,
            lang = pending.language,
            isDryRun = result.isDryRun,
            isError = !result.success
        )
    }

    private fun finishAndResume(
        spoken: String,
        summary: String,
        lang: SpokenLanguage,
        isDryRun: Boolean,
        isError: Boolean
    ) {
        val settings = RuntimeState.uiState.value.settings
        RuntimeState.addHistory(
            ConversationEntry(
                role = MessageRole.ASSISTANT,
                text = spoken,
                language = lang,
                actionSummary = summary,
                isDryRun = isDryRun,
                isError = isError
            )
        )

        val concise = if (settings.conciseResponses && spoken.length > 180) {
            spoken.take(180).substringBeforeLast(" ").plus("…")
        } else {
            spoken
        }

        RuntimeState.setPhase(AssistantPhase.SPEAKING, concise, micActive = false)
        if (isStartedForeground) {
            updateNotification(getString(R.string.notification_title_speaking))
        }
        ttsManager.speak(concise, lang, settings) {
            if (isStartedForeground) {
                voiceEngine.resumeAfterTts()
            } else {
                RuntimeState.setPhase(AssistantPhase.OFF, "Mitra is OFF", micActive = false, isRunning = false)
            }
        }
    }

    private fun emergencyStop() {
        aiBrain.cancelInFlight()
        ttsManager.stop()
        voiceEngine.stop()
        RuntimeState.setPendingConfirmation(null)
        RuntimeState.setPhase(AssistantPhase.OFF, "Mitra is OFF", micActive = false, isRunning = false)
        if (isStartedForeground) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isStartedForeground = false
        }
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MitraForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mitra_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                R.drawable.ic_mitra_stop,
                getString(R.string.notification_action_stop),
                stopIntent
            )
            .build()
    }

    private fun updateNotification(statusText: String) {
        if (!isStartedForeground) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        aiBrain.cancelInFlight()
        voiceEngine.stop()
        ttsManager.shutdown()
        serviceScope.cancel()
        if (RuntimeState.uiState.value.phase != AssistantPhase.ERROR) {
            RuntimeState.setPhase(AssistantPhase.OFF, "Mitra is OFF", micActive = false, isRunning = false)
        }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "mitra_listening_channel"
        const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.mitra.assistant.service.START"
        const val ACTION_STOP = "com.mitra.assistant.service.STOP"
        const val ACTION_DIRECT_COMMAND = "com.mitra.assistant.service.DIRECT_COMMAND"
        const val ACTION_SUBMIT_TEXT = "com.mitra.assistant.service.SUBMIT_TEXT"
        const val ACTION_CONFIRM = "com.mitra.assistant.service.CONFIRM"
        const val ACTION_UPDATE_SETTINGS = "com.mitra.assistant.service.UPDATE_SETTINGS"

        const val EXTRA_TEXT_COMMAND = "extra_text_command"
        const val EXTRA_APPROVED = "extra_approved"

        fun start(context: Context) {
            val intent = Intent(context, MitraForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MitraForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun triggerDirectCommand(context: Context) {
            val intent = Intent(context, MitraForegroundService::class.java).apply {
                action = ACTION_DIRECT_COMMAND
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun submitTextCommand(context: Context, text: String) {
            val intent = Intent(context, MitraForegroundService::class.java).apply {
                action = ACTION_SUBMIT_TEXT
                putExtra(EXTRA_TEXT_COMMAND, text)
            }
            // Safe because user is interacting directly with the foreground Activity UI;
            // typed commands work even with microphone OFF and zero mic permission.
            context.startService(intent)
        }

        fun confirmPending(context: Context, approved: Boolean) {
            val intent = Intent(context, MitraForegroundService::class.java).apply {
                action = ACTION_CONFIRM
                putExtra(EXTRA_APPROVED, approved)
            }
            context.startService(intent)
        }

        fun notifySettingsChanged(context: Context) {
            if (!RuntimeState.uiState.value.isRunning) return
            val intent = Intent(context, MitraForegroundService::class.java).apply {
                action = ACTION_UPDATE_SETTINGS
            }
            context.startService(intent)
        }
    }
}
