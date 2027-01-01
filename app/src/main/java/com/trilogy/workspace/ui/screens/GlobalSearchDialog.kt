package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

private fun safeStr(obj: org.json.JSONObject, key: String, fallback: String = ""): String {
    if (obj.isNull(key)) return fallback
    val v = obj.optString(key, fallback).trim()
    return if (v.isBlank() || v == "null") fallback else v
}

private data class GlobalHit(
    val moduleKey: String,
    val badge: String,
    val color: Color,
    val title: String,
    val subtitle: String,
)

/**
 * Pencarian Lintas Modul (setara Ctrl+K pada Mode Dalam di PC).
 */
@Composable
fun GlobalSearchDialog(
    repo: LocalRepository,
    revision: Int,
    onDismiss: () -> Unit,
    onSelectModule: (String) -> Unit,
    onDataChanged: () -> Unit = {},
    onOpenTool: (String) -> Unit = {},
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty().trim()
            if (spoken.isNotBlank()) {
                query = if (query.lowercase().startsWith("/plan ") || query.lowercase().startsWith("/tx ") || query.lowercase().startsWith("/note ")) {
                    query.substringBefore(" ") + " " + spoken
                } else {
                    "/plan $spoken"
                }
            }
        }
    }

    val qTrim = query.trim()
    val qLow = qTrim.lowercase()
    val quickCmd: Triple<String, String, Color>? = when {
        qLow.startsWith("/tx ") -> Triple("tx", qTrim.drop(4).trim(), TrilogyColors.KeuanganOrange)
        qLow.startsWith("k:") -> Triple("tx", qTrim.drop(2).trim(), TrilogyColors.KeuanganOrange)
        qLow.startsWith("/plan ") -> Triple("plan", qTrim.drop(6).trim(), TrilogyColors.PlanerRed)
        qLow.startsWith("t:") -> Triple("plan", qTrim.drop(2).trim(), TrilogyColors.PlanerRed)
        qLow.startsWith("/note ") -> Triple("note", qTrim.drop(6).trim(), TrilogyColors.CatatanYellow)
        qLow.startsWith("c:") -> Triple("note", qTrim.drop(2).trim(), TrilogyColors.CatatanYellow)
        qLow == ">kalender" || qLow == "/kalender" -> Triple("tool_calendar", "Buka Kalender Terpadu (3 Layer)", TrilogyColors.Secondary)
        qLow == ">insight" || qLow == "/insight" -> Triple("tool_insights", "Buka Smart Insight Lokal", TrilogyColors.Ok)
        qLow == ">aturan" || qLow == "/aturan" -> Triple("tool_automations", "Cek Aturan Otomatis (IF → THEN)", TrilogyColors.Warn)
        qLow == ">backup" || qLow == "/backup" -> Triple("tool_backup", "Export Backup 1 Paket (.trilogy)", TrilogyColors.Secondary)
        qLow == ">jam" || qLow == "/jam" -> Triple("tool_clock", "Buka Jam Bulat 2 Lapis (Dual-Ring)", TrilogyColors.Ok)
        else -> null
    }

    fun executeQuickAdd(kind: String, raw: String) {
        if (raw.isBlank()) return
        val nowIso = Instant.now().toString()
        when (kind) {
            "tool_calendar" -> { onOpenTool("calendar"); return }
            "tool_insights" -> { onOpenTool("insights"); return }
            "tool_automations" -> { onOpenTool("automations"); return }
            "tool_backup" -> { onOpenTool("backup"); return }
            "tool_clock" -> { onOpenTool("clock"); return }
            "tx" -> {
                val isIncome = raw.startsWith("+")
                val cleaned = raw.removePrefix("+").trim()
                val parts = cleaned.split(Regex("\\s+"), limit = 2)
                val amtToken = parts.firstOrNull().orEmpty().lowercase()
                val amount = when {
                    amtToken.endsWith("rb") -> (amtToken.dropLast(2).toDoubleOrNull() ?: 0.0) * 1000.0
                    amtToken.endsWith("k") -> (amtToken.dropLast(1).toDoubleOrNull() ?: 0.0) * 1000.0
                    amtToken.endsWith("jt") -> (amtToken.dropLast(2).toDoubleOrNull() ?: 0.0) * 1_000_000.0
                    else -> parseMoneyAmount(amtToken)
                }.toLong()
                val note = if (parts.size > 1) parts[1].trim() else "Transaksi Cepat"
                if (amount <= 0L) {
                    Toast.makeText(context, "Nominal tidak valid. Contoh: /tx 25000 kopi", Toast.LENGTH_SHORT).show()
                    return
                }
                val sid = "tx_${UUID.randomUUID().toString().take(8)}"
                val data = JSONObject()
                    .put("tx_type", if (isIncome) "income" else "expense")
                    .put("type", if (isIncome) "income" else "expense")
                    .put("amount", amount)
                    .put("amount_idr", amount)
                    .put("currency", "Rp")
                    .put("item_name", note)
                    .put("notes", note)
                    .put("account_name", "Belum Ditentukan")
                    .put("occurred_at", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                    .put("updated_at", nowIso)
                repo.upsertLocalEdit("keuangan", "transactions", sid, data)
                Toast.makeText(context, "Transaksi dicatat: ${if (isIncome) "+" else "-"}Rp $amount", Toast.LENGTH_SHORT).show()
                onDataChanged()
                onSelectModule("keuangan")
                onDismiss()
            }
            "plan" -> {
                val sid = "plan_${UUID.randomUUID().toString().take(8)}"
                var titleText = raw
                val lower = raw.lowercase()
                val targetDate = when {
                    Regex("\\blusa\\b").containsMatchIn(lower) -> LocalDate.now().plusDays(2)
                    Regex("\\bbesok\\b").containsMatchIn(lower) -> LocalDate.now().plusDays(1)
                    else -> LocalDate.now()
                }
                val timeMatch = Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b").find(raw)
                val targetTime = if (timeMatch != null) {
                    "${timeMatch.groupValues[1].padStart(2, '0')}:${timeMatch.groupValues[2]}"
                } else "09:00"
                val priority = when {
                    Regex("!tinggi\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> "Tinggi"
                    Regex("!rendah\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> "Rendah"
                    Regex("!sedang\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw) -> "Sedang"
                    else -> "Normal"
                }
                val catMatch = Regex("#([\\w-]+)").find(raw)
                val categoryName = catMatch?.groupValues?.get(1) ?: ""
                val recMatch = Regex("@(harian|mingguan|bulanan)\\b", RegexOption.IGNORE_CASE).find(raw)
                val recurrence = when (recMatch?.groupValues?.get(1)?.lowercase()) {
                    "harian" -> "Harian"
                    "mingguan" -> "Mingguan"
                    "bulanan" -> "Bulanan"
                    else -> "Tidak"
                }
                titleText = titleText
                    .replace(Regex("\\b(besok|lusa)\\b", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\b([01]?\\d|2[0-3]):([0-5]\\d)\\b"), "")
                    .replace(Regex("!(tinggi|sedang|rendah)\\b", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("#[\\w-]+"), "")
                    .replace(Regex("@(harian|mingguan|bulanan)\\b", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .ifBlank { raw }
                val data = JSONObject()
                    .put("name", titleText)
                    .put("status", "Not Started")
                    .put("plan_type", "Tanpa Tenggat")
                    .put("priority", priority)
                    .put("recurrence", recurrence)
                    .put("target_datetime", "$targetDate $targetTime")
                    .put("updated_at", nowIso)
                if (categoryName.isNotBlank()) data.put("category_name", categoryName)
                repo.upsertLocalEdit("planer", "plans", sid, data)
                Toast.makeText(context, "Rencana dibuat: $titleText ($targetDate $targetTime)", Toast.LENGTH_SHORT).show()
                onDataChanged()
                onSelectModule("planer")
                onDismiss()
            }
            "note" -> {
                val parts = raw.split("|", limit = 2)
                val title = parts[0].trim().ifBlank { "Catatan Cepat" }
                val body = if (parts.size > 1) parts[1].trim() else ""
                val nbs = repo.list("catatan", "notebooks")
                val inboxNb = nbs.firstOrNull {
                    it.data.optString("title", it.data.optString("name", "")).equals("Inbox", true)
                } ?: run {
                    val nbId = "nb-inbox"
                    val nbObj = JSONObject()
                        .put("uid", nbId)
                        .put("title", "Inbox")
                        .put("name", "Inbox")
                        .put("is_locked", 0)
                        .put("updated_at", nowIso)
                    repo.upsertLocalEdit("catatan", "notebooks", nbId, nbObj)
                    com.trilogy.workspace.data.LocalRecord("catatan", "notebooks", nbId, nbObj, nowIso, true)
                }
                val notesList = repo.list("catatan", "notes")
                val inboxNote = notesList.firstOrNull {
                    it.data.optString("notebook_uid", "") == inboxNb.syncId &&
                        it.data.optString("title", "").equals("Quick Notes", true)
                } ?: run {
                    val nId = "note-inbox-quick"
                    val nObj = JSONObject()
                        .put("uid", nId)
                        .put("title", "Quick Notes")
                        .put("notebook_uid", inboxNb.syncId)
                        .put("updated_at", nowIso)
                    repo.upsertLocalEdit("catatan", "notes", nId, nObj)
                    com.trilogy.workspace.data.LocalRecord("catatan", "notes", nId, nObj, nowIso, true)
                }
                val sid = "page-${UUID.randomUUID().toString().take(12)}"
                val data = JSONObject()
                    .put("uid", sid)
                    .put("title", title)
                    .put("content_text", body)
                    .put("content", body)
                    .put("note_uid", inboxNote.syncId)
                    .put("notebook_uid", inboxNb.syncId)
                    .put("status", "Draft")
                    .put("updated_at", nowIso)
                repo.upsertLocalEdit("catatan", "pages", sid, data)
                if (body.isNotBlank()) {
                    val bid = "mob-body-$sid"
                    val pbObj = JSONObject()
                        .put("uid", bid)
                        .put("page_uid", sid)
                        .put("updated_at", nowIso)
                    CatatanBlockAdapter.applyDualSchemaToBlock(pbObj, "plain", body, 0)
                    repo.upsertLocalEdit("catatan", "page_blocks", bid, pbObj)
                }
                Toast.makeText(context, "Catatan disimpan ke Inbox: $title", Toast.LENGTH_SHORT).show()
                onDataChanged()
                onSelectModule("catatan")
                onDismiss()
            }
        }
    }

    val hits = remember(query, revision) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else buildList {
            repo.list("planer", "plans").forEach { r ->
                val name = r.data.optString("name", "")
                val desc = r.data.optString("description", "")
                if (name.lowercase().contains(q) || desc.lowercase().contains(q)) {
                    add(
                        GlobalHit(
                            "planer", "PLANER", TrilogyColors.PlanerRed,
                            name.ifBlank { "Rencana" },
                            safeStr(r.data, "target_datetime", safeStr(r.data, "status", ""))
                        )
                    )
                }
            }
            repo.list("keuangan", "transactions").forEach { r ->
                val notes = safeStr(r.data, "notes", "")
                val cat = safeStr(r.data, "category_name", "")
                val party = safeStr(r.data, "party", "")
                if (notes.lowercase().contains(q) || cat.lowercase().contains(q) || party.lowercase().contains(q)) {
                    add(
                        GlobalHit(
                            "keuangan", "UANG", TrilogyColors.KeuanganOrange,
                            notes.ifBlank { party.ifBlank { cat.ifBlank { "Transaksi" } } },
                            "${safeStr(r.data, "account_name", "Belum Ditentukan")} · Rp ${r.data.optLong("amount_idr", r.data.optLong("amount", 0L))}"
                        )
                    )
                }
            }
            val lockedNbIds = repo.list("catatan", "notebooks").filter { nb ->
                val v = nb.data.opt("is_locked")
                v == true || v == 1 || v == "1" || v.toString().equals("true", ignoreCase = true)
            }.map { it.syncId }.toSet()
            val noteToNb = repo.list("catatan", "notes").associate {
                it.syncId to it.data.optString("notebook_uid", "")
            }
            repo.list("catatan", "pages").forEach { r ->
                val rawNbUid = r.data.optString("notebook_uid", "")
                val nbUid = if (rawNbUid.isNotBlank() && rawNbUid != "null") rawNbUid
                else noteToNb[r.data.optString("note_uid", "")].orEmpty()
                val lockedFlag = r.data.opt("notebook_is_locked")
                val isFlagLocked = when (lockedFlag) {
                    is Boolean -> lockedFlag
                    is Number -> lockedFlag.toInt() != 0
                    is String -> lockedFlag == "1" || lockedFlag.equals("true", ignoreCase = true)
                    else -> false
                }
                if (!isFlagLocked && nbUid !in lockedNbIds) {
                    val title = r.data.optString("title", "")
                    val body = r.data.optString("content_text", r.data.optString("content", ""))
                    if (title.lowercase().contains(q) || body.lowercase().contains(q)) {
                        add(
                            GlobalHit(
                                "catatan", "NOTE", TrilogyColors.CatatanYellow,
                                title.ifBlank { "Halaman" },
                                "Diubah: ${r.updatedAt.take(10)}"
                            )
                        )
                    }
                }
            }
        }.take(25)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = { Text("Cari Lintas Modul", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari atau ketik /tx, /plan, /note…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan rencana Anda...")
                            }
                            try {
                                voiceLauncher.launch(intent)
                            } catch (_: Exception) {
                                Toast.makeText(context, "Input suara tidak tersedia di perangkat ini.", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Icon(Icons.Filled.Mic, contentDescription = "Suara ke Rencana", tint = TrilogyColors.PlanerRed)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (quickCmd != null) {
                    val (kind, payload, col) = quickCmd
                    val label = when (kind) {
                        "tx" -> "QUICK ADD KEUANGAN"
                        "plan" -> "QUICK ADD PLANER"
                        else -> "QUICK ADD CATATAN"
                    }
                    val desc = when (kind) {
                        "tx" -> payload.ifBlank { "Contoh: 25000 kopi atau +500rb gaji" }
                        "plan" -> payload.ifBlank { "Contoh: besok 09:00 rapat" }
                        else -> payload.ifBlank { "Contoh: judul | isi catatan" }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(TrilogyColors.BgCard)
                            .clickable { executeQuickAdd(kind, payload) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(label, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = col)
                        Text(desc, fontSize = 12.sp, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when {
                        quickCmd != null -> Text("Ketuk kartu di atas untuk langsung menyimpan.", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                        query.isBlank() -> Text(
                            "Tips Quick-Add:\n• /tx 25000 kopi gopay\n• /plan besok 09:00 rapat\n• /note Judul | Isi singkat",
                            fontSize = 11.sp,
                            color = TrilogyColors.TextMuted
                        )
                        hits.isEmpty() -> Text("Tidak ada hasil untuk \"$query\".", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                        else -> hits.forEach { hit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable {
                                        onSelectModule(hit.moduleKey)
                                        onDismiss()
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    hit.badge,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = hit.color
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(hit.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(hit.subtitle, fontSize = 10.sp, color = TrilogyColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}
