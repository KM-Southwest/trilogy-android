package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyTheme
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

private fun fmtRp(amount: Double): String {
    val safe = if (amount.isFinite()) amount else 0.0
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (safe < 0) "-" else ""}Rp ${nf.format(abs(safe))}"
}

private fun cleanJsonStr(obj: JSONObject, key: String): String {
    if (obj.isNull(key)) return ""
    val v = obj.optString(key, "").trim()
    return if (v.isBlank() || v == "null") "" else v
}

private fun isDebtOrRecvTx(d: JSONObject): Boolean {
    val joined = "${cleanJsonStr(d, "category_name")} ${cleanJsonStr(d, "item_name")} ${cleanJsonStr(d, "notes")} ${cleanJsonStr(d, "tag")}".lowercase()
    return listOf("utang", "hutang", "piutang", "cicilan", "pinjaman").any { it in joined }
}

private data class ChartEntry(
    val label: String,
    val value: Double,
    val color: Color,
    val count: Int = 0
)

@Composable
fun SummaryInteractiveDashboard(
    allTxs: List<LocalRecord>,
    accounts: List<JSONObject>,
    categories: List<JSONObject>,
    debts: List<LocalRecord>,
    recvs: List<LocalRecord>,
    investments: List<LocalRecord> = emptyList(),
    dateFrom: String,
    dateTo: String,
    onDateFromChange: (String) -> Unit,
    onDateToChange: (String) -> Unit,
) {
    var datasetKey by remember { mutableStateOf("expense_cat") }
    var chartType by remember { mutableStateOf("donut") } // donut, pie, bar, hbar
    var valMode by remember { mutableStateOf("both") } // nominal, percent, both
    var rangeMode by remember { mutableStateOf("all") } // all, this_month, last_30, this_year, custom
    var excludeDebtRecv by remember { mutableStateOf(false) }
    var showConvertedIdr by remember { mutableStateOf(true) }

    val datasetOptions = listOf(
        "in_vs_ex" to "Keluar vs Masuk",
        "expense_cat" to "Keluar / Kategori",
        "income_cat" to "Masuk / Kategori",
        "accounts" to "Saldo Akun",
        "assets_liabilities" to "Aset vs Liabilitas",
        "expense_tag" to "Keluar / Tag",
        "income_tag" to "Masuk / Tag",
    )
    val chartOptions = listOf(
        "donut" to "Donut",
        "pie" to "Pie",
        "bar" to "Bar Vertikal",
        "hbar" to "Bar Horizontal",
    )
    val valModeOptions = listOf(
        "nominal" to "Nominal (Rp)",
        "percent" to "Persen (%)",
        "both" to "Nominal + %",
    )
    val rangeOptions = listOf(
        "all" to "Semua Waktu",
        "this_month" to "Bulan Ini",
        "last_30" to "30 Hari",
        "this_year" to "Tahun Ini",
        "custom" to "Kustom",
    )
    val palette = listOf(
        TrilogyColors.KeuanganOrange,
        TrilogyColors.AccentBright,
        TrilogyColors.CatatanYellow,
        TrilogyColors.Ok,
        TrilogyColors.PlanerRed,
        TrilogyColors.Secondary,
        Color(0xFF60A5FA),
        Color(0xFFA78BFA),
    )

    val today = remember { LocalDate.now() }
    val periodLabel = when (rangeMode) {
        "this_month" -> "Bulan Ini (${today.toString().take(7)})"
        "last_30" -> "30 Hari Terakhir"
        "this_year" -> "Tahun ${today.year}"
        "custom" -> "${dateFrom.ifBlank { "Awal" }} s/d ${dateTo.ifBlank { "Akhir" }}"
        else -> "Semua Waktu"
    }

    val filteredTxs = remember(allTxs, rangeMode, dateFrom, dateTo, excludeDebtRecv) {
        val monthPrefix = today.toString().take(7)
        val yearPrefix = today.year.toString()
        val last30Start = today.minusDays(29).toString()
        allTxs.filter { r ->
            if (excludeDebtRecv && isDebtOrRecvTx(r.data)) return@filter false
            val ymd = cleanJsonStr(r.data, "occurred_at").ifEmpty { r.updatedAt }.take(10)
            when (rangeMode) {
                "this_month" -> ymd.startsWith(monthPrefix)
                "last_30" -> ymd >= last30Start
                "this_year" -> ymd.startsWith(yearPrefix)
                "custom" -> {
                    val okFrom = dateFrom.length < 10 || ymd >= dateFrom.take(10)
                    val okTo = dateTo.length < 10 || ymd <= dateTo.take(10)
                    okFrom && okTo
                }
                else -> true
            }
        }
    }
    val accById = remember(accounts) {
        buildMap {
            accounts.forEach { a ->
                val id = a.optInt("id", -1)
                val nm = cleanJsonStr(a, "name")
                if (id >= 0 && nm.isNotEmpty()) put(id, nm)
            }
        }
    }
    val catById = remember(categories) {
        buildMap {
            categories.forEach { c ->
                val id = c.optInt("id", -1)
                val nm = cleanJsonStr(c, "name")
                if (id >= 0 && nm.isNotEmpty()) put(id, nm)
            }
        }
    }

    val accountBalances = remember(allTxs, accounts, accById) {
        val map = linkedMapOf<String, Double>()
        accounts.forEach { a ->
            val nm = cleanJsonStr(a, "name")
            if (nm.isNotEmpty()) map[nm] = a.optDouble("initial_balance", 0.0)
        }
        allTxs.forEach { rec ->
            val d = rec.data
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            val src = cleanJsonStr(d, "account_name").ifEmpty { accById[d.optInt("account_id", -1)] ?: "Belum Ditentukan" }
            val dst = cleanJsonStr(d, "target_account_name").ifEmpty { accById[d.optInt("target_account_id", -1)] ?: "" }
            val t = cleanJsonStr(d, "tx_type")
            map[src] = (map[src] ?: 0.0) + when (t) {
                "income" -> amt
                "expense", "transfer" -> -amt
                else -> 0.0
            }
            if (t == "transfer" && dst.isNotEmpty()) map[dst] = (map[dst] ?: 0.0) + amt
        }
        map
    }

    val liquidAssets = accountBalances.values.sum()
    val investmentMarket = remember(investments) {
        investments.sumOf { rec ->
            val d = rec.data
            val qty = d.optDouble("quantity", 1.0)
            val curPrice = d.optDouble("current_price", d.optDouble("market_value", 0.0))
            val rate = d.optDouble("rate_to_idr", 1.0).let { if (it > 0.0) it else 1.0 }
            qty * curPrice * rate
        }
    }
    val activeRecv = recvs.filter { cleanJsonStr(it.data, "status").ifEmpty { "Aktif" } != "Lunas" }
        .sumOf { it.data.optDouble("principal_amount", 0.0) }
    val activeDebt = debts.filter { cleanJsonStr(it.data, "status").ifEmpty { "Aktif" } != "Lunas" }
        .sumOf { it.data.optDouble("remaining_amount", it.data.optDouble("principal_amount", it.data.optDouble("installment_amount", 0.0))) }
    val netWorth = (liquidAssets + investmentMarket + activeRecv) - activeDebt
    val income = filteredTxs.filter { cleanJsonStr(it.data, "tx_type") == "income" }
        .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    val expense = filteredTxs.filter { cleanJsonStr(it.data, "tx_type") == "expense" }
        .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }

    // Burn Rate & MoM comparison (selalu dihitung dari bulan berjalan vs bulan lalu)
    val curYm = today.toString().take(7)
    val prevYm = today.minusMonths(1).toString().take(7)
    val curMonthExp = remember(allTxs, curYm) {
        allTxs.filter {
            cleanJsonStr(it.data, "tx_type") == "expense" &&
                cleanJsonStr(it.data, "occurred_at").ifEmpty { it.updatedAt }.startsWith(curYm)
        }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    }
    val prevMonthExp = remember(allTxs, prevYm) {
        allTxs.filter {
            cleanJsonStr(it.data, "tx_type") == "expense" &&
                cleanJsonStr(it.data, "occurred_at").ifEmpty { it.updatedAt }.startsWith(prevYm)
        }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    }
    val dailyBurnRate = curMonthExp / today.dayOfMonth.coerceAtLeast(1)
    val projectedMonthExp = dailyBurnRate * today.lengthOfMonth()
    val expMomPct = if (prevMonthExp > 0.0) ((curMonthExp - prevMonthExp) / prevMonthExp * 100.0) else 0.0

    // Grouping per mata uang asli untuk mode multi-mata uang fleksibel
    val byCurrency = remember(filteredTxs) {
        val m = linkedMapOf<String, Triple<Double, Double, Double>>() // incNative, expNative, netIdr
        filteredTxs.forEach { rec ->
            val d = rec.data
            val cur = cleanJsonStr(d, "currency").ifEmpty { "Rp" }
            val amtN = d.optDouble("amount", d.optDouble("amount_idr", 0.0))
            val amtI = d.optDouble("amount_idr", amtN)
            val t = cleanJsonStr(d, "tx_type")
            val (iN, eN, nI) = m[cur] ?: Triple(0.0, 0.0, 0.0)
            m[cur] = when (t) {
                "income" -> Triple(iN + amtN, eN, nI + amtI)
                "expense" -> Triple(iN, eN + amtN, nI - amtI)
                else -> Triple(iN, eN, nI)
            }
        }
        m
    }

    // Skor Kesehatan Finansial (0-100)
    val savingsRate = if (income > 0.0) ((income - expense) / income * 100.0) else 0.0
    val debtRatio = if ((liquidAssets + activeRecv) > 0.0) (activeDebt / (liquidAssets + activeRecv) * 100.0) else if (activeDebt > 0.0) 100.0 else 0.0
    val healthScore = remember(income, expense, activeDebt, liquidAssets) {
        var score = 50
        score += when {
            savingsRate >= 20.0 -> 30
            savingsRate >= 10.0 -> 15
            savingsRate > 0.0 -> 5
            else -> -20
        }
        score += when {
            activeDebt <= 0.0 -> 20
            debtRatio <= 30.0 -> 10
            debtRatio <= 60.0 -> -5
            else -> -25
        }
        score.coerceIn(0, 100)
    }

    // Build active dataset entries
    val entries = remember(datasetKey, filteredTxs, accountBalances, activeRecv, activeDebt, catById, income, expense) {
        when (datasetKey) {
            "in_vs_ex" -> listOf(
                ChartEntry("Pemasukan", income, TrilogyColors.Ok),
                ChartEntry("Pengeluaran", expense, TrilogyColors.Danger),
            ).filter { it.value > 0.0 }
            "accounts" -> accountBalances.entries
                .filter { abs(it.value) > 0.0 }
                .sortedByDescending { abs(it.value) }
                .mapIndexed { i, (k, v) -> ChartEntry(k, abs(v), if (v < 0) TrilogyColors.Danger else palette[i % palette.size]) }
            "assets_liabilities" -> listOf(
                ChartEntry("Saldo Akun", liquidAssets.coerceAtLeast(0.0), TrilogyColors.Ok),
                ChartEntry("Investasi", investmentMarket.coerceAtLeast(0.0), Color(0xFF60A5FA)),
                ChartEntry("Piutang Aktif", activeRecv.coerceAtLeast(0.0), TrilogyColors.Secondary),
                ChartEntry("Hutang Aktif", activeDebt.coerceAtLeast(0.0), TrilogyColors.Danger),
            ).filter { it.value > 0.0 }
            "expense_cat", "income_cat" -> {
                val targetType = if (datasetKey == "expense_cat") "expense" else "income"
                val m = mutableMapOf<String, Pair<Double, Int>>()
                filteredTxs.filter { cleanJsonStr(it.data, "tx_type") == targetType }.forEach { r ->
                    val nm = cleanJsonStr(r.data, "category_name")
                        .ifEmpty { cleanJsonStr(r.data, "category") }
                        .ifEmpty { catById[r.data.optInt("category_id", -1)] ?: "Tanpa Kategori" }
                    val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                    val (s, c) = m[nm] ?: (0.0 to 0)
                    m[nm] = (s + amt) to (c + 1)
                }
                m.entries.sortedByDescending { it.value.first }
                    .mapIndexed { i, (k, v) -> ChartEntry(k, v.first, palette[i % palette.size], v.second) }
            }
            "expense_tag", "income_tag" -> {
                val targetType = if (datasetKey == "expense_tag") "expense" else "income"
                val m = mutableMapOf<String, Pair<Double, Int>>()
                filteredTxs.filter { cleanJsonStr(it.data, "tx_type") == targetType }.forEach { r ->
                    val nm = cleanJsonStr(r.data, "tag")
                        .ifEmpty { cleanJsonStr(r.data, "event_tag") }
                        .ifEmpty { cleanJsonStr(r.data, "tags") }
                        .ifEmpty { "Tanpa Tag" }
                    val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                    val (s, c) = m[nm] ?: (0.0 to 0)
                    m[nm] = (s + amt) to (c + 1)
                }
                m.entries.sortedByDescending { it.value.first }
                    .mapIndexed { i, (k, v) -> ChartEntry(k, v.first, palette[i % palette.size], v.second) }
            }
            else -> emptyList()
        }
    }
    val totalValue = entries.sumOf { it.value }.coerceAtLeast(1.0)

    fun formatValue(v: Double): String {
        val pct = (v / totalValue * 100.0).toInt()
        return when (valMode) {
            "nominal" -> fmtRp(v)
            "percent" -> "$pct%"
            else -> "${fmtRp(v)} · $pct%"
        }
    }

    // --- 5 KPI Cards (scrollable row) ---
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MiniKpiCard("Total Aset", fmtRp(liquidAssets), TrilogyColors.Ok)
        MiniKpiCard("Investasi", fmtRp(investmentMarket), Color(0xFF60A5FA))
        MiniKpiCard("Liabilitas", fmtRp(activeDebt), TrilogyColors.Danger)
        MiniKpiCard("Net Worth", fmtRp(netWorth), if (netWorth >= 0) TrilogyColors.Secondary else TrilogyColors.Danger)
        MiniKpiCard("Pemasukan", fmtRp(income), TrilogyColors.Ok)
        MiniKpiCard("Pengeluaran", fmtRp(expense), TrilogyColors.Danger)
    }

    // --- Burn Rate Harian, Proyeksi & Komparasi MoM ---
    Card(
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Burn Rate & MoM ($curYm)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                Text(
                    "${if (expMomPct >= 0) "+" else ""}${expMomPct.toInt()}% vs $prevYm",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (expMomPct <= 0) TrilogyColors.Ok else TrilogyColors.Danger,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Rata-rata / Hari", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(
                        fmtRp(dailyBurnRate),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrilogyColors.TextPrimary,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Proyeksi Akhir Bulan", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(
                        fmtRp(projectedMonthExp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrilogyColors.Warn,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }

    // --- Multi-Mata Uang Fleksibel ---
    if (byCurrency.size > 1 || (byCurrency.size == 1 && !byCurrency.containsKey("Rp"))) {
        Card(
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Ringkasan Multi-Mata Uang", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = showConvertedIdr, onCheckedChange = { showConvertedIdr = it })
                        Text("Konversi Rp", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    }
                }
                byCurrency.forEach { (cur, triple) ->
                    val (incN, expN, netI) = triple
                    val labelTxt = if (showConvertedIdr) {
                        "Net ${fmtRp(netI)}"
                    } else {
                        val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 2 }
                        "+${nf.format(incN)} / -${nf.format(expN)} $cur"
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(cur, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                        Text(
                            labelTxt,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (netI >= 0) TrilogyColors.Ok else TrilogyColors.Danger,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }

    // --- Skor Kesehatan Finansial ---
    val healthCol = when {
        healthScore >= 75 -> TrilogyColors.Ok
        healthScore >= 45 -> TrilogyColors.Warn
        else -> TrilogyColors.Danger
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, healthCol.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$healthScore",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = healthCol,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text("/100", fontSize = 10.sp, color = TrilogyColors.TextMuted, style = TextStyle(fontFeatureSettings = "tnum"))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Skor Kesehatan Finansial", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                Text(
                    "Saving Rate: ${savingsRate.toInt()}% · Rasio Utang: ${debtRatio.toInt()}% · $periodLabel",
                    fontSize = 10.sp,
                    color = TrilogyColors.TextMuted
                )
            }
        }
    }

    // --- Full Customize Control Panel ---
    Card(
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Kustomisasi Summary", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CompactSelectBox(
                    label = "Summary (Dataset)",
                    selectedKey = datasetKey,
                    options = datasetOptions,
                    onSelect = { datasetKey = it },
                    modifier = Modifier.weight(1f)
                )
                CompactSelectBox(
                    label = "Diagram",
                    selectedKey = chartType,
                    options = chartOptions,
                    onSelect = { chartType = it },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CompactSelectBox(
                    label = "Tampilan",
                    selectedKey = valMode,
                    options = valModeOptions,
                    onSelect = { valMode = it },
                    modifier = Modifier.weight(1f)
                )
                CompactSelectBox(
                    label = "Periode",
                    selectedKey = rangeMode,
                    options = rangeOptions,
                    onSelect = { rangeMode = it },
                    modifier = Modifier.weight(1f)
                )
            }
            if (rangeMode == "custom") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dateFrom,
                        onValueChange = onDateFromChange,
                        label = { Text("Dari (YYYY-MM-DD)", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dateTo,
                        onValueChange = onDateToChange,
                        label = { Text("Sampai (YYYY-MM-DD)", fontSize = 10.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = excludeDebtRecv, onCheckedChange = { excludeDebtRecv = it })
                Text("Kecualikan Utang & Piutang", fontSize = 11.sp, color = TrilogyColors.TextPrimary)
            }
        }
    }

    // --- Interactive Chart + Rincian Data Table ---
    val activeDatasetLabel = datasetOptions.firstOrNull { it.first == datasetKey }?.second ?: "Summary"
    Card(
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("$activeDatasetLabel ($periodLabel)", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            if (entries.isEmpty()) {
                Text("Belum ada data pada filter ini.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
            } else {
                when (chartType) {
                    "donut", "pie" -> {
                        val isDonut = chartType == "donut"
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.size(164.dp)) {
                                var start = -90f
                                entries.forEach { e ->
                                    val sweep = ((e.value / totalValue) * 360f).toFloat().coerceAtLeast(1f)
                                    if (isDonut) {
                                        drawArc(
                                            color = e.color,
                                            startAngle = start,
                                            sweepAngle = sweep,
                                            useCenter = false,
                                            style = Stroke(width = 34f, cap = StrokeCap.Butt)
                                        )
                                    } else {
                                        drawArc(
                                            color = e.color,
                                            startAngle = start,
                                            sweepAngle = sweep,
                                            useCenter = true
                                        )
                                    }
                                    start += sweep
                                }
                            }
                            if (isDonut) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Total", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                                    Text(
                                        fmtRp(totalValue),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TrilogyColors.TextPrimary,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }
                    }
                    "bar" -> {
                        val shown = entries.take(8)
                        val maxV = shown.maxOf { it.value }.coerceAtLeast(1.0)
                        Canvas(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                            val slotW = size.width / shown.size
                            val barW = (slotW * 0.56f).coerceAtMost(44f)
                            val bottom = size.height - 6f
                            shown.forEachIndexed { idx, e ->
                                val h = ((e.value / maxV) * (bottom - 10f)).toFloat().coerceAtLeast(4f)
                                val x = slotW * idx + (slotW - barW) / 2f
                                drawRoundRect(
                                    color = e.color,
                                    topLeft = Offset(x, bottom - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            shown.forEach { e ->
                                Text(e.label.take(6), fontSize = 9.sp, color = TrilogyColors.TextMuted, maxLines = 1)
                            }
                        }
                    }
                    "hbar" -> {
                        val maxV = entries.maxOf { it.value }.coerceAtLeast(1.0)
                        entries.forEach { e ->
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(e.label, fontSize = 11.sp, color = TrilogyColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        formatValue(e.value),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = e.color,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (e.value / maxV).toFloat().coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(7.dp),
                                    color = e.color,
                                    trackColor = TrilogyColors.BgCard
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text("Rincian Data", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
                entries.forEach { e ->
                    val labelWithCnt = if (e.count > 0) "${e.label} (${e.count}\u00D7)" else e.label
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(e.color))
                            Spacer(Modifier.width(8.dp))
                            Text(labelWithCnt, fontSize = 12.sp, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            formatValue(e.value),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = e.color,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSelectBox(
    label: String,
    selectedKey: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedKey }?.second ?: selectedKey
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, fontSize = 9.sp, color = TrilogyColors.TextMuted, maxLines = 1)
                Text(
                    selectedLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TrilogyColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = "Buka pilihan $label", tint = TrilogyColors.Secondary, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(TrilogyColors.BgSurface)
        ) {
            options.forEach { (k, lbl) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            lbl,
                            fontSize = 12.sp,
                            fontWeight = if (k == selectedKey) FontWeight.Bold else FontWeight.Normal,
                            color = if (k == selectedKey) TrilogyColors.Secondary else TrilogyColors.TextPrimary
                        )
                    },
                    onClick = {
                        onSelect(k)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun MiniKpiCard(title: String, value: String, color: Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.22f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 10.sp, color = TrilogyColors.TextMuted)
            Text(
                value,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0C0A0D)
@Composable
private fun MiniKpiRowPreview() {
    TrilogyTheme {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniKpiCard("Pemasukan", "Rp 5.400.000", TrilogyColors.Ok)
            MiniKpiCard("Pengeluaran", "Rp 2.150.000", TrilogyColors.Danger)
        }
    }
}
