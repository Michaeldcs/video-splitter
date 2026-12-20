package com.videosplitter.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.videosplitter.core.JobStatus
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ExportDao {
    @Insert abstract suspend fun insertJob(job: ExportJobEntity): Long
    @Insert abstract suspend fun insertJobs(jobs: List<ExportJobEntity>): List<Long>
    @Update abstract suspend fun updateJob(job: ExportJobEntity)

    @Query("SELECT * FROM jobs ORDER BY createdAt DESC, id DESC")
    abstract fun observeJobs(): Flow<List<ExportJobEntity>>

    @Query("SELECT * FROM jobs WHERE id = :id")
    abstract fun observeJob(id: Long): Flow<ExportJobEntity?>

    @Query("SELECT * FROM jobs WHERE id = :id")
    abstract suspend fun job(id: Long): ExportJobEntity?

    @Query("SELECT status FROM jobs WHERE id = :id")
    abstract fun observeStatus(id: Long): Flow<JobStatus?>

    /** Oldest queued job first: the queue runs in the order videos were added. */
    @Query("SELECT * FROM jobs WHERE status = 'QUEUED' ORDER BY createdAt ASC, id ASC LIMIT 1")
    abstract suspend fun nextQueued(): ExportJobEntity?

    @Query("SELECT * FROM jobs WHERE status IN ('QUEUED','RUNNING','WAITING') ORDER BY createdAt ASC, id ASC")
    abstract suspend fun activeJobs(): List<ExportJobEntity>

    @Query("SELECT COUNT(*) FROM jobs WHERE status IN ('QUEUED','RUNNING')")
    abstract suspend fun pendingCount(): Int

    /** A job left RUNNING means the process died mid-way: put it back in the queue to resume. */
    @Query("UPDATE jobs SET status = 'QUEUED' WHERE status = 'RUNNING'")
    abstract suspend fun requeueInterrupted()

    @Query("UPDATE jobs SET status = :status WHERE id = :id")
    abstract suspend fun setStatus(id: Long, status: JobStatus)

    @Query("UPDATE jobs SET status = 'CANCELLED', finishedAt = :now WHERE status IN ('QUEUED','RUNNING','WAITING')")
    abstract suspend fun cancelAllActive(now: Long)

    @Query("UPDATE jobs SET doneClips = :done, currentFraction = :fraction WHERE id = :id")
    abstract suspend fun setProgress(id: Long, done: Int, fraction: Float)

    @Query("DELETE FROM jobs WHERE id = :id")
    abstract suspend fun deleteJob(id: Long)

    @Query("SELECT folderName FROM jobs")
    abstract suspend fun folderNames(): List<String>

    @Query("SELECT COUNT(*) FROM jobs WHERE kind = :kind")
    abstract suspend fun countKind(kind: JobKind): Int

    // --- clips ---
    @Insert abstract suspend fun insertClips(clips: List<ClipEntity>)
    @Update abstract suspend fun updateClip(clip: ClipEntity)

    @Query("SELECT * FROM clips WHERE jobId = :jobId ORDER BY clipIndex")
    abstract suspend fun clips(jobId: Long): List<ClipEntity>

    @Query("SELECT * FROM clips WHERE jobId = :jobId ORDER BY clipIndex")
    abstract fun observeClips(jobId: Long): Flow<List<ClipEntity>>

    @Query("SELECT * FROM clips WHERE done = 1 ORDER BY id DESC LIMIT :limit")
    abstract fun observeLatestClips(limit: Int): Flow<List<ClipEntity>>

    @Query("DELETE FROM clips WHERE jobId = :jobId")
    abstract suspend fun deleteClips(jobId: Long)

    // --- status sequence ---
    @Insert abstract suspend fun insertStatusItem(item: StatusItemEntity): Long
    @Insert abstract suspend fun insertStatusItems(items: List<StatusItemEntity>)
    @Update abstract suspend fun updateStatusItem(item: StatusItemEntity)
    @Update abstract suspend fun updateStatusItems(items: List<StatusItemEntity>)

    @Query("SELECT * FROM status_items WHERE jobId = :jobId ORDER BY sortOrder ASC, id ASC")
    abstract fun observeStatusItems(jobId: Long): Flow<List<StatusItemEntity>>

    @Query("SELECT * FROM status_items WHERE jobId = :jobId ORDER BY sortOrder ASC, id ASC")
    abstract suspend fun statusItems(jobId: Long): List<StatusItemEntity>

    @Query("DELETE FROM status_items WHERE id = :id")
    abstract suspend fun deleteStatusItem(id: Long)

    @Query("UPDATE jobs SET statusType = :type WHERE id = :id")
    abstract suspend fun setStatusType(id: Long, type: String)

    @Query("UPDATE jobs SET scheduledAt = :at WHERE id = :id")
    abstract suspend fun setScheduledAt(id: Long, at: Long?)

    @Query("SELECT * FROM jobs WHERE scheduledAt IS NOT NULL AND scheduledAt > :now")
    abstract suspend fun futureScheduledJobs(now: Long): List<ExportJobEntity>

    @Transaction
    open suspend fun replaceClips(jobId: Long, clips: List<ClipEntity>) {
        deleteClips(jobId)
        insertClips(clips)
    }
}
