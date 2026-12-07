package com.videosplitter.app.work

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager

object ExportScheduler {
    const val UNIQUE_NAME = "export-queue"

    /**
     * Starts (or chains) the background worker. One worker drains the whole queue, one video at
     * a time; if it is already running it also picks up videos added meanwhile, and the appended
     * request exits at once when nothing is left.
     */
    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<ExportWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .addTag(UNIQUE_NAME)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
