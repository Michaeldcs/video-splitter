package com.videosplitter.app.work

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.videosplitter.app.MainActivity
import com.videosplitter.app.R
import com.videosplitter.core.Formatters

/** Snapshot shown in the progress notification. */
data class ExportSnapshot(
    val title: String,
    val clipLine: String,
    val queueLine: String,
    val fraction: Float,
)

object ExportNotifications {
    const val CHANNEL_PROGRESS = "export_progress"
    const val CHANNEL_DONE = "export_done"
    const val PROGRESS_ID = 4242
    const val EXTRA_OPEN_JOB = "open_job"
    const val EXTRA_OPEN_FOLDERS = "open_folders"

    private val frames = intArrayOf(R.drawable.ic_cut_frame_0, R.drawable.ic_cut_frame_1, R.drawable.ic_cut_frame_2, R.drawable.ic_cut_frame_1)

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, context.getString(R.string.channel_progress), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.channel_progress_desc)
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, context.getString(R.string.channel_done), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.channel_done_desc)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 60, 80, 60)
            },
        )
    }

    private fun openAppIntent(context: Context, jobId: Long?): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (jobId != null) putExtra(EXTRA_OPEN_JOB, jobId) else putExtra(EXTRA_OPEN_FOLDERS, true)
        }
        return PendingIntent.getActivity(context, (jobId ?: 0L).toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun cancelIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(context, 1, Intent(context, CancelReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun progress(context: Context, s: ExportSnapshot, frame: Int): Notification {
        val percent = Formatters.percent(s.fraction)
        val rv = RemoteViews(context.packageName, R.layout.notification_progress).apply {
            setImageViewResource(R.id.cut_anim, frames[frame.mod(frames.size)])
            setTextViewText(R.id.title, s.title)
            setTextViewText(R.id.percent, percent)
            setTextViewText(R.id.text, if (s.queueLine.isBlank()) s.clipLine else "${s.clipLine} · ${s.queueLine}")
            setProgressBar(R.id.progress, 1000, (s.fraction * 1000).toInt(), false)
        }
        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_scissors)
            .setContentTitle(s.title)
            .setContentText("${s.clipLine} · $percent")
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(rv)
            .setCustomBigContentView(rv)
            .setProgress(1000, (s.fraction * 1000).toInt(), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(context, null))
            .addAction(0, context.getString(R.string.action_cancel), cancelIntent(context))
            .build()
    }

    fun foregroundInfo(context: Context, s: ExportSnapshot, frame: Int = 0): ForegroundInfo {
        val n = progress(context, s, frame)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            ForegroundInfo(PROGRESS_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(PROGRESS_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(PROGRESS_ID, n)
        }
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun update(context: Context, s: ExportSnapshot, frame: Int) {
        if (!canNotify(context)) return
        runCatching { NotificationManagerCompat.from(context).notify(PROGRESS_ID, progress(context, s, frame)) }
    }

    /** "✅ Video 1 completed — 100 clips" with an Open action. */
    fun completed(context: Context, jobId: Long, label: String, clips: Int, isAudio: Boolean) {
        if (!canNotify(context)) return
        val what = if (isAudio) (if (clips == 1) "1 audio file" else "$clips audio files") else (if (clips == 1) "1 clip" else "$clips clips")
        val open = openAppIntent(context, jobId)
        val n = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_done)
            .setContentTitle("✅ $label completed — $what")
            .setContentText("Saved in Video Splitter. Tap to open.")
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, context.getString(R.string.action_open), open)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(1000 + jobId.toInt(), n) }
    }

    fun failed(context: Context, jobId: Long, label: String, message: String) {
        if (!canNotify(context)) return
        val n = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_scissors)
            .setContentTitle("$label could not be exported")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context, jobId))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(1000 + jobId.toInt(), n) }
    }
}
