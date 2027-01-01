package com.trilogy.workspace.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import java.util.Random
import kotlin.math.abs
import kotlin.math.sqrt

private fun fmtRpQ(amount: Double, privacy: Boolean = false): String {
    if (privacy) return "Rp ••••••"
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (amount < 0) "−" else ""}Rp ${nf.format(abs(amount))}"
}

/**
 * Quant Lab Android (lokal dulu, BELUM di-push ke GitHub):
 * 1. Simulasi Monte Carlo (500 iterasi cepat di HP: P10 / P50 / P90)
 * 2. Diagram Sankey Arus Kas (Bézier Canvas)
 * 3. Portfolio Rebalancing Drift
 * 4. Radar Anomali Z-Score
 * 5. Trial Balance & Share .beancount
 * 6. Stress-Test Survival Runway
 */
@Composable
fun KeuanganQuantLabSection(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean
) {
    MonteCarloCard(repo, revision, privacyMode)
    SankeyCashflowCanvasCard(repo, revision, privacyMode)
    RebalanceDriftCard(repo, revision, privacyMode)
    ZScoreAnomalyCard(repo, revision, privacyMode)
    TrialBalanceBeancountCard(repo, revision, privacyMode)
    StressTestRunwayCard(repo, revision, privacyMode)
}

