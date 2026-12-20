package com.videosplitter.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.videosplitter.core.JobProgress
import com.videosplitter.core.JobStatus
import com.videosplitter.core.TimeRange

enum class JobKind { SPLIT, AUDIO }

enum class StatusItemKind { CLIP, IMAGE, VIDEO, TEXT }

/** Split mode stored with a job (see [com.videosplitter.core.SplitMode]). */
enum class ModeType { DURATION, WHATSAPP, QUANTITY, FILE_SIZE, CUSTOM_POINTS, TRIM, CUT_CENTER }

/**
 * One source video in the export queue = one output folder.
 * All settings are stored so the background worker can rebuild the job after the app or the
 * process is gone.
 */
@Entity(tableName = "jobs")
data class ExportJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: JobKind,
    val sourceUri: String,
    val displayName: String,
    /** "Video 1", "Video 2" … as shown in the mockups. */
    val label: String,
    val durationUs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val rotation: Int,
    val status: JobStatus,
    val totalClips: Int,
    val doneClips: Int = 0,
    val currentFraction: Float = 0f,
    val folderName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val finishedAt: Long? = null,
    val errorMessage: String? = null,
    /** True once the clip rows have been created (after key-frame snapping). */
    val planned: Boolean = false,
    val keptFinishedOnCancel: Boolean = true,

    // --- split settings ---
    val modeType: ModeType = ModeType.DURATION,
    /** Seconds (duration / WhatsApp), clip count (quantity) or bytes (file size). */
    val modeValue: Double = 30.0,
    /** Custom split points, comma-separated microseconds. */
    val customPoints: String = "",
    val rangeStartUs: Long = 0,
    val rangeEndUs: Long = 0,
    val twoClips: Boolean = true,
    val resolution: String = "Original",
    /** Burn the clip number (1, 2, 3 …) in a small circle at the top of each clip. */
    val clipSequence: Boolean = false,
    /**
     * Text / emoji / photo / logo layers, encoded with [com.videosplitter.core.LayerCodec].
     * Positions are normalised, so every clip gets them in exactly the same place.
     */
    val layers: String = "",
    val effect: String = "NONE",
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,

    // --- audio settings ---
    val audioFormat: String = "MP3",
    val audioKbps: Int = 256,
    /** 0 = whole audio, otherwise segment length in seconds. */
    val audioIntervalS: Int = 0,

    // --- status sequence ---
    /** WHATSAPP, WHATSAPP_BUSINESS or OTHER. */
    val statusType: String = "WHATSAPP",
    /** When the status sequence should be posted (alarm/reminder), epoch millis. */
    val scheduledAt: Long? = null,
    /** Clip ids removed from the status sequence, comma-separated. */
    val hiddenClipIds: String = "",
    /** Plan indexes (1-based) the user deleted on the timeline, comma-separated. */
    val excludedClips: String = "",
    /** Media inserted between parts: "afterPart|VIDEO-or-IMAGE|uri;..." */
    val insertions: String = "",
) {
    fun toProgress() = JobProgress(label, status, totalClips, doneClips, currentFraction)
    val hasOverlay: Boolean get() = layers.isNotBlank() || clipSequence
    val hasColorChange: Boolean get() = effect != "NONE" || brightness != 0f || contrast != 0f || saturation != 0f
}

@Entity(
    tableName = "clips",
    foreignKeys = [ForeignKey(entity = ExportJobEntity::class, parentColumns = ["id"], childColumns = ["jobId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("jobId")],
)
data class ClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: Long,
    val clipIndex: Int,
    /** Ranges "start-end;start-end" in microseconds (two ranges for a joined cut). */
    val ranges: String,
    val durationUs: Long,
    val fileName: String,
    val uri: String? = null,
    val sizeBytes: Long = 0,
    val done: Boolean = false,
) {
    fun timeRanges(): List<TimeRange> = decodeRanges(ranges)

    companion object {
        fun encodeRanges(ranges: List<TimeRange>) = ranges.joinToString(";") { "${it.startUs}-${it.endUs}" }
        fun decodeRanges(s: String): List<TimeRange> = s.split(';').filter { it.isNotBlank() }.map {
            val (a, b) = it.split('-')
            TimeRange(a.toLong(), b.toLong())
        }
    }
}


/**
 * One item in a folder's status sequence. Clips reference their [ClipEntity] so the row
 * always shows the finished file; imported photos/videos and written text cards are
 * stored directly. [sortOrder] is the posting order the user arranged by dragging.
 */
@Entity(
    tableName = "status_items",
    foreignKeys = [ForeignKey(entity = ExportJobEntity::class, parentColumns = ["id"], childColumns = ["jobId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("jobId")],
)
data class StatusItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val jobId: Long,
    val sortOrder: Int,
    val kind: StatusItemKind,
    /** Set for CLIP items. */
    val clipId: Long? = null,
    /** Imported photo/video Uri (persisted read permission). */
    val uri: String? = null,
    /** Written status text for TEXT items. */
    val text: String = "",
    val title: String = "",
    val durationUs: Long = 0,
    val sizeBytes: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
)
