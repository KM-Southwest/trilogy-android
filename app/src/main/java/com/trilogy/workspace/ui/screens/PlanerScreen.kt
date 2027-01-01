package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import com.trilogy.workspace.alarm.AlarmHelper
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.data.LocalRepository
import androidx.compose.ui.tooling.preview.Preview
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyTheme
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID

private val LocalPlanEditTrigger = compositionLocalOf<(LocalRecord) -> Unit> { {} }
private val LocalPlanDeleteTrigger = compositionLocalOf<(LocalRecord) -> Unit> { {} }
private val LocalPlanDoneTxTrigger = compositionLocalOf<(LocalRecord) -> Unit> { {} }
private val LocalPlanLinkNoteTrigger = compositionLocalOf<(LocalRecord) -> Unit> { {} }
private val LocalPlanSnoozeTrigger = compositionLocalOf<(LocalRecord, Int) -> Unit> { { _, _ -> } }
private val LocalPlanAddTrigger = compositionLocalOf<() -> Unit> { {} }
private val LocalPlanCompactMode = compositionLocalOf<Boolean> { false }
private val LocalPlanPinTrigger = compositionLocalOf<(LocalRecord) -> Unit> { {} }
private val LocalPlanFocusTrigger = compositionLocalOf<(LocalRecord) -> Unit> { {} }
private val LocalPlanEnergyTrigger = compositionLocalOf<(LocalRecord, String) -> Unit> { { _, _ -> } }

private fun safePlanStr(obj: JSONObject, key: String, fallback: String = ""): String {
    if (obj.isNull(key)) return fallback
    val v = obj.optString(key, fallback).trim()
    return if (v.isBlank() || v.equals("null", ignoreCase = true)) fallback else v
}

private fun isPlanArchived(obj: JSONObject): Boolean =
    obj.optBoolean("archived", false) ||
        obj.optInt("is_archived", 0) == 1 ||
        obj.optBoolean("is_archived", false)

private val ymdRegex = Regex("^(\\d{4}-\\d{2}-\\d{2})")

private fun extractYmd(dt: String?): String {
    if (dt.isNullOrBlank() || dt == "null") return ""
    return ymdRegex.find(dt.trim())?.groupValues?.get(1) ?: ""
}

