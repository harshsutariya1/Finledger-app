package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val VOICE_TAG = "VoiceRecorderManager"
const val MAX_VOICE_DURATION_MS = 180_000L // 3 minutes
const val MIN_VOICE_DURATION_MS = 600L
const val MAX_VOICE_BYTES = 18 * 1024 * 1024 // Safely below 20MB Gemini inline limit
const val VOICE_MIME_TYPE = "audio/mp4"

data class RecordedVoiceClip(
    val bytes: ByteArray,
    val mimeType: String = VOICE_MIME_TYPE,
    val durationMs: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecordedVoiceClip) return false
        return mimeType == other.mimeType && durationMs == other.durationMs && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + mimeType.hashCode()
        result = 31 * result + durationMs.hashCode()
        return result
    }
}

/**
 * Production-ready continuous voice recorder backed by [MediaRecorder] (AAC inside MP4 container).
 * Supports up to 3 minutes of uninterrupted speech, pause/resume, live amplitude metering,
 * audio focus management, and immediate temp-file deletion for privacy.
 */
class VoiceRecorderManager(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var isPausedInternal = false
    private var isRecordingInternal = false

    @Volatile
    var onMaxDurationReached: (() -> Unit)? = null

    val isRecording: Boolean get() = isRecordingInternal
    val isPaused: Boolean get() = isPausedInternal

    fun startRecording(): Result<Unit> {
        // Ensure any previous session is fully torn down first.
        cancelAndCleanup()
        cleanupStaleTempFiles()

        val dir = File(context.cacheDir, "voice_notes").apply {
            if (!exists()) mkdirs()
        }
        val targetFile = File(dir, "voice_${System.currentTimeMillis()}.m4a")

        return try {
            requestAudioFocus()
            val mr = createMediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(32_000) // ~720 KB for a full 3-minute clip
                setMaxDuration(MAX_VOICE_DURATION_MS.toInt())
                setOutputFile(targetFile.absolutePath)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        onMaxDurationReached?.invoke()
                    }
                }
                prepare()
                start()
            }
            recorder = mr
            outputFile = targetFile
            isRecordingInternal = true
            isPausedInternal = false
            Result.success(Unit)
        } catch (e: SecurityException) {
            Log.e(VOICE_TAG, "Microphone permission missing", e)
            safeDelete(targetFile)
            releaseInternal()
            Result.failure(IllegalStateException("Microphone permission is required to record audio.", e))
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "Failed to start MediaRecorder", e)
            safeDelete(targetFile)
            releaseInternal()
            Result.failure(IllegalStateException("Could not start microphone recording. Check if another app is using the mic.", e))
        }
    }

    fun pauseRecording(): Boolean {
        if (!isRecordingInternal || isPausedInternal) return false
        return try {
            recorder?.pause()
            isPausedInternal = true
            true
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "Pause failed", e)
            false
        }
    }

    fun resumeRecording(): Boolean {
        if (!isRecordingInternal || !isPausedInternal) return false
        return try {
            recorder?.resume()
            isPausedInternal = false
            true
        } catch (e: Exception) {
            Log.w(VOICE_TAG, "Resume failed", e)
            false
        }
    }

    /**
     * Normalized microphone level in [0f, 1f] for smooth live waveform rendering.
     */
    fun readNormalizedAmplitude(): Float {
        if (!isRecordingInternal || isPausedInternal) return 0f
        return try {
            val raw = recorder?.maxAmplitude ?: 0
            // Apply mild curve so normal conversational speech looks lively and clear.
            val linear = (raw.toFloat() / 22_000f).coerceIn(0f, 1f)
            kotlin.math.sqrt(linear.toDouble()).toFloat()
        } catch (_: Exception) {
            0f
        }
    }

    suspend fun stopAndReadClip(elapsedMs: Long): Result<RecordedVoiceClip> = withContext(Dispatchers.IO) {
        val mr = recorder
        val file = outputFile
        if (mr == null || file == null) {
            releaseInternal()
            return@withContext Result.failure(IllegalStateException("No active recording found."))
        }

        val wasPaused = isPausedInternal
        recorder = null
        outputFile = null
        isRecordingInternal = false
        isPausedInternal = false

        var stopFailed = false
        try {
            // Calling stop() while paused works on API 24+, catch RuntimeException for ultra-short clips.
            mr.stop()
        } catch (e: RuntimeException) {
            Log.w(VOICE_TAG, "MediaRecorder.stop() failed (paused=$wasPaused, elapsed=${elapsedMs}ms)", e)
            stopFailed = true
        } finally {
            runCatching { mr.reset() }
            runCatching { mr.release() }
            abandonAudioFocus()
        }

        try {
            if (elapsedMs < MIN_VOICE_DURATION_MS || stopFailed && (!file.exists() || file.length() < 1024L)) {
                return@withContext Result.failure(
                    IllegalArgumentException("Recording was too short. Tap the mic and speak clearly.")
                )
            }
            if (!file.exists() || file.length() == 0L) {
                return@withContext Result.failure(
                    IllegalStateException("Recorded audio file was empty. Please try again.")
                )
            }
            if (file.length() > MAX_VOICE_BYTES) {
                return@withContext Result.failure(
                    IllegalStateException("Recording exceeded the maximum upload size. Please try a shorter clip.")
                )
            }
            val bytes = file.readBytes()
            if (bytes.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("Could not read recorded audio. Please try again.")
                )
            }
            Result.success(
                RecordedVoiceClip(
                    bytes = bytes,
                    mimeType = VOICE_MIME_TYPE,
                    durationMs = elapsedMs.coerceIn(0L, MAX_VOICE_DURATION_MS)
                )
            )
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "Failed to read recorded voice clip", e)
            Result.failure(IllegalStateException("Could not process recorded audio. Please try again.", e))
        } finally {
            safeDelete(file)
        }
    }

    fun cancelAndCleanup() {
        val file = outputFile
        releaseInternal()
        if (file != null) safeDelete(file)
    }

    private fun releaseInternal() {
        val mr = recorder
        recorder = null
        outputFile = null
        isRecordingInternal = false
        isPausedInternal = false
        if (mr != null) {
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        abandonAudioFocus()
    }

    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = request
                am.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun cleanupStaleTempFiles() {
        runCatching {
            val dir = File(context.cacheDir, "voice_notes")
            if (dir.isDirectory) {
                val cutoff = System.currentTimeMillis() - 10 * 60 * 1000L
                dir.listFiles()?.forEach { file ->
                    if (file.lastModified() < cutoff) safeDelete(file)
                }
            }
        }
    }

    private fun safeDelete(file: File) {
        runCatching { if (file.exists()) file.delete() }
    }
}
