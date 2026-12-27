package com.trilogy.workspace.alarm

import android.content.Context
import com.trilogy.workspace.data.LocalRepository
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Penjadwal notifikasi pengingat terpadu (Planer + Tagihan Keuangan)
 * dalam 1 jadwal harian background otomatis di jam 08:00 pagi.
 */
object UnifiedReminderScheduler {
    private const val UNIFIED_ID = "trilogy-unified-daily"

    fun scheduleDailySummary(context: Context, repo: LocalRepository) {
        val today = LocalDate.now().toString()
        val activePlans = repo.list("planer", "plans").count {
            it.data.optString("status", "") != "Done"
        }
        val overduePlans = repo.list("planer", "plans").count {
            val dt = it.data.optString("target_datetime", "").take(10)
            it.data.optString("status", "") != "Done" && dt.length == 10 && dt <= today
        }
        val activeDebts = repo.list("keuangan", "debts").count {
            it.data.optString("status", "Aktif") != "Lunas"
        }
        val recurringCount = repo.list("keuangan", "recurring_rules").size

        if (activePlans == 0 && activeDebts == 0 && recurringCount == 0) return

        val msgParts = mutableListOf<String>()
        if (overduePlans > 0) msgParts.add("$overduePlans rencana hari ini/telat")
        else if (activePlans > 0) msgParts.add("$activePlans rencana aktif")
        if (activeDebts > 0) msgParts.add("$activeDebts tagihan hutang aktif")
        if (recurringCount > 0) msgParts.add("$recurringCount rutin bulanan")
        val summaryTitle = "Ringkasan Harian Trilogy: ${msgParts.joinToString(" · ")}"

        val now = LocalDateTime.now()
        var targetDate = LocalDate.now()
        if (now.toLocalTime().isAfter(LocalTime.of(8, 0))) {
            targetDate = targetDate.plusDays(1)
        }
        val targetStr = "$targetDate 08:00"
        AlarmHelper.scheduleReminder(
            context = context,
            syncId = UNIFIED_ID,
            title = summaryTitle,
            rawTarget = targetStr,
            recurrence = "Harian"
        )
    }
}
