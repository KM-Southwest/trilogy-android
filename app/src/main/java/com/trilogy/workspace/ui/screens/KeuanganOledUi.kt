package com.trilogy.workspace.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/** Layered OLED elevation tokens (lebih terang bertahap dari #0C0A0D). */
object KeuanganOledTokens {
    val Root = Color(0xFF0C0A0D)
    val CardSurface = Color(0xFF151117)
    val InnerSurface = Color(0xFF1C1620)
    val SheetSurface = Color(0xFF241D28)
    val Border = Color.White.copy(alpha = 0.09f)
    // Desaturated semantic colors for OLED eye comfort
    val GainSoft = Color(0xFF56C596)
    val LossSoft = Color(0xFFE06C7A)
    val WarnSoft = Color(0xFFE5BE67)
}

private fun fmtRpOled(amount: Double, privacy: Boolean, signed: Boolean = false): String {
    if (privacy) return "Rp ••••••"
    val safe = if (amount.isFinite()) amount else 0.0
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    val prefix = when {
        safe < 0 -> "−"
        signed && safe > 0 -> "+"
        else -> ""
    }
    return "${prefix}Rp ${nf.format(abs(safe))}"
}

/**
 * Parser nominal uang yang aman untuk format Indonesia (`50.000,00` / `50.000`)
 * maupun internasional (`50,000.00` / `50000.5`), agar desimal sen tidak membengkak 100x.
 */
fun parseMoneyAmount(raw: String): Double {
    var s = raw.trim()
        .replace(Regex("(?i)(rp\\.?|idr|usd|eur|sgd|jpy|myr)"), "")
        .replace(" ", "")
    if (s.isEmpty()) return 0.0
    val hasDot = '.' in s
    val hasComma = ',' in s
    s = when {
        hasDot && hasComma -> {
            if (s.lastIndexOf(',') > s.lastIndexOf('.')) {
                // Format Indonesia: 1.250.000,50
                s.replace(".", "").replace(",", ".")
            } else {
                // Format US/internasional: 1,250,000.50
                s.replace(",", "")
            }
        }
        hasComma -> {
            val parts = s.split(",")
            if (parts.size == 2 && parts[1].length in 1..2) {
                s.replace(",", ".")
            } else {
                s.replace(",", "")
            }
        }
        hasDot -> {
            val parts = s.split(".")
            if (parts.size == 2 && parts[1].length in 1..2) {
                s
            } else {
                s.replace(".", "")
            }
        }
        else -> s
    }
    return s.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
}

/** Shared schema-safe helpers for PC <-> Android sync compatibility. */
fun txTypeOf(d: JSONObject): String =
    d.optString("tx_type", d.optString("type", "")).trim().lowercase()

fun debtRemainingOf(d: JSONObject): Double {
    if (d.has("remaining_amount")) {
        val v = d.optDouble("remaining_amount", 0.0)
        if (v.isFinite() && v > 0.0) return v
    }
    val inst = d.optDouble("installment_amount", 0.0)
    val periods = d.optInt("total_periods", 1).coerceAtLeast(1)
    val paid = d.optDouble("initial_paid_amount", 0.0)
    if (inst > 0.0) return (inst * periods - paid).coerceAtLeast(0.0)
    return d.optDouble("principal_amount", d.optDouble("principal_received", 0.0)).coerceAtLeast(0.0)
}

fun recvRemainingOf(d: JSONObject): Double {
    if (d.has("remaining_amount")) {
        val v = d.optDouble("remaining_amount", 0.0)
        if (v.isFinite() && v > 0.0) return v
    }
    val exp = d.optDouble("expected_total_amount", d.optDouble("principal_amount", 0.0))
    val rec = d.optDouble("initial_received_amount", 0.0)
    return (exp - rec).coerceAtLeast(0.0)
}

