package com.trilogy.workspace.ui.screens

import android.widget.Toast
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private fun fmtRpW6(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (amount < 0) "−" else ""}Rp ${nf.format(abs(amount))}"
}

/**
 * Fitur Wave 6 (A1–A5) untuk Android (lokal dulu, BELUM di-push ke GitHub):
 * A1. Catatan Lampiran Bukti Bayar / Struk
 * A2. Manajemen Penuh Recurring Rules (Tambah / Pause / Lewati / Hapus)
 * A3. Grafik Tren Kekayaan (Net Worth) 6–12 Bulan
 * A4. Challenge No-Spend Day
 * A5. Backup Snapshot Lokal & One-Click Rollback
 */
@Composable
fun KeuanganWave6Section(
    repo: LocalRepository,
    revision: Int,
    privacyMode: Boolean = false,
    onDataChanged: (String) -> Unit
) {
    NetWorthTrend6to12mCard(repo, revision, privacyMode)
    ReceiptAttachmentsCard(repo, revision, onDataChanged)
    LocalBackupSnapshotCard(repo, onDataChanged)
}

@Composable
private fun NetWorthTrend6to12mCard(repo: LocalRepository, revision: Int, privacyMode: Boolean = false) {
    var monthsCount by remember { mutableIntStateOf(6) }
    val series = remember(revision, monthsCount) {
        val today = LocalDate.now()
        val keys = (0 until monthsCount).map { today.minusMonths((monthsCount - 1 - it).toLong()).toString().take(7) }
        val deltaMap = mutableMapOf<String, Double>()
        repo.list("keuangan", "transactions").forEach { rec ->
            val ym = rec.data.optString("occurred_at", rec.updatedAt).take(7)
            val amt = rec.data.optDouble("amount_idr", rec.data.optDouble("amount", 0.0))
            val delta = when (txTypeOf(rec.data)) {
                "income" -> amt
                "expense" -> -amt
                else -> 0.0
            }
            deltaMap[ym] = (deltaMap[ym] ?: 0.0) + delta
        }
        var cur = repo.list("keuangan", "accounts").sumOf { it.data.optDouble("initial_balance", 0.0) } +
            repo.list("keuangan", "investments").sumOf { it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0) }
        val deltas = keys.map { deltaMap[it] ?: 0.0 }
        var running = cur - deltas.sum()
        keys.zip(deltas).map { (k, d) -> running += d; k to running }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Tren Kekayaan (Net Worth)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = monthsCount == 6, onClick = { monthsCount = 6 }, label = { Text("6 Bln", fontSize = 10.sp) })
                    FilterChip(selected = monthsCount == 12, onClick = { monthsCount = 12 }, label = { Text("12 Bln", fontSize = 10.sp) })
                }
            }
            Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
                val pts = series.map { it.second }
                if (pts.size < 2) return@Canvas
                val minV = pts.minOrNull() ?: 0.0
                val maxV = pts.maxOrNull() ?: 1.0
                val range = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
                val stepX = size.width / (pts.size - 1).coerceAtLeast(1)
                val path = Path()
                pts.forEachIndexed { idx, v ->
                    val x = idx * stepX
                    val y = size.height - (((v - minV) / range) * (size.height - 12f) + 6f).toFloat()
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path = path, color = KeuanganOledTokens.GainSoft, style = Stroke(width = 3.5f, cap = StrokeCap.Round))
                val lastX = (pts.size - 1) * stepX
                val lastY = size.height - (((pts.last() - minV) / range) * (size.height - 12f) + 6f).toFloat()
                drawCircle(color = TrilogyColors.Secondary, radius = 5f, center = Offset(lastX, lastY))
            }
            Text(
                "${series.firstOrNull()?.first ?: ""} → ${series.lastOrNull()?.first ?: ""} (${if (privacyMode) "Rp ••••••" else fmtRpW6(series.lastOrNull()?.second ?: 0.0)})",
                fontSize = 11.sp,
                color = TrilogyColors.TextMuted,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
fun RecurringRulesManagerCard(repo: LocalRepository, revision: Int, privacyMode: Boolean = false, onDataChanged: (String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var amtStr by remember { mutableStateOf("") }
    val rules = remember(revision) { repo.list("keuangan", "recurring_rules") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Manajemen Transaksi Berulang", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Judul (mis: Kos/Internet)", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1.3f))
                OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Rp", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            val ctxRr = LocalContext.current
            var pendingDeleteRr by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
            Button(
                onClick = {
                    val amt = amtStr.replace(".", "").toDoubleOrNull() ?: 0.0
                    if (title.isBlank() || amt <= 0.0) {
                        Toast.makeText(ctxRr, "Isi judul jadwal dan nominal > 0.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    repo.upsertLocalEdit(
                        "keuangan", "recurring_rules", "rr-${UUID.randomUUID().toString().take(8)}",
                        JSONObject().put("name", title.trim()).put("tx_type", "expense").put("amount", amt).put("is_active", 1)
                    )
                    title = ""; amtStr = ""
                    onDataChanged("Jadwal transaksi berulang ditambahkan.")
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("+ Tambah Jadwal Bulanan", fontSize = 12.sp) }

            rules.forEach { rec ->
                val d = rec.data
                val active = d.optInt("is_active", 1) == 1
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.optString("name", d.optString("title", "Rutin")), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                        Text("${if (privacyMode) "Rp ••••••" else fmtRpW6(d.optDouble("amount", 0.0))} · ${if (active) "Aktif" else "Dijeda"}", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    }
                    TextButton(onClick = {
                        val nextYm = LocalDate.now().toString().take(7)
                        repo.upsertLocalEdit("keuangan", "recurring_rules", rec.syncId, JSONObject(d.toString()).put("last_run_month", nextYm))
                        onDataChanged("Periode bulan ini dilewati.")
                    }) { Text("Skip", fontSize = 10.sp) }
                    TextButton(onClick = {
                        repo.upsertLocalEdit("keuangan", "recurring_rules", rec.syncId, JSONObject(d.toString()).put("is_active", if (active) 0 else 1))
                        onDataChanged(if (active) "Jadwal dijeda." else "Jadwal diaktifkan.")
                    }) { Text(if (active) "Pause" else "Aktif", fontSize = 10.sp) }
                    TextButton(onClick = { pendingDeleteRr = rec }) { Text("Hapus", fontSize = 10.sp, color = KeuanganOledTokens.LossSoft) }
                }
            }
            pendingDeleteRr?.let { rec ->
                ConfirmDeleteDialog(
                    title = "Hapus Jadwal Rutin?",
                    message = "Jadwal '${rec.data.optString("name", rec.data.optString("title", "Rutin"))}' akan dihapus.",
                    onConfirm = {
                        repo.softDelete("keuangan", "recurring_rules", rec.syncId)
                        onDataChanged("Jadwal dihapus.")
                        pendingDeleteRr = null
                    },
                    onDismiss = { pendingDeleteRr = null }
                )
            }
        }
    }
}