private fun todayYmd(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

/**
 * Walk the Talk (Planer) — 4 tab Native Compose:
 * Hari Ini, Daftar, Kalender, dan Target (Goals).
 * Kompatibel penuh dengan tabel `plans` & `goals` di `delta_sync.py`.
 */
@Composable
fun PlanerScreen(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    var activeTab by remember { mutableIntStateOf(0) }
    var showAddForm by remember { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<LocalRecord?>(null) }
    var doneTxPlan by remember { mutableStateOf<LocalRecord?>(null) }
    var linkNotePlan by remember { mutableStateOf<LocalRecord?>(null) }
    var showPomodoro by remember { mutableStateOf(false) }
    var activeFocusPlan by remember { mutableStateOf<LocalRecord?>(null) }
    var showRitual by remember { mutableStateOf(false) }
    var showSmartTools by remember { mutableStateOf(false) }
    var compactMode by remember { mutableStateOf(false) }
    var pomoWorkMode by remember { mutableStateOf(true) }
    var pomoRunning by remember { mutableStateOf(false) }
    var pomoSec by remember { mutableIntStateOf(25 * 60) }
    var focusStartSec by remember { mutableIntStateOf(25 * 60) }
    var undoLabel by remember { mutableStateOf<String?>(null) }
    val undoStack = remember { mutableStateListOf<Triple<String, String, String>>() } // (syncId, snapshot, label)
    val ctxTop = LocalContext.current

    fun pushUndo(rec: LocalRecord, label: String) {
        undoStack.add(Triple(rec.syncId, rec.data.toString(), label))
        if (undoStack.size > 5) undoStack.removeAt(0)
        undoLabel = label
    }

    LaunchedEffect(undoLabel) {
        if (undoLabel != null) {
            delay(6000L)
            undoLabel = null
        }
    }

    LaunchedEffect(pomoRunning, pomoSec) {
        if (pomoRunning && pomoSec > 0) {
            delay(1000L)
            pomoSec -= 1
        } else if (pomoRunning && pomoSec == 0) {
            pomoRunning = false
            Toast.makeText(
                ctxTop,
                if (pomoWorkMode) "Sesi Fokus 25 menit selesai! Waktunya istirahat." else "Istirahat selesai! Siap fokus lagi.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    val tabs = listOf("Hari Ini", "Daftar", "Matriks", "Kanban", "Kalender", "Target")

    val plans = remember(revision) {
        repo.list("planer", "plans")
            .filterNot { isPlanArchived(it.data) }
            .sortedWith(
                compareBy<LocalRecord> { it.data.optString("status", "") == "Done" }
                    .thenByDescending { it.data.optBoolean("pinned", false) }
                    .thenBy { extractYmd(safePlanStr(it.data, "target_datetime", "")).ifEmpty { "9999-12-31" } }
                    .thenBy { safePlanStr(it.data, "name", "") }
            )
    }
    val goals = remember(revision) { repo.list("planer", "goals") }

    fun toggleDone(rec: LocalRecord) {
        val next = JSONObject(rec.data.toString())
        val isNowDone = next.optString("status", "") != "Done"
        pushUndo(rec, if (isNowDone) "Ditandai selesai: ${next.optString("name", "")}" else "Dibuka kembali: ${next.optString("name", "")}")
        next.put("status", if (isNowDone) "Done" else "In Progress")
        next.put("progress", if (isNowDone) 100 else next.optInt("progress", 0).coerceAtMost(90))
        repo.upsertLocalEdit("planer", "plans", rec.syncId, next)

        // Auto-reschedule hanya jika plan benar-benar berulang (aman terhadap 'none' / 'null' dari PC)
        val recMode = AlarmHelper.normalizeRecurrence(next.optString("recurrence", "Tidak"))
        var spawnedMsg = ""
        if (isNowDone && recMode != "Tidak") {
            val baseYmd = extractYmd(next.optString("target_datetime", ""))
            val baseDate = try {
                if (baseYmd.isNotEmpty()) LocalDate.parse(baseYmd) else LocalDate.now()
            } catch (_: Exception) {
                LocalDate.now()
            }
            val nextDate = when (recMode) {
                "Harian" -> baseDate.plusDays(1)
                "Mingguan" -> baseDate.plusWeeks(1)
                "Bulanan" -> baseDate.plusMonths(1)
                "weekdays" -> {
                    var d = baseDate.plusDays(1)
                    while (d.dayOfWeek.value >= 6) d = d.plusDays(1)
                    d
                }
                else -> null
            }
            if (nextDate != null) {
                val timePart = next.optString("target_datetime", "").replace("T", " ").substringAfter(" ", "").take(5)
                val nextDt = if (timePart.contains(":")) "$nextDate $timePart" else nextDate.toString()
                val sid = "plan-${UUID.randomUUID().toString().take(12)}"
                val clone = JSONObject(next.toString())
                    .put("sync_id", sid)
                    .put("status", "Not Started")
                    .put("progress", 0)
                    .put("target_datetime", nextDt)
                repo.upsertLocalEdit("planer", "plans", sid, clone)
                spawnedMsg = " Jadwal berikutnya ($recMode): $nextDate."
            }
        }
        onDataChanged((if (isNowDone) "Rencana ditandai selesai." else "Rencana dibuka kembali.") + spawnedMsg)
    }

    fun updateProgress(rec: LocalRecord, newProgress: Int) {
        val p = newProgress.coerceIn(0, 100)
        val next = JSONObject(rec.data.toString())
        next.put("progress", p)
        next.put("status", if (p >= 100) "Done" else if (p > 0) "In Progress" else "Not Started")
        repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
        onDataChanged("Progress diperbarui ke $p%.")
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("WALK THE TALK", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.TextPrimary)
                        SyncPendingBadge(plans.count { it.isDirty })
                    }
                    Text("Rencana, Kalender, & Target Pribadi", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                }
                Button(
                    onClick = { showAddForm = !showAddForm },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.PlanerRed, contentColor = TrilogyColors.TextPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Tambah Rencana", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showAddForm) "Tutup" else "Rencana", fontSize = 12.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showSmartTools = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Smart", fontSize = 11.sp, color = TrilogyColors.Ok, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showRitual = true },
                    modifier = Modifier.weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Ritual", fontSize = 11.sp, color = TrilogyColors.Warn, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { showPomodoro = !showPomodoro },
                    modifier = Modifier.weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (showPomodoro) "Tutup" else "Fokus 25m", fontSize = 11.sp, color = TrilogyColors.Secondary, maxLines = 1)
                }
            }
        }

        if (showPomodoro) {
            val mm = (pomoSec / 60).toString().padStart(2, '0')
            val ss = (pomoSec % 60).toString().padStart(2, '0')
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(if (pomoWorkMode) "TIMER FOKUS (POMODORO)" else "ISTIRAHAT SINGKAT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                            Text("$mm:$ss", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.TextPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = pomoWorkMode,
                                onClick = { pomoRunning = false; pomoWorkMode = true; pomoSec = 25 * 60; focusStartSec = 25 * 60 },
                                label = { Text("25m", fontSize = 10.sp) }
                            )
                            FilterChip(
                                selected = !pomoWorkMode,
                                onClick = { pomoRunning = false; pomoWorkMode = false; pomoSec = 5 * 60; focusStartSec = 5 * 60 },
                                label = { Text("5m", fontSize = 10.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { pomoRunning = !pomoRunning },
                            colors = ButtonDefaults.buttonColors(containerColor = if (pomoRunning) TrilogyColors.Warn else TrilogyColors.Accent)
                        ) {
                            Text(if (pomoRunning) "Jeda" else "Mulai", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { pomoSec += 5 * 60; focusStartSec += 5 * 60 }) {
                            Text("+5m", fontSize = 12.sp, color = TrilogyColors.Secondary)
                        }
                        OutlinedButton(onClick = {
                            val resetSec = if (pomoWorkMode) 25 * 60 else 5 * 60
                            pomoRunning = false
                            pomoSec = resetSec
                            focusStartSec = resetSec
                        }) {
                            Text("Reset", fontSize = 12.sp)
                        }
                    }
                    activeFocusPlan?.let { fp ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Target: ${safePlanStr(fp.data, "name", "")}",
                                modifier = Modifier.weight(1f),
                                fontSize = 11.sp,
                                color = TrilogyColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(onClick = {
                                val next = JSONObject(fp.data.toString())
                                val elapsedSec = (focusStartSec - pomoSec).coerceAtLeast(60)
                                val added = (elapsedSec + 59) / 60
                                next.put("actual_minutes", next.optInt("actual_minutes", 0) + added)
                                repo.upsertLocalEdit("planer", "plans", fp.syncId, next)
                                onDataChanged("Durasi fokus (+${added}m) disimpan ke rencana.")
                                activeFocusPlan = null
                            }) { Text("Catat Aktual", fontSize = 10.sp, color = TrilogyColors.Ok) }
                        }
                    }
                }
            }
        }

        if (showAddForm) {
            AddPlanCard(
                onSave = { name, planType, targetDt, notes ->
                    val sid = "plan-${UUID.randomUUID().toString().take(12)}"
                    val data = JSONObject()
                        .put("sync_id", sid)
                        .put("name", name)
                        .put("plan_type", planType)
                        .put("status", "Not Started")
                        .put("progress", 0)
                        .put("target_datetime", targetDt)
                        .put("description", notes)
                    repo.upsertLocalEdit("planer", "plans", sid, data)
                    showAddForm = false
                    onDataChanged("Rencana '$name' ditambahkan (siap sync).")
                }
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                FilterChip(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    label = { Text(label, fontSize = 11.sp, maxLines = 1) }
                )
            }
            FilterChip(
                selected = compactMode,
                onClick = { compactMode = !compactMode },
                label = { Text(if (compactMode) "Ringkas ✓" else "Ringkas", fontSize = 11.sp) }
            )
        }

        undoLabel?.let { label ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                border = BorderStroke(1.dp, TrilogyColors.Secondary.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        fontSize = 11.sp,
                        color = TrilogyColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(onClick = {
                        if (undoStack.isNotEmpty()) {
                            val (sid, snap, _) = undoStack.removeAt(undoStack.lastIndex)
                            repo.upsertLocalEdit("planer", "plans", sid, JSONObject(snap))
                            undoLabel = undoStack.lastOrNull()?.third
                            onDataChanged("Perubahan diurungkan.")
                        } else {
                            undoLabel = null
                        }
                    }) {
                        Text(
                            if (undoStack.size > 1) "URUNGKAN (${undoStack.size})" else "URUNGKAN",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrilogyColors.Secondary
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(
            LocalPlanEditTrigger provides { rec -> editingPlan = rec },
            LocalPlanDeleteTrigger provides { rec ->
                pushUndo(rec, "Dihapus: ${rec.data.optString("name", "")}")
                repo.softDelete("planer", "plans", rec.syncId)
                onDataChanged("Rencana '${rec.data.optString("name", "")}' dihapus (siap sync).")
            },
            LocalPlanDoneTxTrigger provides { rec -> doneTxPlan = rec },
            LocalPlanLinkNoteTrigger provides { rec -> linkNotePlan = rec },
            LocalPlanAddTrigger provides { showAddForm = true },
            LocalPlanCompactMode provides compactMode,
            LocalPlanPinTrigger provides { rec ->
                val next = JSONObject(rec.data.toString())
                val pinned = !next.optBoolean("pinned", false)
                next.put("pinned", pinned)
                repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                onDataChanged(if (pinned) "Rencana disematkan ke atas." else "Semat dilepas.")
            },
            LocalPlanFocusTrigger provides { rec ->
                val estMin = rec.data.optInt("estimated_minutes", 25).coerceIn(5, 120)
                activeFocusPlan = rec
                pomoWorkMode = true
                pomoSec = estMin * 60
                focusStartSec = estMin * 60
                pomoRunning = true
                showPomodoro = true
                onDataChanged("Fokus dimulai (${estMin}m): ${safePlanStr(rec.data, "name", "")}")
            },
            LocalPlanEnergyTrigger provides { rec, energyLevel ->
                val next = JSONObject(rec.data.toString()).put("energy", energyLevel)
                repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                onDataChanged("Energi diatur ke $energyLevel.")
            },
            LocalPlanSnoozeTrigger provides { rec, daysToAdd ->
                val next = JSONObject(rec.data.toString())
                val newDate = LocalDate.now().plusDays(daysToAdd.toLong())
                val oldDt = next.optString("target_datetime", "").replace("T", " ")
                val timePart = oldDt.substringAfter(" ", "").take(5)
                next.put("target_datetime", if (timePart.contains(":")) "$newDate $timePart" else "$newDate 09:00")
                repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                onDataChanged("Ditunda ke $newDate.")
            }
        ) {
            when (activeTab) {
                0 -> TodayTab(plans, ::toggleDone, ::updateProgress) { overdueList ->
                    val today = todayYmd()
                    overdueList.forEach { r ->
                        val next = JSONObject(r.data.toString())
                        val oldDt = next.optString("target_datetime", "").replace("T", " ")
                        val timePart = oldDt.substringAfter(" ", "").take(5)
                        next.put("target_datetime", if (timePart.contains(":")) "$today $timePart" else "$today 09:00")
                        repo.upsertLocalEdit("planer", "plans", r.syncId, next)
                    }
                    onDataChanged("${overdueList.size} rencana overdue digeser ke hari ini.")
                }
                1 -> ListTab(plans, ::toggleDone, ::updateProgress)
                2 -> EisenhowerMatrixTab(plans, ::toggleDone, ::updateProgress)
                3 -> KanbanTab(plans, ::updateProgress)
                4 -> CalendarTab(plans, ::toggleDone, ::updateProgress)
                else -> GoalsTab(goals, plans, repo, onDataChanged)
            }
        }
    }

    if (showRitual) {
        DailyRitualDialog(
            plans = plans,
            onDismiss = { showRitual = false },
            onRescheduleOverdueToToday = { overdueList ->
                val today = todayYmd()
                overdueList.forEach { r ->
                    val next = JSONObject(r.data.toString())
                    val timePart = next.optString("target_datetime", "").replace("T", " ").substringAfter(" ", "").take(5)
                    next.put("target_datetime", if (timePart.contains(":")) "$today $timePart" else "$today 09:00")
                    repo.upsertLocalEdit("planer", "plans", r.syncId, next)
                }
                onDataChanged("Ritual Pagi: ${overdueList.size} overdue digeser ke hari ini.")
                showRitual = false
            },
            onRolloverToTomorrow = { activeToday ->
                val tmr = LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
                activeToday.forEach { r ->
                    val next = JSONObject(r.data.toString())
                    val timePart = next.optString("target_datetime", "").replace("T", " ").substringAfter(" ", "").take(5)
                    next.put("target_datetime", if (timePart.contains(":")) "$tmr $timePart" else "$tmr 09:00")
                    repo.upsertLocalEdit("planer", "plans", r.syncId, next)
                }
                onDataChanged("Ritual Malam: ${activeToday.size} rencana digeser ke besok.")
                showRitual = false
            }
        )
    }

    if (showSmartTools) {
        PlanerSmartToolsDialog(
            plans = plans,
            repo = repo,
            onDismiss = { showSmartTools = false },
            onDataChanged = onDataChanged
        )
    }

    editingPlan?.let { rec ->
        val ctx = LocalContext.current
        EditPlanDialog(
            rec = rec,
            onDismiss = { editingPlan = null },
            onSave = { updated ->
                repo.upsertLocalEdit("planer", "plans", rec.syncId, updated)
                val recMode = AlarmHelper.normalizeRecurrence(updated.optString("recurrence", "Tidak"))
                if (recMode != "Tidak") {
                    AlarmHelper.scheduleReminder(
                        ctx,
                        rec.syncId,
                        updated.optString("name", "Rencana"),
                        updated.optString("target_datetime", ""),
                        recMode
                    )
                }
                editingPlan = null
                onDataChanged("Rencana '${updated.optString("name")}' diperbarui.")
            },
            onDelete = {
                pushUndo(rec, "Dihapus: ${safePlanStr(rec.data, "name", "Rencana")}")
                repo.softDelete("planer", "plans", rec.syncId)
                editingPlan = null
                onDataChanged("Rencana dihapus (siap sync).")
            }
        )
    }

    doneTxPlan?.let { rec ->
        var amountTxt by remember(rec.syncId) { mutableStateOf("") }
        var noteTxt by remember(rec.syncId) { mutableStateOf(rec.data.optString("name", "Rencana")) }
        AlertDialog(
            onDismissRequest = { doneTxPlan = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Selesai & Catat Pengeluaran", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tandai rencana selesai sekaligus catat biaya ke Keuangan:", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    OutlinedTextField(
                        value = amountTxt,
                        onValueChange = { amountTxt = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Nominal (Rp)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteTxt,
                        onValueChange = { noteTxt = it },
                        label = { Text("Catatan Transaksi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountTxt.toLongOrNull() ?: 0L
                        val next = JSONObject(rec.data.toString())
                        next.put("status", "Done").put("progress", 100)
                        repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                        if (amt > 0L) {
                            val txSid = "tx-${UUID.randomUUID().toString().take(12)}"
                            val txData = JSONObject()
                                .put("type", "expense")
                                .put("amount", amt)
                                .put("amount_idr", amt)
                                .put("notes", noteTxt.ifBlank { "Dari Planer" })
                                .put("account_name", "Belum Ditentukan")
                                .put("tx_datetime", "${todayYmd()} 12:00")
                            repo.upsertLocalEdit("keuangan", "transactions", txSid, txData)
                            onDataChanged("Rencana selesai & pengeluaran Rp $amt dicatat!")
                        } else {
                            onDataChanged("Rencana ditandai selesai.")
                        }
                        doneTxPlan = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { doneTxPlan = null }) { Text("Batal") } }
        )
    }

    linkNotePlan?.let { rec ->
        val openPages = remember(revision) {
            repo.list("catatan", "pages").filter {
                val lk = it.data.opt("notebook_is_locked")
                !(lk == true || lk == 1 || (lk is String && (lk == "1" || lk.equals("true", true))))
            }
        }
        AlertDialog(
            onDismissRequest = { linkNotePlan = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Sematkan Halaman Catatan", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (openPages.isEmpty()) {
                        Text("Belum ada halaman Catatan terbuka.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        openPages.take(10).forEach { pg ->
                            val pgTitle = pg.data.optString("title", "Halaman").ifBlank { "Halaman" }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable {
                                        val next = JSONObject(rec.data.toString())
                                        next.put("linked_page_id", pg.syncId)
                                        next.put("linked_page_title", pgTitle)
                                        repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                        linkNotePlan = null
                                        onDataChanged("Catatan '$pgTitle' disematkan ke rencana.")
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("📄 $pgTitle", fontSize = 12.sp, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { linkNotePlan = null }) { Text("Tutup") } }
        )
    }
}

@Composable
private fun AddPlanCard(
    onSave: (name: String, planType: String, targetDt: String, notes: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var planType by remember { mutableStateOf("Tugas") }
    var targetDate by remember { mutableStateOf(todayYmd()) }
    var targetTime by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.PlanerRed.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tambah Rencana Baru", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TrilogyColors.TextPrimary)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Judul Rencana *") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Tugas", "Jadwal", "Kebiasaan", "Tanpa Tenggat").forEach { t ->
                    FilterChip(
                        selected = planType == t,
                        onClick = { planType = t },
                        label = { Text(t, fontSize = 11.sp) }
                    )
                }
            }
            if (planType != "Tanpa Tenggat") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetDate,
                        onValueChange = { targetDate = it },
                        label = { Text("Tanggal (YYYY-MM-DD)") },
                        modifier = Modifier.weight(1.2f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = targetTime,
                        onValueChange = { targetTime = it },
                        label = { Text("Jam (HH:mm)") },
                        modifier = Modifier.weight(0.8f),
                        singleLine = true
                    )
                }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Catatan (opsional)") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        val dt = if (planType == "Tanpa Tenggat" || targetDate.isBlank()) {
                            ""
                        } else if (targetTime.isBlank()) {
                            targetDate.trim()
                        } else {
                            "${targetDate.trim()} ${targetTime.trim()}"
                        }
                        onSave(trimmed, planType, dt, notes.trim())
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
            ) { Text("Simpan Rencana") }
        }
    }
}

