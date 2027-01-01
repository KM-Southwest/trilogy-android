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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlin.math.abs

private fun fmtRpW7(amount: Double, privacy: Boolean = false): String {
    if (privacy) return "Rp ••••••"
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (amount < 0) "−" else ""}Rp ${nf.format(abs(amount))}"
}

/**
 * Wave 7 (lokal dulu, BELUM di-push ke GitHub):
 * - Dynamic Safe-to-Spend & Paycheck-Cycle Budgeting
 * - Spending Mood Tags & Cooldown Wishlist 48 Jam
 * - Kalkulator FIRE (4% Rule) & Return Riil (Inflasi)
 * - Preset Bank Indonesia CSV (BCA/Mandiri/BRI/BNI/Jago/SeaBank)
 * - Jurnal Refleksi Keuangan Bulanan
 */
@Composable
fun KeuanganBehavioralFireSection(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean,
    onDataChanged: (String) -> Unit
) {
    SafeToSpendAndPaycheckCard(repo, revision, privacyMode)
    MoodTagsAndWishlistCard(repo, revision, privacyMode, onDataChanged)
    FireAndInflationCard(repo, revision, privacyMode)
    IndonesianBankPresetsCard()
    FinanceJournalCard(repo, revision, onDataChanged)
}

@Composable
private fun SafeToSpendAndPaycheckCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("trilogy_fin_prefs", android.content.Context.MODE_PRIVATE) }
    var payday by remember { mutableStateOf(prefs.getInt("payday_dom", 25).toString()) }
    val pdInt = payday.toIntOrNull()?.coerceIn(1, 28) ?: 25
    val cycleLabel = remember(pdInt) {
        val today = LocalDate.now()
        val start = if (today.dayOfMonth >= pdInt) today.withDayOfMonth(pdInt)
        else today.minusMonths(1).let { it.withDayOfMonth(pdInt.coerceAtMost(it.lengthOfMonth())) }
        val end = start.plusMonths(1).minusDays(1)
        "$start s/d $end"
    }
    val safeAmt = remember(revision) {
        val liq = computeLiquidBalance(repo)
        val bills = repo.list("keuangan", "recurring_rules")
            .filter { it.data.optInt("is_active", 1) == 1 && txTypeOf(it.data) == "expense" }
            .sumOf { it.data.optDouble("amount", 0.0) }
        val sf = repo.list("keuangan", "sinking_funds").sumOf { it.data.optDouble("target_idr", 0.0) / 12.0 }
        liq - bills - sf
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Safe-to-Spend & Siklus Gajian", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Text(
                "${if (safeAmt >= 0) "✓ " else "▼ "}${fmtRpW7(safeAmt, privacy)}",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (safeAmt >= 0) KeuanganOledTokens.GainSoft else KeuanganOledTokens.LossSoft,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
            OutlinedTextField(
                value = payday,
                onValueChange = {
                    payday = it
                    it.toIntOrNull()?.coerceIn(1, 28)?.let { v ->
                        prefs.edit().putInt("payday_dom", v).apply()
                    }
                },
                label = { Text("Tanggal Gajian (1–28)", fontSize = 10.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Siklus aktif: $cycleLabel", fontSize = 10.sp, color = TrilogyColors.TextMuted)
        }
    }
}

@Composable
private fun MoodTagsAndWishlistCard(repo: LocalRepository, revision: Int, privacy: Boolean, onDataChanged: (String) -> Unit) {
    val moods = listOf("Kebutuhan", "Impulsif", "Stres", "Bosan", "Bahagia")
    var selectedMood by remember { mutableStateOf("Impulsif") }
    var wishName by remember { mutableStateOf("") }
    var wishPrice by remember { mutableStateOf("") }
    val wishes = remember(revision) { repo.list("keuangan", "cooldown_wishlist") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Mood Tags & Wishlist Tunda 48 Jam", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                moods.take(4).forEach { m ->
                    FilterChip(selected = selectedMood == m, onClick = { selectedMood = m }, label = { Text(m, fontSize = 9.sp) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = wishName, onValueChange = { wishName = it }, label = { Text("Item Tunda 48j", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1.3f))
                OutlinedTextField(value = wishPrice, onValueChange = { wishPrice = it }, label = { Text("Rp", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            val ctxWl = LocalContext.current
            Button(
                onClick = {
                    val p = wishPrice.replace(".", "").toDoubleOrNull() ?: 0.0
                    if (wishName.isBlank() || p <= 0.0) {
                        Toast.makeText(ctxWl, "Isi nama item dan estimasi harga > 0.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val unlock = LocalDateTime.now().plusHours(48).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                    repo.upsertLocalEdit(
                        "keuangan", "cooldown_wishlist", "wl-${UUID.randomUUID().toString().take(8)}",
                        JSONObject().put("item_name", wishName.trim()).put("estimated_price_idr", p).put("mood", selectedMood).put("unlock_at", unlock).put("status", "Menunggu")
                    )
                    wishName = ""; wishPrice = ""
                    onDataChanged("Ditambahkan ke Wishlist Tunda 48 Jam.")
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("⏳ Tunda 48 Jam", fontSize = 12.sp) }
            wishes.take(4).forEach { rec ->
                val d = rec.data
                Text("• ${d.optString("item_name")} (${fmtRpW7(d.optDouble("estimated_price_idr", 0.0), privacy)}) — s/d ${d.optString("unlock_at")}", fontSize = 10.sp, color = TrilogyColors.TextMuted)
            }
        }
    }
}

@Composable
private fun FireAndInflationCard(repo: LocalRepository, revision: Int, privacy: Boolean) {
    var monthlyExp by remember { mutableStateOf("4000000") }
    var monthlySave by remember { mutableStateOf("3000000") }
    val exp = monthlyExp.replace(".", "").toDoubleOrNull() ?: 4_000_000.0
    val save = monthlySave.replace(".", "").toDoubleOrNull() ?: 3_000_000.0
    val fiNum = exp * 12.0 * 25.0
    val realRate = ((1.08 / 1.035) - 1.0) * 100.0
    val curPort = remember(revision) {
        repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) } +
            repo.list("keuangan", "investments").sumOf { it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0) }
    }
    var cur = curPort
    var m = 0
    val mr = (realRate / 100.0) / 12.0
    while (cur < fiNum && m < 600 && save > 0) { cur = cur * (1.0 + mr) + save; m++ }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("FIRE (4%) & Nilai Riil Inflasi", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = monthlyExp, onValueChange = { monthlyExp = it }, label = { Text("Keluar/bln", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = monthlySave, onValueChange = { monthlySave = it }, label = { Text("Tabung/bln", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Text("Target FI (25×): ${fmtRpW7(fiNum, privacy)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary, style = TextStyle(fontFeatureSettings = "tnum"))
            Text("Estimasi: ${String.format(Locale("id", "ID"), "%.1f", m / 12.0)} tahun (return riil ~${String.format(Locale("id", "ID"), "%.2f", realRate)}%/thn)", fontSize = 11.sp, color = KeuanganOledTokens.GainSoft)
        }
    }
}

@Composable
private fun IndonesianBankPresetsCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Preset Mutasi Bank Indonesia", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Text("BCA • Mandiri • BRI • BNI • Jago • SeaBank", fontSize = 11.sp, color = TrilogyColors.TextMuted)
        }
    }
}

@Composable
private fun FinanceJournalCard(repo: LocalRepository, revision: Int, onDataChanged: (String) -> Unit) {
    val ym = remember { LocalDate.now().toString().take(7) }
    val existing = remember(revision, ym) {
        repo.list("keuangan", "finance_journals").firstOrNull { it.data.optString("month_ym") == ym }?.data
    }
    var best by remember(existing) { mutableStateOf(existing?.optString("best_purchase", "").orEmpty()) }
    var leak by remember(existing) { mutableStateOf(existing?.optString("leak_to_cut", "").orEmpty()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Jurnal Refleksi ($ym)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            OutlinedTextField(value = best, onValueChange = { best = it }, label = { Text("Pembelian terbaik bulan ini", fontSize = 10.sp) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = leak, onValueChange = { leak = it }, label = { Text("Kebocoran yang bisa dipangkas", fontSize = 10.sp) }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = {
                repo.upsertLocalEdit(
                    "keuangan", "finance_journals", "jr-$ym",
                    JSONObject().put("month_ym", ym).put("best_purchase", best.trim()).put("leak_to_cut", leak.trim())
                )
                onDataChanged("Jurnal refleksi bulan $ym tersimpan.")
            }) { Text("Simpan Jurnal", fontSize = 11.sp) }
        }
    }
}
