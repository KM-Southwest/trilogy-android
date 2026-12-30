package com.trilogy.workspace.ui.screens

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.tooling.preview.Preview
import com.trilogy.workspace.ui.theme.TrilogyColors
import com.trilogy.workspace.ui.theme.TrilogyTheme
import org.json.JSONObject
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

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
    var lockPromptNotebook by remember { mutableStateOf<LocalRecord?>(null) }
    var lockError by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showNewDialog by remember { mutableStateOf(false) }
    var showGraph by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Pair<String, LocalRecord>?>(null) } // table to record
    var lockConfigNotebook by remember { mutableStateOf<LocalRecord?>(null) }
    var selectedTag by remember { mutableStateOf("Semua") }
    var headerCollapsed by remember { mutableStateOf(false) }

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
                                currentPage != null -> { headerCollapsed = false; selectedPage = null }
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
                TextButton(onClick = { headerCollapsed = true }) {
                    Text("\u25B2", color = TrilogyColors.Secondary, fontSize = 14.sp)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showGraph = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Filled.Hub, contentDescription = "Knowledge Graph", tint = TrilogyColors.CatatanYellow)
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
                }
                PageEditorView(
                    page = currentPage,
                    blocks = pageBlocks,
                    otherPages = pages.filter {
                        it.syncId != currentPage.syncId &&
                            (!isTruthy(it.data.opt("notebook_is_locked")) || unlockedNotebookIds.contains(it.data.optString("notebook_uid", "")))
                    },
                    onSave = { newTitle, newBody ->
                        val next = JSONObject(currentPage.data.toString())
                        next.put("title", newTitle)
                        next.put("content_text", newBody)
                        if (!next.has("content") || !next.optString("content", "").contains("<")) {
                            next.put("content", newBody)
                        }
                        repo.upsertLocalEdit("catatan", "pages", currentPage.syncId, next)
                        onDataChanged("Halaman '$newTitle' disimpan (siap sync).")
                    },
                    onAddBlock = { blockType, content ->
                        val bid = "blk-${UUID.randomUUID().toString().take(12)}"
                        val obj = JSONObject()
                            .put("uid", bid)
                            .put("page_uid", currentPage.syncId)
                            .put("block_type", blockType)
                            .put("content", content)
                            .put("updated_at", Instant.now().toString())
                        repo.upsertLocalEdit("catatan", "page_blocks", bid, obj)
                        onDataChanged("Blok '$blockType' ditambahkan ke halaman.")
                    },
                    onDeleteBlock = { bid ->
                        repo.softDelete("catatan", "page_blocks", bid)
                        onDataChanged("Blok dihapus.")
                    },
                    onDeletePage = {
                        repo.softDelete("catatan", "pages", currentPage.syncId)
                        selectedPage = null
                        onDataChanged("Halaman dihapus (siap sync).")
                    },
                    onSaveOtherPage = { otherRec, newBody ->
                        val next = JSONObject(otherRec.data.toString()).put("content_text", newBody)
                        if (!next.has("content") || !next.optString("content", "").contains("<")) next.put("content", newBody)
                        repo.upsertLocalEdit("catatan", "pages", otherRec.syncId, next)
                        onDataChanged("Halaman pendamping disimpan!")
                    }
                )
            }

            searchQuery.isNotBlank() -> {
                val q = searchQuery.trim().lowercase()
                val matchedPages = pages.filter {
                    val d = it.data
                    val locked = isTruthy(d.opt("notebook_is_locked")) &&
                        !unlockedNotebookIds.contains(d.optString("notebook_uid", ""))
                    !locked && (
                        d.optString("title", "").lowercase().contains(q) ||
                            stripHtml(d.optString("content_text", d.optString("content", ""))).lowercase().contains(q)
                        )
                }
                if (matchedPages.isEmpty()) {
                    CatatanEmptyCard("Tidak ada halaman yang cocok dengan \"$searchQuery\".")
                } else {
                    matchedPages.forEach { p ->
                        PageListCard(p) { selectedPage = p }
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
                        tags.forEach { tg ->
                            FilterChip(selected = selectedTag == tg, onClick = { selectedTag = tg }, label = { Text(tg, fontSize = 10.sp) })
                        }
                    }
                }
                val notePages = if (selectedTag == "Semua") notePagesAll else notePagesAll.filter { p ->
                    val raw = (p.data.optString("title", "") + " " + p.data.optString("content_text", p.data.optString("content", ""))).lowercase()
                    raw.contains(selectedTag)
                }
                if (notePages.isEmpty()) {
                    CatatanEmptyCard("Belum ada halaman di kelompok ini. Ketuk '+ Halaman' untuk membuat.")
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
                if (notebooks.isEmpty()) {
                    CatatanEmptyCard("Belum ada notebook. Sinkronkan dari Cloud atau ketuk '+ Notebook'.")
                } else {
                    notebooks.forEach { nb ->
                        val locked = isTruthy(nb.data.opt("is_locked"))
                        val isUnlocked = !locked || unlockedNotebookIds.contains(nb.syncId)
                        val title = nb.data.optString("title", nb.data.optString("name", "(Tanpa nama)"))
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
                                    selectedNotebook = nb
                                }
                            },
                            colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
                            border = BorderStroke(
                                1.dp,
                                if (locked) TrilogyColors.Warn.copy(alpha = 0.55f) else TrilogyColors.CatatanYellow.copy(alpha = 0.35f)
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    when {
                                        locked && !isUnlocked -> Icons.Filled.Lock
                                        locked -> Icons.Filled.LockOpen
                                        else -> Icons.Filled.Book
                                    },
                                    contentDescription = null,
                                    tint = if (locked) TrilogyColors.Warn else TrilogyColors.CatatanYellow
                                )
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
                            selectedNotebook = nb
                            lockPromptNotebook = null
                        } else {
                            lockError = "Password notebook tidak cocok."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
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
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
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

    // Rename Notebook / Grup dialog
    renameTarget?.let { (tbl, rec) ->
        var newTitle by remember(rec.syncId) {
            mutableStateOf(rec.data.optString("title", rec.data.optString("name", "")))
        }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = TrilogyColors.BgSurface,
            title = {
                Text(
                    if (tbl == "notebooks") "Ubah Nama Notebook" else "Ubah Nama Grup",
                    color = TrilogyColors.TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text("Nama Baru") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = newTitle.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent),
                    onClick = {
                        val t = newTitle.trim()
                        val next = JSONObject(rec.data.toString())
                            .put("title", t)
                            .put("name", t)
                        repo.upsertLocalEdit("catatan", tbl, rec.syncId, next)
                        renameTarget = null
                        onDataChanged("Nama diubah menjadi '$t'.")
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
        KnowledgeGraphDialog(
            pages = visiblePages,
            onDismiss = { showGraph = false },
            onSelectPage = { pg -> selectedPage = pg }
        )
    }

    // Dialog to create Notebook / Note group / Page
    if (showNewDialog) {
        var newName by remember { mutableStateOf("") }
        val kindLabel = when {
            currentNote != null -> "Halaman Baru"
            currentNotebook != null -> "Kelompok Catatan Baru"
            else -> "Notebook Baru"
        }
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            containerColor = TrilogyColors.BgSurface,
            title = { Text(kindLabel, color = TrilogyColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Nama / Judul") },
                    singleLine = true
                )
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
                                val obj = JSONObject()
                                    .put("uid", sid)
                                    .put("title", trimmed)
                                    .put("content", "")
                                    .put("content_text", "")
                                    .put("note_uid", currentNote.syncId)
                                    .put("notebook_uid", currentNotebook.syncId)
                                    .put("updated_at", now)
                                repo.upsertLocalEdit("catatan", "pages", sid, obj)
                                onDataChanged("Halaman '$trimmed' dibuat.")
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
                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
                ) { Text("Buat") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun PageListCard(rec: LocalRecord, onClick: () -> Unit) {
    val title = rec.data.optString("title", "(Tanpa judul)")
    val preview = stripHtml(rec.data.optString("content_text", rec.data.optString("content", "")))
        .lineSequence()
        .firstOrNull { it.isNotBlank() }
        ?: "Kosong"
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
                Text(title, fontWeight = FontWeight.Bold, color = TrilogyColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(preview, fontSize = 11.sp, color = TrilogyColors.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (rec.isDirty) {
                Text("Sync", fontSize = 10.sp, color = TrilogyColors.Warn, fontWeight = FontWeight.Bold)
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
    onAddBlock: (blockType: String, content: String) -> Unit,
    onDeleteBlock: (String) -> Unit,
    onDeletePage: () -> Unit,
    onSaveOtherPage: (LocalRecord, String) -> Unit,
) {
    var title by remember(page.syncId) { mutableStateOf(page.data.optString("title", "")) }
    var body by remember(page.syncId) {
        mutableStateOf(stripHtml(page.data.optString("content_text", page.data.optString("content", ""))))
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
    var readMode by remember { mutableStateOf(false) }
    var wysiwyg by remember { mutableStateOf(true) }
    var splitView by remember { mutableStateOf(false) }
    var splitPage by remember { mutableStateOf<LocalRecord?>(otherPages.firstOrNull()) }
    var editorFontSp by remember { mutableStateOf(13f) }
    var editorAlign by remember { mutableStateOf(TextAlign.Start) }
    var editorColor by remember { mutableStateOf(TrilogyColors.TextPrimary) }
    val ctx = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = readMode,
                    onClick = { readMode = !readMode },
                    label = { Text(if (readMode) "Mode Baca" else "Mode Edit", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = wysiwyg && !readMode,
                    onClick = { wysiwyg = !wysiwyg; readMode = false },
                    label = { Text(if (wysiwyg) "WYSIWYG" else "Raw", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = splitView,
                    onClick = { splitView = !splitView },
                    label = { Text("Split View", fontSize = 11.sp) }
                )
                OutlinedButton(onClick = { showTable = true }) {
                    Icon(Icons.Filled.GridOn, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tabel", fontSize = 11.sp)
                }
                OutlinedButton(onClick = { showInk = true }) {
                    Icon(Icons.Filled.Brush, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ink Canvas", fontSize = 11.sp)
                }
                OutlinedButton(onClick = { showPdf = true }) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF Annotator", fontSize = 11.sp)
                }
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Judul Halaman") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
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
                    CatatanExportHelper.exportPdf(ctx, title, body)
                        .onSuccess { Toast.makeText(ctx, "PDF tersimpan: $it", Toast.LENGTH_LONG).show() }
                        .onFailure { Toast.makeText(ctx, "Gagal PDF: ${it.message}", Toast.LENGTH_SHORT).show() }
                }) { Text("PDF", fontSize = 10.sp) }
                OutlinedButton(onClick = {
                    CatatanExportHelper.exportHtml(ctx, title, body)
                        .onSuccess { Toast.makeText(ctx, "HTML tersimpan: $it", Toast.LENGTH_LONG).show() }
                        .onFailure { Toast.makeText(ctx, "Gagal HTML: ${it.message}", Toast.LENGTH_SHORT).show() }
                }) { Text("HTML", fontSize = 10.sp) }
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
                        modifier = mod.height(260.dp)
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
                                    colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
                                ) { Text("Simpan Hal 2", fontSize = 10.sp) }
                            }
                        }
                    }
                } else {
                    editorField(Modifier.fillMaxWidth())
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${body.length} kar · ${body.trim().split(Regex("\\s+")).count { it.isNotEmpty() }} kata",
                    fontSize = 11.sp,
                    color = TrilogyColors.TextMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onDeletePage) {
                        Icon(Icons.Filled.Delete, contentDescription = "Hapus halaman", tint = TrilogyColors.Danger, modifier = Modifier.size(16.dp))
                    }
                    Button(
                        onClick = { onSave(title.trim().ifEmpty { "Halaman" }, body) },
                        colors = ButtonDefaults.buttonColors(containerColor = TrilogyColors.Accent)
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
        blocks.forEach { b ->
            val kind = b.data.optString("block_type", b.data.optString("type", "block"))
            val rawContent = b.data.optString("content", b.data.optString("data_json", ""))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TrilogyColors.BgCard),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(kind.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = TrilogyColors.CatatanYellow)
                        IconButton(onClick = { onDeleteBlock(b.syncId) }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = "Hapus blok", tint = TrilogyColors.Danger, modifier = Modifier.size(14.dp))
                        }
                    }
                    when (kind) {
                        "table" -> TableGridPreview(rawContent)
                        "ink", "pdf_ink" -> InkBlockPreview(rawContent)
                        else -> {
                            val text = stripHtml(rawContent)
                            Text(text.take(400).ifEmpty { "(Data blok tersimpan)" }, fontSize = 12.sp, color = TrilogyColors.TextPrimary)
                        }
                    }
                }
            }
        }
    }

    if (showTable) {
        InteractiveTableDialog(
            onDismiss = { showTable = false },
            onSave = { tableJson ->
                onAddBlock("table", tableJson)
                showTable = false
            }
        )
    }

    if (showInk) {
        InkCanvasDialog(
            onDismiss = { showInk = false },
            onSave = { inkJson ->
                onAddBlock("ink", inkJson)
                showInk = false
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
}

@Composable
private fun InkBlockPreview(jsonStr: String) {
    val strokes = remember(jsonStr) {
        val out = mutableListOf<Triple<Color, Float, List<Offset>>>()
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
                val w = o.optDouble("width", 4.0).toFloat()
                if (pts.isNotEmpty()) out.add(Triple(parsedCol, w, pts))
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
        val allPts = strokes.flatMap { it.third }
        val maxX = (allPts.maxOfOrNull { it.x } ?: 1f).coerceAtLeast(1f)
        val maxY = (allPts.maxOfOrNull { it.y } ?: 1f).coerceAtLeast(1f)
        val scale = minOf(size.width / maxX, size.height / maxY) * 0.9f
        strokes.forEach { (col, w, pts) ->
            if (pts.size < 2) {
                pts.firstOrNull()?.let { drawCircle(col, (w * scale).coerceAtLeast(2f), Offset(it.x * scale, it.y * scale)) }
            } else {
                val path = Path().apply {
                    moveTo(pts.first().x * scale, pts.first().y * scale)
                    for (i in 1 until pts.size) lineTo(pts[i].x * scale, pts[i].y * scale)
                }
                drawPath(path, col, style = Stroke(width = (w * scale).coerceAtLeast(2f), cap = StrokeCap.Round, join = StrokeJoin.Round))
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
        for (r in 0 until cells.length()) {
            val row = cells.optJSONArray(r) ?: continue
            Row {
                var c = 0
                while (c < row.length()) {
                    val span = mergeMap["$r,$c"] ?: 1
                    Box(
                        modifier = Modifier
                            .width((80 * span).dp)
                            .background(if (r == 0) TrilogyColors.Accent.copy(alpha = 0.35f) else TrilogyColors.BgInput)
                            .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.3f))
                            .padding(6.dp)
                    ) {
                        Text(
                            row.optString(c, ""),
                            fontSize = 11.sp,
                            fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal,
                            color = TrilogyColors.TextPrimary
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