@Composable
private fun TodayTab(
    plans: List<LocalRecord>,
    onToggle: (LocalRecord) -> Unit,
    onProgress: (LocalRecord, Int) -> Unit,
    onRescheduleOverdue: (List<LocalRecord>) -> Unit = {}
) {
    val today = todayYmd()
    val ctxToday = LocalContext.current
    val calmModeOn = remember {
        ctxToday.getSharedPreferences("trilogy_planer_prefs", android.content.Context.MODE_PRIVATE)
            .getBoolean("calm_mode_on", false)
    }
    var energyFilter by remember { mutableStateOf("Semua") }
    fun matchesEnergy(rec: LocalRecord): Boolean {
        if (energyFilter == "Semua") return true
        val e = rec.data.optString("energy", "Sedang").ifBlank { "Sedang" }
        return e.equals(energyFilter, ignoreCase = true)
    }
    val overdue = plans.filter {
        val d = it.data
        val y = extractYmd(d.optString("target_datetime", ""))
        d.optString("status", "") != "Done" && y.isNotEmpty() && y < today && matchesEnergy(it)
    }
    val dueTodayAll = plans.filter {
        val d = it.data
        val y = extractYmd(d.optString("target_datetime", ""))
        d.optString("status", "") != "Done" && y == today && matchesEnergy(it)
    }
    fun isEveningPlan(rec: LocalRecord): Boolean {
        val dt = rec.data.optString("target_datetime", "").replace("T", " ")
        val timePart = dt.substringAfter(" ", "").take(5)
        val hour = timePart.substringBefore(":").toIntOrNull()
        val nameLower = rec.data.optString("name", "").lowercase()
        val catLower = rec.data.optString("category_name", "").lowercase()
        return (hour != null && hour >= 18) || nameLower.contains("#malam") || catLower == "malam"
    }
    val dueToday = dueTodayAll.filterNot(::isEveningPlan)
    val dueEvening = dueTodayAll.filter(::isEveningPlan)
    var showEvening by remember { mutableStateOf(true) }
    val noDate = plans.filter {
        val d = it.data
        val y = extractYmd(d.optString("target_datetime", ""))
        d.optString("status", "") != "Done" && y.isEmpty()
    }
    val totalEstMin = dueTodayAll.sumOf { it.data.optInt("estimated_minutes", 0).coerceAtLeast(0) }
    val doneIds = remember(plans) { plans.filter { it.data.optString("status", "") == "Done" }.map { it.syncId }.toSet() }
    val topFocus = (overdue + dueToday)
        .filterNot { r ->
            val dep = r.data.optString("blocked_by_id", "")
            dep.isNotBlank() && dep != "null" && dep !in doneIds
        }
        .maxByOrNull {
            when (it.data.optString("priority", "")) {
                "Tinggi" -> 3
                "Sedang" -> 2
                else -> 1
            }
        }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DayTimelineMiniBar(plans)
        WeeklyDoneMiniChart(plans)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Energi:", fontSize = 10.sp, color = TrilogyColors.TextMuted)
            listOf("Semua", "Rendah", "Sedang", "Tinggi").forEach { e ->
                FilterChip(
                    selected = energyFilter == e,
                    onClick = { energyFilter = e },
                    label = { Text(e, fontSize = 10.sp) }
                )
            }
        }
        if (topFocus != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                border = BorderStroke(1.dp, TrilogyColors.Secondary.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("FOKUS UTAMA", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                        Text(
                            topFocus.data.optString("name", "(Tanpa judul)"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TrilogyColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(onClick = { onToggle(topFocus) }, shape = RoundedCornerShape(8.dp)) {
                        Text("Selesai", fontSize = 11.sp, color = TrilogyColors.PlanerRed)
                    }
                }
            }
        }
        if (totalEstMin > 0) {
            DailyLoadMeterCard(totalEstMin = totalEstMin, capacityMin = 360)
        }
        if (overdue.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = { onRescheduleOverdue(overdue) },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Geser ${overdue.size} Overdue ke Hari Ini", fontSize = 11.sp, color = TrilogyColors.Warn)
                }
            }
        }
        PlanSection(
            if (calmModeOn) "Tertunda — siap diatur ulang" else "Terlambat",
            overdue,
            if (calmModeOn) TrilogyColors.Secondary else TrilogyColors.Danger,
            onToggle,
            onProgress
        )
        PlanSection("Hari Ini ($today)", dueToday, TrilogyColors.PlanerRed, onToggle, onProgress)
        if (dueEvening.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEvening = !showEvening },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        (if (showEvening) "▾ " else "▸ ") + "Nanti Malam (18:00+)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = TrilogyColors.Warn
                    )
                    StatusCountChip(dueEvening.size, TrilogyColors.Warn)
                }
                if (showEvening) {
                    dueEvening.forEach { PlanItemCard(it, onToggle, onProgress) }
                }
            }
        }
        PlanSection("Tanpa Tenggat", noDate, TrilogyColors.Secondary, onToggle, onProgress)
    }
}

