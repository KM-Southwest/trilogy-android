package com.trilogy.workspace.ui.screens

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private fun fmtRpP3(amount: Double, privacy: Boolean = false): String {
    if (privacy) return "Rp ••••••"
    val safe = if (amount.isFinite()) amount else 0.0
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (safe < 0) "-" else ""}Rp ${nf.format(abs(safe))}"
}

/**
 * Fitur Poin 1–3 untuk Android (lokal dulu, belum di-push ke GitHub):
 * 1. Budget Rollover & Reallocation ala YNAB
 * 2. Age of Money & Streak Hemat (Gamifikasi Positif)
 * 3. Bulk Edit & Merchant Rules ("Ubah Sekali, Berlaku Terus")
 */
@Composable
fun KeuanganYnabRulesSection(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean,
    onDataChanged: (String) -> Unit
) {
    AgeOfMoneyAndStreakCard(repo, revision)
    BudgetRolloverReallocateCard(repo, revision, privacyMode, onDataChanged)
    MerchantRulesBulkCard(repo, revision, onDataChanged)
}

@Composable
private fun AgeOfMoneyAndStreakCard(repo: LocalRepository, revision: Int) {
    val stats = remember(revision) {
        val txs = repo.list("keuangan", "transactions")
            .filter { txTypeOf(it.data) in listOf("income", "expense") }
            .sortedBy { it.data.optString("occurred_at", it.updatedAt) }

        val incomes = ArrayDeque<Pair<LocalDate, Double>>()
        var weightedAge = 0.0
        var matchedExp = 0.0
        val expByDay = mutableMapOf<String, Double>()

        txs.forEach { rec ->
            val d = rec.data
            val ymd = d.optString("occurred_at", rec.updatedAt).take(10)
            val dt = runCatching { LocalDate.parse(ymd) }.getOrNull() ?: return@forEach
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            if (amt <= 0.0) return@forEach
            if (txTypeOf(d) == "income") {
                incomes.addLast(dt to amt)
            } else {
                expByDay[ymd] = (expByDay[ymd] ?: 0.0) + amt
                var need = amt
                while (need > 0.0 && incomes.isNotEmpty()) {
                    val (inDt, inRem) = incomes.removeFirst()
                    val take = minOf(need, inRem)
                    val age = ChronoUnit.DAYS.between(inDt, dt).coerceAtLeast(0)
                    weightedAge += take * age
                    matchedExp += take
                    need -= take
                    if (inRem - take > 0.01) incomes.addFirst(inDt to (inRem - take))
                }
            }
        }
        val aom = if (matchedExp > 0.0) (weightedAge / matchedExp) else 0.0

        val totalBudget = repo.list("keuangan", "category_budgets")
            .sumOf { it.data.optDouble("monthly_limit", 0.0) }
        val dailyRef = if (totalBudget > 0.0) totalBudget / 30.0 else 0.0
        var streak = 0
        if (dailyRef > 0.0) {
            val today = LocalDate.now()
            for (back in 0 until 90) {
                val ds = today.minusDays(back.toLong()).toString()
                if ((expByDay[ds] ?: 0.0) <= dailyRef) streak++ else break
            }
        }
        aom to streak
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.Ok.copy(alpha = 0.30f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Age of Money", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                Text(
                    "▲ ${String.format(Locale("id", "ID"), "%.1f", stats.first)} hari",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TrilogyColors.Ok,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Streak Hemat", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                Text(
                    "✓ ${stats.second} hari",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TrilogyColors.Secondary,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
private fun BudgetRolloverReallocateCard(
    repo: LocalRepository,
    revision: Int,
    privacy: Boolean,
    onDataChanged: (String) -> Unit
) {
    var fromCat by remember { mutableStateOf("") }
    var toCat by remember { mutableStateOf("") }
    var amtStr by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }

    val curYm = remember { LocalDate.now().toString().take(7) }
    val budgets = remember(revision, curYm) {
        val spentMap = mutableMapOf<String, Double>()
        repo.list("keuangan", "transactions")
            .filter { txTypeOf(it.data) == "expense" && it.data.optString("occurred_at").startsWith(curYm) }
            .forEach { r ->
                val c = r.data.optString("category_name").trim().lowercase()
                spentMap[c] = (spentMap[c] ?: 0.0) + r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            }
        repo.list("keuangan", "category_budgets").map { rec ->
            val nm = rec.data.optString("category_name", "Kategori")
            val lim = rec.data.optDouble("monthly_limit", 0.0)
            val spent = spentMap[nm.lowercase()] ?: 0.0
            Triple(rec, nm, lim - spent)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Budget Rollover & Realokasi (YNAB)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = fromCat, onValueChange = { fromCat = it }, label = { Text("Dari kategori", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = toCat, onValueChange = { toCat = it }, label = { Text("Ke kategori", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Nominal pindah (Rp)", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        val move = amtStr.replace(".", "").toDoubleOrNull() ?: 0.0
                        val src = budgets.firstOrNull { it.second.equals(fromCat.trim(), ignoreCase = true) }
                        val dst = budgets.firstOrNull { it.second.equals(toCat.trim(), ignoreCase = true) }
                        if (move <= 0.0 || src == null || dst == null || src.first.syncId == dst.first.syncId) {
                            feedback = "Isi nama kategori asal/tujuan yang valid & nominal > 0."
                            return@Button
                        }
                        val srcLim = (src.first.data.optDouble("monthly_limit", 0.0) - move).coerceAtLeast(0.0)
                        val dstLim = dst.first.data.optDouble("monthly_limit", 0.0) + move
                        repo.upsertLocalEdit("keuangan", "category_budgets", src.first.syncId, JSONObject(src.first.data.toString()).put("monthly_limit", srcLim))
                        repo.upsertLocalEdit("keuangan", "category_budgets", dst.first.syncId, JSONObject(dst.first.data.toString()).put("monthly_limit", dstLim))
                        amtStr = ""
                        feedback = "Dipindahkan ${fmtRpP3(move, false)} dari ${src.second} ke ${dst.second}."
                        onDataChanged(feedback)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                    modifier = Modifier.weight(1f)
                ) { Text("Pindahkan", fontSize = 11.sp) }

                OutlinedButton(
                    onClick = {
                        val nextYm = LocalDate.now().plusMonths(1).toString().take(7)
                        val totalRoll = budgets.filter { it.third > 0.0 }.sumOf { it.third }
                        val rollObj = JSONObject().put("from_month", curYm).put("to_month", nextYm).put("total_rollover_idr", totalRoll)
                        repo.upsertLocalEdit("keuangan", "budget_rollovers", "roll-$nextYm", rollObj)
                        feedback = "Rollover ${fmtRpP3(totalRoll, privacy)} disiapkan untuk $nextYm."
                        onDataChanged(feedback)
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Rollover", fontSize = 11.sp) }
            }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 11.sp, color = TrilogyColors.Ok)
        }
    }
}

@Composable
private fun MerchantRulesBulkCard(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    var matchTxt by remember { mutableStateOf("") }
    var cleanMerchant by remember { mutableStateOf("") }
    var catName by remember { mutableStateOf("") }
    val rules = remember(revision) { repo.list("keuangan", "merchant_rules") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Merchant Rules & Bulk Edit", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            OutlinedTextField(value = matchTxt, onValueChange = { matchTxt = it }, label = { Text("Kata kunci (mis. kopken)", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = cleanMerchant, onValueChange = { cleanMerchant = it }, label = { Text("Nama bersih", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = catName, onValueChange = { catName = it }, label = { Text("Kategori", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            val ctxMr = LocalContext.current
            var pendingDeleteMr by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
            Button(
                onClick = {
                    val key = matchTxt.trim().lowercase()
                    if (key.isEmpty()) {
                        Toast.makeText(ctxMr, "Kata kunci merchant rule wajib diisi.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    repo.upsertLocalEdit(
                        "keuangan", "merchant_rules", "mr-${UUID.randomUUID().toString().take(8)}",
                        JSONObject()
                            .put("match_text", key)
                            .put("clean_merchant", cleanMerchant.trim())
                            .put("category_name", catName.trim())
                            .put("tx_type", "expense")
                            .put("created_at", now)
                    )
                    var updated = 0
                    repo.list("keuangan", "transactions").forEach { rec ->
                        val d = rec.data
                        val hay = "${d.optString("item_name")} ${d.optString("counterparty")} ${d.optString("notes")}".lowercase()
                        if (key in hay) {
                            val upd = JSONObject(d.toString())
                            if (cleanMerchant.isNotBlank()) upd.put("item_name", cleanMerchant.trim())
                            if (catName.isNotBlank()) upd.put("category_name", catName.trim())
                            repo.upsertLocalEdit("keuangan", "transactions", rec.syncId, upd)
                            updated++
                        }
                    }
                    matchTxt = ""; cleanMerchant = ""; catName = ""
                    onDataChanged("Rule disimpan & $updated transaksi lama dirapikan.")
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Simpan Rule & Rapikan Massal", fontSize = 12.sp) }

            if (rules.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                rules.forEach { rec ->
                    val d = rec.data
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${d.optString("match_text")} → ${d.optString("clean_merchant").ifBlank { "-" }} [${d.optString("category_name").ifBlank { "-" }}]",
                            fontSize = 11.sp,
                            color = TrilogyColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { pendingDeleteMr = rec }) { Text("Hapus", fontSize = 11.sp, color = TrilogyColors.Danger) }
                    }
                }
            }
            pendingDeleteMr?.let { rec ->
                ConfirmDeleteDialog(
                    title = "Hapus Merchant Rule?",
                    message = "Rule untuk '${rec.data.optString("match_text")}' akan dihapus.",
                    onConfirm = {
                        repo.softDelete("keuangan", "merchant_rules", rec.syncId)
                        onDataChanged("Merchant rule dihapus.")
                        pendingDeleteMr = null
                    },
                    onDismiss = { pendingDeleteMr = null }
                )
            }
        }
    }
}