/** Nominal transaksi dalam IDR dengan fallback fx_rate. */
fun txAmountIdr(d: JSONObject): Double {
    val idr = d.optDouble("amount_idr", Double.NaN)
    if (idr.isFinite() && idr != 0.0) return idr
    val amt = d.optDouble("amount", 0.0).takeIf { it.isFinite() } ?: 0.0
    val fx = d.optDouble("fx_rate", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0
    return amt * fx
}

/** Saldo likuid konsisten (menghitung fee admin transfer & txTypeOf). */
fun computeLiquidBalance(repo: LocalRepository): Double {
    var bal = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) }
    repo.list("keuangan", "transactions").forEach { rec ->
        val d = rec.data
        val amt = txAmountIdr(d)
        when (txTypeOf(d)) {
            "income" -> bal += amt
            "expense" -> bal -= amt
            "transfer" -> {
                val fee = d.optDouble("admin_fee", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                bal -= fee
            }
        }
    }
    return bal
}

/** Menerapkan aturan merchant_rules otomatis saat catat/impor transaksi baru. */
fun applyMerchantRules(
    repo: LocalRepository,
    itemName: String,
    categoryName: String,
    txType: String = "expense"
): Pair<String, String> {
    val hay = itemName.trim().lowercase()
    if (hay.isEmpty()) return itemName to categoryName
    val rules = repo.list("keuangan", "merchant_rules")
    for (rec in rules) {
        val d = rec.data
        val key = d.optString("match_text", "").trim().lowercase()
        val rType = d.optString("tx_type", "expense").lowercase()
        if (key.isNotEmpty() && key in hay && (rType.isEmpty() || rType == txType.lowercase())) {
            val clean = d.optString("clean_merchant", "").trim().ifBlank { itemName }
            val cat = d.optString("category_name", "").trim().ifBlank { categoryName }
            return clean to cat
        }
    }
    return itemName to categoryName
}

