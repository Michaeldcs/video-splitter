package com.videosplitter.app.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.videosplitter.app.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** "Cancel" on the progress notification: cancels everything still in the queue. */
class CancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppGraph.init(context)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { AppGraph.repository.cancelAll() } finally { pending.finish() }
        }
    }
}
