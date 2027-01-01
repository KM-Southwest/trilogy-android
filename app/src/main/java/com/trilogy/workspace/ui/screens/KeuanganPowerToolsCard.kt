package com.trilogy.workspace.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.material3.Switch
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
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private fun fmtRpA5(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (amount < 0) "−" else ""}Rp ${nf.format(abs(amount))}"
}

/**
 * Fitur A1–A5 untuk Android (lokal dulu, BELUM di-push ke GitHub):
 * A1. Proyeksi Arus Kas 30 Hari
 * A2. Sinking Funds & Kalkulator Zakat Mal / THR
 * A3. Split Bill Proporsional (+ PPN / Ongkir)
 * A4. Biometric Lock Khusus Keuangan (androidx.biometric.BiometricPrompt)
 * A5. Pelacak Garansi & Penyusutan Aset
 */
@Composable
fun KeuanganPowerToolsSection(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean = false,
    onDataChanged: (String) -> Unit
) {
    CashflowProjectionCard(repo, revision, privacyMode)
    SinkingFundsZakatThrCard(repo, revision, privacyMode, onDataChanged)
    ProportionalSplitBillCard()
    BiometricFinanceLockCard()
    WarrantyAssetsCard(repo, revision, onDataChanged)
}

@Composable
fun RecentSwipeableTransactionsCard(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean = false,
    onDataChanged: (String) -> Unit
) {
    val recent = remember(revision) {
        repo.list("keuangan", "transactions")
            .sortedByDescending { it.data.optString("occurred_at", it.updatedAt) }
            .take(5)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Aksi Cepat Riwayat (Usap Kiri/Kanan)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            if (recent.isEmpty()) {
                EmptyStateActionCard(
                    title = "Belum Ada Transaksi",
                    subtitle = "Mulai catat transaksi pertamamu agar sparkline & analisis aktif.",
                    actionLabel = "+ Tambah Contoh",
                    onAction = { onDataChanged("Gunakan tombol + Catat di atas untuk transaksi pertama.") }
                )
            } else {
                recent.forEach { rec ->
                    SwipeableTxRowCard(
                        rec = rec,
                        privacyMode = privacyMode,
                        onDelete = {
                            repo.softDelete("keuangan", "transactions", rec.syncId)
                            onDataChanged("Transaksi dihapus.")
                        },
                        onDuplicateToday = {
                            val now = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            val copy = JSONObject(rec.data.toString()).put("occurred_at", now).put("created_at", now)
                            repo.upsertLocalEdit("keuangan", "transactions", "tx-dup-${UUID.randomUUID().toString().take(8)}", copy)
                            onDataChanged("Transaksi diduplikat ke hari ini.")
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CashflowProjectionCard(repo: LocalRepository, revision: Int, privacyMode: Boolean = false) {
    val proj = remember(revision) {
        var bal = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) }
        repo.list("keuangan", "transactions").forEach { r ->
            val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            when (txTypeOf(r.data)) {
                "income" -> bal += amt
                "expense" -> bal -= amt
            }
        }
        val upcoming = repo.list("keuangan", "recurring_rules")
            .sumOf { r ->
                val a = r.data.optDouble("amount", 0.0)
                if (txTypeOf(r.data) == "income") a else -a
            }
        val projected = bal + upcoming
        Triple(bal, upcoming, projected)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Proyeksi Arus Kas 30 Hari", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Saldo Saat Ini", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                Text(if (privacyMode) "Rp ••••••" else fmtRpA5(proj.first), fontSize = 11.sp, color = TrilogyColors.TextPrimary, style = TextStyle(fontFeatureSettings = "tnum"))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Jadwal Rutin 30 Hr", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                Text(
                    "${if (proj.second >= 0) "+" else ""}${fmtRpA5(proj.second)}",
                    fontSize = 11.sp,
                    color = if (proj.second >= 0) KeuanganOledTokens.GainSoft else KeuanganOledTokens.LossSoft,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Proyeksi Akhir", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                Text(
                    "${if (proj.third < 0) "▼ DEFISIT " else "▲ "}${fmtRpA5(proj.third)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (proj.third >= 0) KeuanganOledTokens.GainSoft else KeuanganOledTokens.LossSoft,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }
    }
}

@Composable
fun SinkingFundsZakatThrCard(repo: LocalRepository, revision: Int, privacyMode: Boolean = false, onDataChanged: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    var thrInput by remember { mutableStateOf("5000000") }
    var calcMsg by remember { mutableStateOf("") }
    val items = remember(revision) { repo.list("keuangan", "sinking_funds") }

    val ctx = LocalContext.current
    var pendingDeleteSf by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Sinking Funds, Zakat & THR", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Pos tahunan (mis: Qurban/Pajak)", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target Rp", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = due, onValueChange = { due = it }, label = { Text("YYYY-MM-DD", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Button(
                onClick = {
                    val t = target.replace(".", "").toDoubleOrNull() ?: 0.0
                    if (name.isBlank() || t <= 0.0) {
                        Toast.makeText(ctx, "Isi nama pos dan target nominal > 0.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    repo.upsertLocalEdit(
                        "keuangan", "sinking_funds", "sf-${UUID.randomUUID().toString().take(8)}",
                        JSONObject().put("name", name.trim()).put("target_idr", t).put("due_date", due.trim())
                    )
                    name = ""; target = ""; due = ""
                    onDataChanged("Sinking fund ditambahkan.")
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Tambah Sinking Fund", fontSize = 12.sp) }

            items.forEach { rec ->
                val d = rec.data
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${d.optString("name")} · ${if (privacyMode) "Rp ••••••" else fmtRpA5(d.optDouble("target_idr", 0.0))}", fontSize = 11.sp, color = TrilogyColors.TextPrimary, modifier = Modifier.weight(1f), style = TextStyle(fontFeatureSettings = "tnum"))
                    TextButton(onClick = { pendingDeleteSf = rec }) { Text("Hapus", fontSize = 10.sp, color = KeuanganOledTokens.LossSoft) }
                }
            }
            pendingDeleteSf?.let { rec ->
                ConfirmDeleteDialog(
                    title = "Hapus Sinking Fund?",
                    message = "Pos '${rec.data.optString("name")}' akan dihapus.",
                    onConfirm = {
                        repo.softDelete("keuangan", "sinking_funds", rec.syncId)
                        onDataChanged("Sinking fund dihapus.")
                        pendingDeleteSf = null
                    },
                    onDismiss = { pendingDeleteSf = null }
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = thrInput, onValueChange = { thrInput = it }, label = { Text("THR Rp", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    val v = thrInput.replace(".", "").toDoubleOrNull() ?: 0.0
                    calcMsg = "THR: Zakat ${fmtRpA5(v * 0.10)} · Utang ${fmtRpA5(v * 0.20)} · Darurat ${fmtRpA5(v * 0.20)} · Invest ${fmtRpA5(v * 0.25)}"
                }) { Text("Alokasi", fontSize = 10.sp) }
            }
            OutlinedButton(onClick = {
                var liq = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) }
                repo.list("keuangan", "transactions").forEach { r ->
                    val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                    when (txTypeOf(r.data)) {
                        "income" -> liq += amt
                        "expense" -> liq -= amt
                    }
                }
                val inv = repo.list("keuangan", "investments").sumOf {
                    it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0)
                }
                val recv = repo.list("keuangan", "receivables")
                    .filter { it.data.optString("status", "Aktif") != "Lunas" }
                    .sumOf { recvRemainingOf(it.data) }
                val debt = repo.list("keuangan", "debts")
                    .filter { it.data.optString("status", "Aktif") != "Lunas" }
                    .sumOf { debtRemainingOf(it.data) }
                val netWealth = (liq + inv + recv - debt).coerceAtLeast(0.0)
                val nisab = 85.0 * 1_500_000.0
                calcMsg = if (netWealth >= nisab) {
                    "Zakat Mal 2,5% (${fmtRpA5(netWealth)}): ${fmtRpA5(netWealth * 0.025)}"
                } else {
                    "Harta bersih ${fmtRpA5(netWealth)} — belum mencapai nisab (85g emas ≈ ${fmtRpA5(nisab)})."
                }
            }) { Text("Hitung Zakat Mal (2,5%)", fontSize = 10.sp) }
            if (calcMsg.isNotEmpty()) Text(calcMsg, fontSize = 11.sp, color = KeuanganOledTokens.GainSoft)
        }
    }
}

@Composable
private fun ProportionalSplitBillCard() {
    var rawPairs by remember { mutableStateOf("") }
    var feeStr by remember { mutableStateOf("0") }
    var result by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Split Bill Proporsional (+ PPN/Ongkir)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            OutlinedTextField(value = rawPairs, onValueChange = { rawPairs = it }, label = { Text("Saya:120000, Budi:80000", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = feeStr, onValueChange = { feeStr = it }, label = { Text("PPN / Service / Ongkir (Rp)", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    val map = linkedMapOf<String, Double>()
                    rawPairs.split(",").forEach { seg ->
                        val parts = seg.split(":")
                        if (parts.size == 2) {
                            val v = parts[1].trim().replace(".", "").toDoubleOrNull() ?: 0.0
                            if (v > 0) map[parts[0].trim()] = v
                        }
                    }
                    val sub = map.values.sum()
                    val fee = feeStr.replace(".", "").toDoubleOrNull() ?: 0.0
                    if (sub <= 0.0) { result = "Format: Nama:Nominal, Nama2:Nominal2"; return@Button }
                    result = map.entries.joinToString("\n") { (n, v) ->
                        val partFee = fee * (v / sub)
                        "$n: ${fmtRpA5(v + partFee)} (fee ${fmtRpA5(partFee)})"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Hitung Proporsional", fontSize = 12.sp) }
            if (result.isNotEmpty()) Text(result, fontSize = 11.sp, color = TrilogyColors.TextPrimary, style = TextStyle(fontFeatureSettings = "tnum"))
        }
    }
}

@Composable
private fun BiometricFinanceLockCard() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("trilogy_fin_prefs", Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("bio_lock_enabled", false)) }
    var status by remember { mutableStateOf("Kunci khusus modul Keuangan dengan BiometricPrompt.") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Kunci Biometrik Keuangan", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                Switch(checked = enabled, onCheckedChange = { want ->
                    enabled = want
                    prefs.edit().putBoolean("bio_lock_enabled", want).apply()
                    status = if (want) "Kunci biometrik aktif." else "Kunci biometrik nonaktif."
                })
            }
            Text(status, fontSize = 11.sp, color = TrilogyColors.TextMuted)
            OutlinedButton(onClick = {
                val act = context as? FragmentActivity
                if (act == null) { status = "Biometrik membutuhkan FragmentActivity."; return@OutlinedButton }
                val bm = BiometricManager.from(context)
                if (bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) != BiometricManager.BIOMETRIC_SUCCESS) {
                    status = "Perangkat belum mengatur sidik jari/PIN layar."
                    return@OutlinedButton
                }
                val prompt = BiometricPrompt(
                    act,
                    ContextCompat.getMainExecutor(context),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                            status = "✓ Verifikasi biometrik berhasil."
                        }
                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                            status = "Dibatalkan: $errString"
                        }
                    }
                )
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Buka Rise with Purpose")
                        .setSubtitle("Verifikasi identitas untuk akses data keuangan")
                        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                        .build()
                )
            }) { Text("Uji Kunci Biometrik", fontSize = 11.sp) }
        }
    }
}

