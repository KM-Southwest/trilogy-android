package com.trilogy.workspace.ui.screens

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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

private fun fmtRpP4(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "Rp ${nf.format(abs(amount))}"
}

/**
 * Fitur Poin 4–6 untuk Android (lokal dulu, BELUM di-push ke GitHub):
 * 4. Customizable Budgeting Templates (50/30/20, 70/20/10, Zero-Based)
 * 5. Insight Anomali Pengeluaran (minggu ini vs rata-rata 4 minggu terakhir)
 * 6. Quick-Add Natural Language (NLP Lokal)
 */
@Composable
fun KeuanganTemplatesNlpSection(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    NaturalLanguageQuickAddCard(repo, onDataChanged)
    NaturalSpendInsightsCard(repo, revision)
    BudgetTemplatesCard(repo, onDataChanged)
}

@Composable
private fun NaturalLanguageQuickAddCard(repo: LocalRepository, onDataChanged: (String) -> Unit) {
    var raw by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.Secondary.copy(alpha = 0.28f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Quick-Add Natural Language", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            OutlinedTextField(
                value = raw,
                onValueChange = { raw = it },
                label = { Text("Mis: makan siang 35rb bca / gaji 5jt mandiri", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val txt = raw.trim()
                    val low = txt.lowercase()
                    val m = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(jt|juta|rb|ribu|k|m)?\\b", Pattern.CASE_INSENSITIVE).matcher(low)
                    var amount = 0.0
                    var matchedTok = ""
                    if (m.find()) {
                        val num = m.group(1)?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
                        val unit = m.group(2).orEmpty().lowercase()
                        val mult = when (unit) {
                            "jt", "juta", "m" -> 1_000_000.0
                            "rb", "ribu", "k" -> 1_000.0
                            else -> 1.0
                        }
                        amount = num * mult
                        matchedTok = m.group(0).orEmpty()
                    }
                    if (amount <= 0.0) {
                        feedback = "Nominal belum terdeteksi. Contoh: 'makan siang 35rb bca'."
                        return@Button
                    }
                    val txType = if (listOf("gaji", "bonus", "terima", "masuk", "refund", "cashback").any { it in low }) "income" else "expense"
                    val accName = repo.list("keuangan", "accounts")
                        .map { it.data.optString("name", "") }
                        .firstOrNull { it.isNotBlank() && it.lowercase() in low }
                        ?: "Belum Ditentukan"
                    var itemName = txt
                    if (matchedTok.isNotEmpty()) itemName = itemName.replace(matchedTok, "", ignoreCase = true)
                    if (accName != "Belum Ditentukan") itemName = itemName.replace(accName, "", ignoreCase = true)
                    itemName = itemName.replace(Regex("\\s+"), " ").trim().ifBlank { txt }
                    val cat = suggestCategoryForItem(repo, itemName).ifBlank { if (txType == "income") "Pemasukan" else "Lainnya" }
                    val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    repo.upsertLocalEdit(
                        "keuangan", "transactions", "tx-nlp-${UUID.randomUUID().toString().take(8)}",
                        JSONObject()
                            .put("tx_type", txType)
                            .put("amount", amount)
                            .put("amount_idr", amount)
                            .put("currency", "Rp")
                            .put("item_name", itemName)
                            .put("category_name", cat)
                            .put("account_name", accName)
                            .put("notes", "Quick-Add NLP: $txt")
                            .put("occurred_at", now)
                            .put("created_at", now)
                    )
                    feedback = "Tercatat: ${if (txType == "income") "+" else "−"}${fmtRpP4(amount)} · $itemName [$cat]"
                    raw = ""
                    onDataChanged(feedback)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Catat Cepat", fontSize = 12.sp) }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 11.sp, color = TrilogyColors.Ok)
        }
    }
}

@Composable
private fun NaturalSpendInsightsCard(repo: LocalRepository, revision: Int) {
    val insights = remember(revision) {
        val today = LocalDate.now()
        val w0Start = today.minusDays(6).toString()
        val w4Start = today.minusDays(34).toString()
        val w4End = today.minusDays(7).toString()
        val curMap = mutableMapOf<String, Double>()
        val prevMap = mutableMapOf<String, Double>()

        repo.list("keuangan", "transactions")
            .filter { it.data.optString("tx_type") == "expense" }
            .forEach { rec ->
                val ymd = rec.data.optString("occurred_at", rec.updatedAt).take(10)
                val cat = rec.data.optString("category_name", "Lainnya").ifBlank { "Lainnya" }
                val amt = rec.data.optDouble("amount_idr", rec.data.optDouble("amount", 0.0))
                if (ymd >= w0Start) curMap[cat] = (curMap[cat] ?: 0.0) + amt
                else if (ymd in w4Start..w4End) prevMap[cat] = (prevMap[cat] ?: 0.0) + amt
            }

        val out = mutableListOf<String>()
        curMap.entries.sortedByDescending { it.value }.forEach { (cat, curV) ->
            val avgV = (prevMap[cat] ?: 0.0) / 4.0
            if (avgV > 0.0) {
                val pct = ((curV - avgV) / avgV * 100.0).toInt()
                if (pct >= 15) out.add("▲ Minggu ini $cat +$pct% dari rata-rata (${fmtRpP4(curV)} vs ${fmtRpP4(avgV)}).")
                else if (pct <= -20) out.add("▼ Hemat! $cat $pct% di bawah rata-rata (${fmtRpP4(curV)} vs ${fmtRpP4(avgV)}).")
            }
        }
        if (out.isEmpty()) out.add("Pengeluaran minggu ini stabil dibanding 4 minggu terakhir.")
        out.take(5)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Insight Anomali Mingguan", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            insights.forEach { ln ->
                Text("• $ln", fontSize = 11.sp, color = TrilogyColors.TextPrimary)
            }
        }
    }
}