@Composable
private fun DailyLoadMeterCard(totalEstMin: Int, capacityMin: Int) {
    val ratio = (totalEstMin.toFloat() / capacityMin.coerceAtLeast(1)).coerceIn(0f, 1f)
    val over = totalEstMin > capacityMin
    val h = totalEstMin / 60
    val m = totalEstMin % 60
    val label = if (h > 0) "${h}j ${m}m" else "${m}m"
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, if (over) TrilogyColors.Danger.copy(alpha = 0.6f) else TrilogyColors.BgCard),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Beban Hari Ini", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                Text(
                    "$label / ${capacityMin / 60}j" + if (over) " (Overcommit)" else "",
                    fontSize = 11.sp,
                    color = if (over) TrilogyColors.Danger else TrilogyColors.Secondary
                )
            }
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                color = if (over) TrilogyColors.Danger else TrilogyColors.PlanerRed,
                trackColor = TrilogyColors.BgCard
            )
        }
    }
}

@Composable
private fun ListTab(
    plans: List<LocalRecord>,
    onToggle: (LocalRecord) -> Unit,
    onProgress: (LocalRecord, Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("all") } // all | active | done
    var typeFilter by remember { mutableStateOf("Semua") }
    var sortMode by remember { mutableStateOf("Tenggat") } // Tenggat | Prioritas | Progress | A-Z

    fun priorityRank(p: String): Int = when (p) {
        "Tinggi" -> 0
        "Sedang" -> 1
        "Rendah" -> 2
        else -> 3
    }

    val filtered = plans.filter { rec ->
        val d = rec.data
        val isDone = d.optString("status", "") == "Done"
        val matchStatus = when (filterMode) {
            "active" -> !isDone
            "done" -> isDone
            else -> true
        }
        val matchType = typeFilter == "Semua" || d.optString("plan_type", "Tanpa Tenggat") == typeFilter
        val q = query.trim().lowercase()
        val matchQuery = q.isEmpty() ||
            d.optString("name", "").lowercase().contains(q) ||
            d.optString("plan_type", "").lowercase().contains(q) ||
            d.optString("description", "").lowercase().contains(q)
        matchStatus && matchType && matchQuery
    }.let { list ->
        when (sortMode) {
            "Prioritas" -> list.sortedWith(compareBy<LocalRecord> { priorityRank(it.data.optString("priority", "Sedang")) }.thenBy { it.data.optString("name", "") })
            "Progress" -> list.sortedByDescending { it.data.optInt("progress", 0) }
            "A-Z" -> list.sortedBy { it.data.optString("name", "").lowercase() }
            else -> list.sortedBy { extractYmd(it.data.optString("target_datetime", "")).ifEmpty { "9999-12-31" } }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari rencana…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(selected = filterMode == "all", onClick = { filterMode = "all" }, label = { Text("Semua (${plans.size})", fontSize = 11.sp) })
            FilterChip(
                selected = filterMode == "active",
                onClick = { filterMode = "active" },
                label = { Text("Aktif (${plans.count { it.data.optString("status", "") != "Done" }})", fontSize = 11.sp) }
            )
            FilterChip(
                selected = filterMode == "done",
                onClick = { filterMode = "done" },
                label = { Text("Selesai (${plans.count { it.data.optString("status", "") == "Done" }})", fontSize = 11.sp) }
            )
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Semua", "Tugas", "Jadwal", "Kebiasaan", "Tanpa Tenggat").forEach { t ->
                FilterChip(selected = typeFilter == t, onClick = { typeFilter = t }, label = { Text(t, fontSize = 10.sp) })
            }
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Urut:", fontSize = 10.sp, color = TrilogyColors.TextMuted)
            listOf("Tenggat", "Prioritas", "Progress", "A-Z").forEach { s ->
                FilterChip(selected = sortMode == s, onClick = { sortMode = s }, label = { Text(s, fontSize = 10.sp) })
            }
        }
        if (filtered.isEmpty()) {
            EmptyNote("Tidak ada rencana yang cocok.")
        } else {
            filtered.forEach { rec -> PlanItemCard(rec, onToggle, onProgress) }
        }
    }
}

