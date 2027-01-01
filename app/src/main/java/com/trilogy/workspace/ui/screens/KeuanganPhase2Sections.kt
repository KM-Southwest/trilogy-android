package com.trilogy.workspace.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.regex.Pattern
import kotlin.math.abs

private fun fmtRpP2(amount: Double, privacy: Boolean = false): String {
    if (privacy) return "Rp ••••••"
    val safe = if (amount.isFinite()) amount else 0.0
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (safe < 0) "-" else ""}Rp ${nf.format(abs(safe))}"
}

/** Auto-kategorisasi berbasis histori transaksi lokal. */
fun suggestCategoryForItem(repo: LocalRepository, query: String): String {
    val q = query.trim().lowercase()
    if (q.length < 2) return ""
    val counts = mutableMapOf<String, Int>()
    repo.list("keuangan", "transactions").forEach { rec ->
        val d = rec.data
        val hay = "${d.optString("item_name")} ${d.optString("counterparty")} ${d.optString("notes")}".lowercase()
        val cat = d.optString("category_name", "").trim()
        if (cat.isNotEmpty() && q in hay) {
            counts[cat] = (counts[cat] ?: 0) + 1
        }
    }
    return counts.maxByOrNull { it.value }?.key.orEmpty()
}

/**
 * Tab Smart & Wrap Phase 2:
 * - Emergency Fund Meter & Simulasi What-If (1-5 tahun)
 * - Deteksi Langganan (Subscription Tracker)
 * - Split Bill & Patungan Otomatis
 * - Smart Paste Struk (hasil OCR/Google Lens) + Auto-Kategori
 * - Repair Orphan Account/Category
 * - Financial Wrap Bulanan (Share)
 */
@Composable
fun KeuanganSmartWrapTab(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean,
    onDataChanged: (String) -> Unit
) {
    var sectionIdx by remember { mutableIntStateOf(0) }
    val sectionLabels = listOf("Ringkasan", "Rencana", "Otomasi", "Alat & Data")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // B1: Sub-menu ringkas agar tab Smart & Wrap tidak terlalu panjang saat di-scroll
        SegmentedSubTabBar(
            options = sectionLabels,
            selectedIndex = sectionIdx,
            onSelect = { sectionIdx = it }
        )

        when (sectionIdx) {
            0 -> {
                FinancialWrapCard(repo, revision, privacyMode)
                AnnualRecapCard(repo, revision, privacyMode)
                NaturalSpendInsightsCard(repo, revision)
                RecentSwipeableTransactionsCard(repo, revision, privacyMode, onDataChanged)
            }
            1 -> {
                KeuanganBehavioralFireSection(repo, revision, privacyMode, onDataChanged)
                KeuanganYnabRulesSection(repo, revision, privacyMode, onDataChanged)
                EmergencyFundAndWhatIfCard(repo, revision, privacyMode)
                BudgetTemplatesCard(repo, onDataChanged)
                SinkingFundsZakatThrCard(repo, revision, privacyMode, onDataChanged)
            }
            2 -> {
                NaturalLanguageQuickAddCard(repo, onDataChanged)
                SmartReceiptPasteCard(repo, onDataChanged)
                SubscriptionTrackerCard(repo, revision, privacyMode)
                RecurringRulesManagerCard(repo, revision, privacyMode, onDataChanged)
                NoSpendDayChallengeCard(repo, revision)
            }
            else -> {
                KeuanganQuantLabSection(repo, revision, privacyMode)
                KeuanganPowerToolsSection(repo, revision, privacyMode, onDataChanged)
                KeuanganWave6Section(repo, revision, privacyMode, onDataChanged)
                SplitBillCard(repo, onDataChanged)
                OrphanRepairCard(repo, revision, onDataChanged)
            }
        }
    }
}

