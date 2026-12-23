package com.mitra.assistant.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.mitra.assistant.data.MitraSettings
import com.mitra.assistant.data.SpokenLanguage
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Bilingual Text-to-Speech manager for English (en-IN / en-US) and Telugu (te-IN).
 * Notifies caller strictly when speech completes so the microphone engine never
 * hears its own voice (echo prevention).
 */
class MitraTtsManager(context: Context) {

    private val appContext = context.applicationContext
    private val ready = AtomicBoolean(false)
    private var tts: TextToSpeech? = null
    private var pendingCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready.set(true)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        val cb = pendingCallback
                        pendingCallback = null
                        cb?.invoke()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val cb = pendingCallback
                        pendingCallback = null
                        cb?.invoke()
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        val cb = pendingCallback
                        pendingCallback = null
                        cb?.invoke()
                    }
                })
            }
        }
    }

    fun getAvailableVoices(languageTag: String): List<String> {
        val engine = tts ?: return emptyList()
        if (!ready.get()) return emptyList()
        val langPrefix = languageTag.substringBefore("-").lowercase(Locale.ROOT)
        return runCatching {
            engine.voices
                ?.filter { it.locale?.language?.lowercase(Locale.ROOT) == langPrefix }
                ?.map { it.name }
                ?.sorted()
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun speak(
        text: String,
        language: SpokenLanguage,
        settings: MitraSettings,
        onFinished: () -> Unit
    ) {
        val engine = tts
        if (!settings.speakResponses || text.isBlank() || engine == null || !ready.get()) {
            onFinished()
            return
        }

        val targetLocale = when (language) {
            SpokenLanguage.TELUGU -> Locale("te", "IN")
            SpokenLanguage.MIXED -> Locale("en", "IN")
            SpokenLanguage.ENGLISH, SpokenLanguage.AUTO -> Locale("en", "IN")
        }

        runCatching {
            val langResult = engine.setLanguage(targetLocale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }

            // Apply user-selected voice if available
            val preferredVoiceName = if (language == SpokenLanguage.TELUGU) {
                settings.selectedTeluguVoice
            } else {
                settings.selectedEnglishVoice
            }
            if (preferredVoiceName.isNotBlank()) {
                val chosen: Voice? = engine.voices?.firstOrNull { it.name == preferredVoiceName }
                if (chosen != null) engine.voice = chosen
            }

            engine.setSpeechRate(settings.ttsSpeechRate.coerceIn(0.6f, 1.8f))
            engine.setPitch(settings.ttsPitch.coerceIn(0.7f, 1.5f))

            pendingCallback = onFinished
            val utteranceId = UUID.randomUUID().toString()
            val queued = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (queued != TextToSpeech.SUCCESS) {
                pendingCallback = null
                onFinished()
            }
        }.onFailure {
            pendingCallback = null
            onFinished()
        }
    }

    fun stop() {
        pendingCallback = null
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        pendingCallback = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready.set(false)
    }
}
