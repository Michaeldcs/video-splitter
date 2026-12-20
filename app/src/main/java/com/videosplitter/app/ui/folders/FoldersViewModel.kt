package com.videosplitter.app.ui.folders

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.videosplitter.app.AppGraph
import com.videosplitter.app.data.ClipEntity
import com.videosplitter.app.data.ExportJobEntity
import com.videosplitter.app.data.StatusItemEntity
import com.videosplitter.app.data.StatusItemKind
import com.videosplitter.app.media.VideoProbe
import com.videosplitter.app.work.StatusAlarm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

class FolderDetailViewModel(private val jobId: Long) : ViewModel() {
    private val repo = AppGraph.repository
    private val dao = AppGraph.database.exportDao()
    val job: StateFlow<ExportJobEntity?> = repo.observeJob(jobId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val clips: StateFlow<List<ClipEntity>> = repo.observeClips(jobId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val statusItems: StateFlow<List<StatusItemEntity>> =
        dao.observeStatusItems(jobId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // Keep the status sequence in sync with the exported clips: new clips are
        // appended in clip order; clips the user removed stay removed.
        viewModelScope.launch {
            repo.observeClips(jobId).collect { clipList -> syncClips(clipList) }
        }
    }

    private suspend fun syncClips(clipList: List<ClipEntity>) {
        val job = dao.job(jobId) ?: return
        if (job.kind != com.videosplitter.app.data.JobKind.SPLIT) return
        val hidden = job.hiddenClipIds.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()
        val existing = dao.statusItems(jobId)
        val knownClipIds = existing.mapNotNull { it.clipId }.toSet()
        val missing = clipList.filter { it.id !in knownClipIds && it.id !in hidden }
        var next = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.insertStatusItems(missing.map { clip ->
            StatusItemEntity(
                jobId = jobId, sortOrder = next++, kind = StatusItemKind.CLIP,
                clipId = clip.id, title = "Clip ${clip.clipIndex}",
            )
        })
        syncInsertions(job, clipList)
    }

    /**
     * Photo/video inserted between parts on the timeline ("+") joins the posting
     * sequence right after that part. Runs once per inserted file (matched by Uri).
     */
    private suspend fun syncInsertions(job: ExportJobEntity, clipList: List<ClipEntity>) {
        if (job.insertions.isBlank()) return
        val entries = job.insertions.split(';').mapNotNull { entry ->
            val parts = entry.split('|', limit = 3)
            if (parts.size < 3) null else Triple(parts[0].toIntOrNull() ?: return@mapNotNull null, parts[1], parts[2])
        }
        if (entries.isEmpty()) return
        var items = dao.statusItems(jobId)
        val knownUris = items.mapNotNull { it.uri }.toSet()
        val clipsByIndex = clipList.associateBy { it.clipIndex }
        for ((afterPart, kind, uri) in entries) {
            if (uri in knownUris) continue
            // Deleted parts renumber clips, so afterPart may point past the end: append then.
            val anchorClip = clipsByIndex[afterPart] ?: clipList.lastOrNull()
            val anchorItem = anchorClip?.let { c -> items.firstOrNull { it.clipId == c.id } }
            val insertAt = (anchorItem?.sortOrder ?: (items.maxOfOrNull { it.sortOrder } ?: -1)) + 1
            val shifted = items.filter { it.sortOrder >= insertAt }.map { it.copy(sortOrder = it.sortOrder + 1) }
            if (shifted.isNotEmpty()) dao.updateStatusItems(shifted)
            dao.insertStatusItem(
                StatusItemEntity(
                    jobId = jobId, sortOrder = insertAt,
                    kind = when (kind) {
                        "VIDEO" -> StatusItemKind.VIDEO
                        "TEXT" -> StatusItemKind.TEXT
                        else -> StatusItemKind.IMAGE
                    },
                    uri = if (kind == "TEXT") null else uri,
                    text = if (kind == "TEXT") uri else "",
                    title = when (kind) {
                        "VIDEO" -> "Vídeo inserido"
                        "TEXT" -> "Status em texto"
                        else -> "Foto inserida"
                    },
                ),
            )
            items = dao.statusItems(jobId)
        }
    }

    fun setStatusType(type: String) = viewModelScope.launch { dao.setStatusType(jobId, type) }

    /** Persists the dragged order; the 01, 02, 03 numbers follow the new positions. */
    fun reorder(orderedIds: List<Long>) = viewModelScope.launch {
        val items = dao.statusItems(jobId).associateBy { it.id }
        val updated = orderedIds.mapIndexedNotNull { index, id -> items[id]?.copy(sortOrder = index) }
        if (updated.isNotEmpty()) dao.updateStatusItems(updated)
    }

    fun importFromGallery(context: Context, uris: List<Uri>) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        val existing = dao.statusItems(jobId)
        var next = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val newItems = withContext(Dispatchers.IO) {
            uris.map { uri ->
                val mime = context.contentResolver.getType(uri).orEmpty()
                val isVideo = mime.startsWith("video/")
                var name = if (isVideo) "Vídeo importado" else "Imagem importada"
                var size = 0L
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val si = c.getColumnIndex(OpenableColumns.SIZE)
                            if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                            if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                        }
                    }
                }
                val duration = if (isVideo) runCatching { VideoProbe.probe(context, uri).durationUs }.getOrDefault(0L) else 0L
                StatusItemEntity(
                    jobId = jobId, sortOrder = next++,
                    kind = if (isVideo) StatusItemKind.VIDEO else StatusItemKind.IMAGE,
                    uri = uri.toString(), title = name, durationUs = duration, sizeBytes = size,
                )
            }
        }
        dao.insertStatusItems(newItems)
    }

    fun addTextStatus(text: String) = viewModelScope.launch {
        val t = text.trim()
        if (t.isEmpty()) return@launch
        val next = (dao.statusItems(jobId).maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.insertStatusItem(
            StatusItemEntity(jobId = jobId, sortOrder = next, kind = StatusItemKind.TEXT, text = t, title = "Status em texto"),
        )
    }

    fun editTextStatus(item: StatusItemEntity, text: String) = viewModelScope.launch {
        dao.updateStatusItem(item.copy(text = text.trim()))
    }

    fun removeItem(item: StatusItemEntity) = viewModelScope.launch {
        dao.deleteStatusItem(item.id)
        if (item.kind == StatusItemKind.CLIP && item.clipId != null) {
            val job = dao.job(jobId) ?: return@launch
            val hidden = (job.hiddenClipIds.split(',').mapNotNull { it.trim().toLongOrNull() } + item.clipId)
                .distinct().joinToString(",")
            dao.updateJob(job.copy(hiddenClipIds = hidden))
        }
    }

    /** Saves the schedule and arms the exact alarm + reminder notification. */
    fun schedule(context: Context, atMillis: Long) = viewModelScope.launch {
        dao.setScheduledAt(jobId, atMillis)
        val label = dao.job(jobId)?.label ?: "Video"
        StatusAlarm.schedule(context.applicationContext, jobId, label, atMillis)
    }

    fun cancelSchedule(context: Context) = viewModelScope.launch {
        dao.setScheduledAt(jobId, null)
        val label = dao.job(jobId)?.label ?: "Video"
        StatusAlarm.cancel(context.applicationContext, jobId, label)
    }
}
