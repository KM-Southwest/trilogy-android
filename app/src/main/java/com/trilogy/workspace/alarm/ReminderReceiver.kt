package com.trilogy.workspace.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.trilogy.workspace.MainActivity
import com.trilogy.workspace.R

/**
 * BroadcastReceiver untuk menampilkan notifikasi pengingat rencana dari Walk the Talk.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmHelper.ensureChannel(context)
        val title = intent.getStringExtra(AlarmHelper.EXTRA_TITLE) ?: "Pengingat Trilogy"
        val message = intent.getStringExtra(AlarmHelper.EXTRA_MESSAGE) ?: "Saatnya cek rencanamu."
        val notifyId = intent.getIntExtra(AlarmHelper.EXTRA_NOTIFY_ID, 1001)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            notifyId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, AlarmHelper.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifyId, notification)

        // Auto-reschedule background alarm if plan is recurring
        val syncId = intent.getStringExtra(AlarmHelper.EXTRA_SYNC_ID) ?: ""
        val recurrence = intent.getStringExtra(AlarmHelper.EXTRA_RECURRENCE) ?: "Tidak"
        val rawTarget = intent.getStringExtra(AlarmHelper.EXTRA_TARGET_RAW) ?: ""
        if (syncId.isNotEmpty() && recurrence != "Tidak" && recurrence.isNotBlank()) {
            AlarmHelper.scheduleNextRecurring(context, syncId, title, recurrence, rawTarget)
        }
    }
}