/** Indikator sinkronisasi & offline-safe badge di header. */
@Composable
fun SyncStatusBadge(dirtyCount: Int) {
    val isClean = dirtyCount <= 0
    val col = if (isClean) KeuanganOledTokens.GainSoft else KeuanganOledTokens.WarnSoft
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = col.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, col.copy(alpha = 0.35f))
    ) {
        Text(
            text = if (isClean) "✓ Sync: OK" else "▲ $dirtyCount pending",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = col,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

/** Verdict Card "Am I Okay?" di bagian paling atas tab Keuangan (mendukung Sparkline 14 hari & Density Toggle). */
@Composable
fun FinanceVerdictCard(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean,
    compactDensity: Boolean = false,
    onQuickAddClick: () -> Unit
) {
    val sparkPoints = remember(revision) {
        val today = LocalDate.now()
        var running = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) }
        val deltaByDay = mutableMapOf<String, Double>()
        repo.list("keuangan", "transactions").forEach { rec ->
            val d = rec.data
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            val ymd = d.optString("occurred_at", rec.updatedAt).take(10)
            val delta = when (txTypeOf(d)) {
                "income" -> amt
                "expense" -> -amt
                else -> 0.0
            }
            deltaByDay[ymd] = (deltaByDay[ymd] ?: 0.0) + delta
        }
        val startDay = today.minusDays(13).toString()
        deltaByDay.filterKeys { it < startDay }.values.forEach { running += it }
        (0..13).map { offset ->
            val ds = today.minusDays((13 - offset).toLong()).toString()
            running += (deltaByDay[ds] ?: 0.0)
            running
        }
    }
    val summary = remember(revision) {
        val accounts = repo.list("keuangan", "accounts")
        val txs = repo.list("keuangan", "transactions")
        val debts = repo.list("keuangan", "debts")
        val recvs = repo.list("keuangan", "receivables")
        val invs = repo.list("keuangan", "investments")
        val budgets = repo.list("keuangan", "category_budgets")
        val snaps = repo.list("keuangan", "daily_limit_snapshots")

        val today = LocalDate.now()
        val todayStr = today.toString()
        val monthPrefix = todayStr.take(7)

        var liquid = accounts.sumOf { it.data.optDouble("initial_balance", 0.0) }
        var monthExp = 0.0
        var todayExp = 0.0
        txs.forEach { rec ->
            val d = rec.data
            val t = txTypeOf(d)
            val amt = txAmountIdr(d)
            val dt = d.optString("occurred_at", rec.updatedAt)
            when (t) {
                "income" -> liquid += amt
                "expense" -> {
                    liquid -= amt
                    if (dt.startsWith(monthPrefix)) monthExp += amt
                    if (dt.startsWith(todayStr)) todayExp += amt
                }
                "transfer" -> {
                    val fee = d.optDouble("admin_fee", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                    liquid -= fee
                }
            }
        }
        val invVal = invs.sumOf { it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0) }
        val recvVal = recvs.filter { it.data.optString("status", "Aktif") != "Lunas" }
            .sumOf { recvRemainingOf(it.data) }
        val debtVal = debts.filter { it.data.optString("status", "Aktif") != "Lunas" }
            .sumOf { debtRemainingOf(it.data) }
        val netWorth = (liquid + invVal + recvVal) - debtVal

        val snapLim = snaps.firstOrNull { it.data.optString("date_ymd") == todayStr }
            ?.data?.optDouble("daily_limit_idr", 0.0) ?: 0.0
        val totalBud = budgets.sumOf { it.data.optDouble("monthly_limit", 0.0) }
        val dailyLeft = when {
            snapLim > 0.0 -> snapLim - todayExp
            totalBud > 0.0 -> (totalBud - monthExp) / (today.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
            else -> -todayExp
        }
        Triple(liquid, dailyLeft, netWorth)
    }

    val (liquid, dailyLeft, netWorth) = summary
    val liqCol = if (liquid >= 0) KeuanganOledTokens.GainSoft else KeuanganOledTokens.LossSoft
    val dayCol = if (dailyLeft >= 0) KeuanganOledTokens.GainSoft else KeuanganOledTokens.LossSoft
    val nwCol = if (netWorth >= 0) TrilogyColors.Secondary else KeuanganOledTokens.LossSoft

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(if (compactDensity) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compactDensity) 6.dp else 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("SALDO LIKUID", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextMuted)
                    Text(
                        "${if (liquid >= 0) "▲ " else "▼ "}${fmtRpOled(liquid, privacyMode)}",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = liqCol,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Button(
                    onClick = onQuickAddClick,
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("+ Catat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // B1: Sparkline Tren Saldo 14 Hari
            if (!privacyMode && sparkPoints.size >= 2) {
                BalanceSparkline(
                    points = sparkPoints,
                    lineColor = liqCol,
                    modifier = Modifier.fillMaxWidth().height(if (compactDensity) 26.dp else 34.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(KeuanganOledTokens.InnerSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Sisa Batas Hari Ini", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(
                        "${if (dailyLeft >= 0) "✓ " else "▼ "}${fmtRpOled(dailyLeft, privacyMode, signed = true)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = dayCol,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Net Worth", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(
                        "${if (netWorth >= 0) "▲ " else "▼ "}${fmtRpOled(netWorth, privacyMode)}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = nwCol,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

/** Segmented sub-tab rapi dengan touch target minimal 44dp. */
@Composable
fun SegmentedSubTabBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(KeuanganOledTokens.InnerSurface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) TrilogyColors.Accent else Color.Transparent)
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) TrilogyColors.TextPrimary else TrilogyColors.TextMuted
                )
            }
        }
    }
}

/** ModalBottomSheet catat transaksi cepat 1-tangan dari tab mana pun. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddTransactionSheet(
    repo: LocalRepository,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var txType by remember { mutableStateOf("expense") }
    var nlpLine by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var itemName by remember { mutableStateOf("") }
    var categoryName by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = KeuanganOledTokens.SheetSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Catat Transaksi Cepat", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.Secondary)
            // B2: NLP Quick-Fill langsung di dalam Bottom Sheet
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = nlpLine,
                    onValueChange = { nlpLine = it },
                    label = { Text("Ketik cepat: kopi 25rb bca", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = {
                        val raw = nlpLine.trim().lowercase()
                        if (raw.isEmpty()) return@OutlinedButton
                        txType = if (listOf("gaji", "bonus", "terima", "masuk", "refund", "cashback").any { it in raw }) "income" else "expense"
                        val m = java.util.regex.Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(jt|juta|rb|ribu|k|m)?\\b", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(raw)
                        var cleanItem = nlpLine.trim()
                        if (m.find()) {
                            val num = m.group(1)?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
                            val mult = when (m.group(2).orEmpty().lowercase()) {
                                "jt", "juta", "m" -> 1_000_000.0
                                "rb", "ribu", "k" -> 1_000.0
                                else -> 1.0
                            }
                            amountStr = (num * mult).toLong().toString()
                            cleanItem = cleanItem.replace(m.group(0).orEmpty(), "", ignoreCase = true)
                        }
                        itemName = cleanItem.replace(Regex("\\s+"), " ").trim().ifBlank { nlpLine.trim() }
                        val sug = suggestCategoryForItem(repo, itemName)
                        if (sug.isNotEmpty()) categoryName = sug
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Isi", fontSize = 11.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = txType == "expense",
                    onClick = { txType = "expense" },
                    label = { Text("− Pengeluaran") },
                    modifier = Modifier.heightIn(min = 44.dp)
                )
                FilterChip(
                    selected = txType == "income",
                    onClick = { txType = "income" },
                    label = { Text("+ Pemasukan") },
                    modifier = Modifier.heightIn(min = 44.dp)
                )
            }
            OutlinedTextField(
                value = amountStr,
                onValueChange = { amountStr = it },
                label = { Text("Nominal (Rp)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = itemName,
                onValueChange = {
                    itemName = it
                    if (categoryName.isBlank() && it.length >= 3) {
                        val sug = suggestCategoryForItem(repo, it)
                        if (sug.isNotEmpty()) categoryName = sug
                    }
                },
                label = { Text("Item / Keterangan") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = categoryName,
                onValueChange = { categoryName = it },
                label = { Text("Kategori (otomatis dari histori)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Batal") }
                Button(
                    onClick = {
                        val amt = parseMoneyAmount(amountStr)
                        if (amt <= 0.0) return@Button
                        val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        val rawNm = itemName.trim().ifBlank { if (txType == "income") "Pemasukan" else "Pengeluaran" }
                        val rawCat = categoryName.trim().ifBlank { if (txType == "income") "Pemasukan" else "Lainnya" }
                        val (nm, cat) = applyMerchantRules(repo, rawNm, rawCat, txType)
                        repo.upsertLocalEdit(
                            "keuangan", "transactions", "tx-qa-${UUID.randomUUID().toString().take(8)}",
                            JSONObject()
                                .put("tx_type", txType)
                                .put("amount", amt)
                                .put("amount_idr", amt)
                                .put("currency", "Rp")
                                .put("item_name", nm)
                                .put("category_name", cat)
                                .put("account_name", "Belum Ditentukan")
                                .put("occurred_at", now)
                                .put("created_at", now)
                        )
                        onSaved("Tercatat: ${if (txType == "income") "+" else "−"}${fmtRpOled(amt, false)} · $nm")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Simpan", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** B1: Sparkline garis mini tren saldo 14 hari. */
@Composable
fun BalanceSparkline(points: List<Double>, lineColor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minV = points.minOrNull() ?: 0.0
        val maxV = points.maxOrNull() ?: 1.0
        val range = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
        val stepX = size.width / (points.size - 1).coerceAtLeast(1)
        val path = Path()
        points.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = size.height - (((v - minV) / range) * (size.height - 6f) + 3f).toFloat()
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path = path, color = lineColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
        val lastX = (points.size - 1) * stepX
        val lastY = size.height - (((points.last() - minV) / range) * (size.height - 6f) + 3f).toFloat()
        drawCircle(color = lineColor, radius = 4f, center = Offset(lastX, lastY))
    }
}

/** B3: Empty-state dengan tombol aksi langsung (CTA). */
@Composable
fun EmptyStateActionCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.InnerSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
            Text(subtitle, fontSize = 11.sp, color = TrilogyColors.TextMuted)
            OutlinedButton(onClick = onAction, modifier = Modifier.heightIn(min = 44.dp)) {
                Text(actionLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** B2: Kartu Riwayat dengan Swipe kiri (Hapus) & Swipe kanan (Duplikat Hari Ini). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeableTxRowCard(
    rec: LocalRecord,
    privacyMode: Boolean,
    onDelete: () -> Unit,
    onDuplicateToday: () -> Unit
) {
    val d = rec.data
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> { onDelete(); false }
                SwipeToDismissBoxValue.StartToEnd -> { onDuplicateToday(); false }
                else -> false
            }
        }
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val isDup = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isDup) KeuanganOledTokens.GainSoft.copy(alpha = 0.25f) else KeuanganOledTokens.LossSoft.copy(alpha = 0.25f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = if (isDup) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text(
                    if (isDup) "⊕ Duplikat Hari Ini" else "✕ Hapus",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TrilogyColors.TextPrimary
                )
            }
        }
    ) {
        val isInc = txTypeOf(d) == "income"
        val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = KeuanganOledTokens.InnerSurface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, KeuanganOledTokens.Border)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(d.optString("item_name", d.optString("category_name", "Transaksi")), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                    Text(d.optString("occurred_at", "").take(10), fontSize = 10.sp, color = TrilogyColors.TextMuted)
                }
                Text(
                    "${if (isInc) "+" else "−"}${fmtRpOled(amt, privacyMode)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isInc) KeuanganOledTokens.GainSoft else KeuanganOledTokens.LossSoft,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

/** A6: Rekap Tahunan 12 Bulan (Siap Pajak & Zakat) + Bagikan. */
@Composable
fun AnnualRecapCard(repo: LocalRepository, revision: Int, privacyMode: Boolean) {
    val context = LocalContext.current
    val yr = remember { LocalDate.now().year.toString() }
    val stats = remember(revision, yr) {
        val txs = repo.list("keuangan", "transactions").filter { it.data.optString("occurred_at", it.updatedAt).startsWith(yr) }
        val inc = txs.filter { txTypeOf(it.data) == "income" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val exp = txs.filter { txTypeOf(it.data) == "expense" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val zakat = txs.filter {
            val c = it.data.optString("category_name", "").lowercase()
            txTypeOf(it.data) == "expense" && (c.contains("zakat") || c.contains("donasi") || c.contains("sedekah"))
        }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        Triple(inc, exp, zakat)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, TrilogyColors.Secondary.copy(alpha = 0.30f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Rekap Tahunan $yr", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                OutlinedButton(onClick = {
                    val body = "REKAP TAHUNAN $yr — Rise with Purpose\nMasuk: ${fmtRpOled(stats.first, false)}\nKeluar: ${fmtRpOled(stats.second, false)}\nZakat/Donasi: ${fmtRpOled(stats.third, false)}"
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, body) }, "Bagikan Rekap Tahunan"))
                }) { Text("Bagikan", fontSize = 10.sp) }
            }
            Text("Masuk: ${fmtRpOled(stats.first, privacyMode)} · Keluar: ${fmtRpOled(stats.second, privacyMode)}", fontSize = 11.sp, color = TrilogyColors.TextPrimary, style = TextStyle(fontFeatureSettings = "tnum"))
            Text("Zakat/Donasi/Sedekah: ${fmtRpOled(stats.third, privacyMode)}", fontSize = 11.sp, color = TrilogyColors.Secondary, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

/** Dialog konfirmasi hapus yang seragam untuk seluruh tombol hapus destruktif Keuangan Android. */
@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KeuanganOledTokens.SheetSurface,
        title = { Text(title, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary) },
        text = { Text(message, fontSize = 12.sp, color = TrilogyColors.TextMuted) },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = KeuanganOledTokens.LossSoft, contentColor = Color.White),
                onClick = {
                    onConfirm()
                    onDismiss()
                }
            ) { Text("Hapus") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
