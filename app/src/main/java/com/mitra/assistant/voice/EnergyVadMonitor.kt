package com.mitra.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * 100% local, offline microphone energy / VAD monitor using [AudioRecord].
 * Audio samples are analyzed ONLY in memory to compute RMS dB and never saved
 * or uploaded. Releases the microphone immediately when stopped so
 * SpeechRecognizer can take exclusive control without hardware conflicts.
 */
class EnergyVadMonitor {

    private var recordJob: Job? = null
    @Volatile
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        thresholdDb: Float,
        onLevel: (Float) -> Unit,
        onVoiceDetected: () -> Unit
    ) {
        stop()
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return

        val bufferSize = maxOf(minBuf, 2048)
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        }.getOrNull() ?: return

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return
        }

        audioRecord = recorder
        recordJob = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(1024)
            var consecutiveHotFrames = 0
            runCatching {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until read) {
                            val sample = buffer[i] / 32768.0
                            sumSquares += sample * sample
                        }
                        val rms = sqrt(sumSquares / read).coerceAtLeast(1e-6)
                        val db = (20.0 * log10(rms)).toFloat()
                        val normalized = ((db + 60f) / 60f).coerceIn(0f, 1f)
                        onLevel(normalized)

                        if (db >= thresholdDb) {
                            consecutiveHotFrames++
                            if (consecutiveHotFrames >= 3) {
                                stopInternal()
                                onVoiceDetected()
                                return@launch
                            }
                        } else {
                            consecutiveHotFrames = 0
                        }
                    }
                }
            }.also {
                stopInternal()
            }
        }
    }

    fun stop() {
        recordJob?.cancel()
        recordJob = null
        stopInternal()
    }

    private fun stopInternal() {
        val rec = audioRecord ?: return
        audioRecord = null
        runCatching {
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                rec.stop()
            }
        }
        runCatching { rec.release() }
    }
}