@Composable
private fun BudgetTemplatesCard(repo: LocalRepository, onDataChanged: (String) -> Unit) {
    var selectedKey by remember { mutableStateOf("50_30_20") }
    var incomeStr by remember { mutableStateOf("5000000") }
    var feedback by remember { mutableStateOf("") }

    val templates = listOf(
        "50_30_20" to ("50/30/20" to listOf("Kebutuhan" to 0.50, "Keinginan" to 0.30, "Tabungan & Investasi" to 0.20)),
        "70_20_10" to ("70/20/10" to listOf("Kebutuhan Harian" to 0.70, "Tabungan" to 0.20, "Utang / Sosial" to 0.10)),
        "zero_based" to ("Zero-Based" to listOf("Kebutuhan Pokok" to 0.45, "Tagihan & Utang" to 0.25, "Gaya Hidup" to 0.15, "Tabungan" to 0.15)),
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Template Anggaran", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                templates.forEach { (k, pair) ->
                    FilterChip(selected = selectedKey == k, onClick = { selectedKey = k }, label = { Text(pair.first, fontSize = 10.sp) })
                }
            }
            OutlinedTextField(
                value = incomeStr,
                onValueChange = { incomeStr = it },
                label = { Text("Penghasilan Bulanan (Rp)", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val inc = incomeStr.replace(".", "").toDoubleOrNull() ?: 0.0
                    if (inc <= 0.0) {
                        feedback = "Masukkan penghasilan bulanan > 0."
                        return@Button
                    }
                    val chosen = templates.first { it.first == selectedKey }.second
                    chosen.second.forEach { (cat, ratio) ->
                        val limit = inc * ratio
                        val slug = cat.lowercase().replace(Regex("[^a-z0-9]+"), "-")
                        repo.upsertLocalEdit(
                            "keuangan", "category_budgets", "bud-tpl-$slug",
                            JSONObject().put("category_name", cat).put("monthly_limit", limit)
                        )
                    }
                    feedback = "Template ${chosen.first} diterapkan untuk ${fmtRpP4(inc)}."
                    onDataChanged(feedback)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Terapkan Template", fontSize = 12.sp) }
            if (feedback.isNotEmpty()) Text(feedback, fontSize = 11.sp, color = TrilogyColors.Ok)
        }
    }
}
