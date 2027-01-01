package com.trilogy.workspace.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.trilogy.workspace.notification.FinanceNotificationListener
import com.trilogy.workspace.ui.theme.TrilogyColors
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private fun fmtRpExtra(amount: Double): String {
    val safe = if (amount.isFinite()) amount else 0.0
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (safe < 0) "-" else ""}Rp ${nf.format(abs(safe))}"
}

/**
 * Tab Fitur Lanjutan Keuangan Android:
 * - Portofolio Investasi
 * - Sinkronisasi Kurs Live (FxRateFetcher)
 * - Rekonsiliasi Saldo & Deteksi Duplikat
 * - Strategi Pelunasan Hutang (Snowball / Avalanche)
 * - Draft Notifikasi Transaksi Lokal (NotificationListenerService)
 */
@Composable
fun KeuanganToolsTab(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InvestmentsPortfolioCard(repo, revision, onDataChanged)
        FxLiveSyncCard(repo)
        DebtPayoffStrategyCard(repo, revision)
        ReconcileAndDuplicatesCard(repo, revision, onDataChanged)
        NotificationDraftsCard(repo, revision, onDataChanged)
    }
}

@Composable
fun InvestmentsPortfolioCard(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var assetType by remember { mutableStateOf("Saham") }
    var qty by remember { mutableStateOf("1") }
    var avgPrice by remember { mutableStateOf("") }
    var curPrice by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    val ctx = LocalContext.current
    val types = listOf("Saham", "Reksadana", "Kripto", "Emas", "Deposito")

    val items = remember(revision) { repo.list("keuangan", "investments") }
    val totalCost = items.sumOf {
        it.data.optDouble("quantity", 1.0) * it.data.optDouble("avg_buy_price", 0.0)
    }
    val totalMarket = items.sumOf {
        it.data.optDouble("quantity", 1.0) * it.data.optDouble("current_price", 0.0)
    }
    val totalGain = totalMarket - totalCost
    val gainPct = if (totalCost > 0.0) (totalGain / totalCost * 100.0) else 0.0

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Portofolio Investasi", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Nilai Pasar", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(
                        fmtRpExtra(totalMarket),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TrilogyColors.TextPrimary,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Unrealized Gain/Loss", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(
                        "${if (totalGain >= 0) "+" else ""}${fmtRpExtra(totalGain)} (${gainPct.toInt()}%)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (totalGain >= 0) TrilogyColors.Ok else TrilogyColors.Danger,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                types.take(4).forEach { t ->
                    FilterChip(
                        selected = assetType == t,
                        onClick = { assetType = t },
                        label = { Text(t, fontSize = 10.sp) }
                    )
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nama Aset (mis. BBCA, Emas, BTC)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = qty,
                    onValueChange = { qty = it },
                    label = { Text("Unit", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(0.7f)
                )
                OutlinedTextField(
                    value = avgPrice,
                    onValueChange = { avgPrice = it },
                    label = { Text("Harga Beli", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = curPrice,
                    onValueChange = { curPrice = it },
                    label = { Text("Harga Kini", fontSize = 10.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = {
                    val nm = name.trim()
                    if (nm.isEmpty()) {
                        Toast.makeText(ctx, "Nama aset investasi wajib diisi.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    val obj = JSONObject()
                        .put("name", nm)
                        .put("asset_type", assetType)
                        .put("quantity", qty.toDoubleOrNull() ?: 1.0)
                        .put("avg_buy_price", avgPrice.toDoubleOrNull() ?: 0.0)
                        .put("current_price", curPrice.toDoubleOrNull() ?: 0.0)
                        .put("currency", "Rp")
                        .put("updated_at", now)
                        .put("created_at", now)
                    repo.upsertLocalEdit("keuangan", "investments", "inv-${UUID.randomUUID().toString().take(8)}", obj)
                    name = ""; avgPrice = ""; curPrice = ""
                    onDataChanged("Aset investasi '$nm' ditambahkan.")
                },
                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("+ Tambah Aset Investasi", fontSize = 12.sp)
            }
            if (items.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                items.forEach { rec ->
                    val d = rec.data
                    val q = d.optDouble("quantity", 1.0)
                    val mkt = q * d.optDouble("current_price", 0.0)
                    val g = mkt - (q * d.optDouble("avg_buy_price", 0.0))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${d.optString("name")} (${d.optString("asset_type")})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                            Text(
                                "${fmtRpExtra(mkt)} · ${if (g >= 0) "+" else ""}${fmtRpExtra(g)}",
                                fontSize = 11.sp,
                                color = if (g >= 0) TrilogyColors.Ok else TrilogyColors.Danger,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        TextButton(onClick = { pendingDelete = rec }) {
                            Text("Hapus", fontSize = 11.sp, color = TrilogyColors.Danger)
                        }
                    }
                }
            }
        }
    }
    pendingDelete?.let { rec ->
        ConfirmDeleteDialog(
            title = "Hapus Aset Investasi?",
            message = "Aset '${rec.data.optString("name")}' akan dihapus dari portofolio.",
            onConfirm = {
                repo.softDelete("keuangan", "investments", rec.syncId)
                onDataChanged("Aset '${rec.data.optString("name")}' dihapus.")
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null }
        )
    }
}

@Composable
fun FxLiveSyncCard(repo: LocalRepository? = null) {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Ketuk untuk ambil kurs live USD/EUR/SGD/JPY/MYR ke IDR.") }
    var rates by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var loading by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Kurs Live ke Rupiah", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                OutlinedButton(
                    enabled = !loading,
                    onClick = {
                        loading = true
                        status = "Mengambil kurs live..."
                        scope.launch {
                            val res = FxRateFetcher.fetchRatesToIdr()
                            loading = false
                            res.onSuccess { map ->
                                rates = map
                                if (repo != null) {
                                    map.forEach { (code, v) ->
                                        repo.upsertLocalEdit(
                                            "keuangan", "currencies", "cur-$code",
                                            JSONObject().put("code", code).put("rate_to_idr", v)
                                        )
                                    }
                                }
                                status = "Kurs live berhasil diperbarui & disimpan."
                            }.onFailure { err ->
                                status = "Gagal memuat kurs: ${err.message}"
                            }
                        }
                    }
                ) {
                    Text(if (loading) "Memuat..." else "Sync Kurs", fontSize = 11.sp)
                }
            }
            Text(status, fontSize = 11.sp, color = TrilogyColors.TextMuted)
            rates.filterKeys { it != "Rp" }.forEach { (code, valIdr) ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("1 $code", fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                    Text(
                        fmtRpExtra(valIdr),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TrilogyColors.Ok,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@Composable
fun DebtPayoffStrategyCard(repo: LocalRepository, revision: Int) {
    var mode by remember { mutableStateOf("snowball") } // snowball | avalanche
    val activeDebts = remember(revision) {
        repo.list("keuangan", "debts").filter {
            it.data.optString("status", "Aktif") != "Lunas"
        }
    }
    val ordered = remember(activeDebts, mode) {
        if (mode == "snowball") {
            activeDebts.sortedBy { debtRemainingOf(it.data) }
        } else {
            activeDebts.sortedByDescending {
                it.data.optDouble("interest_rate", 0.0)
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Strategi Pelunasan Hutang", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == "snowball", onClick = { mode = "snowball" }, label = { Text("Snowball (Terkecil)") })
                FilterChip(selected = mode == "avalanche", onClick = { mode = "avalanche" }, label = { Text("Avalanche (Bunga Tertinggi)") })
            }
            if (ordered.isEmpty()) {
                Text("Tidak ada hutang aktif. Mantap!", fontSize = 11.sp, color = TrilogyColors.Ok)
            } else {
                ordered.forEachIndexed { idx, rec ->
                    val d = rec.data
                    val rem = debtRemainingOf(d)
                    val rate = d.optDouble("interest_rate", 0.0)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "${idx + 1}. ${d.optString("source_name", d.optString("name", "Hutang"))}",
                            fontSize = 12.sp,
                            color = TrilogyColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${fmtRpExtra(rem)} · ${rate}%",
                            fontSize = 11.sp,
                            color = TrilogyColors.Warn,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReconcileAndDuplicatesCard(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    val txs = remember(revision) { repo.list("keuangan", "transactions") }
    val dupes = remember(txs) {
        val seen = mutableMapOf<String, String>()
        val found = mutableListOf<com.trilogy.workspace.data.LocalRecord>()
        txs.forEach { rec ->
            val d = rec.data
            val key = "${txTypeOf(d)}|${d.optDouble("amount", 0.0).toLong()}|${d.optString("item_name").trim().lowercase()}|${d.optString("occurred_at").take(10)}"
            if (seen.containsKey(key)) found.add(rec) else seen[key] = rec.syncId
        }
        found
    }

    var pendingDeleteDup by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Deteksi Transaksi Duplikat", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Text(
                if (dupes.isEmpty()) "Bersih! Tidak ada kandidat transaksi ganda."
                else "Ditemukan ${dupes.size} kandidat transaksi ganda (tipe, nominal, item & tanggal sama).",
                fontSize = 11.sp,
                color = if (dupes.isEmpty()) TrilogyColors.Ok else TrilogyColors.Warn
            )
            dupes.take(8).forEach { rec ->
                val d = rec.data
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.optString("item_name", d.optString("category_name", "Transaksi")), fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                        Text(
                            "${fmtRpExtra(d.optDouble("amount_idr", d.optDouble("amount", 0.0)))} · ${d.optString("occurred_at").take(10)}",
                            fontSize = 10.sp,
                            color = TrilogyColors.TextMuted,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                    TextButton(onClick = { pendingDeleteDup = rec }) {
                        Text("Hapus", fontSize = 11.sp, color = TrilogyColors.Danger)
                    }
                }
            }
        }
    }
    pendingDeleteDup?.let { rec ->
        ConfirmDeleteDialog(
            title = "Hapus Kandidat Duplikat?",
            message = "Transaksi '${rec.data.optString("item_name", "ini")}' akan dihapus.",
            onConfirm = {
                repo.softDelete("keuangan", "transactions", rec.syncId)
                onDataChanged("Kandidat transaksi duplikat dihapus.")
                pendingDeleteDup = null
            },
            onDismiss = { pendingDeleteDup = null }
        )
    }
}

@Composable
fun NotificationDraftsCard(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    val context = LocalContext.current
    var drafts by remember(revision) { mutableStateOf(FinanceNotificationListener.loadDrafts(context)) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Deteksi Notifikasi Lokal", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }) {
                    Text("Izin Akses", fontSize = 10.sp)
                }
            }
            Text(
                "Opsional & 100% lokal: menangkap draft transaksi dari notifikasi m-banking/e-wallet.",
                fontSize = 10.sp,
                color = TrilogyColors.TextMuted
            )
            if (drafts.isEmpty()) {
                Text("Belum ada draft notifikasi baru.", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            } else {
                drafts.take(5).forEach { dr ->
                    val id = dr.optString("id")
                    val amt = dr.optDouble("amount", 0.0)
                    val tp = dr.optString("tx_type", "expense")
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dr.optString("title"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                            Text(
                                "${if (tp == "income") "+" else "-"}${fmtRpExtra(amt)} · ${dr.optString("detected_at").take(16)}",
                                fontSize = 10.sp,
                                color = if (tp == "income") TrilogyColors.Ok else TrilogyColors.Danger,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        TextButton(onClick = {
                            val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            repo.upsertLocalEdit(
                                "keuangan", "transactions", "tx-nf-${UUID.randomUUID().toString().take(8)}",
                                JSONObject()
                                    .put("tx_type", tp)
                                    .put("amount", amt)
                                    .put("amount_idr", amt)
                                    .put("currency", "Rp")
                                    .put("item_name", dr.optString("title"))
                                    .put("notes", dr.optString("text"))
                                    .put("account_name", "Belum Ditentukan")
                                    .put("occurred_at", now)
                                    .put("created_at", now)
                            )
                            FinanceNotificationListener.removeDraft(context, id)
                            drafts = FinanceNotificationListener.loadDrafts(context)
                            onDataChanged("Draft notifikasi dicatat ke Riwayat.")
                        }) {
                            Text("Catat", fontSize = 11.sp, color = TrilogyColors.Ok)
                        }
                    }
                }
            }
        }
    }
}
