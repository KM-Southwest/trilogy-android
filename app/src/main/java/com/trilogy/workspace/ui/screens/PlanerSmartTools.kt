package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

private val smartYmdRegex = Regex("^(\\d{4}-\\d{2}-\\d{2})")

private fun smartYmd(dt: String?): String {
    if (dt.isNullOrBlank() || dt == "null") return ""
    return smartYmdRegex.find(dt.trim())?.groupValues?.get(1) ?: ""
}

private fun smartHourMinute(dt: String?): Pair<Int, Int>? {
    if (dt.isNullOrBlank() || dt == "null") return null
    val norm = dt.replace("T", " ").trim()
    val part = norm.substringAfter(" ", "").take(5)
    if (!part.contains(":")) return null
    val h = part.substringBefore(":").toIntOrNull() ?: return null
    val m = part.substringAfter(":").toIntOrNull() ?: return null
    return if (h in 0..23 && m in 0..59) h to m else null
}

private fun priorityWeight(priority: String): Int = when (priority) {
    "Tinggi" -> 3
    "Sedang" -> 2
    else -> 1
}

private data class BatchTemplateItem(
    val name: String,
    val offsetTime: String,
    val priority: String,
    val minutes: Int,
    val planType: String = "Jadwal"
)

private data class BatchTemplate(
    val title: String,
    val desc: String,
    val items: List<BatchTemplateItem>
)

private val BUILTIN_BATCH_TEMPLATES = listOf(
    BatchTemplate(
        title = "Pagi Produktif",
        desc = "3 blok pagi (evaluasi, deep work, tindak lanjut).",
        items = listOf(
            BatchTemplateItem("Tinjau Prioritas & Email Pagi", "08:30", "Sedang", 30),
            BatchTemplateItem("Deep Work Tugas Utama", "09:00", "Tinggi", 90),
            BatchTemplateItem("Follow-up & Komunikasi Tim", "11:00", "Normal", 30)
        )
    ),
    BatchTemplate(
        title = "Review Mingguan",
        desc = "Rapikan target, tugas overdue, dan rencana minggu depan.",
        items = listOf(
            BatchTemplateItem("Evaluasi Pencapaian Minggu Ini", "15:00", "Tinggi", 30),
            BatchTemplateItem("Bersihkan Tugas Tanpa Tenggat", "15:30", "Sedang", 30),
            BatchTemplateItem("Susun 3 Fokus Minggu Depan", "16:00", "Tinggi", 30)
        )
    ),
    BatchTemplate(
        title = "Persiapan Proyek",
        desc = "Checklist cepat saat memulai proyek baru.",
        items = listOf(
            BatchTemplateItem("Tulis Ruang Lingkup & Target Proyek", "09:30", "Tinggi", 45, "Tugas"),
            BatchTemplateItem("Pecah Milestone & Tenggat", "10:15", "Tinggi", 45, "Tugas"),
            BatchTemplateItem("Siapkan Catatan & Bahan Referensi", "11:00", "Normal", 30, "Tugas")
        )
    )
)

/**
 * Dialog Smart Tools untuk Walk the Talk (Planer):
 * C1 Auto-Timeblock, C2 Focus Time Guard, C3 Triage Backlog,
 * C4 Dynamic Reflow, C5 Stale/Procrastination Detector, C6 Batch Routine Templates.
 */
