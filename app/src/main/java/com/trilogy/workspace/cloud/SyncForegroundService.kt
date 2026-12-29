package com.trilogy.workspace.cloud

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.trilogy.workspace.MainActivity
import com.trilogy.workspace.data.LocalRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Foreground Service untuk sinkronisasi latar belakang dengan notifikasi progres real-time.
 * Kompatibel dengan Android 14 (API 34) foregroundServiceType="dataSync".
 */
class SyncForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val forceFull = intent?.getBooleanExtra(EXTRA_FORCE_FULL, false) ?: false
        val startMsg = if (forceFull) "Menarik ulang seluruh data…" else "Sinkronisasi delta dimulai…"
        val notification = buildNotification("Trilogy Sync", startMsg, ongoing = true, progress = -1)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID_PROGRESS, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID_PROGRESS, notification)
        }

        emitEvent(status = startMsg, running = true, finished = false)

        scope.launch {
            val store = SecureStore(applicationContext)
            val repo = LocalRepository(applicationContext)
            val client = SupabaseClient(store)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val result = client.runFullSync(repo, store.passphrase, forceFullPull = forceFull) { progressText ->
                val pct = parsePercent(progressText)
                nm.notify(
                    NOTIF_ID_PROGRESS,
                    buildNotification("Trilogy Sync Berjalan", progressText, ongoing = true, progress = pct)
                )
                emitEvent(status = progressText, running = true, finished = false)
            }

            result.onSuccess { s ->
                store.lastSyncAt = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                store.lastFullBackupMillis = System.currentTimeMillis()
                val doneMsg = if (s.decryptErrors > 0) {
                    "Tersinkron (\u2191${s.pushedCount}), ${s.decryptErrors} record gagal dekripsi (cek passphrase)."
                } else {
                    "Sync selesai! \u2191${s.pushedCount} push · Planer ${s.planerCount}, Keuangan ${s.keuanganCount}, Catatan ${s.catatanCount}."
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                nm.notify(NOTIF_ID_DONE, buildNotification("Trilogy Sync Selesai", doneMsg, ongoing = false, progress = -1))
                emitEvent(status = doneMsg, running = false, finished = true)
            }.onFailure { err ->
                val failMsg = "Sync gagal: ${err.message ?: "Error tidak diketahui"}"
                stopForeground(STOP_FOREGROUND_REMOVE)
                nm.notify(NOTIF_ID_DONE, buildNotification("Trilogy Sync Gagal", failMsg, ongoing = false, progress = -1))
                emitEvent(status = failMsg, running = false, finished = true)
            }
            stopSelf(startId)
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun parsePercent(msg: String): Int {
        val m = Regex("\\((\\d+)/(\\d+)\\)").find(msg) ?: return -1
        val cur = m.groupValues[1].toIntOrNull() ?: return -1
        val tot = m.groupValues[2].toIntOrNull() ?: return -1
        return if (tot > 0) ((cur * 100) / tot).coerceIn(0, 100) else -1
    }

    private fun emitEvent(status: String, running: Boolean, finished: Boolean) {
        val b = Intent(ACTION_SYNC_EVENT).apply {
            setPackage(packageName)
            putExtra(EXTRA_STATUS, status)
            putExtra(EXTRA_RUNNING, running)
            putExtra(EXTRA_FINISHED, finished)
        }
        sendBroadcast(b)
    }

    private fun buildNotification(
        title: String,
        text: String,
        ongoing: Boolean,
        progress: Int
    ): android.app.Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (ongoing) {
            if (progress in 0..100) builder.setProgress(100, progress, false)
            else builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "trilogy_sync_progress"
        const val ACTION_SYNC_EVENT = "com.trilogy.workspace.ACTION_SYNC_EVENT"
        const val EXTRA_FORCE_FULL = "force_full"
        const val EXTRA_STATUS = "status"
        const val EXTRA_RUNNING = "running"
        const val EXTRA_FINISHED = "finished"
        private const val NOTIF_ID_PROGRESS = 7101
        private const val NOTIF_ID_DONE = 7102

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val ch = NotificationChannel(
                        CHANNEL_ID,
                        "Progress Sinkronisasi Cloud",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Menampilkan progres sinkronisasi data Trilogy di latar belakang."
                    }
                    nm.createNotificationChannel(ch)
                }
            }
        }

        fun start(context: Context, forceFullPull: Boolean) {
            ensureChannel(context)
            val intent = Intent(context, SyncForegroundService::class.java).apply {
                putExtra(EXTRA_FORCE_FULL, forceFullPull)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
