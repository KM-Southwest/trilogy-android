package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.components.MiniActivitySparkline
import com.trilogy.workspace.ui.components.MiniCashflowGauge
import com.trilogy.workspace.ui.components.MiniSegmentedRing
import com.trilogy.workspace.ui.components.TrioOrbit3D
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyTheme
import org.json.JSONObject
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private fun formatShortIdr(amount: Double): String {
    val safe = if (amount.isFinite()) amount else 0.0
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (safe < 0) "-" else ""}Rp ${nf.format(abs(safe))}"
}

private fun safeStr(obj: org.json.JSONObject, key: String, fallback: String = ""): String {
    if (obj.isNull(key)) return fallback
    val v = obj.optString(key, fallback)
    return if (v.isBlank() || v == "null") fallback else v
}

private fun safeDouble(obj: org.json.JSONObject, key: String, fallback: Double = 0.0): Double {
    if (obj.isNull(key)) return fallback
    val v = obj.optDouble(key, fallback)
    return if (v.isFinite()) v else fallback
}

private fun isTruthy(v: Any?): Boolean = when (v) {
    is Boolean -> v
    is Number -> v.toInt() != 0
    is String -> v == "1" || v.equals("true", ignoreCase = true)
    else -> false
}

private fun greetingForNow(): String = when (LocalTime.now().hour) {
    in 4..10 -> "Selamat pagi"
    in 11..14 -> "Selamat siang"
    in 15..18 -> "Selamat sore"
    else -> "Selamat malam"
}

/**
 * Beranda Gabungan (Unified View) — meniru tata letak PC `Trilogy Workspace`.
 */