@Composable
private fun CalendarTab(
    plans: List<LocalRecord>,
    onToggle: (LocalRecord) -> Unit,
    onProgress: (LocalRecord, Int) -> Unit
) {
    var currentYm by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }

    val byDate = remember(plans) {
        plans.groupBy { extractYmd(it.data.optString("target_datetime", "")) }
            .filterKeys { it.isNotEmpty() }
    }
    val monthNames = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )
    val firstDay = currentYm.atDay(1)
    val offset = firstDay.dayOfWeek.value - 1 // Monday=0 .. Sunday=6
    val totalDays = currentYm.lengthOfMonth()
    val today = LocalDate.now()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { currentYm = currentYm.minusMonths(1) }) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Bulan sebelumnya", tint = TrilogyColors.TextPrimary)
                    }
                    Text(
                        "${monthNames[currentYm.monthValue - 1]} ${currentYm.year}",
                        fontWeight = FontWeight.Bold,
                        color = TrilogyColors.TextPrimary
                    )
                    IconButton(onClick = { currentYm = currentYm.plusMonths(1) }) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = "Bulan berikutnya", tint = TrilogyColors.TextPrimary)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min").forEach { wd ->
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(wd, fontSize = 10.sp, color = TrilogyColors.TextMuted)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                val cells = offset + totalDays
                val rows = (cells + 6) / 7
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val idx = r * 7 + c
                            val dayNum = idx - offset + 1
                            if (dayNum < 1 || dayNum > totalDays) {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val d = currentYm.atDay(dayNum)
                                val ymd = d.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                val dayPlans = byDate[ymd].orEmpty()
                                val hasPlans = dayPlans.isNotEmpty()
                                val doneCount = dayPlans.count { it.data.optString("status", "") == "Done" }
                                val isSelected = d == selectedDate
                                val isToday = d == today
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .padding(2.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                isSelected -> TrilogyColors.Accent
                                                doneCount >= 3 -> TrilogyColors.Ok.copy(alpha = 0.45f)
                                                doneCount == 2 -> TrilogyColors.Ok.copy(alpha = 0.28f)
                                                doneCount == 1 -> TrilogyColors.Ok.copy(alpha = 0.16f)
                                                isToday -> TrilogyColors.BgCard
                                                else -> Color.Transparent
                                            }
                                        )
                                        .clickable { selectedDate = d },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            "$dayNum",
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else TrilogyColors.TextPrimary
                                        )
                                        if (hasPlans) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isSelected) TrilogyColors.CatatanYellow else TrilogyColors.PlanerRed)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val selYmd = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val selPlans = byDate[selYmd].orEmpty()
        PlanSection("Rencana: $selYmd", selPlans, TrilogyColors.Secondary, onToggle, onProgress)
    }
}

