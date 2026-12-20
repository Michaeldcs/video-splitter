package com.videosplitter.app

import android.content.Context
import android.net.Uri
import com.videosplitter.app.data.AppDatabase
import com.videosplitter.app.data.ExportRepository
import kotlinx.coroutines.flow.MutableStateFlow

/** Tiny manual service locator (no DI framework needed for an app this size). */
object AppGraph {
    lateinit var appContext: Context
        private set
    val database: AppDatabase by lazy { AppDatabase.create(appContext) }
    val repository: ExportRepository by lazy { ExportRepository(appContext, database.exportDao()) }
    val prefs: Prefs by lazy { Prefs(appContext) }

    /** Videos picked on Home (or shared from another app), handed to the Split / Audio screens. */
    val pendingSelection = MutableStateFlow<List<Uri>>(emptyList())
    val pendingDraft = MutableStateFlow<com.videosplitter.app.data.Draft?>(null)

    /** True when videos were shared into the app from another app: open the Split screen. */
    val sharedIntoApp = MutableStateFlow(false)

    /** Set by a notification tap: open this folder once the UI is ready. */
    val pendingOpenJob = MutableStateFlow<Long?>(null)

    fun init(context: Context) {
        appContext = context.applicationContext
    }
}