@Composable
fun PlanerSmartToolsDialog(
    plans: List<LocalRecord>,
    repo: LocalRepository,
    onDismiss: () -> Unit,
    onDataChanged: (String) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0=Jadwal (C1/C2/C4), 1=Triage (C3), 2=Stale (C5), 3=Template (C6)
    var focusGuardOn by remember { mutableStateOf(true) }
    val focusStartHour = 9
    val focusEndHour = 11
    val today = LocalDate.now()
    val todayStr = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

    val activeToday = remember(plans) {
        plans.filter { it.data.optString("status", "") != "Done" && smartYmd(it.data.optString("target_datetime", "")) == todayStr }
    }
    val backlog = remember(plans) {
        plans.filter { it.data.optString("status", "") != "Done" && smartYmd(it.data.optString("target_datetime", "")).isEmpty() }
    }
    val stalePlans = remember(plans) {
        plans.filter {
            if (it.data.optString("status", "") == "Done") return@filter false
            val y = smartYmd(it.data.optString("target_datetime", ""))
            if (y.isEmpty()) return@filter false
            val d = try { LocalDate.parse(y) } catch (_: Exception) { null } ?: return@filter false
            ChronoUnit.DAYS.between(d, today) >= 3
        }
    }
    val focusConflicts = remember(activeToday, focusGuardOn) {
        if (!focusGuardOn) emptyList()
        else activeToday.filter {
            val hm = smartHourMinute(it.data.optString("target_datetime", ""))
            hm != null && hm.first in focusStartHour until focusEndHour && it.data.optString("priority", "") != "Tinggi"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text("Alat Cerdas Planer", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Jadwal",
                        "Triage (${backlog.size})",
                        "Tertunda (${stalePlans.size})",
                        "Template",
                        "Catatan",
                        "Laporan",
                        "Dump",
                        "Atur"
                    ).forEachIndexed { idx, label ->
                        FilterChip(
                            selected = tab == idx,
                            onClick = { tab = idx },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                when (tab) {
                    0 -> {
                        // C2: Focus Time Guard
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Focus Guard (09:00–11:00)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                    Text(
                                        if (focusConflicts.isEmpty()) "Aman — tidak ada bentrok prioritas rendah."
                                        else "${focusConflicts.size} tugas biasa masuk jam fokus!",
                                        fontSize = 10.sp,
                                        color = if (focusConflicts.isEmpty()) TrilogyColors.Ok else TrilogyColors.Warn
                                    )
                                }
                                Switch(checked = focusGuardOn, onCheckedChange = { focusGuardOn = it })
                            }
                        }

                        // C1: Auto-Timeblock (P1-8: hindari tabrakan dengan jadwal yang sudah terisi)
                        Button(
                            onClick = {
                                val occupied = mutableListOf<Pair<Int, Int>>()
                                val untimedToday = mutableListOf<LocalRecord>()
                                activeToday.forEach { rec ->
                                    val hm = smartHourMinute(rec.data.optString("target_datetime", ""))
                                    if (hm != null) {
                                        val s = hm.first * 60 + hm.second
                                        val dur = rec.data.optInt("estimated_minutes", 30).coerceIn(15, 180)
                                        occupied.add(s to (s + dur))
                                    } else {
                                        untimedToday.add(rec)
                                    }
                                }
                                if (focusGuardOn) {
                                    occupied.add((focusStartHour * 60) to (focusEndHour * 60))
                                }
                                val candidates = (untimedToday + backlog.take(3))
                                    .sortedByDescending { priorityWeight(it.data.optString("priority", "")) }
                                if (candidates.isEmpty()) {
                                    onDataChanged("Tidak ada tugas tanpa jam untuk dijadwalkan.")
                                    return@Button
                                }
                                fun findFreeSlot(startFrom: Int, dur: Int, limit: Int): Int? {
                                    var c = startFrom
                                    while (c + dur <= limit) {
                                        val end = c + dur
                                        val clash = occupied.firstOrNull { !(end <= it.first || c >= it.second) }
                                        if (clash == null) return c
                                        c = maxOf(c + 15, clash.second)
                                    }
                                    return null
                                }
                                var cursorMin = if (focusGuardOn) focusEndHour * 60 else 9 * 60
                                val endLimit = 17 * 60
                                var scheduled = 0
                                for (rec in candidates) {
                                    val dur = rec.data.optInt("estimated_minutes", 30).coerceIn(15, 120)
                                    val slot = findFreeSlot(cursorMin, dur, endLimit) ?: continue
                                    val hh = (slot / 60).toString().padStart(2, '0')
                                    val mm = (slot % 60).toString().padStart(2, '0')
                                    val next = JSONObject(rec.data.toString()).put("target_datetime", "$todayStr $hh:$mm")
                                    repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                    occupied.add(slot to (slot + dur))
                                    cursorMin = slot + dur
                                    scheduled += 1
                                }
                                onDataChanged("Auto-Timeblock: $scheduled tugas ditempatkan di slot kosong tanpa tabrakan.")
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.PlanerRed)
                        ) {
                            Text("Susun Jadwal Hari Ini (Auto-Timeblock)", fontSize = 12.sp)
                        }

                        // C4: Dynamic Reflow
                        OutlinedButton(
                            onClick = {
                                val now = LocalTime.now()
                                val nowMin = ((now.hour * 60 + now.minute + 14) / 15) * 15
                                val lateToday = activeToday.filter {
                                    val hm = smartHourMinute(it.data.optString("target_datetime", ""))
                                    hm != null && (hm.first * 60 + hm.second) < (now.hour * 60 + now.minute)
                                }.sortedByDescending { priorityWeight(it.data.optString("priority", "")) }
                                if (lateToday.isEmpty()) {
                                    onDataChanged("Tidak ada jadwal hari ini yang terlewat.")
                                    return@OutlinedButton
                                }
                                var cursor = nowMin.coerceAtLeast(8 * 60)
                                val tmrStr = today.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
                                var movedToday = 0
                                var movedTomorrow = 0
                                for (rec in lateToday) {
                                    val dur = rec.data.optInt("estimated_minutes", 30).coerceIn(15, 120)
                                    val next = JSONObject(rec.data.toString())
                                    if (cursor + dur <= 22 * 60) {
                                        val hh = (cursor / 60).toString().padStart(2, '0')
                                        val mm = (cursor % 60).toString().padStart(2, '0')
                                        next.put("target_datetime", "$todayStr $hh:$mm")
                                        cursor += dur
                                        movedToday += 1
                                    } else {
                                        next.put("target_datetime", "$tmrStr 09:00")
                                        movedTomorrow += 1
                                    }
                                    repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                }
                                onDataChanged("Dynamic Reflow: $movedToday digeser hari ini, $movedTomorrow ke besok.")
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Jadwal Meleset (Dynamic Reflow)", fontSize = 12.sp, color = TrilogyColors.Warn)
                        }
                    }

                    1 -> {
                        // C3: Universal Triage Mode
                        var idx by remember { mutableIntStateOf(0) }
                        val current = backlog.getOrNull(idx)
                        if (current == null) {
                            Text("Backlog 'Tanpa Tenggat' bersih! Tidak ada tugas tersisa.", fontSize = 12.sp, color = TrilogyColors.Ok)
                        } else {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                                border = BorderStroke(1.dp, TrilogyColors.Secondary.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("BACKLOG ${idx + 1} / ${backlog.size}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                                    Text(
                                        current.data.optString("name", "(Tanpa judul)"),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrilogyColors.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Button(
                                            onClick = {
                                                val next = JSONObject(current.data.toString()).put("target_datetime", "$todayStr 09:00")
                                                repo.upsertLocalEdit("planer", "plans", current.syncId, next)
                                                onDataChanged("Dipindah ke hari ini.")
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.PlanerRed)
                                        ) { Text("Hari Ini", fontSize = 10.sp) }
                                        OutlinedButton(onClick = {
                                            val tmr = today.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
                                            val next = JSONObject(current.data.toString()).put("target_datetime", "$tmr 09:00")
                                            repo.upsertLocalEdit("planer", "plans", current.syncId, next)
                                            onDataChanged("Dipindah ke besok.")
                                        }) { Text("Besok", fontSize = 10.sp) }
                                        OutlinedButton(onClick = {
                                            repo.softDelete("planer", "plans", current.syncId)
                                            onDataChanged("Tugas dihapus dari backlog.")
                                        }) { Text("Hapus", fontSize = 10.sp, color = TrilogyColors.Danger) }
                                    }
                                    if (backlog.size > 1) {
                                        TextButton(onClick = { idx = (idx + 1) % backlog.size }) {
                                            Text("Lewati →", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // C5: Stale / Procrastination Detector
                        if (stalePlans.isEmpty()) {
                            Text("Tidak ada tugas yang tertunda ≥ 3 hari. Bagus!", fontSize = 12.sp, color = TrilogyColors.Ok)
                        } else {
                            stalePlans.take(6).forEach { rec ->
                                val y = smartYmd(rec.data.optString("target_datetime", ""))
                                val daysLate = try { ChronoUnit.DAYS.between(LocalDate.parse(y), today) } catch (_: Exception) { 0L }
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                                    border = BorderStroke(1.dp, TrilogyColors.Danger.copy(alpha = 0.45f)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(rec.data.optString("name", "(Tanpa judul)"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Tertunda $daysLate hari ($y)", fontSize = 10.sp, color = TrilogyColors.Danger)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            OutlinedButton(onClick = {
                                                val tmr = today.plusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
                                                val next = JSONObject(rec.data.toString()).put("target_datetime", "$tmr 09:00")
                                                repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                                onDataChanged("Dijadwalkan ulang ke besok.")
                                            }) { Text("Besok", fontSize = 10.sp) }
                                            OutlinedButton(onClick = {
                                                val next = JSONObject(rec.data.toString()).put("target_datetime", "").put("plan_type", "Tanpa Tenggat")
                                                repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                                onDataChanged("Dipindah ke Tanpa Tenggat.")
                                            }) { Text("Lepas Tenggat", fontSize = 10.sp) }
                                            // H2: Magic Breakdown (P1-10: cegah duplikasi langkah)
                                            OutlinedButton(onClick = {
                                                val next = JSONObject(rec.data.toString())
                                                val arr = next.optJSONArray("subtasks") ?: org.json.JSONArray()
                                                val existingTitles = mutableSetOf<String>()
                                                for (i in 0 until arr.length()) {
                                                    arr.optJSONObject(i)?.optString("title", "")?.trim()?.lowercase()?.let {
                                                        if (it.isNotEmpty()) existingTitles.add(it)
                                                    }
                                                }
                                                val title = next.optString("name", "tugas ini")
                                                var addedCount = 0
                                                listOf(
                                                    "Siapkan bahan & buka hal terkait '$title'",
                                                    "Kerjakan bagian paling kecil (10 menit pertama)",
                                                    "Cek hasil akhir & tandai selesai"
                                                ).forEach { step ->
                                                    if (step.trim().lowercase() !in existingTitles) {
                                                        arr.put(JSONObject().put("title", step).put("done", false))
                                                        addedCount++
                                                    }
                                                }
                                                if (addedCount > 0) {
                                                    next.put("subtasks", arr)
                                                    repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                                    onDataChanged("Ditambahkan $addedCount langkah kecil!")
                                                } else {
                                                    onDataChanged("Langkah kecil sudah ada (tidak diduplikasi).")
                                                }
                                            }) { Text("Pecah", fontSize = 10.sp, color = TrilogyColors.Ok) }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        // C6: Batch Routine Templates
                        BUILTIN_BATCH_TEMPLATES.forEach { tpl ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                                border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tpl.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                        Text(tpl.desc, fontSize = 10.sp, color = TrilogyColors.TextMuted)
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Button(
                                        onClick = {
                                            tpl.items.forEach { item ->
                                                val sid = "plan-${UUID.randomUUID().toString().take(12)}"
                                                val data = JSONObject()
                                                    .put("sync_id", sid)
                                                    .put("name", item.name)
                                                    .put("plan_type", item.planType)
                                                    .put("status", "Not Started")
                                                    .put("progress", 0)
                                                    .put("priority", item.priority)
                                                    .put("estimated_minutes", item.minutes)
                                                    .put("target_datetime", "$todayStr ${item.offsetTime}")
                                                repo.upsertLocalEdit("planer", "plans", sid, data)
                                            }
                                            onDataChanged("Template '${tpl.title}' (${tpl.items.size} tugas) ditambahkan.")
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
                                    ) { Text("Pakai", fontSize = 11.sp) }
                                }
                            }
                        }
                    }

                    4 -> {
                        // E1: Tarik checklist - [ ], ☐, & @todo dari Catatan (P1-10: plus deduplikasi)
                        val todoHits = remember {
                            val pages = repo.list("catatan", "pages")
                            val seen = mutableSetOf<String>()
                            val out = mutableListOf<Pair<String, String>>()
                            pages.forEach { pg ->
                                val title = pg.data.optString("title", "Catatan").let { if (it.isBlank() || it == "null") "Catatan" else it }
                                val body = pg.data.optString("content_text", pg.data.optString("content", ""))
                                body.lines().forEach { line ->
                                    val t = line.trim()
                                    val extracted = when {
                                        t.startsWith("- [ ] ") -> t.removePrefix("- [ ] ").trim()
                                        t.startsWith("☐ ") -> t.removePrefix("☐ ").trim()
                                        t.contains("@todo", ignoreCase = true) -> t.replace(Regex("@todo\\s*:?", RegexOption.IGNORE_CASE), "").trim()
                                        else -> ""
                                    }
                                    val key = "${title.lowercase()}|${extracted.lowercase()}"
                                    if (extracted.isNotBlank() && seen.add(key)) {
                                        out.add(title to extracted)
                                    }
                                }
                            }
                            out.take(10)
                        }
                        if (todoHits.isEmpty()) {
                            Text("Tidak ditemukan checklist '- [ ]', '☐', atau '@todo' di Catatan.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                        } else {
                            todoHits.forEach { (pgTitle, taskText) ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                                    border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(taskText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("Dari: $pgTitle", fontSize = 10.sp, color = TrilogyColors.CatatanYellow)
                                        }
                                        Button(
                                            onClick = {
                                                val sid = "plan-${UUID.randomUUID().toString().take(12)}"
                                                val data = JSONObject()
                                                    .put("sync_id", sid)
                                                    .put("name", taskText)
                                                    .put("plan_type", "Tugas")
                                                    .put("status", "Not Started")
                                                    .put("progress", 0)
                                                    .put("priority", "Normal")
                                                    .put("target_datetime", "$todayStr 09:00")
                                                    .put("linked_page_title", pgTitle)
                                                repo.upsertLocalEdit("planer", "plans", sid, data)
                                                onDataChanged("Diimpor dari Catatan: $taskText")
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.PlanerRed)
                                        ) { Text("Impor", fontSize = 10.sp) }
                                    }
                                }
                            }
                        }
                    }

                    5 -> {
                        // E2: Ringkasan Mingguan Shareable (Markdown / WA)
                        val clipboard = LocalClipboardManager.current
                        val cutoff7 = today.minusDays(6).format(DateTimeFormatter.ISO_LOCAL_DATE)
                        val done7 = plans.count { it.data.optString("status", "") == "Done" && smartYmd(it.data.optString("target_datetime", "")) >= cutoff7 }
                        val activeCnt = plans.count { it.data.optString("status", "") != "Done" && !it.data.optBoolean("archived", false) }
                        val reportText = remember(plans) {
                            buildString {
                                appendLine("Walk the Talk — Ringkasan Mingguan ($todayStr)")
                                appendLine("• Selesai 7 hari terakhir: $done7 tugas")
                                appendLine("• Tugas aktif tersisa: $activeCnt")
                                appendLine("• Overdue ≥ 3 hari: ${stalePlans.size}")
                                if (stalePlans.isNotEmpty()) {
                                    appendLine("Prioritas tindak lanjut:")
                                    stalePlans.take(3).forEach {
                                        appendLine("  - ${it.data.optString("name", "(Tanpa judul)")}")
                                    }
                                }
                            }.trim()
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(reportText, modifier = Modifier.padding(10.dp), fontSize = 11.sp, color = TrilogyColors.TextPrimary)
                        }
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(reportText))
                                onDataChanged("Ringkasan mingguan disalin ke clipboard.")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Ok)
                        ) { Text("Salin Ringkasan (WA / Markdown)", fontSize = 12.sp) }

                        // I2: Time Budget & Audit Mingguan + Akurasi Estimasi
                        val estTotal = plans.filter { smartYmd(it.data.optString("target_datetime", "")) >= cutoff7 }.sumOf { it.data.optInt("estimated_minutes", 0).coerceAtLeast(0) }
                        val actTotal = plans.filter { smartYmd(it.data.optString("target_datetime", "")) >= cutoff7 }.sumOf { it.data.optInt("actual_minutes", 0).coerceAtLeast(0) }
                        val byType = remember(plans) {
                            plans.filter { smartYmd(it.data.optString("target_datetime", "")) >= cutoff7 }
                                .groupBy { it.data.optString("plan_type", "Tugas").ifBlank { "Tugas" } }
                                .mapValues { (_, list) -> list.sumOf { it.data.optInt("estimated_minutes", 30).coerceAtLeast(0) } }
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Time Budget 7 Hari", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                byType.entries.sortedByDescending { it.value }.forEach { (tp, mins) ->
                                    Text("• $tp: ${mins}m (${"%.1f".format(mins / 60.0)}j)", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                                }
                                if (estTotal > 0 || actTotal > 0) {
                                    Text("Estimasi vs Aktual: ${estTotal}m vs ${actTotal}m", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.Secondary)
                                }
                            }
                        }

                        // I3: Insight Energi x Produktivitas (14 hari)
                        val ctxRep = LocalContext.current
                        val moodInsight = remember(plans) {
                            val prefsRep = ctxRep.getSharedPreferences("trilogy_planer_prefs", android.content.Context.MODE_PRIVATE)
                            val buckets = mutableMapOf<String, MutableList<Int>>()
                            for (offset in 0..13) {
                                val d = today.minusDays(offset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
                                val mood = prefsRep.getString("mood_$d", "") ?: ""
                                if (mood.isNotBlank()) {
                                    val doneCnt = plans.count { it.data.optString("status", "") == "Done" && smartYmd(it.data.optString("target_datetime", "")) == d }
                                    buckets.getOrPut(mood) { mutableListOf() }.add(doneCnt)
                                }
                            }
                            buckets
                        }
                        if (moodInsight.isNotEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Insight Energi × Selesai (14h)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                    moodInsight.forEach { (mood, vals) ->
                                        val avg = if (vals.isEmpty()) 0.0 else vals.average()
                                        Text("• $mood: rata-rata ${"%.1f".format(avg)} tugas/hari (${vals.size} hari)", fontSize = 10.sp, color = TrilogyColors.Ok)
                                    }
                                }
                            }
                        }

                        // I4: Ekspor Kalender .ics (offline iCalendar)
                        OutlinedButton(
                            onClick = {
                                val ics = buildString {
                                    appendLine("BEGIN:VCALENDAR")
                                    appendLine("VERSION:2.0")
                                    appendLine("PRODID:-//Trilogy Workspace//Walk the Talk//ID")
                                    plans.filter { it.data.optString("status", "") != "Done" && smartYmd(it.data.optString("target_datetime", "")).isNotEmpty() }
                                        .take(50)
                                        .forEach { r ->
                                            val y = smartYmd(r.data.optString("target_datetime", "")).replace("-", "")
                                            val hm = smartHourMinute(r.data.optString("target_datetime", "")) ?: (9 to 0)
                                            val hh = hm.first.toString().padStart(2, '0')
                                            val mm = hm.second.toString().padStart(2, '0')
                                            val name = r.data.optString("name", "Rencana").replace("\n", " ")
                                            appendLine("BEGIN:VEVENT")
                                            appendLine("UID:${r.syncId}@trilogy")
                                            appendLine("DTSTART:${y}T${hh}${mm}00")
                                            appendLine("SUMMARY:$name")
                                            appendLine("END:VEVENT")
                                        }
                                    appendLine("END:VCALENDAR")
                                }
                                clipboard.setText(AnnotatedString(ics))
                                onDataChanged("Format kalender .ics disalin ke clipboard (siap tempel/impor).")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Salin Ekspor Kalender (.ics)", fontSize = 12.sp, color = TrilogyColors.CatatanYellow) }
                    }

                    6 -> {
                        // H4: Brain Dump Multi-Tugas -> parse banyak baris sekaligus
                        var dumpText by remember { mutableStateOf("") }
                        Text("Tempel atau ketik beberapa rencana (1 baris = 1 tugas). Mendukung besok, lusa, jam HH:mm, !tinggi.", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                        OutlinedTextField(
                            value = dumpText,
                            onValueChange = { dumpText = it },
                            placeholder = { Text("Beli kabel USB\nBesok 10:00 kirim laporan !tinggi\nCek tagihan internet") },
                            modifier = Modifier.fillMaxWidth().height(110.dp),
                            maxLines = 6
                        )
                        Button(
                            onClick = {
                                val lines = dumpText.lines().map { it.trim().removePrefix("- ").removePrefix("* ").trim() }.filter { it.isNotBlank() }
                                if (lines.isEmpty()) {
                                    onDataChanged("Tulis minimal 1 baris rencana.")
                                    return@Button
                                }
                                lines.forEach { raw ->
                                    val low = raw.lowercase()
                                    val d = when {
                                        Regex("\\blusa\\b").containsMatchIn(low) -> today.plusDays(2)
                                        Regex("\\bbesok\\b").containsMatchIn(low) -> today.plusDays(1)
                                        else -> today
                                    }
                                    val tm = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b").find(raw)
                                    val hhmm = if (tm != null) "${tm.groupValues[1].padStart(2, '0')}:${tm.groupValues[2]}" else "09:00"
                                    val prio = when {
                                        Regex("!tinggi\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> "Tinggi"
                                        Regex("!rendah\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> "Rendah"
                                        else -> "Normal"
                                    }
                                    val clean = raw
                                        .replace(Regex("\\b(besok|lusa)\\b", RegexOption.IGNORE_CASE), "")
                                        .replace(Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b"), "")
                                        .replace(Regex("!(tinggi|sedang|rendah)\\b", RegexOption.IGNORE_CASE), "")
                                        .replace(Regex("\\s+"), " ").trim().ifBlank { raw }
                                    val sid = "plan-${UUID.randomUUID().toString().take(12)}"
                                    val data = JSONObject()
                                        .put("sync_id", sid)
                                        .put("name", clean)
                                        .put("plan_type", "Tugas")
                                        .put("status", "Not Started")
                                        .put("progress", 0)
                                        .put("priority", prio)
                                        .put("target_datetime", "${d.format(DateTimeFormatter.ISO_LOCAL_DATE)} $hhmm")
                                    repo.upsertLocalEdit("planer", "plans", sid, data)
                                }
                                dumpText = ""
                                onDataChanged("Brain Dump: ${lines.size} rencana berhasil ditambahkan!")
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.PlanerRed)
                        ) { Text("Ubah Jadi Rencana", fontSize = 12.sp) }
                    }

                    else -> {
                        // E4: Quiet Hours & Pengingat Ganda + H3: Mode Tenang + E5: Arsip > 30 hari
                        val ctx = LocalContext.current
                        val prefs = remember { ctx.getSharedPreferences("trilogy_planer_prefs", android.content.Context.MODE_PRIVATE) }
                        var quietHoursOn by remember { mutableStateOf(prefs.getBoolean("quiet_hours_on", true)) }
                        var doubleRemindOn by remember { mutableStateOf(prefs.getBoolean("double_remind_on", false)) }
                        var calmModeOn by remember { mutableStateOf(prefs.getBoolean("calm_mode_on", false)) }
                        val oldDone = remember(plans) {
                            plans.filter {
                                if (it.data.optString("status", "") != "Done" || it.data.optBoolean("archived", false)) return@filter false
                                val y = smartYmd(it.data.optString("target_datetime", ""))
                                val d = try { LocalDate.parse(y) } catch (_: Exception) { null } ?: return@filter false
                                ChronoUnit.DAYS.between(d, today) > 30
                            }
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Quiet Hours (22:00–06:00)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                        Text("Tunda notifikasi pengingat di jam istirahat.", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                                    }
                                    Switch(checked = quietHoursOn, onCheckedChange = {
                                        quietHoursOn = it
                                        prefs.edit().putBoolean("quiet_hours_on", it).apply()
                                    })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Pengingat Ganda (H-1 + 15m)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                        Text("Notifikasi awal sehari sebelumnya & menjelang mulai.", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                                    }
                                    Switch(checked = doubleRemindOn, onCheckedChange = {
                                        doubleRemindOn = it
                                        prefs.edit().putBoolean("double_remind_on", it).apply()
                                    })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Mode Tenang (Shame-Free)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                        Text("Redam label merah 'Terlambat' menjadi nada lembut.", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                                    }
                                    Switch(checked = calmModeOn, onCheckedChange = {
                                        calmModeOn = it
                                        prefs.edit().putBoolean("calm_mode_on", it).apply()
                                    })
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                oldDone.forEach { rec ->
                                    val next = JSONObject(rec.data.toString()).put("archived", true)
                                    repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                }
                                onDataChanged(if (oldDone.isEmpty()) "Tidak ada tugas selesai > 30 hari." else "${oldDone.size} tugas selesai lama diarsipkan.")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Arsipkan Selesai > 30 Hari (${oldDone.size})", fontSize = 12.sp, color = TrilogyColors.Warn)
                        }
                        // G4: Lihat & pulihkan rencana yang sudah diarsipkan
                        val archivedItems = remember(plans) {
                            repo.list("planer", "plans").filter { it.data.optBoolean("archived", false) }
                        }
                        if (archivedItems.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    archivedItems.forEach { rec ->
                                        val next = JSONObject(rec.data.toString()).put("archived", false)
                                        repo.upsertLocalEdit("planer", "plans", rec.syncId, next)
                                    }
                                    onDataChanged("${archivedItems.size} rencana dipulihkan dari arsip.")
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Pulihkan Semua Arsip (${archivedItems.size})", fontSize = 12.sp, color = TrilogyColors.Secondary)
                            }
                        }
                        // F5: Conflict Inspector Supabase (pending isDirty items)
                        val dirtyItems = remember(plans) { plans.filter { it.isDirty } }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                            border = BorderStroke(1.dp, if (dirtyItems.isEmpty()) TrilogyColors.Ok.copy(alpha = 0.4f) else TrilogyColors.Warn.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Diagnostik Sync Supabase", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                if (dirtyItems.isEmpty()) {
                                    Text("Semua rencana sudah sinkron (0 tertunda).", fontSize = 10.sp, color = TrilogyColors.Ok)
                                } else {
                                    Text("${dirtyItems.size} rencana menunggu upload:", fontSize = 10.sp, color = TrilogyColors.Warn)
                                    dirtyItems.take(4).forEach { itRec ->
                                        val ts = itRec.data.optString("updated_at", "-").take(16).replace("T", " ")
                                        Text("• ${itRec.data.optString("name", "(Tanpa judul)")} ($ts)", fontSize = 10.sp, color = TrilogyColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

/** D1 — Pita waktu ringkas 06:00–22:00 dengan blok jadwal & garis jam sekarang. */
@Composable
fun DayTimelineMiniBar(plans: List<LocalRecord>) {
    val todayStr = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    val timedToday = remember(plans) {
        plans.filter {
            it.data.optString("status", "") != "Done" &&
                smartYmd(it.data.optString("target_datetime", "")) == todayStr &&
                smartHourMinute(it.data.optString("target_datetime", "")) != null
        }
    }
    if (timedToday.isEmpty()) return
    val startMin = 6 * 60f
    val totalMin = (22 - 6) * 60f
    val now = LocalTime.now()
    val nowFrac = ((now.hour * 60 + now.minute - startMin) / totalMin).coerceIn(0f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TIMELINE HARI INI", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
                Text("${timedToday.size} terjadwal", fontSize = 10.sp, color = TrilogyColors.Secondary)
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(TrilogyColors.BgCard)
            ) {
                val barW = maxWidth
                timedToday.forEach { rec ->
                    val hm = smartHourMinute(rec.data.optString("target_datetime", "")) ?: return@forEach
                    val s = ((hm.first * 60 + hm.second - startMin) / totalMin).coerceIn(0f, 0.98f)
                    val dur = rec.data.optInt("estimated_minutes", 30).coerceIn(20, 180)
                    val wFrac = (dur / totalMin).coerceIn(0.03f, 1f - s)
                    val col = if (rec.data.optString("priority", "") == "Tinggi") TrilogyColors.Danger else TrilogyColors.PlanerRed
                    Box(
                        modifier = Modifier
                            .offset(x = barW * s)
                            .width(barW * wFrac)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(col.copy(alpha = 0.85f))
                    )
                }
                Box(
                    modifier = Modifier
                        .offset(x = barW * nowFrac)
                        .width(2.dp)
                        .height(14.dp)
                        .background(TrilogyColors.Warn)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("06:00", fontSize = 9.sp, color = TrilogyColors.TextMuted)
                Text("14:00", fontSize = 9.sp, color = TrilogyColors.TextMuted)
                Text("22:00", fontSize = 9.sp, color = TrilogyColors.TextMuted)
            }
        }
    }
}

/** D2 — Grafik batang 7 hari terakhir (jumlah rencana selesai). */
@Composable
fun WeeklyDoneMiniChart(plans: List<LocalRecord>) {
    val today = LocalDate.now()
    val days = remember(plans) {
        (6 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            val y = d.format(DateTimeFormatter.ISO_LOCAL_DATE)
            val count = plans.count {
                it.data.optString("status", "") == "Done" && smartYmd(it.data.optString("target_datetime", "")) == y
            }
            d.dayOfWeek.name.take(2) to count
        }
    }
    val maxCount = (days.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    val total7 = days.sumOf { it.second }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("7 HARI TERAKHIR", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
                Text("$total7 selesai", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Ok)
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(34.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                days.forEach { (label, cnt) ->
                    val hDp = (4 + (cnt.toFloat() / maxCount) * 20f).dp
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(hDp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (cnt > 0) TrilogyColors.Ok else TrilogyColors.BgCard)
                        )
                        Text(label, fontSize = 8.sp, color = TrilogyColors.TextMuted)
                    }
                }
            }
        }
    }
}

/** D5 — Pill status jumlah item menunggu sinkronisasi Supabase. */
@Composable
fun SyncPendingBadge(pendingCount: Int) {
    if (pendingCount <= 0) return
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(TrilogyColors.Warn.copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "Sync: $pendingCount",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = TrilogyColors.Warn
        )
    }
}