@Composable
private fun GoalsTab(
    goals: List<LocalRecord>,
    plans: List<LocalRecord>,
    repo: LocalRepository,
    onDataChanged: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    val cutoff14 = LocalDate.now().minusDays(14).format(DateTimeFormatter.ISO_LOCAL_DATE)
    val doneLast14d = remember(plans) {
        plans.count {
            it.data.optString("status", "") == "Done" &&
                extractYmd(it.data.optString("target_datetime", "")) >= cutoff14
        }
    }
    val weeklyVelocity = (doneLast14d / 2.0).coerceAtLeast(0.0)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tambah Target Baru", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TrilogyColors.TextPrimary)
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nama Target *") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Target Waktu / Catatan") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Button(
                    onClick = {
                        val t = title.trim()
                        if (t.isNotEmpty()) {
                            val sid = "goal-${UUID.randomUUID().toString().take(12)}"
                            val data = JSONObject()
                                .put("sync_id", sid)
                                .put("name", t)
                                .put("title", t)
                                .put("description", target.trim())
                                .put("progress", 0)
                                .put("status", "Active")
                            repo.upsertLocalEdit("planer", "goals", sid, data)
                            title = ""
                            target = ""
                            onDataChanged("Target '$t' ditambahkan (siap sync).")
                        }
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Simpan Target") }
            }
        }

        if (goals.isEmpty()) {
            EmptyNote("Belum ada target yang tersimpan.")
        } else {
            goals.forEach { g ->
                val d = g.data
                val label = d.optString("name", d.optString("title", "(Tanpa judul)"))
                val desc = d.optString("description", "")
                val prog = d.optInt("progress", 0).coerceIn(0, 100)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) {
                                CircularProgressIndicator(
                                    progress = { prog / 100f },
                                    modifier = Modifier.size(40.dp),
                                    color = if (prog >= 100) TrilogyColors.Ok else TrilogyColors.PlanerRed,
                                    trackColor = TrilogyColors.BgCard,
                                    strokeWidth = 4.dp
                                )
                                Text(
                                    "$prog%",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TrilogyColors.TextPrimary
                                )
                            }
                            Text(label, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary, modifier = Modifier.weight(1f))
                        }
                        if (desc.isNotEmpty()) {
                            Text(desc, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                        }
                        if (prog < 100 && weeklyVelocity > 0.0) {
                            val estWeeks = ((100 - prog) / (weeklyVelocity * 10.0)).coerceAtLeast(1.0).toInt()
                            Text(
                                "Proyeksi selesai: ±$estWeeks minggu (velocity ${"%.1f".format(weeklyVelocity)} tugas/mgg)",
                                fontSize = 10.sp,
                                color = TrilogyColors.Secondary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { prog / 100f },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                            color = TrilogyColors.PlanerRed,
                            trackColor = TrilogyColors.BgCard
                        )
                        var goalSlider by remember(g.syncId, prog) { mutableIntStateOf(prog) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Slider(
                                value = goalSlider.toFloat(),
                                onValueChange = { goalSlider = it.toInt() },
                                valueRange = 0f..100f,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = {
                                val next = JSONObject(d.toString()).put("progress", goalSlider)
                                repo.upsertLocalEdit("planer", "goals", g.syncId, next)
                                onDataChanged("Progress target '$label' -> $goalSlider%.")
                            }) { Text("$goalSlider%", fontSize = 10.sp) }
                            IconButton(
                                onClick = {
                                    repo.softDelete("planer", "goals", g.syncId)
                                    onDataChanged("Target '$label' dihapus.")
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Hapus target", tint = TrilogyColors.Danger, modifier = Modifier.size(16.dp))
                            }
                        }
                        if (g.isDirty) {
                            Text("Menunggu sync", fontSize = 10.sp, color = TrilogyColors.Warn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCountChip(count: Int, accent: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(accent.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "$count",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}

@Composable
private fun PlanSection(
    title: String,
    items: List<LocalRecord>,
    accent: Color,
    onToggle: (LocalRecord) -> Unit,
    onProgress: (LocalRecord, Int) -> Unit
) {
    val onAddPlan = LocalPlanAddTrigger.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = accent)
            StatusCountChip(items.size, accent)
        }
        if (items.isEmpty()) {
            EmptyNote("Tidak ada rencana.", actionLabel = "+ Tambah Rencana", onAction = onAddPlan)
        } else {
            items.forEach { PlanItemCard(it, onToggle, onProgress) }
        }
    }
}

@Composable
private fun PlanItemCard(
    rec: LocalRecord,
    onToggle: (LocalRecord) -> Unit,
    onProgress: (LocalRecord, Int) -> Unit
) {
    val d = rec.data
    val title = d.optString("name", "(Tanpa judul)")
    val planType = d.optString("plan_type", "Tanpa Tenggat")
    val dt = d.optString("target_datetime", "").let { if (it == "null") "" else it }.replace("T", " ").take(16)
    val ymd = extractYmd(dt)
    val done = d.optString("status", "") == "Done"
    val overdue = !done && ymd.isNotEmpty() && ymd < todayYmd()
    val prog = d.optInt("progress", 0).coerceIn(0, 100)
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val onEditPlan = LocalPlanEditTrigger.current
    val onDeletePlan = LocalPlanDeleteTrigger.current
    val onDoneTxPlan = LocalPlanDoneTxTrigger.current
    val onLinkNotePlan = LocalPlanLinkNoteTrigger.current
    val onSnoozeSwipe = LocalPlanSnoozeTrigger.current
    val onPinPlan = LocalPlanPinTrigger.current
    val compact = LocalPlanCompactMode.current
    val haptic = LocalHapticFeedback.current
    val isPinned = d.optBoolean("pinned", false)
    val linkedNoteTitle = d.optString("linked_page_title", "").takeIf { it.isNotBlank() && it != "null" }
    val isHabit = planType.equals("Kebiasaan", ignoreCase = true) ||
        AlarmHelper.isRecurring(d.optString("recurrence", "Tidak"))
    val streakDays = d.optInt("streak_days", if (isHabit && done) 1 else 0)
    var dragAcc by remember(rec.syncId) { mutableStateOf(0f) }
    var hapticFired by remember(rec.syncId) { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(dragAcc.coerceIn(-90f, 90f).roundToInt(), 0) }
            .semantics { contentDescription = "Rencana $title. Geser kanan untuk selesai, geser kiri untuk tunda besok." }
            .pointerInput(rec.syncId) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragAcc = 0f
                        hapticFired = false
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        dragAcc += dragAmount
                        if (!hapticFired && kotlin.math.abs(dragAcc) > 140f) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            hapticFired = true
                        }
                    },
                    onDragEnd = {
                        if (dragAcc > 140f) {
                            onToggle(rec)
                        } else if (dragAcc < -140f && !done) {
                            onSnoozeSwipe(rec, 1)
                        }
                        dragAcc = 0f
                        hapticFired = false
                    }
                )
            }
            .clickable { expanded = !expanded },
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(
            1.dp,
            when {
                overdue -> TrilogyColors.Danger.copy(alpha = 0.55f)
                rec.isDirty -> TrilogyColors.Warn.copy(alpha = 0.5f)
                else -> TrilogyColors.BgCard
            }
        ),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onToggle(rec) }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = "Tandai selesai",
                        tint = if (done) TrilogyColors.Ok else TrilogyColors.TextMuted
                    )
                }
                Spacer(Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        (if (isPinned) "★ " else "") + title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (compact) 12.sp else 14.sp,
                        color = if (done) TrilogyColors.TextMuted else TrilogyColors.TextPrimary,
                        textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                        maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val streakBadge = if (isHabit) " · Streak ${streakDays}h" else ""
                    val meta = (if (dt.isNotEmpty()) "$planType · $dt" else planType) + streakBadge
                    Text(
                        meta,
                        fontSize = 11.sp,
                        color = if (overdue) TrilogyColors.Danger else if (isHabit) TrilogyColors.Warn else TrilogyColors.TextMuted
                    )
                }
                Text(
                    if (rec.isDirty) "Sync" else if (overdue) "Telat" else "$prog%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        rec.isDirty -> TrilogyColors.Warn
                        done -> TrilogyColors.Ok
                        overdue -> TrilogyColors.Danger
                        else -> TrilogyColors.Secondary
                    }
                )
            }

            LinearProgressIndicator(
                progress = { prog / 100f },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)),
                color = if (done) TrilogyColors.Ok else TrilogyColors.PlanerRed,
                trackColor = TrilogyColors.BgCard
            )

            if (expanded) {
                val desc = d.optString("description", "")
                if (desc.isNotEmpty()) {
                    Text(desc, fontSize = 12.sp, color = TrilogyColors.TextMuted)
                }
                var sliderVal by remember(prog) { mutableIntStateOf(prog) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Progress: $sliderVal%", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    Slider(
                        value = sliderVal.toFloat(),
                        onValueChange = { sliderVal = it.toInt() },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(onClick = { onProgress(rec, sliderVal) }) {
                        Text("Simpan", fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { AlarmHelper.openPhoneAlarm(context, title, dt) }
                    ) {
                        Icon(Icons.Filled.Alarm, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Alarm HP", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            val recMode = d.optString("recurrence", "Tidak")
                            val msg = AlarmHelper.scheduleReminder(context, rec.syncId, title, dt, recMode)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Pengingat", fontSize = 11.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onEditPlan(rec) }) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Edit & Sub-task", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onDeletePlan(rec) }) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(15.dp), tint = TrilogyColors.Danger)
                        Spacer(Modifier.width(4.dp))
                        Text("Hapus", fontSize = 11.sp, color = TrilogyColors.Danger)
                    }
                }
                val onSnoozePlan = LocalPlanSnoozeTrigger.current
                val onFocusPlan = LocalPlanFocusTrigger.current
                val onEnergyPlan = LocalPlanEnergyTrigger.current
                val currentEnergy = d.optString("energy", "Sedang").ifBlank { "Sedang" }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Energi:", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    listOf("Rendah", "Sedang", "Tinggi").forEach { e ->
                        FilterChip(
                            selected = currentEnergy.equals(e, ignoreCase = true),
                            onClick = { onEnergyPlan(rec, e) },
                            label = { Text(e, fontSize = 10.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!done) {
                        OutlinedButton(onClick = { onFocusPlan(rec) }) {
                            Text("▶ Fokus", fontSize = 10.sp, color = TrilogyColors.Ok)
                        }
                    }
                    OutlinedButton(onClick = { onPinPlan(rec) }) {
                        Text(if (isPinned) "Lepas Pin" else "Pin Atas", fontSize = 10.sp, color = TrilogyColors.CatatanYellow)
                    }
                    if (!done) {
                        OutlinedButton(onClick = { onSnoozePlan(rec, 1) }) {
                            Text("Besok", fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = { onSnoozePlan(rec, 2) }) {
                            Text("Lusa", fontSize = 10.sp)
                        }
                        OutlinedButton(onClick = {
                            val daysToMon = (8 - LocalDate.now().dayOfWeek.value).let { if (it > 7) it - 7 else it }
                            onSnoozePlan(rec, daysToMon)
                        }) {
                            Text("Senin", fontSize = 10.sp)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!done) {
                        OutlinedButton(onClick = { onDoneTxPlan(rec) }) {
                            Text("Selesai + Rp", fontSize = 11.sp, color = TrilogyColors.KeuanganOrange)
                        }
                    }
                    OutlinedButton(onClick = { onLinkNotePlan(rec) }) {
                        Text(
                            if (linkedNoteTitle != null) "Link: ${linkedNoteTitle.take(12)}" else "Sematkan Note",
                            fontSize = 11.sp,
                            color = TrilogyColors.CatatanYellow
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KanbanTab(
    plans: List<LocalRecord>,
    onProgress: (LocalRecord, Int) -> Unit
) {
    val todo = plans.filter {
        val st = it.data.optString("status", "")
        val p = it.data.optInt("progress", 0)
        st != "Done" && p <= 0
    }
    val doing = plans.filter {
        val st = it.data.optString("status", "")
        val p = it.data.optInt("progress", 0)
        st != "Done" && p in 1..99
    }
    val done = plans.filter { it.data.optString("status", "") == "Done" }

    var draggingPlan by remember { mutableStateOf<LocalRecord?>(null) }
    var dragPosInRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredCol by remember { mutableStateOf<String?>(null) }
    val colBounds = remember { mutableMapOf<String, Rect>() }

    fun colToProgress(colKey: String): Int = when (colKey) {
        "todo" -> 0
        "doing" -> 50
        else -> 100
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Tekan & tahan kartu untuk seret (drag & drop) antar kolom, atau pakai tombol cepat:",
            fontSize = 11.sp,
            color = TrilogyColors.TextMuted
        )
        KanbanColumn(
            colKey = "todo",
            title = "Belum Mulai",
            accent = TrilogyColors.TextMuted,
            items = todo,
            isHovered = hoveredCol == "todo",
            actionLabel = "Mulai \u2192",
            onAction = { onProgress(it, 25) },
            onBoundsChanged = { colBounds["todo"] = it },
            onDragStart = { rec, rootPt -> draggingPlan = rec; dragPosInRoot = rootPt },
            onDrag = { delta ->
                dragPosInRoot += delta
                hoveredCol = colBounds.entries.firstOrNull { it.value.contains(dragPosInRoot) }?.key
            },
            onDragEnd = {
                val target = hoveredCol
                val dragged = draggingPlan
                if (target != null && dragged != null) {
                    onProgress(dragged, colToProgress(target))
                }
                draggingPlan = null
                hoveredCol = null
            }
        )
        KanbanColumn(
            colKey = "doing",
            title = "Sedang Berjalan",
            accent = TrilogyColors.KeuanganOrange,
            items = doing,
            isHovered = hoveredCol == "doing",
            actionLabel = "Selesai \u2713",
            onAction = { onProgress(it, 100) },
            onBoundsChanged = { colBounds["doing"] = it },
            onDragStart = { rec, rootPt -> draggingPlan = rec; dragPosInRoot = rootPt },
            onDrag = { delta ->
                dragPosInRoot += delta
                hoveredCol = colBounds.entries.firstOrNull { it.value.contains(dragPosInRoot) }?.key
            },
            onDragEnd = {
                val target = hoveredCol
                val dragged = draggingPlan
                if (target != null && dragged != null) {
                    onProgress(dragged, colToProgress(target))
                }
                draggingPlan = null
                hoveredCol = null
            }
        )
        KanbanColumn(
            colKey = "done",
            title = "Selesai",
            accent = TrilogyColors.Ok,
            items = done,
            isHovered = hoveredCol == "done",
            actionLabel = "Buka Ulang",
            onAction = { onProgress(it, 50) },
            onBoundsChanged = { colBounds["done"] = it },
            onDragStart = { rec, rootPt -> draggingPlan = rec; dragPosInRoot = rootPt },
            onDrag = { delta ->
                dragPosInRoot += delta
                hoveredCol = colBounds.entries.firstOrNull { it.value.contains(dragPosInRoot) }?.key
            },
            onDragEnd = {
                val target = hoveredCol
                val dragged = draggingPlan
                if (target != null && dragged != null) {
                    onProgress(dragged, colToProgress(target))
                }
                draggingPlan = null
                hoveredCol = null
            }
        )
    }
}

@Composable
private fun KanbanColumn(
    colKey: String,
    title: String,
    accent: Color,
    items: List<LocalRecord>,
    isHovered: Boolean,
    actionLabel: String,
    onAction: (LocalRecord) -> Unit,
    onBoundsChanged: (Rect) -> Unit,
    onDragStart: (LocalRecord, Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords -> onBoundsChanged(coords.boundsInRoot()) },
        colors = CardDefaults.cardColors(
            containerColor = if (isHovered) accent.copy(alpha = 0.14f) else TrilogyColors.BgSurface
        ),
        border = BorderStroke(if (isHovered) 2.dp else 1.dp, if (isHovered) accent else accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = accent)
                Text("${items.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
            }
            if (items.isEmpty()) {
                Text(if (isHovered) "Lepas di sini…" else "Kosong", fontSize = 11.sp, color = if (isHovered) accent else TrilogyColors.TextMuted)
            } else {
                items.forEach { rec ->
                    val d = rec.data
                    var cardOrigin by remember(rec.syncId) { mutableStateOf(Offset.Zero) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords -> cardOrigin = coords.boundsInRoot().topLeft }
                            .pointerInput(rec.syncId, colKey) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { local -> onDragStart(rec, cardOrigin + local) },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        onDrag(dragAmount)
                                    },
                                    onDragEnd = { onDragEnd() },
                                    onDragCancel = { onDragEnd() }
                                )
                            }
                            .clip(RoundedCornerShape(10.dp))
                            .background(TrilogyColors.BgCard)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                d.optString("name", "(Tanpa judul)"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TrilogyColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${d.optInt("progress", 0)}% · ${d.optString("plan_type", "Tugas")}",
                                fontSize = 10.sp,
                                color = TrilogyColors.TextMuted
                            )
                        }
                        OutlinedButton(onClick = { onAction(rec) }) {
                            Text(actionLabel, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPlanDialog(
    rec: LocalRecord,
    onDismiss: () -> Unit,
    onSave: (JSONObject) -> Unit,
    onDelete: () -> Unit
) {
    val orig = rec.data
    var name by remember(rec.syncId) { mutableStateOf(orig.optString("name", "")) }
    var planType by remember(rec.syncId) { mutableStateOf(orig.optString("plan_type", "Tugas")) }
    var targetDt by remember(rec.syncId) { mutableStateOf(orig.optString("target_datetime", "")) }
    var desc by remember(rec.syncId) { mutableStateOf(orig.optString("description", "")) }
    var recurrence by remember(rec.syncId) { mutableStateOf(orig.optString("recurrence", "Tidak")) }
    var priority by remember(rec.syncId) { mutableStateOf(orig.optString("priority", "Sedang")) }
    var newSub by remember(rec.syncId) { mutableStateOf("") }
    var subtasks by remember(rec.syncId) {
        val list = mutableListOf<Pair<String, Boolean>>()
        val arr = orig.optJSONArray("subtasks")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i)
                if (o != null) list.add(o.optString("title", "") to o.optBoolean("done", false))
            }
        }
        mutableStateOf(list)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = { Text("Edit Rencana & Sub-task", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Judul Rencana") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetDt, onValueChange = { targetDt = it }, label = { Text("Target (YYYY-MM-DD HH:mm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Catatan") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Text("Pengulangan:", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Tidak", "Harian", "Mingguan", "Bulanan").forEach { r ->
                        FilterChip(selected = recurrence == r, onClick = { recurrence = r }, label = { Text(r, fontSize = 10.sp) })
                    }
                }
                Text("Prioritas:", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Tinggi", "Sedang", "Rendah").forEach { pr ->
                        FilterChip(selected = priority == pr, onClick = { priority = pr }, label = { Text(pr, fontSize = 10.sp) })
                    }
                }
                Text("Sub-task (${subtasks.count { it.second }}/${subtasks.size}):", fontSize = 11.sp, color = TrilogyColors.Secondary, fontWeight = FontWeight.Bold)
                subtasks.forEachIndexed { idx, (stTitle, stDone) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = stDone, onCheckedChange = { ck ->
                            subtasks = subtasks.toMutableList().also { it[idx] = stTitle to ck }
                        })
                        Text(stTitle, fontSize = 12.sp, color = if (stDone) TrilogyColors.TextMuted else TrilogyColors.TextPrimary, modifier = Modifier.weight(1f))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = newSub, onValueChange = { newSub = it }, label = { Text("Tambah sub-task") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        val t = newSub.trim()
                        if (t.isNotEmpty()) {
                            subtasks = (subtasks + (t to false)).toMutableList()
                            newSub = ""
                        }
                    }) { Text("+") }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                onClick = {
                    val next = JSONObject(orig.toString())
                    next.put("name", name.trim().ifEmpty { "Rencana" })
                    next.put("plan_type", planType)
                    next.put("target_datetime", targetDt.trim())
                    next.put("description", desc.trim())
                    next.put("recurrence", recurrence)
                    next.put("priority", priority)
                    val sArr = JSONArray()
                    subtasks.forEach { (t, d) -> sArr.put(JSONObject().put("title", t).put("done", d)) }
                    next.put("subtasks", sArr)
                    if (subtasks.isNotEmpty()) {
                        val pct = (subtasks.count { it.second } * 100) / subtasks.size
                        next.put("progress", pct)
                        next.put("status", if (pct >= 100) "Done" else if (pct > 0) "In Progress" else "Not Started")
                    }
                    onSave(next)
                }
            ) { Text("Simpan") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Hapus", color = TrilogyColors.Danger) }
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        }
    )
}

@Composable
private fun EmptyNote(
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text, fontSize = 12.sp, color = TrilogyColors.TextMuted, modifier = Modifier.weight(1f))
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.PlanerRed)
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0C0A0D)
@Composable
private fun PlanerEmptyNotePreview() {
    TrilogyTheme {
        EmptyNote("Tidak ada rencana aktif untuk hari ini.")
    }
}

