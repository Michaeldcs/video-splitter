package com.videosplitter.app.work

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.videosplitter.app.AppGraph
import com.videosplitter.app.MainActivity
import com.videosplitter.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * "Agendar" for a status sequence: an exact alarm (setAlarmClock, so it rings like the
 * clock app and needs no special permission) plus a notification at the chosen time.
 * Tapping the notification opens that folder, in the saved order, ready to share.
 */
object StatusAlarm {
    const val CHANNEL = "status_schedule"
    private const val EXTRA_JOB = "status_job_id"
    private const val EXTRA_LABEL = "status_label"

    private fun pendingIntent(context: Context, jobId: Long, label: String): PendingIntent {
        val intent = Intent(context, StatusAlarmReceiver::class.java).apply {
            putExtra(EXTRA_JOB, jobId)
            putExtra(EXTRA_LABEL, label)
        }
        return PendingIntent.getBroadcast(
            context, (50_000 + jobId).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun schedule(context: Context, jobId: Long, label: String, atMillis: Long) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val showIntent = PendingIntent.getActivity(
            context, (60_000 + jobId).toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(ExportNotifications.EXTRA_OPEN_JOB, jobId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, showIntent), pendingIntent(context, jobId, label))
        }
    }

    fun cancel(context: Context, jobId: Long, label: String) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching { am.cancel(pendingIntent(context, jobId, label)) }
    }

    fun notifyDue(context: Context, jobId: Long, label: String) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Lembrete de Status", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Avisa na hora de postar a sequência de status agendada"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 600)
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), null)
            },
        )
        val open = PendingIntent.getActivity(
            context, (60_000 + jobId).toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(ExportNotifications.EXTRA_OPEN_JOB, jobId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_done)
            .setContentTitle("⏰ Hora de postar os Status!")
            .setContentText("$label está pronto, na ordem que você organizou. Toca pra abrir e compartilhar.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$label está pronto, na ordem que você organizou. Toca pra abrir e apertar “Compartilhar Status”."))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Abrir e compartilhar", open)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(70_000 + jobId.toInt(), n) }
    }

    /** After a reboot, re-arm every future schedule saved in the database. */
    fun rescheduleAll(context: Context) {
        AppGraph.init(context)
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                AppGraph.database.exportDao().futureScheduledJobs(System.currentTimeMillis()).forEach { job ->
                    job.scheduledAt?.let { schedule(context, job.id, job.label, it) }
                }
            }
        }
    }
}

class StatusAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val jobId = intent.getLongExtra("status_job_id", -1L)
        val label = intent.getStringExtra("status_label") ?: "Seus status"
        if (jobId > 0) StatusAlarm.notifyDue(context, jobId, label)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) StatusAlarm.rescheduleAll(context)
    }
}
