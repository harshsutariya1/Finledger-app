package com.example.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

const val MAX_SAVED_VOICE_RECORDINGS = 5
private const val SAVED_VOICE_DIR_NAME = "saved_voice_notes"

data class SavedVoiceRecording(
    val id: String,
    val filePath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val label: String = ""
)

object VoiceRecordingStorage {
    private fun storageDir(context: Context): File =
        File(context.filesDir, SAVED_VOICE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    suspend fun persistClip(
        context: Context,
        clip: RecordedVoiceClip,
        initialLabel: String = ""
    ): Result<SavedVoiceRecording> = withContext(Dispatchers.IO) {
        runCatching {
            val nowMs = System.currentTimeMillis()
            val id = "vr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val file = File(storageDir(context), "${id}_${nowMs}.m4a")
            file.writeBytes(clip.bytes)
            SavedVoiceRecording(
                id = id,
                filePath = file.absolutePath,
                durationMs = clip.durationMs,
                sizeBytes = clip.bytes.size.toLong(),
                createdAtMs = nowMs,
                label = initialLabel.trim().take(80)
            )
        }
    }

    suspend fun readAsClip(recording: SavedVoiceRecording): Result<RecordedVoiceClip> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(recording.filePath)
                require(file.exists() && file.length() > 0L) {
                    "This saved voice note is no longer available on device."
                }
                RecordedVoiceClip(
                    bytes = file.readBytes(),
                    mimeType = VOICE_MIME_TYPE,
                    durationMs = recording.durationMs
                )
            }
        }

    suspend fun deleteFile(filePath: String) = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(filePath)
            if (file.exists()) file.delete()
        }
    }

    suspend fun deleteAllFiles(context: Context) = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, SAVED_VOICE_DIR_NAME)
            if (dir.isDirectory) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }
}

fun formatVoiceSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
    else -> "$bytes B"
}

fun formatVoiceRelativeTime(createdAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val diffSec = ((nowMs - createdAtMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3_600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(createdAtMs))
        else -> SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(createdAtMs))
    }
}
