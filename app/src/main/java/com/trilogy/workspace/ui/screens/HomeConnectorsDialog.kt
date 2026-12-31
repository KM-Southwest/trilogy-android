package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.ui.theme.TrilogyColors
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs

private fun fmtRp(amount: Double): String {
    val safe = if (amount.isFinite()) amount else 0.0
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (safe < 0) "-" else ""}Rp ${nf.format(abs(safe))}"
}

private data class CalEvent(
    val dateIso: String,
    val layer: String,
    val badge: String,
    val title: String,
    val detail: String,
    val module: String,
    val isOverdue: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedCalendarDialog(
    plans: List<LocalRecord>,
    debts: List<LocalRecord>,
    goals: List<LocalRecord>,
    pages: List<LocalRecord>,
    txs: List<LocalRecord> = emptyList(),
    onDismiss: () -> Unit,
    onNavigateModule: (String) -> Unit,
) {
    var showPlaner by remember { mutableStateOf(true) }
    var showKeuangan by remember { mutableStateOf(true) }
    var showCatatan by remember { mutableStateOf(true) }
    var showHeatmap by remember { mutableStateOf(false) }

    val today = remember { LocalDate.now() }
    val todayIso = remember { today.toString() }
    var currentMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDateIso by remember { mutableStateOf(todayIso) }

    val events = remember(plans, debts, goals, pages) {
        val list = mutableListOf<CalEvent>()
        plans.forEach { r ->
            val d = r.data.optString("target_datetime", "").take(10)
            if (d.length == 10 && r.data.optString("status", "") != "Done") {
                list.add(
                    CalEvent(
                        dateIso = d,
                        layer = "planer",
                        badge = "🟥 Tugas",
                        title = r.data.optString("name", "(Tanpa judul)"),
                        detail = r.data.optString("status", "Belum"),
                        module = "planer",
                        isOverdue = d < todayIso,
                    )
                )
            }
        }
        debts.filter { it.data.optString("status", "Aktif") == "Aktif" }.forEach { r ->
            val d = r.data.optString("next_due_date", "").take(10)
            if (d.length == 10) {
                list.add(
                    CalEvent(
                        dateIso = d,
                        layer = "keuangan",
                        badge = "🟧 Utang",
                        title = r.data.optString("source_name", "Utang"),
                        detail = "Cicilan ${fmtRp(r.data.optDouble("installment_amount", 0.0))}",
                        module = "keuangan",
                        isOverdue = d < todayIso,
                    )
                )
            }
        }
        goals.filter { it.data.optInt("is_active", 1) != 0 }.forEach { r ->
            val d = r.data.optString("target_date", "").take(10)
            if (d.length == 10) {
                val sv = r.data.optDouble("current_saved", 0.0)
                val tg = r.data.optDouble("target_amount", 0.0)
                list.add(
                    CalEvent(
                        dateIso = d,
                        layer = "keuangan",
                        badge = "🟧 Goal",
                        title = r.data.optString("name", "Target Tabungan"),
                        detail = "${fmtRp(sv)} / ${fmtRp(tg)}",
                        module = "keuangan",
                    )
                )
            }
        }
        pages.forEach { r ->
            val d = r.updatedAt.take(10)
            if (d.length == 10) {
                list.add(
                    CalEvent(
                        dateIso = d,
                        layer = "catatan",
                        badge = "🟨 Catatan",
                        title = r.data.optString("title", "Halaman"),
                        detail = "Diperbarui $d",
                        module = "catatan",
                    )
                )
            }
        }
        list
    }

    val dailyExpense = remember(txs) {
        val map = mutableMapOf<String, Double>()
        txs.forEach { r ->
            val t = r.data.optString("tx_type", r.data.optString("type", "")).lowercase()
            if (t == "expense" || t == "pengeluaran") {
                val d = r.data.optString("occurred_at", r.updatedAt).take(10)
                if (d.length == 10) {
                    map[d] = (map[d] ?: 0.0) + r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                }
            }
        }
        map
    }
    val avgDailyExp = remember(dailyExpense) {
        if (dailyExpense.isEmpty()) 100_000.0 else (dailyExpense.values.average().coerceAtLeast(10_000.0))
    }

    val visibleByDate = remember(events, showPlaner, showKeuangan, showCatatan) {
        events.filter {
            (it.layer == "planer" && showPlaner) ||
                (it.layer == "keuangan" && showKeuangan) ||
                (it.layer == "catatan" && showCatatan)
        }.groupBy { it.dateIso }
    }

    val dayEvents = visibleByDate[selectedDateIso] ?: emptyList()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Kalender Terpadu",
                    color = TrilogyColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(onClick = { currentMonth = currentMonth.minusMonths(1) }) {
                        Text("‹", color = TrilogyColors.TextPrimary, fontSize = 18.sp)
                    }
                    TextButton(onClick = {
                        currentMonth = YearMonth.from(today)
                        selectedDateIso = todayIso
                    }) {
                        Text(currentMonth.toString(), color = TrilogyColors.Secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { currentMonth = currentMonth.plusMonths(1) }) {
                        Text("›", color = TrilogyColors.TextPrimary, fontSize = 18.sp)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = showPlaner,
                        onClick = { showPlaner = !showPlaner },
                        label = { Text("Planer", fontSize = 10.sp) },
                    )
                    FilterChip(
                        selected = showKeuangan,
                        onClick = { showKeuangan = !showKeuangan },
                        label = { Text("Uang", fontSize = 10.sp) },
                    )
                    FilterChip(
                        selected = showCatatan,
                        onClick = { showCatatan = !showCatatan },
                        label = { Text("Note", fontSize = 10.sp) },
                    )
                    FilterChip(
                        selected = showHeatmap,
                        onClick = { showHeatmap = !showHeatmap },
                        label = { Text("Hemat", fontSize = 10.sp) },
                    )
                }

                // Weekday headers
                val dayNames = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")
                Row(modifier = Modifier.fillMaxWidth()) {
                    dayNames.forEach { dn ->
                        Text(
                            dn,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrilogyColors.TextMuted,
                        )
                    }
                }

                // Monthly grid with rounded cell borders + multi-dots inside each box
                val firstDay = currentMonth.atDay(1)
                val leadingBlanks = (firstDay.dayOfWeek.value - 1) // Mon=0..Sun=6
                val daysInMonth = currentMonth.lengthOfMonth()
                val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (rowIdx in 0 until (totalCells / 7)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (colIdx in 0 until 7) {
                                val cellNum = rowIdx * 7 + colIdx - leadingBlanks + 1
                                if (cellNum < 1 || cellNum > daysInMonth) {
                                    Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                                } else {
                                    val dateIso = currentMonth.atDay(cellNum).toString()
                                    val cellEvs = visibleByDate[dateIso] ?: emptyList()
                                    val isSelected = dateIso == selectedDateIso
                                    val isToday = dateIso == todayIso
                                    val hasOverdue = cellEvs.any { it.isOverdue }

                                    val cellBg = when {
                                        showHeatmap && dateIso <= todayIso -> {
                                            val exp = dailyExpense[dateIso] ?: 0.0
                                            when {
                                                exp <= avgDailyExp * 0.7 -> Color(0xFF2EA060).copy(alpha = 0.42f)
                                                exp <= avgDailyExp * 1.15 -> Color(0xFFF5C542).copy(alpha = 0.35f)
                                                else -> Color(0xFFE53935).copy(alpha = 0.45f)
                                            }
                                        }
                                        isSelected -> TrilogyColors.Accent.copy(alpha = 0.65f)
                                        isToday -> TrilogyColors.Accent.copy(alpha = 0.22f)
                                        else -> Color.White.copy(alpha = 0.04f)
                                    }
                                    val borderCol = when {
                                        isSelected -> Color.White
                                        isToday -> TrilogyColors.Secondary
                                        else -> Color.White.copy(alpha = 0.12f)
                                    }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(cellBg)
                                            .border(1.dp, borderCol, RoundedCornerShape(7.dp))
                                            .clickable { selectedDateIso = dateIso },
                                    ) {
                                        if (hasOverdue && !isSelected) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(3.dp)
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFE53935))
                                            )
                                        }
                                        Text(
                                            "$cellNum",
                                            modifier = Modifier.align(Alignment.Center).padding(bottom = 6.dp),
                                            fontSize = 11.sp,
                                            fontWeight = if (isToday || isSelected || cellEvs.isNotEmpty()) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else TrilogyColors.TextPrimary,
                                        )
                                        val layers = cellEvs.map { it.layer }.distinct()
                                        if (layers.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                listOf("planer", "keuangan", "catatan").forEach { ly ->
                                                    if (ly in layers) {
                                                        val dc = when (ly) {
                                                            "planer" -> Color(0xFFE53935)
                                                            "keuangan" -> Color(0xFFF97316)
                                                            else -> Color(0xFFFACC15)
                                                        }
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(dc)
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
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    "Agenda $selectedDateIso (${dayEvents.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrilogyColors.Secondary,
                )
                if (dayEvents.isEmpty()) {
                    Text("Tidak ada agenda di tanggal ini.", color = TrilogyColors.TextMuted, fontSize = 11.sp)
                } else {
                    dayEvents.forEach { ev ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateModule(ev.module) },
                            color = TrilogyColors.BgRoot,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                        ) {
                            Column(modifier = Modifier.padding(9.dp)) {
                                Text(
                                    "${ev.badge}${if (ev.isOverdue) " · OVERDUE" else ""}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ev.isOverdue) Color(0xFFF06C7A) else TrilogyColors.Secondary,
                                )
                                Text(
                                    ev.title,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TrilogyColors.TextPrimary,
                                )
                                Text(ev.detail, fontSize = 10.sp, color = TrilogyColors.TextMuted)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { onNavigateModule("planer") }) {
                    Text("+ Tugas", color = TrilogyColors.TextPrimary, fontSize = 11.sp)
                }
                TextButton(onClick = { onNavigateModule("keuangan") }) {
                    Text("+ Biaya", color = TrilogyColors.TextPrimary, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup", color = TrilogyColors.Secondary) }
        },
    )
}

@Composable
fun SmartInsightsDialog(
    netBalance: Double,
    txs: List<LocalRecord>,
    plans: List<LocalRecord>,
    pages: List<LocalRecord>,
    onDismiss: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val since30 = remember { today.minusDays(29).toString() }
    val since7 = remember { today.minusDays(6).toString() }

    val exp30 = remember(txs) {
        txs.filter {
            val t = it.data.optString("tx_type", it.data.optString("type", "")).lowercase()
            val d = it.data.optString("occurred_at", it.updatedAt).take(10)
            (t == "expense" || t == "pengeluaran") && d >= since30
        }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    }
    val burnDaily = exp30 / 30.0
    val runway = if (burnDaily > 0 && netBalance > 0) (netBalance / burnDaily).toInt() else 0
    val overdueCnt = remember(plans) {
        plans.count {
            val d = it.data.optString("target_datetime", "").take(10)
            it.data.optString("status", "") != "Done" && d.length == 10 && d < today.toString()
        }
    }
    val upd7 = remember(pages) { pages.count { it.updatedAt.take(10) >= since7 } }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text("Smart Insight Lokal", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                InsightBox(
                    "Keuangan",
                    if (burnDaily > 0) "Burn rate ${fmtRp(burnDaily)}/hari (~$runway hari runway)" else "Belum ada pengeluaran 30 hari terakhir",
                    "Total keluar 30 hari: ${fmtRp(exp30)}",
                )
                InsightBox(
                    "Planer",
                    if (overdueCnt > 0) "Bottleneck: $overdueCnt tugas overdue" else "Zero overdue! Jadwal terkendali",
                    if (overdueCnt > 0) "Pecah tugas jadi subtask atau gunakan Snooze." else "Pertahankan ritme eksekusi harian.",
                )
                InsightBox(
                    "Catatan",
                    "$upd7 halaman diperbarui 7 hari terakhir",
                    "Total koleksi: ${pages.size} halaman tersinkron.",
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup", color = TrilogyColors.Secondary) }
        },
    )
}

@Composable
private fun InsightBox(tag: String, title: String, sub: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = TrilogyColors.BgRoot,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(tag.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Spacer(Modifier.height(2.dp))
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
            Text(sub, fontSize = 11.sp, color = TrilogyColors.TextMuted)
        }
    }
}

@Composable
fun AutomationsDialog(
    netBalance: Double,
    goals: List<LocalRecord>,
    overdueCount: Int,
    onDismiss: () -> Unit,
    onNavigateModule: (String) -> Unit,
) {
    val rules = remember(netBalance, goals, overdueCount) {
        val out = mutableListOf<Triple<String, String, String>>()
        if (netBalance < 200_000.0) {
            out.add(Triple("IF Saldo < Rp 200.000", "Saldo saat ini ${fmtRp(netBalance)} — cek pos pengeluaran.", "keuangan"))
        }
        goals.filter { it.data.optInt("is_active", 1) != 0 }.forEach { r ->
            val sv = r.data.optDouble("current_saved", 0.0)
            val tg = r.data.optDouble("target_amount", 0.0)
            if (tg > 0 && sv >= tg) {
                val nm = r.data.optString("name", "Goal")
                out.add(Triple("IF Tabungan '$nm' 100%", "Siap diarsipkan ke halaman Catatan.", "catatan"))
            }
        }
        if (overdueCount >= 3) {
            out.add(Triple("IF Overdue ≥ 3 ($overdueCount tugas)", "Sarankan Smart Snooze atau pecah prioritas.", "planer"))
        }
        out
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text("Aturan Otomatis (IF → THEN)", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (rules.isEmpty()) {
                    Text(
                        "Semua kondisi normal! Tidak ada aturan yang terpicu.",
                        color = TrilogyColors.TextMuted,
                        fontSize = 12.sp,
                    )
                } else {
                    rules.forEach { (cond, msg, mod) ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigateModule(mod) },
                            color = TrilogyColors.BgRoot,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(cond, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                                Text(msg, fontSize = 11.sp, color = TrilogyColors.TextPrimary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup", color = TrilogyColors.Secondary) }
        },
    )
}
