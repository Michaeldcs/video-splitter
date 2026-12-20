package com.videosplitter.app.work

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.videosplitter.app.AppGraph
import com.videosplitter.app.data.ClipEntity
import com.videosplitter.app.data.ExportDao
import com.videosplitter.app.data.ExportJobEntity
import com.videosplitter.app.data.JobKind
import com.videosplitter.app.data.ModeType
import com.videosplitter.app.data.audioOptions
import com.videosplitter.app.data.splitMode
import com.videosplitter.app.engine.AudioExtractEngine
import com.videosplitter.app.engine.LookSpec
import com.videosplitter.app.media.copyFileInto
import com.videosplitter.app.engine.OverlaySpec
import com.videosplitter.app.engine.StreamCopyEngine
import com.videosplitter.app.engine.TranscodeEngine
import com.videosplitter.app.media.OutputHandle
import com.videosplitter.app.media.OutputStore
import com.videosplitter.app.media.VideoProbe
import com.videosplitter.core.Adjustments
import com.videosplitter.core.AudioMath
import com.videosplitter.core.JobProgress
import com.videosplitter.core.JobStatus
import com.videosplitter.core.KeyframeSnapper
import com.videosplitter.core.LayerCodec
import com.videosplitter.core.ParallelProgress
import com.videosplitter.core.Parallelism
import com.videosplitter.core.OutputNaming
import com.videosplitter.core.QueueMath
import com.videosplitter.core.Resolution
import com.videosplitter.core.Size
import com.videosplitter.core.SplitPlanner
import com.videosplitter.core.VideoEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.cancellation.CancellationException

/**
 * Drains the export queue in the background, one video at a time, as a foreground worker
 * (survives leaving the app and the screen turning off). Stream-copy clips of a video run a few
 * at a time; re-encoded clips run one by one. Every finished clip is recorded in Room as soon as
 * it is written, so a restarted worker resumes without redoing clips.
 */
class ExportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val dao: ExportDao get() = AppGraph.database.exportDao()
    @Volatile private var snapshot = ExportSnapshot("Preparing export…", "Starting", "", 0f)

    override suspend fun getForegroundInfo(): ForegroundInfo = ExportNotifications.foregroundInfo(applicationContext, snapshot)

    override suspend fun doWork(): Result = coroutineScope {
        AppGraph.init(applicationContext)
        dao.requeueInterrupted()
        if (dao.pendingCount() == 0) return@coroutineScope Result.success()
        runCatching { setForeground(ExportNotifications.foregroundInfo(applicationContext, snapshot)) }

        // Little cutting animation: refresh the notification a few times per second.
        val ticker = launch {
            var frame = 0
            while (isActive) {
                ExportNotifications.update(applicationContext, snapshot, frame++)
                if (frame % 2 == 0) runCatching { flushProgress() }
                delay(450)
            }
        }
        try {
            while (!isStopped) {
                val job = dao.nextQueued() ?: break
                runJob(job)
            }
        } finally {
            ticker.cancel()
        }
        Result.success()
    }

    private suspend fun runJob(initial: ExportJobEntity) {
        var job = initial.copy(status = JobStatus.RUNNING)
        dao.updateJob(job)
        val cancelled = AtomicBoolean(false)
        val partials = PartialOutputs()
        coroutineScope {
            val watcher = launch {
                dao.observeStatus(job.id).collect { if (it == JobStatus.CANCELLED || it == null) cancelled.set(true) }
            }
            try {
                when (job.kind) {
                    JobKind.SPLIT -> runSplit(job, cancelled, partials)
                    JobKind.AUDIO -> runAudio(job, cancelled, partials)
                }
                pendingProgress = null
                job = dao.job(job.id) ?: return@coroutineScope
                if (cancelled.get()) {
                    onCancelled(job, partials)
                } else {
                    dao.updateJob(job.copy(status = JobStatus.COMPLETED, finishedAt = System.currentTimeMillis(), currentFraction = 0f, doneClips = job.totalClips))
                    ExportNotifications.completed(applicationContext, job.id, job.label, job.totalClips, job.kind == JobKind.AUDIO)
                }
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    val fresh = dao.job(job.id)
                    if (cancelled.get() || fresh == null || fresh.status == JobStatus.CANCELLED) {
                        if (fresh != null) onCancelled(fresh, partials)
                    } else {
                        // Stopped by the system: delete the half-written clip, resume later.
                        partials.deleteAll()
                        dao.setStatus(job.id, JobStatus.QUEUED)
                    }
                }
                if (isStopped) throw e
            } catch (e: Throwable) {
                partials.deleteAll()
                val msg = friendlyError(e)
                dao.job(job.id)?.let { dao.updateJob(it.copy(status = JobStatus.FAILED, errorMessage = msg, finishedAt = System.currentTimeMillis())) }
                ExportNotifications.failed(applicationContext, job.id, job.label, msg)
            } finally {
                watcher.cancel()
            }
        }
    }

    private suspend fun onCancelled(job: ExportJobEntity, partials: PartialOutputs) {
        partials.deleteAll()
        if (!job.keptFinishedOnCancel) {
            dao.clips(job.id).filter { it.done }.forEach { c ->
                c.uri?.let { runCatching { applicationContext.contentResolver.delete(Uri.parse(it), null, null) } }
            }
            dao.deleteClips(job.id)
        } else {
            // Only the finished clips stay listed.
            val finished = dao.clips(job.id).filter { it.done }
            dao.replaceClips(job.id, finished.map { it.copy(id = 0) })
        }
        dao.updateJob(job.copy(status = JobStatus.CANCELLED, currentFraction = 0f, finishedAt = job.finishedAt ?: System.currentTimeMillis()))
    }

    // ------------------------------------------------------------------ split

    private suspend fun runSplit(initial: ExportJobEntity, cancelled: AtomicBoolean, partials: PartialOutputs) {
        var job = initial
        val ctx = applicationContext
        val source = Uri.parse(job.sourceUri)
        val resolution = Resolution.fromLabel(job.resolution)
        val displayW = if (job.rotation % 180 == 0) job.width else job.height
        val displayH = if (job.rotation % 180 == 0) job.height else job.width
        val target: Size? = if (displayW > 0 && displayH > 0) resolution.targetSize(displayW, displayH) else null
        val needsTranscode = target != null || job.hasOverlay || job.hasColorChange

        if (!job.planned) {
            var plans = SplitPlanner.plan(job.durationUs, job.splitMode(), job.sizeBytes)
            if (!needsTranscode) {
                val keys = withContext(Dispatchers.IO) { VideoProbe.keyframes(ctx, source) }
                plans = KeyframeSnapper.snap(plans, keys, job.durationUs)
            }
            // Parts the user deleted on the timeline are not exported; the rest renumber.
            val excluded = job.excludedClips.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
            if (excluded.isNotEmpty()) {
                plans = plans.filter { it.index !in excluded }.mapIndexed { i, plan -> plan.copy(index = i + 1) }
            }
            val bySize = job.modeType == ModeType.FILE_SIZE
            val clips = plans.map {
                ClipEntity(
                    jobId = job.id,
                    clipIndex = it.index,
                    ranges = ClipEntity.encodeRanges(it.ranges),
                    durationUs = it.durationUs,
                    fileName = OutputNaming.clipFileName(it.index, plans.size, bySize),
                )
            }
            dao.replaceClips(job.id, clips)
            job = job.copy(planned = true, totalClips = clips.size, doneClips = 0)
            dao.updateJob(job)
        }

        val clips = dao.clips(job.id)
        val pending = clips.filter { !it.done }
        val progress = ParallelProgress(clips.size, clips.size - pending.size)
        val layers = LayerCodec.decode(job.layers)
        val look = LookSpec(
            effect = runCatching { VideoEffect.valueOf(job.effect) }.getOrDefault(VideoEffect.NONE),
            adjustments = Adjustments(job.brightness, job.contrast, job.saturation),
        )
        val transcoder = TranscodeEngine(ctx)
        val stop = { cancelled.get() || isStopped }

        suspend fun finish(clip: ClipEntity, handle: OutputHandle) {
            val size = withContext(Dispatchers.IO) { handle.publish() }
            partials.remove(handle)
            dao.updateClip(clip.copy(done = true, uri = handle.uri.toString(), sizeBytes = size))
            progress.complete(clip.clipIndex)
            dao.setProgress(job.id, progress.done, progress.currentFraction())
            publish(job, progress.done, progress.currentFraction())
        }

        suspend fun transcode(clip: ClipEntity) {
            val handle = withContext(Dispatchers.IO) { OutputStore.createVideo(ctx, job.folderName, clip.fileName) }
            partials.add(handle)
            val request = TranscodeEngine.Request(
                source = source,
                ranges = clip.timeRanges(),
                outputSize = target,
                sourceDisplaySize = Size(maxOf(2, displayW), maxOf(2, displayH)),
                videoBitrate = target?.let { resolution.videoBitrate(it) },
                overlay = OverlaySpec(layers = layers, clipNumber = clip.clipIndex, counterCircle = job.clipSequence),
                look = look,
                hasAudio = true,
            )
            val temp = File(ctx.cacheDir, "export_${job.id}_${clip.clipIndex}.mp4")
            try {
                runCancellable(cancelled) {
                    transcoder.export(request, temp) { f ->
                        progress.update(clip.clipIndex, f)
                        publish(job, progress.done, progress.currentFraction())
                    }
                }
                withContext(Dispatchers.IO) { handle.copyFileInto(temp) }
            } finally {
                temp.delete()
            }
            finish(clip, handle)
        }

        val needEncode = ArrayList<ClipEntity>()
        if (needsTranscode) {
            needEncode += pending
        } else {
            // Original resolution and nothing drawn: copy the compressed samples (no re-encode).
            // Each clip has its own extractor + muxer, so a few clips run side by side.
            val lowRam = ctx.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
            val workers = Parallelism.streamCopyWorkers(Runtime.getRuntime().availableProcessors(), pending.size, lowRam)
            val gate = Semaphore(workers)
            val copyEngine = StreamCopyEngine(ctx)
            val fallback = Collections.synchronizedList(ArrayList<ClipEntity>())
            publish(job, progress.done, 0f)
            coroutineScope {
                for (clip in pending) {
                    launch(Dispatchers.IO) {
                        gate.withPermit {
                            if (stop()) return@withPermit
                            val handle = OutputStore.createVideo(ctx, job.folderName, clip.fileName)
                            partials.add(handle)
                            try {
                                handle.openForWrite().use { pfd ->
                                    copyEngine.writeClip(source, clip.timeRanges(), pfd.fileDescriptor, job.rotation, { f ->
                                        progress.update(clip.clipIndex, f)
                                        publish(job, progress.done, progress.currentFraction())
                                    }, stop)
                                }
                            } catch (e: StreamCopyEngine.UnsupportedForCopy) {
                                // e.g. a codec MP4 cannot hold: this clip is re-encoded instead.
                                handle.delete()
                                partials.remove(handle)
                                progress.abandon(clip.clipIndex)
                                fallback += clip
                                return@withPermit
                            }
                            finish(clip, handle)
                        }
                    }
                }
            }
            needEncode += fallback.sortedBy { it.clipIndex }
        }
        // Re-encoding uses the hardware encoder, which phones only have one or two of: one clip at a time.
        for (clip in needEncode) {
            if (stop()) break
            publish(job, progress.done, 0f)
            transcode(clip)
        }
    }

    // ------------------------------------------------------------------ audio

    private suspend fun runAudio(initial: ExportJobEntity, cancelled: AtomicBoolean, partials: PartialOutputs) {
        var job = initial
        val ctx = applicationContext
        val options = job.audioOptions()
        val segments = AudioMath.segments(job.durationUs, options.split)
        if (!job.planned) {
            val clips = segments.mapIndexed { i, r ->
                ClipEntity(
                    jobId = job.id, clipIndex = i + 1,
                    ranges = ClipEntity.encodeRanges(listOf(r)),
                    durationUs = r.durationUs,
                    fileName = OutputNaming.audioFileName(job.displayName, i + 1, segments.size, options.format),
                )
            }
            dao.replaceClips(job.id, clips)
            job = job.copy(planned = true, totalClips = clips.size)
            dao.updateJob(job)
        }
        val clips = dao.clips(job.id).sortedBy { it.clipIndex }
        val skip = clips.filter { it.done }.map { it.clipIndex - 1 }.toSet()
        var done = skip.size
        val handles = HashMap<Int, OutputHandle>()
        val engine = AudioExtractEngine(ctx)
        withContext(Dispatchers.IO) {
            engine.extract(
                source = Uri.parse(job.sourceUri),
                format = options.format,
                kbps = options.quality.kbps,
                segments = segments,
                skip = skip,
                opener = { index ->
                    val h = OutputStore.createAudio(ctx, job.folderName, clips[index].fileName, options.format.mimeType)
                    handles[index] = h
                    partials.add(h)
                    h.openForWrite()
                },
                onSegmentDone = { index ->
                    val h = handles.remove(index) ?: return@extract
                    val size = h.publish()
                    partials.remove(h)
                    kotlinx.coroutines.runBlocking {
                        dao.updateClip(clips[index].copy(done = true, uri = h.uri.toString(), sizeBytes = size))
                        done++
                        dao.setProgress(job.id, done, 0f)
                    }
                    publish(job, done, 0f)
                },
                onProgress = { f ->
                    // Overall fraction of the remaining audio -> show it as progress of the current file.
                    val total = segments.size.coerceAtLeast(1)
                    val within = (f * total - done).coerceIn(0f, 1f)
                    publish(job, done, within)
                },
                isCancelled = { cancelled.get() || isStopped },
            )
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Clips being written right now (several during parallel stream copy); deleted on cancel/failure. */
    class PartialOutputs {
        private val set = Collections.synchronizedSet(LinkedHashSet<OutputHandle>())
        fun add(h: OutputHandle) { set += h }
        fun remove(h: OutputHandle) { set -= h }
        fun deleteAll() {
            val all = synchronized(set) { set.toList().also { set.clear() } }
            all.forEach { runCatching { it.delete() } }
        }
    }

    /** Latest progress, written to Room by the ticker (never blocks the engine threads). */
    private data class PendingProgress(val jobId: Long, val done: Int, val fraction: Float)
    @Volatile private var pendingProgress: PendingProgress? = null
    @Volatile private var queueLine: String = ""

    /** Updates the notification snapshot; Room is updated by [flushProgress]. */
    private fun publish(job: ExportJobEntity, done: Int, fraction: Float) {
        val p = JobProgress(job.label, JobStatus.RUNNING, job.totalClips, done, fraction)
        val verb = if (job.kind == JobKind.AUDIO) "Extracting audio" else "Splitting"
        snapshot = ExportSnapshot(
            title = "$verb ${job.label}",
            clipLine = QueueMath.notificationLine(p),
            queueLine = queueLine,
            fraction = p.fraction,
        )
        pendingProgress = PendingProgress(job.id, done, fraction)
    }

    private suspend fun flushProgress() {
        val p = pendingProgress ?: return
        pendingProgress = null
        dao.setProgress(p.jobId, p.done, p.fraction)
        val active = dao.activeJobs()
        queueLine = if (active.size <= 1) "" else "${active.size - 1} more in queue"
    }

    private suspend fun runCancellable(flag: AtomicBoolean, block: suspend () -> Unit) = coroutineScope {
        val work = async { block() }
        val watch = launch {
            while (isActive) {
                if (flag.get() || isStopped) { work.cancel(); break }
                delay(200)
            }
        }
        try { work.await() } finally { watch.cancel() }
    }

    private fun friendlyError(e: Throwable): String {
        val m = e.message ?: e.javaClass.simpleName
        return when {
            e is SecurityException -> "Video Splitter lost access to this video. Pick it again and retry."
            m.contains("ENOSPC", true) || m.contains("No space", true) -> "Not enough storage space."
            else -> m.take(200)
        }
    }
}
