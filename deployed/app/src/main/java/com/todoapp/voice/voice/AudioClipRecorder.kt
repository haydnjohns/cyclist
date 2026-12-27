package com.todoapp.voice.voice

import android.content.Context
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.sqrt

/**
 * Pure JVM-testable scrolling amplitude ring buffer for the ChatGPT-style
 * right-to-left scrolling waveform.
 */
object ScrollingWaveformBuffer {
    const val BAR_COUNT = 48
    const val MIN_LEVEL = 0.08f
    const val MAX_LEVEL = 1.0f

    fun baseline(): FloatArray = FloatArray(BAR_COUNT) { MIN_LEVEL }

    fun amplitudeToNormalized(amplitude: Int): Float {
        if (amplitude <= 0) return MIN_LEVEL
        val scaled = sqrt((amplitude.toFloat() / 16_000f).coerceIn(0f, 1f))
        return scaled.coerceIn(MIN_LEVEL, MAX_LEVEL)
    }

    fun pushSample(previous: FloatArray, newLevel: Float): FloatArray {
        val clamped = newLevel.coerceIn(MIN_LEVEL, MAX_LEVEL)
        return FloatArray(BAR_COUNT) { i ->
            when {
                i == BAR_COUNT - 1 -> clamped
                i + 1 < previous.size -> previous[i + 1].coerceIn(MIN_LEVEL, MAX_LEVEL)
                else -> MIN_LEVEL
            }
        }
    }
}

/**
 * Lightweight mono AAC voice clip recorder for Groq Whisper (.m4a) & Gemini (.aac).
 * Streams live amplitude into a scrolling right-to-left 48-bar studio waveform.
 */
class AudioClipRecorder(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _waveformLevels = MutableStateFlow(ScrollingWaveformBuffer.baseline())
    val waveformLevels: StateFlow<FloatArray> = _waveformLevels.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var ampJob: Job? = null

    fun startRecording(onFatalError: (String) -> Unit) {
        stopAndReleaseInternal(deleteFile = true)
        val file = File(context.cacheDir, "voice_clip.m4a")
        if (file.exists()) file.delete()

        val mr = try {
            MediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(24_000)
                setAudioChannels(1)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (ex: Exception) {
            if (file.exists()) file.delete()
            onFatalError("Could not start microphone: ${ex.javaClass.simpleName}")
            return
        }

        recorder = mr
        outputFile = file
        _waveformLevels.value = ScrollingWaveformBuffer.baseline()

        ampJob = scope.launch {
            while (recorder != null) {
                val amp = try {
                    recorder?.maxAmplitude ?: 0
                } catch (_: Exception) {
                    0
                }
                val level = ScrollingWaveformBuffer.amplitudeToNormalized(amp)
                _waveformLevels.value = ScrollingWaveformBuffer.pushSample(
                    previous = _waveformLevels.value,
                    newLevel = level,
                )
                delay(55L)
            }
        }
    }

    suspend fun stopAndReadBytes(): ByteArray? = withContext(Dispatchers.IO) {
        val mr = recorder
        val file = outputFile
        ampJob?.cancel()
        ampJob = null
        recorder = null
        outputFile = null
        _waveformLevels.value = ScrollingWaveformBuffer.baseline()

        if (mr != null) {
            try {
                mr.stop()
            } catch (_: RuntimeException) {
                // Short clip (<100ms) or already stopped.
            }
            try {
                mr.release()
            } catch (_: Exception) {
            }
        }

        if (file == null || !file.exists()) return@withContext null
        return@withContext try {
            val bytes = file.readBytes()
            if (bytes.isEmpty()) null else bytes
        } catch (_: Exception) {
            null
        } finally {
            file.delete()
        }
    }

    fun cancel() {
        stopAndReleaseInternal(deleteFile = true)
    }

    fun release() {
        stopAndReleaseInternal(deleteFile = true)
        scope.cancel()
    }

    private fun stopAndReleaseInternal(deleteFile: Boolean) {
        ampJob?.cancel()
        ampJob = null
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        _waveformLevels.value = ScrollingWaveformBuffer.baseline()

        if (mr != null) {
            try {
                mr.stop()
            } catch (_: Exception) {
            }
            try {
                mr.release()
            } catch (_: Exception) {
            }
        }
        if (deleteFile && file != null && file.exists()) {
            file.delete()
        }
    }
}