@Composable
private fun FinancialWrapCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val context = LocalContext.current
    val ym = remember { LocalDate.now().toString().take(7) }
    val txs = remember(revision, ym) {
        repo.list("keuangan", "transactions").filter {
            it.data.optString("occurred_at", it.updatedAt).startsWith(ym)
        }
    }
    val inc = txs.filter { txTypeOf(it.data) == "income" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    val exp = txs.filter { txTypeOf(it.data) == "expense" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    val net = inc - exp
    val topCat = remember(txs) {
        val m = mutableMapOf<String, Double>()
        txs.filter { txTypeOf(it.data) == "expense" }.forEach {
            val c = it.data.optString("category_name", "Lainnya").ifBlank { "Lainnya" }
            m[c] = (m[c] ?: 0.0) + it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0))
        }
        m.maxByOrNull { it.value }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.Secondary.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Financial Wrap · $ym", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                OutlinedButton(onClick = {
                    val text = buildString {
                        appendLine("RISE WITH PURPOSE — Financial Wrap $ym")
                        appendLine("Pemasukan: ${fmtRpP2(inc, false)}")
                        appendLine("Pengeluaran: ${fmtRpP2(exp, false)}")
                        appendLine("Arus Kas Bersih: ${if (net >= 0) "+" else ""}${fmtRpP2(net, false)}")
                        if (topCat != null) appendLine("Kategori Terbesar: ${topCat.key} (${fmtRpP2(topCat.value, false)})")
                    }
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(share, "Bagikan Financial Wrap"))
                }) {
                    Text("Bagikan", fontSize = 11.sp)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Masuk", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(fmtRpP2(inc, privacy), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Ok, style = TextStyle(fontFeatureSettings = "tnum"))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Keluar", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(fmtRpP2(exp, privacy), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Danger, style = TextStyle(fontFeatureSettings = "tnum"))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Bersih", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(fmtRpP2(net, privacy), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (net >= 0) TrilogyColors.Ok else TrilogyColors.Danger, style = TextStyle(fontFeatureSettings = "tnum"))
                }
            }
            if (topCat != null) {
                Text("Kategori terbesar: ${topCat.key} (${fmtRpP2(topCat.value, privacy)})", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            }
        }
    }
}

