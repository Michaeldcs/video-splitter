package com.videosplitter.core

/** Status of one video in the export queue (Export Folders screen). */
enum class JobStatus(val label: String) {
    WAITING("Waiting"),      // added, not yet queued for processing (e.g. paused / needs input)
    QUEUED("In Queue"),
    RUNNING("Exporting..."),
    COMPLETED("Completed"),
    FAILED("Failed"),
    CANCELLED("Cancelled");

    val isActive: Boolean get() = this == QUEUED || this == RUNNING || this == WAITING
}

data class JobProgress(
    val name: String,
    val status: JobStatus,
    val totalClips: Int,
    val doneClips: Int,
    /** Progress of the clip being written, 0..1. */
    val currentClipFraction: Float = 0f,
) {
    /** Overall fraction for this video, 0..1. */
    val fraction: Float
        get() = when {
            status == JobStatus.COMPLETED -> 1f
            totalClips <= 0 -> 0f
            else -> ((doneClips + currentClipFraction.coerceIn(0f, 1f)) / totalClips).coerceIn(0f, 1f)
        }
    val clipsLeft: Int get() = (totalClips - doneClips).coerceAtLeast(0)
}

object QueueMath {

    /** Fraction across the whole queue, weighting each video by its clip count. */
    fun overallFraction(jobs: List<JobProgress>): Float {
        val total = jobs.sumOf { it.totalClips }
        if (total == 0) return 0f
        val done = jobs.sumOf { (it.fraction * it.totalClips).toDouble() }
        return (done / total).toFloat().coerceIn(0f, 1f)
    }

    /** "2 of 3 videos completing": position of the current video in the queue. */
    fun completingLine(jobs: List<JobProgress>): String {
        if (jobs.isEmpty()) return "No videos in the queue"
        val finished = jobs.count { it.status == JobStatus.COMPLETED }
        val running = jobs.any { it.status == JobStatus.RUNNING }
        return if (running || finished < jobs.size) "${(finished + if (running) 1 else 0).coerceAtLeast(1)} of ${jobs.size} videos completing"
        else "All ${jobs.size} videos completed"
    }

    /** "Video 2: Exporting... (68%)". */
    fun currentLine(jobs: List<JobProgress>): String {
        val current = jobs.firstOrNull { it.status == JobStatus.RUNNING }
            ?: return if (jobs.isNotEmpty() && jobs.all { it.status == JobStatus.COMPLETED }) "All exports completed" else "Waiting to start"
        return "${current.name}: Exporting... (${Formatters.percent(current.fraction)})"
    }

    /** Notification line: "Clip 58 of 100 • 42 left". */
    fun notificationLine(job: JobProgress): String {
        val current = (job.doneClips + 1).coerceAtMost(job.totalClips)
        return "Clip $current of ${job.totalClips} • ${job.clipsLeft} left"
    }

    /** Folder subtitle on Export Folders: "(100 Clips) - Completed". */
    fun folderSubtitle(job: JobProgress): String {
        val clips = if (job.totalClips == 1) "1 Clip" else "${job.totalClips} Clips"
        return "($clips) - ${job.status.label}"
    }

    /** "Batch Queue: 3 Videos • 235 Clips". */
    fun batchSummary(videoCount: Int, clipCount: Int): String {
        val v = if (videoCount == 1) "1 Video" else "$videoCount Videos"
        val c = if (clipCount == 1) "1 Clip" else "$clipCount Clips"
        return "Batch Queue: $v • $c"
    }

    /** "Split into 6 clips, each clip 30s". */
    fun splitInfo(clips: List<ClipPlan>): String {
        if (clips.isEmpty()) return "The duration is too short."
        val first = clips.first().durationUs
        val same = clips.dropLast(1).all { it.durationUs == first }
        return if (clips.size == 1) "1 clip, ${Formatters.clipLength(first)}"
        else if (same) "Split into ${clips.size} clips, each clip ${Formatters.clipLength(first)}"
        else "Split into ${clips.size} clips"
    }
}
