package com.videosplitter.app.data

import android.content.Context
import com.videosplitter.app.AppGraph
import com.videosplitter.app.media.VideoInfo
import com.videosplitter.app.work.ExportScheduler
import com.videosplitter.core.AudioOptions
import com.videosplitter.core.AudioSplit
import com.videosplitter.core.AudioMath
import com.videosplitter.core.JobStatus
import com.videosplitter.core.OutputNaming
import com.videosplitter.core.SplitMode
import com.videosplitter.core.SplitPlanner
import kotlinx.coroutines.flow.Flow

/** Settings chosen on the Split screen that apply to every video of the batch. */
data class SplitSettings(
    val modeType: ModeType,
    val modeValue: Double,
    val resolution: String,
    val clipSequence: Boolean,
    /** Encoded overlay layers (see LayerCodec). */
    val layers: String,
    val effect: String,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val twoClips: Boolean,
)

/** Per-video choices on the Split screen (custom points / trim range). */
data class PerVideoSelection(
    val customPointsUs: List<Long> = emptyList(),
    val rangeStartUs: Long = 0,
    val rangeEndUs: Long = 0,
    /** Plan indexes (1-based) deleted on the timeline; they are not exported. */
    val deletedParts: Set<Int> = emptySet(),
    /** Encoded insertions between parts: "afterPart|VIDEO-or-IMAGE|uri;..." */
    val insertions: String = "",
)

fun ExportJobEntity.splitMode(): SplitMode = when (modeType) {
    ModeType.DURATION -> SplitMode.Duration(modeValue)
    ModeType.WHATSAPP -> SplitMode.WhatsApp(if (modeValue >= 90) 90 else 60)
    ModeType.QUANTITY -> SplitMode.Quantity(modeValue.toInt().coerceAtLeast(1))
    ModeType.FILE_SIZE -> SplitMode.FileSize(modeValue.toLong().coerceAtLeast(1))
    ModeType.CUSTOM_POINTS -> SplitMode.CustomPoints(customPoints.split(',').mapNotNull { it.trim().toLongOrNull() })
    ModeType.TRIM -> SplitMode.Trim(rangeStartUs, rangeEndUs)
    ModeType.CUT_CENTER -> SplitMode.CutCenter(rangeStartUs, rangeEndUs, twoClips)
}

fun ExportJobEntity.audioOptions(): AudioOptions = AudioOptions(
    format = com.videosplitter.core.AudioFormat.valueOf(audioFormat),
    quality = com.videosplitter.core.AudioQuality.entries.firstOrNull { it.kbps == audioKbps } ?: com.videosplitter.core.AudioQuality.K256,
    split = if (audioIntervalS > 0) AudioSplit.Segments(audioIntervalS) else AudioSplit.Whole,
)

class ExportRepository(private val context: Context, val dao: ExportDao) {

    fun observeJobs(): Flow<List<ExportJobEntity>> = dao.observeJobs()
    fun observeJob(id: Long) = dao.observeJob(id)
    fun observeClips(jobId: Long) = dao.observeClips(jobId)
    fun observeLatestClips(limit: Int) = dao.observeLatestClips(limit)

    private suspend fun uniqueFolder(base: String): String = OutputNaming.unique(base, dao.folderNames().toSet())

    /** Adds one split job per video to the queue and starts the background worker. */
    suspend fun enqueueSplit(videos: List<VideoInfo>, settings: SplitSettings, selections: Map<String, PerVideoSelection>): List<Long> {
        val start = dao.countKind(JobKind.SPLIT)
        val ids = ArrayList<Long>()
        videos.forEachIndexed { i, v ->
            val sel = selections[v.uri.toString()] ?: PerVideoSelection(rangeEndUs = v.durationUs)
            val folder = uniqueFolder(OutputNaming.folderName(v.displayName))
            val draft = ExportJobEntity(
                kind = JobKind.SPLIT,
                sourceUri = v.uri.toString(),
                displayName = v.displayName,
                label = "Video ${start + i + 1}",
                durationUs = v.durationUs,
                sizeBytes = v.sizeBytes,
                width = v.width, height = v.height, rotation = v.rotation,
                status = JobStatus.QUEUED,
                totalClips = 0,
                folderName = folder,
                createdAt = System.currentTimeMillis() + i, // keeps batch order
                modeType = settings.modeType,
                modeValue = settings.modeValue,
                customPoints = sel.customPointsUs.joinToString(","),
                rangeStartUs = sel.rangeStartUs,
                rangeEndUs = if (sel.rangeEndUs > 0) sel.rangeEndUs else v.durationUs,
                twoClips = settings.twoClips,
                excludedClips = sel.deletedParts.sorted().joinToString(","),
                insertions = sel.insertions,
                resolution = settings.resolution,
                clipSequence = settings.clipSequence,
                layers = settings.layers,
                effect = settings.effect,
                brightness = settings.brightness,
                contrast = settings.contrast,
                saturation = settings.saturation,
                keptFinishedOnCancel = AppGraph.prefs.keepFinishedOnCancel.value,
            )
            val estimate = SplitPlanner.countClips(v.durationUs, draft.splitMode(), v.sizeBytes)
            val kept = (estimate - sel.deletedParts.count { it in 1..estimate }).coerceAtLeast(0)
            ids += dao.insertJob(draft.copy(totalClips = kept))
        }
        ExportScheduler.enqueue(context)
        return ids
    }

    suspend fun enqueueAudio(video: VideoInfo, options: AudioOptions): Long {
        val n = dao.countKind(JobKind.AUDIO)
        val folder = uniqueFolder(OutputNaming.folderName(video.displayName, "Audio") + " (Audio)")
        val job = ExportJobEntity(
            kind = JobKind.AUDIO,
            sourceUri = video.uri.toString(),
            displayName = video.displayName,
            label = "Audio ${n + 1}",
            durationUs = video.durationUs,
            sizeBytes = video.sizeBytes,
            width = video.width, height = video.height, rotation = video.rotation,
            status = JobStatus.QUEUED,
            totalClips = AudioMath.segments(video.durationUs, options.split).size,
            folderName = folder,
            audioFormat = options.format.name,
            audioKbps = options.quality.kbps,
            audioIntervalS = (options.split as? AudioSplit.Segments)?.intervalSeconds ?: 0,
        )
        val id = dao.insertJob(job)
        ExportScheduler.enqueue(context)
        return id
    }

    /** Cancel one video. The worker notices the status change and stops that job. */
    suspend fun cancelJob(id: Long, keepFinished: Boolean) {
        val job = dao.job(id) ?: return
        if (!job.status.isActive) return
        dao.updateJob(job.copy(status = JobStatus.CANCELLED, keptFinishedOnCancel = keepFinished, finishedAt = System.currentTimeMillis()))
    }

    suspend fun cancelAll() = dao.cancelAllActive(System.currentTimeMillis())

    /** Put a failed or cancelled job back in the queue; finished clips are kept and skipped. */
    suspend fun retry(id: Long) {
        val job = dao.job(id) ?: return
        dao.updateJob(job.copy(status = JobStatus.QUEUED, errorMessage = null, finishedAt = null))
        ExportScheduler.enqueue(context)
    }

    /** Removes the folder from the list and deletes its files. */
    suspend fun delete(id: Long) {
        val job = dao.job(id) ?: return
        if (job.status.isActive) cancelJob(id, keepFinished = false)
        dao.clips(id).forEach { c -> c.uri?.let { runCatching { context.contentResolver.delete(android.net.Uri.parse(it), null, null) } } }
        dao.deleteJob(id)
    }
}
