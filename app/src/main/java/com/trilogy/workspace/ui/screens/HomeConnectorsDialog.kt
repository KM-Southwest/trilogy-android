package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.ui.theme.TrilogyColors
import java.text.NumberFormat
import java.time.LocalDate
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
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnifiedCalendarDialog(
    plans: List<LocalRecord>,
    debts: List<LocalRecord>,
    goals: List<LocalRecord>,
    pages: List<LocalRecord>,
    onDismiss: () -> Unit,
    onNavigateModule: (String) -> Unit,
) {
    var showPlaner by remember { mutableStateOf(true) }
    var showKeuangan by remember { mutableStateOf(true) }
    var showCatatan by remember { mutableStateOf(true) }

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
        list.sortedBy { it.dateIso }
    }

    val visible = events.filter {
        (it.layer == "planer" && showPlaner) ||
            (it.layer == "keuangan" && showKeuangan) ||
            (it.layer == "catatan" && showCatatan)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text(
                "Kalender Terpadu (3 Layer)",
                color = TrilogyColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = showPlaner,
                        onClick = { showPlaner = !showPlaner },
                        label = { Text("Planer", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = showKeuangan,
                        onClick = { showKeuangan = !showKeuangan },
                        label = { Text("Keuangan", fontSize = 11.sp) },
                    )
                    FilterChip(
                        selected = showCatatan,
                        onClick = { showCatatan = !showCatatan },
                        label = { Text("Catatan", fontSize = 11.sp) },
                    )
                }
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (visible.isEmpty()) {
                        Text(
                            "Tidak ada agenda pada filter yang aktif.",
                            color = TrilogyColors.TextMuted,
                            fontSize = 12.sp,
                        )
                    } else {
                        visible.take(25).forEach { ev ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateModule(ev.module) },
                                color = TrilogyColors.BgRoot,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        "${ev.badge} · ${ev.dateIso}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrilogyColors.Secondary,
                                    )
                                    Text(
                                        ev.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrilogyColors.TextPrimary,
                                    )
                                    Text(ev.detail, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                                }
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