@Composable
private fun MonteCarloCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    var resultText by remember { mutableStateOf("Ketuk untuk menjalankan 500 skenario acak (10 tahun, return 8%, σ=12%).") }
    val startVal = remember(revision) {
        var liq = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) }
        repo.list("keuangan", "transactions").forEach { r ->
            val a = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            when (txTypeOf(r.data)) { "income" -> liq += a; "expense" -> liq -= a }
        }
        val inv = repo.list("keuangan", "investments").sumOf { it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0) }
        (liq + inv).coerceAtLeast(0.0)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Simulasi Monte Carlo (500 Skenario)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Button(
                onClick = {
                    val rng = Random(42L)
                    val muM = 0.08 / 12.0
                    val sigM = 0.12 / sqrt(12.0)
                    val finals = DoubleArray(500) {
                        var v = startVal
                        repeat(120) { v = (v * (1.0 + muM + sigM * rng.nextGaussian()) + 2_000_000.0).coerceAtLeast(0.0) }
                        v
                    }.sortedArray()
                    resultText = "P10: ${fmtRpQ(finals[50], privacy)}\nP50: ${fmtRpQ(finals[250], privacy)}\nP90: ${fmtRpQ(finals[450], privacy)}"
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Jalankan Monte Carlo", fontSize = 12.sp) }
            Text(resultText, fontSize = 11.sp, color = TrilogyColors.TextPrimary, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun SankeyCashflowCanvasCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val flow = remember(revision) {
        val inc = repo.list("keuangan", "transactions").filter { txTypeOf(it.data) == "income" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val ex = repo.list("keuangan", "transactions").filter { txTypeOf(it.data) == "expense" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val sur = (inc - ex).coerceAtLeast(0.0)
        Triple(inc, ex, sur)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Diagram Sankey Arus Kas", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
                val maxV = flow.first.coerceAtLeast(flow.second + flow.third).coerceAtLeast(1.0)
                val exW = ((flow.second / maxV) * 28.0).toFloat().coerceAtLeast(4f)
                val surW = ((flow.third / maxV) * 28.0).toFloat().coerceAtLeast(4f)
                val p1 = Path().apply {
                    moveTo(0f, size.height * 0.5f)
                    cubicTo(size.width * 0.4f, size.height * 0.5f, size.width * 0.6f, size.height * 0.28f, size.width, size.height * 0.28f)
                }
                val p2 = Path().apply {
                    moveTo(0f, size.height * 0.5f)
                    cubicTo(size.width * 0.4f, size.height * 0.5f, size.width * 0.6f, size.height * 0.72f, size.width, size.height * 0.72f)
                }
                drawPath(p1, color = KeuanganOledTokens.LossSoft.copy(alpha = 0.65f), style = Stroke(width = exW, cap = StrokeCap.Round))
                drawPath(p2, color = Color(0xFF60A5FA).copy(alpha = 0.65f), style = Stroke(width = surW, cap = StrokeCap.Round))
            }
            Text("Masuk: ${fmtRpQ(flow.first, privacy)} → Keluar: ${fmtRpQ(flow.second, privacy)} | Surplus: ${fmtRpQ(flow.third, privacy)}", fontSize = 10.sp, color = TrilogyColors.TextMuted, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun RebalanceDriftCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val lines = remember(revision) {
        val byType = mutableMapOf<String, Double>()
        repo.list("keuangan", "investments").forEach { r ->
            val t = r.data.optString("asset_type", "Lainnya")
            val v = r.data.optDouble("quantity", 1.0) * r.data.optDouble("current_price", 0.0)
            byType[t] = (byType[t] ?: 0.0) + v
        }
        val tot = byType.values.sum().coerceAtLeast(1.0)
        val targets = mapOf("Saham" to 50.0, "Reksadana" to 25.0, "Emas" to 15.0, "Kripto" to 10.0)
        targets.map { (k, tp) ->
            val av = byType[k] ?: 0.0
            val ap = av / tot * 100.0
            val diff = (tot * tp / 100.0) - av
            "$k: ${ap.toInt()}% (target ${tp.toInt()}%) → ${if (diff > 50_000) "Beli" else if (diff < -50_000) "Kurangi" else "Tahan"} ${fmtRpQ(abs(diff), privacy)}"
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Portfolio Rebalancing & Drift", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            lines.forEach { Text("• $it", fontSize = 11.sp, color = TrilogyColors.TextPrimary, style = TextStyle(fontFeatureSettings = "tnum")) }
        }
    }
}

@Composable
private fun ZScoreAnomalyCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val anomalies = remember(revision) {
        val grouped = mutableMapOf<String, MutableList<Pair<String, Double>>>()
        repo.list("keuangan", "transactions").filter { txTypeOf(it.data) == "expense" }.forEach { r ->
            val c = r.data.optString("category_name", "Lainnya").ifBlank { "Lainnya" }
            val a = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            grouped.getOrPut(c) { mutableListOf() }.add(r.data.optString("item_name", c) to a)
        }
        val out = mutableListOf<String>()
        grouped.forEach { (cat, list) ->
            if (list.size >= 4) {
                val mean = list.map { it.second }.average()
                val sd = sqrt(list.map { (it.second - mean) * (it.second - mean) }.average())
                if (sd > 0.0) {
                    list.forEach { (nm, v) ->
                        val z = (v - mean) / sd
                        if (z >= 2.0) out.add("▲ $nm ($cat): ${fmtRpQ(v, privacy)} (+${String.format(Locale("id", "ID"), "%.1f", z)}σ)")
                    }
                }
            }
        }
        out.take(5)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Radar Anomali Z-Score (≥2.0σ)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            if (anomalies.isEmpty()) Text("Tidak ada anomali pengeluaran signifikan.", fontSize = 11.sp, color = KeuanganOledTokens.GainSoft)
            else anomalies.forEach { Text(it, fontSize = 11.sp, color = KeuanganOledTokens.LossSoft) }
        }
    }
}

@Composable
private fun TrialBalanceBeancountCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val context = LocalContext.current
    val assets = remember(revision) {
        var liq = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) }
        repo.list("keuangan", "transactions").forEach { r ->
            val a = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            when (txTypeOf(r.data)) { "income" -> liq += a; "expense" -> liq -= a }
        }
        liq + repo.list("keuangan", "investments").sumOf { it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0) }
    }
    val debt = remember(revision) {
        repo.list("keuangan", "debts").filter { it.data.optString("status", "Aktif") != "Lunas" }
            .sumOf { debtRemainingOf(it.data) }
    }
    val equity = assets - debt

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Trial Balance & Export .beancount", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Text("✓ Aset ${fmtRpQ(assets, privacy)} = Utang ${fmtRpQ(debt, privacy)} + Ekuitas ${fmtRpQ(equity, privacy)}", fontSize = 10.sp, color = KeuanganOledTokens.GainSoft, style = TextStyle(fontFeatureSettings = "tnum"))
            OutlinedButton(onClick = {
                val sb = StringBuilder("; Rise with Purpose Beancount Export\noption \"operating_currency\" \"IDR\"\n\n")
                repo.list("keuangan", "transactions").take(80).forEach { r ->
                    val d = r.data
                    val dt = d.optString("occurred_at", LocalDate.now().toString()).take(10)
                    val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0)).toLong()
                    val desc = d.optString("item_name", d.optString("description", "Tx")).replace("\"", "'")
                    val tt = txTypeOf(d)
                    val accSlug = d.optString("account_name", "Cash").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "Cash" }
                    val catSlug = d.optString("category_name", d.optString("category", "General")).replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "General" }
                    when (tt) {
                        "income" -> sb.append("$dt * \"$desc\"\n  Assets:$accSlug  $amt IDR\n  Income:$catSlug  -$amt IDR\n\n")
                        "transfer" -> {
                            val dstSlug = d.optString("target_account_name", "Transfer").replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifBlank { "Transfer" }
                            sb.append("$dt * \"$desc\"\n  Assets:$dstSlug  $amt IDR\n  Assets:$accSlug  -$amt IDR\n\n")
                        }
                        else -> sb.append("$dt * \"$desc\"\n  Expenses:$catSlug  $amt IDR\n  Assets:$accSlug  -$amt IDR\n\n")
                    }
                }
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, sb.toString()) }, "Ekspor .beancount"))
            }) { Text("Bagikan .beancount", fontSize = 11.sp) }
        }
    }
}

@Composable
private fun StressTestRunwayCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val runway = remember(revision) {
        var liq = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) }
        val ym = LocalDate.now().toString().take(7)
        var curExp = 0.0
        repo.list("keuangan", "transactions").forEach { r ->
            val a = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            when (txTypeOf(r.data)) {
                "income" -> liq += a
                "expense" -> {
                    liq -= a
                    if (r.data.optString("occurred_at").startsWith(ym)) curExp += a
                }
            }
        }
        val mExp = ((curExp / LocalDate.now().dayOfMonth.coerceAtLeast(1)) * LocalDate.now().lengthOfMonth()).coerceAtLeast(1.0)
        Triple(liq.coerceAtLeast(0.0) / mExp, liq.coerceAtLeast(0.0) / (mExp * 0.7), liq.coerceAtLeast(0.0) / (mExp * 0.5))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Stress-Test Runway (Income = Rp 0)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Text("Normal: ${String.format(Locale("id", "ID"), "%.1f", runway.first)} bln · Hemat: ${String.format(Locale("id", "ID"), "%.1f", runway.second)} bln · Darurat: ${String.format(Locale("id", "ID"), "%.1f", runway.third)} bln", fontSize = 11.sp, color = TrilogyColors.TextPrimary, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}