@Composable
fun HomeScreen(
    repo: LocalRepository,
    revision: Int,
    signedIn: Boolean,
    statusMsg: String,
    appMode: String,
    onSyncClick: () -> Unit,
    onOpenAccount: () -> Unit,
    onNavigateModule: (String) -> Unit,
) {
    val plans = remember(revision) { repo.list("planer", "plans") }
    val activePlans = remember(plans) {
        plans.filter { it.data.optString("status", "") != "Done" }
            .sortedBy { it.data.optString("target_datetime", "9999") }
    }
    val donePlansCount = remember(plans) { plans.count { it.data.optString("status", "") == "Done" } }

    val txs = remember(revision) {
        repo.list("keuangan", "transactions")
            .sortedByDescending { it.data.optString("occurred_at", it.updatedAt) }
    }
    val netBalance = remember(txs) {
        var income = 0.0
        var expense = 0.0
        txs.forEach { r ->
            val t = safeStr(r.data, "tx_type", safeStr(r.data, "type", "")).lowercase()
            val amt = safeDouble(r.data, "amount_idr", safeDouble(r.data, "amount", 0.0))
            if (t == "income" || t == "pemasukan") income += amt
            else if (t == "expense" || t == "pengeluaran") expense += amt
        }
        income - expense
    }

    val notebooks = remember(revision) { repo.list("catatan", "notebooks") }
    val lockedNbCount = remember(notebooks) {
        notebooks.count { isTruthy(it.data.opt("is_locked")) }
    }
    val pages = remember(revision) {
        repo.list("catatan", "pages").sortedByDescending { it.updatedAt }
    }
    val nbNameByUid = remember(notebooks) {
        notebooks.associate {
            it.syncId to it.data.optString("title", it.data.optString("name", "Notebook"))
        }
    }
    val recentPages = remember(pages) {
        pages.filter { !isTruthy(it.data.opt("notebook_is_locked")) }.take(5)
    }
    val pendingPush = remember(revision) { repo.countDirty() }
    val todayLabel = remember {
        LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale("id", "ID")))
    }
    var showUnifiedCalendar by remember { mutableStateOf(false) }
    var showSmartInsights by remember { mutableStateOf(false) }
    var showAutomations by remember { mutableStateOf(false) }
    val debts = remember(revision) { repo.list("keuangan", "debts") }
    val goals = remember(revision) { repo.list("keuangan", "savings_goals") }
    val todayIso = remember { LocalDate.now().toString() }
    val dueTodayCount = remember(activePlans, todayIso) {
        activePlans.count { it.data.optString("target_datetime", "").take(10) == todayIso }
    }
    val overdueCount = remember(activePlans, todayIso) {
        activePlans.count {
            val d = it.data.optString("target_datetime", "").take(10)
            d.length == 10 && d < todayIso
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Hero Card + Trio Orbit 3D
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "TRILOGY WORKSPACE · ${appMode.uppercase()}",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrilogyColors.Secondary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (signedIn) "${greetingForNow()}, siap produktif!" else "Login untuk mulai sync",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TrilogyColors.TextPrimary
                )
                Text(todayLabel, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                Spacer(Modifier.height(4.dp))
                Text(statusMsg, fontSize = 11.sp, color = TrilogyColors.Secondary.copy(alpha = 0.85f))
                Spacer(Modifier.height(10.dp))
                TrioOrbit3D(onSelectModule = onNavigateModule)
                Spacer(Modifier.height(10.dp))
                val ctx = LocalContext.current
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onSyncClick,
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                    ) { Text(if (pendingPush > 0) "Sync (\u2191$pendingPush)" else "Sync", maxLines = 1, fontSize = 11.sp) }
                    OutlinedButton(
                        onClick = onOpenAccount,
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) {
                        Text("Setelan", color = TrilogyColors.TextPrimary, maxLines = 1, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = {
                        val today = LocalDate.now().toString()
                        val totalPlans = plans.size.coerceAtLeast(1)
                        val donePlans = plans.count { it.data.optString("status") == "Done" }
                        val pctDone = ((donePlans * 100.0) / totalPlans).toInt()
                        val txInc = txs.filter { it.data.optString("type") == "income" }
                            .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
                        val txExp = txs.filter { it.data.optString("type") == "expense" }
                            .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
                        val body = buildString {
                            appendLine("# Review Minggu Ini — $today")
                            appendLine()
                            appendLine("## Planer (Walk the Talk)")
                            appendLine("- Tingkat selesai: $pctDone% ($donePlans selesai / ${plans.size} total)")
                            appendLine("- Rencana aktif: ${activePlans.size}")
                            appendLine()
                            appendLine("## Keuangan (Rise with Purpose)")
                            appendLine("- Total Pemasukan: Rp ${txInc.toLong()}")
                            appendLine("- Total Pengeluaran: Rp ${txExp.toLong()}")
                            appendLine("- Selisih Bersih: Rp ${(txInc - txExp).toLong()}")
                            appendLine()
                            appendLine("## Catatan (Rebound with Pride)")
                            appendLine("- Halaman tersinkron: ${pages.size}")
                            appendLine()
                            appendLine("## Refleksi Minggu Depan")
                            appendLine("- [ ] Pencapaian terbaik minggu ini")
                            appendLine("- [ ] Pengeluaran yang bisa dihemat")
                            appendLine("- [ ] 3 prioritas utama minggu depan")
                        }
                        val sid = "review_${UUID.randomUUID().toString().take(8)}"
                        repo.upsertLocalEdit(
                            "catatan",
                            "pages",
                            sid,
                            JSONObject()
                                .put("title", "Review Minggu Ini — $today")
                                .put("content_text", body)
                                .put("content", body)
                                .put("notebook_is_locked", false)
                                .put("updated_at", Instant.now().toString())
                        )
                        Toast.makeText(ctx, "Review Minggu Ini disimpan ke Catatan!", Toast.LENGTH_SHORT).show()
                        onNavigateModule("catatan")
                    }) {
                        Text("Review", color = TrilogyColors.Secondary, maxLines = 1, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showUnifiedCalendar = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) {
                        Text("Kalender", color = TrilogyColors.TextPrimary, maxLines = 1, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { showSmartInsights = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) {
                        Text("Insight", color = TrilogyColors.TextPrimary, maxLines = 1, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { showAutomations = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    ) {
                        Text("Aturan", color = TrilogyColors.TextPrimary, maxLines = 1, fontSize = 11.sp)
                    }
                }
            }
        }

        val inProgCount = remember(activePlans) {
            activePlans.count { it.data.optString("status", "") in listOf("On Progress", "In Progress", "Berjalan") }
        }
        val todoOnlyCount = (activePlans.size - inProgCount).coerceAtLeast(0)
        val monthPrefix = remember { LocalDate.now().toString().take(7) }
        val monthIncome = remember(txs, monthPrefix) {
            txs.filter {
                val t = safeStr(it.data, "tx_type", safeStr(it.data, "type", "")).lowercase()
                safeStr(it.data, "occurred_at", it.updatedAt).startsWith(monthPrefix) && (t == "income" || t == "pemasukan")
            }.sumOf { safeDouble(it.data, "amount_idr", safeDouble(it.data, "amount", 0.0)) }
        }
        val monthExpense = remember(txs, monthPrefix) {
            txs.filter {
                val t = safeStr(it.data, "tx_type", safeStr(it.data, "type", "")).lowercase()
                safeStr(it.data, "occurred_at", it.updatedAt).startsWith(monthPrefix) && (t == "expense" || t == "pengeluaran")
            }.sumOf { safeDouble(it.data, "amount_idr", safeDouble(it.data, "amount", 0.0)) }
        }
        val activeGoalsCount = remember(goals) { goals.count { it.data.optInt("is_active", 1) != 0 } }
        val activity7d = remember(pages) {
            val today = LocalDate.now()
            (6 downTo 0).map { i ->
                val d = today.minusDays(i.toLong()).toString()
                pages.count { it.updatedAt.take(10) == d }
            }
        }

        // 3 Accent-Bar Module Stat Cards with distinct PC-parity visuals
        HomeStatCard(
            title = "Planer — Walk the Talk",
            value = "${activePlans.size} aktif",
            sub = "$donePlansCount selesai · ${plans.size} total rencana",
            accent = TrilogyColors.PlanerRed,
            onClick = { onNavigateModule("planer") },
            trailing = {
                MiniSegmentedRing(
                    doneCount = donePlansCount,
                    inProgressCount = inProgCount,
                    todoCount = todoOnlyCount,
                )
            },
        )
        HomeStatCard(
            title = "Keuangan — Rise with Purpose",
            value = formatShortIdr(netBalance),
            sub = "${txs.size} transaksi · \u2191$pendingPush pending sync",
            accent = TrilogyColors.KeuanganOrange,
            onClick = { onNavigateModule("keuangan") },
            trailing = {
                MiniCashflowGauge(
                    income = monthIncome,
                    expense = monthExpense,
                    goalsCount = activeGoalsCount,
                )
            },
        )
        HomeStatCard(
            title = "Catatan — Rebound with Pride",
            value = "${pages.size} halaman",
            sub = "${notebooks.size} notebook" + if (lockedNbCount > 0) " ($lockedNbCount terkunci)" else "",
            accent = TrilogyColors.CatatanYellow,
            onClick = { onNavigateModule("catatan") },
            trailing = {
                MiniActivitySparkline(counts = activity7d)
            },
        )

        if (appMode != "Ringan") {
            // Rencana Aktif (mirroring PC bottom-left panel)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Rencana Aktif", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TrilogyColors.TextPrimary)
                            Text("Dari Walk the Talk", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                        }
                        Text(
                            "Kelola \u2192",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrilogyColors.PlanerRed,
                            modifier = Modifier.clickable { onNavigateModule("planer") }
                        )
                    }
                    if (activePlans.isEmpty()) {
                        Text("Tidak ada rencana aktif.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        activePlans.take(5).forEach { rec ->
                            val d = rec.data
                            val target = safeStr(d, "target_datetime", "").replace("T", " ").take(16)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable { onNavigateModule("planer") }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        safeStr(d, "name", "(Tanpa judul)"),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrilogyColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (target.isNotEmpty()) "Target: $target" else safeStr(d, "plan_type", "Tanpa Tenggat"),
                                        fontSize = 10.sp,
                                        color = TrilogyColors.TextMuted
                                    )
                                }
                                Text(
                                    "${d.optInt("progress", 0)}%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TrilogyColors.Secondary
                                )
                            }
                        }
                    }
                }
            }

            // Transaksi Terbaru (mirroring PC bottom-middle panel)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Transaksi Terbaru", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TrilogyColors.TextPrimary)
                            Text("Dari Rise with Purpose", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                        }
                        Text(
                            "Kelola \u2192",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrilogyColors.KeuanganOrange,
                            modifier = Modifier.clickable { onNavigateModule("keuangan") }
                        )
                    }
                    if (txs.isEmpty()) {
                        Text("Belum ada transaksi.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        txs.take(5).forEach { rec ->
                            val d = rec.data
                            val txType = safeStr(d, "tx_type", safeStr(d, "type", "")).lowercase()
                            val isIncome = txType == "income" || txType == "pemasukan"
                            val amt = safeDouble(d, "amount_idr", safeDouble(d, "amount", 0.0))
                            val label = safeStr(d, "notes", safeStr(d, "party", safeStr(d, "category_name", "Transaksi")))
                                .ifBlank { safeStr(d, "category_name", "Transaksi") }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable { onNavigateModule("keuangan") }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${safeStr(d, "account_name", "Belum Ditentukan")} · ${safeStr(d, "occurred_at", "").take(10)}",
                                        fontSize = 10.sp,
                                        color = TrilogyColors.TextMuted
                                    )
                                }
                                Text(
                                    "${if (isIncome) "+" else "-"}${formatShortIdr(amt)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isIncome) TrilogyColors.Ok else TrilogyColors.Danger
                                )
                            }
                        }
                    }
                }
            }

            // Halaman Catatan Terbaru (mirroring PC bottom-right panel)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Halaman Catatan Terbaru", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = TrilogyColors.TextPrimary)
                            Text(
                                "Dari Rebound with Pride" + if (lockedNbCount > 0) " ($lockedNbCount terkunci disembunyikan)" else "",
                                fontSize = 10.sp,
                                color = TrilogyColors.TextMuted
                            )
                        }
                        Text(
                            "Buka \u2192",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TrilogyColors.CatatanYellow,
                            modifier = Modifier.clickable { onNavigateModule("catatan") }
                        )
                    }
                    if (recentPages.isEmpty()) {
                        Text("Belum ada halaman catatan terbuka.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        recentPages.forEach { rec ->
                            val d = rec.data
                            val nbName = nbNameByUid[d.optString("notebook_uid", "")] ?: "Notebook"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable { onNavigateModule("catatan") }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        safeStr(d, "title", "Halaman"),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TrilogyColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Diubah: ${rec.updatedAt.replace("T", " ").take(16)}",
                                        fontSize = 10.sp,
                                        color = TrilogyColors.TextMuted
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(TrilogyColors.Accent.copy(alpha = 0.45f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(nbName, fontSize = 10.sp, color = TrilogyColors.TextPrimary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    
        // Daily Briefing Card (A2 Parity)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
            shape = RoundedCornerShape(14.dp),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "⚡ Daily Briefing Hari Ini",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrilogyColors.Secondary,
                )
                val todayEdits = pages.count { it.updatedAt.take(10) == todayIso }
                val briefText = buildString {
                    append("$dueTodayCount tugas hari ini")
                    if (overdueCount > 0) append(" ($overdueCount overdue)")
                    val activeDebts = debts.filter { it.data.optString("status", "Aktif") == "Aktif" }
                    if (activeDebts.isNotEmpty()) append(" • ${activeDebts.size} utang aktif")
                    append(if (todayEdits > 0) " • $todayEdits catatan diubah hari ini" else " • jurnal hari ini belum diisi")
                }
                Text(briefText, fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigateModule("keuangan") }) {
                        Text("+ Catat Biaya", color = TrilogyColors.TextPrimary, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { onNavigateModule("catatan") }) {
                        Text("Jurnal Hari Ini", color = TrilogyColors.TextPrimary, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    if (showUnifiedCalendar) {
        UnifiedCalendarDialog(
            plans = plans,
            debts = debts,
            goals = goals,
            pages = recentPages,
            txs = txs,
            repo = repo,
            onDismiss = { showUnifiedCalendar = false },
            onNavigateModule = { mod ->
                showUnifiedCalendar = false
                onNavigateModule(mod)
            },
        )
    }
    if (showSmartInsights) {
        SmartInsightsDialog(
            netBalance = netBalance,
            txs = txs,
            plans = plans,
            pages = pages,
            onDismiss = { showSmartInsights = false },
        )
    }
    if (showAutomations) {
        AutomationsDialog(
            netBalance = netBalance,
            goals = goals,
            overdueCount = overdueCount,
            onDismiss = { showAutomations = false },
            onNavigateModule = { mod ->
                showAutomations = false
                onNavigateModule(mod)
            },
        )
    }

}

@Composable
private fun HomeStatCard(
    title: String,
    value: String,
    sub: String,
    accent: Color,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accent)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    Spacer(Modifier.height(3.dp))
                    Text(value, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.TextPrimary)
                    Text(sub, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                }
                if (trailing != null) {
                    Spacer(Modifier.width(8.dp))
                    trailing()
                }
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0C0A0D)
@Composable
private fun HomeStatCardPreview() {
    TrilogyTheme {
        HomeStatCard(
            title = "Rencana Aktif",
            value = "11",
            sub = "3 jatuh tempo hari ini",
            accent = TrilogyColors.PlanerRed,
            onClick = {}
        )
    }
}
