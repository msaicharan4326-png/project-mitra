package com.mitra.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.mitra.assistant.ai.LanguageDetector
import com.mitra.assistant.data.AssistantPhase
import com.mitra.assistant.data.MitraSettings
import com.mitra.assistant.data.RuntimeState
import com.mitra.assistant.data.WakeMode
import kotlinx.coroutines.CoroutineScope

/**
 * Real Android voice capture engine coordinating:
 * 1. Continuous wake-word listening ("Hey Mitra" in EN/TE/Tenglish)
 * 2. Active command recognition immediately after wake word (or inline!)
 * 3. Optional local Energy VAD pre-gate before starting SpeechRecognizer
 * 4. Proper main-thread lifecycle, echo prevention, and error backoff
 *
 * Audio is never recorded to disk or uploaded by Project Mitra itself.
 */
class MitraVoiceEngine(
    context: Context,
    private val scope: CoroutineScope,
    private val onCommandRecognized: (String) -> Unit,
    private val onEmergencyStopVoice: () -> Unit,
    private val onPhaseChanged: (AssistantPhase, String, Boolean) -> Unit
) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val vadMonitor = EnergyVadMonitor()

    private var speechRecognizer: SpeechRecognizer? = null
    private var active = false
    private var listeningForCommand = false
    private var pausedForSpeech = false
    private var currentSettings: MitraSettings = MitraSettings()
    private var consecutiveErrors = 0
    private var restartRunnable: Runnable? = null

    fun start(settings: MitraSettings) {
        currentSettings = settings
        active = true
        pausedForSpeech = false
        listeningForCommand = false
        consecutiveErrors = 0
        mainHandler.post { beginWakeWordCycle() }
    }

    fun updateSettings(settings: MitraSettings) {
        currentSettings = settings
    }

    fun triggerDirectCommand() {
        if (!active) return
        pausedForSpeech = false
        mainHandler.post {
            cancelPendingRestart()
            vadMonitor.stop()
            listeningForCommand = true
            startRecognizer(isWakeWordMode = false)
        }
    }

    fun pauseForTts() {
        pausedForSpeech = true
        mainHandler.post {
            cancelPendingRestart()
            vadMonitor.stop()
            destroyRecognizer()
            RuntimeState.setAudioLevel(0f)
        }
    }

    fun resumeAfterTts() {
        if (!active) return
        pausedForSpeech = false
        if (!currentSettings.continuousListening) {
            onPhaseChanged(AssistantPhase.OFF, "Single-command mode completed", false)
            return
        }
        mainHandler.postDelayed({
            if (active && !pausedForSpeech) {
                listeningForCommand = false
                beginWakeWordCycle()
            }
        }, 250L)
    }

    fun stop() {
        active = false
        pausedForSpeech = false
        listeningForCommand = false
        mainHandler.post {
            cancelPendingRestart()
            vadMonitor.stop()
            destroyRecognizer()
            RuntimeState.setAudioLevel(0f)
            RuntimeState.setPartialTranscript("")
        }
    }

    private fun beginWakeWordCycle() {
        if (!active || pausedForSpeech) return
        cancelPendingRestart()
        destroyRecognizer()

        if (currentSettings.wakeMode == WakeMode.ENERGY_VAD) {
            onPhaseChanged(
                AssistantPhase.WAKE_WORD_LISTENING,
                "Listening locally for voice… (${currentSettings.wakePhrase})",
                true
            )
            vadMonitor.start(
                scope = scope,
                thresholdDb = currentSettings.vadThresholdDb,
                onLevel = { level -> RuntimeState.setAudioLevel(level) },
                onVoiceDetected = {
                    mainHandler.post {
                        if (active && !pausedForSpeech) {
                            startRecognizer(isWakeWordMode = true)
                        }
                    }
                }
            )
        } else {
            startRecognizer(isWakeWordMode = true)
        }
    }

    private fun startRecognizer(isWakeWordMode: Boolean) {
        if (!active || pausedForSpeech) return
        vadMonitor.stop()
        destroyRecognizer()

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onPhaseChanged(
                AssistantPhase.ERROR,
                "Speech recognition service unavailable on this device.",
                false
            )
            active = false
            return
        }

        val useOnDevice = currentSettings.preferOfflineRecognition &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext) }.getOrDefault(false)

        val recognizer = if (useOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext) }
                .getOrElse { SpeechRecognizer.createSpeechRecognizer(appContext) }
        } else {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        }

        speechRecognizer = recognizer
        recognizer.setRecognitionListener(createListener(isWakeWordMode))

        val languageTag = LanguageDetector.bcp47For(currentSettings.preferredLanguage)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            if (currentSettings.preferOfflineRecognition) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, if (isWakeWordMode) 1100L else 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
        }

        val status = if (isWakeWordMode) {
            "Listening for \"${currentSettings.wakePhrase}\""
        } else {
            "Listening for command…"
        }
        onPhaseChanged(
            if (isWakeWordMode) AssistantPhase.WAKE_WORD_LISTENING else AssistantPhase.COMMAND_LISTENING,
            status,
            true
        )

        runCatching {
            recognizer.startListening(intent)
        }.onFailure {
            scheduleRestart(isWakeWordMode = true, delayMs = 900L)
        }
    }

    private fun createListener(isWakeWordMode: Boolean): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            consecutiveErrors = 0
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            // Android typically reports rmsdB in roughly -2..10
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            RuntimeState.setAudioLevel(normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            RuntimeState.setAudioLevel(0.1f)
        }

        override fun onError(error: Int) {
            RuntimeState.setAudioLevel(0f)
            if (!active || pausedForSpeech) return

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                active = false
                onPhaseChanged(AssistantPhase.ERROR, "Microphone permission denied.", false)
                return
            }

            consecutiveErrors++
            val delayMs = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> if (isWakeWordMode) 250L else 400L
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 800L
                else -> (500L * consecutiveErrors).coerceAtMost(3500L)
            }

            // If user didn't speak during command window, gently return to wake-word mode
            val stayInCommand = !isWakeWordMode && error == SpeechRecognizer.ERROR_NO_MATCH && consecutiveErrors < 2
            if (!stayInCommand) {
                RuntimeState.setPartialTranscript("")
            }
            scheduleRestart(isWakeWordMode = !stayInCommand, delayMs = delayMs)
        }

        override fun onResults(results: Bundle?) {
            RuntimeState.setAudioLevel(0f)
            if (!active || pausedForSpeech) return

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = matches.firstOrNull().orEmpty().trim()
            RuntimeState.setPartialTranscript("")

            if (best.isEmpty()) {
                scheduleRestart(isWakeWordMode = true, delayMs = 250L)
                return
            }

            // Voice emergency stop works in both wake-word and command mode
            if (matches.any { WakeWordMatcher.isStopCommand(it) }) {
                onEmergencyStopVoice()
                return
            }

            if (isWakeWordMode) {
                val wakeMatch = matches
                    .map { WakeWordMatcher.matchWakeWord(it, currentSettings.wakePhrase) }
                    .firstOrNull { it.detected }

                if (wakeMatch != null) {
                    if (wakeMatch.trailingCommand.isNotBlank()) {
                        // Single-shot: "Hey Mitra open YouTube"
                        listeningForCommand = false
                        destroyRecognizer()
                        onCommandRecognized(wakeMatch.trailingCommand)
                    } else {
                        // Two-step: "Hey Mitra" -> prompt & listen for command
                        listeningForCommand = true
                        startRecognizer(isWakeWordMode = false)
                    }
                } else {
                    scheduleRestart(isWakeWordMode = true, delayMs = 200L)
                }
            } else {
                listeningForCommand = false
                destroyRecognizer()
                onCommandRecognized(best)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isNotBlank()) {
                RuntimeState.setPartialTranscript(partial)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private fun scheduleRestart(isWakeWordMode: Boolean, delayMs: Long) {
        cancelPendingRestart()
        val task = Runnable {
            if (!active || pausedForSpeech) return@Runnable
            if (isWakeWordMode) {
                beginWakeWordCycle()
            } else {
                startRecognizer(isWakeWordMode = false)
            }
        }
        restartRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelPendingRestart() {
        restartRunnable?.let { mainHandler.removeCallbacks(it) }
        restartRunnable = null
    }

    private fun destroyRecognizer() {
        val sr = speechRecognizer ?: return
        speechRecognizer = null
        runCatching { sr.cancel() }
        runCatching { sr.destroy() }
    }
}
