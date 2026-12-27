package com.trilogy.workspace.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Integrasi Alarm HP bawaan (`AlarmClock.ACTION_SET_ALARM`)
 * & Notifikasi Pengingat lokal (`AlarmManager` + `NotificationChannel`).
 */
object AlarmHelper {
    const val CHANNEL_ID = "trilogy_reminders"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_MESSAGE = "extra_message"
    const val EXTRA_NOTIFY_ID = "extra_notify_id"
    const val EXTRA_SYNC_ID = "extra_sync_id"
    const val EXTRA_RECURRENCE = "extra_recurrence"
    const val EXTRA_TARGET_RAW = "extra_target_raw"

    private val dtRegex = Regex("^(\\d{4}-\\d{2}-\\d{2})(?:[T ](\\d{2}):(\\d{2}))?")

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Pengingat Rencana Trilogy",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi pengingat jadwal & target dari Walk the Talk."
                    enableVibration(true)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    /**
     * Parse target_datetime (`YYYY-MM-DD`, `YYYY-MM-DD HH:mm`, atau ISO).
     * Mengembalikan (hour, minute, triggerMillis?).
     */
    fun parseTarget(raw: String?): Triple<Int, Int, Long?> {
        if (raw.isNullOrBlank()) return Triple(9, 0, null)
        val m = dtRegex.find(raw.trim()) ?: return Triple(9, 0, null)
        val dateStr = m.groupValues[1]
        val hh = m.groupValues[2].toIntOrNull()?.coerceIn(0, 23) ?: 9
        val mm = m.groupValues[3].toIntOrNull()?.coerceIn(0, 59) ?: 0
        val millis = try {
            val date = LocalDate.parse(dateStr)
            val dt = LocalDateTime.of(date, LocalTime.of(hh, mm))
            dt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        } catch (_: Exception) {
            null
        }
        return Triple(hh, mm, millis)
    }

    /**
     * Buka aplikasi Jam/Alarm bawaan HP dengan jam & label rencana terisi otomatis.
     */
    fun openPhoneAlarm(context: Context, title: String, rawTarget: String?): Boolean {
        val (hh, mm, _) = parseTarget(rawTarget)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hh)
            putExtra(AlarmClock.EXTRA_MINUTES, mm)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Trilogy: $title")
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            Toast.makeText(context, "Aplikasi Jam HP tidak ditemukan.", Toast.LENGTH_SHORT).show()
            false
        }
    }

    /**
     * Jadwalkan notifikasi pengingat lokal via AlarmManager.
     * Jika `recurrence` adalah Harian/Mingguan/Bulanan, ReminderReceiver akan otomatis
     * menjadwalkan ulang alarm berikutnya di background tanpa perlu membuka aplikasi.
     */
    fun scheduleReminder(
        context: Context,
        syncId: String,
        title: String,
        rawTarget: String?,
        recurrence: String = "Tidak"
    ): String {
        ensureChannel(context)
        val (hh, mm, parsedMillis) = parseTarget(rawTarget)
        val now = System.currentTimeMillis()
        val triggerAt = if (parsedMillis != null && parsedMillis > now) {
            parsedMillis
        } else {
            now + 5 * 60 * 1000L
        }
        val reqCode = syncId.hashCode() and 0x7FFFFFFF
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, if (!rawTarget.isNullOrBlank()) "Target: ${rawTarget.replace("T", " ").take(16)}" else "Saatnya kerjakan rencana ini!")
            putExtra(EXTRA_NOTIFY_ID, reqCode)
            putExtra(EXTRA_SYNC_ID, syncId)
            putExtra(EXTRA_RECURRENCE, recurrence)
            putExtra(EXTRA_TARGET_RAW, rawTarget ?: "")
        }
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        val hhStr = hh.toString().padStart(2, '0')
        val mmStr = mm.toString().padStart(2, '0')
        val recLabel = if (recurrence != "Tidak" && recurrence.isNotBlank()) " · berulang $recurrence" else ""
        return if (parsedMillis != null && parsedMillis > now) {
            "Pengingat dijadwalkan ($hhStr:$mmStr)$recLabel."
        } else {
            "Target sudah lewat — pengingat diset 5 menit lagi$recLabel."
        }
    }

    fun scheduleNextRecurring(
        context: Context,
        syncId: String,
        title: String,
        recurrence: String,
        rawTarget: String?
    ) {
        if (recurrence.isBlank() || recurrence == "Tidak") return
        val (hh, mm, _) = parseTarget(rawTarget)
        val baseDate = LocalDate.now()
        val nextDate = when (recurrence) {
            "Harian" -> baseDate.plusDays(1)
            "Mingguan" -> baseDate.plusWeeks(1)
            "Bulanan" -> baseDate.plusMonths(1)
            else -> return
        }
        val nextTarget = "$nextDate ${hh.toString().padStart(2, '0')}:${mm.toString().padStart(2, '0')}"
        scheduleReminder(context, syncId, title, nextTarget, recurrence)
    }
}
