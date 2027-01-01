package com.trilogy.workspace.ui.screens

import androidx.activity.compose.BackHandler

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.ViewKanban
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.data.LocalRecord
import com.trilogy.workspace.data.LocalRepository
import com.trilogy.workspace.data.TrilogySyncBridge
import androidx.compose.ui.tooling.preview.Preview
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyTheme
import org.json.JSONObject
import androidx.compose.ui.geometry.Size
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private fun isTruthy(v: Any?): Boolean = when (v) {
    is Boolean -> v
    is Number -> v.toInt() != 0
    is String -> v == "1" || v.equals("true", ignoreCase = true)
    else -> false
}

private fun stripHtml(raw: String): String {
    if (!raw.contains("<")) return raw
    return raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p>|</div>|</li>|</tr>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

private fun sha256Hex(input: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
}

private fun verifyNotebookPassword(nbData: JSONObject, entered: String): Boolean {
    val hash = nbData.optString("password_hash", nbData.optString("lock_hash", "")).trim()
    val plain = nbData.optString("password", nbData.optString("lock_pin", "")).trim()
    if (hash.isNotEmpty()) {
        // Accept direct SHA-256 match or salted "salt$hash" check if needed
        return sha256Hex(entered).equals(hash, ignoreCase = true) ||
            hash.equals(entered, ignoreCase = false)
    }
    if (plain.isNotEmpty()) return entered == plain
    // If desktop did not include hash in payload, require non-empty input to acknowledge unlock
    return entered.isNotEmpty()
}

/**
 * Rebound with Pride (Catatan) — Drill-down Native Compose:
 * Notebooks -> Notes (Grup) -> Pages -> Editor Halaman + Dukungan Notebook Terkunci.
 */
@Composable
fun CatatanScreen(
    repo: LocalRepository,
    revision: Int,
    onDataChanged: (String) -> Unit
) {
    val notebooks = remember(revision) {
        repo.list("catatan", "notebooks")
            .sortedBy { it.data.optString("title", it.data.optString("name", "")).lowercase() }
    }
    val notes = remember(revision) { repo.list("catatan", "notes") }
    val pages = remember(revision) {
        repo.list("catatan", "pages")
            .sortedByDescending { it.updatedAt }
    }
    val blocks = remember(revision) { repo.list("catatan", "page_blocks") }

    var selectedNotebook by remember { mutableStateOf<LocalRecord?>(null) }
    var selectedNote by remember { mutableStateOf<LocalRecord?>(null) }
    var selectedPage by remember { mutableStateOf<LocalRecord?>(null) }
    var unlockedNotebookIds by remember { mutableStateOf(setOf<String>()) }
    var lastUnlockTouchMs by remember { mutableStateOf(0L) }
    var lockPromptNotebook by remember { mutableStateOf<LocalRecord?>(null) }



    // Auto-lock unlocked private notebooks after 5 minutes of inactivity (parity with PC _setup_auto_lock)
    androidx.compose.runtime.LaunchedEffect(unlockedNotebookIds, lastUnlockTouchMs) {
        if (unlockedNotebookIds.isNotEmpty() && lastUnlockTouchMs > 0L) {
            kotlinx.coroutines.delay(5 * 60 * 1000L)
            if (System.currentTimeMillis() - lastUnlockTouchMs >= 5 * 60 * 1000L) {
                unlockedNotebookIds = emptySet()
            }
        }
    }
    var lockError by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showNewDialog by remember { mutableStateOf(false) }
    var showQuickCapture by remember { mutableStateOf(false) }
    var showGraph by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    var showReader by remember { mutableStateOf(false) }
    var showPdfIndex by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Pair<String, LocalRecord>?>(null) } // table to record
    var lockConfigNotebook by remember { mutableStateOf<LocalRecord?>(null) }
    var selectedTags by remember { mutableStateOf(setOf<String>()) }
    var selectedStatusFilter by remember { mutableStateOf("Semua") }
    var pageSortMode by remember { mutableStateOf("Terbaru") }
    var gridViewMode by remember { mutableStateOf(false) }
    var movePageTarget by remember { mutableStateOf<LocalRecord?>(null) }
    var headerCollapsed by remember { mutableStateOf(false) }
    var editorHasUnsaved by remember { mutableStateOf(false) }
    var showUnsavedConfirm by remember { mutableStateOf(false) }
    var showBacklinksDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedPage != null || selectedNote != null || selectedNotebook != null) {
        when {
            selectedPage != null -> {
                if (editorHasUnsaved) showUnsavedConfirm = true
                else {
                    headerCollapsed = false
                    selectedPage = null
                }
            }
            selectedNote != null -> selectedNote = null
            selectedNotebook != null -> selectedNotebook = null
        }
    }

    val screenCtx = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val act = screenCtx as? Activity
        if (act?.intent?.getBooleanExtra("open_quick_inbox", false) == true) {
            showQuickCapture = true
            act.intent?.removeExtra("open_quick_inbox")
        }
    }
    val importNbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val raw = screenCtx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (raw.isNotBlank()) {
                    CatatanExportHelper.importNotebookBundle(raw) { tbl, sid, data ->
                        repo.upsertLocalEdit("catatan", tbl, sid, data)
                    }.onSuccess { cnt ->
                        onDataChanged("$cnt item notebook berhasil diimpor!")
                    }.onFailure { err ->
                        Toast.makeText(screenCtx, "Gagal impor: ${err.message}", Toast.LENGTH_LONG).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(screenCtx, "Gagal membaca file: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Keep selected items synced after dataRevision changes
    val currentPage = selectedPage?.let { sp -> pages.firstOrNull { it.syncId == sp.syncId } ?: sp }
    val currentNote = selectedNote?.let { sn -> notes.firstOrNull { it.syncId == sn.syncId } ?: sn }
    val currentNotebook = selectedNotebook?.let { sb -> notebooks.firstOrNull { it.syncId == sb.syncId } ?: sb }

    val pageTitleLabel = when {
        currentPage != null -> currentPage.data.optString("title", "Halaman")
        currentNote != null -> currentNote.data.optString("title", currentNote.data.optString("name", "Catatan"))
        currentNotebook != null -> currentNotebook.data.optString("title", currentNotebook.data.optString("name", "Notebook"))
        else -> "REBOUND WITH PRIDE"
    }

    val trueBreadcrumb = remember(currentPage, notes, notebooks) {
        if (currentPage == null) return@remember ""
        val pNoteUid = currentPage.data.optString("note_uid", "")
        val pNoteId = currentPage.data.optString("note_id", "")
        val parentNote = notes.firstOrNull {
            (pNoteUid.isNotEmpty() && it.syncId == pNoteUid) ||
                (pNoteId.isNotEmpty() && it.data.optString("id", "") == pNoteId)
        }
        val pNbUid = currentPage.data.optString("notebook_uid", parentNote?.data?.optString("notebook_uid", "") ?: "")
        val parentNb = notebooks.firstOrNull { pNbUid.isNotEmpty() && it.syncId == pNbUid }
        listOfNotNull(
            parentNb?.data?.optString("title", parentNb.data.optString("name", ""))?.takeIf { it.isNotBlank() && it != "null" },
            parentNote?.data?.optString("title", parentNote.data.optString("name", ""))?.takeIf { it.isNotBlank() && it != "null" },
        ).joinToString(" \u203A ")
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (headerCollapsed && currentPage != null) {
            OutlinedButton(
                onClick = { headerCollapsed = false },
                modifier = Modifier.fillMaxWidth()
            ) { Text("\u25BC Tampilkan Header: $pageTitleLabel", fontSize = 11.sp, maxLines = 1) }
        } else {
        // Header with Back button & Add button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (currentNotebook != null || currentNote != null || currentPage != null) {
                    IconButton(
                        onClick = {
                            when {
                                currentPage != null -> {
                                    if (editorHasUnsaved) {
                                        showUnsavedConfirm = true
                                    } else {
                                        headerCollapsed = false
                                        selectedPage = null
                                    }
                                }
                                currentNote != null -> selectedNote = null
                                else -> selectedNotebook = null
                            }
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Kembali", tint = TrilogyColors.TextPrimary)
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Column {
                    Text(
                        pageTitleLabel,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TrilogyColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            currentPage != null -> trueBreadcrumb.ifEmpty { "Editor Halaman" }
                            currentNote != null -> "Daftar Halaman"
                            currentNotebook != null -> "Kelompok Catatan"
                            else -> {
                                val lockedCnt = notebooks.count { isTruthy(it.data.opt("is_locked")) }
                                if (lockedCnt > 0) "${notebooks.size} notebook · $lockedCnt terkunci · ${pages.size} halaman"
                                else "${notebooks.size} notebook · ${pages.size} halaman"
                            }
                        },
                        fontSize = 11.sp,
                        color = TrilogyColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (currentPage != null) {
                val backlinks = remember(currentPage.syncId, revision) {
                    TrilogySyncBridge.getCatatanBacklinks(repo, currentPage.syncId)
                }
                if (backlinks.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showBacklinksDialog = true },
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    ) {
                        Text(
                            "Ditautkan oleh ${backlinks.size} item lintas modul (lihat)",
                            fontSize = 11.sp,
                            color = TrilogyColors.Secondary,
                        )
                    }
                }
                if (showBacklinksDialog) {
                    AlertDialog(
                        onDismissRequest = { showBacklinksDialog = false },
                        containerColor = TrilogyColors.BgSurface,
                        title = { Text("Terkait di Modul Lain", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                backlinks.forEach { bl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(TrilogyColors.BgCard)
                                            .padding(10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("[${bl.moduleLabel}] ${bl.title}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                                            Text(bl.detail, fontSize = 11.sp, color = TrilogyColors.TextMuted)
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { showBacklinksDialog = false }) { Text("Tutup") } }
                    )
                }
                TextButton(onClick = { headerCollapsed = true }) {
                    Text("\u25B2", color = TrilogyColors.Secondary, fontSize = 14.sp)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (currentNote != null) {
                        IconButton(onClick = { showReader = true }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Filled.AutoStories, contentDescription = "Mode Baca", tint = TrilogyColors.Secondary, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = { showTrash = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.RestoreFromTrash, contentDescription = "Sampah & Pulihkan", tint = TrilogyColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { showGraph = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Hub, contentDescription = "Knowledge Graph", tint = TrilogyColors.CatatanYellow, modifier = Modifier.size(18.dp))
                    }
                    Button(
                        onClick = { showNewDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.CatatanYellow),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Tambah", tint = TrilogyColors.BgRoot, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            when {
                                currentNote != null -> "Halaman"
                                currentNotebook != null -> "Grup"
                                else -> "Notebook"
                            },
                            color = TrilogyColors.BgRoot,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        } // end header toggle

        if (currentPage == null) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari notebook atau halaman…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }

        // Content area based on drill-down level
        when {
            currentPage != null -> {
                val pageBlocks = blocks.filter {
                    val pUid = it.data.optString("page_uid", "")
                    val pId = it.data.optString("page_id", "")
                    pUid == currentPage.syncId || (pId.isNotEmpty() && pId == currentPage.data.optString("id", ""))
                }.sortedWith(compareBy({ it.data.optInt("order_index", 0) }, { it.updatedAt }))
                val ctxSend = LocalContext.current
                PageEditorView(
                    page = currentPage,
                    blocks = pageBlocks,
                    otherPages = pages.filter {
                        it.syncId != currentPage.syncId &&
                            (!isTruthy(it.data.opt("notebook_is_locked")) || unlockedNotebookIds.contains(it.data.optString("notebook_uid", "")))
                    },
                    onSave = { newTitle, newBody ->
                        val prevTitle = currentPage.data.optString("title", "")
                        val prevBody = stripHtml(currentPage.data.optString("content_text", currentPage.data.optString("content", "")))
                        CatatanHistoryHelper.saveSnapshot(ctxSend, currentPage.syncId, prevTitle, prevBody)
                        val next = JSONObject(currentPage.data.toString())
                        next.put("title", newTitle)
                        next.put("content_text", newBody)
                        if (!next.has("content") || !next.optString("content", "").contains("<")) {
                            next.put("content", newBody)
                        }
                        repo.upsertLocalEdit("catatan", "pages", currentPage.syncId, next)
                        onDataChanged("Halaman '$newTitle' disimpan (snapshot riwayat dibuat).")
                    },
                    onTogglePin = {
                        val next = JSONObject(currentPage.data.toString())
                        val nextPin = !isTruthy(currentPage.data.opt("is_pinned"))
                        next.put("is_pinned", if (nextPin) 1 else 0)
                        repo.upsertLocalEdit("catatan", "pages", currentPage.syncId, next)
                        onDataChanged(if (nextPin) "Halaman disematkan." else "Sematkan dilepas.")
                    },
                    onOpenReader = { showReader = true },
                    onSendChecklistToPlanner = { pageTitle, bodyText ->
                        val items = bodyText.lines()
                            .map { it.trim() }
                            .filter { it.startsWith("☐ ") }
                            .map { it.removePrefix("☐ ").trim() }
                            .filter { it.isNotEmpty() }
                        if (items.isEmpty()) {
                            Toast.makeText(ctxSend, "Tidak ada item checklist (☐) aktif.", Toast.LENGTH_SHORT).show()
                        } else {
                            items.forEach { taskTitle ->
                                val sid = "plan-${UUID.randomUUID().toString().take(12)}"
                                val data = JSONObject()
                                    .put("sync_id", sid)
                                    .put("name", taskTitle)
                                    .put("plan_type", "Tanpa Tenggat")
                                    .put("status", "Not Started")
                                    .put("progress", 0)
                                    .put("target_datetime", LocalDate.now().toString())
                                    .put("description", "Dari catatan: $pageTitle")
                                    .put("linked_page_id", currentPage.syncId)
                                    .put("linked_page_title", pageTitle)
                                repo.upsertLocalEdit("planer", "plans", sid, data)
                            }
                            onDataChanged("${items.size} item checklist dikirim ke Planner!")
                        }
                    },
                    onAddBlock = { blockType, content ->
                        val bid = "blk-${UUID.randomUUID().toString().take(12)}"
                        val maxOrder = pageBlocks.maxOfOrNull { it.data.optInt("order_index", 0) } ?: -1
                        val obj = JSONObject()
                            .put("uid", bid)
                            .put("page_uid", currentPage.syncId)
                            .put("block_type", blockType)
                            .put("content", content)
                            .put("order_index", maxOrder + 1)
                            .put("updated_at", Instant.now().toString())
                        repo.upsertLocalEdit("catatan", "page_blocks", bid, obj)
                        onDataChanged("Blok '$blockType' ditambahkan ke halaman.")
                    },
                    onUpdateBlock = { blk, newContent ->
                        val next = JSONObject(blk.data.toString())
                            .put("content", newContent)
                            .put("updated_at", Instant.now().toString())
                        repo.upsertLocalEdit("catatan", "page_blocks", blk.syncId, next)
                        onDataChanged("Blok diperbarui.")
                    },
                    onMoveBlock = { blk, delta ->
                        val idx = pageBlocks.indexOfFirst { it.syncId == blk.syncId }
                        val targetIdx = idx + delta
                        if (idx >= 0 && targetIdx in pageBlocks.indices) {
                            val reordered = pageBlocks.toMutableList()
                            val moved = reordered.removeAt(idx)
                            reordered.add(targetIdx, moved)
                            reordered.forEachIndexed { i, rec ->
                                val next = JSONObject(rec.data.toString()).put("order_index", i)
                                repo.upsertLocalEdit("catatan", "page_blocks", rec.syncId, next)
                            }
                            onDataChanged("Urutan blok diubah.")
                        }
                    },
                    onDeleteBlock = { bid ->
                        val blk = pageBlocks.firstOrNull { it.syncId == bid }
                        if (blk != null && blk.data.optString("block_type", "") == "audio_memo") {
                            try {
                                val raw = blk.data.optString("content", blk.data.optString("data_json", ""))
                                val path = JSONObject(raw).optString("path", "")
                                if (path.isNotBlank()) java.io.File(path).delete()
                            } catch (_: Exception) {
                            }
                        }
                        repo.softDelete("catatan", "page_blocks", bid)
                        onDataChanged("Blok dihapus.")
                    },
                    onDeletePage = {
                        repo.softDelete("catatan", "pages", currentPage.syncId)
                        selectedPage = null
                        onDataChanged("Halaman dihapus (bisa dipulihkan dari Sampah).")
                    },
                    onSaveOtherPage = { otherRec, newBody ->
                        val next = JSONObject(otherRec.data.toString()).put("content_text", newBody)
                        if (!next.has("content") || !next.optString("content", "").contains("<")) next.put("content", newBody)
                        repo.upsertLocalEdit("catatan", "pages", otherRec.syncId, next)
                        onDataChanged("Halaman pendamping disimpan!")
                    },
                    onSendTableToKeuangan = { txTitle, amount ->
                        val txSid = "tx-${UUID.randomUUID().toString().take(12)}"
                        val txData = JSONObject()
                            .put("sync_id", txSid)
                            .put("tx_type", "expense")
                            .put("type", "expense")
                            .put("item_name", txTitle)
                            .put("description", txTitle)
                            .put("currency", "Rp")
                            .put("amount", amount)
                            .put("amount_idr", amount)
                            .put("category_name", "Catatan")
                            .put("category", "Catatan")
                            .put("account_name", "Belum Ditentukan")
                            .put("occurred_at", LocalDate.now().toString())
                            .put("tx_date", LocalDate.now().toString())
                        repo.upsertLocalEdit("keuangan", "transactions", txSid, txData)
                        onDataChanged("Pengeluaran Rp ${amount.toLong()} dikirim ke Keuangan!")
                    },
                    onDirtyStateChanged = { dirty -> editorHasUnsaved = dirty },
                    onStatusChanged = { newStatus ->
                        val next = JSONObject(currentPage.data.toString()).put("status", newStatus)
                        repo.upsertLocalEdit("catatan", "pages", currentPage.syncId, next)
                        onDataChanged("Status halaman: $newStatus.")
                    },
                    onDuplicatePage = { curTitle, curBody ->
                        val sid = "page-${UUID.randomUUID().toString().take(12)}"
                        val now = Instant.now().toString()
                        val clone = JSONObject(currentPage.data.toString())
                            .put("uid", sid)
                            .put("title", "$curTitle (Salinan)")
                            .put("content", curBody)
                            .put("content_text", curBody)
                            .put("updated_at", now)
                        repo.upsertLocalEdit("catatan", "pages", sid, clone)
                        onDataChanged("Halaman diduplikasi!")
                    },
                    onRequestMovePage = { movePageTarget = currentPage }
                )
            }

            searchQuery.isNotBlank() -> {
                val q = searchQuery.trim().lowercase()
                val matchedBlockPageUids = blocks.filter { b ->
                    val raw = b.data.optString("content", b.data.optString("data_json", ""))
                    raw.lowercase().contains(q)
                }.map { it.data.optString("page_uid", "") }.toSet()
                val matchedPages = pages.filter {
                    val d = it.data
                    val locked = isTruthy(d.opt("notebook_is_locked")) &&
                        !unlockedNotebookIds.contains(d.optString("notebook_uid", ""))
                    !locked && (
                        d.optString("title", "").lowercase().contains(q) ||
                            stripHtml(d.optString("content_text", d.optString("content", ""))).lowercase().contains(q) ||
                            it.syncId in matchedBlockPageUids
                        )
                }
                if (matchedPages.isEmpty()) {
                    CatatanEmptyCard("Tidak ada halaman yang cocok dengan \"$searchQuery\".")
                } else {
                    matchedPages.forEach { p ->
                        PageListCard(
                            rec = p,
                            highlightQuery = searchQuery.trim(),
                            matchedInBlock = p.syncId in matchedBlockPageUids
                        ) { selectedPage = p }
                    }
                }
            }

            currentNote != null -> {
                val notePagesAll = pages.filter {
                    it.data.optString("note_uid", "") == currentNote.syncId ||
                        (it.data.optString("note_id", "").isNotEmpty() &&
                            it.data.optString("note_id", "") == currentNote.data.optString("id", ""))
                }
                val tags = remember(notePagesAll) {
                    val tagRegex = Regex("#[A-Za-z0-9_]+")
                    val found = notePagesAll.flatMap { p ->
                        val raw = p.data.optString("title", "") + " " + p.data.optString("content_text", p.data.optString("content", ""))
                        tagRegex.findAll(raw).map { it.value.lowercase() }.toList()
                    }.distinct().sorted()
                    listOf("Semua") + found
                }
                if (tags.size > 1) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedTags.isEmpty(),
                            onClick = { selectedTags = emptySet() },
                            label = { Text("Semua", fontSize = 10.sp) }
                        )
                        tags.filter { it != "Semua" }.forEach { tg ->
                            val isOn = tg in selectedTags
                            FilterChip(
                                selected = isOn,
                                onClick = {
                                    selectedTags = if (isOn) selectedTags - tg else selectedTags + tg
                                },
                                label = { Text(tg, fontSize = 10.sp) }
                            )
                        }
                    }
                }
                // Sort, Status filter & List/Grid toggle
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Terbaru", "A–Z", "Status").forEach { sm ->
                        FilterChip(
                            selected = pageSortMode == sm,
                            onClick = { pageSortMode = sm },
                            label = { Text(sm, fontSize = 10.sp) }
                        )
                    }
                    FilterChip(
                        selected = gridViewMode,
                        onClick = { gridViewMode = !gridViewMode },
                        label = { Text(if (gridViewMode) "Grid" else "List", fontSize = 10.sp) }
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Semua", "Draft", "Selesai", "Arsip").forEach { st ->
                        FilterChip(
                            selected = selectedStatusFilter == st,
                            onClick = { selectedStatusFilter = st },
                            label = { Text(st, fontSize = 10.sp) }
                        )
                    }
                }
                val filteredByTag = if (selectedTags.isEmpty()) notePagesAll else notePagesAll.filter { p ->
                    val raw = (p.data.optString("title", "") + " " + p.data.optString("content_text", p.data.optString("content", ""))).lowercase()
                    selectedTags.all { tg -> raw.contains(tg) }
                }
                val filteredByStatus = if (selectedStatusFilter == "Semua") filteredByTag else filteredByTag.filter { p ->
                    p.data.optString("status", "Draft").ifBlank { "Draft" }.equals(selectedStatusFilter, true)
                }
                val notePages = when (pageSortMode) {
                    "A–Z" -> filteredByStatus.sortedBy { it.data.optString("title", "").lowercase() }
                    "Status" -> filteredByStatus.sortedBy { it.data.optString("status", "Draft") }
                    else -> filteredByStatus.sortedByDescending { it.updatedAt }
                }
                if (notePages.isEmpty()) {
                    CatatanEmptyCard("Belum ada halaman yang cocok di kelompok ini.")
                } else if (gridViewMode) {
                    notePages.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { p ->
                                Box(modifier = Modifier.weight(1f)) {
                                    PageListCard(p) { selectedPage = p }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    notePages.forEach { p ->
                        PageListCard(p) { selectedPage = p }
                    }
                }
            }

            currentNotebook != null -> {
                val nbNotes = notes.filter {
                    it.data.optString("notebook_uid", "") == currentNotebook.syncId ||
                        (it.data.optString("notebook_id", "").isNotEmpty() &&
                            it.data.optString("notebook_id", "") == currentNotebook.data.optString("id", ""))
                }
                if (nbNotes.isEmpty()) {
                    CatatanEmptyCard("Belum ada kelompok catatan di notebook ini. Ketuk '+ Grup' untuk membuat.")
                } else {
                    nbNotes.forEach { n ->
                        val count = pages.count {
                            it.data.optString("note_uid", "") == n.syncId ||
                                (it.data.optString("note_id", "").isNotEmpty() &&
                                    it.data.optString("note_id", "") == n.data.optString("id", ""))
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { selectedNote = n },
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Folder, contentDescription = null, tint = TrilogyColors.Secondary)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        n.data.optString("title", n.data.optString("name", "(Tanpa judul)")),
                                        fontWeight = FontWeight.Bold,
                                        color = TrilogyColors.TextPrimary
                                    )
                                    Text("$count halaman", fontSize = 11.sp, color = TrilogyColors.TextMuted)
                                }
                                if (n.isDirty) {
                                    Text("Sync", fontSize = 10.sp, color = TrilogyColors.Warn, fontWeight = FontWeight.Bold)
                                }
                                IconButton(onClick = { renameTarget = "notes" to n }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename grup", tint = TrilogyColors.Secondary, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = {
                                        repo.softDelete("catatan", "notes", n.syncId)
                                        onDataChanged("Grup dihapus (siap sync).")
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Hapus grup", tint = TrilogyColors.Danger, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // Quick Capture Inbox button + Import JSON Bundle
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showQuickCapture = true },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Catatan Cepat → Inbox", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { importNbLauncher.launch(arrayOf("application/json", "*/*")) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Impor JSON", fontSize = 11.sp, color = TrilogyColors.TextPrimary, maxLines = 1)
                    }
                }
                val unlockedPdfNotesCount = remember(blocks, pages, unlockedNotebookIds) {
                    val unlockedIds = pages.filter {
                        !isTruthy(it.data.opt("notebook_is_locked")) || unlockedNotebookIds.contains(it.data.optString("notebook_uid", ""))
                    }.map { it.syncId }.toSet()
                    blocks.count { it.data.optString("block_type", "") == "pdf_note" && it.data.optString("page_uid", "") in unlockedIds }
                }
                if (unlockedPdfNotesCount > 0) {
                    OutlinedButton(
                        onClick = { showPdfIndex = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Ringkasan Anotasi PDF ($unlockedPdfNotesCount)", fontSize = 11.sp, color = TrilogyColors.Secondary)
                    }
                }

                // Pinned & Recent Pages quick strip
                val visibleUnlockedPages = pages.filter {
                    !isTruthy(it.data.opt("notebook_is_locked")) || unlockedNotebookIds.contains(it.data.optString("notebook_uid", ""))
                }
                val pinnedPages = visibleUnlockedPages.filter { isTruthy(it.data.opt("is_pinned")) }
                val recentPages = visibleUnlockedPages.filter { !isTruthy(it.data.opt("is_pinned")) }.take(4)
                if (pinnedPages.isNotEmpty() || recentPages.isNotEmpty()) {
                    Text(
                        if (pinnedPages.isNotEmpty()) "Disematkan & Terbaru" else "Terakhir Dibuka",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TrilogyColors.Secondary
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (pinnedPages + recentPages).take(6).forEach { rp ->
                            val isPin = isTruthy(rp.data.opt("is_pinned"))
                            FilterChip(
                                selected = isPin,
                                onClick = { selectedPage = rp },
                                label = {
                                    Text(
                                        (if (isPin) "📌 " else "") + rp.data.optString("title", "Halaman").take(16),
                                        fontSize = 10.sp
                                    )
                                }
                            )
                        }
                    }
                }

                // Global #tag filter strip lintas seluruh notebook
                val globalTags = remember(visibleUnlockedPages) {
                    val tagRegex = Regex("#[A-Za-z0-9_]+")
                    visibleUnlockedPages.flatMap { p ->
                        val raw = p.data.optString("title", "") + " " + p.data.optString("content_text", p.data.optString("content", ""))
                        tagRegex.findAll(raw).map { it.value.lowercase() }.toList()
                    }.distinct().sorted().take(12)
                }
                if (globalTags.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        globalTags.forEach { tg ->
                            FilterChip(
                                selected = false,
                                onClick = { searchQuery = tg },
                                label = { Text(tg, fontSize = 10.sp, color = TrilogyColors.CatatanYellow) }
                            )
                        }
                    }
                }
                if (notebooks.isEmpty()) {
                    CatatanEmptyCard("Belum ada notebook. Sinkronkan dari Cloud atau ketuk '+ Notebook'.")
                } else {
                    notebooks.forEach { nb ->
                        val locked = isTruthy(nb.data.opt("is_locked"))
                        val isUnlocked = !locked || unlockedNotebookIds.contains(nb.syncId)
                        val title = nb.data.optString("title", nb.data.optString("name", "(Tanpa nama)"))
                        val nbIcon = nb.data.optString("icon", "").takeIf { it.isNotBlank() && it != "null" }
                        val nbAccentHex = nb.data.optString("accent_color", "").takeIf { it.isNotBlank() && it != "null" }
                        val nbAccentColor = remember(nbAccentHex, locked) {
                            if (nbAccentHex != null) {
                                try { Color(android.graphics.Color.parseColor(nbAccentHex)) } catch (_: Exception) {
                                    if (locked) TrilogyColors.Warn else TrilogyColors.CatatanYellow
                                }
                            } else {
                                if (locked) TrilogyColors.Warn else TrilogyColors.CatatanYellow
                            }
                        }
                        val noteCount = notes.count {
                            it.data.optString("notebook_uid", "") == nb.syncId ||
                                (it.data.optString("notebook_id", "").isNotEmpty() &&
                                    it.data.optString("notebook_id", "") == nb.data.optString("id", ""))
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable {
                                if (locked && !isUnlocked) {
                                    lockError = ""
                                    lockPromptNotebook = nb
                                } else {
                                    if (locked) lastUnlockTouchMs = System.currentTimeMillis()
                                    selectedNotebook = nb
                                }
                            },
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                            border = BorderStroke(
                                1.dp,
                                nbAccentColor.copy(alpha = if (locked) 0.65f else 0.42f)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (nbIcon != null && !(locked && !isUnlocked)) {
                                    Text(nbIcon, fontSize = 20.sp)
                                } else {
                                    Icon(
                                        when {
                                            locked && !isUnlocked -> Icons.Filled.Lock
                                            locked -> Icons.Filled.LockOpen
                                            else -> Icons.Filled.Book
                                        },
                                        contentDescription = null,
                                        tint = nbAccentColor
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(title, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary)
                                    Text(
                                        if (locked && !isUnlocked) "Notebook terkunci · ketuk untuk membuka" else "$noteCount kelompok catatan",
                                        fontSize = 11.sp,
                                        color = TrilogyColors.TextMuted
                                    )
                                }
                                if (nb.isDirty) {
                                    Text("Sync", fontSize = 10.sp, color = TrilogyColors.Warn, fontWeight = FontWeight.Bold)
                                }
                                if (!locked || isUnlocked) {
                                    val ctxNb = LocalContext.current
                                    IconButton(
                                        onClick = {
                                            val nbNotesForExp = notes.filter { it.data.optString("notebook_uid", "") == nb.syncId }
                                            val nbPagesForExp = pages.filter { it.data.optString("notebook_uid", "") == nb.syncId }
                                            val nbPageIds = nbPagesForExp.map { it.syncId }.toSet()
                                            val nbBlocksForExp = blocks.filter { it.data.optString("page_uid", "") in nbPageIds }
                                            CatatanExportHelper.exportNotebookBundle(ctxNb, nb, nbNotesForExp, nbPagesForExp, nbBlocksForExp)
                                                .onSuccess { Toast.makeText(ctxNb, "Backup JSON: $it", Toast.LENGTH_LONG).show() }
                                                .onFailure { Toast.makeText(ctxNb, "Gagal ekspor: ${it.message}", Toast.LENGTH_SHORT).show() }
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Filled.Save, contentDescription = "Ekspor notebook JSON", tint = TrilogyColors.Ok, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { lockConfigNotebook = nb }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Filled.Lock, contentDescription = "Atur kunci notebook", tint = if (locked) TrilogyColors.Warn else TrilogyColors.TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { renameTarget = "notebooks" to nb }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Rename notebook", tint = TrilogyColors.Secondary, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            repo.softDelete("catatan", "notebooks", nb.syncId)
                                            onDataChanged("Notebook '$title' dihapus (siap sync).")
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Hapus notebook", tint = TrilogyColors.Danger, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Password dialog for locked notebooks
    lockPromptNotebook?.let { nb ->
        var pw by remember(nb.syncId) { mutableStateOf("") }
        var showPw by remember(nb.syncId) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { lockPromptNotebook = null },
            containerColor = TrilogyColors.BgSurface,
            title = {
                Text(
                    "Buka Notebook Terkunci",
                    color = TrilogyColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        nb.data.optString("title", nb.data.optString("name", "Notebook")),
                        fontSize = 13.sp,
                        color = TrilogyColors.Secondary
                    )
                    OutlinedTextField(
                        value = pw,
                        onValueChange = { pw = it; lockError = "" },
                        label = { Text("Password Notebook") },
                        singleLine = true,
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPw = !showPw }) {
                                Icon(
                                    if (showPw) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        }
                    )
                    if (lockError.isNotEmpty()) {
                        Text(lockError, fontSize = 11.sp, color = TrilogyColors.Danger)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (verifyNotebookPassword(nb.data, pw)) {
                            unlockedNotebookIds = unlockedNotebookIds + nb.syncId
                            lastUnlockTouchMs = System.currentTimeMillis()
                            selectedNotebook = nb
                            lockPromptNotebook = null
                        } else {
                            lockError = "Password notebook tidak cocok."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Buka") }
            },
            dismissButton = {
                TextButton(onClick = { lockPromptNotebook = null }) { Text("Batal") }
            }
        )
    }

    // Configure / Change / Remove notebook lock password directly on phone
    lockConfigNotebook?.let { nb ->
        var newPw by remember(nb.syncId) { mutableStateOf("") }
        var showPw by remember(nb.syncId) { mutableStateOf(false) }
        val isCurrentlyLocked = isTruthy(nb.data.opt("is_locked"))
        AlertDialog(
            onDismissRequest = { lockConfigNotebook = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text(if (isCurrentlyLocked) "Ubah / Buka Kunci Notebook" else "Kunci Notebook", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(nb.data.optString("title", nb.data.optString("name", "Notebook")), fontSize = 12.sp, color = TrilogyColors.Secondary)
                    OutlinedTextField(
                        value = newPw,
                        onValueChange = { newPw = it },
                        label = { Text("Password Baru") },
                        singleLine = true,
                        visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPw = !showPw }) {
                                Icon(if (showPw) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "Toggle password")
                            }
                        }
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newPw.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val next = JSONObject(nb.data.toString())
                            .put("is_locked", 1)
                            .put("password_hash", sha256Hex(newPw.trim()))
                        repo.upsertLocalEdit("catatan", "notebooks", nb.syncId, next)
                        unlockedNotebookIds = unlockedNotebookIds + nb.syncId
                        lockConfigNotebook = null
                        onDataChanged("Password notebook diperbarui (siap sync).")
                    }
                ) { Text("Simpan Kunci") }
            },
            dismissButton = {
                Row {
                    if (isCurrentlyLocked) {
                        TextButton(onClick = {
                            val next = JSONObject(nb.data.toString())
                                .put("is_locked", 0)
                                .put("password_hash", "")
                            repo.upsertLocalEdit("catatan", "notebooks", nb.syncId, next)
                            lockConfigNotebook = null
                            onDataChanged("Kunci notebook dihapus.")
                        }) { Text("Buka Permanen", color = TrilogyColors.Danger) }
                    }
                    TextButton(onClick = { lockConfigNotebook = null }) { Text("Batal") }
                }
            }
        )
    }

    // Rename Notebook / Grup dialog (with emoji & accent color customization for Notebooks)
    renameTarget?.let { (tbl, rec) ->
        var newTitle by remember(rec.syncId) {
            mutableStateOf(rec.data.optString("title", rec.data.optString("name", "")))
        }
        var pickedIcon by remember(rec.syncId) {
            mutableStateOf(rec.data.optString("icon", ""))
        }
        var pickedColor by remember(rec.syncId) {
            mutableStateOf(rec.data.optString("accent_color", ""))
        }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = TrilogyColors.BgSurface,
            title = {
                Text(
                    if (tbl == "notebooks") "Ubah Nama & Tema Notebook" else "Ubah Nama Grup",
                    color = TrilogyColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Nama Baru") },
                        singleLine = true
                    )
                    if (tbl == "notebooks") {
                        Text("Ikon Notebook", fontSize = 11.sp, color = TrilogyColors.Secondary)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("📓", "📚", "💼", "💡", "🎯", "🔥", "🧪", "💰").forEach { em ->
                                FilterChip(
                                    selected = pickedIcon == em,
                                    onClick = { pickedIcon = if (pickedIcon == em) "" else em },
                                    label = { Text(em, fontSize = 13.sp) }
                                )
                            }
                        }
                        Text("Warna Aksen", fontSize = 11.sp, color = TrilogyColors.Secondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#FACC15", "#5DD39E", "#F06C7A", "#F97316", "#A78BFA", "#38BDF8").forEach { hx ->
                                val col = try { Color(android.graphics.Color.parseColor(hx)) } catch (_: Exception) { TrilogyColors.CatatanYellow }
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(col)
                                        .border(if (pickedColor == hx) 2.5.dp else 1.dp, if (pickedColor == hx) TrilogyColors.TextPrimary else TrilogyColors.BgCard, CircleShape)
                                        .clickable { pickedColor = if (pickedColor == hx) "" else hx }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newTitle.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val t = newTitle.trim()
                        val next = JSONObject(rec.data.toString())
                            .put("title", t)
                            .put("name", t)
                        if (tbl == "notebooks") {
                            next.put("icon", pickedIcon)
                            next.put("accent_color", pickedColor)
                        }
                        repo.upsertLocalEdit("catatan", tbl, rec.syncId, next)
                        renameTarget = null
                        onDataChanged("Notebook diperbarui: '$t'.")
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Batal") }
            }
        )
    }

    // Knowledge Graph dialog
    if (showGraph) {
        val visiblePages = pages.filter {
            !isTruthy(it.data.opt("notebook_is_locked")) || unlockedNotebookIds.contains(it.data.optString("notebook_uid", ""))
        }
        val visibleNotebooks = notebooks.filter {
            !isTruthy(it.data.opt("is_locked")) || unlockedNotebookIds.contains(it.syncId)
        }
        KnowledgeGraphDialog(
            pages = visiblePages,
            notebooks = visibleNotebooks,
            onDismiss = { showGraph = false },
            onSelectPage = { pg -> selectedPage = pg }
        )
    }

    // Reader / Slideshow Mode dialog
    if (showReader) {
        val readerPages = when {
            currentNote != null -> pages.filter {
                it.data.optString("note_uid", "") == currentNote.syncId ||
                    (it.data.optString("note_id", "").isNotEmpty() && it.data.optString("note_id", "") == currentNote.data.optString("id", ""))
            }
            currentPage != null -> listOf(currentPage)
            else -> emptyList()
        }
        val blocksByPage = blocks.groupBy { it.data.optString("page_uid", "") }
        val startIdx = currentPage?.let { cp -> readerPages.indexOfFirst { it.syncId == cp.syncId }.coerceAtLeast(0) } ?: 0
        ReaderModeDialog(
            pages = readerPages,
            blocksByPage = blocksByPage,
            startIndex = startIdx,
            onToggleChecklist = { pg, updatedBody ->
                val next = JSONObject(pg.data.toString()).put("content_text", updatedBody)
                if (!next.has("content") || !next.optString("content", "").contains("<")) next.put("content", updatedBody)
                repo.upsertLocalEdit("catatan", "pages", pg.syncId, next)
                onDataChanged("Checklist diperbarui.")
            },
            onDismiss = { showReader = false }
        )
    }

    // Soft-delete Trash / Pulihkan dialog
    if (showTrash) {
        val delPages = remember(revision, showTrash) { repo.listDeleted("catatan", "pages") }
        val delNotes = remember(revision, showTrash) { repo.listDeleted("catatan", "notes") }
        val delNotebooks = remember(revision, showTrash) { repo.listDeleted("catatan", "notebooks") }
        AlertDialog(
            onDismissRequest = { showTrash = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Sampah & Pulihkan", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (delPages.isEmpty() && delNotes.isEmpty() && delNotebooks.isEmpty()) {
                        Text("Tidak ada item yang dihapus.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        val allDel = buildList {
                            delNotebooks.forEach { add("notebooks" to it) }
                            delNotes.forEach { add("notes" to it) }
                            delPages.forEach { add("pages" to it) }
                        }
                        allDel.take(12).forEach { (tbl, rec) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TrilogyColors.BgCard)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.data.optString("title", rec.data.optString("name", "(Tanpa nama)")), fontSize = 12.sp, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tbl.uppercase(), fontSize = 9.sp, color = TrilogyColors.TextMuted)
                                }
                                TextButton(onClick = {
                                    repo.restore("catatan", tbl, rec.syncId)
                                    onDataChanged("Item dipulihkan dari sampah.")
                                }) { Text("Pulihkan", fontSize = 11.sp, color = TrilogyColors.Ok) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTrash = false }) { Text("Tutup") } }
        )
    }

    // Quick Capture Inbox dialog
    if (showQuickCapture) {
        var qcTitle by remember { mutableStateOf("") }
        var qcBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQuickCapture = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Catatan Cepat → Inbox", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qcTitle,
                        onValueChange = { qcTitle = it },
                        label = { Text("Judul (opsional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = qcBody,
                        onValueChange = { qcBody = it },
                        label = { Text("Tulis ide cepat di sini…") },
                        modifier = Modifier.fillMaxWidth().height(120.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = qcTitle.isNotBlank() || qcBody.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        val now = Instant.now().toString()
                        val inboxNb = notebooks.firstOrNull {
                            it.data.optString("title", it.data.optString("name", "")).equals("Inbox", true)
                        } ?: run {
                            val nbId = "nb-inbox"
                            val nbObj = JSONObject()
                                .put("uid", nbId)
                                .put("title", "Inbox")
                                .put("name", "Inbox")
                                .put("is_locked", 0)
                                .put("updated_at", now)
                            repo.upsertLocalEdit("catatan", "notebooks", nbId, nbObj)
                            LocalRecord("catatan", "notebooks", nbId, nbObj, now, true)
                        }
                        val inboxNote = notes.firstOrNull {
                            it.data.optString("notebook_uid", "") == inboxNb.syncId &&
                                it.data.optString("title", "").equals("Quick Notes", true)
                        } ?: run {
                            val nId = "note-inbox-quick"
                            val nObj = JSONObject()
                                .put("uid", nId)
                                .put("title", "Quick Notes")
                                .put("notebook_uid", inboxNb.syncId)
                                .put("updated_at", now)
                            repo.upsertLocalEdit("catatan", "notes", nId, nObj)
                            LocalRecord("catatan", "notes", nId, nObj, now, true)
                        }
                        val pTitle = qcTitle.trim().ifEmpty {
                            qcBody.trim().lineSequence().firstOrNull()?.take(36)?.ifBlank { "Catatan ${LocalDate.now()}" } ?: "Catatan Cepat"
                        }
                        val pId = "page-${UUID.randomUUID().toString().take(12)}"
                        val pObj = JSONObject()
                            .put("uid", pId)
                            .put("title", pTitle)
                            .put("content", qcBody.trim())
                            .put("content_text", qcBody.trim())
                            .put("note_uid", inboxNote.syncId)
                            .put("notebook_uid", inboxNb.syncId)
                            .put("updated_at", now)
                        repo.upsertLocalEdit("catatan", "pages", pId, pObj)
                        showQuickCapture = false
                        onDataChanged("Catatan cepat disimpan ke Inbox!")
                    }
                ) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showQuickCapture = false }) { Text("Batal") } }
        )
    }

    // PDF Annotations Index dialog (cross-notebook summary)
    if (showPdfIndex) {
        val unlockedPageMap = remember(pages, unlockedNotebookIds) {
            pages.filter {
                !isTruthy(it.data.opt("notebook_is_locked")) || unlockedNotebookIds.contains(it.data.optString("notebook_uid", ""))
            }.associateBy { it.syncId }
        }
        val pdfBlocks = remember(blocks, unlockedPageMap) {
            blocks.filter {
                it.data.optString("block_type", "") == "pdf_note" && it.data.optString("page_uid", "") in unlockedPageMap
            }
        }
        AlertDialog(
            onDismissRequest = { showPdfIndex = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Anotasi PDF (${pdfBlocks.size})", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (pdfBlocks.isEmpty()) {
                        Text("Belum ada anotasi PDF.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        pdfBlocks.take(15).forEach { blk ->
                            val owner = unlockedPageMap[blk.data.optString("page_uid", "")]
                            val raw = blk.data.optString("content", blk.data.optString("data_json", ""))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable {
                                        if (owner != null) selectedPage = owner
                                        showPdfIndex = false
                                    }
                                    .padding(8.dp)
                            ) {
                                Text(owner?.data?.optString("title", "Halaman") ?: "Halaman", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.CatatanYellow)
                                Text(raw.take(100), fontSize = 10.sp, color = TrilogyColors.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPdfIndex = false }) { Text("Tutup") } }
        )
    }

    // Move Page to another Note / Notebook dialog
    movePageTarget?.let { pg ->
        AlertDialog(
            onDismissRequest = { movePageTarget = null },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Pindahkan Halaman ke Grup", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (notes.isEmpty()) {
                        Text("Belum ada grup tujuan.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        notes.take(12).forEach { targetNote ->
                            val parentNb = notebooks.firstOrNull { it.syncId == targetNote.data.optString("notebook_uid", "") }
                            val label = listOfNotNull(
                                parentNb?.data?.optString("title", parentNb.data.optString("name", ""))?.takeIf { it.isNotBlank() },
                                targetNote.data.optString("title", targetNote.data.optString("name", "Grup"))
                            ).joinToString(" › ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TrilogyColors.BgCard)
                                    .clickable {
                                        val next = JSONObject(pg.data.toString())
                                            .put("note_uid", targetNote.syncId)
                                            .put("notebook_uid", targetNote.data.optString("notebook_uid", ""))
                                        repo.upsertLocalEdit("catatan", "pages", pg.syncId, next)
                                        movePageTarget = null
                                        selectedPage = null
                                        onDataChanged("Halaman dipindahkan ke '$label'.")
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(label, fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { movePageTarget = null }) { Text("Batal") } }
        )
    }

    if (showUnsavedConfirm) {
        AlertDialog(
            onDismissRequest = { showUnsavedConfirm = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Perubahan Belum Disimpan", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = { Text("Keluar sekarang akan membuang perubahan yang belum disimpan pada halaman ini.", fontSize = 12.sp, color = TrilogyColors.TextMuted) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Danger, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        showUnsavedConfirm = false
                        editorHasUnsaved = false
                        headerCollapsed = false
                        selectedPage = null
                    }
                ) { Text("Buang & Keluar") }
            },
            dismissButton = {
                TextButton(onClick = { showUnsavedConfirm = false }) { Text("Tetap Edit") }
            }
        )
    }

    // Dialog to create Notebook / Note group / Page (with Templates)
    if (showNewDialog) {
        var newName by remember { mutableStateOf("") }
        var selectedTemplate by remember { mutableStateOf("Kosong") }
        val kindLabel = when {
            currentNote != null -> "Halaman Baru"
            currentNotebook != null -> "Kelompok Catatan Baru"
            else -> "Notebook Baru"
        }
        val templates = mapOf(
            "Kosong" to "",
            "Meeting" to "# Meeting Notes\nTanggal: ${LocalDate.now()}\nPeserta: \n\n# Poin Diskusi\n• \n\n# Action Items\n☐ ",
            "Jurnal" to "# Jurnal Harian · ${LocalDate.now()}\n\n# Fokus Hari Ini\n☐ \n\n# Refleksi\n• ",
            "Proyek" to "# Tracker Proyek\nStatus: Aktif\n\n# Milestone\n☐ Tahap 1\n☐ Tahap 2\n\n# Catatan\n• ",
            "Riset" to "# Ringkasan Riset\nSumber: \n\n# Temuan Utama\n• \n\n# Tindak Lanjut\n☐ "
        )
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text(kindLabel, color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Nama / Judul") },
                        singleLine = true
                    )
                    if (currentNote != null) {
                        Text("Template Halaman", fontSize = 11.sp, color = TrilogyColors.Secondary, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            templates.keys.forEach { tpl ->
                                FilterChip(
                                    selected = selectedTemplate == tpl,
                                    onClick = { selectedTemplate = tpl },
                                    label = { Text(tpl, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        val trimmed = newName.trim()
                        val now = Instant.now().toString()
                        when {
                            currentNote != null && currentNotebook != null -> {
                                val sid = "page-${UUID.randomUUID().toString().take(12)}"
                                val tplBody = templates[selectedTemplate].orEmpty()
                                val obj = JSONObject()
                                    .put("uid", sid)
                                    .put("title", trimmed)
                                    .put("content", tplBody)
                                    .put("content_text", tplBody)
                                    .put("note_uid", currentNote.syncId)
                                    .put("notebook_uid", currentNotebook.syncId)
                                    .put("updated_at", now)
                                repo.upsertLocalEdit("catatan", "pages", sid, obj)
                                onDataChanged("Halaman '$trimmed' dibuat ($selectedTemplate).")
                            }
                            currentNotebook != null -> {
                                val sid = "note-${UUID.randomUUID().toString().take(12)}"
                                val obj = JSONObject()
                                    .put("uid", sid)
                                    .put("title", trimmed)
                                    .put("notebook_uid", currentNotebook.syncId)
                                    .put("updated_at", now)
                                repo.upsertLocalEdit("catatan", "notes", sid, obj)
                                onDataChanged("Kelompok '$trimmed' dibuat.")
                            }
                            else -> {
                                val sid = "nb-${UUID.randomUUID().toString().take(12)}"
                                val obj = JSONObject()
                                    .put("uid", sid)
                                    .put("title", trimmed)
                                    .put("name", trimmed)
                                    .put("is_locked", 0)
                                    .put("updated_at", now)
                                repo.upsertLocalEdit("catatan", "notebooks", sid, obj)
                                onDataChanged("Notebook '$trimmed' dibuat.")
                            }
                        }
                        showNewDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                ) { Text("Buat") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun PageListCard(
    rec: LocalRecord,
    highlightQuery: String = "",
    matchedInBlock: Boolean = false,
    onClick: () -> Unit
) {
    val title = rec.data.optString("title", "(Tanpa judul)")
    val statusLabel = rec.data.optString("status", "").takeIf { it.isNotBlank() && it != "null" }
    val rawBody = remember(rec.data.toString()) {
        stripHtml(rec.data.optString("content_text", rec.data.optString("content", "")))
    }
    val todoDone = remember(rawBody) { rawBody.count { it == '☑' } }
    val todoOpen = remember(rawBody) { rawBody.count { it == '☐' } }
    val todoTotal = todoDone + todoOpen
    val preview = rawBody
        .lineSequence()
        .firstOrNull { it.isNotBlank() }
        ?: "Kosong"
    fun highlightText(text: String) = buildAnnotatedString {
        val q = highlightQuery.trim()
        if (q.isEmpty()) {
            append(text)
            return@buildAnnotatedString
        }
        val lower = text.lowercase()
        val ql = q.lowercase()
        var start = 0
        while (start < text.length) {
            val hit = lower.indexOf(ql, start)
            if (hit < 0) {
                append(text.substring(start))
                break
            }
            if (hit > start) append(text.substring(start, hit))
            withStyle(SpanStyle(background = TrilogyColors.CatatanYellow.copy(alpha = 0.45f), color = TrilogyColors.BgRoot, fontWeight = FontWeight.Bold)) {
                append(text.substring(hit, hit + q.length))
            }
            start = hit + q.length
        }
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        border = BorderStroke(1.dp, if (rec.isDirty) TrilogyColors.Warn.copy(alpha = 0.5f) else TrilogyColors.BgCard),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Description, contentDescription = null, tint = TrilogyColors.CatatanYellow)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(highlightText(title), fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(highlightText(preview), fontSize = 11.sp, color = TrilogyColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (todoTotal > 0) {
                    Text(
                        "$todoDone/$todoTotal ☑",
                        fontSize = 9.sp,
                        color = if (todoDone == todoTotal) TrilogyColors.Ok else TrilogyColors.CatatanYellow,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (matchedInBlock) {
                    Text("[Blok]", fontSize = 9.sp, color = TrilogyColors.CatatanYellow, fontWeight = FontWeight.Bold)
                }
                if (statusLabel != null) {
                    Text(
                        statusLabel,
                        fontSize = 9.sp,
                        color = when (statusLabel) {
                            "Selesai" -> TrilogyColors.Ok
                            "Arsip" -> TrilogyColors.TextMuted
                            else -> TrilogyColors.Secondary
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
                if (rec.isDirty) {
                    Text("Sync", fontSize = 10.sp, color = TrilogyColors.Warn, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PageEditorView(
    page: LocalRecord,
    blocks: List<LocalRecord>,
    otherPages: List<LocalRecord>,
    onSave: (String, String) -> Unit,
    onTogglePin: () -> Unit,
    onOpenReader: () -> Unit,
    onSendChecklistToPlanner: (String, String) -> Unit,
    onAddBlock: (blockType: String, content: String) -> Unit,
    onUpdateBlock: (LocalRecord, String) -> Unit,
    onMoveBlock: (LocalRecord, Int) -> Unit,
    onDeleteBlock: (String) -> Unit,
    onDeletePage: () -> Unit,
    onSaveOtherPage: (LocalRecord, String) -> Unit,
    onSendTableToKeuangan: (String, Double) -> Unit,
    onDirtyStateChanged: (Boolean) -> Unit,
    onStatusChanged: (String) -> Unit,
    onDuplicatePage: (String, String) -> Unit,
    onRequestMovePage: () -> Unit,
) {
    val initialTitle = remember(page.syncId, page.updatedAt) { page.data.optString("title", "") }
    val initialBody = remember(page.syncId, page.updatedAt) {
        stripHtml(page.data.optString("content_text", page.data.optString("content", "")))
    }
    var title by remember(page.syncId) { mutableStateOf(initialTitle) }
    var body by remember(page.syncId) { mutableStateOf(initialBody) }
    var pageStatus by remember(page.syncId) {
        mutableStateOf(page.data.optString("status", "Draft").ifBlank { "Draft" })
    }
    val hasUnsaved = title != initialTitle || body != initialBody
    androidx.compose.runtime.LaunchedEffect(hasUnsaved) {
        onDirtyStateChanged(hasUnsaved)
    }
    val undoStack = remember(page.syncId) { mutableStateListOf<String>() }
    val redoStack = remember(page.syncId) { mutableStateListOf<String>() }
    fun updateBody(next: String) {
        if (next != body) {
            undoStack.add(body)
            if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear()
            body = next
        }
    }
    var showInk by remember { mutableStateOf(false) }
    var showPdf by remember { mutableStateOf(false) }
    var showTable by remember { mutableStateOf(false) }
    var showVoiceMemo by remember { mutableStateOf(false) }
    var editingTableBlock by remember { mutableStateOf<LocalRecord?>(null) }
    var editingInkBlock by remember { mutableStateOf<LocalRecord?>(null) }
    var chartTableJson by remember { mutableStateOf<String?>(null) }
    var kanbanTableJson by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showOutline by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var newBlockDialogType by remember { mutableStateOf<String?>(null) } // "callout" or "code"
    var collapsedBlockIds by remember { mutableStateOf(setOf<String>()) }
    var readMode by remember { mutableStateOf(false) }
    var focusMode by remember { mutableStateOf(false) }
    var wysiwyg by remember { mutableStateOf(true) }
    var splitView by remember { mutableStateOf(false) }
    var splitPage by remember { mutableStateOf<LocalRecord?>(otherPages.firstOrNull()) }
    var editorFontSp by remember { mutableStateOf(13f) }
    var editorAlign by remember { mutableStateOf(TextAlign.Start) }
    var editorColor by remember { mutableStateOf(TrilogyColors.TextPrimary) }
    val isPinned = isTruthy(page.data.opt("is_pinned"))
    val showSlashMenu = !readMode && (body == "/" || body.endsWith("\n/"))
    val wikiLinkQuery = remember(body, readMode) {
        if (readMode) null
        else {
            val idx = body.lastIndexOf("[[")
            if (idx >= 0) {
                val tail = body.substring(idx + 2)
                if ("]]".let { !tail.contains(it) } && !tail.contains("\n")) tail else null
            } else null
        }
    }
    val wikiSuggestions = remember(wikiLinkQuery, otherPages) {
        if (wikiLinkQuery == null) emptyList()
        else {
            val q = wikiLinkQuery.trim().lowercase()
            otherPages.filter {
                val t = it.data.optString("title", "")
                t.isNotBlank() && (q.isEmpty() || t.lowercase().contains(q))
            }.take(6)
        }
    }
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val matches = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull()?.trim().orEmpty()
            if (spoken.isNotEmpty()) {
                val sep = if (body.isBlank() || body.endsWith("\n")) "" else " "
                updateBody(body + sep + spoken)
                Toast.makeText(ctx, "Suara ditambahkan.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = readMode,
                        onClick = { readMode = !readMode },
                        label = { Text(if (readMode) "Baca" else "Edit", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = focusMode,
                        onClick = { focusMode = !focusMode },
                        label = { Text(if (focusMode) "Keluar Fokus" else "Fokus", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = wysiwyg && !readMode,
                        onClick = { wysiwyg = !wysiwyg; readMode = false },
                        label = { Text(if (wysiwyg) "WYSIWYG" else "Raw", fontSize = 11.sp) }
                    )
                    OutlinedButton(onClick = { showTable = true }) {
                        Icon(Icons.Filled.GridOn, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Tabel", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { showInk = true }) {
                        Icon(Icons.Filled.Brush, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Ink", fontSize = 10.sp)
                    }
                    OutlinedButton(onClick = { showPdf = true }) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("PDF", fontSize = 10.sp)
                    }
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Aksi Lainnya", tint = TrilogyColors.Secondary)
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (splitView) "Tutup Split View" else "Split View") },
                            onClick = { splitView = !splitView; showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Slideshow / Mode Baca Penuh") },
                            leadingIcon = { Icon(Icons.Filled.AutoStories, contentDescription = null) },
                            onClick = { onOpenReader(); showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text(if (isPinned) "Lepas Sematkan" else "Sematkan Halaman") },
                            leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                            onClick = { onTogglePin(); showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Kirim ☐ ke Planner") },
                            leadingIcon = { Icon(Icons.Filled.CheckBox, contentDescription = null) },
                            onClick = { onSendChecklistToPlanner(title.trim().ifEmpty { "Halaman" }, body); showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Dikte Suara") },
                            leadingIcon = { Icon(Icons.Filled.Mic, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                try {
                                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Bicara untuk menambahkan catatan…")
                                    }
                                    voiceLauncher.launch(intent)
                                } catch (_: Exception) {
                                    Toast.makeText(ctx, "Layanan dikte suara tidak tersedia di perangkat ini.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Riwayat Versi") },
                            leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                            onClick = { showHistory = true; showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Daftar Isi / Outline") },
                            onClick = { showOutline = true; showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplikat Halaman") },
                            onClick = { onDuplicatePage(title.trim().ifEmpty { "Halaman" }, body); showMoreMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Pindahkan ke Grup Lain…") },
                            onClick = { onRequestMovePage(); showMoreMenu = false }
                        )
                    }
                }
            }
            if (!focusMode) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Judul Halaman") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            }
            if (!focusMode) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(enabled = undoStack.isNotEmpty(), onClick = {
                    redoStack.add(body)
                    body = undoStack.removeAt(undoStack.lastIndex)
                }) { Text("Undo", fontSize = 10.sp) }
                OutlinedButton(enabled = redoStack.isNotEmpty(), onClick = {
                    undoStack.add(body)
                    body = redoStack.removeAt(redoStack.lastIndex)
                }) { Text("Redo", fontSize = 10.sp) }
                listOf(11f to "S", 13f to "M", 16f to "L").forEach { (sz, lbl) ->
                    FilterChip(selected = editorFontSp == sz, onClick = { editorFontSp = sz }, label = { Text(lbl, fontSize = 10.sp) })
                }
                listOf(TextAlign.Start to "Kiri", TextAlign.Center to "Tengah", TextAlign.End to "Kanan").forEach { (al, lbl) ->
                    FilterChip(selected = editorAlign == al, onClick = { editorAlign = al }, label = { Text(lbl, fontSize = 10.sp) })
                }
                listOf(TrilogyColors.TextPrimary, TrilogyColors.CatatanYellow, TrilogyColors.Ok, TrilogyColors.Danger, TrilogyColors.Secondary).forEach { col ->
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(col)
                            .border(if (editorColor == col) 2.dp else 0.5.dp, if (editorColor == col) TrilogyColors.AccentBright else TrilogyColors.TextMuted, CircleShape)
                            .clickable { editorColor = col }
                    )
                }
                OutlinedButton(onClick = {
                    CatatanExportHelper.exportVisualPdf(ctx, title, body, blocks)
                        .onSuccess { Toast.makeText(ctx, "PDF Visual tersimpan: $it", Toast.LENGTH_LONG).show() }
                        .onFailure { Toast.makeText(ctx, "Gagal PDF: ${it.message}", Toast.LENGTH_SHORT).show() }
                }) { Text("PDF Visual", fontSize = 10.sp) }
                OutlinedButton(onClick = {
                    CatatanExportHelper.exportHtml(ctx, title, body)
                        .onSuccess { Toast.makeText(ctx, "HTML tersimpan: $it", Toast.LENGTH_LONG).show() }
                        .onFailure { Toast.makeText(ctx, "Gagal HTML: ${it.message}", Toast.LENGTH_SHORT).show() }
                }) { Text("HTML", fontSize = 10.sp) }
                OutlinedButton(onClick = {
                    CatatanExportHelper.exportMarkdown(ctx, title, body, blocks)
                        .onSuccess { Toast.makeText(ctx, "Markdown tersimpan: $it", Toast.LENGTH_LONG).show() }
                        .onFailure { Toast.makeText(ctx, "Gagal MD: ${it.message}", Toast.LENGTH_SHORT).show() }
                }) { Text(".MD", fontSize = 10.sp) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val snippets = listOf(
                    "B" to "**teks tebal**",
                    "I" to "*teks miring*",
                    "Stabilo" to "==penting==",
                    "H1" to "\n# Judul\n",
                    "• List" to "\n• ",
                    "☐ Cek" to "\n☐ ",
                    "✓ Selesai" to "\n☑ ",
                    "— Garis" to "\n──────────\n",
                )
                snippets.forEach { (label, snip) ->
                    FilterChip(
                        selected = false,
                        onClick = { updateBody(body + snip) },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
            }
            if (wikiSuggestions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TrilogyColors.BgCard)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("[[Tautan:", fontSize = 10.sp, color = TrilogyColors.Secondary)
                    wikiSuggestions.forEach { pg ->
                        val pTitle = pg.data.optString("title", "Halaman")
                        FilterChip(
                            selected = false,
                            onClick = {
                                val idx = body.lastIndexOf("[[")
                                if (idx >= 0) {
                                    updateBody(body.substring(0, idx) + "[[$pTitle]]")
                                }
                            },
                            label = { Text(pTitle.take(18), fontSize = 10.sp, color = TrilogyColors.CatatanYellow) }
                        )
                    }
                }
            }
            if (showSlashMenu) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(TrilogyColors.BgCard)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val slashItems = listOf(
                        "/tabel" to { updateBody(body.removeSuffix("/")); showTable = true },
                        "/ink" to { updateBody(body.removeSuffix("/")); showInk = true },
                        "/pdf" to { updateBody(body.removeSuffix("/")); showPdf = true },
                        "/memo" to { updateBody(body.removeSuffix("/")); showVoiceMemo = true },
                        "/callout" to { updateBody(body.removeSuffix("/")); newBlockDialogType = "callout" },
                        "/code" to { updateBody(body.removeSuffix("/")); newBlockDialogType = "code" },
                        "/checklist" to { updateBody(body.removeSuffix("/") + "☐ ") },
                        "/heading" to { updateBody(body.removeSuffix("/") + "# ") },
                        "/garis" to { updateBody(body.removeSuffix("/") + "──────────\n") },
                        "/tanggal" to { updateBody(body.removeSuffix("/") + LocalDate.now().toString()) },
                    )
                    slashItems.forEach { (cmd, action) ->
                        FilterChip(
                            selected = false,
                            onClick = action,
                            label = { Text(cmd, fontSize = 10.sp, color = TrilogyColors.CatatanYellow) }
                        )
                    }
                }
            }
            if (readMode) {
                val lines = body.split("\n")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        title.ifBlank { "(Tanpa judul)" },
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TrilogyColors.TextPrimary
                    )
                    lines.forEachIndexed { idx, line ->
                        val trimmed = line.trimStart()
                        when {
                            trimmed.startsWith("☐ ") || trimmed.startsWith("☑ ") -> {
                                val checked = trimmed.startsWith("☑ ")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val updated = lines.toMutableList()
                                            updated[idx] = if (checked) line.replaceFirst("☑ ", "☐ ") else line.replaceFirst("☐ ", "☑ ")
                                            body = updated.joinToString("\n")
                                        },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (checked) "☑" else "☐", fontSize = 15.sp, color = if (checked) TrilogyColors.Ok else TrilogyColors.Secondary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        trimmed.removePrefix("☐ ").removePrefix("☑ "),
                                        fontSize = 13.sp,
                                        color = if (checked) TrilogyColors.TextMuted else TrilogyColors.TextPrimary
                                    )
                                }
                            }
                            trimmed.startsWith("# ") -> {
                                Text(
                                    trimmed.removePrefix("# "),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TrilogyColors.Secondary
                                )
                            }
                            trimmed.isBlank() -> Spacer(Modifier.height(4.dp))
                            else -> Text(renderRichLine(line), fontSize = 13.sp, color = TrilogyColors.TextPrimary)
                        }
                    }
                }
            } else {
                val editorField: @Composable (Modifier) -> Unit = { mod ->
                    OutlinedTextField(
                        value = body,
                        onValueChange = { updateBody(it) },
                        label = { Text(if (wysiwyg) "Isi Catatan (WYSIWYG)" else "Isi Catatan (Raw)") },
                        textStyle = TextStyle(fontSize = editorFontSp.sp, textAlign = editorAlign, color = editorColor),
                        visualTransformation = if (wysiwyg) remember { WysiwygMarkdownTransformation() } else VisualTransformation.None,
                        modifier = mod.height(if (focusMode) 420.dp else 260.dp)
                    )
                }
                if (splitView) {
                    if (otherPages.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            otherPages.take(10).forEach { op ->
                                val opTitle = op.data.optString("title", "Halaman")
                                FilterChip(
                                    selected = splitPage?.syncId == op.syncId,
                                    onClick = { splitPage = op },
                                    label = { Text(opTitle.take(16), fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                    val sp = splitPage ?: otherPages.firstOrNull()
                    var spBody by remember(sp?.syncId) {
                        mutableStateOf(stripHtml(sp?.data?.optString("content_text", sp.data.optString("content", "")) ?: ""))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        editorField(Modifier.weight(1f))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedTextField(
                                value = spBody,
                                onValueChange = { spBody = it },
                                label = { Text(sp?.data?.optString("title", "Halaman 2")?.take(14) ?: "Kosong", fontSize = 10.sp) },
                                textStyle = TextStyle(fontSize = editorFontSp.sp, color = TrilogyColors.TextPrimary),
                                visualTransformation = if (wysiwyg) remember { WysiwygMarkdownTransformation() } else VisualTransformation.None,
                                enabled = sp != null,
                                modifier = Modifier.fillMaxWidth().height(216.dp)
                            )
                            if (sp != null) {
                                Button(
                                    onClick = { onSaveOtherPage(sp, spBody) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                                ) { Text("Simpan Hal 2", fontSize = 10.sp) }
                            }
                        }
                    }
                } else {
                    editorField(Modifier.fillMaxWidth())
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    val wordCount = body.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                    val readMin = ((wordCount + 199) / 200).coerceAtLeast(1)
                    val doneCnt = body.count { it == '☑' }
                    val openCnt = body.count { it == '☐' }
                    val checkSuffix = if (doneCnt + openCnt > 0) " · $doneCnt/${doneCnt + openCnt} ☑" else ""
                    Text(
                        "${body.length} kar · $wordCount kata · ~$readMin mnt$checkSuffix",
                        fontSize = 10.sp,
                        color = TrilogyColors.TextMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (hasUnsaved) {
                            Text("● Belum disimpan", fontSize = 10.sp, color = TrilogyColors.Warn, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Status: $pageStatus ↻",
                            fontSize = 10.sp,
                            color = when (pageStatus) {
                                "Selesai" -> TrilogyColors.Ok
                                "Arsip" -> TrilogyColors.TextMuted
                                else -> TrilogyColors.Secondary
                            },
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                val nextSt = when (pageStatus) {
                                    "Draft" -> "Selesai"
                                    "Selesai" -> "Arsip"
                                    else -> "Draft"
                                }
                                pageStatus = nextSt
                                onStatusChanged(nextSt)
                            }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onDeletePage) {
                        Icon(Icons.Filled.Delete, contentDescription = "Hapus halaman", tint = TrilogyColors.Danger, modifier = Modifier.size(16.dp))
                    }
                    Button(
                        onClick = { onSave(title.trim().ifEmpty { "Halaman" }, body) },
                        colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan", fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (blocks.isNotEmpty()) {
        Text("Blok Tambahan (${blocks.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TrilogyColors.Secondary)
        blocks.forEachIndexed { idx, b ->
            val kind = b.data.optString("block_type", b.data.optString("type", "block"))
            val rawContent = b.data.optString("content", b.data.optString("data_json", ""))
            val isCollapsed = b.syncId in collapsedBlockIds
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.CatatanYellow)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                enabled = idx > 0,
                                onClick = { onMoveBlock(b, -1) },
                                modifier = Modifier.size(24.dp)
                            ) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Naik", tint = if (idx > 0) TrilogyColors.Secondary else TrilogyColors.TextMuted, modifier = Modifier.size(13.dp)) }
                            IconButton(
                                enabled = idx < blocks.lastIndex,
                                onClick = { onMoveBlock(b, 1) },
                                modifier = Modifier.size(24.dp)
                            ) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Turun", tint = if (idx < blocks.lastIndex) TrilogyColors.Secondary else TrilogyColors.TextMuted, modifier = Modifier.size(13.dp)) }
                            if (kind == "table") {
                                IconButton(
                                    onClick = { chartTableJson = rawContent },
                                    modifier = Modifier.size(24.dp)
                                ) { Icon(Icons.Filled.BarChart, contentDescription = "Grafik", tint = TrilogyColors.Ok, modifier = Modifier.size(13.dp)) }
                            }
                            if (kind == "table" || kind == "ink" || kind == "pdf_ink") {
                                IconButton(
                                    onClick = {
                                        if (kind == "table") editingTableBlock = b else editingInkBlock = b
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) { Icon(Icons.Filled.Edit, contentDescription = "Edit blok", tint = TrilogyColors.CatatanYellow, modifier = Modifier.size(13.dp)) }
                            }
                            if (kind == "code") {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(rawContent))
                                        Toast.makeText(ctx, "Kode disalin.", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(24.dp)
                                ) { Icon(Icons.Filled.ContentCopy, contentDescription = "Salin kode", tint = TrilogyColors.Secondary, modifier = Modifier.size(13.dp)) }
                            }
                            IconButton(
                                onClick = {
                                    collapsedBlockIds = if (isCollapsed) collapsedBlockIds - b.syncId else collapsedBlockIds + b.syncId
                                },
                                modifier = Modifier.size(24.dp)
                            ) { Icon(if (isCollapsed) Icons.Filled.UnfoldMore else Icons.Filled.UnfoldLess, contentDescription = "Lipat", tint = TrilogyColors.TextMuted, modifier = Modifier.size(13.dp)) }
                            IconButton(onClick = { onDeleteBlock(b.syncId) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.Delete, contentDescription = "Hapus blok", tint = TrilogyColors.Danger, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    if (!isCollapsed) {
                        when (kind) {
                            "table" -> {
                                TableGridPreview(rawContent)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(onClick = { chartTableJson = rawContent }) {
                                        Text("Lihat Grafik", fontSize = 10.sp, color = TrilogyColors.Ok)
                                    }
                                    TextButton(onClick = { kanbanTableJson = rawContent }) {
                                        Text("Kanban", fontSize = 10.sp, color = TrilogyColors.CatatanYellow)
                                    }
                                    TextButton(onClick = {
                                        CatatanExportHelper.exportTableCsv(ctx, title, rawContent)
                                            .onSuccess { Toast.makeText(ctx, "CSV tersimpan: $it", Toast.LENGTH_LONG).show() }
                                            .onFailure { Toast.makeText(ctx, "Gagal CSV: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }) {
                                        Text("CSV", fontSize = 10.sp, color = TrilogyColors.Secondary)
                                    }
                                    TextButton(onClick = {
                                        val amt = extractFirstPositiveTotalFromTable(rawContent)
                                        if (amt != null && amt > 0.0) {
                                            onSendTableToKeuangan("Dari tabel: ${title.ifBlank { "Catatan" }}", amt)
                                        } else {
                                            Toast.makeText(ctx, "Tidak ditemukan nominal positif di tabel.", Toast.LENGTH_SHORT).show()
                                        }
                                    }) {
                                        Text("→ Keuangan", fontSize = 10.sp, color = TrilogyColors.KeuanganOrange)
                                    }
                                }
                            }
                            "ink", "pdf_ink" -> InkBlockPreview(rawContent)
                            "callout" -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(TrilogyColors.Accent.copy(alpha = 0.22f))
                                        .border(1.dp, TrilogyColors.CatatanYellow.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(rawContent, fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                                }
                            }
                            "code" -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0E0B10))
                                        .border(0.5.dp, TrilogyColors.BgSurface, RoundedCornerShape(8.dp))
                                        .horizontalScroll(rememberScrollState())
                                        .padding(10.dp)
                                ) {
                                    Text(rawContent, fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = TrilogyColors.Ok)
                                }
                            }
                            "audio_memo" -> {
                                val obj = remember(rawContent) { try { JSONObject(rawContent) } catch (_: Exception) { null } }
                                val label = obj?.optString("label", "Memo Suara") ?: "Memo Suara"
                                val path = obj?.optString("path", "").orEmpty()
                                val dur = obj?.optInt("duration_sec", 0) ?: 0
                                val durStr = if (dur > 0) " (${dur / 60}:%02d)".format(dur % 60) else ""
                                var playing by remember(path) { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(TrilogyColors.BgInput)
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🎙 $label$durStr", fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                                    TextButton(onClick = {
                                        if (path.isNotBlank() && java.io.File(path).isFile) {
                                            try {
                                                val mp = android.media.MediaPlayer().apply {
                                                    setDataSource(path)
                                                    prepare()
                                                    setOnCompletionListener { release(); playing = false }
                                                    start()
                                                }
                                                playing = mp.isPlaying
                                            } catch (_: Exception) {
                                                Toast.makeText(ctx, "Gagal memutar memo.", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            Toast.makeText(ctx, "File memo tidak ditemukan di perangkat ini.", Toast.LENGTH_SHORT).show()
                                        }
                                    }) {
                                        Text(if (playing) "Memutar…" else "Putar", fontSize = 11.sp, color = TrilogyColors.CatatanYellow)
                                    }
                                }
                            }
                            else -> {
                                val text = stripHtml(rawContent)
                                Text(text.take(400).ifEmpty { "(Data blok tersimpan)" }, fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTable || editingTableBlock != null) {
        val targetBlk = editingTableBlock
        InteractiveTableDialog(
            initialJson = targetBlk?.data?.optString("content", targetBlk.data.optString("data_json", "")),
            onDismiss = { showTable = false; editingTableBlock = null },
            onSave = { tableJson ->
                if (targetBlk != null) onUpdateBlock(targetBlk, tableJson)
                else onAddBlock("table", tableJson)
                showTable = false
                editingTableBlock = null
            }
        )
    }

    if (showInk || editingInkBlock != null) {
        val targetBlk = editingInkBlock
        InkCanvasDialog(
            initialJson = targetBlk?.data?.optString("content", targetBlk.data.optString("data_json", "")),
            onDismiss = { showInk = false; editingInkBlock = null },
            onSave = { inkJson ->
                if (targetBlk != null) onUpdateBlock(targetBlk, inkJson)
                else onAddBlock("ink", inkJson)
                showInk = false
                editingInkBlock = null
            }
        )
    }

    if (showPdf) {
        PdfViewerDialog(
            onDismiss = { showPdf = false },
            onSaveAnnotation = { pdfName, pageNum, note, inkJson ->
                val combined = if (inkJson.isNotEmpty()) "[$pdfName · Hal $pageNum]\n$note\n[Coretan tersimpan]" else "[$pdfName · Hal $pageNum]\n$note"
                onAddBlock("pdf_note", combined)
                if (inkJson.isNotEmpty()) onAddBlock("pdf_ink", inkJson)
            }
        )
    }

    if (showVoiceMemo) {
        VoiceMemoDialog(
            onDismiss = { showVoiceMemo = false },
            onSave = { memoJson ->
                onAddBlock("audio_memo", memoJson)
                showVoiceMemo = false
            }
        )
    }

    chartTableJson?.let { tJson ->
        TableChartDialog(
            tableJson = tJson,
            onDismiss = { chartTableJson = null }
        )
    }

    kanbanTableJson?.let { tJson ->
        TableKanbanDialog(
            tableJson = tJson,
            onDismiss = { kanbanTableJson = null }
        )
    }

    newBlockDialogType?.let { bType ->
        var textVal by remember(bType) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newBlockDialogType = null },
            containerColor = TrilogyColors.BgSurface,
            title = {
                Text(
                    if (bType == "callout") "Blok Callout / Catatan Sorotan" else "Blok Kode",
                    color = TrilogyColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                OutlinedTextField(
                    value = textVal,
                    onValueChange = { textVal = it },
                    label = { Text(if (bType == "callout") "Isi Callout" else "Potongan Kode") },
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    textStyle = if (bType == "code") TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp) else TextStyle(fontSize = 12.sp)
                )
            },
            confirmButton = {
                Button(
                    enabled = textVal.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent, contentColor = TrilogyColors.TextPrimary),
                    onClick = {
                        onAddBlock(bType, textVal.trimEnd())
                        newBlockDialogType = null
                    }
                ) { Text("Tambah") }
            },
            dismissButton = { TextButton(onClick = { newBlockDialogType = null }) { Text("Batal") } }
        )
    }

    if (showOutline) {
        val headings = remember(body) {
            body.lines().mapIndexedNotNull { idx, ln ->
                val t = ln.trimStart()
                if (t.startsWith("#")) (idx + 1) to t else null
            }
        }
        AlertDialog(
            onDismissRequest = { showOutline = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Daftar Isi / Outline (${headings.size})", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (headings.isEmpty()) {
                        Text("Belum ada heading (# Judul) di halaman ini.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        headings.forEach { (lineNo, text) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(TrilogyColors.BgCard)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text.removePrefix("#").trim(), fontSize = 12.sp, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Baris $lineNo", fontSize = 10.sp, color = TrilogyColors.TextMuted)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showOutline = false }) { Text("Tutup") } }
        )
    }

    if (showHistory) {
        val snapshots = remember(page.syncId, showHistory) { CatatanHistoryHelper.listSnapshots(ctx, page.syncId) }
        AlertDialog(
            onDismissRequest = { showHistory = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text("Riwayat Versi (${snapshots.size})", color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (snapshots.isEmpty()) {
                        Text("Belum ada snapshot. Riwayat dibuat otomatis setiap kali menekan Simpan.", fontSize = 12.sp, color = TrilogyColors.TextMuted)
                    } else {
                        snapshots.forEach { snap ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(TrilogyColors.BgCard)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(snap.timestamp.take(19).replace("T", " "), fontSize = 10.sp, color = TrilogyColors.CatatanYellow, fontWeight = FontWeight.Bold)
                                Text(snap.title.ifBlank { "(Tanpa judul)" }, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TrilogyColors.TextPrimary)
                                Text(snap.body.take(120).ifEmpty { "(Kosong)" }, fontSize = 10.sp, color = TrilogyColors.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                TextButton(onClick = {
                                    title = snap.title
                                    updateBody(snap.body)
                                    showHistory = false
                                    Toast.makeText(ctx, "Versi dipulihkan ke editor (tekan Simpan untuk menerapkan).", Toast.LENGTH_LONG).show()
                                }) { Text("Pulihkan ke Editor", fontSize = 11.sp, color = TrilogyColors.Ok) }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Tutup") } }
        )
    }
}

private fun extractFirstPositiveTotalFromTable(tableJson: String): Double? {
    val parsed = try { JSONObject(tableJson) } catch (_: Exception) { return null }
    val cells = parsed.optJSONArray("cells") ?: return null
    val grid = mutableListOf<List<String>>()
    for (r in 0 until cells.length()) {
        val row = cells.optJSONArray(r) ?: continue
        val cols = mutableListOf<String>()
        for (c in 0 until row.length()) cols.add(row.optString(c, ""))
        grid.add(cols)
    }
    var sum = 0.0
    var found = false
    for (r in 1 until grid.size) {
        for (c in 1 until grid[r].size) {
            val raw = grid[r][c]
            val disp = if (raw.trim().startsWith("=")) CatatanFormulaEngine.evaluateCellDisplay(raw, grid) else raw
            val cleaned = disp.replace("Rp", "", ignoreCase = true).replace(".", "").replace(",", ".").trim()
            val v = cleaned.toDoubleOrNull()
            if (v != null && v > 0.0) {
                sum += v
                found = true
            }
        }
    }
    return if (found) sum else null
}

@Composable
private fun InkBlockPreview(jsonStr: String) {
    data class PreviewStroke(val tool: String, val col: Color, val w: Float, val pts: List<Offset>)
    val strokes = remember(jsonStr) {
        val out = mutableListOf<PreviewStroke>()
        try {
            val arr = org.json.JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ptsArr = o.optJSONArray("points") ?: continue
                val pts = mutableListOf<Offset>()
                for (j in 0 until ptsArr.length()) {
                    val p = ptsArr.optJSONArray(j) ?: continue
                    pts.add(Offset(p.optDouble(0).toFloat(), p.optDouble(1).toFloat()))
                }
                val colHex = o.optString("color", "#FACC15")
                val parsedCol = try { Color(android.graphics.Color.parseColor(colHex)) } catch (_: Exception) { TrilogyColors.CatatanYellow }
                val alpha = o.optDouble("alpha", 1.0).toFloat()
                val tool = o.optString("tool", "pen")
                val w = o.optDouble("width", 4.0).toFloat()
                if (pts.isNotEmpty()) out.add(PreviewStroke(tool, parsedCol.copy(alpha = alpha), w, pts))
            }
        } catch (_: Exception) {
        }
        out
    }
    if (strokes.isEmpty()) {
        Text("(Data coretan tersimpan)", fontSize = 11.sp, color = TrilogyColors.TextMuted)
        return
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(TrilogyColors.BgInput)
    ) {
        val allPts = strokes.flatMap { it.pts }
        val maxX = (allPts.maxOfOrNull { it.x } ?: 1f).coerceAtLeast(1f)
        val maxY = (allPts.maxOfOrNull { it.y } ?: 1f).coerceAtLeast(1f)
        val scale = minOf(size.width / maxX, size.height / maxY) * 0.9f
        strokes.forEach { s ->
            val sw = (s.w * scale).coerceAtLeast(1.8f)
            val pts = s.pts.map { Offset(it.x * scale, it.y * scale) }
            when (s.tool) {
                "line" -> if (pts.size >= 2) drawLine(s.col, pts.first(), pts.last(), strokeWidth = sw, cap = StrokeCap.Round)
                "rect" -> if (pts.size >= 2) {
                    val a = pts.first(); val b = pts.last()
                    drawRect(s.col, Offset(minOf(a.x, b.x), minOf(a.y, b.y)), Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y)), style = Stroke(width = sw))
                }
                "circle" -> if (pts.size >= 2) {
                    val a = pts.first(); val b = pts.last()
                    drawOval(s.col, Offset(minOf(a.x, b.x), minOf(a.y, b.y)), Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y)), style = Stroke(width = sw))
                }
                "arrow" -> if (pts.size >= 2) {
                    val a = pts.first(); val b = pts.last()
                    drawLine(s.col, a, b, strokeWidth = sw, cap = StrokeCap.Round)
                    val ang = atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())
                    val hl = (12f * scale).coerceAtLeast(6f)
                    drawLine(s.col, b, Offset((b.x - hl * cos(ang - 0.5)).toFloat(), (b.y - hl * sin(ang - 0.5)).toFloat()), strokeWidth = sw)
                    drawLine(s.col, b, Offset((b.x - hl * cos(ang + 0.5)).toFloat(), (b.y - hl * sin(ang + 0.5)).toFloat()), strokeWidth = sw)
                }
                else -> if (pts.size < 2) {
                    pts.firstOrNull()?.let { drawCircle(s.col, sw / 2f, it) }
                } else {
                    val path = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                    }
                    drawPath(path, s.col, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

@Composable
private fun TableGridPreview(jsonStr: String) {
    val parsed = remember(jsonStr) {
        try { JSONObject(jsonStr) } catch (_: Exception) { null }
    }
    val cells = parsed?.optJSONArray("cells")
    if (cells == null) {
        Text(jsonStr.take(240), fontSize = 11.sp, color = TrilogyColors.TextMuted)
        return
    }
    val grid = remember(cells) {
        val out = mutableListOf<List<String>>()
        for (r in 0 until cells.length()) {
            val row = cells.optJSONArray(r) ?: continue
            val cols = mutableListOf<String>()
            for (c in 0 until row.length()) cols.add(row.optString(c, ""))
            out.add(cols)
        }
        out
    }
    val mergeMap = remember(parsed) {
        val m = mutableMapOf<String, Int>()
        val arr = parsed.optJSONArray("merges")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                m["${o.optInt("row")},${o.optInt("col")}"] = o.optInt("colspan", 1).coerceAtLeast(1)
            }
        }
        m
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
    ) {
        grid.forEachIndexed { r, row ->
            Row {
                var c = 0
                while (c < row.size) {
                    val span = mergeMap["$r,$c"] ?: 1
                    val rawVal = row[c]
                    val isFormula = rawVal.trim().startsWith("=")
                    val disp = if (isFormula) CatatanFormulaEngine.evaluateCellDisplay(rawVal, grid) else rawVal
                    Box(
                        modifier = Modifier
                            .width((80 * span).dp)
                            .background(
                                when {
                                    r == 0 -> TrilogyColors.Accent.copy(alpha = 0.35f)
                                    isFormula -> TrilogyColors.Ok.copy(alpha = 0.14f)
                                    else -> TrilogyColors.BgInput
                                }
                            )
                            .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.3f))
                            .padding(6.dp)
                    ) {
                        Text(
                            disp,
                            fontSize = 11.sp,
                            fontWeight = if (r == 0 || isFormula) FontWeight.Bold else FontWeight.Normal,
                            color = if (isFormula) TrilogyColors.Ok else TrilogyColors.TextPrimary
                        )
                    }
                    c += span
                }
            }
        }
    }
}

private class WysiwygMarkdownTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val styled = buildAnnotatedString {
            append(raw)
            // Headings: # Judul
            Regex("(?m)^#\\s+.+$").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), m.range.first, m.range.first + 2)
                addStyle(
                    SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = TrilogyColors.Secondary),
                    m.range.first + 2,
                    m.range.last + 1
                )
            }
            // Stabilo highlight: ==text==
            Regex("==[^=\\n]+==").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), m.range.first, m.range.first + 2)
                addStyle(
                    SpanStyle(background = TrilogyColors.CatatanYellow.copy(alpha = 0.45f), fontWeight = FontWeight.SemiBold),
                    m.range.first + 2,
                    m.range.last - 1
                )
                addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), m.range.last - 1, m.range.last + 1)
            }
            // Bold: **text**
            Regex("\\*\\*[^*\\n]+\\*\\*").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), m.range.first, m.range.first + 2)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), m.range.first + 2, m.range.last - 1)
                addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), m.range.last - 1, m.range.last + 1)
            }
            // Italic: *text* (skip **)
            Regex("(?<!\\*)\\*[^*\\n]+\\*(?!\\*)").findAll(raw).forEach { m ->
                addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), m.range.first, m.range.first + 1)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), m.range.first + 1, m.range.last)
                addStyle(SpanStyle(color = Color.Transparent, fontSize = 0.sp), m.range.last, m.range.last + 1)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

@Composable
private fun renderRichLine(line: String) = buildAnnotatedString {
    val tokenRegex = Regex("(==[^=]+==|\\*\\*[^*]+\\*\\*|\\*[^*]+\\*)")
    var cursor = 0
    for (m in tokenRegex.findAll(line)) {
        if (m.range.first > cursor) append(line.substring(cursor, m.range.first))
        val tok = m.value
        when {
            tok.startsWith("==") && tok.endsWith("==") -> {
                withStyle(SpanStyle(background = TrilogyColors.CatatanYellow.copy(alpha = 0.45f), fontWeight = FontWeight.SemiBold)) {
                    append(tok.removeSurrounding("=="))
                }
            }
            tok.startsWith("**") && tok.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(tok.removeSurrounding("**"))
                }
            }
            tok.startsWith("*") && tok.endsWith("*") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(tok.removeSurrounding("*"))
                }
            }
            else -> append(tok)
        }
        cursor = m.range.last + 1
    }
    if (cursor < line.length) append(line.substring(cursor))
}

@Composable
private fun CatatanEmptyCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(text, modifier = Modifier.padding(14.dp), fontSize = 12.sp, color = TrilogyColors.TextMuted)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0C0A0D)
@Composable
private fun CatatanEmptyCardPreview() {
    TrilogyTheme {
        CatatanEmptyCard("Pilih atau buat halaman catatan baru.")
    }
}
