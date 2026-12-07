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
) {
    val queueFraction: Float get() = QueueMath.overallFraction(queue.map { it.toProgress() })
    val currentLine: String get() = if (queue.isEmpty()) "No exports yet" else QueueMath.currentLine(queue.map { it.toProgress() })
    val completingLine: String get() = if (queue.isEmpty()) "Split a video to start" else QueueMath.completingLine(queue.map { it.toProgress() })
    val hasActive: Boolean get() = queue.any { it.status.isActive }
}

class HomeViewModel : ViewModel() {
    private val repo = AppGraph.repository

    val state: StateFlow<HomeState> = combine(repo.observeJobs(), repo.observeLatestClips(3)) { jobs, clips ->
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
        HomeState(queue = queue, folderCount = jobs.size, latestClips = clips)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
}
