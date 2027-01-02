package com.trilogy.workspace.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.alarm.AlarmHelper
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.data.TrilogySyncBridge
import com.trilogy.workspace.ui.theme.TrilogyColors
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.NumberFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private fun formatIdr(amount: Double): String {
    val nf = NumberFormat.getNumberInstance(Locale("id", "ID")).apply { maximumFractionDigits = 0 }
    return "${if (amount < 0) "-" else ""}Rp ${nf.format(abs(amount))}"
}

private fun cleanOptStr(obj: JSONObject, key: String): String {
    if (obj.isNull(key)) return ""
    val v = obj.optString(key, "").trim()
    return if (v.isBlank() || v == "null") "" else v
}

/**
 * Rise with Purpose (Keuangan) — 5 tab Native Compose identik dengan desktop PC.
 */
@Composable
fun KeuanganScreen(
    repo: LocalRepository,
    revision: Int,
    initialSubTab: Int = 0,
    initialQuickAdd: Boolean = false,
    onDataChanged: (String) -> Unit
) {
    val finCtx = LocalContext.current
    val bioPrefs = remember { finCtx.getSharedPreferences("trilogy_fin_prefs", android.content.Context.MODE_PRIVATE) }
    val bioRequired = bioPrefs.getBoolean("bio_lock_enabled", false)
    var bioUnlocked by remember(bioRequired) { mutableStateOf(!bioRequired) }
    var bioMsg by remember { mutableStateOf("") }

    var activeTab by remember { mutableIntStateOf(initialSubTab.coerceIn(0, 4)) }
    var planSubTab by remember { mutableIntStateOf(0) }
    var archiveSubTab by remember { mutableIntStateOf(0) }
    var toolsSubTab by remember { mutableIntStateOf(0) }
    var privacyMode by remember { mutableStateOf(false) }
    var compactDensity by remember { mutableStateOf(false) }
    var showQuickAddSheet by remember { mutableStateOf(initialQuickAdd) }
    val tabs = listOf("Catat", "Rencana", "Summary", "Arsip", "Alat")
    val dirtyCount = remember(revision) { repo.countDirty() }

    if (bioRequired && !bioUnlocked) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = KeuanganOledTokens.CardSurface),
            border = BorderStroke(1.dp, KeuanganOledTokens.Border),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Keuangan Terkunci", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                Text("Verifikasi biometrik atau kunci layar untuk membuka Rise with Purpose.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val act = finCtx as? androidx.fragment.app.FragmentActivity
                        if (act == null) { bioUnlocked = true; return@Button }
                        val bm = androidx.biometric.BiometricManager.from(finCtx)
                        val allowed = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK or androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        if (bm.canAuthenticate(allowed) != androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) { bioUnlocked = true; return@Button }
                        val prompt = androidx.biometric.BiometricPrompt(
                            act,
                            androidx.core.content.ContextCompat.getMainExecutor(finCtx),
                            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) { bioUnlocked = true }
                                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { bioMsg = errString.toString() }
                            }
                        )
                        prompt.authenticate(
                            androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                                .setTitle("Buka Rise with Purpose")
                                .setSubtitle("Akses data keuangan pribadi")
                                .setAllowedAuthenticators(allowed)
                                .build()
                        )
                    }
                ) { Text("Buka Kunci", fontSize = 12.sp) }
                if (bioMsg.isNotEmpty()) Text(bioMsg, fontSize = 11.sp, color = TrilogyColors.Danger)
            }
        }
        return
    }

    // Auto-run due monthly recurring transactions once per month in background
    LaunchedEffect(revision) {
        val currentYm = java.time.LocalDate.now().toString().take(7)
        val rules = repo.list("keuangan", "recurring_rules")
        var ran = 0
        rules.forEach { r ->
            val d = r.data
            val isActive = d.optInt("is_active", 1) == 1
            if (isActive && d.optString("last_run_month", "") != currentYm) {
                val amt = d.optDouble("amount", 0.0)
                if (amt > 0.0) {
                    val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                    val txId = "tx-rec-${UUID.randomUUID().toString().take(10)}"
                    val rTitle = d.optString("title", d.optString("name", "Rutin")).ifBlank { "Rutin" }
                    val rAcc = d.optString("account_name", "Belum Ditentukan").ifBlank { "Belum Ditentukan" }
                    repo.upsertLocalEdit(
                        "keuangan", "transactions", txId,
                        JSONObject()
                            .put("tx_type", txTypeOf(d).ifBlank { "expense" })
                            .put("amount", amt)
                            .put("amount_idr", amt)
                            .put("currency", "Rp")
                            .put("item_name", "$rTitle (Auto)")
                            .put("account_name", rAcc)
                            .put("occurred_at", nowStr)
                            .put("created_at", nowStr)
                    )
                    val upd = JSONObject(d.toString()).put("last_run_month", currentYm)
                    repo.upsertLocalEdit("keuangan", "recurring_rules", r.syncId, upd)
                    ran++
                }
            }
        }
        if (ran > 0) onDataChanged("$ran transaksi berulang otomatis dicatat ($currentYm).")
    }

    if (showQuickAddSheet) {
        QuickAddTransactionSheet(
            repo = repo,
            onDismiss = { showQuickAddSheet = false },
            onSaved = { msg ->
                showQuickAddSheet = false
                onDataChanged(msg)
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "RISE WITH PURPOSE",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = TrilogyColors.TextPrimary,
                    maxLines = 1,
                )
                SyncStatusBadge(dirtyCount = dirtyCount)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Keuangan Pribadi Terarah",
                    fontSize = 11.sp,
                    color = TrilogyColors.TextMuted,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { compactDensity = !compactDensity },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp),
                    ) {
                        Text(
                            if (compactDensity) "Lega" else "Padat",
                            fontSize = 11.sp,
                            color = TrilogyColors.TextPrimary,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = { privacyMode = !privacyMode },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp),
                    ) {
                        Text(
                            if (privacyMode) "Tampil Rp" else "Sembunyi",
                            fontSize = 11.sp,
                            color = TrilogyColors.TextPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Verdict Card "Am I Okay?" + tombol + Catat Cepat (buka ModalBottomSheet)
        FinanceVerdictCard(
            repo = repo,
            revision = revision,
            privacyMode = privacyMode,
            compactDensity = compactDensity,
            onQuickAddClick = { showQuickAddSheet = true }
        )

        // 5 Tab Utama (diringkas dari 8 tab agar lebih ringan di layar HP)
        SegmentedSubTabBar(
            options = tabs,
            selectedIndex = activeTab,
            onSelect = { activeTab = it }
        )

        when (activeTab) {
            0 -> EntryTab(repo, revision, onDataChanged)
            1 -> {
                SegmentedSubTabBar(
                    options = listOf("Komitmen", "Perencanaan"),
                    selectedIndex = planSubTab,
                    onSelect = { planSubTab = it }
                )
                if (planSubTab == 0) CommitmentsTab(repo, revision, onDataChanged)
                else PlanningTab(repo, revision, onDataChanged)
            }
            2 -> SummaryTab(repo, revision, privacyMode)
            3 -> {
                SegmentedSubTabBar(
                    options = listOf("Arsip Audit", "Roadmap"),
                    selectedIndex = archiveSubTab,
                    onSelect = { archiveSubTab = it }
                )
                if (archiveSubTab == 0) AuditTab(repo, revision, privacyMode, onDataChanged)
                else ComingSoonTab()
            }
            else -> {
                SegmentedSubTabBar(
                    options = listOf("Investasi & Alat", "Smart & Wrap"),
                    selectedIndex = toolsSubTab,
                    onSelect = { toolsSubTab = it }
                )
                if (toolsSubTab == 0) KeuanganToolsTab(repo, revision, onDataChanged)
                else KeuanganSmartWrapTab(repo, revision, privacyMode, onDataChanged)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryTab(repo: LocalRepository, revision: Int, onDataChanged: (String) -> Unit) {
    var txMode by remember { mutableStateOf("expense") } // income | expense | transfer
    var amount by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("Rp") }
    var fxRate by remember { mutableStateOf("1") }
    var category by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var targetAccount by remember { mutableStateOf("") }
    var party by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var isFromDebt by remember { mutableStateOf(false) }
    var isReceivablePayment by remember { mutableStateOf(false) }
    var isPlannedIncome by remember { mutableStateOf(false) }

    val templates = remember(revision) { repo.list("keuangan", "tx_templates") }

    val txs = remember(revision) {
        repo.list("keuangan", "transactions")
            .sortedByDescending { it.data.optString("occurred_at", it.updatedAt) }
    }
    val accounts = remember(revision) { repo.list("keuangan", "accounts").map { it.data } }

    // Compute live balances per account
    val balances = remember(revision) {
        val byId = mutableMapOf<Int, String>()
        val map = linkedMapOf<String, Double>()
        accounts.forEach { a ->
            val name = a.optString("name", "")
            byId[a.optInt("id", -1)] = name
            map[name] = a.optDouble("initial_balance", 0.0)
        }
        txs.forEach { rec ->
            val d = rec.data
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            val src = cleanOptStr(d, "account_name").ifEmpty { byId[d.optInt("account_id", -1)] ?: "Belum Ditentukan" }
            val dst = cleanOptStr(d, "target_account_name").ifEmpty { byId[d.optInt("target_account_id", -1)] ?: "" }
            map[src] = (map[src] ?: 0.0) + when (txTypeOf(d)) {
                "income" -> amt
                "expense" -> -amt
                "transfer" -> -amt
                else -> 0.0
            }
            if (txTypeOf(d) == "transfer" && dst.isNotEmpty()) {
                map[dst] = (map[dst] ?: 0.0) + amt
            }
        }
        map
    }
    val totalBalance = balances.values.sum()

    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("income" to "+ Pemasukan", "expense" to "− Pengeluaran", "transfer" to "⇄ Transfer Antar Akun").forEach { (k, lbl) ->
            FilterChip(selected = txMode == k, onClick = { txMode = k }, label = { Text(lbl, fontSize = 11.sp) })
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val modeLbl = when (txMode) {
                "income" -> "Pemasukan"
                "transfer" -> "Transfer"
                else -> "Pengeluaran"
            }
            Text("Catat $modeLbl Baru", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            val fxScope = rememberCoroutineScope()
            val fxCtx = LocalContext.current
            var liveFx by remember {
                val base = mutableMapOf("Rp" to "1", "USD" to "16000", "EUR" to "17400", "SGD" to "12000", "JPY" to "108", "MYR" to "3600")
                repo.list("keuangan", "currencies").forEach { rec ->
                    val code = rec.data.optString("code", "").trim()
                    val rate = rec.data.optDouble("rate_to_idr", 0.0)
                    if (code.isNotEmpty() && rate > 0.0) base[code] = rate.toLong().toString()
                }
                mutableStateOf(base.toMap())
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                liveFx.forEach { (cur, rateStr) ->
                    FilterChip(
                        selected = currency == cur,
                        onClick = { currency = cur; fxRate = rateStr },
                        label = { Text(cur, fontSize = 11.sp) }
                    )
                }
                OutlinedButton(onClick = {
                    fxScope.launch {
                        FxRateFetcher.fetchRatesToIdr().onSuccess { rates ->
                            val updated = liveFx.toMutableMap()
                            val nowIso = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            rates.forEach { (k, v) ->
                                updated[k] = v.toLong().toString()
                                repo.upsertLocalEdit(
                                    "keuangan", "currencies", "cur-$k",
                                    JSONObject().put("code", k).put("rate_to_idr", v).put("updated_at", nowIso)
                                )
                            }
                            liveFx = updated
                            updated[currency]?.let { fxRate = it }
                            Toast.makeText(fxCtx, "Kurs live diperbarui & disimpan!", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(fxCtx, "Gagal ambil kurs: ${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("\u21BB Kurs Live", fontSize = 11.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Nominal ($currency) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                if (currency != "Rp") {
                    OutlinedTextField(
                        value = fxRate,
                        onValueChange = { fxRate = it },
                        label = { Text("Kurs ke Rp") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.7f),
                        singleLine = true
                    )
                }
            }
            if (currency != "Rp") {
                val rawAmt = amount.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                val rateNum = fxRate.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 1.0
                Text("Konversi: ${formatIdr(rawAmt * rateNum)}", fontSize = 11.sp, color = TrilogyColors.Secondary, fontWeight = FontWeight.SemiBold)
            }
            if (txMode != "transfer") {
                val catSuggestions = remember(revision) {
                    (repo.list("keuangan", "categories").map { it.data.optString("name", "") } +
                        txs.map { it.data.optString("category_name", "") })
                        .filter { it.isNotBlank() }.distinct().sorted().take(12)
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Kategori") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (catSuggestions.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        catSuggestions.forEach { cName ->
                            FilterChip(selected = category == cName, onClick = { category = cName }, label = { Text(cName, fontSize = 10.sp) })
                        }
                    }
                }
            }
            val accSuggestions = remember(revision) {
                (accounts.map { it.optString("name", "") } +
                    txs.map { it.data.optString("account_name", "") })
                    .filter { it.isNotBlank() && it != "Belum Ditentukan" }.distinct().sorted().take(12)
            }
            OutlinedTextField(
                value = account,
                onValueChange = { account = it },
                label = { Text(if (txMode == "transfer") "Akun Asal" else "Akun Simpanan") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (accSuggestions.isNotEmpty()) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accSuggestions.forEach { aName ->
                        FilterChip(selected = account == aName, onClick = { account = aName }, label = { Text(aName, fontSize = 10.sp) })
                    }
                }
            }
            if (txMode == "transfer") {
                OutlinedTextField(
                    value = targetAccount,
                    onValueChange = { targetAccount = it },
                    label = { Text("Akun Tujuan") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (accSuggestions.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accSuggestions.forEach { aName ->
                            FilterChip(selected = targetAccount == aName, onClick = { targetAccount = aName }, label = { Text(aName, fontSize = 10.sp) })
                        }
                    }
                }
            }
            OutlinedTextField(
                value = party,
                onValueChange = { party = it },
                label = { Text(if (txMode == "income") "Sumber" else "Pihak / Toko") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Keterangan") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (txMode == "income") {
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isFromDebt, onCheckedChange = { isFromDebt = it })
                        Text("Pemasukan ini berasal Dari Utang (auto buat di tab Utang)", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isReceivablePayment, onCheckedChange = { isReceivablePayment = it })
                        Text("Pemasukan ini Pelunasan / Terima Piutang", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = isPlannedIncome, onCheckedChange = { isPlannedIncome = it })
                        Text("Melunasi Jadwal Pendapatan Tidak Tetap", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = {
                    amount = ""; category = ""; account = ""; targetAccount = ""; party = ""; notes = ""
                    isFromDebt = false; isReceivablePayment = false; isPlannedIncome = false
                }) { Text("Reset Form", fontSize = 11.sp) }
                OutlinedButton(onClick = {
                    val valNum = amount.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                    val tplName = notes.trim().ifEmpty { category.trim().ifEmpty { "$modeLbl Cepat" } }
                    val tid = "tpl-${UUID.randomUUID().toString().take(8)}"
                    val tObj = JSONObject()
                        .put("name", tplName)
                        .put("tx_type", txMode)
                        .put("amount", valNum)
                        .put("category_name", category.trim())
                        .put("account_name", account.trim())
                        .put("target_account_name", targetAccount.trim())
                        .put("counterparty", party.trim())
                        .put("notes", notes.trim())
                    repo.upsertLocalEdit("keuangan", "tx_templates", tid, tObj)
                    onDataChanged("Template '$tplName' disimpan!")
                }) { Text("★ Template", fontSize = 11.sp) }
                Button(
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val valNum = amount.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (valNum <= 0.0) {
                            onDataChanged("Nominal wajib lebih dari 0.")
                            return@Button
                        }
                        val rateNum = if (currency == "Rp") 1.0 else (fxRate.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 1.0).coerceAtLeast(0.01)
                        val idrVal = valNum * rateNum
                        val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        val sid = "tx-a-${UUID.randomUUID().toString().take(12)}"
                        val obj = JSONObject()
                            .put("tx_type", txMode)
                            .put("amount", valNum)
                            .put("currency", currency)
                            .put("fx_rate", rateNum)
                            .put("amount_idr", idrVal)
                            .put("category_name", category.trim())
                            .put("account_name", account.trim().ifEmpty { "Belum Ditentukan" })
                            .put("target_account_name", targetAccount.trim())
                            .put("counterparty", party.trim())
                            .put("item_name", notes.trim().ifEmpty { party.trim().ifEmpty { modeLbl } })
                            .put("notes", notes.trim())
                            .put("is_from_debt", if (isFromDebt) 1 else 0)
                            .put("is_receivable_payment", if (isReceivablePayment) 1 else 0)
                            .put("is_planned_income", if (isPlannedIncome) 1 else 0)
                            .put("occurred_at", nowStr)
                            .put("created_at", nowStr)
                        repo.upsertLocalEdit("keuangan", "transactions", sid, obj)
                        if (txMode == "income" && isFromDebt) {
                            val did = "debt-a-${UUID.randomUUID().toString().take(10)}"
                            val dObj = JSONObject()
                                .put("source_name", party.trim().ifEmpty { notes.trim().ifEmpty { "Utang Baru" } })
                                .put("principal_amount", valNum)
                                .put("installment_amount", valNum)
                                .put("status", "Aktif")
                                .put("created_at", nowStr)
                            repo.upsertLocalEdit("keuangan", "debts", did, dObj)
                        }
                        amount = ""; notes = ""; isFromDebt = false; isReceivablePayment = false; isPlannedIncome = false
                        onDataChanged("$modeLbl ${formatIdr(valNum)} disimpan lokal! Tekan Sync untuk kirim.")
                    }
                ) { Text("Simpan", fontSize = 12.sp) }
            }
        }
    }

    val accountRecords = remember(revision) { repo.list("keuangan", "accounts") }
    var editingAccount by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    var showAddAccount by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Saldo Akun Simpanan (Rp)", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                OutlinedButton(onClick = { showAddAccount = true }) { Text("+ Akun", fontSize = 10.sp) }
            }
            balances.forEach { (name, bal) ->
                val accRec = accountRecords.firstOrNull { it.data.optString("name") == name }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (accRec != null) editingAccount = accRec },
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(name, fontSize = 13.sp, color = TrilogyColors.TextMuted)
                    Text(formatIdr(bal), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (bal < 0) TrilogyColors.Danger else TrilogyColors.TextPrimary)
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Total Saldo", fontWeight = FontWeight.Bold)
                Text(formatIdr(totalBalance), fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            }
            Spacer(Modifier.height(6.dp))
            val recentTitle = when (txMode) {
                "income" -> "5 Pemasukan Terakhir"
                "transfer" -> "5 Transfer Terakhir"
                else -> "5 Pengeluaran Terakhir"
            }
            val recentFiltered = txs.filter { cleanOptStr(it.data, "tx_type") == txMode }.take(5)
            Text(recentTitle, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary, fontSize = 13.sp)
            if (recentFiltered.isEmpty()) {
                Text("Belum ada data untuk tipe ini.", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            }
            recentFiltered.forEach { rec ->
                val d = rec.data
                val type = cleanOptStr(d, "tx_type")
                val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
                val col = if (type == "income") TrilogyColors.Ok else if (type == "transfer") TrilogyColors.Secondary else TrilogyColors.Danger
                val prefix = if (type == "income") "+" else if (type == "transfer") "↔ " else "− "
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        cleanOptStr(d, "item_name").ifEmpty { cleanOptStr(d, "counterparty") }.ifEmpty { type },
                        fontSize = 11.sp,
                        color = TrilogyColors.TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Text("$prefix${formatIdr(amt)}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = col)
                }
            }
        }
    }

    if (showAddAccount || editingAccount != null) {
        val target = editingAccount
        var accName by remember(target?.syncId) { mutableStateOf(target?.data?.optString("name", "") ?: "") }
        var initBal by remember(target?.syncId) { mutableStateOf(target?.data?.optDouble("initial_balance", 0.0)?.toLong()?.toString() ?: "0") }
        AlertDialog(
            onDismissRequest = { showAddAccount = false; editingAccount = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text(if (target == null) "Tambah Akun Simpanan" else "Edit Akun Simpanan", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = accName, onValueChange = { accName = it }, label = { Text("Nama Akun (BCA / GoPay / Cash)") }, singleLine = true)
                    OutlinedTextField(value = initBal, onValueChange = { initBal = it }, label = { Text("Saldo Awal (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val nm = accName.trim()
                        if (nm.isNotEmpty()) {
                            val balVal = initBal.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                            val sid = target?.syncId ?: "acc-a-${UUID.randomUUID().toString().take(10)}"
                            val obj = JSONObject(target?.data?.toString() ?: "{}")
                                .put("name", nm)
                                .put("initial_balance", balVal)
                            repo.upsertLocalEdit("keuangan", "accounts", sid, obj)
                            showAddAccount = false; editingAccount = null
                            onDataChanged(if (target == null) "Akun '$nm' ditambahkan." else "Akun '$nm' diperbarui.")
                        }
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                Row {
                    if (target != null) {
                        TextButton(onClick = {
                            repo.softDelete("keuangan", "accounts", target.syncId)
                            showAddAccount = false; editingAccount = null
                            onDataChanged("Akun dihapus.")
                        }) { Text("Hapus", color = TrilogyColors.Danger) }
                    }
                    TextButton(onClick = { showAddAccount = false; editingAccount = null }) { Text("Batal") }
                }
            }
        )
    }

    // Template Transaksi Cepat (mirroring PC right-bottom panel)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("⚡ Template Transaksi Cepat (${templates.size})", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary, fontSize = 13.sp)
            if (templates.isEmpty()) {
                Text(
                    "Belum ada template — isi form di atas lalu klik '★ Template'.",
                    fontSize = 11.sp,
                    color = TrilogyColors.TextMuted
                )
            } else {
                templates.forEach { tpl ->
                    val d = tpl.data
                    val amt = d.optDouble("amount", 0.0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(d.optString("name", "Template"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                            Text("${d.optString("account_name", "-")} · ${formatIdr(amt)}", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                txMode = d.optString("tx_type", "expense")
                                amount = if (amt > 0) amt.toLong().toString() else ""
                                category = d.optString("category_name", "")
                                account = d.optString("account_name", "")
                                targetAccount = d.optString("target_account_name", "")
                                party = d.optString("counterparty", "")
                                notes = d.optString("notes", "")
                            }) { Text("Isi Form", fontSize = 10.sp) }
                            Button(
                                enabled = amt > 0.0,
                                colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                                onClick = {
                                    val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                                    val sid = "tx-a-${UUID.randomUUID().toString().take(12)}"
                                    val txType = d.optString("tx_type", "expense")
                                    val obj = JSONObject()
                                        .put("tx_type", txType)
                                        .put("amount", amt)
                                        .put("currency", "Rp")
                                        .put("amount_idr", amt)
                                        .put("category_name", cleanOptStr(d, "category_name"))
                                        .put("account_name", cleanOptStr(d, "account_name").ifEmpty { "Belum Ditentukan" })
                                        .put("target_account_name", cleanOptStr(d, "target_account_name"))
                                        .put("counterparty", cleanOptStr(d, "counterparty"))
                                        .put("item_name", cleanOptStr(d, "name").ifEmpty { txType })
                                        .put("notes", cleanOptStr(d, "notes"))
                                        .put("occurred_at", nowStr)
                                        .put("created_at", nowStr)
                                    repo.upsertLocalEdit("keuangan", "transactions", sid, obj)
                                    onDataChanged("⚡ '${d.optString("name")}' dicatat langsung!")
                                }
                            ) { Text("Catat", fontSize = 10.sp) }
                            OutlinedButton(onClick = {
                                repo.softDelete("keuangan", "tx_templates", tpl.syncId)
                                onDataChanged("Template dihapus.")
                            }) { Text("×", fontSize = 10.sp, color = TrilogyColors.Danger) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommitmentsTab(repo: LocalRepository, revision: Int, onDataChanged: (String) -> Unit) {
    val debts = remember(revision) { repo.list("keuangan", "debts") }
    val recvs = remember(revision) { repo.list("keuangan", "receivables") }
    var debtName by remember { mutableStateOf("") }
    var debtAmt by remember { mutableStateOf("") }
    var recvName by remember { mutableStateOf("") }
    var recvAmt by remember { mutableStateOf("") }
    var showAllReminders by remember { mutableStateOf(false) }
    val activeReminderItems = remember(debts, recvs) {
        buildList {
            debts.filter { cleanOptStr(it.data, "status").ifEmpty { "Aktif" } != "Lunas" }.forEach { r ->
                val due = cleanOptStr(r.data, "due_date").ifEmpty { "Tanpa tenggat" }
                add(Triple(r.syncId, "[Utang] ${cleanOptStr(r.data, "source_name").ifEmpty { "-" }}", due))
            }
            recvs.filter { cleanOptStr(it.data, "status").ifEmpty { "Aktif" } != "Lunas" }.forEach { r ->
                val due = cleanOptStr(r.data, "due_date").ifEmpty { "Tanpa tenggat" }
                add(Triple(r.syncId, "[Piutang] ${cleanOptStr(r.data, "borrower_name").ifEmpty { "-" }}", due))
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Hutang (${debts.size})", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                OutlinedButton(onClick = { showAllReminders = true }) {
                    Text("\uD83D\uDD14 Lihat Semua (${activeReminderItems.size})", fontSize = 10.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = debtName, onValueChange = { debtName = it }, label = { Text("Sumber hutang") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = debtAmt, onValueChange = { debtAmt = it }, label = { Text("Nominal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.7f))
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val amt = debtAmt.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (debtName.isNotBlank() && amt > 0.0) {
                            val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            val sid = "debt-a-${UUID.randomUUID().toString().take(10)}"
                            repo.upsertLocalEdit(
                                "keuangan", "debts", sid,
                                JSONObject()
                                    .put("source_name", debtName.trim())
                                    .put("currency", "Rp")
                                    .put("principal_received", amt)
                                    .put("principal_amount", amt)
                                    .put("installment_amount", amt)
                                    .put("total_periods", 1)
                                    .put("initial_paid_amount", 0.0)
                                    .put("remaining_amount", amt)
                                    .put("start_date", nowStr.take(10))
                                    .put("status", "Aktif")
                                    .put("created_at", nowStr)
                            )
                            debtName = ""; debtAmt = ""
                            onDataChanged("Hutang baru ditambahkan.")
                        }
                    }
                ) { Text("+", fontSize = 14.sp) }
            }
            debts.forEach { r ->
                val d = r.data
                val isLunas = d.optString("status", "Aktif") == "Lunas"
                val dName = d.optString("source_name", "-")
                val ctx = LocalContext.current
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(dName, fontWeight = FontWeight.SemiBold)
                        Text("Cicilan ${formatIdr(d.optDouble("installment_amount", 0.0))}", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!isLunas) {
                            OutlinedButton(onClick = {
                                val msg = AlarmHelper.scheduleReminder(ctx, r.syncId, "Bayar Hutang: $dName", d.optString("due_date", ""))
                                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                            }) { Text("Alarm", fontSize = 10.sp) }
                        }
                        OutlinedButton(onClick = {
                            val next = JSONObject(d.toString()).put("status", if (isLunas) "Aktif" else "Lunas")
                            repo.upsertLocalEdit("keuangan", "debts", r.syncId, next)
                            onDataChanged("Status hutang diperbarui.")
                        }) {
                            Text(if (isLunas) "Lunas ✓" else "Lunas?", fontSize = 10.sp, color = if (isLunas) TrilogyColors.Ok else TrilogyColors.Warn)
                        }
                    }
                }
            }
        }
    }
    if (showAllReminders) {
        val ctxDlg = LocalContext.current
        AlertDialog(
            onDismissRequest = { showAllReminders = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Semua Pengingat Komitmen (${activeReminderItems.size})", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                if (activeReminderItems.isEmpty()) {
                    Text("Tidak ada komitmen aktif.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        activeReminderItems.forEach { (sid, label, due) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                                    Text("Tenggat: $due", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                                }
                                OutlinedButton(onClick = {
                                    val msg = AlarmHelper.scheduleReminder(ctxDlg, sid, label, if (due == "Tanpa tenggat") "" else due)
                                    Toast.makeText(ctxDlg, msg, Toast.LENGTH_SHORT).show()
                                }) { Text("Alarm", fontSize = 10.sp) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAllReminders = false }) { Text("Tutup", color = TrilogyColors.Secondary) }
            }
        )
    }
    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Piutang (${recvs.size})", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = recvName, onValueChange = { recvName = it }, label = { Text("Nama peminjam") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = recvAmt, onValueChange = { recvAmt = it }, label = { Text("Nominal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.7f))
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val amt = recvAmt.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (recvName.isNotBlank() && amt > 0.0) {
                            val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            val sid = "recv-a-${UUID.randomUUID().toString().take(10)}"
                            repo.upsertLocalEdit(
                                "keuangan", "receivables", sid,
                                JSONObject()
                                    .put("borrower_name", recvName.trim())
                                    .put("currency", "Rp")
                                    .put("principal_amount", amt)
                                    .put("interest_type", "none")
                                    .put("expected_total_amount", amt)
                                    .put("initial_received_amount", 0.0)
                                    .put("remaining_amount", amt)
                                    .put("start_date", nowStr.take(10))
                                    .put("status", "Aktif")
                                    .put("created_at", nowStr)
                            )
                            recvName = ""; recvAmt = ""
                            onDataChanged("Piutang baru ditambahkan.")
                        }
                    }
                ) { Text("+", fontSize = 14.sp) }
            }
            if (recvs.isEmpty()) Text("Belum ada piutang tersinkron.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
            recvs.forEach { r ->
                val d = r.data
                val isLunas = d.optString("status", "Aktif") == "Lunas"
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.optString("borrower_name", "-"), fontWeight = FontWeight.SemiBold)
                        Text(formatIdr(recvRemainingOf(d)), fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    }
                    OutlinedButton(onClick = {
                        val next = JSONObject(d.toString()).put("status", if (isLunas) "Aktif" else "Lunas")
                        repo.upsertLocalEdit("keuangan", "receivables", r.syncId, next)
                        onDataChanged("Status piutang diperbarui.")
                    }) {
                        Text(if (isLunas) "Lunas ✓" else "Tandai Lunas", fontSize = 10.sp, color = if (isLunas) TrilogyColors.Ok else TrilogyColors.Warn)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanningTab(repo: LocalRepository, revision: Int, onDataChanged: (String) -> Unit) {
    val goals = remember(revision) { repo.list("keuangan", "savings_goals") }
    val planned = remember(revision) { repo.list("keuangan", "planned_incomes") }
    val recurring = remember(revision) { repo.list("keuangan", "recurring_rules") }
    var gName by remember { mutableStateOf("") }
    var gTarget by remember { mutableStateOf("") }
    var pTitle by remember { mutableStateOf("") }
    var pAmt by remember { mutableStateOf("") }
    var rName by remember { mutableStateOf("") }
    var rAmt by remember { mutableStateOf("") }
    var savingGoalTarget by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    var linkGoalTarget by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    var expertScenario by remember { mutableStateOf(0) }
    var expertFixedIncome by remember { mutableStateOf("") }

    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Target Tabungan (${goals.size})", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = gName, onValueChange = { gName = it }, label = { Text("Nama target") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = gTarget, onValueChange = { gTarget = it }, label = { Text("Target Rp") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.7f))
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val tgt = gTarget.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (gName.isNotBlank() && tgt > 0.0) {
                            val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            val sid = "goal-a-${UUID.randomUUID().toString().take(10)}"
                            repo.upsertLocalEdit("keuangan", "savings_goals", sid, JSONObject().put("name", gName.trim()).put("target_amount", tgt).put("current_saved", 0.0).put("created_at", nowStr))
                            gName = ""; gTarget = ""
                            onDataChanged("Target tabungan ditambahkan.")
                        }
                    }
                ) { Text("+", fontSize = 14.sp) }
            }
            goals.forEach { r ->
                val d = r.data
                val cur = d.optDouble("current_saved", 0.0)
                val tgt = d.optDouble("target_amount", 1.0).coerceAtLeast(1.0)
                val pct = (cur / tgt).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(d.optString("name", "-"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text("${(pct * 100).toInt()}%", fontSize = 11.sp, color = TrilogyColors.Secondary)
                        Spacer(Modifier.padding(start = 6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { linkGoalTarget = r },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) { Text("Note", fontSize = 10.sp) }
                            OutlinedButton(
                                onClick = { savingGoalTarget = r },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) { Text("+ Nabung", fontSize = 10.sp) }
                        }
                    }
                    LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth(), color = TrilogyColors.AccentBright)
                    Text("${formatIdr(cur)} / ${formatIdr(tgt)}", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                }
            }
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Jadwal Pemasukan (${planned.size})", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = pTitle, onValueChange = { pTitle = it }, label = { Text("Judul jadwal") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = pAmt, onValueChange = { pAmt = it }, label = { Text("Nominal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.7f))
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val amt = pAmt.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (pTitle.isNotBlank() && amt > 0.0) {
                            val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                            val sid = "pin-a-${UUID.randomUUID().toString().take(10)}"
                            repo.upsertLocalEdit("keuangan", "planned_incomes", sid, JSONObject().put("title", pTitle.trim()).put("amount", amt).put("created_at", nowStr))
                            pTitle = ""; pAmt = ""
                            onDataChanged("Jadwal pemasukan ditambahkan.")
                        }
                    }
                ) { Text("+", fontSize = 14.sp) }
            }
            if (planned.isEmpty()) Text("Belum ada jadwal pemasukan.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
            planned.forEach { r ->
                val d = r.data
                val amt = d.optDouble("amount", 0.0)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.optString("title", "-"), fontWeight = FontWeight.SemiBold)
                        Text(formatIdr(amt), color = TrilogyColors.Ok, fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = {
                        val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        val sid = "tx-a-${UUID.randomUUID().toString().take(12)}"
                        repo.upsertLocalEdit("keuangan", "transactions", sid, JSONObject().put("tx_type", "income").put("amount", amt).put("amount_idr", amt).put("currency", "Rp").put("item_name", d.optString("title", "Pemasukan")).put("account_name", "Belum Ditentukan").put("occurred_at", nowStr).put("created_at", nowStr))
                        repo.softDelete("keuangan", "planned_incomes", r.syncId)
                        onDataChanged("Jadwal '${d.optString("title")}' dicatat sebagai pemasukan!")
                    }) { Text("Terima", fontSize = 10.sp) }
                }
            }
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("🔁 Jadwal Transaksi Berulang (${recurring.size})", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = rName, onValueChange = { rName = it }, label = { Text("Nama rutin") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = rAmt, onValueChange = { rAmt = it }, label = { Text("Nominal") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.7f))
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val amt = rAmt.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (rName.isNotBlank() && amt > 0.0) {
                            val sid = "rec-${UUID.randomUUID().toString().take(10)}"
                            repo.upsertLocalEdit("keuangan", "recurring_rules", sid, JSONObject().put("name", rName.trim()).put("tx_type", "expense").put("amount", amt).put("interval", "Bulanan"))
                            rName = ""; rAmt = ""
                            onDataChanged("Jadwal rutin ditambahkan.")
                        }
                    }
                ) { Text("+", fontSize = 14.sp) }
            }
            recurring.forEach { r ->
                val d = r.data
                val amt = d.optDouble("amount", 0.0)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(d.optString("name", "-"), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        Text("${d.optString("interval", "Bulanan")} · ${formatIdr(amt)}", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    }
                    OutlinedButton(onClick = {
                        val nowStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        val sid = "tx-a-${UUID.randomUUID().toString().take(12)}"
                        repo.upsertLocalEdit("keuangan", "transactions", sid, JSONObject().put("tx_type", d.optString("tx_type", "expense")).put("amount", amt).put("amount_idr", amt).put("currency", "Rp").put("item_name", d.optString("name", "Rutin")).put("account_name", "Belum Ditentukan").put("occurred_at", nowStr).put("created_at", nowStr))
                        onDataChanged("Transaksi rutin '${d.optString("name")}' dicatat!")
                    }) { Text("Jalankan", fontSize = 10.sp) }
                    Spacer(Modifier.padding(start = 4.dp))
                    OutlinedButton(onClick = {
                        repo.softDelete("keuangan", "recurring_rules", r.syncId)
                        onDataChanged("Jadwal rutin dihapus.")
                    }) { Text("×", fontSize = 10.sp, color = TrilogyColors.Danger) }
                }
            }
        }
    }

    // Mode Expert (4 Skenario Proyeksi Cashflow — paritas PC expert_mode_tab.py)
    val debtsForExp = remember(revision) { repo.list("keuangan", "debts").filter { it.data.optString("status", "Aktif") == "Aktif" } }
    val accsForExp = remember(revision) { repo.list("keuangan", "accounts") }
    val txsForExp = remember(revision) { repo.list("keuangan", "transactions") }
    val curBalanceExp = remember(accsForExp, txsForExp) {
        val init = accsForExp.sumOf { it.data.optDouble("initial_balance", 0.0) }
        val inc = txsForExp.filter { it.data.optString("tx_type", it.data.optString("type")) == "income" }
            .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        val exp = txsForExp.filter { it.data.optString("tx_type", it.data.optString("type")) == "expense" }
            .sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
        init + inc - exp
    }
    val totalDebtExp = remember(debtsForExp) {
        debtsForExp.sumOf { it.data.optDouble("remaining", it.data.optDouble("installment_amount", 0.0)) }
    }
    val totalGoalRemExp = remember(goals) {
        goals.filter { it.data.optInt("is_active", 1) != 0 }.sumOf {
            (it.data.optDouble("target_amount", 0.0) - it.data.optDouble("current_saved", 0.0)).coerceAtLeast(0.0)
        }
    }
    val totalVarIncExp = remember(planned) {
        planned.filter { it.data.optString("status", "pending").lowercase() in listOf("pending", "aktif", "") }
            .sumOf { it.data.optDouble("estimated_amount", it.data.optDouble("amount", 0.0)) }
    }
    val fixedVal = expertFixedIncome.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
    val projIncome = when (expertScenario) {
        0 -> fixedVal * 3.0
        1 -> totalVarIncExp
        2 -> fixedVal * 3.0 + totalVarIncExp
        else -> totalVarIncExp
    }
    val horizonDays = if (expertScenario == 3) 30 else 90
    val totalOblig = totalDebtExp + totalGoalRemExp
    val dailyExpertLimit = ((curBalanceExp + projIncome - totalOblig) / horizonDays.toDouble()).coerceAtLeast(0.0)

    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Mode Expert · Proyeksi 4 Skenario", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1. Tetap", "2. Tdk Tetap", "3. Campuran", "4. Terbatas").forEachIndexed { idx, lbl ->
                    FilterChip(
                        selected = expertScenario == idx,
                        onClick = { expertScenario = idx },
                        label = { Text(lbl, fontSize = 11.sp) }
                    )
                }
            }
            if (expertScenario == 0 || expertScenario == 2) {
                OutlinedTextField(
                    value = expertFixedIncome,
                    onValueChange = { expertFixedIncome = it },
                    label = { Text("Penghasilan tetap / bulan (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Proyeksi Masuk", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(formatIdr(projIncome), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Ok)
                }
                Column {
                    Text("Total Kewajiban", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(formatIdr(totalOblig), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Danger)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Limit / Hari ($horizonDays hr)", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    Text(formatIdr(dailyExpertLimit), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.Secondary)
                }
            }
        }
    }

    linkGoalTarget?.let { gRec ->
        val openPages = remember(revision) {
            repo.list("catatan", "pages").filter {
                val lk = it.data.opt("notebook_is_locked")
                lk != true && lk != 1 && lk != "1" && lk != "true"
            }
        }
        AlertDialog(
            onDismissRequest = { linkGoalTarget = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Tautkan Catatan ke '${gRec.data.optString("name", "Goal")}'", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (openPages.isEmpty()) {
                        Text("Belum ada halaman Catatan terbuka.", color = TrilogyColors.TextMuted, fontSize = 12.sp)
                    } else {
                        openPages.take(12).forEach { pg ->
                            OutlinedButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val oldNotes = gRec.data.optString("notes", "").trim()
                                    val marker = "catatan://note/${pg.syncId}"
                                    val nextNotes = if (oldNotes.contains(pg.syncId)) oldNotes else listOf(oldNotes, marker).filter { it.isNotBlank() }.joinToString("\n")
                                    val next = JSONObject(gRec.data.toString()).put("notes", nextNotes)
                                    repo.upsertLocalEdit("keuangan", "savings_goals", gRec.syncId, next)
                                    linkGoalTarget = null
                                    onDataChanged("Catatan '${pg.data.optString("title", "Halaman")}' ditautkan ke target!")
                                }
                            ) { Text(pg.data.optString("title", "Halaman"), maxLines = 1, fontSize = 12.sp) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { linkGoalTarget = null }) { Text("Tutup") } }
        )
    }

    savingGoalTarget?.let { rec ->
        var addAmt by remember(rec.syncId) { mutableStateOf("50000") }
        AlertDialog(
            onDismissRequest = { savingGoalTarget = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Nabung: ${rec.data.optString("name", "Target")}", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = addAmt,
                        onValueChange = { addAmt = it },
                        label = { Text("Nominal tambahan (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("50000" to "+50rb", "100000" to "+100rb", "500000" to "+500rb").forEach { (v, lbl) ->
                            FilterChip(selected = addAmt == v, onClick = { addAmt = v }, label = { Text(lbl, fontSize = 10.sp) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val extra = addAmt.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (extra > 0.0) {
                            val curVal = rec.data.optDouble("current_saved", 0.0)
                            val next = JSONObject(rec.data.toString()).put("current_saved", curVal + extra)
                            repo.upsertLocalEdit("keuangan", "savings_goals", rec.syncId, next)
                            savingGoalTarget = null
                            onDataChanged("+${formatIdr(extra)} ditambahkan ke '${rec.data.optString("name")}'!")
                        }
                    }
                ) { Text("Tambahkan") }
            },
            dismissButton = {
                TextButton(onClick = { savingGoalTarget = null }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun SummaryTab(repo: LocalRepository, revision: Int, privacyMode: Boolean = false) {
    var selectedMonth by remember { mutableStateOf("Semua") }
    var dateFrom by remember { mutableStateOf("") }
    var dateTo by remember { mutableStateOf("") }
    var showFormulaDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val allTxs = remember(revision) { repo.list("keuangan", "transactions") }
    val months = remember(allTxs) {
        listOf("Semua") + allTxs.map { it.data.optString("occurred_at", it.updatedAt).take(7) }
            .filter { it.length == 7 && it[4] == '-' }
            .distinct()
            .sortedDescending()
            .take(12)
    }
    val hasCustomRange = dateFrom.length >= 10 || dateTo.length >= 10
    val periodLabel = if (hasCustomRange) "${dateFrom.ifBlank { "Awal" }} s/d ${dateTo.ifBlank { "Akhir" }}" else selectedMonth
    val txs = remember(allTxs, selectedMonth, dateFrom, dateTo) {
        allTxs.filter { r ->
            val ymd = r.data.optString("occurred_at", r.updatedAt).take(10)
            if (dateFrom.length >= 10 || dateTo.length >= 10) {
                val okFrom = dateFrom.length < 10 || ymd >= dateFrom.take(10)
                val okTo = dateTo.length < 10 || ymd <= dateTo.take(10)
                okFrom && okTo
            } else {
                selectedMonth == "Semua" || ymd.startsWith(selectedMonth)
            }
        }
    }
    val income = txs.filter { txTypeOf(it.data) == "income" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    val expense = txs.filter { txTypeOf(it.data) == "expense" }.sumOf { it.data.optDouble("amount_idr", it.data.optDouble("amount", 0.0)) }
    val total = (income + expense).coerceAtLeast(1.0)
    val inSweep = ((income / total) * 360f).toFloat()

    // Group last 6 months for Income vs Expense bar chart
    val monthly = remember(allTxs) {
        val map = sortedMapOf<String, Pair<Double, Double>>()
        allTxs.forEach { rec ->
            val d = rec.data
            val ym = d.optString("occurred_at", rec.updatedAt).take(7)
            if (ym.length == 7 && ym[4] == '-') {
                val (oldIn, oldEx) = map[ym] ?: (0.0 to 0.0)
                val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
                val t = txTypeOf(d)
                if (t == "income") map[ym] = (oldIn + amt) to oldEx
                else if (t == "expense") map[ym] = oldIn to (oldEx + amt)
            }
        }
        map.entries.toList().takeLast(6)
    }

    val accountsForDash = remember(revision) { repo.list("keuangan", "accounts").map { it.data } }
    val categoriesForDash = remember(revision) { repo.list("keuangan", "categories").map { it.data } }
    val debtsForDash = remember(revision) { repo.list("keuangan", "debts") }
    val recvsForDash = remember(revision) { repo.list("keuangan", "receivables") }
    val investmentsForDash = remember(revision) { repo.list("keuangan", "investments") }

    SummaryInteractiveDashboard(
        allTxs = allTxs,
        accounts = accountsForDash,
        categories = categoriesForDash,
        debts = debtsForDash,
        recvs = recvsForDash,
        investments = investmentsForDash,
        dateFrom = dateFrom,
        dateTo = dateTo,
        onDateFromChange = { dateFrom = it },
        onDateToChange = { dateTo = it },
        privacyMode = privacyMode,
    )

    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Ekspor & Filter Cepat", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                OutlinedButton(
                    onClick = { TrilogySyncBridge.exportAndShareMonthlyReport(context, repo) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                ) { Text("Laporan HTML", fontSize = 11.sp) }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                months.forEach { m ->
                    FilterChip(
                        selected = !hasCustomRange && selectedMonth == m,
                        onClick = { dateFrom = ""; dateTo = ""; selectedMonth = m },
                        label = { Text(m, fontSize = 10.sp) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val sb = StringBuilder("Tanggal,Tipe,Akun,Item,Nominal\n")
                        txs.forEach { r ->
                            val d = r.data
                            val dt = cleanOptStr(d, "occurred_at").ifEmpty { r.updatedAt }.take(16)
                            val ty = cleanOptStr(d, "tx_type")
                            val acc = cleanOptStr(d, "account_name").replace(",", " ")
                            val item = cleanOptStr(d, "item_name").replace(",", " ")
                            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0)).toLong()
                            sb.append("$dt,$ty,$acc,$item,$amt\n")
                        }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"
                            putExtra(Intent.EXTRA_SUBJECT, "Trilogy Keuangan CSV")
                            putExtra(Intent.EXTRA_TEXT, sb.toString())
                        }
                        context.startActivity(Intent.createChooser(share, "Ekspor CSV Transaksi"))
                    }
                ) { Text("\u2193 CSV (${txs.size})", fontSize = 11.sp) }
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val res = SummaryXlsxHelper.exportTransactionsXlsx(context, txs)
                        res.onSuccess { path ->
                            Toast.makeText(context, "Excel tersimpan: $path", Toast.LENGTH_LONG).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "Gagal ekspor Excel: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                ) { Text("\u2193 Excel (.xlsx)", fontSize = 11.sp) }
            }
        }
    }

    if (monthly.isNotEmpty()) {
        val maxVal = monthly.maxOf { maxOf(it.value.first, it.value.second) }.coerceAtLeast(1.0)
        Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Grafik Bulanan (Masuk vs Keluar)", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
                Canvas(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                    val slotW = size.width / monthly.size
                    val barW = (slotW * 0.28f).coerceAtMost(28f)
                    val bottom = size.height - 4f
                    monthly.forEachIndexed { idx, entry ->
                        val cx = slotW * idx + slotW / 2f
                        val inH = ((entry.value.first / maxVal) * (bottom - 8f)).toFloat().coerceAtLeast(4f)
                        val exH = ((entry.value.second / maxVal) * (bottom - 8f)).toFloat().coerceAtLeast(4f)
                        drawRoundRect(
                            color = TrilogyColors.Ok,
                            topLeft = Offset(cx - barW - 2f, bottom - inH),
                            size = Size(barW, inH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawRoundRect(
                            color = TrilogyColors.Danger,
                            topLeft = Offset(cx + 2f, bottom - exH),
                            size = Size(barW, exH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    val mNames = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
                    monthly.forEach { entry ->
                        val yr = entry.key.take(4).takeLast(2)
                        val mo = entry.key.takeLast(2).toIntOrNull()?.let { mNames.getOrNull(it - 1) } ?: entry.key.takeLast(2)
                        Text("$mo $yr", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                    }
                }
            }
        }
    }

    // --- 1. Aset vs Liabilitas (Kekayaan Bersih) ---
    val accounts = remember(revision) { repo.list("keuangan", "accounts").map { it.data } }
    val categories = remember(revision) { repo.list("keuangan", "categories").map { it.data } }
    val catById = remember(categories) {
        buildMap {
            categories.forEach { c ->
                val id = c.optInt("id", -1)
                val nm = cleanOptStr(c, "name")
                if (id >= 0 && nm.isNotEmpty()) put(id, nm)
            }
        }
    }
    val debts = remember(revision) { repo.list("keuangan", "debts") }
    val recvs = remember(revision) { repo.list("keuangan", "receivables") }
    val accountBalances = remember(allTxs, accounts) {
        val byId = mutableMapOf<Int, String>()
        val map = linkedMapOf<String, Double>()
        accounts.forEach { a ->
            val nm = cleanOptStr(a, "name")
            if (nm.isNotEmpty()) {
                byId[a.optInt("id", -1)] = nm
                map[nm] = a.optDouble("initial_balance", 0.0)
            }
        }
        allTxs.forEach { rec ->
            val d = rec.data
            val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
            val src = cleanOptStr(d, "account_name").ifEmpty { byId[d.optInt("account_id", -1)] ?: "Belum Ditentukan" }
            val dst = cleanOptStr(d, "target_account_name").ifEmpty { byId[d.optInt("target_account_id", -1)] ?: "" }
            val t = txTypeOf(d)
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
    val activeRecv = recvs.filter { it.data.optString("status", "Aktif") != "Lunas" }
        .sumOf { recvRemainingOf(it.data) }
    val activeDebt = debts.filter { it.data.optString("status", "Aktif") != "Lunas" }
        .sumOf { debtRemainingOf(it.data) }
    val totalAssets = liquidAssets + activeRecv
    val netWorth = totalAssets - activeDebt

    // --- 3. Breakdown per Kategori (Pengeluaran / Pemasukan) ---
    var catMode by remember { mutableStateOf("expense") }
    val catBreakdown = remember(txs, catMode, catById) {
        val map = mutableMapOf<String, Pair<Double, Int>>()
        txs.filter { txTypeOf(it.data) == catMode }.forEach { r ->
            val cat = cleanOptStr(r.data, "category_name")
                .ifEmpty { cleanOptStr(r.data, "category") }
                .ifEmpty { catById[r.data.optInt("category_id", -1)] ?: "Tanpa Kategori" }
            val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
            val (oldSum, oldCnt) = map[cat] ?: (0.0 to 0)
            map[cat] = (oldSum + amt) to (oldCnt + 1)
        }
        map.entries.sortedByDescending { it.value.first }
    }
    val catTotal = catBreakdown.sumOf { it.value.first }.coerceAtLeast(1.0)
    val paletteColors = listOf(
        TrilogyColors.KeuanganOrange,
        TrilogyColors.AccentBright,
        TrilogyColors.CatatanYellow,
        TrilogyColors.Ok,
        TrilogyColors.PlanerRed,
        TrilogyColors.Secondary
    )

    // --- 4. Rata-rata Harian/Bulanan & Top 5 Pengeluaran Terbesar ---
    val expenseTxs = remember(txs) { txs.filter { txTypeOf(it.data) == "expense" } }
    val distinctDays = remember(expenseTxs) {
        expenseTxs.map { it.data.optString("occurred_at", it.updatedAt).take(10) }
            .filter { it.length == 10 }.distinct().size.coerceAtLeast(1)
    }
    val avgDaily = expense / distinctDays
    val avgMonthly = avgDaily * 30.0
    val topItems = remember(expenseTxs) {
        val m = mutableMapOf<String, Double>()
        expenseTxs.forEach { r ->
            val nm = cleanOptStr(r.data, "item_name").ifEmpty { cleanOptStr(r.data, "counterparty") }.ifEmpty { "Item" }
            m[nm] = (m[nm] ?: 0.0) + r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
        }
        m.entries.sortedByDescending { it.value }.take(5)
    }

    Card(colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Analisis Rata-Rata Pengeluaran", fontWeight = FontWeight.Bold, color = TrilogyColors.Secondary)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Rata-rata / Hari Aktif ($distinctDays hr)", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                Text(formatIdr(avgDaily), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Proyeksi / Bulan (30 hr)", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                Text(formatIdr(avgMonthly), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.Danger)
            }
            if (topItems.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text("Top 5 Pengeluaran Terbesar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.TextMuted)
                topItems.forEach { (nm, amt) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(nm, fontSize = 12.sp, color = TrilogyColors.TextPrimary, modifier = Modifier.weight(1f))
                        Text(formatIdr(amt), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.KeuanganOrange)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = { showFormulaDialog = true }
                ) { Text("Detail Rumus & Jarak Beli", fontSize = 10.sp) }
                Button(
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val res = SummaryPdfHelper.exportSummaryPdf(
                            context = context,
                            periodLabel = periodLabel,
                            income = formatIdr(income),
                            expense = formatIdr(expense),
                            netFlow = formatIdr(income - expense),
                            netWorth = formatIdr(netWorth),
                            avgDaily = formatIdr(avgDaily),
                            avgMonthly = formatIdr(avgMonthly),
                            categories = catBreakdown.map { (k, v) -> "$k (${v.second}x)" to formatIdr(v.first) },
                            topItems = topItems.map { (k, v) -> k to formatIdr(v) },
                            txRows = txs.sortedByDescending { it.data.optString("occurred_at", it.updatedAt) }.map { r ->
                                val d = r.data
                                val dt = cleanOptStr(d, "occurred_at").ifEmpty { r.updatedAt }.take(10)
                                val nm = cleanOptStr(d, "item_name").ifEmpty { cleanOptStr(d, "counterparty") }.ifEmpty { "Item" }
                                val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
                                val sign = if (txTypeOf(d) == "income") "+" else "-"
                                "$dt · $nm" to "$sign${formatIdr(amt)}"
                            }
                        )
                        res.onSuccess { path ->
                            Toast.makeText(context, "PDF tersimpan: $path", Toast.LENGTH_LONG).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "Gagal ekspor PDF: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                ) { Text("\u2193 Ekspor PDF", fontSize = 10.sp) }
            }
        }
    }

    if (showFormulaDialog) {
        val itemDates = remember(expenseTxs) {
            val map = mutableMapOf<String, Pair<MutableList<String>, Double>>()
            expenseTxs.forEach { r ->
                val nm = cleanOptStr(r.data, "item_name").ifEmpty { cleanOptStr(r.data, "counterparty") }.ifEmpty { "Item" }
                val dt = cleanOptStr(r.data, "occurred_at").ifEmpty { r.updatedAt }.take(10)
                val amt = r.data.optDouble("amount_idr", r.data.optDouble("amount", 0.0))
                val entry = map.getOrPut(nm) { mutableListOf<String>() to 0.0 }
                if (dt.length == 10) entry.first.add(dt)
                map[nm] = entry.first to (entry.second + amt)
            }
            map.entries.map { (nm, pair) ->
                val sorted = pair.first.distinct().sorted()
                val avgGapDays = if (sorted.size > 1) {
                    var totalGap = 0L
                    var gaps = 0
                    for (i in 1 until sorted.size) {
                        try {
                            val d1 = java.time.LocalDate.parse(sorted[i - 1])
                            val d2 = java.time.LocalDate.parse(sorted[i])
                            totalGap += java.time.temporal.ChronoUnit.DAYS.between(d1, d2)
                            gaps++
                        } catch (_: Exception) {
                        }
                    }
                    if (gaps > 0) totalGap.toDouble() / gaps else 0.0
                } else 0.0
                Triple(nm, pair.second, pair.first.size to avgGapDays)
            }.sortedByDescending { it.second }.take(12)
        }
        AlertDialog(
            onDismissRequest = { showFormulaDialog = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Detail Rumus & Jarak Beli Ulang", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Rata-rata/hari = ${formatIdr(expense)} / $distinctDays hari aktif = ${formatIdr(avgDaily)}/hr\nProyeksi 30 hari = ${formatIdr(avgMonthly)}",
                        fontSize = 11.sp,
                        color = TrilogyColors.Secondary
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    if (itemDates.isEmpty()) {
                        Text("Belum ada data pengeluaran pada periode ini.", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    } else {
                        itemDates.forEach { (nm, totalAmt, meta) ->
                            val (cnt, gap) = meta
                            val gapStr = if (gap > 0.0) " · tiap %.1f hr".format(gap) else ""
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("$nm ($cnt\u00D7$gapStr)", fontSize = 11.sp, color = TrilogyColors.TextPrimary, modifier = Modifier.weight(1f))
                                Text(formatIdr(totalAmt), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.KeuanganOrange)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFormulaDialog = false }) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun ComingSoonTab() {
    val roadmap = listOf(
        "Sinkronisasi Kurs Otomatis [RILIS]" to "Tersedia di tab 'Investasi & Alat' via FxRateFetcher (open.er-api.com).",
        "Portofolio Investasi [RILIS]" to "Tersedia di tab 'Investasi & Alat' dan otomatis masuk ke Net Worth Summary.",
        "Integrasi Notifikasi E-Wallet/Bank [RILIS]" to "Deteksi notifikasi lokal (opsional) di tab 'Investasi & Alat'.",
        "Strategi Pelunasan Hutang & Deteksi Duplikat [RILIS]" to "Snowball/Avalanche & pembersih duplikat tersedia di tab 'Investasi & Alat'.",
        "Scan Struk OCR Lokal" to "Rencana berikutnya: foto struk belanja otomatis mengisi nominal & merchant."
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, TrilogyColors.BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("COMING SOON · RISE WITH PURPOSE", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.Secondary)
            Text("Rencana pengembangan fitur masa depan (selaras dengan tab Coming Soon di PC .exe).", fontSize = 11.sp, color = TrilogyColors.TextMuted)
            roadmap.forEach { (title, desc) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TrilogyColors.TextPrimary)
                        Text(desc, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuditTab(repo: LocalRepository, revision: Int, privacyMode: Boolean = false, onDataChanged: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var pendingDeleteTx by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    var typeFilter by remember { mutableStateOf("all") } // all | income | expense
    var selectedMonth by remember { mutableStateOf("Semua") }
    var dateFrom by remember { mutableStateOf("") }
    var dateTo by remember { mutableStateOf("") }
    var editingTx by remember { mutableStateOf<com.trilogy.workspace.data.LocalRecord?>(null) }
    val ctx = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            CsvXlsxImporter.importIntoRepo(ctx, uri, repo)
                .onSuccess { cnt ->
                    onDataChanged("Impor berhasil: $cnt transaksi ditambahkan!")
                }
                .onFailure { err ->
                    onDataChanged("Gagal impor: ${err.message}")
                }
        }
    }

    val allTxs = remember(revision) {
        repo.list("keuangan", "transactions")
            .sortedByDescending { it.data.optString("occurred_at", it.updatedAt) }
    }
    val months = remember(allTxs) {
        listOf("Semua") + allTxs.map { it.data.optString("occurred_at", it.updatedAt).take(7) }
            .filter { it.length == 7 && it[4] == '-' }
            .distinct()
            .sortedDescending()
            .take(12)
    }
    val hasRange = dateFrom.length >= 10 || dateTo.length >= 10
    val txs = remember(allTxs, query, typeFilter, selectedMonth, dateFrom, dateTo) {
        val q = query.trim().lowercase()
        allTxs.filter {
            val ymd = it.data.optString("occurred_at", it.updatedAt).take(10)
            val matchType = typeFilter == "all" || txTypeOf(it.data) == typeFilter
            val matchDate = if (hasRange) {
                (dateFrom.length < 10 || ymd >= dateFrom.take(10)) &&
                    (dateTo.length < 10 || ymd <= dateTo.take(10))
            } else {
                selectedMonth == "Semua" || ymd.startsWith(selectedMonth)
            }
            val matchQuery = q.isEmpty() || "${it.data.optString("item_name")} ${it.data.optString("counterparty")} ${it.data.optString("account_name")}".lowercase().contains(q)
            matchType && matchDate && matchQuery
        }
    }

    // B4: Filter cepat tipe transaksi & bulan ini
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = typeFilter == "all", onClick = { typeFilter = "all" }, label = { Text("Semua", fontSize = 10.sp) })
        FilterChip(selected = typeFilter == "income", onClick = { typeFilter = "income" }, label = { Text("+ Masuk", fontSize = 10.sp) })
        FilterChip(selected = typeFilter == "expense", onClick = { typeFilter = "expense" }, label = { Text("− Keluar", fontSize = 10.sp) })
        val thisYm = java.time.LocalDate.now().toString().take(7)
        FilterChip(
            selected = selectedMonth == thisYm,
            onClick = { dateFrom = ""; dateTo = ""; selectedMonth = if (selectedMonth == thisYm) "Semua" else thisYm },
            label = { Text("Bulan Ini", fontSize = 10.sp) }
        )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Cari transaksi...") }, modifier = Modifier.weight(1f), singleLine = true)
        OutlinedButton(onClick = { importLauncher.launch(arrayOf("text/csv", "text/*", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) }) {
            Text("\u2191 Impor", fontSize = 11.sp)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = dateFrom, onValueChange = { dateFrom = it }, label = { Text("Dari (YYYY-MM-DD)", fontSize = 10.sp) }, modifier = Modifier.weight(1f), singleLine = true)
        OutlinedTextField(value = dateTo, onValueChange = { dateTo = it }, label = { Text("Sampai (YYYY-MM-DD)", fontSize = 10.sp) }, modifier = Modifier.weight(1f), singleLine = true)
    }
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        months.forEach { m ->
            FilterChip(selected = !hasRange && selectedMonth == m, onClick = { dateFrom = ""; dateTo = ""; selectedMonth = m }, label = { Text(m, fontSize = 10.sp) })
        }
    }
    txs.take(100).forEach { rec ->
        val d = rec.data
        val type = txTypeOf(d)
        val amt = d.optDouble("amount_idr", d.optDouble("amount", 0.0))
        val col = if (type == "income") TrilogyColors.Ok else if (type == "transfer") TrilogyColors.Secondary else TrilogyColors.Danger
        Card(
            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().clickable { editingTx = rec }
        ) {
            Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(d.optString("item_name", d.optString("counterparty", type)), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text("${d.optString("account_name", "Belum Ditentukan")} · ${d.optString("occurred_at", "").take(16)}", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                }
                Text("${if (type == "income") "+" else "− "}${KeuanganCalc.formatRp(amt, privacyMode)}", fontWeight = FontWeight.Bold, color = col, fontSize = 13.sp, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
            }
        }
    }

    editingTx?.let { rec ->
        var editItem by remember(rec.syncId) { mutableStateOf(rec.data.optString("item_name", "")) }
        var editAmt by remember(rec.syncId) { mutableStateOf(rec.data.optDouble("amount_idr", rec.data.optDouble("amount", 0.0)).toLong().toString()) }
        var editAcc by remember(rec.syncId) { mutableStateOf(rec.data.optString("account_name", "")) }
        AlertDialog(
            onDismissRequest = { editingTx = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Edit / Hapus Transaksi", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editItem, onValueChange = { editItem = it }, label = { Text("Nama / Item") }, singleLine = true)
                    OutlinedTextField(value = editAmt, onValueChange = { editAmt = it }, label = { Text("Nominal (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(value = editAcc, onValueChange = { editAcc = it }, label = { Text("Akun Simpanan") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val valNum = editAmt.replace(".", "").replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (valNum > 0.0) {
                            val next = JSONObject(rec.data.toString())
                                .put("item_name", editItem.trim())
                                .put("amount", valNum)
                                .put("amount_idr", valNum)
                                .put("account_name", editAcc.trim().ifEmpty { "Belum Ditentukan" })
                            repo.upsertLocalEdit("keuangan", "transactions", rec.syncId, next)
                            editingTx = null
                            onDataChanged("Transaksi diperbarui.")
                        } else {
                            android.widget.Toast.makeText(ctx, "Nominal harus lebih dari 0.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        pendingDeleteTx = rec
                        editingTx = null
                    }) { Text("Hapus", color = TrilogyColors.Danger) }
                    TextButton(onClick = { editingTx = null }) { Text("Batal") }
                }
            }
        )
    }
    pendingDeleteTx?.let { rec ->
        ConfirmDeleteDialog(
            title = "Hapus Transaksi?",
            message = "Transaksi '${rec.data.optString("item_name", "ini")}' akan dihapus (siap sync).",
            onConfirm = {
                repo.softDelete("keuangan", "transactions", rec.syncId)
                onDataChanged("Transaksi dihapus (siap sync).")
                pendingDeleteTx = null
            },
            onDismiss = { pendingDeleteTx = null }
        )
    }
}