@Composable
fun NoSpendDayChallengeCard(repo: LocalRepository, revision: Int) {
    val today = remember { LocalDate.now() }
    val ym = remember { today.toString().take(7) }
    val target = 8
    val noSpendCount = remember(revision, ym) {
        val spendDays = repo.list("keuangan", "transactions")
            .filter { txTypeOf(it.data) == "expense" && it.data.optString("occurred_at").startsWith(ym) }
            .map { it.data.optString("occurred_at").take(10) }
            .toSet()
        (1..today.dayOfMonth).count { day ->
            val ds = "$ym-${day.toString().padStart(2, '0')}"
            ds !in spendDays
        }
    }
    val prog = (noSpendCount.toFloat() / target).coerceIn(0f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("No-Spend Day Challenge ($ym)", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Text("$noSpendCount / $target hari tanpa pengeluaran", fontSize = 12.sp, color = KeuanganOledTokens.GainSoft, style = TextStyle(fontFeatureSettings = "tnum"))
            LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth(), color = KeuanganOledTokens.GainSoft, trackColor = KeuanganOledTokens.InnerSurface)
        }
    }
}

@Composable
private fun ReceiptAttachmentsCard(repo: LocalRepository, revision: Int, onDataChanged: (String) -> Unit) {
    var label by remember { mutableStateOf("") }
    var ref by remember { mutableStateOf("") }
    val items = remember(revision) { repo.list("keuangan", "receipt_attachments") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Galeri Bukti Bayar / Struk", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Label Struk", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("Link / Nama File", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedButton(onClick = {
                if (label.isBlank() && ref.isBlank()) return@OutlinedButton
                val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                repo.upsertLocalEdit(
                    "keuangan", "receipt_attachments", "rcpt-${UUID.randomUUID().toString().take(8)}",
                    JSONObject().put("label", label.trim().ifBlank { "Struk" }).put("file_path", ref.trim()).put("created_at", now)
                )
                label = ""; ref = ""
                onDataChanged("Referensi bukti bayar disimpan.")
            }) { Text("+ Simpan Bukti", fontSize = 11.sp) }
            items.take(5).forEach { rec ->
                Text("• ${rec.data.optString("label")} — ${rec.data.optString("file_path")}", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            }
        }
    }
}

@Composable
private fun LocalBackupSnapshotCard(repo: LocalRepository, onDataChanged: (String) -> Unit) {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("Buat snapshot JSON lokal untuk rollback cepat.") }
    val snapFile = remember { File(context.filesDir, "keuangan_snapshot_latest.json") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
        border = BorderStroke(1.dp, KeuanganOledTokens.Border),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Backup Snapshot & Rollback", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        snapFile.writeText(repo.exportJsonString(), Charsets.UTF_8)
                        msg = "✓ Snapshot tersimpan (${snapFile.length() / 1024} KB)."
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
                ) { Text("Buat Snapshot", fontSize = 11.sp) }
                OutlinedButton(onClick = {
                    if (!snapFile.exists()) { msg = "Belum ada snapshot lokal."; return@OutlinedButton }
                    val count = repo.importJsonString(snapFile.readText(Charsets.UTF_8))
                    msg = "✓ Rollback berhasil ($count record)."
                    onDataChanged(msg)
                }) { Text("Rollback", fontSize = 11.sp) }
            }
            Text(msg, fontSize = 11.sp, color = TrilogyColors.TextMuted)
        }
    }
}
