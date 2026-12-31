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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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

/** Verdict Card "Am I Okay?" di bagian paling atas tab Keuangan. */
@Composable
fun FinanceVerdictCard(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean,
    onQuickAddClick: () -> Unit
) {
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
            val t = d.optString("tx_type", d.optString("type", ""))
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            val dt = d.optString("occurred_at", rec.updatedAt)
            when (t) {
                "income" -> liquid += amt
                "expense" -> {
                    liquid -= amt
                    if (dt.startsWith(monthPrefix)) monthExp += amt
                    if (dt.startsWith(todayStr)) todayExp += amt
                }
            }
        }
        val invVal = invs.sumOf { it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0) }
        val recvVal = recvs.filter { it.data.optString("status", "Aktif") != "Lunas" }
            .sumOf { it.data.optDouble("principal_amount", 0.0) }
        val debtVal = debts.filter { it.data.optString("status", "Aktif") != "Lunas" }
            .sumOf { it.data.optDouble("remaining_amount", it.data.optDouble("principal_amount", 0.0)) }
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
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("+ Catat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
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
                        val amt = amountStr.replace(".", "").replace(",", "").toDoubleOrNull() ?: 0.0
                        if (amt <= 0.0) return@Button
                        val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        val nm = itemName.trim().ifBlank { if (txType == "income") "Pemasukan" else "Pengeluaran" }
                        val cat = categoryName.trim().ifBlank { if (txType == "income") "Pemasukan" else "Lainnya" }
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
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) { Text("Simpan", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
