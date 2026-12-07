package com.videosplitter.app.ui.folders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videosplitter.app.AppGraph
import com.videosplitter.app.data.ClipEntity
import com.videosplitter.app.data.ExportJobEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FoldersViewModel : ViewModel() {
    private val repo = AppGraph.repository

    /** Queue order: oldest first, like the mockup (Video 1 at the top). */
    val jobs: StateFlow<List<ExportJobEntity>> = kotlinx.coroutines.flow.flow {
        repo.observeJobs().collect { list -> emit(list.sortedWith(compareBy({ it.createdAt }, { it.id }))) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun cancel(id: Long, keepFinished: Boolean) = viewModelScope.launch { repo.cancelJob(id, keepFinished) }
    fun retry(id: Long) = viewModelScope.launch { repo.retry(id) }
    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
}

class FolderDetailViewModel(jobId: Long) : ViewModel() {
    private val repo = AppGraph.repository
    val job: StateFlow<ExportJobEntity?> = repo.observeJob(jobId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val clips: StateFlow<List<ClipEntity>> = repo.observeClips(jobId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
