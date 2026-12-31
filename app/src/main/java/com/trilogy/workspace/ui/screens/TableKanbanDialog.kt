package com.trilogy.workspace.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trilogy.workspace.ui.theme.TrilogyColors
import org.json.JSONObject

private data class KanbanCardItem(
    val title: String,
    val details: List<String>
)

/**
 * Tampilan Kanban / Card View read-only dari data blok tabel Catatan (ala Notion Universal View).
 * Mendeteksi otomatis kolom status (termasuk token checklist ☐ / ☑ TANPA mengubah token tersimpan).
 */
@Composable
fun TableKanbanDialog(
    tableJson: String,
    onDismiss: () -> Unit
) {
    val grouped = remember(tableJson) { buildKanbanColumns(tableJson) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TrilogyColors.BgSurface,
        title = {
            Text(
                "Kanban View dari Tabel",
                color = TrilogyColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        },
        text = {
            if (grouped.isEmpty()) {
                Text(
                    "Belum ada baris data yang bisa dikelompokkan. Tambahkan minimal 1 baris header dan 1 baris isi.",
                    fontSize = 12.sp,
                    color = TrilogyColors.TextMuted
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        grouped.forEach { (colTitle, cards) ->
                            Column(
                                modifier = Modifier
                                    .width(176.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(TrilogyColors.BgInput)
                                    .border(0.8.dp, TrilogyColors.BgCard, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "$colTitle (${cards.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TrilogyColors.CatatanYellow,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                cards.forEach { card ->
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(TrilogyColors.BgSurface)
                                            .border(0.5.dp, TrilogyColors.TextMuted.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                            .padding(8.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                card.title.ifBlank { "(Tanpa judul)" },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = TrilogyColors.TextPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            card.details.forEach { d ->
                                                Text(
                                                    d,
                                                    fontSize = 10.sp,
                                                    color = TrilogyColors.TextMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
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

private fun buildKanbanColumns(tableJson: String): List<Pair<String, List<KanbanCardItem>>> {
    val parsed = try { JSONObject(tableJson) } catch (_: Exception) { return emptyList() }
    val cells = parsed.optJSONArray("cells") ?: return emptyList()
    if (cells.length() < 2) return emptyList()

    val grid = mutableListOf<List<String>>()
    for (r in 0 until cells.length()) {
        val row = cells.optJSONArray(r) ?: continue
        val cols = mutableListOf<String>()
        for (c in 0 until row.length()) cols.add(row.optString(c, ""))
        grid.add(cols)
    }
    if (grid.size < 2) return emptyList()

    val headers = grid[0]
    val statusColIdx = headers.indexOfFirst {
        val h = it.lowercase()
        h.contains("status") || h.contains("cek") || h.contains("done") || h.contains("selesai") || h.contains("tahap")
    }.let { found ->
        if (found >= 0) found
        else {
            // Fallback: pick first column containing checklist tokens ☐ / ☑, else last column if > 1
            val checkCol = (0 until headers.size).firstOrNull { c ->
                grid.drop(1).any { r ->
                    val v = r.getOrNull(c)?.trim().orEmpty()
                    v.startsWith("☐") || v.startsWith("☑")
                }
            }
            checkCol ?: if (headers.size >= 2) headers.lastIndex else -1
        }
    }

    val buckets = linkedMapOf<String, MutableList<KanbanCardItem>>()
    for (r in 1 until grid.size) {
        val row = grid[r]
        val rawStatus = if (statusColIdx >= 0) row.getOrNull(statusColIdx)?.trim().orEmpty() else ""
        val dispStatus = when {
            rawStatus.startsWith("☑") -> "☑ Selesai"
            rawStatus.startsWith("☐") -> "☐ Belum"
            rawStatus.isNotEmpty() -> if (rawStatus.startsWith("=")) CatatanFormulaEngine.evaluateCellDisplay(rawStatus, grid) else rawStatus
            else -> "Umum"
        }
        val titleIdx = if (statusColIdx == 0 && row.size > 1) 1 else 0
        val cardTitle = row.getOrNull(titleIdx)?.trim().orEmpty()
        val details = row.mapIndexedNotNull { idx, v ->
            if (idx == titleIdx || idx == statusColIdx || v.isBlank()) null
            else {
                val evaluated = if (v.trim().startsWith("=")) CatatanFormulaEngine.evaluateCellDisplay(v, grid) else v
                val h = headers.getOrNull(idx)?.takeIf { it.isNotBlank() }
                if (h != null) "$h: $evaluated" else evaluated
            }
        }
        buckets.getOrPut(dispStatus) { mutableListOf() }.add(KanbanCardItem(cardTitle, details))
    }
    return buckets.entries.map { it.key to it.value }
}