@Composable
private fun EisenhowerMatrixTab(
    plans: List<LocalRecord>,
    onToggle: (LocalRecord) -> Unit,
    onProgress: (LocalRecord, Int) -> Unit
) {
    val today = todayYmd()
    val tomorrow = LocalDate.now().plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
    val active = plans.filter { it.data.optString("status", "") != "Done" }
    fun isImportant(r: LocalRecord) = r.data.optString("priority", "") == "Tinggi"
    fun isUrgent(r: LocalRecord): Boolean {
        val y = extractYmd(r.data.optString("target_datetime", ""))
        return y.isNotEmpty() && y <= tomorrow
    }
    val q1 = active.filter { isImportant(it) && isUrgent(it) }
    val q2 = active.filter { isImportant(it) && !isUrgent(it) }
    val q3 = active.filter { !isImportant(it) && isUrgent(it) }
    val q4 = active.filter { !isImportant(it) && !isUrgent(it) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Eisenhower Matrix (Aktif • Hari ini $today)", fontSize = 12.sp, color = TrilogyColors.TextMuted)
        PlanSection("Q1 • Kerjakan Sekarang (Penting & Mendesak)", q1, TrilogyColors.Danger, onToggle, onProgress)
        PlanSection("Q2 • Jadwalkan (Penting, Belum Mendesak)", q2, TrilogyColors.Ok, onToggle, onProgress)
        PlanSection("Q3 • Ringan / Cepat (Mendesak, Biasa)", q3, TrilogyColors.Warn, onToggle, onProgress)
        PlanSection("Q4 • Tinjau / Hapus (Tidak Mendesak)", q4, TrilogyColors.Secondary, onToggle, onProgress)
    }
}