@Composable
private fun WarrantyAssetsCard(repo: LocalRepository, revision: Int, onDataChanged: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var until by remember { mutableStateOf("") }
    var buyStr by remember { mutableStateOf("") }
    var curStr by remember { mutableStateOf("") }
    val items = remember(revision) { repo.list("keuangan", "warranties") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Pelacak Garansi & Penyusutan", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Barang", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = until, onValueChange = { until = it }, label = { Text("Garansi s/d", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = buyStr, onValueChange = { buyStr = it }, label = { Text("Harga Beli", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = curStr, onValueChange = { curStr = it }, label = { Text("Nilai Kini", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            val ctxWr = LocalContext.current
            var pendingDeleteWr by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
            Button(
                onClick = {
                    if (name.isBlank()) {
                        Toast.makeText(ctxWr, "Nama barang wajib diisi.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val b = buyStr.replace(".", "").toDoubleOrNull() ?: 0.0
                    val c = curStr.replace(".", "").toDoubleOrNull() ?: b
                    repo.upsertLocalEdit(
                        "keuangan", "warranties", "wr-${UUID.randomUUID().toString().take(8)}",
                        JSONObject().put("item_name", name.trim()).put("warranty_until", until.trim()).put("purchase_price", b).put("current_value", c)
                    )
                    name = ""; until = ""; buyStr = ""; curStr = ""
                    onDataChanged("Catatan garansi disimpan.")
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Simpan Aset / Garansi", fontSize = 12.sp) }

            items.forEach { rec ->
                val d = rec.data
                val wu = d.optString("warranty_until", "")
                val daysLeft = runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(wu)) }.getOrNull()
                val dep = d.optDouble("purchase_price", 0.0) - d.optDouble("current_value", 0.0)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.optString("item_name"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                        Text(
                            "${if (daysLeft != null) "${daysLeft} hr garansi" else wu} · Susut ${fmtRpA5(dep)}",
                            fontSize = 10.sp,
                            color = TrilogyColors.TextMuted,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    TextButton(onClick = { pendingDeleteWr = rec }) { Text("Hapus", fontSize = 10.sp, color = KeuanganOledTokens.LossSoft) }
                }
            }
            pendingDeleteWr?.let { rec ->
                ConfirmDeleteDialog(
                    title = "Hapus Catatan Garansi?",
                    message = "Barang '${rec.data.optString("item_name")}' akan dihapus.",
                    onConfirm = {
                        repo.softDelete("keuangan", "warranties", rec.syncId)
                        onDataChanged("Catatan garansi dihapus.")
                        pendingDeleteWr = null
                    },
                    onDismiss = { pendingDeleteWr = null }
                )
            }
        }
    }
}
