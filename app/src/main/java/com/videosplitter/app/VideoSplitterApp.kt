package com.videosplitter.app

import android.app.Application
import com.videosplitter.app.work.ExportNotifications
import com.videosplitter.app.work.ExportScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VideoSplitterApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        ExportNotifications.createChannels(this)
        // If the process was killed while exporting, make sure the queue picks up where it stopped.
        appScope.launch {
            if (AppGraph.database.exportDao().activeJobs().isNotEmpty()) ExportScheduler.enqueue(this@VideoSplitterApp)
        }
    }
}