@Composable
private fun DailyRitualDialog(
    plans: List<LocalRecord>,
    onDismiss: () -> Unit,
    onRescheduleOverdueToToday: (List<LocalRecord>) -> Unit,
    onRolloverToTomorrow: (List<LocalRecord>) -> Unit
) {
    val today = todayYmd()
    val overdue = plans.filter {
        val y = extractYmd(it.data.optString("target_datetime", ""))
        it.data.optString("status", "") != "Done" && y.isNotEmpty() && y < today
    }
    val activeToday = plans.filter {
        val y = extractYmd(it.data.optString("target_datetime", ""))
        it.data.optString("status", "") != "Done" && y == today
    }
    val doneToday = plans.count {
        val y = extractYmd(it.data.optString("target_datetime", ""))
        it.data.optString("status", "") == "Done" && y == today
    }
    val ctxRit = LocalContext.current
    val prefsRit = remember { ctxRit.getSharedPreferences("trilogy_planer_prefs", android.content.Context.MODE_PRIVATE) }
    var todayMood by remember { mutableStateOf(prefsRit.getString("mood_$today", "") ?: "") }
    var mode by remember { mutableIntStateOf(if (java.time.LocalTime.now().hour < 16) 0 else 1) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text(
                if (mode == 0) "Ritual Pagi" else "Ritual Malam (Shutdown)",
                color = TrilogyColors.TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("Pagi", fontSize = 11.sp) })
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Malam", fontSize = 11.sp) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Energi:", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    listOf("Lelah", "Biasa", "Prima").forEach { m ->
                        FilterChip(
                            selected = todayMood == m,
                            onClick = {
                                todayMood = m
                                prefsRit.edit().putString("mood_$today", m).apply()
                            },
                            label = { Text(m, fontSize = 10.sp) }
                        )
                    }
                }
                if (mode == 0) {
                    Text(
                        "• Overdue: ${overdue.size} tugas\n• Jadwal hari ini: ${activeToday.size} tugas\n• Sudah selesai: $doneToday tugas",
                        fontSize = 12.sp,
                        color = TrilogyColors.TextPrimary
                    )
                    Text(
                        "Saran: rapikan tugas overdue ke hari ini agar fokus satu layar.",
                        fontSize = 11.sp,
                        color = TrilogyColors.TextMuted
                    )
                } else {
                    Text(
                        "• Selesai hari ini: $doneToday tugas\n• Belum rampung: ${activeToday.size} tugas",
                        fontSize = 12.sp,
                        color = TrilogyColors.TextPrimary
                    )
                    Text(
                        "Tutup hari dengan tenang: geser sisa tugas hari ini ke besok pagi (09:00).",
                        fontSize = 11.sp,
                        color = TrilogyColors.TextMuted
                    )
                }
            }
        },
        confirmButton = {
            if (mode == 0 && overdue.isNotEmpty()) {
                Button(
                    onClick = { onRescheduleOverdueToToday(overdue) },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.PlanerRed, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Geser Overdue ke Hari Ini") }
            } else if (mode == 1 && activeToday.isNotEmpty()) {
                Button(
                    onClick = { onRolloverToTomorrow(activeToday) },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Warn)
                ) { Text("Geser Sisa ke Besok") }
            } else {
                TextButton(onClick = onDismiss) { Text("Selesai") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF0C0A0D)
@Composable
private fun PlanerLoadMeterPreview() {
    TrilogyTheme {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DailyLoadMeterCard(totalEstMin = 210, capacityMin = 360)
            DailyLoadMeterCard(totalEstMin = 420, capacityMin = 360)
        }
    }
}
