package com.videosplitter.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videosplitter.app.AppGraph
import com.videosplitter.app.data.ClipEntity
import com.videosplitter.app.data.ExportJobEntity
import com.videosplitter.core.JobStatus
import com.videosplitter.core.QueueMath
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeState(
    /** Jobs of the current queue session (active ones plus those finished alongside them). */
    val queue: List<ExportJobEntity> = emptyList(),
    val folderCount: Int = 0,
    val latestClips: List<ClipEntity> = emptyList(),
    /** When the finished batch's 100% card was already shown and hidden. */
    val queueSeenUntil: Long = 0L,
) {
    /** When the last job of this batch finished (0 while something is still running). */
    val batchFinishedAt: Long get() = if (hasActive) 0L else queue.maxOfOrNull { it.finishedAt ?: it.createdAt } ?: 0L

    /**
     * The Export Queue card is only on Home while an export runs, and for ~5 s after it reaches
     * 100% (also when the app is opened after it finished in the background). Then it hides
     * until the next export starts.
     */
    val showQueueCard: Boolean get() = queue.isNotEmpty() && (hasActive || batchFinishedAt > queueSeenUntil)

    val queueFraction: Float get() = QueueMath.overallFraction(queue.map { it.toProgress() })
    val currentLine: String get() = if (queue.isEmpty()) "No exports yet" else QueueMath.currentLine(queue.map { it.toProgress() })
    val completingLine: String get() = if (queue.isEmpty()) "Split a video to start" else QueueMath.completingLine(queue.map { it.toProgress() })
    val hasActive: Boolean get() = queue.any { it.status.isActive }
}

class HomeViewModel : ViewModel() {
    private val repo = AppGraph.repository

    val state: StateFlow<HomeState> = combine(repo.observeJobs(), repo.observeLatestClips(3), AppGraph.prefs.queueCardSeenUntil) { jobs, clips, seen ->
        // The "queue" shown on Home: everything still active, plus the jobs completed since the
        // oldest active one was added (so "2 of 3 videos completing" stays meaningful).
        val active = jobs.filter { it.status.isActive }
        val queue = if (active.isNotEmpty()) {
            val since = active.minOf { it.createdAt }
            jobs.filter { it.createdAt >= since && it.status != JobStatus.CANCELLED }.sortedBy { it.createdAt }
        } else {
            // Nothing running: show the last batch (jobs created within a minute of the newest).
            val newest = jobs.maxOfOrNull { it.createdAt } ?: 0L
            jobs.filter { newest - it.createdAt < 60_000 && it.status != JobStatus.CANCELLED }.sortedBy { it.createdAt }
        }
        HomeState(queue = queue, folderCount = jobs.size, latestClips = clips, queueSeenUntil = seen)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    /** Hides the finished batch's card (called 5 s after Home showed it at 100%). */
    fun dismissQueueCard(finishedAt: Long) {
        if (finishedAt > AppGraph.prefs.queueCardSeenUntil.value) AppGraph.prefs.setQueueCardSeenUntil(finishedAt)
    }
}