@Composable
private fun EmergencyFundAndWhatIfCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    var mult by remember { mutableIntStateOf(6) }
    var monthlySaveJt by remember { mutableFloatStateOf(2f) } // in jutaan
    val today = remember { LocalDate.now() }
    val accounts = remember(revision) { repo.list("keuangan", "accounts") }
    val txs = remember(revision) { repo.list("keuangan", "transactions") }

    val liquid = remember(accounts, txs) {
        var b = accounts.sumOf { it.data.optDouble("initial_balance", 0.0) }
        txs.forEach { r ->
            val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            when (txTypeOf(r.data)) {
                "income" -> b += amt
                "expense" -> b -= amt
            }
        }
        b.coerceAtLeast(0.0)
    }
    val curYm = today.toString().take(7)
    val curMonthExp = txs.filter {
        txTypeOf(it.data) == "expense" && it.data.optString("occurred_at").startsWith(curYm)
    }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    val estMonthlyExp = (curMonthExp / today.dayOfMonth.coerceAtLeast(1)) * today.lengthOfMonth()
    val targetEf = (estMonthlyExp * mult).coerceAtLeast(1.0)
    val progress = (liquid / targetEf).toFloat().coerceIn(0f, 1f)

    // 5-year projection with 6%/year return
    val proj5y = remember(liquid, monthlySaveJt) {
        var v = liquid
        val mSave = monthlySaveJt.toDouble() * 1_000_000.0
        val mr = 0.06 / 12.0
        repeat(60) { v = v * (1.0 + mr) + mSave }
        v
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Dana Darurat & Proyeksi What-If", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(3, 6, 12).forEach { m ->
                    FilterChip(selected = mult == m, onClick = { mult = m }, label = { Text("${m}x Bln", fontSize = 10.sp) })
                }
            }
            Text(
                "Progres: ${(progress * 100).toInt()}% (${fmtRpP2(liquid, privacy)} / ${fmtRpP2(targetEf, privacy)})",
                fontSize = 11.sp,
                color = TrilogyColors.TextPrimary,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = TrilogyColors.Ok, trackColor = TrilogyColors.BgCard)
            Text("Simulasi tabungan rutin: ${monthlySaveJt.toInt()} jt/bulan (return 6%/thn)", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            Slider(value = monthlySaveJt, onValueChange = { monthlySaveJt = it }, valueRange = 0f..20f)
            Text(
                "Proyeksi 5 tahun: ${fmtRpP2(proj5y, privacy)}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TrilogyColors.Secondary,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun SubscriptionTrackerCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val subs = remember(revision) {
        val existing = repo.list("keuangan", "recurring_rules").map { it.data.optString("title", it.data.optString("name", "")).lowercase() }.toSet()
        val grouped = mutableMapOf<String, MutableList<Pair<String, Double>>>()
        repo.list("keuangan", "transactions").filter { txTypeOf(it.data) == "expense" }.forEach { r ->
            val name = r.data.optString("item_name").ifBlank { r.data.optString("counterparty") }.trim()
            if (name.length >= 3) {
                val ym = r.data.optString("occurred_at").take(7)
                val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                grouped.getOrPut(name.lowercase()) { mutableListOf() }.add(ym to amt)
            }
        }
        grouped.entries.mapNotNull { (k, list) ->
            if (k in existing) return@mapNotNull null
            val distinctMonths = list.map { it.first }.distinct().size
            if (distinctMonths < 2) return@mapNotNull null
            val avg = list.map { it.second }.average()
            Triple(k.replaceFirstChar { it.uppercase() }, distinctMonths, avg)
        }.sortedByDescending { it.third }.take(5)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Deteksi Langganan", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            if (subs.isEmpty()) {
                Text("Belum ada kandidat langganan baru terdeteksi.", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            } else {
                subs.forEach { (title, months, avg) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$title (${months} bln)", fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                        Text(fmtRpP2(avg, privacy), fontSize = 11.sp, color = TrilogyColors.Warn, style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitBillCard(repo: LocalRepository, onDataChanged: (String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var totalStr by remember { mutableStateOf("") }
    var friendsStr by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Split Bill & Patungan", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul (mis. Makan Bersama)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = totalStr, onValueChange = { totalStr = it }, label = { Text("Total Bill (Rp)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = friendsStr, onValueChange = { friendsStr = it }, label = { Text("Teman (pisahkan koma)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            val ctxSb = LocalContext.current
            Button(
                onClick = {
                    val total = totalStr.replace(".", "").toDoubleOrNull() ?: 0.0
                    val friends = friendsStr.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (total <= 0.0 || friends.isEmpty()) {
                        Toast.makeText(ctxSb, "Isi total bill > 0 dan minimal 1 nama teman.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val head = 1 + friends.size
                    val each = total / head
                    val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    val nm = title.trim().ifBlank { "Split Bill" }
                    repo.upsertLocalEdit(
                        "keuangan", "transactions", "tx-sb-${UUID.randomUUID().toString().take(8)}",
                        JSONObject()
                            .put("tx_type", "expense").put("amount", each).put("amount_idr", each).put("currency", "Rp")
                            .put("category_name", "Split Bill").put("item_name", "$nm (1/$head)")
                            .put("account_name", "Belum Ditentukan").put("occurred_at", now).put("created_at", now)
                    )
                    friends.forEach { fn ->
                        repo.upsertLocalEdit(
                            "keuangan", "receivables", "rc-sb-${UUID.randomUUID().toString().take(8)}",
                            JSONObject()
                                .put("borrower_name", fn)
                                .put("currency", "Rp")
                                .put("principal_amount", each)
                                .put("interest_type", "none")
                                .put("expected_total_amount", each)
                                .put("initial_received_amount", 0.0)
                                .put("total_receivable", each)
                                .put("remaining_amount", each)
                                .put("start_date", now.take(10))
                                .put("status", "Aktif")
                                .put("notes", "Split bill: $nm")
                                .put("created_at", now)
                        )
                    }
                    title = ""; totalStr = ""; friendsStr = ""
                    onDataChanged("Split bill dibagi $head orang (+${friends.size} piutang).")
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Simpan Split Bill", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SmartReceiptPasteCard(repo: LocalRepository, onDataChanged: (String) -> Unit) {
    var raw by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Scan / Paste Teks Struk", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            OutlinedTextField(
                value = raw,
                onValueChange = { raw = it },
                label = { Text("Tempel teks struk / hasil Google Lens", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 4
            )
            Button(
                onClick = {
                    val m = Pattern.compile("(?:total|rp\\.?|idr)\\s*[:=]?\\s*([0-9][0-9.,]*)", Pattern.CASE_INSENSITIVE).matcher(raw)
                    var best = 0.0
                    while (m.find()) {
                        val v = parseMoneyAmount(m.group(1).orEmpty())
                        if (v > best) best = v
                    }
                    if (best <= 0.0) {
                        feedback = "Nominal total belum terdeteksi di teks struk."
                        return@Button
                    }
                    val firstLine = raw.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(50) ?: "Belanja Struk"
                    val autoCat = suggestCategoryForItem(repo, firstLine).ifBlank { "Belanja" }
                    val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    repo.upsertLocalEdit(
                        "keuangan", "transactions", "tx-ocr-${UUID.randomUUID().toString().take(8)}",
                        JSONObject()
                            .put("tx_type", "expense").put("amount", best).put("amount_idr", best).put("currency", "Rp")
                            .put("item_name", firstLine).put("category_name", autoCat).put("notes", raw.take(200))
                            .put("account_name", "Belum Ditentukan").put("occurred_at", now).put("created_at", now)
                    )
                    feedback = "Tercatat: $firstLine · ${fmtRpP2(best, false)} [$autoCat]"
                    raw = ""
                    onDataChanged(feedback)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Ekstrak & Catat Struk", fontSize = 12.sp)
            }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 11.sp, color = TrilogyColors.Ok)
        }
    }
}

@Composable
private fun OrphanRepairCard(repo: LocalRepository, revision: Int, onDataChanged: (String) -> Unit) {
    val validAccounts = remember(revision) {
        repo.list("keuangan", "accounts").map { it.data.optString("name").trim().lowercase() }.toSet()
    }
    val orphans = remember(revision, validAccounts) {
        repo.list("keuangan", "transactions").filter { r ->
            val acc = r.data.optString("account_name").trim().lowercase()
            acc.isEmpty() || (validAccounts.isNotEmpty() && acc !in validAccounts && acc != "belum ditentukan")
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Diagnostik Sync & Repair Orphan", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Text(
                if (orphans.isEmpty()) "Semua referensi akun transaksi valid."
                else "Ditemukan ${orphans.size} transaksi dengan akun tidak dikenali / kosong.",
                fontSize = 11.sp,
                color = if (orphans.isEmpty()) TrilogyColors.Ok else TrilogyColors.Warn
            )
            if (orphans.isNotEmpty()) {
                OutlinedButton(onClick = {
                    orphans.forEach { rec ->
                        val upd = JSONObject(rec.data.toString()).put("account_name", "Belum Ditentukan")
                        repo.upsertLocalEdit("keuangan", "transactions", rec.syncId, upd)
                    }
                    onDataChanged("${orphans.size} transaksi orphan diperbaiki ke 'Belum Ditentukan'.")
                }) {
                    Text("Perbaiki Otomatis (${orphans.size})", fontSize = 11.sp)
                }
            }
        }
    }
}
